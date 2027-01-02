package com.erkantaylan.listenalong.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.erkantaylan.listenalong.core.designsystem.ActionRow
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.FactsLine
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.ListTools
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.NoMatch
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.PageHeader
import com.erkantaylan.listenalong.core.designsystem.PageTopBar
import com.erkantaylan.listenalong.core.designsystem.PlayButton
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.SortState
import com.erkantaylan.listenalong.core.designsystem.rememberCollapsed
import com.erkantaylan.listenalong.core.designsystem.rememberListSearch
import com.erkantaylan.listenalong.core.download.DownloadSnapshot
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.lengthOf

/** What a read-only page of songs shows: an artist's, an album's, Radio's. */
data class SongListUi(
    /** All of them, in the order they play. */
    val songs: List<Song> = emptyList(),
    /** The ones the search lets through. */
    val shown: List<Song> = emptyList(),
    val query: String = "",
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
)

/**
 * The page of an artist, an album or Radio: the same header, action row, list
 * tools and rows as a playlist's, without editing. Opening it plays nothing;
 * a row plays the whole list from there, whatever the search hides.
 */
@Composable
fun SongListPage(
    state: SongListUi,
    kind: String,
    title: String,
    context: PlayContext,
    downloads: DownloadSnapshot,
    online: Boolean,
    actions: AppActions,
    searchLabel: String,
    sort: SortState?,
    onQuery: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    /** Before the facts ("Queen" on an album). */
    lead: String? = null,
    /** False on Radio: its list is the shuffle. */
    shuffle: Boolean = true,
    onPlay: (() -> Unit)? = null,
    onPlayAt: ((index: Int) -> Unit)? = null,
    menu: (Song) -> SongMenu = { SongMenu(it) },
    tools: @Composable RowScope.() -> Unit = {},
    onMore: (() -> Unit)? = null,
    emptyText: String = "No songs here yet.",
    cover: @Composable () -> Unit,
) {
    val now = LocalPlaying.current
    val playingHere = now.contextKey == context.key
    val list = rememberLazyListState()
    ScrollToTop(list)
    val collapsed by rememberCollapsed(list)
    val search = rememberListSearch(state.query, onQuery)
    val play = { if (playingHere) actions.togglePlay() else onPlay?.invoke() ?: actions.play(state.songs, 0, context, false, null) }
    val some = state.songs.isNotEmpty()

    Column(Modifier.fillMaxSize()) {
        PageTopBar(title, collapsed, onBack, play = { PlayButton(playingHere && now.playing, play, size = 36.dp, enabled = some, tag = "play-bar") })
        Refreshable(state.refreshing, onRefresh) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
                item(key = "header", contentType = "header") {
                    Column {
                        PageHeader(kind, title, facts = {
                            FactsLine(lead, listOfNotNull(songCount(state.songs.size).takeIf { some }, lengthOf(state.songs.map { it.durationRaw })))
                        }, cover = cover)
                        ActionRow(playingHere && now.playing, enabled = some, onPlay = play, onShuffle = null) {
                            if (shuffle) {
                                IconAction(AppIcons.Shuffle, "Shuffle play", tag = "shuffle-all", enabled = some, toggled = if (playingHere) now.shuffle else null) {
                                    actions.shufflePlay(now, context, state.songs)
                                }
                            }
                            tools()
                            Spacer(Modifier.weight(1f))
                            if (onMore != null) IconAction(AppIcons.More, "More actions for $title", tag = "menu:page", onClick = onMore)
                        }
                    }
                }
                if (some) item(key = "tools", contentType = "tools") {
                    ListTools(search, state.query, onQuery, searchLabel, sort, count = if (state.query.isNotBlank()) "${state.shown.size} of ${songCount(state.songs.size)}" else null)
                }
                item(key = "notices", contentType = "notices") {
                    if (state.fromCache || !online) OfflineLine("Offline. Songs that are not on this phone wait for a connection.")
                    state.error?.let { LoadError("The songs could not be loaded: $it", onRefresh) }
                }
                when {
                    state.loading && !some -> item(key = "loading") { SkeletonRows() }
                    !some && state.error == null -> item(key = "empty") { EmptyState(emptyText) }
                    some && state.shown.isEmpty() -> item(key = "no-match") { NoMatch("songs", state.query) { onQuery(""); search.open = false } }
                }
                items(state.shown, key = { it.id }, contentType = { "song" }) { song ->
                    val status = downloads.stateOf(song.id)
                    val playable = online || status is DownloadState.Done
                    SongRow(
                        tag = "song:${song.id}", song = song, download = status, unavailable = if (playable) null else "not on this device",
                        onClick = if (playable) {
                            {
                                val at = state.songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                if (onPlayAt != null) onPlayAt(at) else actions.play(state.songs, at, context, false, null)
                            }
                        } else null,
                        onMenu = { actions.songMenu(menu(song)) },
                        onCancelDownload = { actions.cancelDownload(song.id) },
                    )
                }
            }
        }
    }
}
