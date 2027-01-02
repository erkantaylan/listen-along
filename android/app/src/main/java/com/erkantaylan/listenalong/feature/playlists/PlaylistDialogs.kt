package com.erkantaylan.listenalong.feature.playlists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.Segment
import com.erkantaylan.listenalong.core.designsystem.SegmentedControl
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.TextInput
import com.erkantaylan.listenalong.core.designsystem.TextPromptDialog
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.coverShape
import com.erkantaylan.listenalong.core.designsystem.pressable
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.Visibility
import com.erkantaylan.listenalong.core.ui.RowText
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.songCount
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/** New playlist: a name and the Public / Private choice with its one-line hint. */
@Composable
fun NewPlaylistDialog(onCreate: (String, Visibility) -> Unit, onDismiss: () -> Unit, confirmLabel: String = "Create") {
    var visibility by remember { mutableStateOf(Visibility.PUBLIC) }
    TextPromptDialog("New playlist", "", "Playlist name", confirmLabel, onConfirm = { onCreate(it, visibility) }, onDismiss = onDismiss) {
        Column {
            SegmentedControl(
                listOf(Segment("Public", "visibility:public", AppIcons.Public), Segment("Private", "visibility:private", AppIcons.Lock)),
                selected = if (visibility == Visibility.PUBLIC) 0 else 1,
                onSelect = { visibility = if (it == 0) Visibility.PUBLIC else Visibility.PRIVATE },
            )
            Text(
                if (visibility == Visibility.PUBLIC) "Everyone signed in can see it and add songs." else "Only you can see it.",
                style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/**
 * "Add to playlist" from any song: the playlists you may add to, with a
 * search, pinned and recently played ones first, and New playlist on top
 * (which makes one with the song already in it). Adding offers Undo.
 */
@Composable
fun AddToPlaylistSheet(songs: List<Song>, viewModel: AddToPlaylistViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }

    if (creating) {
        NewPlaylistDialog(
            confirmLabel = "Create and add",
            onCreate = { name, visibility ->
                viewModel.createWith(name, visibility, songs)
                onDismiss()
            },
            onDismiss = { creating = false },
        )
        return
    }

    AppSheet(
        onDismiss, tag = "add-to-playlist", scrolls = false,
        header = {
            val song = songs.singleOrNull()
            SheetHeader("Add to playlist", song?.let { it.title.ifBlank { "Untitled" } } ?: songCount(songs.size)) {
                if (song != null) SongArt(song.id, song.youtubeId, song.artist, size = 48.dp)
            }
        },
    ) { close ->
        TextInput(
            state.query, viewModel::onQueryChange, "Search playlists", tag = "playlist-search", search = true,
            onClear = if (state.query.isEmpty()) null else { { viewModel.onQueryChange("") } },
            modifier = Modifier.padding(start = Dimens.inset, end = Dimens.inset, top = 2.dp, bottom = 8.dp),
        )
        LazyColumn(
            Modifier.fillMaxWidth().fillMaxHeight(0.75f),
            contentPadding = PaddingValues(bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            item(key = "new") {
                PickerRow("New playlist", null, tag = "pick:new", cover = {
                    Box(Modifier.size(Dimens.songThumb).clip(coverShape(Dimens.songThumb)).background(Palette.tonal), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Add, contentDescription = null, tint = Palette.fg, modifier = Modifier.size(24.dp))
                    }
                }) { creating = true }
            }
            if (state.loading) item(key = "loading") { SkeletonRows(5) }
            state.error?.let { error -> item(key = "error") { LoadError(error, viewModel::refresh) } }
            if (state.shown.isEmpty() && state.query.isNotBlank()) item(key = "none") { EmptyState("No playlists match “${state.query.trim()}”") }
            items(state.shown, key = { it.id }) { playlist ->
                PickerRow(
                    playlist.displayName, listOf(playlist.ownerLine, songCount(playlist.songCount)).joinToString(" · "), tag = "pick:${playlist.id}",
                    private = playlist.isPrivate, cover = { CoverTile(playlist.id, playlist.displayName, size = Dimens.songThumb) },
                ) {
                    close { viewModel.add(playlist, songs) }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(title: String, meta: String?, tag: String, private: Boolean = false, cover: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).pressable(fill = Color.Transparent, pressedFill = Palette.overlayHover, onClick = onClick)
            .heightIn(min = Dimens.rowHeight).padding(horizontal = 8.dp, vertical = 6.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        RowText(title, meta.orEmpty(), metaLeading = if (private) {
            { Icon(AppIcons.Lock, contentDescription = "Private", tint = Palette.fg3, modifier = Modifier.padding(end = 4.dp).size(13.dp)) }
        } else null)
    }
}
