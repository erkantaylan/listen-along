package com.erkantaylan.listenalong.feature.playlists

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.ActionRow
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.ControlShape
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.FactsLine
import com.erkantaylan.listenalong.core.designsystem.HeaderCover
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.PageHeader
import com.erkantaylan.listenalong.core.designsystem.PageTopBar
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PlayButton
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton
import com.erkantaylan.listenalong.core.designsystem.ProgressRing
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.SecondaryButton
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.clickableNoRipple
import com.erkantaylan.listenalong.core.designsystem.dragHandle
import com.erkantaylan.listenalong.core.designsystem.longPressDrag
import com.erkantaylan.listenalong.core.designsystem.rememberCollapsed
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.designsystem.rememberReorderState
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.PlaylistEntry
import com.erkantaylan.listenalong.core.model.formatDuration
import com.erkantaylan.listenalong.core.model.lengthOf
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ListRow
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.PlaylistDownloadLine
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.RowText
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongRow
import com.erkantaylan.listenalong.core.ui.songCount

/** One playlist's page: its songs with search and sort, Play / Shuffle / Download / Add songs, and edit mode. */
@Composable
fun PlaylistScreen(
    viewModel: PlaylistViewModel,
    menuActions: PlaylistActionsViewModel,
    statuses: Map<String, PlaylistDownloadStatus>,
    online: Boolean,
    actions: AppActions,
    /** "Removed …" with Undo, in the app's snackbar; the result says whether Undo was tapped. */
    offerUndo: suspend (String) -> Boolean,
    onAddSongs: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val menu = rememberPlaylistMenu()
    val readOnly = state.fromCache || !online
    val canEdit = state.playlist?.editable == true && !readOnly
    LaunchedEffect(viewModel) { viewModel.closed.collect { onBack() } }

    // Going offline mid-edit: the changes so far are sent (or fail), editing ends.
    LaunchedEffect(canEdit) { if (!canEdit && state.editing) viewModel.finishEditing() }

    // Removed: "Undo" for a while, then it is sent to the server.
    val pending = state.pending
    LaunchedEffect(pending?.entry?.entryId) {
        if (pending == null) return@LaunchedEffect
        if (offerUndo("Removed “${pending.entry.cleanTitle.ifBlank { "song" }}”")) viewModel.undoRemove()
        else viewModel.commitPendingRemoval(pending.entry.entryId)
    }

    // Leaving the page (another tab, a page over it) takes the Undo away with it: the removal is sent now.
    DisposableEffect(viewModel) { onDispose { viewModel.commitPendingRemoval() } }

    if (state.editing) EditPlaylist(state, viewModel)
    else PlaylistPage(state, viewModel, online, canEdit, actions, menu, onAddSongs, onBack)

    // Back in edit mode leaves edit mode; otherwise it leaves the page.
    BackHandler(enabled = state.editing) { viewModel.finishEditing() }

    PlaylistMenuHost(
        menu, menuActions, statuses, online, actions,
        onEdit = if (canEdit && state.entries.size > 1) viewModel::startEditing else null,
        onRename = { _, name -> viewModel.rename(name) },
        onToggleVisibility = { viewModel.toggleVisibility() },
        onDelete = { viewModel.delete() },
    )
}

@Composable
private fun PlaylistPage(
    state: PlaylistDetailUi,
    viewModel: PlaylistViewModel,
    online: Boolean,
    canEdit: Boolean,
    actions: AppActions,
    menu: PlaylistMenuState,
    onAddSongs: () -> Unit,
    onBack: () -> Unit,
) {
    val snapshot by viewModel.downloadState.collectAsStateWithLifecycle()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val playlist = state.playlist
    val now = LocalPlaying.current
    val context = PlayContext.playlist(state.id, playlist?.displayName ?: "Playlist")
    val playingHere = now.contextKey == context.key
    val songs = state.songs
    val list = rememberLazyListState()
    ScrollToTop(list)
    val collapsed by rememberCollapsed(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    val play = { actions.playOrPause(now, context, songs) }

    Column(Modifier.fillMaxSize()) {
        PageTopBar(
            playlist?.displayName.orEmpty(), collapsed, onBack,
            play = { PlayButton(playingHere && now.playing, play, size = 36.dp, enabled = songs.isNotEmpty(), tag = "play-bar") },
        )
        if (state.gone) {
            EmptyState("This playlist is not here any more.", "It was deleted, or it is private now.") { SecondaryButton("Back", onBack) }
            return@Column
        }
        Refreshable(state.refreshing, { viewModel.refresh() }) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
                item(key = "header", contentType = "header") {
                    Column {
                        if (playlist != null) {
                            PageHeader(
                                kind = if (playlist.isPrivate) "Private playlist" else "Public playlist",
                                kindIcon = if (playlist.isPrivate) AppIcons.Lock else null,
                                title = playlist.displayName,
                                facts = {
                                    FactsLine(
                                        if (playlist.isOwner) "You" else playlist.ownerName,
                                        listOfNotNull(
                                            if (playlist.ownerId == null && !playlist.isOwner) "shared" else null,
                                            if (state.loading) songCount(playlist.songCount) else songCount(state.entries.size),
                                            lengthOf(state.entries.filter { it.playable }.map { it.durationRaw }),
                                        ),
                                    )
                                    DownloadLine(download, viewModel::retryDownload)
                                },
                            ) { CoverTile(playlist.id, playlist.displayName, size = HeaderCover) }
                        }
                        if (state.entries.isNotEmpty() && playlist != null) {
                            ActionRow(
                                playing = playingHere && now.playing, enabled = songs.isNotEmpty(), onPlay = play, onShuffle = null,
                            ) {
                                IconAction(AppIcons.Shuffle, "Shuffle play", tag = "shuffle-all", enabled = songs.isNotEmpty(), toggled = if (playingHere) now.shuffle else null) {
                                    actions.shufflePlay(now, context, songs)
                                }
                                DownloadToggle(download, enabled = download != PlaylistDownloadStatus.Off || (songs.isNotEmpty() && online)) {
                                    if (download == PlaylistDownloadStatus.Off) {
                                        actions.beforeDownload()
                                        viewModel.startDownload()
                                    } else menu.askToStop(playlist)
                                }
                                if (canEdit) IconAction(AppIcons.AddCircle, "Add songs", tag = "add-songs", onClick = onAddSongs)
                                Spacer(Modifier.weight(1f))
                                IconAction(AppIcons.More, "More actions for ${playlist.displayName}", tag = "menu:playlist:${playlist.id}") { menu.open(playlist) }
                            }
                        }
                    }
                }
                if (state.entries.isNotEmpty()) item(key = "tools", contentType = "tools") {
                    ListTools(
                        search, state.query, viewModel::onQueryChange, "Search in playlist",
                        SortState(ListRules.PLAYLIST_SORTS.map { SortChoice(it.wire, it.label, directional = it != SortKey.CUSTOM) }, state.sort.key.wire, state.sort.ascending) {
                            viewModel.sortBy(SortKey.of(it)!!)
                        },
                        count = if (state.query.isNotBlank()) "${state.shown.size} of ${songCount(state.entries.size)}" else null,
                    )
                }
                item(key = "notices", contentType = "notices") {
                    if (state.fromCache) OfflineLine("Offline. Saved ${ago(state.savedAt)}; changes need a connection.")
                    else if (!online) OfflineLine("Offline. Changes need a connection.")
                    state.error?.let { LoadError("This playlist could not be loaded: $it", { viewModel.refresh() }) }
                }
                when {
                    state.loading -> item(key = "loading") { SkeletonRows() }
                    state.entries.isEmpty() && state.error == null -> item(key = "empty") {
                        EmptyState("This playlist is empty.", if (canEdit) null else "Songs added to it show up here.") {
                            Row {
                                if (canEdit) PrimaryButton("Add songs", onAddSongs, icon = AppIcons.Add, tag = "add-songs")
                                if (playlist != null) IconAction(AppIcons.More, "More actions for ${playlist.displayName}", tag = "menu:playlist:${playlist.id}") { menu.open(playlist) }
                            }
                        }
                    }
                    state.shown.isEmpty() && state.query.isNotBlank() -> item(key = "no-match") {
                        NoMatch("songs", state.query) { viewModel.onQueryChange(""); search.open = false }
                    }
                }
                items(state.shown, key = { it.entryId }, contentType = { "song" }) { entry ->
                    val song = remember(entry) { entry.toSong() }
                    val status = song?.let { snapshot.stateOf(it.id) }
                    val playable = song != null && (online || status is DownloadState.Done)
                    SongRow(
                        tag = "entry:${entry.entryId}", song = song, title = entry.cleanTitle, artist = entry.artist.orEmpty(),
                        durationSec = entry.durationRaw?.let { Math.round(it).toInt() }, download = status,
                        unavailable = when {
                            song == null -> "not in the library"
                            !playable -> "not on this device"
                            else -> null
                        },
                        onClick = if (playable) {
                            {
                                // The whole playlist as sorted, from this song; a search does not shorten what plays. Entries
                                // with no library song are not in [songs], so count only the others before this one.
                                val at = state.ordered.indexOfFirst { it.entryId == entry.entryId }
                                actions.play(songs, state.ordered.take(at).count { it.playable }, context, false, null)
                            }
                        } else null,
                        onMenu = {
                            actions.songMenu(
                                SongMenu(song, title = entry.cleanTitle, artist = entry.artist.orEmpty(), onRemoveFromPlaylist = if (canEdit) { { viewModel.remove(entry) } } else null),
                            )
                        },
                        onCancelDownload = song?.let { { viewModel.cancelDownload(it) } },
                    )
                }
            }
        }
    }
}

/** What the playlist's download is doing, under the facts; a failed one can be tried again. */
@Composable
private fun DownloadLine(status: PlaylistDownloadStatus, onRetry: () -> Unit) {
    if (status == PlaylistDownloadStatus.Off) return
    PlaylistDownloadLine(status, Modifier.padding(top = 4.dp))
    if (status is PlaylistDownloadStatus.Failed) QuietButton("Retry", onRetry, tag = "download-retry", modifier = Modifier.padding(top = 2.dp))
}

/** The playlist's Download: an outlined circle while off, a ring while it runs, the filled green one when on. */
@Composable
private fun DownloadToggle(status: PlaylistDownloadStatus, enabled: Boolean, onClick: () -> Unit) {
    val said = when (status) {
        PlaylistDownloadStatus.Off -> "Off"
        is PlaylistDownloadStatus.Downloaded -> "On, downloaded"
        else -> "On"
    }
    if (status is PlaylistDownloadStatus.Downloading) {
        Box(
            Modifier.size(Dimens.touchTarget).clickableNoRipple(onClick).semantics(mergeDescendants = true) { stateDescription = said }.testTag("download-switch"),
            contentAlignment = Alignment.Center,
        ) {
            ProgressRing(if (status.total > 0) status.done.toFloat() / status.total else null, Modifier.size(24.dp), stroke = 2.5.dp)
            Icon(AppIcons.Download, contentDescription = "Download", tint = Palette.fg2, modifier = Modifier.size(13.dp))
        }
    } else {
        IconAction(
            if (status == PlaylistDownloadStatus.Off) AppIcons.DownloadCircleOutline else AppIcons.DownloadedCircle, "Download",
            tag = "download-switch", enabled = enabled, modifier = Modifier.semantics { stateDescription = said },
            tint = when (status) {
                PlaylistDownloadStatus.Off -> Palette.fg2
                is PlaylistDownloadStatus.Downloaded -> Palette.success
                is PlaylistDownloadStatus.Failed -> Palette.danger
                else -> Palette.fg3
            },
            onClick = onClick,
        )
    }
}

/** Edit mode: the playlist's own order, a handle and a remove button per row; tapping does not play. */
@Composable
private fun EditPlaylist(state: PlaylistDetailUi, viewModel: PlaylistViewModel) {
    val list = rememberLazyListState()
    val ids = remember(state.entries) { state.entries.mapTo(HashSet()) { it.entryId } }
    val reorder = rememberReorderState(
        list, isDraggable = { it is String && it in ids }, onStart = viewModel::startDrag, onOver = viewModel::dragOver, onEnd = viewModel::endDrag,
    )
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Dimens.inset, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text("Edit ${state.playlist?.displayName ?: "playlist"}", style = Type.title, color = Palette.fg, maxLines = 1,
                     overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                Text("Drag to reorder", style = Type.meta, color = Palette.fg3)
            }
            PrimaryButton("Done", { viewModel.finishEditing() }, tag = "edit-done", compact = true)
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(state.entries, key = { _, e -> e.entryId }) { i, entry ->
                val dragging = reorder.draggingKey == entry.entryId
                EditableEntryRow(
                    entry, dragging,
                    Modifier.then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer { translationY = reorder.translationOf(entry.entryId) }
                        .longPressDrag(reorder, entry.entryId),
                    handle = Modifier.dragHandle(reorder, entry.entryId),
                    onMoveUp = if (i > 0) ({ viewModel.moveBy(entry, -1) }) else null,
                    onMoveDown = if (i < state.entries.size - 1) ({ viewModel.moveBy(entry, +1) }) else null,
                    onRemove = { viewModel.remove(entry) },
                )
            }
        }
    }
}

/**
 * A playlist entry in edit mode. Rows stay put when tapped; long-press-drag
 * works on the whole row too. TalkBack gets "Move up" / "Move down" actions.
 */
@Composable
private fun EditableEntryRow(
    entry: PlaylistEntry, dragging: Boolean, modifier: Modifier, handle: Modifier,
    onMoveUp: (() -> Unit)?, onMoveDown: (() -> Unit)?, onRemove: () -> Unit,
) {
    val moves = listOfNotNull(
        onMoveUp?.let { CustomAccessibilityAction("Move up") { it(); true } },
        onMoveDown?.let { CustomAccessibilityAction("Move down") { it(); true } },
    )
    ListRow(
        "edit-entry:${entry.entryId}", modifier.shadow(if (dragging) 8.dp else 0.dp, ControlShape).semantics { customActions = moves }, lifted = dragging, onClick = null,
    ) {
        Box(handle.size(48.dp).testTag("drag:${entry.entryId}"), contentAlignment = Alignment.Center) {
            Icon(AppIcons.DragHandle, contentDescription = "Drag to reorder", tint = Palette.fg3, modifier = Modifier.size(22.dp))
        }
        SongArt(entry.libraryId, entry.youtubeId, entry.artist)
        RowText(
            entry.cleanTitle.ifBlank { "Untitled" },
            listOfNotNull(
                entry.artist?.takeIf { it.isNotBlank() && it != "Unknown" },
                formatDuration(entry.durationRaw?.let { Math.round(it).toInt() }).takeIf { it.isNotEmpty() },
            ).joinToString(" · "),
        )
        IconAction(AppIcons.RemoveCircle, "Remove ${entry.cleanTitle.ifBlank { "song" }} from playlist", tag = "remove:${entry.entryId}", tint = Palette.danger, onClick = onRemove)
    }
}
