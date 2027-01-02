package com.erkantaylan.listenalong.feature.downloads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.GroupLabel
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PlayButton
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.SecondaryButton
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.domain.toSong
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.formatBytes
import com.erkantaylan.listenalong.core.storage.FileNames
import com.erkantaylan.listenalong.core.storage.MediaStoreAudio
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ListRow
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.MusicAccessOffNotice
import com.erkantaylan.listenalong.core.ui.MusicAccessPrompt
import com.erkantaylan.listenalong.core.ui.PlaylistDownloadLine
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongRow
import com.erkantaylan.listenalong.core.ui.StopDownloadDialog
import com.erkantaylan.listenalong.core.ui.dimmed
import com.erkantaylan.listenalong.core.ui.songCount

/** Library ▸ Downloads: what is on this phone. The queue while it runs, downloaded playlists, then songs on their own. */
@Composable
fun DownloadsList(viewModel: OnDeviceViewModel, actions: AppActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var forgetting by remember { mutableStateOf<DeviceListPlaylist?>(null) }
    var menu by remember { mutableStateOf(false) }
    val snapshot = state.snapshot
    val now = LocalPlaying.current
    val context = PlayContext.Downloads
    val list = rememberLazyListState()
    ScrollToTop(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    val songs = state.songs
    // Play and Shuffle take everything on the phone, the playlists' songs included.
    val all = remember(state.allSongs) { state.allAsSongs }
    val own = remember(songs) { state.asSongs }
    val empty = snapshot.downloaded.isEmpty() && state.playlists.isEmpty() && snapshot.pending.isEmpty()

    Refreshable(state.refreshing, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "tools") {
                ListTools(
                    search, state.query, viewModel::onQueryChange, "Search downloads",
                    SortState(ListRules.DOWNLOAD_SORTS.map { SortChoice(it.wire, if (it == SortKey.DATE_ADDED) "Recently added" else it.label) }, state.sort.key.wire, state.sort.ascending) {
                        viewModel.sortBy(SortKey.of(it)!!)
                    },
                ) {
                    IconAction(AppIcons.Shuffle, "Shuffle play", tag = "shuffle-all", enabled = all.isNotEmpty(), toggled = if (now.contextKey == context.key) now.shuffle else null) {
                        actions.shufflePlay(now, context, all)
                    }
                    PlayButton(now.contextKey == context.key && now.playing, { actions.playOrPause(now, context, all) }, size = 40.dp, enabled = all.isNotEmpty())
                }
            }
            item(key = "facts") {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        if (snapshot.downloaded.isEmpty()) "Nothing on this phone yet" else "${songCount(snapshot.downloaded.size)} · ${formatBytes(state.totalBytes)} on this phone",
                        style = Type.meta, color = Palette.fg3, modifier = Modifier.weight(1f).padding(start = 16.dp),
                    )
                    IconAction(AppIcons.More, "More actions for downloads", tag = "menu:downloads", tint = Palette.fg3, modifier = Modifier.padding(end = 8.dp)) { menu = true }
                }
            }
            item(key = "notices") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    MusicAccessPrompt(Modifier.padding(vertical = 8.dp))
                    MusicAccessOffNotice(state.reclaimedCount, Modifier.padding(vertical = 8.dp))
                }
            }
            if (empty) item(key = "empty") {
                EmptyState("Nothing is downloaded yet.", "Download a song from its ⋮ menu, or a whole playlist on its page. It then plays with no connection.") {
                    SecondaryButton("Show playlists", { actions.openLibrary("playlists") }, tag = "show-playlists")
                }
            }
            if (snapshot.pending.isNotEmpty()) {
                item(key = "downloading-header") {
                    GroupLabel("Downloading ${songCount(snapshot.pending.size)}") { QuietButton("Cancel all", viewModel::cancelAll, accent = false, tag = "cancel-all") }
                }
                items(snapshot.pending, key = { "q-${it.id}" }, contentType = { "song" }) { song ->
                    SongRow(
                        tag = "pending:${song.id}", song = com.erkantaylan.listenalong.core.model.Song(song.id, song.youtubeId, song.title, song.artist),
                        title = song.title.ifBlank { FileNames.baseName(song.artist, song.title) }, durationSec = song.durationSec,
                        download = snapshot.stateOf(song.id), onClick = null, onMenu = null, onCancelDownload = { viewModel.cancel(song.id) }, marksPlaying = false,
                    )
                }
            }
            if (state.playlists.isNotEmpty()) {
                item(key = "playlists-header") { GroupLabel("Playlists") }
                items(state.playlists, key = { "p-${it.id}" }, contentType = { "playlist" }) { p ->
                    val gone = p.status is PlaylistDownloadStatus.Unavailable
                    ListRow("device-playlist:${p.id}", current = now.contextKey == PlayContext.playlist(p.id, "").key,
                            onClick = { if (gone) forgetting = p else actions.openPlaylist(p.id) }, onLongClick = { forgetting = p }) {
                        CoverTile(p.id, p.name, size = 48.dp, modifier = Modifier.dimmed(gone))
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                            Text(p.name, style = Type.row, color = if (gone) Palette.fg3 else Palette.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            PlaylistDownloadLine(p.status)
                        }
                        IconAction(AppIcons.DownloadedCircle, "Stop downloading ${p.name}", tag = "menu:device-playlist:${p.id}", tint = Palette.success, iconSize = 22.dp) { forgetting = p }
                    }
                }
            }
            if (songs.isNotEmpty()) {
                item(key = "songs-header") { GroupLabel(if (state.playlists.isEmpty()) "Songs" else "Songs downloaded on their own") }
                items(songs, key = { it.songId }, contentType = { "song" }) { local ->
                    val song = remember(local) { local.toSong() }
                    SongRow(
                        tag = "local:${local.songId}", song = song, title = local.title.ifBlank { local.displayName }, download = DownloadState.Done(local),
                        extraMeta = formatBytes(local.bytes),
                        onClick = { actions.play(own, songs.indexOfFirst { it.songId == local.songId }.coerceAtLeast(0), context, false, null) },
                        onMenu = { actions.songMenu(SongMenu(song)) },
                    )
                }
            } else if (state.query.isNotBlank() && state.playlists.isEmpty()) {
                item(key = "no-match") { NoMatch("downloads", state.query) { viewModel.onQueryChange(""); search.open = false } }
            } else if (state.playlists.isNotEmpty() && state.query.isBlank()) {
                item(key = "no-own-songs") {
                    Text("Every song here belongs to a downloaded playlist.", style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(16.dp))
                }
            }
            if (snapshot.downloaded.isNotEmpty()) item(key = "where") {
                Text("Saved as plain audio files in ${MediaStoreAudio.RELATIVE_PATH}", style = Type.small, color = Palette.fg4, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }
    }

    if (menu) {
        AppSheet({ menu = false }, tag = "downloads-sheet", header = { SheetHeader("Downloads", "${songCount(snapshot.downloaded.size)} · ${formatBytes(state.totalBytes)}") }) { close ->
            SheetItem("Find songs already in the folder", AppIcons.Search, "reclaim") { close(viewModel::refresh) }
            SheetItem("Download settings", AppIcons.Settings, "download-settings") { close(actions.openSettings) }
        }
    }
    forgetting?.let { p ->
        StopDownloadDialog(p.name, unavailable = p.status is PlaylistDownloadStatus.Unavailable, onDismiss = { forgetting = null }) { remove ->
            forgetting = null
            viewModel.forget(p.id, remove)
        }
    }
}
