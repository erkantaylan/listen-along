package com.erkantaylan.listenalong.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.ControlShape
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.DownloadMark
import com.erkantaylan.listenalong.core.designsystem.DownloadMarkIcon
import com.erkantaylan.listenalong.core.designsystem.EqualizerIcon
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.ProgressRing
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.clickableNoRipple
import com.erkantaylan.listenalong.core.designsystem.pressable
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.formatDuration

/** What is playing, as the rows need it: the song and whether it sounds. */
@Immutable
data class PlayingNow(val songId: String? = null, val playing: Boolean = false, val contextKey: String? = null, val shuffle: Boolean = false)

val LocalPlaying = compositionLocalOf { PlayingNow() }

/**
 * Any row of a list: a 60dp surface that reaches 8dp beyond the page's inset
 * on both sides (so a tint has air and the cover lines up with the headings),
 * no dividers, no outline. [current]: the accent tint.
 */
@Composable
fun ListRow(
    tag: String,
    modifier: Modifier = Modifier,
    current: Boolean = false,
    lifted: Boolean = false,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = "More actions",
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Dimens.inset - Dimens.rowBleed)
            .pressable(
                ControlShape,
                fill = when {
                    lifted -> Palette.pressed
                    current -> Palette.accentSubtle
                    else -> Color.Transparent
                },
                onLongClick = onLongClick, onLongClickLabel = onLongClickLabel, onClick = onClick,
            )
            .heightIn(min = Dimens.rowHeight).padding(start = Dimens.rowBleed, top = 6.dp, bottom = 6.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A row's two lines: the title (equaliser before it, marks after it) and the muted line under it. */
@Composable
fun RowScope.RowText(
    title: String,
    meta: String,
    current: Boolean = false,
    playing: Boolean = false,
    dimmed: Boolean = false,
    metaColour: Color = Palette.fg3,
    titleTrailing: (@Composable () -> Unit)? = null,
    metaLeading: (@Composable RowScope.() -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (current) {
                EqualizerIcon(playing)
                Spacer(Modifier.width(6.dp))
            }
            Text(title, style = if (current) Type.rowStrong else Type.row, fontWeight = if (dimmed && !current) FontWeight.Normal else null,
                 color = if (current) Palette.accentFgStrong else if (dimmed) Palette.fg3 else Palette.fg,
                 maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            // Taller than the line it stands on, without pushing the next one down.
            if (titleTrailing != null) Box(Modifier.height(20.dp).wrapContentHeight(unbounded = true)) { titleTrailing() }
        }
        if (meta.isNotEmpty() || metaLeading != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                metaLeading?.invoke(this)
                Text(meta, style = Type.meta, color = metaColour, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        extra?.invoke()
    }
}

/**
 * A song in any list: cover, title (and the broken-song icon), a muted line
 * (downloaded mark, artist · time), ⋮. Tapping the row plays; a long-press
 * opens the same menu as ⋮, a bottom sheet. The song playing has the accent
 * tint, the equaliser and a semibold accent title. While it downloads, a ring
 * sits before ⋮; tapping it cancels.
 */
@Composable
fun SongRow(
    tag: String,
    /** The library song behind the row; null for a playlist entry that is not in the library. */
    song: Song?,
    onClick: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String = song?.title.orEmpty(),
    artist: String = song?.artist.orEmpty(),
    durationSec: Int? = song?.durationSec,
    download: DownloadState? = null,
    onCancelDownload: (() -> Unit)? = null,
    /** Why it cannot play now ("not in the library", "not on this device"): the row is dimmed and says it. */
    unavailable: String? = null,
    /** More of the muted line (a file's type and size). */
    extraMeta: String? = null,
    /** Muted lines under the row (the Broken list's reasons). */
    detail: String? = null,
    /** False: the row never shows as playing (a list of other copies of it). */
    marksPlaying: Boolean = true,
    /** Instead of ⋮ (the queue's remove button, Add songs' +). */
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val now = LocalPlaying.current
    val current = marksPlaying && song != null && now.songId == song.id
    val reports = song?.let { LocalReports.current[it.id] }.orEmpty()
    val name = artist.takeIf { it.isNotBlank() && it != "Unknown" }
    ListRow(tag, modifier, current, onClick = onClick, onLongClick = onMenu) {
        leading?.invoke()
        SongArt(song?.id, song?.youtubeId, name, Modifier.alpha(if (unavailable != null) 0.45f else 1f))
        val failed = download as? DownloadState.Failed
        RowText(
            title = title.ifBlank { "Untitled" },
            meta = listOfNotNull(name, formatDuration(durationSec).takeIf { it.isNotEmpty() }, extraMeta, unavailable).joinToString(" · "),
            current = current, playing = now.playing, dimmed = unavailable != null,
            metaLeading = if (download is DownloadState.Done) {
                {
                    DownloadMarkIcon(DownloadMark.Downloaded, size = 14.dp, label = "On this device")
                    Spacer(Modifier.width(5.dp))
                }
            } else null,
            titleTrailing = if (reports.isNotEmpty()) { { ReportIcon(song!!, reports, size = 32.dp) } } else null,
            extra = if (failed != null || detail != null) {
                {
                    if (failed != null) Text("Download failed: ${failed.message}", style = Type.meta, color = Palette.danger, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail != null) Text(detail, style = Type.meta, color = Palette.fg3, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            } else null,
        )
        if (download is DownloadState.Queued || download is DownloadState.InProgress) {
            DownloadingRing((download as? DownloadState.InProgress)?.fraction, onCancelDownload)
        }
        if (trailing != null) trailing()
        else if (onMenu != null) IconAction(AppIcons.More, "More actions for ${title.ifBlank { "this song" }}", tag = "menu:$tag", tint = Palette.fg3, onClick = onMenu)
    }
}

/** Downloading: a ring with a small cross in it. Tapping it cancels. */
@Composable
fun DownloadingRing(fraction: Float?, onCancel: (() -> Unit)?) {
    Box(
        Modifier.size(Dimens.touchTarget).let { if (onCancel != null) it.clickableNoRipple(onCancel) else it }
            .semantics { contentDescription = if (onCancel != null) "Cancel download" else "Downloading" }.testTag("cancel-download"),
        contentAlignment = Alignment.Center,
    ) {
        ProgressRing(fraction, Modifier.size(22.dp), stroke = 2.5.dp)
        if (onCancel != null) Icon(AppIcons.Close, contentDescription = null, tint = Palette.fg3, modifier = Modifier.size(11.dp))
    }
}
