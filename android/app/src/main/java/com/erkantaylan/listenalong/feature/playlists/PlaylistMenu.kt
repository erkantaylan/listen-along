package com.erkantaylan.listenalong.feature.playlists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.ListPrefs
import com.erkantaylan.listenalong.core.data.PlaylistDownloads
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.ConfirmDialog
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.SheetDivider
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.designsystem.TextPromptDialog
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.Visibility
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.StopDownloadDialog
import com.erkantaylan.listenalong.core.ui.UserMessages
import com.erkantaylan.listenalong.core.ui.songCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * What a playlist's menu does, from wherever it was opened: a row, a card, a
 * tile, or its own page. One per app (the shell hosts the menu).
 */
class PlaylistActionsViewModel(
    private val repo: PlaylistRepository,
    private val messages: UserMessages,
    private val playlistDownloads: PlaylistDownloads,
    private val prefs: ListPrefs,
) : ViewModel() {

    private val _deleted = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** A playlist deleted from a menu: its page closes if it is open. */
    val deleted: SharedFlow<String> = _deleted.asSharedFlow()

    /** The playlist's songs in the order its page shows, then [then]. */
    fun withSongs(playlist: Playlist, then: (List<Song>) -> Unit) = mutate("load ${playlist.displayName}") {
        val entries = repo.songs(playlist.id).value.songs
        val songs = ListRules.playlist(entries, prefs.playlistSort(playlist.id)).mapNotNull { it.toSong() }
        if (songs.isEmpty()) messages.say("${playlist.displayName} has no songs to play") else then(songs)
    }

    /** A new playlist from Home; [then] opens it. */
    fun create(name: String, visibility: Visibility, then: (id: String) -> Unit) = mutate("create the playlist") {
        val created = repo.create(name, visibility)
        messages.say("Created ${created.displayName}")
        then(created.id)
    }

    fun setPinned(playlist: Playlist, pinned: Boolean) = mutate(if (pinned) "pin the playlist" else "unpin the playlist") {
        repo.setPinned(playlist.id, pinned)
        messages.say(if (pinned) "Pinned ${playlist.displayName}" else "Unpinned ${playlist.displayName}")
    }

    fun rename(playlist: Playlist, name: String) = mutate("rename the playlist") { repo.rename(playlist.id, name) }

    fun toggleVisibility(playlist: Playlist) = mutate("change the visibility") {
        val updated = repo.setVisibility(playlist.id, if (playlist.isPrivate) Visibility.PUBLIC else Visibility.PRIVATE)
        messages.say(PlaylistsViewModel.visibilityMessage(updated))
    }

    fun delete(playlist: Playlist) = mutate("delete the playlist") {
        repo.delete(playlist.id)
        messages.say("Deleted ${playlist.displayName}")
        _deleted.tryEmit(playlist.id)
    }

    fun startDownload(playlist: Playlist) = mutate("turn Download on") { playlistDownloads.enable(playlist) }

    fun stopDownload(playlist: Playlist, removeFiles: Boolean) = mutate("turn Download off") {
        messages.say(stoppedMessage(removeFiles, playlistDownloads.disable(playlist.id, removeFiles)))
    }

    private fun mutate(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                messages.say("Could not $what: ${PlaylistRepository.describe(t)}")
            }
        }
    }

    companion object {
        fun stoppedMessage(removeFiles: Boolean, removed: Int): String = when {
            !removeFiles -> "Download turned off. The songs stay on this phone."
            removed == 0 -> "Download turned off"
            else -> "Download turned off, ${songCount(removed)} removed"
        }
    }
}

/** Which playlist's menu or dialog is open, if any. */
@Stable
class PlaylistMenuState {
    internal var menu by mutableStateOf<Playlist?>(null)
    internal var renaming by mutableStateOf<Playlist?>(null)
    internal var deleting by mutableStateOf<Playlist?>(null)
    internal var stopping by mutableStateOf<Playlist?>(null)
    fun open(playlist: Playlist) { menu = playlist }
    /** The page's Download button, when it is on. */
    fun askToStop(playlist: Playlist) { stopping = playlist }
}

@Composable
fun rememberPlaylistMenu(): PlaylistMenuState = remember { PlaylistMenuState() }

/** The playlist menu (DESIGN.md 5.7's order) and the dialogs it leads to. */
@Composable
fun PlaylistMenuHost(
    state: PlaylistMenuState,
    viewModel: PlaylistActionsViewModel,
    statuses: Map<String, PlaylistDownloadStatus>,
    online: Boolean,
    actions: AppActions,
    /** On the playlist's own page: Edit, and its own rename, visibility and delete. */
    onEdit: (() -> Unit)? = null,
    onRename: (Playlist, String) -> Unit = viewModel::rename,
    onToggleVisibility: (Playlist) -> Unit = viewModel::toggleVisibility,
    onDelete: (Playlist) -> Unit = viewModel::delete,
) {
    val needs = if (online) null else "Needs a connection"
    state.menu?.let { playlist ->
        val context = PlayContext.playlist(playlist.id, playlist.displayName)
        val downloading = (statuses[playlist.id] ?: PlaylistDownloadStatus.Off) != PlaylistDownloadStatus.Off
        AppSheet({ state.menu = null }, tag = "playlist-sheet", header = {
            SheetHeader(playlist.displayName, "${playlist.ownerLine} · ${songCount(playlist.songCount)}") { CoverTile(playlist.id, playlist.displayName, size = 48.dp) }
        }) { close ->
            val some = playlist.songCount > 0
            SheetItem("Play", AppIcons.Play, "menu-play", enabled = some) { close { viewModel.withSongs(playlist) { actions.play(it, 0, context, false, null) } } }
            SheetItem("Play next", AppIcons.PlayNext, "menu-play-next", enabled = some) { close { viewModel.withSongs(playlist) { actions.enqueue(it, true) } } }
            SheetItem("Add to queue", AppIcons.AddToQueue, "menu-queue", enabled = some) { close { viewModel.withSongs(playlist) { actions.enqueue(it, false) } } }
            if (downloading) {
                SheetItem("Stop downloading", AppIcons.DownloadedCircle, "menu-download-playlist") { close { state.stopping = playlist } }
            } else {
                SheetItem("Download", AppIcons.DownloadCircleOutline, "menu-download-playlist", needs, enabled = online && some) {
                    close { actions.beforeDownload(); viewModel.startDownload(playlist) }
                }
            }
            SheetItem(if (playlist.pinnedByMe) "Unpin" else "Pin", AppIcons.Pin, "menu-pin", needs, enabled = online) {
                close { viewModel.setPinned(playlist, !playlist.pinnedByMe) }
            }
            if (onEdit != null) SheetItem("Edit song order", AppIcons.Edit, "edit-playlist", needs, enabled = online) { close(onEdit) }
            if (playlist.canManage) {
                SheetDivider()
                SheetItem("Rename", AppIcons.Edit, "menu-rename", needs, enabled = online) { close { state.renaming = playlist } }
                SheetItem(if (playlist.isPrivate) "Make public" else "Make private", if (playlist.isPrivate) AppIcons.Public else AppIcons.Lock,
                          "menu-visibility", needs, enabled = online) { close { onToggleVisibility(playlist) } }
                SheetDivider()
                SheetItem("Delete playlist", AppIcons.Delete, "menu-delete", needs, destructive = true, enabled = online) { close { state.deleting = playlist } }
            }
        }
    }
    state.renaming?.let { playlist ->
        TextPromptDialog(
            "Rename playlist", playlist.name.orEmpty(), "Playlist name", "Rename",
            onConfirm = { state.renaming = null; onRename(playlist, it) }, onDismiss = { state.renaming = null },
        )
    }
    state.deleting?.let { playlist ->
        ConfirmDialog(
            "Delete playlist?",
            "“${playlist.displayName}” and its song list will be deleted for everyone. The songs stay in the library, and downloaded files stay on this phone.",
            "Delete", destructive = true,
            onConfirm = { state.deleting = null; onDelete(playlist) }, onDismiss = { state.deleting = null },
        )
    }
    state.stopping?.let { playlist ->
        StopDownloadDialog(playlist.displayName, unavailable = false, onDismiss = { state.stopping = null }) { remove ->
            state.stopping = null
            viewModel.stopDownload(playlist, remove)
        }
    }
}
