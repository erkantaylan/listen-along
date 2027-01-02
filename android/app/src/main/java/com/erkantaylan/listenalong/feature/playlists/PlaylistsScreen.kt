package com.erkantaylan.listenalong.feature.playlists

import android.text.format.DateUtils
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.ChipRow
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.FilterChip
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton
import com.erkantaylan.listenalong.core.designsystem.SecondaryButton
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortChoice
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.PlaylistRow
import com.erkantaylan.listenalong.core.ui.Refreshable
import com.erkantaylan.listenalong.core.ui.ScrollToTop

/** Library ▸ Playlists: every playlist you can see, pinned first. */
@Composable
fun PlaylistsList(
    viewModel: PlaylistsViewModel,
    online: Boolean,
    actions: AppActions,
    /** The + in the Library's title row. */
    creating: Boolean,
    onCreating: (Boolean) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    ScrollToTop(list)
    val search = rememberListSearch(state.query, viewModel::onQueryChange)
    LaunchedEffect(viewModel) { viewModel.opened.collect { actions.openPlaylist(it) } }
    val readOnly = state.fromCache || !online

    Refreshable(state.refreshing, { viewModel.refresh() }) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "tools") {
                ListTools(
                    search, state.query, viewModel::onQueryChange, "Search playlists",
                    SortState(ListRules.PLAYLISTS_SORTS.map { SortChoice(it.wire, it.label, directional = it != SortKey.RECENTLY_PLAYED) }, state.sort.key.wire, state.sort.ascending) {
                        viewModel.sortBy(SortKey.of(it)!!)
                    },
                )
            }
            item(key = "chips") {
                ChipRow {
                    listOf(OwnerFilter.MINE, OwnerFilter.PUBLIC, OwnerFilter.PRIVATE).forEach { f ->
                        FilterChip(f.label, state.filter == f, { viewModel.setFilter(f) }, tag = "filter:${f.name.lowercase()}")
                    }
                    FilterChip("Downloaded", state.downloadedOnly, { viewModel.setDownloadedOnly(!state.downloadedOnly) }, tag = "filter:downloaded")
                }
            }
            if (state.fromCache) item(key = "offline") { OfflineLine("Offline. Saved ${ago(state.savedAt)}; changes need a connection.") }
            state.error?.let { error -> item(key = "error") { LoadError("The playlists could not be loaded: $error", { viewModel.refresh() }) } }
            val shown = state.shown
            when {
                state.loading -> item(key = "loading") { SkeletonRows() }
                state.playlists.isEmpty() && state.error == null -> item(key = "none") {
                    EmptyState("You have no playlists yet.", "Make one here or on the web. Everyone's public playlists show up here too.") {
                        PrimaryButton("New playlist", { onCreating(true) }, icon = AppIcons.Add, enabled = !readOnly)
                    }
                }
                shown.isEmpty() && state.query.isNotBlank() -> item(key = "no-match") {
                    NoMatch("playlists", state.query) { viewModel.onQueryChange(""); search.open = false }
                }
                shown.isEmpty() && state.playlists.isNotEmpty() -> item(key = "filtered") {
                    EmptyState(
                        if (state.downloadedOnly) "No downloaded playlists here." else when (state.filter) {
                            OwnerFilter.MINE -> "You have no playlists yet."
                            OwnerFilter.PRIVATE -> "You have no private playlists."
                            else -> "No public playlists."
                        },
                    ) {
                        SecondaryButton("Show all", {
                            viewModel.setFilter(OwnerFilter.ALL)
                            viewModel.setDownloadedOnly(false)
                        }, tag = "show-all")
                    }
                }
            }
            items(shown, key = { it.id }, contentType = { "playlist" }) { playlist ->
                PlaylistRow(playlist, onOpen = { actions.openPlaylist(playlist.id) }, onMenu = { actions.playlistMenu(playlist) }, download = state.downloads[playlist.id])
            }
        }
    }

    if (creating) {
        NewPlaylistDialog(
            onCreate = { name, visibility ->
                onCreating(false)
                viewModel.create(name, visibility)
            },
            onDismiss = { onCreating(false) },
        )
    }
}

internal fun ago(savedAt: Long?): String =
    if (savedAt == null) "earlier"
    else if (System.currentTimeMillis() - savedAt < DateUtils.MINUTE_IN_MILLIS) "just now"
    else DateUtils.getRelativeTimeSpanString(savedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
