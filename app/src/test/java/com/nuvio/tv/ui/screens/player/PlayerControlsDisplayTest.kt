package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlsDisplayTest {
    @Test
    fun chapterCountdownKeepsWholeSecondsAndStopsAtZero() {
        assertEquals(2L, chapterRemainingSeconds(9_500L, 7_500L))
        assertEquals(1L, chapterRemainingSeconds(9_500L, 7_501L))
        assertEquals(0L, chapterRemainingSeconds(9_500L, 9_500L))
        assertEquals(0L, chapterRemainingSeconds(9_500L, 12_000L))
    }

    @Test
    fun vodLabelIgnoresBufferChangesAndFractionsOfASecond() {
        val start = PlaybackTimelineState(currentPosition = 59_000L, duration = 3_600_000L)
        val tick = start.copy(currentPosition = 59_999L, duration = 3_600_999L, bufferedPosition = 91_000L)
        assertEquals(start.timeLabel(), tick.timeLabel())
        assertEquals(PlayerTimeLabel(59L, 3_600L), tick.timeLabel())
        assertEquals(PlayerTimeLabel(60L, 3_600L), tick.copy(currentPosition = 60_000L).timeLabel())
        assertEquals(PlayerTimeLabel(0L, 0L), PlaybackTimelineState().timeLabel())
    }

    @Test
    fun liveLabelUsesWatchedTimeAndHidesDuration() {
        val live = PlaybackTimelineState(
            currentPosition = 500_000L, duration = 900_000L, isLive = true, watchedDurationMs = 12_999L
        )
        assertEquals(PlayerTimeLabel(12L, null), live.timeLabel())
        assertEquals(live.timeLabel(), live.copy(currentPosition = 0L, duration = 0L).timeLabel())
        assertEquals(PlayerTimeLabel(500L, 900L), live.copy(isLive = false).timeLabel())
    }

    @Test
    fun pulseOnlyRunsForAnUnfilledLogoOrVisibleFallbackTitle() {
        assertTrue(loadingPulseVisible(true, null, null))
        assertFalse(loadingPulseVisible(true, 0f, "Title"))
        assertFalse(loadingPulseVisible(true, 1f, null))
        assertTrue(loadingPulseVisible(false, 0.5f, "Title"))
        assertFalse(loadingPulseVisible(false, null, "  "))
        assertFalse(loadingPulseVisible(false, 0f, null))
    }
}
