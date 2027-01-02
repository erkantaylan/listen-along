package com.erkantaylan.listenalong.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Kind
import com.erkantaylan.listenalong.core.designsystem.KindChips
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PillShape
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.SectionHeading
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.TextInput
import com.erkantaylan.listenalong.core.designsystem.Tile
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.download.DownloadSnapshot
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.ArtistArt
import com.erkantaylan.listenalong.core.ui.ArtistRow
import com.erkantaylan.listenalong.core.ui.IconArt
import com.erkantaylan.listenalong.core.ui.ListRow
import com.erkantaylan.listenalong.core.ui.PlaylistRow
import com.erkantaylan.listenalong.core.ui.RowText
import com.erkantaylan.listenalong.core.ui.SignInNeeded
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongRow
import kotlinx.coroutines.flow.SharedFlow

/**
 * The Search tab. The field is the page: recent searches and places to browse
 * until something is typed, then songs, artists and playlists, all at once or
 * one kind at a time.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    downloads: DownloadSnapshot,
    playlistStatuses: Map<String, PlaylistDownloadStatus>,
    online: Boolean,
    hasAlbums: Boolean,
    hasArtists: Boolean,
    actions: AppActions,
    /** Tapping the tab you are on: the field takes the focus. */
    focusAsked: SharedFlow<Unit>,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val list = rememberLazyListState()
    LaunchedEffect(focusAsked) {
        focusAsked.collect {
            list.scrollToItem(0)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(state.query, state.kind) { list.scrollToItem(0) }
    // Scrolling puts the keyboard away: the results are under it.
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) keyboard?.hide() }
    // Back: the field first (words, then focus), then the tab.
    BackHandler(enabled = state.query.isNotEmpty()) { viewModel.onQueryChange(""); focusManager.clearFocus() }

    Column(Modifier.fillMaxSize()) {
        TextInput(
            state.query, viewModel::onQueryChange, "Songs, artists, playlists", tag = "search", search = true, fill = Palette.raised,
            fieldModifier = Modifier.focusRequester(focus),
            onSubmit = { keyboard?.hide(); viewModel.usedText() },
            onClear = if (state.query.isEmpty()) null else { { viewModel.onQueryChange(""); runCatching { focus.requestFocus() } } },
            modifier = Modifier.padding(start = Dimens.inset, end = Dimens.inset, top = 12.dp, bottom = 4.dp),
        )
        if (!state.signedIn && online) {
            SignInNeeded(actions)
            return@Column
        }
        if (state.query.isNotBlank()) {
            KindChips(
                listOf(Kind(SearchUi.ALL, "All"), Kind("songs", "Songs"), Kind("artists", "Artists"), Kind("playlists", "Playlists")),
                state.kind, viewModel::setKind,
            )
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            if (state.query.isBlank()) start(state, viewModel, actions, hasArtists, hasAlbums)
            else results(state, viewModel, downloads, playlistStatuses, online, actions)
        }
    }
}

/** Nothing typed: what was searched lately, then Browse. */
private fun LazyListScope.start(state: SearchUi, viewModel: SearchViewModel, actions: AppActions, hasArtists: Boolean, hasAlbums: Boolean) {
    if (state.recents.isNotEmpty()) {
        item(key = "recent-heading") {
            SectionHeading("Recent searches", Modifier.padding(top = 8.dp)) { QuietButton("Clear", viewModel::clearRecents, accent = false, tag = "recents-clear") }
        }
        items(state.recents, key = { it.search.key }, contentType = { "recent" }) { row ->
            val item = row.search.item
            ListRow("recent:${row.search.key}", onClick = {
                when {
                    item == null -> viewModel.onQueryChange(row.title)
                    row.playlist != null -> actions.openPlaylist(row.playlist.id)
                    item.type == "artist" -> actions.openArtist(item.id)
                    else -> actions.play(listOf(Song(item.id, item.cover, item.name, item.sub.orEmpty())), 0, PlayContext.Search, false, null)
                }
            }) {
                when {
                    item == null -> IconArt(AppIcons.History, Palette.raised, shape = PillShape)
                    row.playlist != null -> CoverTile(row.playlist.id, row.title, size = Dimens.songThumb)
                    item.type == "artist" -> ArtistArt(item.name, item.cover)
                    else -> SongArt(item.id, item.cover, item.sub)
                }
                RowText(row.title, row.sub.orEmpty())
                IconAction(AppIcons.Close, "Remove ${row.title} from recent searches", tag = "recent-remove", tint = Palette.fg3, iconSize = 20.dp) { viewModel.removeRecent(row) }
            }
        }
    }
    item(key = "browse-heading") { SectionHeading("Browse", Modifier.padding(top = 16.dp)) }
    val tiles = buildList {
        add(BrowseTile("Radio", AppIcons.Radio, 5, "browse:radio") { actions.openRadio() })
        if (hasArtists) add(BrowseTile("Artists", AppIcons.Person, 2, "browse:artists") { actions.openLibrary("artists") })
        if (hasAlbums) add(BrowseTile("Albums", AppIcons.Album, 3, "browse:albums") { actions.openLibrary("albums") })
        add(BrowseTile("Recently added", AppIcons.MusicNote, 1, "browse:recent") { actions.openLibrary("songs") })
    }
    items(tiles.chunked(2), key = { it[0].tag }) { pair ->
        Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.inset, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { t ->
                Tile(t.title, t.tag, t.open, Modifier.weight(1f)) {
                    IconArt(t.icon, Palette.covers[t.cover - 1], size = 56.dp, shape = RoundedCornerShape(topStart = Dimens.controlRadius, bottomStart = Dimens.controlRadius))
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

private class BrowseTile(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val cover: Int, val tag: String, val open: () -> Unit)

private fun LazyListScope.results(
    state: SearchUi, viewModel: SearchViewModel, downloads: DownloadSnapshot, statuses: Map<String, PlaylistDownloadStatus>, online: Boolean, actions: AppActions,
) {
    val all = state.kind == SearchUi.ALL
    if (state.offline || !online) item(key = "offline") { OfflineLine("Offline. Searching this phone.") }
    state.error?.let { error -> item(key = "error") { LoadError("The songs could not be searched: $error", viewModel::retry) } }
    if (state.nothing && state.searching) item(key = "searching") { SkeletonRows(6) }

    if (all || state.kind == "songs") {
        val songs = if (all) state.songs.take(SearchUi.TOP) else state.songs
        if (all && songs.isNotEmpty()) item(key = "songs-heading") {
            SectionHeading("Songs", Modifier.padding(top = 4.dp)) {
                if (state.songs.size > songs.size) QuietButton("Show all songs", { viewModel.usedText(); viewModel.setKind("songs") }, accent = false, tag = "show-all-songs")
            }
        }
        itemsIndexed(songs, key = { _, s -> "song:${s.id}" }, contentType = { _, _ -> "song" }) { i, song ->
            val status = downloads.stateOf(song.id)
            val playable = online || status is DownloadState.Done
            SongRow(
                tag = "song:${song.id}", song = song, download = status, unavailable = if (playable) null else "not on this device",
                onClick = if (playable) {
                    {
                        viewModel.used(song)
                        actions.play(state.songs, i, PlayContext.Search, false, null)
                    }
                } else null,
                onMenu = { viewModel.used(song); actions.songMenu(SongMenu(song)) },
                onCancelDownload = { actions.cancelDownload(song.id) },
            )
        }
    }
    if (all || state.kind == "artists") {
        val artists = if (all) state.artists.take(SearchUi.TOP) else state.artists
        if (all && artists.isNotEmpty()) item(key = "artists-heading") {
            SectionHeading("Artists", Modifier.padding(top = 12.dp)) {
                if (state.artists.size > artists.size) QuietButton("Show all artists", { viewModel.setKind("artists") }, accent = false, tag = "show-all-artists")
            }
        }
        items(artists, key = { "artist:${it.key}" }, contentType = { "artist" }) { artist -> ArtistRow(artist) { viewModel.used(artist); actions.openArtist(artist.key) } }
    }
    if (all || state.kind == "playlists") {
        val playlists = if (all) state.playlists.take(SearchUi.TOP) else state.playlists
        if (all && playlists.isNotEmpty()) item(key = "playlists-heading") {
            SectionHeading("Playlists", Modifier.padding(top = 12.dp)) {
                if (state.playlists.size > playlists.size) QuietButton("Show all playlists", { viewModel.setKind("playlists") }, accent = false, tag = "show-all-playlists")
            }
        }
        items(playlists, key = { "playlist:${it.id}" }, contentType = { "playlist" }) { playlist ->
            PlaylistRow(playlist, onOpen = { viewModel.used(playlist); actions.openPlaylist(playlist.id) }, onMenu = { actions.playlistMenu(playlist) }, download = statuses[playlist.id])
        }
    }
    val empty = when (state.kind) {
        "songs" -> state.songs.isEmpty()
        "artists" -> state.artists.isEmpty()
        "playlists" -> state.playlists.isEmpty()
        else -> state.nothing
    }
    if (empty && !state.searching && state.error == null) item(key = "nothing") {
        val what = if (all) "Nothing matches" else "No ${state.kind} match"
        EmptyState("$what “${state.query.trim()}”", if (all && !state.offline) "Check the spelling, or try fewer words." else null)
    }
}
