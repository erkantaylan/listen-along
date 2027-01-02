package com.erkantaylan.listenalong.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.erkantaylan.listenalong.core.data.ReportReasons
import com.erkantaylan.listenalong.core.designsystem.Alert
import com.erkantaylan.listenalong.core.designsystem.AlertKind
import com.erkantaylan.listenalong.core.designsystem.AppDialog
import com.erkantaylan.listenalong.core.designsystem.DialogConfirm
import com.erkantaylan.listenalong.core.designsystem.DialogDismiss
import com.erkantaylan.listenalong.core.designsystem.DialogText
import com.erkantaylan.listenalong.core.designsystem.FilterChip
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.TextInput
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.SongReport

/*
 * "Mark as broken — needs replacement", as on the web: who marked a song and
 * why, and the mark / edit dialog. The menu items and the warning icon are in
 * core/ui/SongMenu.
 */

private fun named(song: Song): String =
    "“${song.title.ifBlank { "Untitled" }}”" + (song.artist.takeIf { it.isNotBlank() && it != "Unknown" }?.let { " by $it" } ?: "")

/** Who marked a song as broken, why and when. */
@Composable
fun ReportDetailsDialog(song: Song, reports: List<SongReport>, onDismiss: () -> Unit) {
    AppDialog("Needs replacement", onDismiss, buttons = { DialogDismiss(onDismiss, text = "Close", tag = "dialog:confirm") }) {
        DialogText("${named(song)} was marked as broken by ${reports.size} ${if (reports.size == 1) "person" else "people"}.")
        reports.forEach { r ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(r.reason?.takeIf { it.isNotBlank() } ?: "No reason given", style = Type.row, color = if (r.reason.isNullOrBlank()) Palette.fg3 else Palette.fg)
                val time = ReportReasons.relative(r.updatedAt ?: r.createdAt)
                Text(ReportReasons.who(r) + if (time.isNotEmpty()) ", $time" else "", style = Type.meta, color = Palette.fg3)
            }
        }
        Text("The warning goes away for everyone when someone replaces the song's audio.", style = Type.meta, color = Palette.fg3)
    }
}

/**
 * "Mark as broken" / "Edit your report": an optional reason from the presets
 * or typed (≤ 200 characters). [busy] while the request runs; [error] if it failed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(song: Song, current: SongReport?, busy: Boolean, error: String?, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf(current?.reason.orEmpty()) }
    val editing = current != null
    AppDialog(
        if (editing) "Edit your report" else "Mark as broken", onDismiss,
        buttons = {
            DialogDismiss(onDismiss)
            DialogConfirm(if (busy) "Saving…" else if (editing) "Update" else "Mark as broken", { onSubmit(reason) }, enabled = !busy)
        },
    ) {
        DialogText("${named(song)} gets a warning icon for everyone until someone replaces its audio.")
        Column {
            Text("What is wrong? (optional)", style = Type.metaMedium, color = Palette.fg2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportReasons.PRESETS.forEach { preset ->
                    val on = reason.trim() == preset
                    FilterChip(preset, on, { reason = if (on) "" else preset }, tag = "reason:$preset")
                }
            }
        }
        Column {
            TextInput(reason, { reason = it.take(ReportReasons.MAX) }, "Or describe it…", tag = "report-reason")
            Text("${reason.length}/${ReportReasons.MAX}", style = Type.small, color = Palette.fg3, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
        if (error != null) Alert(error, AlertKind.DANGER, Modifier.testTag("report-error"))
    }
}
