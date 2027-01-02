package com.erkantaylan.listenalong.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.data.ReportReasons
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.ChipRow
import com.erkantaylan.listenalong.core.designsystem.ConfirmDialog
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.FilterChip
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PlayButton
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton
import com.erkantaylan.listenalong.core.designsystem.ProgressRing
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.download.formatMb
import com.erkantaylan.listenalong.core.ui.LocalOnline
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.SortOrder
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.LocalReports
import com.erkantaylan.listenalong.core.ui.MusicAccessPrompt
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.ScrollToTop
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongRow
import com.erkantaylan.listenalong.core.ui.songCount

/** Library ▸ Songs: every song of the server as one list, searched and sorted there. */
@Composable
fun LibrarySongs(viewModel: LibraryViewModel, actions: AppActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadState.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val now = LocalPlaying.current
    val online = LocalOnline.current
    ScrollToTop(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    var menu by remember { mutableStateOf(false) }

    // Fetch the next page well before the last row comes into view.
    val nearEnd by remember {
        derivedStateOf {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - 30
        }
    }
    LaunchedEffect(nearEnd, state.songs.size, state.canLoadMore) { if (nearEnd && state.canLoadMore) viewModel.loadMore() }
    // A new search or sort starts at the top.
    var shownFor by remember { mutableStateOf(Triple(state.query, state.sort, state.brokenOnly to state.downloadedOnly)) }
    LaunchedEffect(state.query, state.sort, state.brokenOnly, state.downloadedOnly) {
        val next = Triple(state.query, state.sort, state.brokenOnly to state.downloadedOnly)
        if (next != shownFor) {
            shownFor = next
            list.scrollToItem(0)
        }
    }

    val context = if (state.offline || state.downloadedOnly) PlayContext.Downloads else PlayContext.Library
    val reports = LocalReports.current
    // In the Broken list, a song leaves as soon as its last report is withdrawn.
    val shown = remember(state.songs, state.brokenOnly, reports) {
        if (state.brokenOnly) state.songs.filter { reports[it.id].orEmpty().isNotEmpty() } else state.songs
    }

    Refreshable(state.refreshing, viewModel::refresh) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "tools", contentType = "tools") {
                ListTools(
                    search, state.query, viewModel::onQueryChange, "Search songs",
                    SortState(
                        listOf(
                            // A search in the default order is the server's best match first.
                            SortChoice(SortOrder.RECENT.param, if (state.query.isBlank() || state.brokenOnly) "Recently added" else "Best match", directional = false),
                            SortChoice(SortOrder.TITLE.param, "Title", directional = false), SortChoice(SortOrder.ARTIST.param, "Artist", directional = false),
                        ),
                        state.sort.param, true,
                    ) { key -> viewModel.onSortChange(SortOrder.entries.first { it.param == key }) },
                    count = if (state.total > 0) (if (state.brokenOnly) songCount(shown.size) else songCount(state.total)) else "",
                ) {
                    IconAction(AppIcons.Shuffle, "Shuffle play", tag = "shuffle-all", enabled = shown.isNotEmpty(),
                               toggled = if (now.contextKey == context.key) now.shuffle else null) {
                        actions.shufflePlay(now, context, shown, viewModel.rest())
                    }
                    PlayButton(now.contextKey == context.key && now.playing, { actions.playOrPause(now, context, shown, viewModel.rest()) }, size = 40.dp,
                               enabled = shown.isNotEmpty())
                }
            }
            item(key = "chips", contentType = "chips") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipRow(Modifier.weight(1f)) {
                        FilterChip("Downloaded", state.downloadedOnly, { viewModel.onDownloadedOnlyChange(!state.downloadedOnly) }, tag = "filter:downloaded")
                        FilterChip("Broken", state.brokenOnly, { viewModel.onBrokenOnlyChange(!state.brokenOnly) }, tag = "filter:broken", count = reports.size)
                    }
                    IconAction(AppIcons.More, "More actions for this list", tag = "menu:songs", tint = Palette.fg3, modifier = Modifier.padding(end = 8.dp)) { menu = true }
                }
            }
            item(key = "notices", contentType = "notices") {
                MusicAccessPrompt(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                if (state.offline || !online) OfflineLine("Offline. Showing what is on this phone.")
            }
            when {
                state.loading -> item(key = "loading") { SkeletonRows(10) }
                state.error != null && state.songs.isEmpty() -> item(key = "error") { LoadError("The library could not be loaded: ${state.error}", viewModel::refresh) }
                shown.isEmpty() && !state.refreshing -> item(key = "empty") {
                    when {
                        state.query.isNotBlank() -> NoMatch("songs", state.query) { viewModel.clearQuery(); search.open = false }
                        state.brokenOnly -> EmptyState("No songs are marked as broken.") {
                            com.erkantaylan.listenalong.core.designsystem.SecondaryButton("Show all songs", { viewModel.onBrokenOnlyChange(false) }, tag = "show-all")
                        }
                        state.offline || state.downloadedOnly -> EmptyState("Nothing is downloaded yet.", "Download a song from its ⋮ menu, or a whole playlist on its page. It then plays with no connection.")
                        else -> EmptyState("The library is empty.")
                    }
                }
                else -> {
                    items(shown, key = { it.id }, contentType = { "song" }) { song ->
                        val status = downloads.stateOf(song.id)
                        val playable = online || status is DownloadState.Done
                        SongRow(
                            tag = "song:${song.id}", song = song, download = status, unavailable = if (playable) null else "not on this device",
                            onClick = if (playable) {
                                { actions.play(shown, shown.indexOfFirst { it.id == song.id }.coerceAtLeast(0), context, false, viewModel.rest()) }
                            } else null,
                            onMenu = { actions.songMenu(SongMenu(song)) },
                            onCancelDownload = { viewModel.cancel(song) },
                            detail = if (state.brokenOnly) reports[song.id]?.let { ReportReasons.lines(it).joinToString("\n") } else null,
                        )
                    }
                    item(key = "footer", contentType = "footer") {
                        when {
                            state.loadingMore || state.canLoadMore -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                ProgressRing(null, Modifier.size(24.dp), stroke = 2.5.dp)
                            }
                            state.error != null -> LoadError("The rest could not be loaded: ${state.error}", viewModel::refresh)
                        }
                    }
                }
            }
        }
    }

    if (menu) {
        AppSheet({ menu = false }, tag = "songs-sheet", header = { SheetHeader("Songs", songCount(state.total)) }) { close ->
            val can = state.signedIn && !state.offline && !state.downloadedOnly && state.total > 0
            SheetItem(
                if (state.query.isBlank()) "Download all" else "Download all of these", AppIcons.Download, "download-all",
                if (state.offline) "Needs a connection" else null, enabled = can,
            ) { close { viewModel.prepareBulk() } }
        }
    }
    BulkDialog(state, viewModel, actions)
}

/** "Download all": counting, then a confirm with the number and a rough size. */
@Composable
private fun BulkDialog(state: LibraryUiState, viewModel: LibraryViewModel, actions: AppActions) {
    when (val bulk = state.bulk) {
        null -> Unit
        BulkUi.Preparing -> ConfirmDialog("Download all", "Counting songs…", "Download", onConfirm = {}, onDismiss = viewModel::dismissBulk)
        is BulkUi.Error -> ConfirmDialog(
            "Download all", "Could not list the songs: ${bulk.message}", "Try again", onConfirm = viewModel::prepareBulk, onDismiss = viewModel::dismissBulk,
        )
        is BulkUi.Ready -> {
            val plan = bulk.plan
            if (plan.count == 0) {
                ConfirmDialog(
                    "Nothing to download", "All ${plan.alreadyHave} songs in this list are already on this phone or queued.", "OK",
                    onConfirm = viewModel::dismissBulk, onDismiss = viewModel::dismissBulk, showCancel = false,
                )
            } else {
                val text = buildString {
                    append("Download ${songCount(plan.count)}")
                    if (state.query.isNotBlank()) append(" matching “${state.query.trim()}”")
                    append("? About ${formatMb(plan.estimatedMb)}.")
                    if (plan.alreadyHave > 0) append(" ${plan.alreadyHave} already on this phone or queued are skipped.")
                }
                ConfirmDialog("Download all", text, "Download", onConfirm = {
                    actions.beforeDownload()
                    val n = viewModel.confirmBulk()
                    actions.message("${songCount(n)} queued")
                }, onDismiss = viewModel::dismissBulk)
            }
        }
    }
}
