package com.erkantaylan.listenalong.feature.albums

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.ListPrefs
import com.erkantaylan.listenalong.core.data.StationRepository
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.HeaderCover
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.domain.Album
import com.erkantaylan.listenalong.core.domain.AlbumRules
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.SortBy
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.download.DownloadSnapshot
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ListRow
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.RowText
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.SongListPage
import com.erkantaylan.listenalong.core.ui.SongListUi
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.songCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val ALBUM_SORTS = listOf(SortKey.NAME, SortKey.ARTIST, SortKey.MOST_SONGS)

data class AlbumsUi(
    val albums: List<Album> = emptyList(), val loading: Boolean = true, val query: String = "", val sort: SortBy = SortBy(SortKey.NAME), val refreshing: Boolean = false,
) {
    val shown: List<Album> by lazy { AlbumRules.sorted(albums, query, sort) }
}

/** Library ▸ Albums: made on the phone from the library's songs that name one (core/domain/AlbumRules). */
class AlbumsViewModel(private val repo: StationRepository, private val prefs: ListPrefs) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(prefs.sort(PREF, ALBUM_SORTS))
    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<AlbumsUi> = combine(repo.albums, repo.songs, query, sort, refreshing) { albums, songs, q, by, busy ->
        AlbumsUi(albums, songs.value == null && songs.error == null, q, by, busy)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AlbumsUi(repo.albums.value, repo.songs.value.value == null, sort = sort.value))

    init {
        viewModelScope.launch { repo.refresh(force = false) }
    }

    fun onQueryChange(text: String) { query.value = text }

    fun sortBy(key: SortKey) {
        sort.update { it.choose(key) }
        prefs.setSort(PREF, sort.value)
    }

    fun refresh() {
        refreshing.value = true
        viewModelScope.launch {
            repo.refresh()
            refreshing.value = false
        }
    }

    private companion object {
        const val PREF = "albums"
    }
}

@Composable
fun AlbumsList(viewModel: AlbumsViewModel, online: Boolean, actions: AppActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    ScrollToTop(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    val now = LocalPlaying.current
    Refreshable(state.refreshing, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "tools") {
                ListTools(
                    search, state.query, viewModel::onQueryChange, "Search albums",
                    SortState(ALBUM_SORTS.map { SortChoice(it.wire, it.label) }, state.sort.key.wire, state.sort.ascending) { viewModel.sortBy(SortKey.of(it)!!) },
                    count = state.albums.size.takeIf { it > 0 }?.let { n -> if (state.query.isBlank()) "$n albums" else "${state.shown.size} of $n albums" },
                )
            }
            if (!online) item(key = "offline") { OfflineLine("Offline. Showing the saved list.") }
            when {
                state.loading -> item(key = "loading") { SkeletonRows() }
                state.albums.isEmpty() -> item(key = "empty") { EmptyState("No albums yet.", "Songs that name their album are grouped here.") }
                state.shown.isEmpty() -> item(key = "no-match") { NoMatch("albums", state.query) { viewModel.onQueryChange(""); search.open = false } }
            }
            items(state.shown, key = { it.key }, contentType = { "album" }) { album ->
                val current = now.contextKey == PlayContext.album(album.key, "").key
                ListRow("album:${album.key}", current = current, onClick = { actions.openAlbum(album.key) }) {
                    SongArt(null, album.coverYoutubeId, album.artist, size = 48.dp)
                    RowText(album.name, listOf(album.artist, songCount(album.count)).filter { it.isNotBlank() }.joinToString(" · "), current = current, playing = now.playing)
                    Spacer(Modifier.padding(end = 12.dp))
                }
            }
        }
    }
}

/** One album. It is made from the station's songs, so its page follows them. */
class AlbumViewModel(private val key: String, private val repo: StationRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    private val refreshing = MutableStateFlow(false)
    val album: StateFlow<Album?> = combine(repo.albums, repo.songs) { _, _ -> repo.album(key) }.stateIn(viewModelScope, SharingStarted.Eagerly, repo.album(key))
    val state: StateFlow<SongListUi> = combine(repo.albums, repo.songs, query, refreshing) { _, songs, q, busy -> ui(songs.value == null, q, busy) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ui(repo.songs.value.value == null, "", false))

    private fun ui(loading: Boolean, q: String, busy: Boolean): SongListUi {
        val songs = repo.album(key)?.songs.orEmpty()
        return SongListUi(songs, ListRules.searchSongs(songs, q), q, loading = loading, refreshing = busy)
    }

    init {
        viewModelScope.launch { repo.refresh(force = false) }
    }

    fun onQueryChange(text: String) { query.value = text }

    fun refresh() {
        refreshing.value = true
        viewModelScope.launch {
            repo.refresh()
            refreshing.value = false
        }
    }
}

@Composable
fun AlbumScreen(viewModel: AlbumViewModel, downloads: DownloadSnapshot, online: Boolean, actions: AppActions, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val album by viewModel.album.collectAsStateWithLifecycle()
    val name = album?.name ?: "Album"
    var menu by remember { mutableStateOf(false) }
    SongListPage(
        state, "Album", name, PlayContext.album(album?.key.orEmpty(), name), downloads, online, actions, "Search in album", sort = null,
        onQuery = viewModel::onQueryChange, onRefresh = viewModel::refresh, onBack = onBack, lead = album?.artist,
        menu = { SongMenu(it, albumItem = false) }, onMore = { menu = true }, emptyText = "This album is not in the library any more.",
    ) { SongArt(null, album?.coverYoutubeId, album?.artist, size = HeaderCover) }
    if (menu) {
        AppSheet({ menu = false }, tag = "album-sheet", header = { SheetHeader(name, album?.artist) { SongArt(null, album?.coverYoutubeId, album?.artist, size = 48.dp) } }) { close ->
            val songs = state.songs
            SheetItem("Play next", AppIcons.PlayNext, "menu-play-next", enabled = songs.isNotEmpty()) { close { actions.enqueue(songs, true) } }
            SheetItem("Add to queue", AppIcons.AddToQueue, "menu-queue", enabled = songs.isNotEmpty()) { close { actions.enqueue(songs, false) } }
            SheetItem("Add to playlist", AppIcons.Add, "menu-add-to-playlist", enabled = online && songs.isNotEmpty(), trailing = AppIcons.ChevronRight) { close { actions.addToPlaylist(songs) } }
            SheetItem("Download all", AppIcons.Download, "download-all", if (online) null else "Needs a connection", enabled = online && songs.isNotEmpty()) { close { actions.download(songs) } }
        }
    }
}
