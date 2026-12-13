package org.melos.music.core.sync

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Clean-room cryptographic primitives for PIN-paired LAN library sync:
 * - RFC 5054 2048-bit SRP-6a PIN pairing (never transmits the PIN over the network)
 * - HKDF-SHA256 key derivation
 * - GZIP + AES-256-GCM authenticated payload sealing with decompression bomb cap
 */
object SyncCrypto {

    const val MAX_SYNC_BYTES = 32 * 1024 * 1024

    // RFC 5054 Appendix A.3 (2048-bit MODP Group 14)
    private val PRIME_N = BigInteger(
        "AC6BDB41324A9A9BF166DE5E1389582FAF72B6651987EE07FC319294" +
            "3DB56050A37329CBB4A099ED8193E0757767A13DD52312AB4B03310D" +
            "CD7F48A9DA04FD50E8083969EDB767B0CF6095179A163AB3661A05FB" +
            "D5FAAAE82918A9962F0B93B855F97993EC975EEAA80D740ADBF4FF74" +
            "7359D041D5C33EA71D281E446B14773BCA97B43A23FB801676BD207A" +
            "436C6481F1D2B9078717461A5B9D32E688F87748544523B524B0D57D" +
            "5EA77A2775D2ECFA032CFBDBF52FB3786160279004E57AE6AF874E73" +
            "03CE53299CCC041C7BC308D82A5698F3A8D0C38271AE35F8E9DBFBB6" +
            "94B5C803D89F7AE435DE236D525F54759B65E372FCD68EF20FA7111F" +
            "9E4AFF73",
        16
    )
    private val GENERATOR = BigInteger.valueOf(2L)
    private const val N_BYTES = 256
    private val random = SecureRandom()

    fun generateSixDigitPin(): String =
        random.nextInt(1_000_000).toString().padLeftZero(6)

    fun sha256(vararg parts: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEach { digest.update(it) }
        return digest.digest()
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val okm = ByteArrayOutputStream()
        var previous = ByteArray(0)
        var counter = 1
        while (okm.size() < length) {
            mac.reset()
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            previous = mac.doFinal()
            okm.write(previous)
            counter++
        }
        return okm.toByteArray().copyOf(length)
    }

    private fun padBigInt(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val unsigned = if (raw.isNotEmpty() && raw[0].toInt() == 0) raw.copyOfRange(1, raw.size) else raw
        if (unsigned.size == N_BYTES) return unsigned
        if (unsigned.size > N_BYTES) return unsigned.copyOfRange(unsigned.size - N_BYTES, unsigned.size)
        return ByteArray(N_BYTES - unsigned.size) + unsigned
    }

    private fun positiveMod(bytes: ByteArray): BigInteger = BigInteger(1, bytes).mod(PRIME_N)

    private fun computeMultiplierK(): BigInteger =
        positiveMod(sha256(padBigInt(PRIME_N), padBigInt(GENERATOR)))

    private fun computeUserHashX(salt: ByteArray, identity: String, pin: String): BigInteger {
        val inner = sha256("$identity:$pin".toByteArray(Charsets.UTF_8))
        return positiveMod(sha256(salt, inner))
    }

    class SrpServerSession private constructor(
        val pin: String,
        val context: String,
        val expiresAtMs: Long,
        private val salt: ByteArray,
        private val verifier: BigInteger,
        private val bPrivate: BigInteger,
        private val bPublic: BigInteger
    ) {
        private var consumed = false

        fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs

        fun challengeJson(): JSONObject = JSONObject()
            .put("publicKey", Base64.getEncoder().encodeToString(bPublic.toByteArray()))
            .put("salt", Base64.getEncoder().encodeToString(salt))

        fun verifyClientAndDeriveSecret(
            clientPublicB64: String,
            clientProofB64: String,
            nowMs: Long = System.currentTimeMillis()
        ): Pair<String, String> {
            check(!isExpired(nowMs)) { "Pairing session expired" }
            check(!consumed) { "Pairing challenge already consumed" }
            consumed = true

            val aPublic = BigInteger(1, Base64.getDecoder().decode(clientPublicB64))
            require(aPublic.mod(PRIME_N) != BigInteger.ZERO) { "Invalid SRP client key" }

            val clientProof = Base64.getDecoder().decode(clientProofB64)
            val u = positiveMod(sha256(padBigInt(aPublic), padBigInt(bPublic)))
            require(u != BigInteger.ZERO) { "Invalid SRP u" }

            val sSecret = (aPublic * verifier.modPow(u, PRIME_N)).modPow(bPrivate, PRIME_N)
            val kSession = sha256(padBigInt(sSecret))

            val expectedM1 = sha256(
                xor(sha256(padBigInt(PRIME_N)), sha256(padBigInt(GENERATOR))),
                sha256(context.toByteArray(Charsets.UTF_8)),
                salt,
                padBigInt(aPublic),
                padBigInt(bPublic),
                kSession
            )
            require(MessageDigest.isEqual(clientProof, expectedM1)) { "Incorrect PIN" }

            val m2 = sha256(padBigInt(aPublic), clientProof, kSession)
            val derivedSecret = hkdfSha256(
                ikm = kSession,
                salt = context.toByteArray(Charsets.UTF_8),
                info = "Melos PIN sync v1".toByteArray(Charsets.UTF_8),
                length = 32
            )
            return Base64.getUrlEncoder().withoutPadding().encodeToString(derivedSecret) to
                Base64.getEncoder().encodeToString(m2)
        }

        companion object {
            const val DEFAULT_PAIRING_TTL_MS = 120_000L

            fun create(context: String, ttlMs: Long = DEFAULT_PAIRING_TTL_MS): SrpServerSession {
                val pin = generateSixDigitPin()
                val salt = ByteArray(16).also { random.nextBytes(it) }
                val x = computeUserHashX(salt, context, pin)
                val verifier = GENERATOR.modPow(x, PRIME_N)
                val k = computeMultiplierK()
                val bPrivate = BigInteger(256, random)
                val bPublic = (k * verifier + GENERATOR.modPow(bPrivate, PRIME_N)).mod(PRIME_N)
                val expiresAt = System.currentTimeMillis() + ttlMs
                return SrpServerSession(pin, context, expiresAt, salt, verifier, bPrivate, bPublic)
            }
        }
    }

    class SrpClientSession private constructor(
        private val context: String,
        private val salt: ByteArray,
        private val aPublic: BigInteger,
        private val bPublic: BigInteger,
        private val kSession: ByteArray,
        private val clientProof: ByteArray
    ) {
        fun proofJson(): JSONObject = JSONObject()
            .put("publicKey", Base64.getEncoder().encodeToString(aPublic.toByteArray()))
            .put("verifier", Base64.getEncoder().encodeToString(clientProof))

        fun verifyServerAndDeriveSecret(serverProofB64: String): String {
            val serverProof = Base64.getDecoder().decode(serverProofB64)
            val expectedM2 = sha256(padBigInt(aPublic), clientProof, kSession)
            require(MessageDigest.isEqual(serverProof, expectedM2)) { "Server PIN verification mismatch" }

            val derivedSecret = hkdfSha256(
                ikm = kSession,
                salt = context.toByteArray(Charsets.UTF_8),
                info = "Melos PIN sync v1".toByteArray(Charsets.UTF_8),
                length = 32
            )
            return Base64.getUrlEncoder().withoutPadding().encodeToString(derivedSecret)
        }

        companion object {
            fun create(challenge: JSONObject, context: String, pin: String): SrpClientSession {
                require(Regex("^\\d{6}$").matches(pin)) { "PIN must be 6 digits" }
                val bPublic = BigInteger(1, Base64.getDecoder().decode(challenge.getString("publicKey")))
                require(bPublic.mod(PRIME_N) != BigInteger.ZERO) { "Invalid SRP server key" }
                val salt = Base64.getDecoder().decode(challenge.getString("salt"))

                val aPrivate = BigInteger(256, random)
                val aPublic = GENERATOR.modPow(aPrivate, PRIME_N)
                val u = positiveMod(sha256(padBigInt(aPublic), padBigInt(bPublic)))
                val x = computeUserHashX(salt, context, pin)
                val k = computeMultiplierK()
                val base = (bPublic - (k * GENERATOR.modPow(x, PRIME_N)).mod(PRIME_N)).mod(PRIME_N)
                val exp = aPrivate + (u * x)
                val sSecret = base.modPow(exp, PRIME_N)
                val kSession = sha256(padBigInt(sSecret))

                val clientProof = sha256(
                    xor(sha256(padBigInt(PRIME_N)), sha256(padBigInt(GENERATOR))),
                    sha256(context.toByteArray(Charsets.UTF_8)),
                    salt,
                    padBigInt(aPublic),
                    padBigInt(bPublic),
                    kSession
                )
                return SrpClientSession(context, salt, aPublic, bPublic, kSession, clientProof)
            }
        }
    }

    fun sealJson(secretBase64Url: String, payload: JSONObject, context: String): JSONObject {
        val clear = payload.toString().toByteArray(Charsets.UTF_8)
        require(clear.size <= MAX_SYNC_BYTES) { "Sync payload exceeds 32 MB limit" }

        val compressed = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(clear) }
            bos.toByteArray()
        }

        val keyBytes = Base64.getUrlDecoder().decode(secretBase64Url)
        val nonce = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD("melos-sync:$context".toByteArray(Charsets.UTF_8))
        val encryptedWithTag = cipher.doFinal(compressed)

        return JSONObject()
            .put("nonce", Base64.getEncoder().encodeToString(nonce))
            .put("payload", Base64.getEncoder().encodeToString(encryptedWithTag))
    }

    fun openJson(secretBase64Url: String, sealedBox: JSONObject, context: String): JSONObject {
        val nonce = Base64.getDecoder().decode(sealedBox.getString("nonce"))
        require(nonce.size == 12) { "Invalid GCM nonce" }
        val encryptedWithTag = Base64.getDecoder().decode(sealedBox.getString("payload"))
        val keyBytes = Base64.getUrlDecoder().decode(secretBase64Url)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD("melos-sync:$context".toByteArray(Charsets.UTF_8))
        val compressed = cipher.doFinal(encryptedWithTag)

        val decompressed = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzipIn ->
            val buf = ByteArray(8192)
            var read: Int
            while (gzipIn.read(buf).also { read = it } != -1) {
                decompressed.write(buf, 0, read)
                require(decompressed.size() <= MAX_SYNC_BYTES) { "Decompressed sync payload exceeds cap" }
            }
        }
        return JSONObject(String(decompressed.toByteArray(), Charsets.UTF_8))
    }

    private fun xor(a: ByteArray, b: ByteArray): ByteArray {
        val len = minOf(a.size, b.size)
        return ByteArray(len) { idx -> (a[idx].toInt() xor b[idx].toInt()).toByte() }
    }

    private fun String.padLeftZero(length: Int): String = padStart(length, '0')
}
