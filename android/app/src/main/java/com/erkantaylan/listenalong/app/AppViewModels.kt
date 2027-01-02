package com.erkantaylan.listenalong.app

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.erkantaylan.listenalong.feature.albums.AlbumViewModel
import com.erkantaylan.listenalong.feature.albums.AlbumsViewModel
import com.erkantaylan.listenalong.feature.artists.ArtistViewModel
import com.erkantaylan.listenalong.feature.artists.ArtistsViewModel
import com.erkantaylan.listenalong.feature.downloads.OnDeviceViewModel
import com.erkantaylan.listenalong.feature.home.HomeViewModel
import com.erkantaylan.listenalong.feature.library.LibraryViewModel
import com.erkantaylan.listenalong.feature.playlists.AddSongsViewModel
import com.erkantaylan.listenalong.feature.playlists.AddToPlaylistViewModel
import com.erkantaylan.listenalong.feature.playlists.PlaylistActionsViewModel
import com.erkantaylan.listenalong.feature.playlists.PlaylistViewModel
import com.erkantaylan.listenalong.feature.playlists.PlaylistsViewModel
import com.erkantaylan.listenalong.feature.radio.RadioViewModel
import com.erkantaylan.listenalong.feature.search.SearchViewModel
import com.erkantaylan.listenalong.feature.settings.SettingsViewModel

/**
 * The ViewModel factories: the one place that knows which pieces of the
 * [AppContainer] each screen's ViewModel gets. A ViewModel never sees the
 * container, so its tests pass fakes for exactly these.
 */
object AppViewModels {

    fun app(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { AppViewModel(c.settings.config, c.connectivity, c.reports, c.downloads, c.messages, syncCovers = { c.coverSync.sync() }, updates = c.appUpdates) }
    }

    fun home(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            HomeViewModel(
                c.settings.config, c.connectivity, c.playlists, c.library, c.artists, c.stations, c.recents.recents, c.playlistStatuses,
                c.recentlyAddedStore, c::owner, onRefreshed = { c.requestSync() },
            )
        }
    }

    fun search(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { SearchViewModel(c.settings.config, c.connectivity, c.library, c.artists, c.playlists, c.recents) }
    }

    fun library(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { LibraryViewModel(c.settings.config, c.connectivity, c.library, c.downloads, c.reports, c.listPrefs) }
    }

    fun playlists(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            PlaylistsViewModel(
                c.settings.config, c.connectivity, c.playlists, c.messages, c.playlistStatuses, onRefreshed = { c.requestSync() },
                recents = c.recents.recents, prefs = c.listPrefs,
            )
        }
    }

    fun playlist(c: AppContainer, id: String): ViewModelProvider.Factory = viewModelFactory {
        initializer { PlaylistViewModel(id, c.connectivity, c.playlists, c.downloads, c.messages, c.playlistDownloads, c.playlistStatuses, c.listPrefs) }
    }

    fun playlistActions(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { PlaylistActionsViewModel(c.playlists, c.messages, c.playlistDownloads, c.listPrefs) }
    }

    fun addToPlaylist(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { AddToPlaylistViewModel(c.playlists, c.messages, c.recents.recents) }
    }

    fun addSongs(c: AppContainer, playlistId: String): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            AddSongsViewModel(playlistId, c.library, c.playlists, c.recents.recents, c.messages, findSong = { id -> c.stations.songs.value.value?.firstOrNull { it.id == id } })
        }
    }

    fun artists(c: AppContainer): ViewModelProvider.Factory = viewModelFactory { initializer { ArtistsViewModel(c.artists, c.listPrefs) } }

    fun artist(c: AppContainer, key: String): ViewModelProvider.Factory = viewModelFactory {
        initializer { ArtistViewModel(key, c.artists, c.connectivity, c.listPrefs) }
    }

    fun albums(c: AppContainer): ViewModelProvider.Factory = viewModelFactory { initializer { AlbumsViewModel(c.stations, c.listPrefs) } }

    fun album(c: AppContainer, key: String): ViewModelProvider.Factory = viewModelFactory { initializer { AlbumViewModel(key, c.stations) } }

    fun radio(c: AppContainer): ViewModelProvider.Factory = viewModelFactory { initializer { RadioViewModel(c.stations, c.radio) } }

    fun onDevice(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { OnDeviceViewModel(c.downloads, c.messages, c.playlistDownloads, c.playlistStatuses, c.playlists, c.listPrefs) }
    }

    fun settings(c: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer { SettingsViewModel(c.settings, c.auth, c.account, c.downloads, c.messages, c.settings, c.appUpdates, onSignOut = { c.recents.clear() }) }
    }
}
