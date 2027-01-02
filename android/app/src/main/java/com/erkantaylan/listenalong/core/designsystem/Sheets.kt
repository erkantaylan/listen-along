package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * Things over the page: bottom sheets (every menu, every sort, Add to
 * playlist) and dialogs (forms, and confirming what cannot be undone). All on
 * `overlay`, with a full 1dp outline.
 */

private val SheetShape = RoundedCornerShape(topStart = Dimens.sheetRadius, topEnd = Dimens.sheetRadius)

/** The outline of a sheet that stands on the screen's bottom edge: round the top, down the sides, none along the bottom. */
private fun Modifier.sheetOutline(): Modifier = drawWithContent {
    drawContent()
    val w = 1.dp.toPx()
    val r = Dimens.sheetRadius.toPx()
    drawRoundRect(Palette.borderStrong, Offset(w / 2, w / 2), Size(size.width - w, size.height + r), CornerRadius(r - w / 2), Stroke(w))
}

/**
 * A bottom sheet. [content] gets `close`: it slides the sheet away and then
 * runs what it is given, so an action never starts under a closing sheet.
 * [scrolls]: false when the content is its own scrolling list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    tag: String,
    header: (@Composable () -> Unit)? = null,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { then ->
        // A second tap while it slides away must not run the action again.
        if (!closing) {
            closing = true
            scope.launch { state.hide() }.invokeOnCompletion {
                onDismiss()
                then()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        // Drawn by the column inside: the sheet's own modifier stands still while the sheet moves, and so would its outline.
        containerColor = Color.Transparent,
        contentColor = Palette.fg,
        tonalElevation = 0.dp,
        scrimColor = Palette.backdrop,
        shape = SheetShape,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(Modifier.fillMaxWidth().clip(SheetShape).background(Palette.overlay).sheetOutline().semantics { testTagsAsResourceId = true }.testTag(tag)) {
            Box(Modifier.padding(vertical = 10.dp).align(Alignment.CenterHorizontally).width(32.dp).height(4.dp).clip(CircleShape).background(Palette.borderStrong))
            if (header != null) {
                header()
                SheetDivider()
            }
            Column(
                Modifier.fillMaxWidth().let { if (scrolls) it.weight(1f, fill = false).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp) else it },
            ) { content(close) }
        }
    }
}

/** A sheet's head: a cover, a title, a muted line. */
@Composable
fun SheetHeader(title: String, subtitle: String?, cover: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = Dimens.inset, end = Dimens.inset, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (cover != null) {
            cover()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.title, color = Palette.fg, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = Type.meta, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One 48dp item of a sheet. */
@Composable
fun SheetItem(
    text: String,
    icon: ImageVector?,
    tag: String,
    description: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    chosen: Boolean = false,
    /** At the end: a chevron for a submenu, an arrow for a sort's direction. */
    trailing: ImageVector? = null,
    onClick: () -> Unit,
) {
    val colour = when {
        !enabled -> Palette.fg3.copy(alpha = 0.6f)
        destructive -> Palette.danger
        chosen -> Palette.accentFgStrong
        else -> Palette.fg
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            .pressable(fill = if (chosen) Palette.accentSubtle else Color.Transparent,
                       pressedFill = Palette.overlayHover, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (chosen) selected = true }
            .heightIn(min = Dimens.touchTarget).padding(horizontal = 8.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled && !destructive && !chosen) Palette.fg2 else colour, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = if (chosen) Type.rowStrong else Type.row, color = colour)
            if (description != null) Text(description, style = Type.meta, color = Palette.fg3.copy(alpha = if (enabled) 1f else 0.7f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) Icon(trailing, contentDescription = null, tint = colour, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SheetDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Palette.border))
}

// --- Dialogs ---------------------------------------------------------------

/** A dialog: `overlay`, radius L, a full outline, Cancel before the main action. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    buttons: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.overlay,
        titleContentColor = Palette.fg,
        textContentColor = Palette.fg2,
        shape = CardShape,
        modifier = Modifier.border(1.dp, Palette.borderStrong, CardShape).semantics { testTagsAsResourceId = true },
        title = { Text(title, style = Type.heading) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) },
        confirmButton = {
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { buttons() }
        },
    )
}

@Composable
fun DialogText(text: String) = Text(text, style = Type.row.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = Palette.fg2)

/** A dialog's main action: primary, or solid danger when it deletes something. */
@Composable
fun DialogConfirm(text: String, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false) {
    if (destructive) DangerButton(text, onClick, enabled = enabled, tag = "dialog:confirm", compact = true, solid = true)
    else PrimaryButton(text, onClick, enabled = enabled, tag = "dialog:confirm", compact = true)
}

@Composable
fun DialogDismiss(onClick: () -> Unit, text: String = "Cancel", tag: String = "dialog:dismiss") {
    SecondaryButton(text, onClick, tag = tag, compact = true, outlined = true)
}

@Composable
fun ConfirmDialog(
    title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    destructive: Boolean = false, showCancel: Boolean = true,
) {
    AppDialog(title, onDismiss, buttons = {
        if (showCancel) DialogDismiss(onDismiss)
        DialogConfirm(confirmLabel, onConfirm, destructive = destructive)
    }) { DialogText(text) }
}

/** A dialog with one text field (new playlist, rename), focused at once. */
@Composable
fun TextPromptDialog(
    title: String, initial: String, placeholder: String, confirmLabel: String,
    onConfirm: (String) -> Unit, onDismiss: () -> Unit, extra: (@Composable () -> Unit)? = null,
) {
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AppDialog(title, onDismiss, buttons = {
        DialogDismiss(onDismiss)
        DialogConfirm(confirmLabel, { onConfirm(text.trim()) }, enabled = text.isNotBlank())
    }) {
        TextInput(text, { text = it.take(50) }, placeholder, tag = "dialog:text", imeAction = ImeAction.Done,
                  fieldModifier = Modifier.focusRequester(focus), onSubmit = { if (text.isNotBlank()) onConfirm(text.trim()) })
        extra?.invoke()
    }
}
