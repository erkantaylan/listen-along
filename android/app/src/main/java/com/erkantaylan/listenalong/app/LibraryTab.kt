package com.erkantaylan.listenalong.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import com.erkantaylan.listenalong.core.designsystem.shortAndWide
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Kind
import com.erkantaylan.listenalong.core.designsystem.KindChips
import com.erkantaylan.listenalong.core.designsystem.RootHeader
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.SignInNeeded
import com.erkantaylan.listenalong.feature.albums.AlbumsList
import com.erkantaylan.listenalong.feature.artists.ArtistsList
import com.erkantaylan.listenalong.feature.downloads.DownloadsList
import com.erkantaylan.listenalong.feature.downloads.OnDeviceViewModel
import com.erkantaylan.listenalong.feature.library.LibrarySongs
import com.erkantaylan.listenalong.feature.playlists.PlaylistsList

/** The Library's kind chips, in order. */
object LibraryKinds {
    const val PLAYLISTS = "playlists"
    const val SONGS = "songs"
    const val ARTISTS = "artists"
    const val ALBUMS = "albums"
    const val DOWNLOADS = "downloads"

    fun shown(hasArtists: Boolean, hasAlbums: Boolean, downloading: Int): List<Kind> = listOfNotNull(
        Kind(PLAYLISTS, "Playlists"), Kind(SONGS, "Songs"), Kind(ARTISTS, "Artists").takeIf { hasArtists }, Kind(ALBUMS, "Albums").takeIf { hasAlbums },
        Kind(DOWNLOADS, "Downloads", count = downloading),
    )

    /** What is shown for a remembered [kind] that may not be there (no albums yet, another server). */
    fun valid(kind: String?, shown: List<Kind>): String = shown.firstOrNull { it.key == kind }?.key ?: PLAYLISTS
}

/**
 * The Library tab: the title row, the kind chips, and the chosen list. Here in
 * `app/` because it is the one page made of several features.
 */
@Composable
fun LibraryTab(
    container: AppContainer,
    kind: String,
    kinds: List<Kind>,
    onKind: (String) -> Unit,
    signedIn: Boolean,
    online: Boolean,
    device: OnDeviceViewModel,
    actions: AppActions,
) {
    val chosen = LibraryKinds.valid(kind, kinds)
    var creating by remember { mutableStateOf(false) }
    val places = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        val buttons: @Composable RowScope.() -> Unit = {
            if (chosen == LibraryKinds.PLAYLISTS && signedIn) {
                IconAction(AppIcons.Add, "New playlist", tag = "new-playlist", enabled = online, iconSize = 28.dp) { creating = true }
            }
            IconAction(AppIcons.Settings, "Settings", tag = "settings", onClick = actions.openSettings)
        }
        if (shortAndWide()) {
            // No room for a title over its chips: they name the place well enough.
            Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                KindChips(kinds, chosen, onKind, Modifier.weight(1f))
                buttons()
            }
        } else {
            RootHeader("Library", actions = buttons)
            KindChips(kinds, chosen, onKind)
        }
        Box(Modifier.fillMaxSize()) {
            // Each kind keeps its place in its list while another is looked at.
            places.SaveableStateProvider(chosen) {
                when {
                    chosen == LibraryKinds.DOWNLOADS -> DownloadsList(device, actions)
                    !signedIn -> SignInNeeded(actions)
                    chosen == LibraryKinds.SONGS -> LibrarySongs(viewModel(factory = AppViewModels.library(container)), actions)
                    chosen == LibraryKinds.ARTISTS -> ArtistsList(viewModel(factory = AppViewModels.artists(container)), online, actions)
                    chosen == LibraryKinds.ALBUMS -> AlbumsList(viewModel(factory = AppViewModels.albums(container)), online, actions)
                    else -> PlaylistsList(viewModel(factory = AppViewModels.playlists(container)), online, actions, creating) { creating = it }
                }
            }
        }
    }
}
