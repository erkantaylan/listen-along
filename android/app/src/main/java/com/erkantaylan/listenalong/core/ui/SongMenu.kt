package com.erkantaylan.listenalong.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.erkantaylan.listenalong.core.data.ReportReasons
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.AppSheet
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.SheetDivider
import com.erkantaylan.listenalong.core.designsystem.SheetHeader
import com.erkantaylan.listenalong.core.designsystem.SheetItem
import com.erkantaylan.listenalong.core.domain.Album
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.SongReport

/*
 * The song menu: one bottom sheet for every song everywhere, from ⋮ and from a
 * long-press, with the same items in the same order (DESIGN.md 5.7). The app
 * shell hosts it; a row only says which song, and what its list adds
 * ("Remove from playlist", "Remove from queue"). Also "Mark as broken", as on
 * the web: the report entries, and the warning icon after a reported title.
 */

/** Song id → open reports (ReportRepository), for every list and the player. */
val LocalReports = compositionLocalOf<Map<String, List<SongReport>>> { emptyMap() }

/** Whether the server can be reached; marking needs it. */
val LocalOnline = compositionLocalOf { true }

/** What the report entries and the icon ask of the app (the shell hosts the dialogs). */
class ReportActions(
    val mark: (Song) -> Unit,
    val edit: (Song, SongReport) -> Unit,
    val unmark: (Song) -> Unit,
    val details: (Song, List<SongReport>) -> Unit,
)

val LocalReportActions = staticCompositionLocalOf<ReportActions?> { null }

/** Which song's menu, and what the list it is in adds to it. */
class SongMenu(
    /** Null: a playlist entry that is not in the library (it can only be removed). */
    val song: Song?,
    val title: String = song?.title.orEmpty(),
    val artist: String = song?.artist.orEmpty(),
    val onRemoveFromPlaylist: (() -> Unit)? = null,
    val onRemoveFromQueue: (() -> Unit)? = null,
    /** False where it makes no sense (the page of that artist, of that album). */
    val artistItem: Boolean = true,
    val albumItem: Boolean = true,
    /** False on the song that plays: it is already on. */
    val queueItems: Boolean = true,
)

/**
 * The small warning icon after a reported song's title. A real button:
 * tapping it shows who marked it and why. Nothing when there are no reports.
 */
@Composable
fun ReportIcon(song: Song, reports: List<SongReport>, size: Dp = 28.dp) {
    if (reports.isEmpty()) return
    val actions = LocalReportActions.current
    IconAction(
        AppIcons.Warning, "${ReportReasons.summary(reports.size)}. Show details", tag = "broken:${song.id}",
        tint = Palette.warning, size = size, iconSize = size * 0.57f,
    ) { actions?.details?.invoke(song, reports) }
}

@Composable
fun SongSheet(
    menu: SongMenu,
    download: DownloadState,
    /** The artists its credit names; empty hides the item. */
    artists: List<Artist>,
    album: Album?,
    actions: AppActions,
    onDismiss: () -> Unit,
) {
    val online = LocalOnline.current
    val song = menu.song
    val name = menu.artist.takeIf { it.isNotBlank() && it != "Unknown" }
    var choosingArtist by remember { mutableStateOf(false) }
    val needsNetwork = if (!online) "Needs a connection" else null
    AppSheet(
        onDismiss, tag = "song-sheet",
        header = { SheetHeader(menu.title.ifBlank { "Untitled" }, name) { SongArt(song?.id, song?.youtubeId, name, size = 48.dp) } },
    ) { close ->
        if (choosingArtist) {
            SheetItem("Back", AppIcons.Back, "menu-artists-back") { choosingArtist = false }
            artists.forEach { artist ->
                SheetItem(artist.name, AppIcons.Person, "menu-artist:${artist.key}") { close { actions.openArtist(artist.key) } }
            }
            return@AppSheet
        }
        menu.onRemoveFromQueue?.let { remove ->
            SheetItem("Remove from queue", AppIcons.RemoveCircle, "menu-unqueue") { close(remove) }
        }
        if (song != null) {
            val playable = online || download is DownloadState.Done
            if (menu.queueItems) {
                SheetItem("Play next", AppIcons.PlayNext, "menu-play-next", enabled = playable) { close { actions.enqueue(listOf(song), true) } }
                SheetItem("Add to queue", AppIcons.AddToQueue, "menu-queue", enabled = playable) { close { actions.enqueue(listOf(song), false) } }
            }
            SheetItem("Add to playlist", AppIcons.Add, "menu-add-to-playlist", needsNetwork, enabled = online, trailing = AppIcons.ChevronRight) {
                close { actions.addToPlaylist(listOf(song)) }
            }
            SheetDivider()
            if (menu.artistItem && artists.isNotEmpty()) {
                val several = artists.size > 1
                SheetItem("Go to artist", AppIcons.Person, "menu-artist", if (several) null else artists[0].name.takeIf { it != name },
                          trailing = if (several) AppIcons.ChevronRight else null) {
                    if (several) choosingArtist = true else close { actions.openArtist(artists[0].key) }
                }
            }
            if (menu.albumItem && album != null) {
                SheetItem("Go to album", AppIcons.Album, "menu-album", album.name) { close { actions.openAlbum(album.key) } }
            }
            when (download) {
                is DownloadState.Absent -> SheetItem("Download", AppIcons.Download, "menu-download", needsNetwork, enabled = online) {
                    close { actions.download(listOf(song)) }
                }
                is DownloadState.Failed -> SheetItem("Try the download again", AppIcons.Download, "menu-download", needsNetwork ?: download.message, enabled = online) {
                    close { actions.download(listOf(song)) }
                }
                is DownloadState.Queued, is DownloadState.InProgress -> SheetItem("Cancel download", AppIcons.Close, "menu-cancel") {
                    close { actions.cancelDownload(song.id) }
                }
                is DownloadState.Done -> {
                    SheetItem("Remove download", AppIcons.DownloadedCircle, "menu-delete") { close { actions.removeDownload(download.local) } }
                    SheetItem("Open in another app", AppIcons.OpenInNew, "menu-open") { close { actions.openExternal(download.local) } }
                }
            }
            SheetDivider()
            ReportItems(song, close)
        }
        menu.onRemoveFromPlaylist?.let { remove ->
            if (song != null) SheetDivider()
            SheetItem("Remove from playlist", AppIcons.Delete, "menu-remove", needsNetwork, destructive = true, enabled = online) { close(remove) }
        }
    }
}

/** "Mark as broken", or for your own report "Edit broken report…" and "Unmark broken". Disabled offline. */
@Composable
private fun ReportItems(song: Song, close: (() -> Unit) -> Unit) {
    val actions = LocalReportActions.current ?: return
    val online = LocalOnline.current
    val reports = LocalReports.current[song.id].orEmpty()
    val mine = reports.firstOrNull { it.mine }
    val offlineNote = if (!online) "Needs a connection" else null
    if (mine != null) {
        SheetItem("Edit broken report…", AppIcons.Edit, "menu-report-edit", offlineNote ?: mine.reason ?: "No reason given", enabled = online) {
            close { actions.edit(song, mine) }
        }
        SheetItem("Unmark broken", AppIcons.Cancel, "menu-report-unmark", offlineNote, enabled = online) { close { actions.unmark(song) } }
    } else {
        val already = reports.size.takeIf { it > 0 }?.let { "Already reported by $it ${if (it == 1) "person" else "people"}" }
        SheetItem("Mark as broken", AppIcons.Warning, "menu-report", offlineNote ?: already, enabled = online) { close { actions.mark(song) } }
    }
}
