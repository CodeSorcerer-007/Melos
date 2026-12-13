package org.melos.music

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.online.DecipheredStreamParams
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.online.StreamScriptSolver
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class InnerTubeClientResolutionTest {

    private fun jsonResponse(request: okhttp3.Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private fun bytesResponse(request: okhttp3.Request, code: Int): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 206) "Partial Content" else "Forbidden")
            .body(ByteArray(if (code == 206) 1024 else 0).toResponseBody("audio/webm".toMediaType()))
            .build()

    private fun playerOkJson(streamUrl: String, bitrate: Int = 150_000, contentLength: Long = 3_500_000L): String =
        JSONObject()
            .put("playabilityStatus", JSONObject().put("status", "OK"))
            .put(
                "streamingData",
                JSONObject().put(
                    "adaptiveFormats",
                    JSONArray().put(
                        JSONObject()
                            .put("itag", 251)
                            .put("mimeType", "audio/webm; codecs=\"opus\"")
                            .put("bitrate", bitrate)
                            .put("audioSampleRate", "48000")
                            .put("contentLength", contentLength.toString())
                            .put("url", streamUrl)
                    )
                )
            )
            .toString()

    private fun playerRejectedJson(status: String, reason: String): String =
        JSONObject()
            .put(
                "playabilityStatus",
                JSONObject()
                    .put("status", status)
                    .put("reason", reason)
            )
            .toString()

    @Test
    fun resolveStream_hedgedFastGuestWinsImmediatelyWhenWebRemixStallsAndAndroidVrRejected() = runTest {
        val visionUrl = "https://rr1.googlevideo.com/videoplayback?id=vision&expire=9999999999"
        val rangeCalls = ConcurrentHashMap<String, AtomicInteger>()
        var visionSawVisitorHeader = false

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val urlStr = req.url.toString()
                if (urlStr.startsWith("https://music.youtube.com/")) {
                    // Simulate a stalled music.youtube.com connection (1.8s)
                    Thread.sleep(1_800)
                    return@Interceptor jsonResponse(req, 504, "{}")
                }
                if (urlStr.contains("sw.js_data")) {
                    return@Interceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(")]}'\n[\"CgtFastVisitor123\"]".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                if (urlStr.contains("googlevideo.com")) {
                    val range = req.header("Range").orEmpty()
                    rangeCalls.computeIfAbsent(range) { AtomicInteger(0) }.incrementAndGet()
                    return@Interceptor bytesResponse(req, 206)
                }
                when (req.header("X-Youtube-Client-Name")) {
                    "28" -> jsonResponse(
                        req,
                        200,
                        playerRejectedJson("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot")
                    )
                    "101" -> {
                        visionSawVisitorHeader = req.header("X-Goog-Visitor-Id") == "CgtFastVisitor123"
                        jsonResponse(req, 200, playerOkJson(visionUrl))
                    }
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()

        val client = InnerTubeClient(okHttpClient = fakeClient, streamScriptSolver = null)
        val startedAtMs = System.currentTimeMillis()
        val resolved = client.resolveStream("BmRX2g6-iQI", AudioQualityPreference.HIGH)
        val elapsedMs = System.currentTimeMillis() - startedAtMs

        assertNotNull(resolved)
        assertEquals(visionUrl, resolved?.url)
        assertEquals("OPUS", resolved?.codec)
        assertTrue("VISIONOS must receive X-Goog-Visitor-Id on first attempt", visionSawVisitorHeader)
        assertNull(client.getLastResolveFailureReason("BmRX2g6-iQI"))
        assertEquals(1, rangeCalls["bytes=0-1023"]?.get())
        assertEquals(1, rangeCalls["bytes=1048576-1049599"]?.get())
        assertTrue("Expected fast hedged resolution (<1500ms), took ${elapsedMs}ms", elapsedMs < 1_500L)
    }

    @Test
    fun resolveStream_rejectsUrlFailingOneMegabyteProbeAndFallsBackToIos() = runTest {
        val blockedAt1MbUrl = "https://rr1.googlevideo.com/videoplayback?id=blocked1mb&expire=9999999999"
        val healthyIosUrl = "https://rr2.googlevideo.com/videoplayback?id=iosok&expire=9999999999"
        val totalRequests = AtomicInteger(0)

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                totalRequests.incrementAndGet()
                val req = chain.request()
                val urlStr = req.url.toString()
                if (urlStr.contains("sw.js_data")) {
                    return@Interceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(")]}'\n[\"CgtVisitor123\"]".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                if (urlStr.startsWith("https://music.youtube.com/")) {
                    return@Interceptor jsonResponse(req, 500, "{}")
                }
                if (urlStr.contains("id=blocked1mb")) {
                    val code = if (req.header("Range") == "bytes=0-1023") 206 else 403
                    return@Interceptor bytesResponse(req, code)
                }
                if (urlStr.contains("id=iosok")) {
                    return@Interceptor bytesResponse(req, 206)
                }
                when (req.header("X-Youtube-Client-Name")) {
                    "28" -> jsonResponse(req, 200, playerOkJson(blockedAt1MbUrl))
                    "101" -> jsonResponse(req, 200, playerRejectedJson("UNPLAYABLE", "Not available"))
                    "3" -> jsonResponse(req, 200, playerRejectedJson("LOGIN_REQUIRED", "Sign in"))
                    "5" -> jsonResponse(req, 200, playerOkJson(healthyIosUrl, bitrate = 128_000))
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()

        val client = InnerTubeClient(okHttpClient = fakeClient, streamScriptSolver = null)
        val first = client.resolveStream("track403", AudioQualityPreference.HIGH)
        assertNotNull(first)
        assertEquals(healthyIosUrl, first?.url)

        val countAfterFirst = totalRequests.get()
        // Immediate cache hit within recent validation TTL must not trigger duplicate HTTP requests
        val second = client.resolveStream("track403", AudioQualityPreference.HIGH)
        assertNotNull(second)
        assertEquals(healthyIosUrl, second?.url)
        assertEquals(countAfterFirst, totalRequests.get())
    }

    @Test
    fun resolveStream_recordsFailureReasonWhenAllClientsReject() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val urlStr = req.url.toString()
                if (urlStr.contains("sw.js_data")) {
                    return@Interceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(")]}'\n[\"CgtBlocked123\"]".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                if (urlStr.startsWith("https://music.youtube.com/")) {
                    return@Interceptor jsonResponse(req, 404, "{}")
                }
                jsonResponse(req, 200, playerRejectedJson("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
            })
            .build()

        val client = InnerTubeClient(okHttpClient = fakeClient, streamScriptSolver = object : StreamScriptSolver {
            override suspend fun ensureBotGuardReady(visitorData: String, clientVersion: String, userAgent: String) = false
            override suspend fun mintPoToken(binding: String): String? = null
            override suspend fun decipherStreams(
                playerJsUrl: String,
                playerJsContent: String?,
                sigChallenges: List<String>,
                nChallenges: List<String>,
                userAgent: String
            ): DecipheredStreamParams? = null
        })

        val result = client.resolveStream("blockedTrack", AudioQualityPreference.HIGH)
        assertNull(result)
        val reason = client.getLastResolveFailureReason("blockedTrack")
        assertNotNull(reason)
        assertTrue(reason!!.contains("LOGIN_REQUIRED"))
    }
}
