package com.nuvio.tv.ui.screens.library

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nawflix.friend.FilmTile
import com.nawflix.friend.LbFilm
import com.nawflix.friend.LetterboxdData
import com.nawflix.friend.filmShelf
import com.nawflix.friend.lbTabs
import com.nawflix.friend.letterboxd
import com.nawflix.friend.sameFilm
import com.nuvio.tv.R
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.data.mediaserver.ServerMediaKind
import com.nuvio.tv.data.mediaserver.disk.DiskCandidate
import com.nuvio.tv.data.mediaserver.disk.DiskTitleFinder
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.WatchedItem
import com.nuvio.tv.ui.components.EmptyScreenState
import com.nuvio.tv.ui.components.GridContentCard
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.components.PosterCardStyle
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** The films seen, to see, and imported from Letterboxd on the PC. */
@HiltViewModel
class LibraryFilmsViewModel @Inject constructor(
    watchedItems: WatchedItemsPreferences,
    profiles: ProfileManager,
    auth: AuthManager,
    party: PartyRepository,
    private val titles: DiskTitleFinder
) : ViewModel() {
    internal val watched: StateFlow<List<WatchedItem>> =
        watchedItems.allItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    // The background sync can still hold the previous profile during a retry.
    internal val imported: StateFlow<LetterboxdData?> =
        combine(letterboxd, profiles.activeProfileId, auth.authState) { data, _, _ ->
            data?.takeIf { it.account == party.duoProfile() }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Letterboxd gives a name and a year: the page is looked up when its card appears. Null when there is none. */
    internal val found = mutableStateMapOf<LbFilm, DiskCandidate?>()
    private val slots = Semaphore(3)

    internal suspend fun find(film: LbFilm) {
        if (film in found) return
        delay(240)
        val match = try {
            slots.withPermit { sameFilm(film, titles.search(ServerMediaKind.MOVIE, film.name)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        found[film] = match
    }
}

@Composable
internal fun rememberFilms(viewModel: LibraryFilmsViewModel, section: String?): List<FilmTile> {
    val watched by viewModel.watched.collectAsState()
    val imported by viewModel.imported.collectAsState()
    return remember(section, watched, imported) {
        section?.let { filmShelf(it, imported?.rows.orEmpty(), watched) }.orEmpty()
    }
}

/** Tabs of the import, then the films with their date, stars and heart. */
internal fun LazyGridScope.libraryFilmsContent(
    films: List<FilmTile>,
    tabs: Map<String, String>,
    selectedTab: String,
    onTab: (String) -> Unit,
    posterCardStyle: PosterCardStyle,
    viewModel: LibraryFilmsViewModel,
    tabButton: @Composable (label: String, selected: Boolean, onClick: () -> Unit) -> Unit,
    onOpen: (FilmTile, String) -> Unit,
    onRead: (FilmTile) -> Unit
) {
    if (tabs.isNotEmpty()) item(key = "film-tabs", span = { GridItemSpan(maxLineSpan) }) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
        ) {
            tabs.forEach { (key, label) -> tabButton(label, key == selectedTab) { onTab(key) } }
        }
    }
    if (films.isEmpty()) {
        item(key = "no-film", span = { GridItemSpan(maxLineSpan) }) {
            EmptyScreenState(
                title = stringResource(R.string.library_films_empty_title),
                subtitle = stringResource(R.string.library_films_empty_subtitle),
                icon = Icons.Default.BookmarkBorder
            )
        }
        return
    }
    itemsIndexed(films, key = { index, _ -> "film-$index" }) { _, film -> FilmCard(film, posterCardStyle, viewModel, onOpen, onRead) }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FilmCard(
    film: FilmTile,
    posterCardStyle: PosterCardStyle,
    viewModel: LibraryFilmsViewModel,
    onOpen: (FilmTile, String) -> Unit,
    onRead: (FilmTile) -> Unit
) {
    val match = viewModel.found[film.film]?.takeIf { film.id == null || film.id == it.imdb }
    LaunchedEffect(film) { if (film.id == null || (film.type == "movie" && film.poster == null)) viewModel.find(film.film) }
    val id = film.id ?: match?.imdb
    val card = remember(film, match) {
        MetaPreview(
            id = id.orEmpty(),
            type = ContentType.fromString(film.type),
            rawType = film.type,
            name = film.name,
            poster = film.poster ?: match?.poster,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = film.film.year,
            imdbRating = null,
            genres = emptyList()
        )
    }
    Column {
        GridContentCard(
            item = card,
            posterCardStyle = posterCardStyle,
            isWatched = film.seen,
            onClick = {
                when {
                    film.text.isNotBlank() -> onRead(film)
                    id != null -> onOpen(film, id)
                }
            }
        )
        val missing = id == null && film.film in viewModel.found
        val note = if (missing) stringResource(R.string.library_films_no_page) else film.note
        if (note.isNotBlank()) {
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = if (missing) NuvioTheme.colors.TextTertiary else NuvioTheme.colors.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** A review, scrolled with the arrows. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ReviewDialog(film: FilmTile, viewModel: LibraryFilmsViewModel, onOpen: (FilmTile, String) -> Unit, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val id = film.id ?: viewModel.found[film.film]?.imdb
    NuvioDialog(onDismiss = onDismiss, title = film.name, subtitle = film.note.ifBlank { null }, width = 640.dp) {
        Text(
            text = film.text,
            style = MaterialTheme.typography.bodyLarge,
            color = NuvioTheme.colors.TextPrimary,
            modifier = Modifier.heightIn(max = 280.dp).verticalScroll(scroll)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionDown -> 160f
                    Key.DirectionUp -> -160f
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) scope.launch { scroll.scrollBy(step) }
                true
            }
        ) {
            if (id != null) Button(onClick = { onOpen(film, id) }) { Text(stringResource(R.string.library_films_open)) }
            Button(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    }
}
