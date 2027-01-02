package com.erkantaylan.listenalong.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.Alert
import com.erkantaylan.listenalong.core.designsystem.AlertKind
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.CardCover
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.MediaCard
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.RootHeader
import com.erkantaylan.listenalong.core.designsystem.SecondaryButton
import com.erkantaylan.listenalong.core.designsystem.Shelf
import com.erkantaylan.listenalong.core.designsystem.SkeletonShelf
import com.erkantaylan.listenalong.core.designsystem.Tile
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ArtistArt
import com.erkantaylan.listenalong.core.ui.IconArt
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.songCount

/** The newer version's card: dismissible, never forced. */
class UpdateCard(val version: String, val onDownload: () -> Unit, val onLater: () -> Unit)

@Composable
fun HomeScreen(viewModel: HomeViewModel, actions: AppActions, signInNote: String?, update: UpdateCard?, onNewPlaylist: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now = LocalPlaying.current
    val list = rememberLazyListState()
    ScrollToTop(list)

    Column(Modifier.fillMaxSize()) {
        RootHeader("Home") { IconAction(AppIcons.Settings, "Settings", tag = "settings", onClick = actions.openSettings) }
        if (!state.signedIn) {
            SignedOut(actions, signInNote)
            return@Column
        }
        Refreshable(state.refreshing, { viewModel.refresh() }) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
                if (!state.online) item(key = "offline") { OfflineLine("Offline. Showing what is on this phone.") }
                if (update != null) item(key = "update") {
                    Alert("Version ${update.version} is available.", AlertKind.INFO, Modifier.padding(horizontal = Dimens.inset, vertical = 8.dp), AppIcons.Download) {
                        QuietButton("Later", update.onLater, accent = false, tag = "update-later")
                        QuietButton("Download", update.onDownload, tag = "update-download")
                    }
                }
                state.error?.let { error -> item(key = "error") { LoadError("Some of this could not be loaded: $error", { viewModel.refresh() }) } }
                if (state.loading) items(3, key = { "skeleton-$it" }) { SkeletonShelf() }

                // --- Tiles -----------------------------------------------------------
                val columns = 2
                val tiles: List<Playlist?> = if (state.radio) state.tiles + null else state.tiles
                if (!state.loading) itemsIndexed(tiles.chunked(columns), key = { i, _ -> "tiles-$i" }, contentType = { _, _ -> "tiles" }) { _, row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.inset, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val left = RoundedCornerShape(topStart = Dimens.controlRadius, bottomStart = Dimens.controlRadius)
                        row.forEach { playlist ->
                            if (playlist == null) {
                                Tile("Radio", "tile:radio", actions.openRadio, Modifier.weight(1f), current = now.contextKey == PlayContext.Radio.key, playing = now.playing) {
                                    IconArt(AppIcons.Radio, Palette.cover5, size = 56.dp, shape = left)
                                }
                            } else {
                                Tile(playlist.displayName, "tile:${playlist.id}", { actions.openPlaylist(playlist.id) }, Modifier.weight(1f),
                                     onLongClick = { actions.playlistMenu(playlist) },
                                     current = now.contextKey == PlayContext.playlist(playlist.id, "").key, playing = now.playing) {
                                    CoverTile(playlist.id, playlist.displayName, size = 56.dp, shape = left)
                                }
                            }
                        }
                        if (row.size < columns) Box(Modifier.weight(1f))
                    }
                }

                if (state.jumpBack.isNotEmpty()) item(key = "jump", contentType = "shelf") {
                    Section {
                        Shelf("Jump back in", "jump") {
                            items(state.jumpBack, key = { it.key }) { JumpCard(it, actions) }
                        }
                    }
                }
                if (state.recentlyAdded.isNotEmpty()) item(key = "recent", contentType = "shelf") {
                    Section {
                        Shelf("Recently added", "recent", onShowAll = { actions.openLibrary("songs") }) {
                            itemsIndexed(state.recentlyAdded, key = { _, s -> s.id }) { i, song ->
                                MediaCard(
                                    song.title.ifBlank { "Untitled" }, song.artist.takeIf { it != "Unknown" }, "card:${song.id}",
                                    onClick = { actions.play(state.recentlyAdded, i, PlayContext.RecentlyAdded, false, null) },
                                    onLongClick = { actions.songMenu(SongMenu(song)) }, current = now.songId == song.id, playing = now.playing,
                                ) { SongArt(song.id, song.youtubeId, song.artist, size = CardCover) }
                            }
                        }
                    }
                }
                if (state.artists.isNotEmpty()) item(key = "artists", contentType = "shelf") {
                    Section {
                        Shelf("Artists", "artists", onShowAll = { actions.openLibrary("artists") }) {
                            items(state.artists, key = { it.key }) { artist ->
                                MediaCard(
                                    artist.name, songCount(artist.count), "card:artist:${artist.key}", onClick = { actions.openArtist(artist.key) },
                                    current = now.contextKey == PlayContext.artist(artist.key, "").key, playing = now.playing, centred = true,
                                ) { ArtistArt(artist.name, artist.coverYoutubeId, size = CardCover) }
                            }
                        }
                    }
                }
                if (state.yours.isNotEmpty() || (!state.loading && state.online)) item(key = "yours", contentType = "shelf") {
                    Section {
                        if (state.yours.isEmpty()) {
                            EmptyState("You have no playlists yet.") { SecondaryButton("New playlist", onNewPlaylist, icon = AppIcons.Add, tag = "new-playlist") }
                        } else {
                            Shelf("Your playlists", "yours", onShowAll = { actions.openLibrary("playlists") },
                                  headerAction = { if (state.online) IconAction(AppIcons.Add, "New playlist", tag = "new-playlist", onClick = onNewPlaylist) }) {
                                items(state.yours, key = { it.id }) { PlaylistCard(it, actions) }
                            }
                        }
                    }
                }
                if (state.others.isNotEmpty()) item(key = "public", contentType = "shelf") {
                    Section {
                        Shelf("Public playlists", "public") { items(state.others, key = { it.id }) { PlaylistCard(it, actions) } }
                    }
                }
                if (!state.online && state.tiles.isEmpty()) item(key = "nothing-offline") {
                    EmptyState("No playlist is downloaded.", "Songs you downloaded are in the Library.") {
                        SecondaryButton("Show downloads", { actions.openLibrary("downloads") }, tag = "show-downloads")
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) = Column {
    Spacer(Modifier.height(Dimens.section - 8.dp))
    content()
}

@Composable
private fun PlaylistCard(playlist: Playlist, actions: AppActions) {
    val now = LocalPlaying.current
    MediaCard(
        playlist.displayName, if (playlist.isOwner) songCount(playlist.songCount) else playlist.ownerLine, "card:playlist:${playlist.id}",
        onClick = { actions.openPlaylist(playlist.id) }, onLongClick = { actions.playlistMenu(playlist) },
        current = now.contextKey == PlayContext.playlist(playlist.id, "").key, playing = now.playing,
    ) { CoverTile(playlist.id, playlist.displayName, size = CardCover) }
}

@Composable
private fun JumpCard(jump: Jump, actions: AppActions) {
    val now = LocalPlaying.current
    val current = now.contextKey == jump.key
    when (jump) {
        is Jump.OfPlaylist -> PlaylistCard(jump.playlist, actions)
        is Jump.OfArtist -> MediaCard(jump.artist.name, "Artist", "card:jump:${jump.key}", { actions.openArtist(jump.artist.key) }, current = current, playing = now.playing, centred = true) {
            ArtistArt(jump.artist.name, jump.artist.coverYoutubeId, size = CardCover)
        }
        is Jump.OfAlbum -> MediaCard(jump.album.name, jump.album.artist.ifBlank { "Album" }, "card:jump:${jump.key}", { actions.openAlbum(jump.album.key) }, current = current, playing = now.playing) {
            SongArt(null, jump.album.coverYoutubeId, jump.album.artist, size = CardCover)
        }
        Jump.OfRadio -> MediaCard("Radio", "Every song, shuffled", "card:jump:radio", actions.openRadio, current = current, playing = now.playing) {
            IconArt(AppIcons.Radio, Palette.cover5, size = CardCover)
        }
    }
}

/** Signed out: what the app is for, and the one thing to do. */
@Composable
private fun SignedOut(actions: AppActions, note: String?) {
    Column(Modifier.padding(horizontal = Dimens.inset, vertical = 12.dp)) {
        Text("Your music, and everyone's", style = Type.heading, color = Palette.fg)
        Text(
            "Sign in with your listen-along account to see the library and the playlists. The sign-in page of ${actions.serverName()} opens in the browser and sends you back here.",
            style = Type.row.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = Palette.fg2, modifier = Modifier.padding(top = 8.dp),
        )
        if (note != null) Alert(note, AlertKind.WARNING, Modifier.padding(top = 16.dp))
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Sign in", actions.signIn, tag = "sign-in")
            SecondaryButton("Downloads", { actions.openLibrary("downloads") }, tag = "show-downloads")
        }
        Text("Songs on this phone play without signing in.", style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(top = 12.dp))
    }
}
