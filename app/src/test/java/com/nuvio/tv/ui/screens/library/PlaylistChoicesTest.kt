package com.nuvio.tv.ui.screens.library

import com.nuvio.tv.domain.model.Playlist
import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.model.wouldLoop
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistChoicesTest {
    private fun playlist(id: String, vararg children: String) = Playlist(
        id, id, children.map { PlaylistItem(it, PlaylistItem.PLAYLIST_TYPE, it) }
    )

    @Test
    fun excludesOnlyAncestorsAndSelfInOriginalOrder() {
        val lists = listOf(
            playlist("grandparent", "parent"), playlist("child"), playlist("parent", "open"),
            playlist("open", "child"), playlist("missing", "unknown"),
            Playlist("film", "Film", listOf(PlaylistItem("open", "movie", "Title")))
        )
        assertEquals(listOf("child", "missing", "film"), lists.playlistChoices("open").map { it.id })
        assertEquals(emptyList<Playlist>(), listOf(playlist("only")).playlistChoices("only"))
    }

    @Test
    fun matchesExistingLoopCheckEvenWithCyclesAndSharedChildren() {
        val lists = listOf(
            playlist("a", "b", "c"), playlist("b", "d"), playlist("c", "d"),
            playlist("d", "b"), playlist("e", "f"), playlist("f", "e"), playlist("g", "g")
        )
        for (parent in lists) {
            val expected = lists.filter { !lists.wouldLoop(parent.id, it.id) }
            assertEquals(expected, lists.playlistChoices(parent.id))
        }
    }
}
