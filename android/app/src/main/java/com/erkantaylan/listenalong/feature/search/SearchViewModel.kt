package com.erkantaylan.listenalong.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.ArtistRepository
import com.erkantaylan.listenalong.core.data.LibraryLoad
import com.erkantaylan.listenalong.core.data.LibraryRepository
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.data.RecentItem
import com.erkantaylan.listenalong.core.data.RecentSearch
import com.erkantaylan.listenalong.core.data.RecentsStore
import com.erkantaylan.listenalong.core.data.ServerConfig
import com.erkantaylan.listenalong.core.domain.SearchRules
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.network.NetworkMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A recent search as it is drawn; a playlist's name is the live one. */
data class RecentRow(val search: RecentSearch, val title: String, val sub: String?, val playlist: Playlist? = null)

data class SearchUi(
    val signedIn: Boolean = false,
    val query: String = "",
    /** "all", "songs", "artists" or "playlists". */
    val kind: String = ALL,
    val songs: List<Song> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** The songs of this query are still on their way. */
    val searching: Boolean = false,
    /** The server cannot be reached: the songs are this phone's. */
    val offline: Boolean = false,
    val error: String? = null,
    val recents: List<RecentRow> = emptyList(),
) {
    val nothing: Boolean get() = songs.isEmpty() && artists.isEmpty() && playlists.isEmpty()

    companion object {
        const val ALL = "all"
        /** How many of each kind "All" shows. */
        const val TOP = 6
    }
}

/**
 * The Search tab: songs ranked by the server as you type (which folds Turkish
 * letters), artists and playlists ranked here from the lists the app already
 * has, so a playlist you cannot see can never turn up. Offline it searches
 * this phone. A search is remembered when one of its results is used.
 */
class SearchViewModel(
    private val config: StateFlow<ServerConfig>,
    private val network: NetworkMonitor,
    private val library: LibraryRepository,
    private val artists: ArtistRepository,
    private val playlists: PlaylistRepository,
    private val recents: RecentsStore,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUi(signedIn = config.value.signedIn))
    val state: StateFlow<SearchUi> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        config.onEach { c ->
            _state.update { it.copy(signedIn = c.signedIn, songs = emptyList()) }
            if (_state.value.query.isNotBlank()) search(0)
        }.launchIn(viewModelScope)
        combine(recents.recents, playlists.observePlaylists()) { r, live -> rows(r.searches, live) }
            .onEach { rows -> _state.update { it.copy(recents = rows) } }.launchIn(viewModelScope)
        combine(artists.artists, playlists.observePlaylists()) { _, _ -> }.onEach { rankNames() }.launchIn(viewModelScope)
        // Back online, or gone: the same words again, over there or here.
        network.online.drop(1).onEach { if (_state.value.query.isNotBlank()) search(0) }.launchIn(viewModelScope)
        if (config.value.signedIn) viewModelScope.launch { artists.refresh(force = false) }
    }

    private fun rows(searches: List<RecentSearch>, live: List<Playlist>): List<RecentRow> {
        val byId = live.associateBy { it.id }
        return searches.mapNotNull { s ->
            val item = s.item ?: return@mapNotNull RecentRow(s, s.text.orEmpty(), null)
            when (item.type) {
                // Gone, or private by now: dropped without a word, its name is not ours to show.
                "playlist" -> byId[item.id]?.let { RecentRow(s, it.displayName, "Playlist · ${it.ownerLine}", it) }
                "artist" -> RecentRow(s, item.name, "Artist")
                else -> RecentRow(s, item.name, listOfNotNull("Song", item.sub?.takeIf { it.isNotBlank() }).joinToString(" · "))
            }
        }
    }

    private fun rankNames() = _state.update {
        it.copy(
            artists = SearchRules.rankArtists(artists.artists.value.value.orEmpty(), it.query, NAMES),
            playlists = SearchRules.rankPlaylists(playlists.cachedPlaylists().orEmpty(), it.query, NAMES),
        )
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        rankNames()
        search(DEBOUNCE_MS)
    }

    fun setKind(kind: String) = _state.update { it.copy(kind = kind) }

    fun retry() = search(0)

    private fun search(wait: Long) {
        searchJob?.cancel()
        val query = _state.value.query
        if (query.isBlank()) {
            _state.update { it.copy(songs = emptyList(), searching = false, error = null, offline = false, kind = SearchUi.ALL) }
            return
        }
        _state.update { it.copy(searching = true, error = null) }
        searchJob = viewModelScope.launch {
            delay(wait)
            try {
                val load = library.search(query, SONGS)
                _state.update {
                    when (load) {
                        is LibraryLoad.Online -> it.copy(songs = load.page.songs, searching = false, offline = false)
                        is LibraryLoad.Offline -> it.copy(songs = load.songs, searching = false, offline = true)
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _state.update { it.copy(searching = false, songs = emptyList(), error = PlaylistRepository.describe(t)) }
            }
        }
    }

    // --- Recent searches ------------------------------------------------------

    fun used(song: Song) = recents.searchedItem(RecentItem("song", song.id, song.title, song.artist.takeIf { it != "Unknown" }, song.youtubeId))

    fun used(artist: Artist) = recents.searchedItem(RecentItem("artist", artist.key, artist.name, cover = artist.coverYoutubeId))

    fun used(playlist: Playlist) = recents.searchedItem(RecentItem("playlist", playlist.id, playlist.displayName))

    /** "Show all songs" or the keyboard's Search: the words themselves were what was wanted. */
    fun usedText() = recents.searchedText(_state.value.query)

    fun removeRecent(row: RecentRow) = recents.removeSearch(row.search.key)

    fun clearRecents() = recents.clearSearches()

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val SONGS = 50
        const val NAMES = 30
    }
}
