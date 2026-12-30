package com.nuvio.tv.core.playlist

import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.model.PlaylistRun
import com.nuvio.tv.domain.model.Video

/** How a playlist plays. */
enum class ChannelMode {
    /** Any title, any episode. */
    RANDOM,

    /** Any title, but each series goes on after its last episode. */
    MIXED,

    /** The list from top to bottom, films and series alike, from where the user stands. */
    LINE
}

/** The rules of [ChannelMode.LINE], the same on the PC and on the TV. No network here, so they can be tested. */
object PlaylistLine {
    private const val BEFORE_FIRST = "0:0"

    /** @param seenAt when the film was last seen to its end, wherever that was. */
    fun isFilmDone(item: PlaylistItem, run: PlaylistRun, seenAt: Long?): Boolean =
        item.key in run.passed || (seenAt != null && seenAt >= run.since)

    /** The place a series is followed from. Once the playlist is started over, an older place no longer counts. */
    fun placeSince(saved: SeriesPlace?, since: Long): SeriesPlace? = when {
        since == 0L || (saved != null && saved.at >= since) -> saved
        else -> SeriesPlace(BEFORE_FIRST, since)
    }

    /** The episode after [lastKey]. Null after the last one: the list then goes on with the next title. */
    fun episodeAfter(videos: List<Video>, hiddenSeasons: List<Int>, lastKey: String?): Video? {
        val inOrder = PlaylistDraw.pool(videos, hiddenSeasons).sortedWith(compareBy({ it.season }, { it.episode }))
        val last = lastKey?.split(':')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 } ?: return inOrder.firstOrNull()
        return inOrder.firstOrNull {
            val season = it.season ?: 0
            season > last[0] || (season == last[0] && (it.episode ?: 0) > last[1])
        }
    }
}
