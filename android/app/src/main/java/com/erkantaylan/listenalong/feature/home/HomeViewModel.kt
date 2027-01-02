package com.erkantaylan.listenalong.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.ArtistRepository
import com.erkantaylan.listenalong.core.data.LibraryLoad
import com.erkantaylan.listenalong.core.data.LibraryRepository
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.data.Recents
import com.erkantaylan.listenalong.core.data.ServerConfig
import com.erkantaylan.listenalong.core.data.StationRepository
import com.erkantaylan.listenalong.core.domain.Album
import com.erkantaylan.listenalong.core.domain.ArtistRules
import com.erkantaylan.listenalong.core.domain.HomeRules
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.SortOrder
import com.erkantaylan.listenalong.core.network.NetworkMonitor
import com.erkantaylan.listenalong.core.storage.SavedCopy
import com.erkantaylan.listenalong.core.storage.TextStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

/** Something on "Jump back in", looked up in the live lists. */
sealed interface Jump {
    val key: String

    data class OfPlaylist(val playlist: Playlist) : Jump {
        override val key get() = "playlist:${playlist.id}"
    }

    data class OfArtist(val artist: Artist) : Jump {
        override val key get() = "artist:${artist.key}"
    }

    data class OfAlbum(val album: Album) : Jump {
        override val key get() = "album:${album.key}"
    }

    data object OfRadio : Jump {
        override val key get() = "radio:all"
    }
}

data class HomeUi(
    val signedIn: Boolean = false,
    /** Nothing is known yet, not even a saved copy. */
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val online: Boolean = true,
    val error: String? = null,
    val tiles: List<Playlist> = emptyList(),
    val radio: Boolean = true,
    val jumpBack: List<Jump> = emptyList(),
    val recentlyAdded: List<Song> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val yours: List<Playlist> = emptyList(),
    val others: List<Playlist> = emptyList(),
)

/**
 * Home (DESIGN.md 6.1): tiles, what was played lately, the newest songs, the
 * artists and the playlists. Everything is drawn from the shared lists, whose
 * saved copies are there at once; this only asks for them again. Offline it
 * leaves the downloaded playlists and what can still play.
 */
class HomeViewModel(
    private val config: StateFlow<ServerConfig>,
    private val network: NetworkMonitor,
    private val playlists: PlaylistRepository,
    private val library: LibraryRepository,
    private val artists: ArtistRepository,
    private val stations: StationRepository,
    private val recents: StateFlow<Recents>,
    private val statuses: StateFlow<Map<String, PlaylistDownloadStatus>>,
    recentStore: TextStore,
    private val key: () -> String,
    /** After the playlists came from the server: downloaded playlists sync too. */
    private val onRefreshed: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val savedRecent = SavedCopy(recentStore, ListSerializer(Song.serializer()))
    private val newest = MutableStateFlow(savedRecent.read(key())?.value.orEmpty())

    private data class Load(val refreshing: Boolean = false, val done: Boolean = false, val error: String? = null)
    private val load = MutableStateFlow(Load())

    private val lists = combine(playlists.observePlaylists(), artists.artists, stations.songs, stations.albums, newest) { p, a, s, _, songs -> Lists(p, a.value.orEmpty(), s.supported, songs) }
    private class Lists(val playlists: List<Playlist>, val artists: List<Artist>, val radio: Boolean, val newest: List<Song>)

    val state: StateFlow<HomeUi> = combine(lists, recents, network.online, load, statuses, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeUi(signedIn = config.value.signedIn, online = network.online.value, loading = true))

    init {
        config.onEach { c ->
            newest.value = savedRecent.read(key())?.value.orEmpty()
            load.value = Load()
            if (c.signedIn) refresh(quiet = true)
        }.launchIn(viewModelScope)
        network.online.drop(1).filter { it }.onEach { refresh(quiet = true) }.launchIn(viewModelScope)
    }

    private fun build(lists: Lists, recents: Recents, online: Boolean, load: Load, statuses: Map<String, PlaylistDownloadStatus>): HomeUi {
        // Offline, only what is on the phone is worth a place.
        val usable = if (online) lists.playlists else lists.playlists.filter { it.id in statuses }
        val byId = usable.associateBy { it.id }
        val artistsBy = lists.artists.associateBy { it.key }
        val jump = recents.contexts.mapNotNull { c ->
            when (c.kind) {
                ContextType.PLAYLIST -> byId[c.id]?.let(Jump::OfPlaylist)
                ContextType.ARTIST -> artistsBy[c.id]?.takeIf { online }?.let(Jump::OfArtist)
                ContextType.ALBUM -> stations.album(c.id)?.takeIf { online }?.let(Jump::OfAlbum)
                ContextType.RADIO -> Jump.OfRadio.takeIf { online && lists.radio }
                else -> null
            }
        }.take(HomeRules.CARDS)
        val empty = lists.playlists.isEmpty() && lists.artists.isEmpty() && lists.newest.isEmpty()
        return HomeUi(
            signedIn = config.value.signedIn,
            loading = empty && !load.done && online,
            refreshing = load.refreshing,
            online = online,
            error = load.error.takeIf { online },
            tiles = HomeRules.tiles(usable, recents.playlistsAt),
            radio = lists.radio && online,
            jumpBack = jump,
            recentlyAdded = if (online) lists.newest else emptyList(),
            artists = if (online) ArtistRules.shelf(lists.artists) else emptyList(),
            yours = HomeRules.yours(usable),
            others = HomeRules.others(usable),
        )
    }

    fun refresh(quiet: Boolean = false) {
        if (!config.value.signedIn) return
        load.value = load.value.copy(refreshing = true, error = null)
        viewModelScope.launch {
            val owner = key()
            val failed = coroutineScope {
                val lists = async { attempt { if (!playlists.playlists().fromCache) onRefreshed() } }
                val songs = async {
                    attempt {
                        val page = library.firstPage("", SortOrder.RECENT, brokenOnly = false)
                        if (page is LibraryLoad.Online && owner == key()) {
                            newest.value = page.page.songs.take(NEWEST)
                            savedRecent.write(owner, newest.value, now())
                        }
                    }
                }
                val names = async { artists.refresh(force = !quiet) }
                val station = async { stations.refresh(force = !quiet) }
                names.await()
                station.await()
                lists.await() ?: songs.await()
            }
            load.value = Load(done = true, error = failed)
        }
    }

    /** Runs [block]; what went wrong in words, or null. */
    private suspend fun attempt(block: suspend () -> Unit): String? = try {
        block()
        null
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        PlaylistRepository.describe(t)
    }

    private companion object {
        const val NEWEST = 20
    }
}
