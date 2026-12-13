package org.melos.music

import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.EqualizerBand
import org.melos.music.core.model.EqualizerConfig
import org.melos.music.core.model.MelosPlaybackState
import org.melos.music.core.model.Track
import org.melos.music.ui.screens.equalizer.EqualizerScreen
import org.melos.music.ui.screens.nowplaying.NowPlayingScreen
import org.melos.music.ui.screens.queue.QueueScreen
import org.melos.music.ui.theme.MelosTheme

@RunWith(AndroidJUnit4::class)
class MelosUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainNavigationTabs_switchBetweenCoreScreens() {
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Search").performClick()
        composeRule.onNodeWithText("On Device").assertIsDisplayed()

        composeRule.onNodeWithText("Library").performClick()
        composeRule.onNodeWithText("Tracks").assertIsDisplayed()

        composeRule.onNodeWithText("Radio").performClick()
        composeRule.onNodeWithText("All").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Tools & Sync").assertIsDisplayed()
    }

    @Test
    fun settingsSwitches_exposeAccessibleSemanticsWithoutNafNodes() {
        composeRule.onNodeWithText("Settings").performClick()

        val sponsorBlockSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
            .and(hasContentDescription("SponsorBlock Segment Skipping"))
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(sponsorBlockSwitch)
        composeRule.onNode(sponsorBlockSwitch).assertIsDisplayed()

        val oledSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
            .and(hasContentDescription("Pure OLED Black Theme"))
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(oledSwitch)
        composeRule.onNode(oledSwitch).assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class MelosScreenComponentUiTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun nowPlaying_deduplicatesStreamBadgeAndShowsRetryErrorBanner() {
        var retried = false
        val unresolvedTrack = Track(
            id = "yt_demo",
            title = "Demo Song",
            artist = "Demo Artist",
            album = "",
            durationMs = 180_000L,
            mediaUri = Uri.parse("melos://yt/demo"),
            sourceType = AudioSourceType.ONLINE_STREAM,
            externalId = "demo",
            canDownload = true,
            audioQuality = AudioQuality(format = "Stream", bitrateBps = 0)
        )

        rule.setContent {
            MelosTheme(darkTheme = true) {
                NowPlayingScreen(
                    playbackState = MelosPlaybackState(
                        currentTrack = unresolvedTrack,
                        errorMessage = "YouTube blocked guest playback for this track."
                    ),
                    onPlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onDownloadTrack = {},
                    onAddToPlaylist = {},
                    onSetPlaybackSpeed = {},
                    onSetPitch = {},
                    onSetSleepTimer = {},
                    onCancelSleepTimer = {},
                    onSetAbRepeatA = {},
                    onSetAbRepeatB = {},
                    onOpenLyrics = {},
                    onOpenEqualizer = {},
                    onOpenQueue = {},
                    onOpenArtist = { _, _ -> },
                    onRetryPlayback = { retried = true },
                    onBack = {}
                )
            }
        }

        // Only one "Stream" badge must appear (no duplicate "Stream" + "Stream")
        rule.onAllNodesWithText("Stream").assertCountEquals(1)
        rule.onNodeWithText("Retry").performScrollTo().performClick()
        assertEquals(true, retried)
    }

    @Test
    fun equalizerAndQueue_exposeMoveControlsAndSwitchLabel() {
        var movedPair: Pair<Int, Int>? = null
        val t1 = Track(
            id = "1",
            title = "First",
            artist = "A",
            durationMs = 120_000L,
            mediaUri = Uri.EMPTY,
            sourceType = AudioSourceType.LOCAL_STORAGE
        )
        val t2 = Track(
            id = "2",
            title = "Second",
            artist = "B",
            durationMs = 120_000L,
            mediaUri = Uri.EMPTY,
            sourceType = AudioSourceType.LOCAL_STORAGE
        )

        rule.setContent {
            MelosTheme(darkTheme = true) {
                QueueScreen(
                    playbackState = MelosPlaybackState(
                        currentTrack = t1,
                        queue = listOf(t1, t2),
                        queueIndex = 0
                    ),
                    onSelectTrack = { _, _ -> },
                    onMoveItem = { from, to -> movedPair = from to to },
                    onRemoveAt = {},
                    onClearQueue = {},
                    onToggleFavorite = {},
                    onAddToPlaylist = {},
                    onBack = {}
                )
            }
        }

        rule.onNodeWithContentDescription("Move up").performClick()
        assertEquals(1 to 0, movedPair)
    }

    @Test
    fun equalizerSwitch_exposesAccessibleContentDescription() {
        var enabledState = false
        rule.setContent {
            MelosTheme(darkTheme = true) {
                EqualizerScreen(
                    config = EqualizerConfig(
                        isEnabled = enabledState,
                        bands = listOf(
                            EqualizerBand(
                                index = 0,
                                centerFrequencyHz = 60,
                                gainMilliBels = 0,
                                minGainMilliBels = -1500,
                                maxGainMilliBels = 1500
                            )
                        )
                    ),
                    onToggleEnabled = { enabledState = it },
                    onSelectPreset = {},
                    onBandGainChanged = { _, _ -> },
                    onBassBoostChanged = {},
                    onVirtualizerChanged = {},
                    onBack = {}
                )
            }
        }
        rule.onNodeWithContentDescription("Enable Equalizer").assertIsDisplayed().performClick()
        assertEquals(true, enabledState)
    }

    @Test
    fun nowPlaying_showsLoadingStreamStateWhileConnectingAtZeroPosition() {
        val loadingTrack = Track(
            id = "yt_BmRX2g6-iQI",
            title = "Radhimaa",
            artist = "Sai Abhyankkar",
            album = "Think Indie",
            durationMs = 260_000L,
            mediaUri = Uri.parse("melos://yt/BmRX2g6-iQI"),
            sourceType = AudioSourceType.ONLINE_STREAM,
            externalId = "BmRX2g6-iQI"
        )

        rule.setContent {
            MelosTheme(darkTheme = true) {
                NowPlayingScreen(
                    playbackState = MelosPlaybackState(
                        currentTrack = loadingTrack,
                        isPlaying = true,
                        isBuffering = true,
                        currentPositionMs = 0L
                    ),
                    onPlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekTo = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onDownloadTrack = {},
                    onAddToPlaylist = {},
                    onSetPlaybackSpeed = {},
                    onSetPitch = {},
                    onSetSleepTimer = {},
                    onCancelSleepTimer = {},
                    onSetAbRepeatA = {},
                    onSetAbRepeatB = {},
                    onOpenLyrics = {},
                    onOpenEqualizer = {},
                    onOpenQueue = {},
                    onOpenArtist = { _, _ -> },
                    onBack = {}
                )
            }
        }

        rule.onNodeWithText("Loading stream…").assertIsDisplayed()
        rule.onNodeWithContentDescription("Loading stream").assertIsDisplayed()
    }
}
