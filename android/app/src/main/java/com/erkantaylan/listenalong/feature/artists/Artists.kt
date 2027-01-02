package com.erkantaylan.listenalong.feature.artists

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import com.erkantaylan.listenalong.core.data.ArtistRepository
import com.erkantaylan.listenalong.core.data.ListPrefs
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.data.Shared
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.HeaderCover
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.domain.ArtistRules
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.SortBy
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.download.DownloadSnapshot
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.nameKey
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.network.ApiException
import com.erkantaylan.listenalong.core.network.NetworkMonitor
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ArtistArt
import com.erkantaylan.listenalong.core.ui.ArtistRow
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongListPage
import com.erkantaylan.listenalong.core.ui.SongListUi
import com.erkantaylan.listenalong.core.ui.songCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val ARTIST_SORTS = listOf(SortKey.NAME, SortKey.MOST_SONGS)

data class ArtistsUi(
    val artists: Shared<Artist> = Shared(),
    val query: String = "",
    val sort: SortBy = SortBy(SortKey.NAME),
    val refreshing: Boolean = false,
) {
    val shown: List<Artist> by lazy { ArtistRules.sorted(ListRules.search(artists.value.orEmpty(), query) { it.name }, sort) }
}

/** Library ▸ Artists: everyone the library's songs name (core/data/ArtistRepository, saved for offline). */
class ArtistsViewModel(private val repo: ArtistRepository, private val prefs: ListPrefs) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(prefs.sort(PREF, ARTIST_SORTS))
    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<ArtistsUi> = combine(repo.artists, query, sort, refreshing, ::ArtistsUi)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ArtistsUi(repo.artists.value, sort = sort.value))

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
        const val PREF = "artists"
    }
}

@Composable
fun ArtistsList(viewModel: ArtistsViewModel, online: Boolean, actions: AppActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    ScrollToTop(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    Refreshable(state.refreshing, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            val all = state.artists.value
            item(key = "tools") {
                ListTools(
                    search, state.query, viewModel::onQueryChange, "Search artists",
                    SortState(ARTIST_SORTS.map { SortChoice(it.wire, it.label) }, state.sort.key.wire, state.sort.ascending) { viewModel.sortBy(SortKey.of(it)!!) },
                    count = all?.size?.takeIf { it > 0 }?.let { n -> if (state.query.isBlank()) (if (n == 1) "1 artist" else "$n artists") else "${state.shown.size} of $n artists" },
                )
            }
            if (!online && all != null) item(key = "offline") { OfflineLine("Offline. Showing the saved list.") }
            val error = state.artists.error
            when {
                !state.artists.supported -> item(key = "unsupported") { EmptyState("This server has no artist pages yet.") }
                all == null && !online -> item(key = "offline-first") { OfflineLine("Offline. The artists show up here once they were loaded.") }
                all == null && error != null -> item(key = "error") { LoadError("The artists could not be loaded: $error", viewModel::refresh) }
                all == null -> item(key = "loading") { SkeletonRows(round = true) }
                all.isEmpty() -> item(key = "empty") { EmptyState("No artists yet.") }
                state.shown.isEmpty() -> item(key = "no-match") { NoMatch("artists", state.query) { viewModel.onQueryChange(""); search.open = false } }
            }
            items(state.shown, key = { it.key }, contentType = { "artist" }) { artist -> ArtistRow(artist) { actions.openArtist(artist.key) } }
        }
    }
}

// --- One artist -------------------------------------------------------------

private val ARTIST_SONG_SORTS = listOf(SortKey.TITLE, SortKey.TIME)

data class ArtistPageUi(val artist: Artist, val list: SongListUi = SongListUi(loading = true), val sort: SortBy = SortBy(SortKey.TITLE), val gone: Boolean = false)

/** An artist's page: every song whose credit names them, as the server lists them; the saved copy offline. */
class ArtistViewModel(
    private val key: String,
    private val repo: ArtistRepository,
    private val network: NetworkMonitor,
    private val prefs: ListPrefs,
) : ViewModel() {
    private var songs: List<Song> = emptyList()

    private val _state = MutableStateFlow(
        ArtistPageUi(repo.artists.value.value?.firstOrNull { it.key == key } ?: Artist(key), sort = prefs.sort(PREF, ARTIST_SONG_SORTS)),
    )
    val state: StateFlow<ArtistPageUi> = _state.asStateFlow()

    init {
        repo.cachedSongs(key)?.let { saved ->
            songs = saved.songs
            _state.update { it.copy(artist = saved.artist) }
            show { copy(loading = false) }
        }
        refresh()
        network.online.drop(1).filter { it && _state.value.list.let { l -> l.fromCache || l.error != null } }.onEach { refresh() }.launchIn(viewModelScope)
    }

    private fun show(change: SongListUi.() -> SongListUi = { this }) = _state.update { s ->
        val sorted = ListRules.songs(songs, s.sort)
        val list = s.list.change()
        s.copy(list = list.copy(songs = sorted, shown = ListRules.searchSongs(sorted, list.query)))
    }

    fun onQueryChange(text: String) = show { copy(query = text) }

    fun sortBy(by: SortKey) {
        _state.update { it.copy(sort = it.sort.choose(by)) }
        prefs.setSort(PREF, _state.value.sort)
        show()
    }

    fun refresh() {
        show { copy(refreshing = songs.isNotEmpty(), loading = songs.isEmpty(), error = null) }
        viewModelScope.launch {
            try {
                val loaded = repo.songs(key)
                songs = loaded.value.songs
                _state.update { it.copy(artist = loaded.value.artist, gone = false) }
                show { copy(loading = false, refreshing = false, fromCache = loaded.fromCache, error = null) }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                val gone = t is ApiException && t.code == 404
                if (gone) songs = emptyList()
                _state.update { it.copy(gone = gone) }
                show { copy(loading = false, refreshing = false, error = if (gone) null else PlaylistRepository.describe(t)) }
            }
        }
    }

    private companion object {
        const val PREF = "artist-songs"
    }
}

@Composable
fun ArtistScreen(viewModel: ArtistViewModel, downloads: DownloadSnapshot, online: Boolean, actions: AppActions, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val artist = state.artist
    val name = artist.name.ifBlank { "Artist" }
    var menu by remember { mutableStateOf(false) }
    SongListPage(
        state.list, "Artist", name, PlayContext.artist(artist.key, name), downloads, online, actions, "Search songs by $name",
        SortState(ARTIST_SONG_SORTS.map { SortChoice(it.wire, it.label) }, state.sort.key.wire, state.sort.ascending) { viewModel.sortBy(SortKey.of(it)!!) },
        onQuery = viewModel::onQueryChange, onRefresh = viewModel::refresh, onBack = onBack, onMore = { menu = true },
        // Their own songs need no way here; one with others on it still leads to them.
        menu = { SongMenu(it, artistItem = nameKey(it.artist) != nameKey(name)) },
        emptyText = if (state.gone) "Nobody in the library goes by this name now." else "No songs here yet.",
    ) { ArtistArt(name, artist.coverYoutubeId, size = HeaderCover) }
    if (menu) {
        val songs = state.list.songs
        AppSheet({ menu = false }, tag = "artist-sheet", header = { SheetHeader(name, songCount(songs.size)) { ArtistArt(name, artist.coverYoutubeId, size = 48.dp) } }) { close ->
            SheetItem("Play next", AppIcons.PlayNext, "menu-play-next", enabled = songs.isNotEmpty()) { close { actions.enqueue(songs, true) } }
            SheetItem("Add to queue", AppIcons.AddToQueue, "menu-queue", enabled = songs.isNotEmpty()) { close { actions.enqueue(songs, false) } }
            SheetItem("Add to playlist", AppIcons.Add, "menu-add-to-playlist", enabled = online && songs.isNotEmpty(), trailing = AppIcons.ChevronRight) { close { actions.addToPlaylist(songs) } }
            SheetItem("Download all", AppIcons.Download, "download-all", if (online) null else "Needs a connection", enabled = online && songs.isNotEmpty()) { close { actions.download(songs) } }
        }
    }
}
