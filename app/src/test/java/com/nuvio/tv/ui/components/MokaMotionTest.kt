package com.nuvio.tv.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MokaMotionTest {
    @Test
    fun introTraversesTheOriginalTimelineInOneAndAHalfSeconds() {
        assertEquals(1500, MOKA_RUN_MS)
        assertEquals(0f, mokaIntroSeconds(0L), 0f)
        assertEquals(1.525f, mokaIntroSeconds(750L), 0.00001f)
        assertEquals(3.05f, mokaIntroSeconds(1500L), 0f)
        for (ms in 1L..1500L) {
            assertTrue(mokaIntroSeconds(ms) > mokaIntroSeconds(ms - 1L))
        }
    }

    @Test
    fun lateFrameHoldsTheFinalPose() {
        assertEquals(0f, mokaIntroSeconds(-1L), 0f)
        assertEquals(3.05f, mokaIntroSeconds(1517L), 0f)
        assertEquals(3.05f, mokaIntroSeconds(Long.MAX_VALUE), 0f)
    }
}
