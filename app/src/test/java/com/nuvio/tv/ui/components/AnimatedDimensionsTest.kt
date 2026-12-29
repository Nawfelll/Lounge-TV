package com.nuvio.tv.ui.components

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Test

class AnimatedDimensionsTest {
    @Test
    fun fractionalWidthRoundsToPixelsAndRetainsHeightBounds() {
        val bounds = Constraints(minWidth = 12, maxWidth = 101, minHeight = 3, maxHeight = 70)
        assertEquals(bounds.copy(minWidth = 51, maxWidth = 51), bounds.fractionalWidth(0.5f))
        assertEquals(bounds.copy(maxWidth = 12), bounds.fractionalWidth(0f))
        assertEquals(bounds.copy(minWidth = 101), bounds.fractionalWidth(1.1f))
    }

    @Test
    fun noFillWhenWidthIsUnbounded() {
        val bounds = Constraints(minWidth = 8, maxHeight = 90)
        assertEquals(bounds, bounds.fractionalWidth(0.4f))
    }
}
