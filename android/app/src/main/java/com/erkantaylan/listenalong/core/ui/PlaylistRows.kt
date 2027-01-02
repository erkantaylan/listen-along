package com.erkantaylan.listenalong.core.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.CoverTile
import com.erkantaylan.listenalong.core.designsystem.DownloadMarkIcon
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Playlist

fun songCount(n: Int): String = if (n == 1) "1 song" else String.format(java.util.Locale.US, "%,d songs", n)

/**
 * A playlist in a list: its cover of initials, the name over "by you · 320
 * songs", with a pin, a lock and the downloaded mark before it. The one
 * playing now has the accent tint and the equaliser.
 */
@Composable
fun PlaylistRow(
    playlist: Playlist,
    onOpen: () -> Unit,
    onMenu: (() -> Unit)?,
    download: PlaylistDownloadStatus? = null,
    tag: String = "playlist:${playlist.id}",
    trailing: (@Composable () -> Unit)? = null,
) {
    val now = LocalPlaying.current
    val current = now.contextKey == PlayContext.playlist(playlist.id, "").key
    ListRow(tag, current = current, onClick = onOpen, onLongClick = onMenu) {
        CoverTile(playlist.id, playlist.displayName, size = 48.dp)
        RowText(
            title = playlist.displayName, current = current, playing = now.playing,
            meta = listOfNotNull(playlist.ownerLine, songCount(playlist.songCount), playlist.userCount.takeIf { it > 0 }?.let { "$it listening" }).joinToString(" · "),
            metaLeading = {
                val mark = download?.let(::markFor)
                if (playlist.pinnedByMe) {
                    Icon(AppIcons.Pin, contentDescription = "Pinned", tint = Palette.accentFg, modifier = Modifier.size(14.dp).testTag("pinned"))
                    Spacer(Modifier.width(4.dp))
                }
                if (mark != null) {
                    DownloadMarkIcon(mark, size = 14.dp, label = "Downloaded playlist")
                    Spacer(Modifier.width(5.dp))
                }
                if (playlist.isPrivate) {
                    Icon(AppIcons.Lock, contentDescription = null, tint = Palette.fg3, modifier = Modifier.size(13.dp).testTag("private-badge"))
                    Text(" Private · ", style = Type.meta, color = Palette.fg3, maxLines = 1)
                }
            },
        )
        if (trailing != null) trailing()
        else if (onMenu != null) IconAction(AppIcons.More, "More actions for ${playlist.displayName}", tag = "menu:$tag", tint = Palette.fg3, onClick = onMenu)
    }
}

/** An artist in a list: a round picture, the name, how many songs. */
@Composable
fun ArtistRow(artist: Artist, onOpen: () -> Unit) {
    val now = LocalPlaying.current
    val current = now.contextKey == PlayContext.artist(artist.key, "").key
    ListRow("artist:${artist.key}", current = current, onClick = onOpen) {
        ArtistArt(artist.name, artist.coverYoutubeId, size = 48.dp)
        RowText(title = artist.name, meta = songCount(artist.count), current = current, playing = now.playing)
        Spacer(Modifier.padding(end = 12.dp))
    }
}

@Composable
fun Modifier.dimmed(on: Boolean): Modifier = if (on) alpha(0.45f) else this
