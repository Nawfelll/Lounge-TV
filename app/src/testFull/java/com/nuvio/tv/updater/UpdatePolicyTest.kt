package com.nuvio.tv.updater

import com.nuvio.tv.updater.model.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val idle = UpdateUiState(autoInstallSupported = false)
    private val lastCheck = 1234L
    private val due = lastCheck + 21_600_000L

    @Test
    fun rechecksAtSixHoursLikeThePhone() {
        assertFalse(shouldCheckOnReturn(idle, lastCheck, lastCheck - 1))
        assertFalse(shouldCheckOnReturn(idle, lastCheck, due - 1))
        assertTrue(shouldCheckOnReturn(idle, lastCheck, due))
        assertTrue(shouldCheckOnReturn(idle, lastCheck, due + 1))
    }

    @Test
    fun neverResetsAnActiveUpdateOnReturn() {
        for (state in listOf(
            idle.copy(updateBannerEnabled = false),
            idle.copy(isChecking = true),
            idle.copy(showBanner = true),
            idle.copy(isDownloading = true),
            idle.copy(showUnknownSourcesDialog = true),
            idle.copy(downloadedApkPath = "ready.apk")
        )) {
            assertFalse(shouldCheckOnReturn(state, lastCheck, due + 1))
        }
    }

    @Test
    fun backgroundCompletionOffersInstallationWithoutOverridingUserChoices() {
        val release = AppUpdate("v3.0.7", "TV", "", null, "Lounge-3.0.7-Android-TV.apk", "url", null)
        val ready = idle.withBackgroundDownload(UpdateChannel.STABLE, release, "ready.apk", null)
        assertTrue(ready.showBanner)
        assertEquals("ready.apk", ready.downloadedApkPath)
        assertEquals(idle, idle.withBackgroundDownload(UpdateChannel.BETA, release, "ready.apk", null))
        assertEquals(idle, idle.withBackgroundDownload(UpdateChannel.STABLE, release, "ready.apk", release.tag))
        for (state in listOf(
            idle.copy(updateBannerEnabled = false),
            idle.copy(isDownloading = true),
            idle.copy(update = release, showBanner = false),
            ready
        )) {
            assertEquals(state, state.withBackgroundDownload(UpdateChannel.STABLE, release, "other.apk", null))
        }
    }

    @Test
    fun waitsForBothPlayersToExit() {
        assertTrue(blocksUpdates("player/movie", false))
        assertTrue(blocksUpdates("player/{id}?episode={episode}", true))
        assertTrue(blocksUpdates("home", true))
        assertTrue(blocksUpdates(null, true))
        assertFalse(blocksUpdates("home", false))
        assertFalse(blocksUpdates("settings/player/quality", false))
        assertFalse(blocksUpdates(null, false))
    }
}
