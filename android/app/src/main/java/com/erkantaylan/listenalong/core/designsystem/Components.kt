package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Radius M: rows, inputs, tiles, menu items. */
val ControlShape = RoundedCornerShape(Dimens.controlRadius)
/** Radius L: cards, dialogs, the mini player. */
val CardShape = RoundedCornerShape(Dimens.panelRadius)
/** Buttons and search fields. */
val PillShape = CircleShape

private const val FILL_MS = 120

/**
 * A pressable surface: [fill] at rest, [pressedFill] while pressed, no ripple.
 * Every row, tile and menu item uses it, so they all answer a touch alike.
 * (A selected or playing thing is a [fill] tint, never an edge.)
 */
@Composable
fun Modifier.pressable(
    shape: Shape = ControlShape,
    fill: Color = Color.Transparent,
    pressedFill: Color = Palette.pressed,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?,
): Modifier {
    if (onClick == null && onLongClick == null) return clip(shape).background(fill)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val color by animateColorAsState(if (pressed) pressedFill else fill, tween(FILL_MS), label = "fill")
    return clip(shape).background(color).combinedClickable(
        interactionSource = interaction, indication = null, enabled = enabled, role = role,
        onClickLabel = onClickLabel, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = onClick ?: {},
    )
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)

// --- Buttons ---------------------------------------------------------------

/**
 * An icon button: no fill, a round `pressed` fill under the finger, 48dp.
 * [toggled] (shuffle, repeat): accent icon and a 4dp dot under it, never a box.
 */
@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    enabled: Boolean = true,
    toggled: Boolean? = null,
    tint: Color = if (toggled == true) Palette.accentFg else Palette.fg2,
    size: Dp = Dimens.touchTarget,
    iconSize: Dp = 24.dp,
    pressedFill: Color = Palette.pressed,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val fill by animateColorAsState(if (pressed) pressedFill else Color.Transparent, tween(FILL_MS), label = "fill")
    Box(
        modifier.size(size).clip(CircleShape).background(fill)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (toggled != null) stateDescription = if (toggled) "On" else "Off"
            }
            .let { if (tag != null) it.testTag(tag) else it },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else Palette.fg4.copy(alpha = 0.55f), modifier = Modifier.size(iconSize))
        if (toggled == true) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = (size - iconSize) / 4 - 2.dp).size(4.dp)
                .clip(CircleShape).background(Palette.accentFg))
        }
    }
}

/** The page's Play (and the player's): round, the accent fill with a dark icon. One per page. */
@Composable
fun PlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    enabled: Boolean = true,
    tag: String = "play-all",
    label: String = if (playing) "Pause" else "Play",
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val target = when {
        !enabled -> Palette.hover
        pressed -> Palette.accentPressed
        else -> Palette.accent
    }
    val fill by animateColorAsState(target, tween(FILL_MS), label = "fill")
    Box(
        modifier.size(maxOf(size, Dimens.touchTarget))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Icon(if (playing) AppIcons.Pause else AppIcons.Play, contentDescription = null,
                 tint = if (enabled) Palette.onAccent else Palette.fg4, modifier = Modifier.size(size * 0.54f))
        }
    }
}

private fun buttonPadding(compact: Boolean) =
    if (compact) PaddingValues(horizontal = 14.dp, vertical = 4.dp) else PaddingValues(horizontal = 20.dp, vertical = 8.dp)

private fun Modifier.buttonSize(compact: Boolean) = heightIn(min = if (compact) 36.dp else 44.dp)

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    enabled: Boolean,
    tag: String?,
    compact: Boolean,
    fill: Color,
    pressedFill: Color,
    content: Color,
    border: Color? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        interactionSource = interaction,
        border = if (enabled && border != null) BorderStroke(1.dp, border) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (pressed) pressedFill else fill,
            contentColor = content,
            disabledContainerColor = Palette.hover,
            disabledContentColor = Palette.fg4,
        ),
        contentPadding = buttonPadding(compact),
        modifier = modifier.buttonSize(compact).alpha(if (enabled) 1f else 0.7f)
            .let { if (tag != null) it.testTag(tag) else it },
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Type.rowStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The one main action of a dialog, a form or an empty page: accent fill, dark label. */
@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true, tag: String? = null, compact: Boolean = false,
) = PillButton(text, onClick, modifier, icon, enabled, tag, compact, Palette.accent, Palette.accentPressed, Palette.onAccent)

/** Everything else with a label: the tonal fill, no outline. [outlined]: a 1dp outline and no fill, on `raised` or `overlay`. */
@Composable
fun SecondaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true, tag: String? = null, compact: Boolean = false, outlined: Boolean = false,
) = PillButton(text, onClick, modifier, icon, enabled, tag, compact, if (outlined) Color.Transparent else Palette.tonal,
               if (outlined) Palette.tonal else Palette.bg4, Palette.fg, if (outlined) Palette.borderStrong else null)

/** Anything that deletes, removes or signs out: red label and outline. [solid]: only for the confirm step of a dialog. */
@Composable
fun DangerButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true, tag: String? = null, compact: Boolean = false, solid: Boolean = false,
) = PillButton(text, onClick, modifier, icon, enabled, tag, compact, if (solid) Palette.dangerSolid else Color.Transparent,
               if (solid) Palette.dangerBorder else Palette.dangerMuted, if (solid) Palette.onSolid else Palette.danger,
               if (solid) null else Palette.dangerBorder)

/** A quiet text button ("Show all", "Clear", "Not now"). */
@Composable
fun QuietButton(
    text: String, onClick: () -> Unit, accent: Boolean = true, tag: String? = null, enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    TextButton(
        onClick = onClick, enabled = enabled, shape = PillShape, interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = modifier.let { if (tag != null) it.testTag(tag) else it },
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (pressed) Palette.pressed else Color.Transparent,
            contentColor = if (accent) Palette.accentFg else Palette.fg2,
            disabledContentColor = Palette.fg4.copy(alpha = 0.55f),
        ),
    ) { Text(text, style = Type.rowStrong, maxLines = 1) }
}

// --- Headings and text -----------------------------------------------------

/** A section or shelf heading, with an optional action at its end ("Show all"). */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).padding(start = Dimens.inset, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Type.heading, color = Palette.fg, maxLines = 2, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.invoke()
    }
}

/** A small muted label over a group of rows, sentence case. */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = Dimens.inset, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Type.label, color = Palette.fg3, modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.invoke()
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Type.metaMedium, color = Palette.fg2, modifier = modifier.padding(bottom = 6.dp))
}

// --- Input -----------------------------------------------------------------

/**
 * A text field: the sunken `field` well with a strong outline, the accent
 * outline while focused. [search]: fully round with the magnifier and a clear
 * button while there is text.
 */
@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tag: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    search: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = if (search) ImeAction.Search else ImeAction.Default,
    fieldModifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    fill: Color = Palette.field,
) {
    var focused by remember { mutableStateOf(false) }
    // The cursor starts, and lands after a change from outside, at the end of the text.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    val shape = if (search) PillShape else ControlShape
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(fill)
            .border(if (focused) 2.dp else 1.dp, if (focused) Palette.accent else Palette.borderStrong, shape)
            .padding(start = if (search) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (search) {
            Icon(AppIcons.Search, contentDescription = null, tint = Palette.fg3, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (value.isEmpty()) {
                Text(placeholder, color = if (fill == Palette.field) Palette.fg4 else Palette.fg3, style = Type.row.copy(fontSize = TextSizes.title), maxLines = 1,
                     overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = shown,
                onValueChange = { next ->
                    val changed = next.text != value
                    field = next
                    if (changed) onValueChange(next.text)
                },
                singleLine = true,
                textStyle = Type.row.copy(color = Palette.fg, fontSize = TextSizes.title),
                cursorBrush = SolidColor(Palette.accentFg),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onAny = { onSubmit?.invoke() }),
                modifier = fieldModifier.fillMaxWidth().testTag(tag).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = placeholder },
            )
        }
        if (onClear != null) IconAction(AppIcons.Close, "Clear", tag = "$tag-clear", size = 44.dp, iconSize = 20.dp, onClick = onClear)
        else Spacer(Modifier.width(12.dp))
    }
}

// --- Cards and notices -----------------------------------------------------

/** A card that holds a form or a group of settings: `raised`, radius L, its title inside (no header band). */
@Composable
fun Card(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.inset).clip(CardShape).background(Palette.raised).padding(16.dp)) {
        if (title != null) {
            Text(title, style = Type.title, color = Palette.fg, modifier = Modifier.padding(bottom = 10.dp).semantics { heading() })
        }
        content()
    }
}

enum class AlertKind { INFO, WARNING, DANGER, SUCCESS }

/** A notice: a tint with a full outline, one or two lines, actions under the text. */
@Composable
fun Alert(
    text: String, kind: AlertKind = AlertKind.INFO, modifier: Modifier = Modifier,
    icon: ImageVector? = null, action: (@Composable RowScope.() -> Unit)? = null,
) {
    val (bg, edge, fg) = when (kind) {
        AlertKind.INFO -> Triple(Palette.togetherSubtle, Palette.togetherBorder, Palette.together)
        AlertKind.WARNING -> Triple(Palette.warningSubtle, Palette.warningBorder, Palette.warning)
        AlertKind.DANGER -> Triple(Palette.dangerSubtle, Palette.dangerBorder, Palette.danger)
        AlertKind.SUCCESS -> Triple(Palette.successSubtle, Palette.successBorder, Palette.success)
    }
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(bg).border(1.dp, edge, CardShape)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (action != null) 4.dp else 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = Type.meta, color = Palette.fg, modifier = Modifier.weight(1f))
        }
        if (action != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = action)
    }
}

/** "Offline. Showing what is on this phone.": one muted line under a page's title. */
@Composable
fun OfflineLine(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = Dimens.inset, vertical = 6.dp).testTag("offline"), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.CloudOff, contentDescription = null, tint = Palette.warning, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = Type.meta, color = Palette.fg2)
    }
}

/** An empty list: one sentence and one action, left-aligned where the list would start. No illustration. */
@Composable
fun EmptyState(title: String, body: String? = null, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = Dimens.inset, vertical = 20.dp).testTag("empty")) {
        Text(title, style = Type.row, color = Palette.fg)
        if (body != null) Text(body, style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(top = 4.dp))
        if (action != null) Box(Modifier.padding(top = 14.dp)) { action() }
    }
}

/** A failed load: what failed and Try again, above whatever is still shown. */
@Composable
fun LoadError(text: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Alert(text, AlertKind.DANGER, modifier.padding(horizontal = Dimens.inset, vertical = 8.dp)) {
        QuietButton("Try again", onRetry, accent = false, tag = "retry")
    }
}

enum class BadgeTone { NEUTRAL, ACCENT, WARNING, TOGETHER }

/** A small count on a chip or a tab. */
@Composable
fun CountBadge(text: String, tone: BadgeTone = BadgeTone.ACCENT, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        BadgeTone.NEUTRAL -> Palette.bg3 to Palette.fg
        BadgeTone.ACCENT -> Palette.accent to Palette.onAccent
        BadgeTone.WARNING -> Palette.warningSolid to Palette.onAccent
        BadgeTone.TOGETHER -> Palette.togetherSolid to Palette.onSolid
    }
    Text(text, style = Type.small, color = fg, maxLines = 1,
         modifier = modifier.clip(CircleShape).background(bg).padding(horizontal = 6.dp, vertical = 1.dp))
}

@Composable
fun MetaDot() = Text(" · ", style = Type.meta, color = Palette.fg3)
