package org.melos.music

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.backup.BackupRestoreManager
import org.melos.music.core.model.SyncCategory
import org.melos.music.core.sync.LanHttpWire
import org.melos.music.core.sync.SyncCrypto
import org.melos.music.core.sync.SyncMergeEngine
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream

class SyncAndBackupTest {

    @Test
    fun srp6aPairingAndAesGcmRoundTrip_succeedWithCorrectPinAndFailOnTamper() {
        val contextStr = "deviceA:deviceB"
        val server = SyncCrypto.SrpServerSession.create(contextStr)
        val challenge = server.challengeJson()

        val client = SyncCrypto.SrpClientSession.create(challenge, contextStr, server.pin)
        val clientProof = client.proofJson()

        val (serverSecret, serverProof) = server.verifyClientAndDeriveSecret(
            clientProof.getString("publicKey"),
            clientProof.getString("verifier")
        )
        val clientSecret = client.verifyServerAndDeriveSecret(serverProof)
        assertEquals(serverSecret, clientSecret)

        val payload = JSONObject().put("hello", "melos").put("count", 42)
        val sealed = SyncCrypto.sealJson(clientSecret, payload, contextStr)
        val opened = SyncCrypto.openJson(serverSecret, sealed, contextStr)
        assertEquals("melos", opened.getString("hello"))
        assertEquals(42, opened.getInt("count"))

        // Wrong context must fail AAD authentication
        val wrongContextFailed = runCatching {
            SyncCrypto.openJson(serverSecret, sealed, "wrong:context")
        }.isFailure
        assertTrue(wrongContextFailed)
    }

    @Test
    fun srp6aPairing_rejectsWrongPin() {
        val contextStr = "d1:d2"
        val server = SyncCrypto.SrpServerSession.create(contextStr)
        val wrongPin = if (server.pin == "000000") "111111" else "000000"
        val client = SyncCrypto.SrpClientSession.create(server.challengeJson(), contextStr, wrongPin)
        val proof = client.proofJson()

        val failed = runCatching {
            server.verifyClientAndDeriveSecret(proof.getString("publicKey"), proof.getString("verifier"))
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun syncMergeEngine_resolvesLamportClocksAndAggregatesRecapMonth() {
        val local = SyncMergeEngine.SyncDocument(
            clock = 5L,
            records = linkedMapOf(
                "fav:1" to SyncMergeEngine.SyncCell("fav:1", "favoriteTrack", 4L, "devA", false, JSONObject().put("id", "1")),
                "recap:2026-05" to SyncMergeEngine.SyncCell(
                    key = "recap:2026-05",
                    kind = "recapMonth",
                    clock = 4L,
                    deviceId = "devA",
                    deleted = false,
                    payload = JSONObject()
                        .put("monthKey", "2026-05")
                        .put("totalSeconds", 300L)
                        .put("songs", JSONArray().put(JSONObject().put("trackId", "t1").put("playCount", 4).put("totalSeconds", 300L).put("lastPlayedMs", 10L)))
                )
            )
        )
        val remote = SyncMergeEngine.SyncDocument(
            clock = 7L,
            records = linkedMapOf(
                "fav:1" to SyncMergeEngine.SyncCell("fav:1", "favoriteTrack", 6L, "devB", true, JSONObject().put("id", "1")),
                "pl:abc" to SyncMergeEngine.SyncCell("pl:abc", "playlist", 7L, "devB", false, JSONObject().put("name", "Road")),
                "recap:2026-05" to SyncMergeEngine.SyncCell(
                    key = "recap:2026-05",
                    kind = "recapMonth",
                    clock = 3L,
                    deviceId = "devB",
                    deleted = false,
                    payload = JSONObject()
                        .put("monthKey", "2026-05")
                        .put("totalSeconds", 420L)
                        .put(
                            "songs",
                            JSONArray()
                                .put(JSONObject().put("trackId", "t1").put("playCount", 6).put("totalSeconds", 420L).put("lastPlayedMs", 20L))
                                .put(JSONObject().put("trackId", "t2").put("playCount", 2).put("totalSeconds", 120L).put("lastPlayedMs", 15L))
                        )
                )
            )
        )

        val merged = SyncMergeEngine.merge(local, remote)
        assertEquals(7L, merged.clock)
        assertTrue(merged.records["fav:1"]!!.deleted)
        assertEquals("Road", merged.records["pl:abc"]!!.payload.getString("name"))

        val mergedRecap = merged.records["recap:2026-05"]!!.payload
        assertEquals(420L, mergedRecap.getLong("totalSeconds"))
        assertEquals(2, mergedRecap.getJSONArray("songs").length())

        val filtered = merged.selectCategories(setOf(SyncCategory.PLAYLISTS))
        assertTrue(filtered.records.containsKey("pl:abc"))
        assertFalse(filtered.records.containsKey("fav:1"))
    }

    @Test
    fun validateBackupJson_checksSchemaVersionAndRequiredFields() {
        val valid = """{"app":"Melos","schemaVersion":1,"tracks":[],"playlists":[]}"""
        assertNotNull(BackupRestoreManager.validateBackupJson(valid))

        assertNull(BackupRestoreManager.validateBackupJson("""{"app":"Other","schemaVersion":1,"tracks":[]}"""))
        assertNull(BackupRestoreManager.validateBackupJson("""{"app":"Melos","schemaVersion":99,"tracks":[]}"""))
        assertNull(BackupRestoreManager.validateBackupJson("""{"app":"Melos","schemaVersion":1}"""))
        assertNull(BackupRestoreManager.validateBackupJson("not-json"))
    }

    @Test
    fun srp6aPairing_rejectsExpiredSession() {
        val contextStr = "d1:d2"
        val expiredSession = SyncCrypto.SrpServerSession.create(contextStr, ttlMs = -1000L)
        assertTrue(expiredSession.isExpired())
        val client = SyncCrypto.SrpClientSession.create(expiredSession.challengeJson(), contextStr, expiredSession.pin)
        val proof = client.proofJson()

        val err = runCatching {
            expiredSession.verifyClientAndDeriveSecret(proof.getString("publicKey"), proof.getString("verifier"))
        }.exceptionOrNull()
        assertNotNull(err)
        assertTrue(err!!.message!!.contains("expired", ignoreCase = true))
    }

    @Test
    fun lanHttpWire_rejectsNegativeOrOversizedContentLengthAndParsesValidPost() {
        val negativeReq = "POST /sync HTTP/1.1\r\nContent-Length: -5\r\n\r\n".toByteArray(Charsets.US_ASCII)
        assertNull(LanHttpWire.readHttpRequest(BufferedInputStream(ByteArrayInputStream(negativeReq))))

        val giantReq = "POST /sync HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n{}".toByteArray(Charsets.US_ASCII)
        assertNull(LanHttpWire.readHttpRequest(BufferedInputStream(ByteArrayInputStream(giantReq))))

        val body = """{"ok":true}"""
        val validReq = (
            "POST /pair/start?x=1 HTTP/1.1\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body"
            ).toByteArray(Charsets.UTF_8)
        val parsed = LanHttpWire.readHttpRequest(BufferedInputStream(ByteArrayInputStream(validReq)))
        assertNotNull(parsed)
        assertEquals("POST", parsed!!.first)
        assertEquals("/pair/start", parsed.second)
        assertEquals(body, parsed.third)
    }
}
