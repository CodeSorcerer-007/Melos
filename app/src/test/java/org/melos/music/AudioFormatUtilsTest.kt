package org.melos.music

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.melos.music.core.common.AudioFormatUtils

class AudioFormatUtilsTest {

    @Test
    fun formatBitrate_validValues_formatsKbps() {
        assertThat(AudioFormatUtils.formatBitrate(320000)).isEqualTo("320 kbps")
        assertThat(AudioFormatUtils.formatBitrate(1411200)).isEqualTo("1411 kbps")
        assertThat(AudioFormatUtils.formatBitrate(0)).isEqualTo("Unknown")
    }

    @Test
    fun formatSampleRate_formatsKhzAccurately() {
        assertThat(AudioFormatUtils.formatSampleRate(44100)).isEqualTo("44.1 kHz")
        assertThat(AudioFormatUtils.formatSampleRate(48000)).isEqualTo("48 kHz")
        assertThat(AudioFormatUtils.formatSampleRate(96000)).isEqualTo("96 kHz")
        assertThat(AudioFormatUtils.formatSampleRate(192000)).isEqualTo("192 kHz")
    }

    @Test
    fun isHiRes_aboveThreshold_returnsTrue() {
        assertThat(AudioFormatUtils.isHiRes(48000, 24)).isTrue()
        assertThat(AudioFormatUtils.isHiRes(96000, 24)).isTrue()
        assertThat(AudioFormatUtils.isHiRes(192000, 24)).isTrue()
        // Standard CD quality (44.1 kHz, 16-bit) is not Hi-Res
        assertThat(AudioFormatUtils.isHiRes(44100, 16)).isFalse()
    }

    @Test
    fun isLossless_flacAndWav_returnsTrue() {
        assertThat(AudioFormatUtils.isLossless("audio/flac", "flac")).isTrue()
        assertThat(AudioFormatUtils.isLossless("audio/wav", "wav")).isTrue()
        assertThat(AudioFormatUtils.isLossless("audio/mpeg", "mp3")).isFalse()
        assertThat(AudioFormatUtils.isLossless("audio/mp4", "m4a")).isFalse()
    }
}
