package com.nuvio.tv.core.playlist

import com.nuvio.tv.domain.model.Playlist
import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.model.PlaylistRun
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.moved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistLineTest {
    private fun movie(id: String) = PlaylistItem(id, "movie", id)

    private fun video(season: Int, episode: Int) = Video(
        id = "x:$season:$episode", title = "", released = null, thumbnail = null,
        season = season, episode = episode, overview = null
    )

    private val videos = listOf(video(0, 1), video(1, 1), video(1, 2), video(2, 1))

    @Test
    fun `a series goes on episode by episode then leaves its place to the next title`() {
        fun after(last: String?, hidden: List<Int> = emptyList()) = PlaylistLine.episodeAfter(videos, hidden, last)?.id
        assertEquals("x:1:1", after(null))
        assertEquals("x:1:1", after("0:0"))
        assertEquals("x:1:2", after("1:1"))
        assertEquals("x:2:1", after("1:2"))
        assertNull(after("2:1"))
        assertNull(after("1:2", hidden = listOf(2)))
    }

    @Test
    fun `a film is behind once seen or passed until the playlist starts over`() {
        val film = movie("a")
        assertFalse(PlaylistLine.isFilmDone(film, PlaylistRun(), null))
        assertTrue(PlaylistLine.isFilmDone(film, PlaylistRun(), 0L))
        assertTrue(PlaylistLine.isFilmDone(film, PlaylistRun(passed = setOf(film.key)), null))
        assertFalse(PlaylistLine.isFilmDone(film, PlaylistRun(since = 100L), 99L))
        assertTrue(PlaylistLine.isFilmDone(film, PlaylistRun(since = 100L), 100L))
    }

    @Test
    fun `starting over forgets the older place of a series`() {
        val place = SeriesPlace("2:1", 50L)
        assertEquals(place, PlaylistLine.placeSince(place, 0L))
        assertEquals(place, PlaylistLine.placeSince(place, 50L))
        assertEquals("x:1:1", PlaylistLine.episodeAfter(videos, emptyList(), PlaylistLine.placeSince(place, 51L)?.key)?.id)
        assertNull(PlaylistLine.placeSince(null, 0L))
    }

    @Test
    fun `a title moves in the list and stops at its ends`() {
        val list = Playlist("p", "p", listOf(movie("1"), movie("2"), movie("3")))
        fun after(key: String, by: Int) = list.moved("movie:$key", by).items.joinToString("") { it.id }
        assertEquals("132", after("3", -1))
        assertEquals("213", after("1", 1))
        assertEquals("123", after("1", -1))
        assertEquals("123", after("3", 1))
        assertEquals("123", after("absent", 1))
    }
}
