package com.nuvio.tv.ui.screens.home

import android.content.Context
import com.nawflix.friend.linkedHistory
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.model.enabledAddons
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.update
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.core.tmdb.MetaPreviewEnricher
import com.nuvio.tv.ui.screens.player.CinemaTrailers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.playlist.ExtraRules
import com.nuvio.tv.core.playlist.PlaylistExtras
import com.nuvio.tv.data.local.PlaylistStore
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PlaylistItem
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.io.IOException
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the home page shows: nothing but titles never watched, chosen from what was. */
data class RecommendedHome(
    val hero: List<MetaPreview> = emptyList(),
    val rows: List<CatalogRow> = emptyList(),
    val refusedIds: Set<String> = emptySet()
)

/** Same rules as Nawflix Desktop. */
@HiltViewModel
class RecommendationsViewModel @Inject constructor(
    @ApplicationContext context: Context,
    profiles: ProfileManager,
    party: PartyRepository,
    addons: AddonRepository,
    watched: WatchedItemsPreferences,
    progress: WatchProgressRepository,
    private val store: PlaylistStore,
    private val extras: PlaylistExtras,
    private val enricher: MetaPreviewEnricher,
    private val tmdbSettings: TmdbSettingsDataStore
) : ViewModel() {
    private val _logos = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    private val requestedLogos = mutableSetOf<String>()

    /** Where to find the logo of each film of the billboard, best first; a film is missing until it was looked up. */
    val logos: StateFlow<Map<String, List<String>>> = _logos.asStateFlow()

    /** The logos of the pages, in the language of the pages, then the one everybody has. */
    fun loadLogos(films: List<MetaPreview>) {
        // Both the startup request and the billboard call this on Main. Include in-flight lookups.
        val wanted = films.filter { requestedLogos.add(it.id) }
        if (wanted.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val settings = try {
                withTimeoutOrNull(1_500L) { tmdbSettings.readProfileSettings() }
            } catch (_: IOException) {
                null
            } ?: tmdbSettings.settings.value
            val found = if (settings.enabled) {
                withTimeoutOrNull(LOGO_WAIT_MS) { enricher.enrich(wanted, settings.copy(useArtwork = true)) } ?: wanted
            } else {
                wanted
            }
            _logos.update { known ->
                known + wanted.zip(found).associate { (film, full) ->
                    val imdb = listOf(film.imdbId, film.id).firstOrNull { it?.startsWith("tt") == true }
                    film.id to listOfNotNull(
                        full.logo?.takeIf(String::isNotBlank),
                        imdb?.let { "https://images.metahub.space/logo/medium/$it/img" }
                    ).distinct()
                }
            }
        }
    }

    private val _home = MutableStateFlow<RecommendedHome?>(null)

    /** Null while nothing was watched yet: the home page then keeps its usual rows. */
    val home: StateFlow<RecommendedHome?> = _home.asStateFlow()

    private var reasons: Map<String, String> = emptyMap()

    /** Why a title of the home page is there, null if it is not a recommendation. */
    fun reason(item: MetaPreview): String? = reasons[item.apiType.lowercase() + ":" + item.id]

    /** Never proposed again, and gone from the page at once. */
    fun refuse(item: MetaPreview) {
        _home.value = _home.value?.let { home ->
            RecommendedHome(
                hero = home.hero.filterNot { it.id == item.id },
                rows = home.rows.map { row -> row.copy(items = row.items.filterNot { it.id == item.id }) }
                    .filter { it.items.isNotEmpty() },
                refusedIds = home.refusedIds + item.id
            )
        }
        viewModelScope.launch { store.refuse(item.apiType + ":" + item.id) }
    }

    private fun clearHome() {
        reasons = emptyMap()
        CinemaTrailers.films = emptyList()
        _home.value = null
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            profiles.activeProfileId.collectLatest { profile ->
                clearHome()
                val history = combine(
                    watched.observeAllItems(profile), progress.allProgress,
                    linkedHistory(context.noBackupFilesDir, party, profile)
                ) { items, playback, desktop -> homeTaste(items, playback, desktop) }.distinctUntilChanged()
                val sources = addons.getInstalledAddons().map { it.enabledAddons() }.distinctUntilChanged()
                combine(history, sources) { taste, installed -> taste to installed }
                    .collectLatest { (taste, installed) ->
                        clearHome()
                        if (taste.seen.isNotEmpty() && installed.isNotEmpty()) {
                            // A cold TV can publish a profile before its add-ons have finished loading.
                            for (wait in listOf(0L, 5000L, 30000L)) {
                                delay(wait)
                                try {
                                    if (build(taste)) break
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // A failing source must not end the profile observer.
                                }
                            }
                        }
                    }
            }
        }
    }

    /** Whether half the episodes already out of one season were seen. */
    private fun halfASeason(meta: Meta, seen: Set<Pair<Int, Int>>): Boolean {
        val today = LocalDate.now().toString()
        return meta.videos
            .filter { (it.season ?: 0) > 0 && it.episode != null && (it.released?.take(10) ?: "") <= today }
            .groupBy { it.season!! }
            .any { (season, videos) -> videos.count { (season to it.episode!!) in seen } * 2 >= videos.size }
    }

    private suspend fun build(history: HomeTaste): Boolean {
        val (seen, episodes, wholeSeries, exclusions) = history
        // The latest titles, and a few older ones so that one evening does not decide everything.
        val read = seen.take(TITLES_READ / 2) + seen.drop(TITLES_READ / 2).shuffled().take(TITLES_READ / 2)
        val metas: List<Pair<Seen, Meta>> = coroutineScope {
            read.map { title ->
                async { extras.meta(PlaylistItem(title.id, title.type, title.name))?.let { title to it } }
            }.awaitAll().filterNotNull()
        }
        // Nothing could be read (no network): the usual rows stay.
        if (metas.isEmpty()) return false
        val tasted = metas.filter { (title, meta) ->
            title.type == "movie" || title.id in wholeSeries || halfASeason(meta, episodes[title.id].orEmpty())
        }
        if (tasted.isEmpty()) return metas.size == read.size
        val excluded = exclusions + store.refused()

        val rows = mutableListOf<CatalogRow>()
        val shown = mutableSetOf<String>()
        fun add(key: String, title: String, type: String, items: List<MetaPreview>) {
            val fresh = items.filter { it.id !in shown }.take(ROW)
            if (fresh.isEmpty()) return
            shown += fresh.map { it.id }
            rows += CatalogRow(
                addonId = "reco",
                addonName = "",
                addonBaseUrl = "",
                catalogId = key,
                catalogName = title,
                // The type is already in the title of the row.
                type = ContentType.fromString(type),
                rawType = "reco",
                items = fresh,
                hasMore = false
            )
        }

        val pools = mutableMapOf<String, List<MetaPreview>>()
        for (type in listOf("movie", "series")) {
            val usable = tasted.filter { it.second.genres.isNotEmpty() }
            if (usable.isEmpty()) return false
            val own = usable.filter { it.first.type == type }.ifEmpty { usable }
            val taste = own.map { it.second.genres to 1.0 }
            val wanted = own.flatMap { it.second.genres }.groupingBy { it.lowercase() }.eachCount()
                .entries.sortedByDescending { it.value }.take(4).map { it.key }
            val pool = extras.fromCatalogs(setOf(type), wanted, limit = 16)
            pools[type] = pool
            add(type, if (type == "movie") "Films pour toi" else "Séries pour toi", type, ExtraRules.rank(pool, taste, excluded, ROW))
        }
        tasted.filter { it.second.genres.isNotEmpty() }.take(4).forEach { (title, meta) ->
            add(
                "like_${title.id}",
                "Parce que tu as regardé ${meta.name}",
                title.type,
                ExtraRules.rank(pools[title.type].orEmpty(), listOf(meta.genres to 1.0), excluded, ROW * 2)
            )
        }

        val why = mutableMapOf<String, String>()
        rows.forEach { row ->
            row.items.forEach { item ->
                val genres = item.genres.map { it.lowercase() }.toSet()
                val source = tasted.firstOrNull { "like_${it.first.id}" == row.catalogId }
                    ?: tasted.maxByOrNull { (_, meta) -> meta.genres.count { it.lowercase() in genres } }
                val shared = source?.second?.genres.orEmpty().filter { it.lowercase() in genres }
                why[item.apiType.lowercase() + ":" + item.id] = buildString {
                    source?.let { append("Parce que tu as regardé « ${it.second.name} ».") }
                    if (shared.isNotEmpty()) append(" En commun : ${shared.joinToString(", ")}.")
                }
            }
        }
        currentCoroutineContext().ensureActive()
        reasons = why
        CinemaTrailers.films = rows.flatMap { it.items }.filter { it.apiType == "movie" }.distinctBy { it.id }
        val hero = rows.take(2).flatMap { it.items.take(4) }.filter { !it.background.isNullOrBlank() }
        if (rows.isEmpty()) return false
        _home.value = RecommendedHome(hero.ifEmpty { rows.first().items.take(4) }, rows)
        return true
    }

    private companion object {
        const val TITLES_READ = 60
        const val ROW = 30
        const val LOGO_WAIT_MS = 6_000L
    }
}
