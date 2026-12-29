package com.nuvio.tv.ui.screens.home

import coil3.decode.DataSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTintTest {
    @Test fun onlyOpaqueMemoryCacheHitsCanSkipTheFillImmediately() {
        assertTrue(coversHomeUnderlayImmediately(DataSource.MEMORY_CACHE, hasAlpha = false))
        assertFalse(coversHomeUnderlayImmediately(DataSource.MEMORY_CACHE, hasAlpha = true))
        assertFalse(coversHomeUnderlayImmediately(DataSource.MEMORY_CACHE, hasAlpha = null))
        for (source in listOf(DataSource.MEMORY, DataSource.DISK, DataSource.NETWORK)) {
            assertFalse(coversHomeUnderlayImmediately(source, hasAlpha = false))
        }
    }

    @Test fun opaqueArtworkCoversTheTintOnlyAtFullOpacity() {
        for (pastHero in listOf(false, true)) {
            // The scroll threshold can change before the fade starts or ends.
            assertFalse(needsHomeTint(false, pastHero, opaque = true, dimmed = false))
            assertTrue(needsHomeTint(false, pastHero, opaque = true, dimmed = true))
        }
    }

    @Test fun loadingCrossfadeAndTransparentImagesKeepTheirUnderlay() {
        assertTrue(needsHomeTint(false, false, opaque = false, dimmed = false))
        assertTrue(needsHomeTint(false, true, opaque = false, dimmed = true))
    }

    @Test fun potatoOnlyPaintsTintWhenArtworkIsHidden() {
        for (opaque in listOf(false, true)) {
            assertFalse(needsHomeTint(true, false, opaque, dimmed = false))
            assertTrue(needsHomeTint(true, true, opaque, dimmed = false))
        }
    }
}
