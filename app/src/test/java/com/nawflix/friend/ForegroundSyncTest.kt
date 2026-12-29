package com.nawflix.friend

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundSyncTest {
    @Test fun automaticRefreshKeepsEachTabDeadlineAcrossPauseAndResume() {
        for ((tab, period) in mapOf("Amis" to 8L, "Soirée" to 8L, "Profil" to 20L,
            "Groupes" to 6L, "Activité" to 40L, "Ajouter" to 90L)) {
            assertEquals(false, friendRefreshDue(tab, period - 1))
            assertEquals(true, friendRefreshDue(tab, period))
            assertEquals(true, friendRefreshDue(tab, period + 120))
        }
    }

    @Test fun playlistsAndExtensionsWaitBeforeReadingAndResumeWithoutPollingDelay() = runTest {
        val foreground = FriendPresence.foreground
        val previous = foreground.value
        val status = cloudStatus.value
        var lists = 0
        var extensions = 0
        foreground.value = false
        val a = launch {
            syncPlaylists(
                profile = { lists++; null }, token = { error("No account") },
                client = { _, _ -> error("No network") },
                read = { _, _ -> error("No account") },
                commit = { _, _, _, _ -> error("No account") }
            )
        }
        val b = launch {
            syncExtensions(
                profile = { extensions++; null }, token = { error("No account") },
                client = { _, _ -> error("No network") },
                read = { error("No account") },
                commit = { _, _, _ -> error("No account") }
            )
        }
        try {
            advanceTimeBy(60_000)
            assertEquals(0, lists)
            assertEquals(0, extensions)
            foreground.value = true
            runCurrent()
            assertEquals(1, lists)
            assertEquals(1, extensions)
            foreground.value = false
            advanceTimeBy(60_000)
            assertEquals(1, lists)
            assertEquals(1, extensions)
            a.cancelAndJoin()
            foreground.value = true
            runCurrent()
            assertEquals(1, lists)
            assertEquals(2, extensions)
        } finally {
            a.cancelAndJoin()
            b.cancelAndJoin()
            foreground.value = previous
            cloudStatus.value = status
        }
    }
}
