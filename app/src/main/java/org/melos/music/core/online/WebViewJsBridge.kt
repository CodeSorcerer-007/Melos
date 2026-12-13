package org.melos.music.core.online

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import androidx.annotation.Keep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class DecipheredStreamParams(
    val sigMap: Map<String, String> = emptyMap(),
    val nMap: Map<String, String> = emptyMap()
)

interface StreamScriptSolver {
    suspend fun ensureBotGuardReady(visitorData: String, clientVersion: String, userAgent: String): Boolean
    suspend fun mintPoToken(binding: String): String?
    suspend fun decipherStreams(
        playerJsUrl: String,
        playerJsContent: String? = null,
        sigChallenges: List<String>,
        nChallenges: List<String>,
        userAgent: String
    ): DecipheredStreamParams?
}

/**
 * Clean-room WebView runtime executing:
 * 1) YouTube BotGuard integrity attestation & WebPO token minting (WAA GenerateIT protocol)
 * 2) Unlicense yt-dlp/ejs AST-based player signature (`s`) & throttle (`n`) deciphering
 *
 * Network traffic is intentionally blocked inside WebView (`blockNetworkLoads = true`);
 * all HTTP requests run deterministically through Kotlin [okHttpClient].
 */
class WebViewJsBridge(
    context: Context,
    private val okHttpClient: OkHttpClient
) : StreamScriptSolver {

    private val appContext = context.applicationContext
    private val bridgeMutex = Mutex()
    private val botGuardMutex = Mutex()
    private val solverMutex = Mutex()

    private val pendingResults = ConcurrentHashMap<String, CompletableDeferred<String>>()
    @Volatile
    private var pageReadyDeferred: CompletableDeferred<Unit>? = null
    @Volatile
    private var webView: WebView? = null
    @Volatile
    private var webViewDead = false

    @Volatile
    private var currentUa: String = ""
    @Volatile
    private var botGuardExpiresAtMs: Long = 0L
    @Volatile
    private var botGuardVisitorData: String? = null
    @Volatile
    private var solverScriptsLoaded = false
    @Volatile
    private var preprocessedPlayerUrl: String? = null
    @Volatile
    private var cachedPlayerJsMap = ConcurrentHashMap<String, String>()

    private val poTokenCache = ConcurrentHashMap<String, CachedPoToken>()

    private data class CachedPoToken(val token: String, val expiresAtMs: Long) {
        fun isValid(): Boolean = System.currentTimeMillis() < expiresAtMs
    }

    @Keep
    private inner class JsCallbackBridge {
        @JavascriptInterface
        fun onPageReady() {
            pageReadyDeferred?.complete(Unit)
        }

        @JavascriptInterface
        fun onResult(requestId: String, payloadJson: String) {
            pendingResults.remove(requestId)?.complete(payloadJson)
        }
    }

    override suspend fun ensureBotGuardReady(
        visitorData: String,
        clientVersion: String,
        userAgent: String
    ): Boolean = botGuardMutex.withLock {
        val now = System.currentTimeMillis()
        if (botGuardVisitorData == visitorData && now < botGuardExpiresAtMs && !webViewDead) {
            return@withLock true
        }

        return@withLock try {
            ensureWebViewReady(userAgent)

            // 1. Fetch BotGuard challenge from InnerTube att/get
            val attBody = JSONObject()
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB_REMIX")
                            .put("clientVersion", clientVersion)
                            .put("visitorData", visitorData)
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
                .put("engagementType", "ENGAGEMENT_TYPE_UNBOUND")

            val attReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/att/get?prettyPrint=false")
                .post(attBody.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", userAgent)
                .header("Origin", "https://music.youtube.com")
                .header("X-Youtube-Client-Name", "67")
                .header("X-Youtube-Client-Version", clientVersion)
                .build()

            val attJson = executeText(attReq)?.let { JSONObject(it) } ?: return@withLock false
            val bg = attJson.optJSONObject("bgChallenge") ?: return@withLock false
            val rawInterpreterUrl = bg.optJSONObject("interpreterUrl")
                ?.optString("privateDoNotAccessOrElseTrustedResourceUrlWrappedValue")
                .orEmpty()
            val program = bg.optString("program")
            val globalName = bg.optString("globalName")
            if (rawInterpreterUrl.isBlank() || program.isBlank() || globalName.isBlank()) {
                return@withLock false
            }

            val fullBgUrl = if (rawInterpreterUrl.startsWith("//")) "https:$rawInterpreterUrl" else rawInterpreterUrl
            val bgJs = executeText(
                Request.Builder()
                    .url(fullBgUrl)
                    .header("User-Agent", userAgent)
                    .header("Referer", "https://music.youtube.com/")
                    .build()
            ) ?: return@withLock false

            // 2. Run BotGuard VM inside WebView to produce attestation response + WebPO generator
            val runVmJs = """
                (async function() {
                    if (!window.__melosBgScriptLoaded) {
                        var s = document.createElement('script');
                        s.textContent = ${JSONObject.quote(bgJs)};
                        document.head.appendChild(s);
                        window.__melosBgScriptLoaded = true;
                    }
                    var vm = window[${JSONObject.quote(globalName)}];
                    if (!vm || typeof vm.a !== 'function') {
                        throw new Error('BotGuard VM unavailable');
                    }
                    var asyncFn = await new Promise(function(resolve, reject) {
                        var timer = setTimeout(function() { reject(new Error('BotGuard VM timeout')); }, 6000);
                        vm.a(
                            ${JSONObject.quote(program)},
                            function(fn) { clearTimeout(timer); resolve(fn); },
                            true,
                            undefined,
                            function() {},
                            [[], []],
                            undefined,
                            false,
                            undefined
                        );
                    });
                    window.__webPoSignalOutput = [];
                    var bgResp = await new Promise(function(resolve) {
                        asyncFn(function(res) { resolve(res); }, [undefined, undefined, window.__webPoSignalOutput, undefined]);
                    });
                    return { bgResp: bgResp, hasSignal: window.__webPoSignalOutput.length > 0 };
                })()
            """.trimIndent()

            val vmOut = evalAsyncJson(userAgent, runVmJs, timeoutMs = 10_000L)
            val bgResp = vmOut.optString("bgResp")
            if (bgResp.isBlank() || !vmOut.optBoolean("hasSignal", false)) {
                Log.w(TAG, "BotGuard VM did not produce valid attestation response")
                return@withLock false
            }

            // 3. Exchange attestation response with WAA GenerateIT for integrity token
            val generateItBody = JSONArray()
                .put(WAA_REQUEST_KEY)
                .put(bgResp)
            val itReq = Request.Builder()
                .url("https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/GenerateIT")
                .post(generateItBody.toString().toRequestBody(PROTO_JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json+protobuf")
                .header("x-goog-api-key", WAA_API_KEY)
                .header("x-user-agent", "grpc-web-javascript/0.1")
                .header("User-Agent", userAgent)
                .header("Origin", "https://music.youtube.com")
                .build()

            val itText = executeText(itReq) ?: return@withLock false
            val itArr = JSONArray(itText)
            val integrityToken = itArr.optString(0)
            val ttlSecs = itArr.optLong(1, 21_600L).coerceAtLeast(3600L)
            if (integrityToken.isBlank()) return@withLock false

            // 4. Create reusable WebPO minter inside WebView
            val initMinterJs = """
                (async function() {
                    var b64 = ${JSONObject.quote(integrityToken)}.replace(/-/g, '+').replace(/_/g, '/');
                    while (b64.length % 4) b64 += '=';
                    var raw = atob(b64);
                    var bytes = new Uint8Array(raw.length);
                    for (var i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
                    var minter = await window.__webPoSignalOutput[0](bytes);
                    if (typeof minter !== 'function') throw new Error('Minter creation failed');
                    window.__melosMinter = minter;
                    return { ready: true };
                })()
            """.trimIndent()

            val minterRes = evalAsyncJson(userAgent, initMinterJs, timeoutMs = 8_000L)
            val ready = minterRes.optBoolean("ready", false)
            if (ready) {
                botGuardVisitorData = visitorData
                botGuardExpiresAtMs = System.currentTimeMillis() + ((ttlSecs - 1800L).coerceAtLeast(600L) * 1000L)
                poTokenCache.clear()
                Log.i(TAG, "BotGuard WebPO minter initialized (ttl=${ttlSecs}s)")
            }
            ready
        } catch (e: Exception) {
            Log.w(TAG, "BotGuard initialization failed: ${e.message}")
            false
        }
    }

    override suspend fun mintPoToken(binding: String): String? {
        if (binding.isBlank()) return null
        poTokenCache[binding]?.takeIf { it.isValid() }?.let { return it.token }
        if (System.currentTimeMillis() >= botGuardExpiresAtMs || webViewDead) return null

        val mintJs = """
            (async function() {
                if (typeof window.__melosMinter !== 'function') return { token: '' };
                var enc = new TextEncoder().encode(${JSONObject.quote(binding)});
                var u8 = await window.__melosMinter(enc);
                var bin = '';
                for (var i = 0; i < u8.length; i++) bin += String.fromCharCode(u8[i]);
                var pot = btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
                return { token: pot };
            })()
        """.trimIndent()

        return runCatching {
            val out = evalAsyncJson(currentUa.ifBlank { InnerTubeClient.WEB_USER_AGENT }, mintJs, timeoutMs = 5_000L)
            val token = out.optString("token").takeIf { it.isNotBlank() } ?: return@runCatching null
            poTokenCache[binding] = CachedPoToken(token, System.currentTimeMillis() + 90 * 60 * 1000L)
            token
        }.getOrNull()
    }

    override suspend fun decipherStreams(
        playerJsUrl: String,
        playerJsContent: String?,
        sigChallenges: List<String>,
        nChallenges: List<String>,
        userAgent: String
    ): DecipheredStreamParams? {
        val uniqSig = sigChallenges.filter { it.isNotBlank() }.distinct()
        val uniqN = nChallenges.filter { it.isNotBlank() }.distinct()
        if (uniqSig.isEmpty() && uniqN.isEmpty()) return DecipheredStreamParams()

        return solverMutex.withLock {
            runCatching {
                ensureWebViewReady(userAgent)
                ensureSolverScriptsLoaded(userAgent)

                val reqArray = JSONArray()
                if (uniqSig.isNotEmpty()) {
                    reqArray.put(
                        JSONObject()
                            .put("type", "sig")
                            .put("challenges", JSONArray(uniqSig))
                    )
                }
                if (uniqN.isNotEmpty()) {
                    reqArray.put(
                        JSONObject()
                            .put("type", "n")
                            .put("challenges", JSONArray(uniqN))
                    )
                }

                val isSamePreprocessed = preprocessedPlayerUrl == playerJsUrl
                val solveJs = if (isSamePreprocessed) {
                    """
                    (async function() {
                        if (!window.__melosPreprocessedPlayer) throw new Error('Preprocessed missing');
                        return window.__melosJsc({
                            type: 'preprocessed',
                            preprocessed_player: window.__melosPreprocessedPlayer,
                            requests: $reqArray
                        });
                    })()
                    """.trimIndent()
                } else {
                    val playerJs = playerJsContent ?: getOrFetchPlayerJs(playerJsUrl, userAgent)
                        ?: throw IllegalStateException("Failed to fetch player JS: $playerJsUrl")
                    """
                    (async function() {
                        var out = window.__melosJsc({
                            type: 'player',
                            player: ${JSONObject.quote(playerJs)},
                            requests: $reqArray,
                            output_preprocessed: true
                        });
                        if (out && out.preprocessed_player) {
                            window.__melosPreprocessedPlayer = out.preprocessed_player;
                        }
                        return { type: out.type, responses: out.responses, hasPre: !!(out && out.preprocessed_player) };
                    })()
                    """.trimIndent()
                }

                val out = evalAsyncJson(userAgent, solveJs, timeoutMs = 15_000L)
                if (!isSamePreprocessed && out.optBoolean("hasPre", false)) {
                    preprocessedPlayerUrl = playerJsUrl
                }
                if (out.optString("type") != "result") {
                    Log.w(TAG, "yt.solver returned non-result: $out")
                    return@runCatching null
                }

                val responses = out.optJSONArray("responses") ?: return@runCatching null
                val sigMap = mutableMapOf<String, String>()
                val nMap = mutableMapOf<String, String>()

                var idx = 0
                if (uniqSig.isNotEmpty() && idx < responses.length()) {
                    val r = responses.optJSONObject(idx++)
                    if (r?.optString("type") == "result") {
                        val data = r.optJSONObject("data")
                        data?.keys()?.forEach { k -> sigMap[k] = data.optString(k) }
                    }
                }
                if (uniqN.isNotEmpty() && idx < responses.length()) {
                    val r = responses.optJSONObject(idx)
                    if (r?.optString("type") == "result") {
                        val data = r.optJSONObject("data")
                        data?.keys()?.forEach { k -> nMap[k] = data.optString(k) }
                    }
                }
                DecipheredStreamParams(sigMap = sigMap, nMap = nMap)
            }.onFailure { err ->
                Log.w(TAG, "Stream cipher decipher failed: ${err.message}")
            }.getOrNull()
        }
    }

    private suspend fun getOrFetchPlayerJs(url: String, userAgent: String): String? {
        cachedPlayerJsMap[url]?.let { return it }
        val js = executeText(
            Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build()
        ) ?: return null
        if (cachedPlayerJsMap.size > 3) cachedPlayerJsMap.clear()
        cachedPlayerJsMap[url] = js
        return js
    }

    private suspend fun ensureSolverScriptsLoaded(userAgent: String) {
        if (solverScriptsLoaded && !webViewDead) return
        val libJs = withContext(Dispatchers.IO) {
            appContext.assets.open("yt/yt.solver.lib.min.js").bufferedReader().use { it.readText() }
        }
        val coreJs = withContext(Dispatchers.IO) {
            appContext.assets.open("yt/yt.solver.core.min.js").bufferedReader().use { it.readText() }
        }
        val loadJs = """
            (async function() {
                if (typeof window.__melosJsc === 'function') return { ok: true };
                if (typeof globalThis.structuredClone !== 'function') {
                    globalThis.structuredClone = function(v) { return JSON.parse(JSON.stringify(v)); };
                }
                var s1 = document.createElement('script');
                s1.textContent = ${JSONObject.quote(libJs)};
                document.head.appendChild(s1);
                var libRoot = (window.lib && window.lib.lib) ? window.lib.lib : (window.lib || {});
                window.require = function(name) { return libRoot[name]; };
                var s2 = document.createElement('script');
                s2.textContent = ${JSONObject.quote(coreJs)};
                document.head.appendChild(s2);
                window.__melosJsc = (typeof window.jsc === 'function') ? window.jsc : (window.jsc && window.jsc.default);
                return { ok: typeof window.__melosJsc === 'function' };
            })()
        """.trimIndent()
        val res = evalAsyncJson(userAgent, loadJs, timeoutMs = 8_000L)
        solverScriptsLoaded = res.optBoolean("ok", false)
        if (!solverScriptsLoaded) {
            throw IllegalStateException("Failed to initialize yt.solver inside WebView")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureWebViewReady(userAgent: String) = bridgeMutex.withLock {
        if (webView != null && !webViewDead && currentUa == userAgent) {
            pageReadyDeferred?.let {
                withTimeout(4_000L) { it.await() }
                return@withLock
            }
        }

        val ready = CompletableDeferred<Unit>()
        pageReadyDeferred = ready
        botGuardExpiresAtMs = 0L
        solverScriptsLoaded = false
        preprocessedPlayerUrl = null
        currentUa = userAgent

        withContext(Dispatchers.Main) {
            webView?.destroy()
            webView = WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.userAgentString = userAgent
                addJavascriptInterface(JsCallbackBridge(), "MelosBridge")
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        Log.w(TAG, "WebView render process gone (didCrash=${detail?.didCrash() ?: "unknown"})")
                        webViewDead = true
                        botGuardExpiresAtMs = 0L
                        solverScriptsLoaded = false
                        preprocessedPlayerUrl = null
                        return true
                    }
                }
                loadDataWithBaseURL("https://music.youtube.com/", BASE_HTML, "text/html", "UTF-8", null)
            }
            webViewDead = false
        }

        withTimeout(6_000L) {
            ready.await()
        }
    }

    private suspend fun evalAsyncJson(userAgent: String, asyncFnBody: String, timeoutMs: Long): JSONObject {
        ensureWebViewReady(userAgent)
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingResults[reqId] = deferred

        val wrappedJs = """
            (function() {
                Promise.resolve().then(function() { return $asyncFnBody; })
                    .then(function(res) {
                        window.MelosBridge.onResult(${JSONObject.quote(reqId)}, JSON.stringify(res || {}));
                    })
                    .catch(function(err) {
                        var msg = (err && err.message) ? err.message : String(err);
                        window.MelosBridge.onResult(${JSONObject.quote(reqId)}, JSON.stringify({ __error: msg }));
                    });
            })();
        """.trimIndent()

        withContext(Dispatchers.Main) {
            val view = webView
            if (view == null || webViewDead) {
                pendingResults.remove(reqId)?.complete(JSONObject().put("__error", "WebView unavailable").toString())
            } else {
                view.evaluateJavascript(wrappedJs, null)
            }
        }

        val rawJson = try {
            withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pendingResults.remove(reqId)
        }

        val json = JSONObject(rawJson)
        if (json.has("__error")) {
            throw IllegalStateException("JS error: ${json.optString("__error")}")
        }
        return json
    }

    private suspend fun executeText(request: Request): String? = withContext(Dispatchers.IO) {
        runCatching {
            okHttpClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    Log.w(TAG, "HTTP ${res.code} for ${request.url}")
                    return@use null
                }
                res.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "WebViewJsBridge"
        private const val WAA_REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val WAA_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val PROTO_JSON_MEDIA_TYPE = "application/json+protobuf; charset=utf-8".toMediaType()

        private const val BASE_HTML = """
            <!DOCTYPE html>
            <html lang="en">
            <head><meta charset="utf-8"><title>Melos JS Host</title></head>
            <body>
            <script>
                window.MelosBridge && window.MelosBridge.onPageReady();
            </script>
            </body>
            </html>
        """
    }
}
