package org.melos.music

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.melos.music.core.common.TimeUtils

class TimeUtilsTest {

    @Test
    fun formatDuration_zeroOrNegative_returnsZeroTime() {
        assertThat(TimeUtils.formatDuration(0L)).isEqualTo("0:00")
        assertThat(TimeUtils.formatDuration(-5000L)).isEqualTo("0:00")
    }

    @Test
    fun formatDuration_secondsOnly_returnsZeroMinutesAndSeconds() {
        assertThat(TimeUtils.formatDuration(45000L)).isEqualTo("0:45")
        assertThat(TimeUtils.formatDuration(9000L)).isEqualTo("0:09")
    }

    @Test
    fun formatDuration_minutesAndSeconds_formatsCorrectly() {
        assertThat(TimeUtils.formatDuration(225000L)).isEqualTo("3:45")
        assertThat(TimeUtils.formatDuration(600000L)).isEqualTo("10:00")
    }

    @Test
    fun formatDuration_overAnHour_includesHours() {
        // 1 hour, 15 minutes, 30 seconds = 4530000 ms
        assertThat(TimeUtils.formatDuration(4530000L)).isEqualTo("1:15:30")
    }
}
