package com.nuvio.tv.core.playlist

import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.PlaylistStore
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.model.PlaylistPlay
import com.nuvio.tv.domain.model.titlesOf
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** What the channel puts on next. */
data class ChannelPick(
    val title: PlaylistItem,
    val meta: Meta,
    val videoId: String,
    val season: Int?,
    val episode: Int?,
    val episodeName: String?,
    /** A title the playlist did not hold, played in discovery mode. */
    val discovery: Boolean = false
) {
    val episodeKey: String
        get() = if (episode == null) PlaylistDraw.MOVIE_KEY else PlaylistDraw.episodeKey(season, episode)
}

/** What comes next in the list: its [title], and what to play, or null when its page cannot be read right now. */
data class LineStep(val title: PlaylistItem, val pick: ChannelPick?)

/** Why the list stopped, to tell the user. */
sealed interface LineStop {
    data object Finished : LineStop
    data class Unplayable(val name: String) : LineStop
}

/**
 * Plays a playlist like a TV channel, one episode after another, until the user leaves. The title is random, or
 * the next one of the list with [ChannelMode.LINE]. The episode of a series is random too, or the next one with the
 * other modes, which share it with the page of the series ([SeriesPlaces]).
 * At random it keeps its own history: the regular watch progress is never touched. Following the list is regular
 * watching: what is left halfway resumes, and what is finished counts as seen.
 */
@Singleton
class PlaylistChannel @Inject constructor(
    private val store: PlaylistStore,
    private val places: SeriesPlaces,
    private val metaRepository: MetaRepository,
    private val extras: PlaylistExtras,
    private val watchedItems: WatchedItemsPreferences,
    private val watchProgress: WatchProgressRepository
) {
    private class Session(val playlistId: String, val mode: ChannelMode) {
        /** The series go on after their last episode. */
        val inOrder: Boolean get() = mode != ChannelMode.RANDOM
        val line: Boolean get() = mode == ChannelMode.LINE

        /** Following the list: why it stops here. */
        @Volatile var stop: LineStop? = null

        /** Following the list: the last title put behind, while it is being written. */
        @Volatile var writing: Job? = null

        @Volatile var pick: ChannelPick? = null
        @Volatile var recorded = false
        @Volatile var failures = 0
        @Volatile var sinceDiscovery = 0

        /** Where each series stands, ahead of what is written to disk. */
        @Volatile var lastInOrder: Map<String, String> = emptyMap()

        /** Episodes given up for this session only: they could not play, or were left with nothing else to show. */
        @Volatile private var passed: Map<String, Set<String>> = emptyMap()

        fun pass(pick: ChannelPick) {
            passed = passed + (pick.title.key to passedOf(pick.title.key) + pick.episodeKey)
        }

        fun passedOf(titleKey: String): Set<String> = passed[titleKey].orEmpty()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var session: Session? = null

    /** True when [videoId] is what the channel is showing now. */
    fun isShowing(videoId: String?): Boolean = videoId != null && session?.pick?.videoId == videoId

    /** True when the list is followed: this is regular watching, saved and resumed like any other. */
    val followsList: Boolean get() = session?.line == true

    /** Why the list stopped. Null when it plays, or at random. */
    val lineStop: LineStop? get() = session?.stop

    /** Starts the channel. Null when nothing in the playlist can be played. */
    suspend fun start(playlistId: String, mode: ChannelMode = ChannelMode.RANDOM): ChannelPick? {
        val started = Session(playlistId, mode)
        session = started
        return draw(started)
    }

    suspend fun next(): ChannelPick? = session?.let { draw(it) }

    /** The last pick could not be played. Null once too many in a row failed. */
    suspend fun nextAfterFailure(): ChannelPick? {
        val current = session ?: return null
        if (current.line) {
            // Going on would break the order: the user decides.
            current.stop = current.pick?.let { LineStop.Unplayable(it.title.name) }
            return null
        }
        current.failures++
        current.pick?.let(current::pass)
        return if (current.failures >= MAX_FAILURES) null else draw(current)
    }

    /** The current pick was watched far enough to count: it will come back less often. */
    fun onWatched(videoId: String?) {
        val current = session ?: return
        val pick = current.pick?.takeIf { it.videoId == videoId } ?: return
        if (current.recorded) return
        current.recorded = true
        scope.launch {
            // A discovery watched to the end stays in the playlist.
            if (pick.discovery && store.playlists.first().titlesOf(current.playlistId).none { it.key == pick.title.key }) {
                store.toggle(current.playlistId, pick.title)
            }
            store.recordWatched(pick.title.key, pick.episodeKey)
        }
        if (current.line) current.writing = scope.launch { putBehind(current.playlistId, pick) }
        else if (current.inOrder && pick.episode != null) moveOn(current, pick)
    }

    /**
     * The user does not want this one. In order it is passed for good and the series goes on after it; a film, or an
     * episode at random, comes back less often, as if watched. Leaving with [next] alone changes nothing.
     */
    fun onZapped(videoId: String?) {
        val current = session ?: return
        val pick = current.pick?.takeIf { it.videoId == videoId } ?: return
        if (current.recorded) return
        if (current.line) {
            current.recorded = true
            current.writing = scope.launch { putBehind(current.playlistId, pick) }
        } else if (pick.discovery) scope.launch { store.refuse(pick.title.key) }
        else if (current.inOrder && pick.episode != null) moveOn(current, pick)
        else scope.launch { store.recordWatched(pick.title.key, pick.episodeKey) }
    }

    /** The list goes on after [pick]. */
    private suspend fun putBehind(playlistId: String, pick: ChannelPick) {
        if (pick.episode != null) places.moveTo(pick.title.type, pick.meta.id, pick.episodeKey)
        else store.pass(playlistId, pick.title.key)
    }

    /** What the list plays next. Null once it is finished, or empty. */
    suspend fun upcoming(playlistId: String): LineStep? = withContext(Dispatchers.IO) {
        val run = store.run(playlistId)
        for (title in store.playlists.first().titlesOf(playlistId)) {
            if (title.key in run.passed) continue
            if (title.isMovie) {
                if (PlaylistLine.isFilmDone(title, run, filmSeenAt(title.id, run.since))) continue
                val meta = meta(title)
                return@withContext LineStep(title, meta?.let { ChannelPick(title, it, it.id, null, null, null) })
            }
            val meta = meta(title) ?: return@withContext LineStep(title, null)
            val place = places.placeOf(title.type, meta.id, meta.videos, run.since)
            // A finished series, or one waiting for its next episode, lets the list go on.
            val video = PlaylistLine.episodeAfter(meta.videos, title.hiddenSeasons, place?.key) ?: continue
            return@withContext LineStep(title, ChannelPick(title, meta, video.id, video.season, video.episode, video.title))
        }
        null
    }

    /** Leaves out what comes next in the list: the film, the episode, or a title that cannot be read. */
    suspend fun skip(playlistId: String, step: LineStep) {
        if (step.pick != null) putBehind(playlistId, step.pick) else store.pass(playlistId, step.title.key)
    }

    /** When the film was last seen to its end, on this device or another. */
    private suspend fun filmSeenAt(id: String, since: Long): Long? = withTimeoutOrNull(HISTORY_TIMEOUT_MS) {
        val marked = watchedItems.getAllItems().filter { it.contentId == id && it.season == null }.maxOfOrNull { it.watchedAt }
        val finished = watchProgress.getProgress(id).first()?.takeIf { it.isCompleted() }?.lastWatched
        // Some trackers give no date: they only count until the playlist is started over.
        listOfNotNull(marked, finished).maxOrNull()
            ?: 0L.takeIf { since == 0L && id in watchProgress.observeWatchedMovieIds().first() }
    }

    private suspend fun follow(current: Session): ChannelPick? {
        // Going on before the end is the choice of the user: the list does not come back to it.
        current.writing?.join()
        current.pick?.takeUnless { current.recorded }?.let { putBehind(current.playlistId, it) }
        val step = upcoming(current.playlistId)
        if (session !== current) return null
        current.recorded = false
        current.pick = step?.pick
        current.stop = when {
            step == null -> LineStop.Finished.takeIf { store.playlists.first().titlesOf(current.playlistId).isNotEmpty() }
            step.pick == null -> LineStop.Unplayable(step.title.name)
            else -> null
        }
        return step?.pick
    }

    private fun moveOn(current: Session, pick: ChannelPick) {
        current.lastInOrder = current.lastInOrder + (pick.title.key to pick.episodeKey)
        scope.launch { places.moveTo(pick.title.type, pick.meta.id, pick.episodeKey) }
    }

    /** The current pick really plays, so earlier failures no longer matter. */
    fun onPlaying(videoId: String?) {
        if (isShowing(videoId)) session?.failures = 0
    }

    fun stop() {
        session = null
    }

    private suspend fun draw(current: Session): ChannelPick? = withContext(Dispatchers.IO) {
        if (current.line) return@withContext follow(current)
        val history = store.history()
        val now = System.currentTimeMillis()
        val last = current.pick
        // The film that was just on is left out unless nothing else plays. In order, so is a series the user
        // left before the end of its episode: it comes back later.
        val asideKey = last?.takeIf { it.episode == null || (current.inOrder && !current.recorded) }?.title?.key
        val (aside, others) = store.playlists.first().titlesOf(current.playlistId).partition { it.key == asideKey }
        val discovery = store.playlists.first().any { it.id == current.playlistId && it.discovery }
        if (discovery && current.sinceDiscovery >= DISCOVERY_EVERY) {
            val found = discover(current)
            if (session !== current) return@withContext null
            if (found != null) {
                current.sinceDiscovery = 0
                current.recorded = false
                current.pick = found
                return@withContext found
            }
        }
        for (titles in listOf(others, aside)) {
            if (titles === aside && last != null && !current.recorded) current.pass(last)
            val candidates = titles.toMutableList()
            while (candidates.isNotEmpty()) {
                val title = PlaylistDraw.title(candidates, history, now) ?: break
                val pick = meta(title)?.let { pickFrom(current, title, it, history[title.key].orEmpty(), now) }
                if (session !== current) return@withContext null
                if (pick != null) {
                    current.sinceDiscovery++
                    current.recorded = false
                    current.pick = pick
                    return@withContext pick
                }
                candidates.remove(title)
            }
        }
        null
    }

    /** A new title, from its beginning: the film, or the first episode of the series. */
    private suspend fun discover(current: Session): ChannelPick? {
        for (preview in extras.suggest(current.playlistId).shuffled().take(3)) {
            val title = preview.toExtraItem()
            if (current.passedOf(title.key).isNotEmpty()) continue
            val meta = meta(title) ?: continue
            if (title.isMovie) return ChannelPick(title, meta, meta.id, null, null, null, discovery = true)
            val first = PlaylistDraw.nextInOrder(meta.videos, emptyList(), null) ?: continue
            return ChannelPick(title, meta, first.id, first.season, first.episode, first.title, discovery = true)
        }
        return null
    }

    private suspend fun pickFrom(
        current: Session,
        title: PlaylistItem,
        meta: Meta,
        plays: List<PlaylistPlay>,
        now: Long
    ): ChannelPick? {
        if (title.isMovie) return ChannelPick(title, meta, meta.id, null, null, null)
        val video = if (current.inOrder) {
            val last = current.lastInOrder[title.key] ?: places.placeOf(title.type, meta.id, meta.videos)?.key
            PlaylistDraw.nextInOrder(meta.videos, title.hiddenSeasons, last, current.passedOf(title.key))
        } else {
            val justOn = current.pick?.takeIf { it.title.key == title.key }?.episodeKey
            PlaylistDraw.episode(meta.videos, plays, justOn, now, hiddenSeasons = title.hiddenSeasons)
        } ?: return null
        return ChannelPick(title, meta, video.id, video.season, video.episode, video.title)
    }

    /** Seasons of a series with their number of episodes, or null when the series cannot be read. */
    suspend fun seasons(title: PlaylistItem): Map<Int, Int>? = withContext(Dispatchers.IO) {
        meta(title)?.let { meta ->
            PlaylistDraw.pool(meta.videos).mapNotNull { it.season }.groupingBy { it }.eachCount().toList().sortedBy { it.first }.toMap()
        }
    }

    private suspend fun meta(title: PlaylistItem): Meta? = withTimeoutOrNull(META_TIMEOUT_MS) {
        val result = metaRepository.getMetaFromAllAddons(title.type, title.id, title.addonBaseUrl)
            .first { it !is NetworkResult.Loading }
        (result as? NetworkResult.Success)?.data
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun playlistChannel(): PlaylistChannel
    }

    private companion object {
        const val META_TIMEOUT_MS = 15_000L
        const val HISTORY_TIMEOUT_MS = 3_000L
        const val MAX_FAILURES = 5
        const val DISCOVERY_EVERY = 4
    }
}
