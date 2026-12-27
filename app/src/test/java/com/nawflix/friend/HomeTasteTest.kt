package com.nawflix.friend

import com.nuvio.tv.domain.model.WatchedItem
import com.nuvio.tv.ui.screens.home.homeTaste
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class HomeTasteTest {
    private fun progress(percent: Int, duration: Long = 3600000, episode: Int? = null) =
        remoteMovie(buildJsonObject {
            put("parentMetaId","tt1234567")
            put("parentMetaType",if (episode == null) "movie" else "series")
            put("title","Test")
            put("durationMs",duration)
            put("lastPositionMs",duration * percent / 100)
            if (episode != null) { put("seasonNumber",2); put("episodeNumber",episode) }
        })!!

    @Test fun unfinishedAndErrorClipsAreExcludedButDoNotDriveTaste() {
        for (entry in listOf(progress(89),progress(100,30000))) {
            val result = homeTaste(emptyList(),emptyList(),HomeHistory(progress=listOf(entry)))
            assertTrue(result.seen.isEmpty())
            assertTrue("movie:tt1234567" in result.excluded)
        }
    }

    @Test fun completedDesktopMovieIsEnoughToStart() {
        val history = HomeHistory(progress=listOf(progress(90)),refused=setOf("movie:tt7654321"))
        val result = homeTaste(emptyList(),emptyList(),history)
        assertEquals("tt1234567",result.seen.single().id)
        assertTrue("movie:tt7654321" in result.excluded)
        assertTrue(homeTaste(emptyList(),emptyList(),HomeHistory()).excluded.isEmpty())
    }

    @Test fun twoScreensDoNotDoubleCountASingleEpisode() {
        val local = listOf(WatchedItem("tt1234567","series","Test",2,3,2000))
        val desktop = HomeHistory(progress=listOf(progress(95,episode=3),progress(100,episode=4),progress(60,episode=5)))
        val result = homeTaste(local, emptyList(), desktop)
        assertEquals(1,result.seen.size)
        assertEquals(setOf(2 to 3, 2 to 4),result.episodes["tt1234567"])
        assertTrue(result.wholeSeries.isEmpty())
    }

    @Test fun onlyExplicitMarkCountsAsFullSeries() {
        val result = homeTaste(listOf(WatchedItem("tt1234567","series","Test",watchedAt=1)),emptyList(),HomeHistory())
        assertEquals(setOf("tt1234567"),result.wholeSeries)
    }
}
