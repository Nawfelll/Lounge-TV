package com.nuvio.tv.ui.components.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.playlist.LineStep
import com.nuvio.tv.core.playlist.PlaylistChannel
import com.nuvio.tv.core.playlist.PlaylistExtras
import com.nuvio.tv.core.playlist.toExtraItem
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.PlaylistStore
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.Playlist
import com.nuvio.tv.domain.model.PlaylistItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaylistCardSize(val widthDp: Int = 126, val cornerRadiusDp: Int = 12)

/** Where the open playlist stands: what comes next, or null when everything in it was seen. */
data class PlaylistStanding(val playlistId: String, val step: LineStep?)

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val store: PlaylistStore,
    private val channel: PlaylistChannel,
    private val extrasSource: PlaylistExtras,
    layoutPreferences: LayoutPreferenceDataStore
) : ViewModel() {
    /** Null until the first read from disk. */
    val playlists: StateFlow<List<Playlist>?> =
        store.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Poster size picked in the settings, the same as in the library. */
    val cardSize: StateFlow<PlaylistCardSize> =
        combine(
            layoutPreferences.posterCardWidthDp,
            layoutPreferences.posterCardCornerRadiusDp,
            ::PlaylistCardSize
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistCardSize())

    fun create(name: String, firstItem: PlaylistItem? = null) {
        if (name.isBlank()) return
        viewModelScope.launch { store.create(name, firstItem) }
    }

    fun rename(id: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { store.rename(id, name) }
    }

    fun delete(id: String) {
        viewModelScope.launch { store.delete(id) }
    }

    /** Seasons of a series with their number of episodes, or null when the series cannot be read. */
    suspend fun seasons(item: PlaylistItem): Map<Int, Int>? = channel.seasons(item)

    fun setHiddenSeasons(id: String, itemKey: String, seasons: List<Int>) {
        viewModelScope.launch { store.setHiddenSeasons(id, itemKey, seasons) }
    }

    /** The "petits plus" of the open playlist. */
    private val _extras = MutableStateFlow<List<MetaPreview>>(emptyList())
    val extras: StateFlow<List<MetaPreview>> = _extras.asStateFlow()
    private var extrasJob: Job? = null

    fun loadExtras(playlistId: String?) {
        extrasJob?.cancel()
        _extras.value = emptyList()
        if (playlistId != null) extrasJob = viewModelScope.launch { _extras.value = extrasSource.suggest(playlistId) }
    }

    /** Null while it is being worked out, which takes a moment: the pages of the series are read. */
    private val _standing = MutableStateFlow<PlaylistStanding?>(null)
    val standing: StateFlow<PlaylistStanding?> = _standing.asStateFlow()
    private var standingJob: Job? = null

    fun followStanding(playlistId: String?) {
        standingJob?.cancel()
        if (_standing.value?.playlistId != playlistId) _standing.value = null
        if (playlistId != null) standingJob = viewModelScope.launch {
            store.lineChanges.collectLatest { _standing.value = PlaylistStanding(playlistId, channel.upcoming(playlistId)) }
        }
    }

    fun skip(playlistId: String, step: LineStep) {
        viewModelScope.launch { channel.skip(playlistId, step) }
    }

    fun startOver(playlistId: String) {
        viewModelScope.launch { store.startOver(playlistId) }
    }

    fun move(id: String, itemKey: String, by: Int) {
        viewModelScope.launch { store.move(id, itemKey, by) }
    }

    fun addExtra(playlistId: String, preview: MetaPreview) {
        _extras.value = _extras.value - preview
        toggle(playlistId, preview.toExtraItem())
    }

    fun refuseExtra(preview: MetaPreview) {
        _extras.value = _extras.value - preview
        viewModelScope.launch { store.refuse(preview.toExtraItem().key) }
    }

    fun setDiscovery(id: String, on: Boolean) {
        viewModelScope.launch { store.setDiscovery(id, on) }
    }

    fun toggle(id: String, item: PlaylistItem) {
        viewModelScope.launch { store.toggle(id, item) }
    }
}
