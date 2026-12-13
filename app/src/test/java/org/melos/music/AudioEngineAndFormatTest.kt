package org.melos.music

import android.net.Uri
import androidx.media3.common.PlaybackException
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Track
import org.melos.music.core.scanner.MediaStoreScanner
import java.io.IOException

class AudioEngineAndFormatTest {

    private val dummyUri: Uri = mockk(relaxed = true)

    @Test
    fun buildUserFriendlyErrorMessage_unwrapsSourceErrorWrapperToRevealBotCheck() {
        val rootCause = IOException("Sign in to confirm you’re not a bot")
        val middleCause = RuntimeException("Loader error", rootCause)
        val topError = RuntimeException("Source error", middleCause)

        val msg = MelosAudioEngine.buildUserFriendlyErrorMessage(
            causes = listOf(topError, middleCause, rootCause),
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            localizedMessage = "Source error",
            track = Track(
                id = "yt_abc",
                title = "Sample Track",
                artist = "Artist",
                album = "",
                durationMs = 180_000L,
                mediaUri = dummyUri,
                sourceType = AudioSourceType.ONLINE_STREAM,
                externalId = "abc"
            )
        )

        assertTrue(msg.contains("bot check", ignoreCase = true))
    }

    @Test
    fun buildUserFriendlyErrorMessage_returnsRadioFriendlyMessageOnRadioFailure() {
        val msg = MelosAudioEngine.buildUserFriendlyErrorMessage(
            causes = listOf(IOException("Timeout")),
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            localizedMessage = "Source error",
            track = Track(
                id = "radio_1",
                title = "FM",
                artist = "US",
                album = "Radio",
                durationMs = 0L,
                mediaUri = dummyUri,
                sourceType = AudioSourceType.INTERNET_RADIO,
                isLive = true
            )
        )

        assertTrue(msg.contains("Radio stream", ignoreCase = true))
    }

    @Test
    fun estimateBitrateBps_handlesShortClipsWithoutDivideByZero() {
        assertEquals(320_000, MediaStoreScanner.estimateBitrateBps(100_000L, 0L))
        assertEquals(320_000, MediaStoreScanner.estimateBitrateBps(50_000L, 50L))
        assertEquals(1_600_000, MediaStoreScanner.estimateBitrateBps(100_000L, 500L))
        assertEquals(320_000, MediaStoreScanner.estimateBitrateBps(4_000_000L, 100_000L))
    }
}
