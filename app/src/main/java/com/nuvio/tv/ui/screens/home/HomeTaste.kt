package com.nuvio.tv.ui.screens.home

import com.nawflix.friend.HomeHistory
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem

internal data class Seen(val type: String, val id: String, val name: String)
internal data class HomeTaste(
    val seen: List<Seen>,
    val episodes: Map<String, Set<Pair<Int, Int>>>,
    val wholeSeries: Set<String>,
    val excluded: Set<String>
)

internal fun homeTaste(items: List<WatchedItem>, progress: List<WatchProgress>, desktop: HomeHistory): HomeTaste {
    val completed = mutableListOf<Pair<Long,Seen>>()
    val episodes = mutableMapOf<String, MutableSet<Pair<Int, Int>>>()
    val whole = mutableSetOf<String>()
    val excluded = desktop.refused.toMutableSet()
    fun add(raw: String, id: String, name: String, season: Int?, episode: Int?, at: Long, finished: Boolean, marked: Boolean) {
        val type = raw.lowercase()
        if (type !in listOf("movie", "series") || id.isBlank()) return
        excluded += (type + ":" + id).lowercase()
        if (name.isNotBlank()) excluded += name.lowercase()
        if (!finished) return
        completed += at to Seen(type, id, name)
        if (type == "series") {
            if (season != null && episode != null) episodes.getOrPut(id) { mutableSetOf() }.add(season to episode)
            else if (marked && season == null && episode == null) whole += id
        }
    }
    items.forEach { add(it.contentType,it.contentId,it.title,it.season,it.episode,it.watchedAt,true,true) }
    progress.forEach { add(it.contentType,it.contentId,it.name,it.season,it.episode,it.lastWatched,it.isCompleted(),false) }
    desktop.watched.forEach { add(it.type,it.id,it.name,it.season,it.episode,it.time,true,true) }
    desktop.progress.forEach { add(it.type,it.id,it.name,it.season,it.episode,it.time,it.finished,false) }
    val seen = completed.sortedByDescending { it.first }.map { it.second }.distinctBy { it.type to it.id }
    return HomeTaste(seen,episodes,whole,excluded)
}
