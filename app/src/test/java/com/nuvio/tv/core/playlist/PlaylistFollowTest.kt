package com.nuvio.tv.core.playlist

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.PlaylistStore
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchedItem
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** A playlist followed from top to bottom, with a real store on disk. */
class PlaylistFollowTest {
    private val folder: File = Files.createTempDirectory("playlist_follow").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val data = PreferenceDataStoreFactory.create(scope = scope) { File(folder, "p.preferences_pb") }
    private val unreadable = mutableSetOf<String>()

    private val factory = mockk<ProfileDataStoreFactory> { every { get(any(), any()) } returns data }
    private val profiles = mockk<ProfileManager> { every { activeProfileId } returns MutableStateFlow(1) }
    private val store = PlaylistStore(factory, profiles)
    private val watched = WatchedItemsPreferences(factory, profiles)
    private val progress = mockk<WatchProgressRepository> {
        every { getProgress(any<String>()) } returns flowOf(null)
        every { getAllEpisodeProgress(any<String>()) } returns flowOf(emptyMap())
        every { observeWatchedMovieIds() } returns flowOf(emptySet())
    }
    private val metas = mockk<MetaRepository> {
        every { getMetaFromAllAddons(any(), any(), any()) } answers {
            val id = secondArg<String>()
            flowOf(if (id in unreadable) NetworkResult.Error("absent") else NetworkResult.Success(meta(firstArg(), id)))
        }
    }
    private val places = SeriesPlaces(store, progress, watched)
    private fun newChannel() = PlaylistChannel(store, places, metas, mockk(), watched, progress)
    private val channel = newChannel()

    @After
    fun clean() {
        scope.cancel()
        folder.deleteRecursively()
    }

    private fun meta(type: String, id: String): Meta = mockk(relaxed = true) {
        every { this@mockk.id } returns id
        every { name } returns id
        every { videos } returns if (type == "movie") emptyList() else listOf(1 to 1, 1 to 2, 2 to 1).map { (season, episode) ->
            Video("$id:$season:$episode", "", null, null, season = season, episode = episode, overview = null)
        }
    }

    private fun film(id: String) = PlaylistItem(id, "movie", id)
    private fun series(id: String) = PlaylistItem(id, "series", id)

    private suspend fun playlist(vararg items: PlaylistItem): String {
        store.createOrdered("Saga", items.toList())
        return store.playlists.first().single().id
    }

    private suspend fun watchAll(id: String): List<String> {
        val played = mutableListOf<String>()
        var pick = channel.start(id, ChannelMode.LINE)
        while (pick != null && played.size < 30) {
            played += pick.videoId
            channel.onWatched(pick.videoId)
            pick = channel.next()
        }
        return played
    }

    @Test
    fun `films and series play in the order of the list and go on where it was left`() = runBlocking {
        val id = playlist(film("A"), series("S"), film("B"))
        assertTrue(store.playlists.first().single().ordered == true)
        assertEquals("A", channel.start(id, ChannelMode.LINE)?.videoId)
        // Left before the end.
        channel.stop()
        assertEquals("A", channel.start(id, ChannelMode.LINE)?.videoId)
        channel.onWatched("A")
        assertEquals("S:1:1", channel.next()?.videoId)
        channel.onWatched("S:1:1")
        assertEquals("S:1:2", channel.next()?.videoId)
        channel.stop()

        // The app starts again.
        assertEquals("S:1:2", newChannel().start(id, ChannelMode.LINE)?.videoId)
        assertEquals(listOf("S:1:2", "S:2:1", "B"), watchAll(id))
        assertEquals(LineStop.Finished, channel.lineStop)

        Thread.sleep(5)
        store.startOver(id)
        assertEquals(listOf("A", "S:1:1", "S:1:2", "S:2:1", "B"), watchAll(id))
    }

    @Test
    fun `what was seen elsewhere is behind until the playlist starts over`() = runBlocking {
        val id = playlist(film("A"), film("B"), film("C"))
        watched.markAsWatched(WatchedItem("A", "movie", "A", watchedAt = 1_000L))
        assertEquals("B", channel.upcoming(id)?.title?.id)
        channel.skip(id, channel.upcoming(id)!!)
        assertEquals("C", channel.upcoming(id)?.title?.id)
        store.startOver(id)
        assertEquals("A", channel.upcoming(id)?.title?.id)
        Thread.sleep(5)
        watched.markAsWatched(WatchedItem("A", "movie", "A", watchedAt = System.currentTimeMillis()))
        assertEquals("B", channel.upcoming(id)?.title?.id)
    }

    @Test
    fun `passing an episode moves on by one only`() = runBlocking {
        val id = playlist(series("S"), film("B"))
        channel.start(id, ChannelMode.LINE)
        channel.onZapped("S:1:1")
        assertEquals("S:1:2", channel.next()?.videoId)
        assertEquals("S:2:1", channel.next()?.videoId)
        assertEquals("B", channel.next()?.videoId)
        assertNull(channel.next())
        assertEquals(LineStop.Finished, channel.lineStop)
    }

    @Test
    fun `a title that does not play stops the list instead of breaking its order`() = runBlocking {
        unreadable += "B"
        val id = playlist(film("A"), film("B"), film("C"))
        channel.start(id, ChannelMode.LINE)
        assertNull(channel.nextAfterFailure())
        assertEquals(LineStop.Unplayable("A"), channel.lineStop)
        assertEquals("A", channel.start(id, ChannelMode.LINE)?.videoId)
        channel.onWatched("A")
        assertNull(channel.next())
        assertEquals(LineStop.Unplayable("B"), channel.lineStop)
        channel.skip(id, channel.upcoming(id)!!)
        assertEquals("C", channel.start(id, ChannelMode.LINE)?.videoId)
    }

    @Test
    fun `the order can be changed and playlists written by older versions are read`() = runBlocking {
        val id = playlist(film("A"), film("B"), film("C"))
        store.move(id, "movie:C", -1)
        assertEquals(listOf("A", "C", "B"), store.playlists.first().single().items.map { it.id })
        assertTrue(store.receive("""[{"id":"x","name":"X","items":[],"discovery":false,"ordered":null},{"id":"y","name":"Y"}]"""))
        assertEquals(3, store.playlists.first().size)
        assertFalse(store.playlists.first().last().ordered == true)
    }
}
