package com.erkantaylan.listenalong.core.designsystem

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Chips, the covers of initials, the equaliser of the playing row, the
 * downloaded mark and the switch. A selected or active thing is a background
 * tint, never an edge (DESIGN.md "No accent edges").
 */

// --- Chips -----------------------------------------------------------------

/** One chip of a [KindChips] row: a view of the same place. */
data class Kind(val key: String, val label: String, val count: Int? = null)

/** A row that scrolls sideways on one line, fading out at the end that is cut. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier.fillMaxWidth().fadingEdges(scroll).horizontalScroll(scroll).padding(horizontal = Dimens.inset),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

private fun Modifier.fadingEdges(scroll: ScrollState): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val w = 16.dp.toPx()
        if (scroll.value > 0) {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
        }
        if (scroll.value < scroll.maxValue) {
            drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width),
                     topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = BlendMode.DstIn)
        }
    }

/** Kind chips: views of one place, one always chosen (Library's Playlists / Songs / ..., Search's All / Songs / ...). */
@Composable
fun KindChips(kinds: List<Kind>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    ChipRow(modifier) {
        kinds.forEach { kind ->
            val active = kind.key == selected
            val into = remember { BringIntoViewRequester() }
            var size by remember { mutableStateOf(IntSize.Zero) }
            val beyond = with(LocalDensity.current) { 32.dp.toPx() }
            // Past the fade at the row's end, with the edge of the next chip in sight.
            LaunchedEffect(active, size) { if (active && size != IntSize.Zero) into.bringIntoView(Rect(-beyond, 0f, size.width + beyond, size.height.toFloat())) }
            Chip(
                fill = if (active) Palette.accentFgStrong else Palette.tonal,
                pressedFill = if (active) Palette.accentHover else Palette.bg4,
                outline = null, role = Role.Tab, active = active, tag = "kind:${kind.key}", onClick = { onSelect(kind.key) },
                modifier = Modifier.bringIntoViewRequester(into).onSizeChanged { size = it },
            ) {
                Text(kind.label, style = Type.metaMedium, fontWeight = if (active) FontWeight.SemiBold else null,
                     color = if (active) Palette.onAccent else Palette.fg, maxLines = 1)
                if (kind.count != null && kind.count > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text("${kind.count}", style = Type.metaMedium, color = if (active) Palette.onAccent else Palette.accentFg, maxLines = 1)
                }
            }
        }
    }
}

/** A chip that narrows a list and combines with others: outlined; on = the accent tint and a check. */
@Composable
fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier, count: Int? = null) {
    Chip(
        fill = if (selected) Palette.accentSubtle else Color.Transparent,
        pressedFill = Palette.pressed,
        outline = if (selected) null else Palette.borderStrong,
        role = Role.Checkbox, active = selected, tag = tag, onClick = onClick, modifier = modifier,
    ) {
        if (selected) {
            Icon(AppIcons.Check, contentDescription = null, tint = Palette.accentFg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = Type.metaMedium, color = if (selected) Palette.accentFg else Palette.fg, maxLines = 1)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            Text("$count", style = Type.metaMedium, color = if (selected) Palette.accentFg else Palette.fg3, maxLines = 1)
        }
    }
}

/** 36dp to look at, 48dp to touch. */
@Composable
private fun Chip(
    fill: Color, pressedFill: Color, outline: Color?, role: Role, active: Boolean, tag: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier.heightIn(min = Dimens.touchTarget)
            .clickable(interaction, indication = null, role = role, onClick = onClick)
            .semantics { selected = active }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(PillShape).background(if (pressed) pressedFill else fill)
                .let { if (outline != null) it.border(1.dp, outline, PillShape) else it }
                .heightIn(min = 36.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/** One cell of a [SegmentedControl]. */
data class Segment(val label: String, val tag: String, val icon: ImageVector? = null)

/** Two or three options that must all be visible and equal (Public / Private in a form). The chosen one is a tint. */
@Composable
fun SegmentedControl(segments: List<Segment>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(ControlShape).background(Palette.field).border(1.dp, Palette.borderStrong, ControlShape).padding(3.dp)) {
        segments.forEachIndexed { i, segment ->
            val active = i == selected
            Row(
                Modifier.weight(1f)
                    .pressable(RoundedCornerShape(6.dp), if (active) Palette.accentSubtle else Color.Transparent, role = Role.RadioButton) { onSelect(i) }
                    .semantics { this.selected = active }
                    .heightIn(min = 42.dp).padding(horizontal = 8.dp, vertical = 6.dp).testTag(segment.tag),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                val tint = if (active) Palette.accentFgStrong else Palette.fg2
                if (segment.icon != null) {
                    Icon(segment.icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(segment.label, style = if (active) Type.rowStrong else Type.row, color = tint, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
}

// --- Covers ----------------------------------------------------------------

/** A playlist's cover: its initials on its cover colour, the same as on the web. Never an image. Decorative. */
@Composable
fun CoverTile(id: String, name: String?, size: Dp = 48.dp, modifier: Modifier = Modifier, shape: Shape = coverShape(size)) {
    Initials(PlaylistCover.initials(name), Palette.coverFor(id), size, shape, modifier)
}

/** Radius S on a thumb, M on a tile, L on a page's cover. */
fun coverShape(size: Dp): Shape = RoundedCornerShape(
    when {
        size < 56.dp -> Dimens.badgeRadius
        size < 120.dp -> Dimens.controlRadius
        else -> Dimens.panelRadius
    },
)

@Composable
fun Initials(text: String, colour: Color, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(shape).background(colour).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Sized by the cover, not by the font scale: it is a picture.
        val px = with(LocalDensity.current) { (size * 0.34f).toSp() }
        Text(text, style = Type.heading.copy(fontSize = px, fontWeight = FontWeight.Bold, lineHeight = px * 1.2f), color = Palette.fg,
             maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)
    }
}

// --- Marks -----------------------------------------------------------------

/** Movement is off in the system's settings ("Remove animations"). */
private fun still(): Boolean = !ValueAnimator.areAnimatorsEnabled()

/** The playing row's equaliser: three bars, moving while [playing]. */
@Composable
fun EqualizerIcon(playing: Boolean, modifier: Modifier = Modifier, size: Dp = 14.dp, tint: Color = Palette.accentFg) {
    val heights: List<State<Float>>? = if (playing && !still()) {
        val transition = rememberInfiniteTransition(label = "eq")
        listOf(430, 560, 490).map { ms ->
            transition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "bar")
        }
    } else null
    Canvas(modifier.size(size).semantics { contentDescription = if (playing) "Playing" else "Paused" }) {
        val gap = this.size.width / 7
        val bar = (this.size.width - gap * 2) / 3
        repeat(3) { i ->
            val h = this.size.height * (heights?.get(i)?.value ?: listOf(0.55f, 0.85f, 0.4f)[i])
            drawRoundRect(tint, Offset(i * (bar + gap), this.size.height - h), Size(bar, h), CornerRadius(bar / 3))
        }
    }
}

/** What a song or playlist's downloaded mark says. */
sealed interface DownloadMark {
    data object Downloaded : DownloadMark
    /** Downloading; [fraction] null while unknown. */
    data class Progress(val fraction: Float?) : DownloadMark
    /** Wanted but held back (no Wi-Fi, offline, paused). */
    data object Waiting : DownloadMark
}

/**
 * The downloaded mark: a small filled circle with a down arrow in the success
 * colour before a subtitle; a ring while downloading. Decorative next to a
 * text that says the same, so no TalkBack label by default.
 */
@Composable
fun DownloadMarkIcon(mark: DownloadMark, modifier: Modifier = Modifier, size: Dp = 16.dp, label: String? = null) {
    val described = if (label != null) Modifier.semantics { contentDescription = label } else Modifier
    when (mark) {
        DownloadMark.Downloaded ->
            Icon(AppIcons.DownloadedCircle, contentDescription = null, tint = Palette.success,
                 modifier = modifier.size(size).then(described).testTag("downloaded-mark"))
        is DownloadMark.Progress -> Box(modifier.size(size).then(described).testTag("downloading-mark")) { ProgressRing(mark.fraction) }
        DownloadMark.Waiting ->
            Icon(AppIcons.DownloadCircleOutline, contentDescription = null, tint = Palette.fg3,
                 modifier = modifier.size(size).then(described).testTag("waiting-mark"))
    }
}

/** A thin ring filling up; turning while [fraction] is unknown. */
@Composable
fun ProgressRing(fraction: Float?, modifier: Modifier = Modifier.fillMaxSize(), stroke: Dp = 2.dp) {
    if (fraction != null) {
        CircularProgressIndicator(progress = { fraction }, color = Palette.accentFg, trackColor = Palette.tonalHover, strokeWidth = stroke, gapSize = 0.dp, modifier = modifier)
    } else {
        CircularProgressIndicator(color = Palette.accentFg, trackColor = Palette.tonalHover, strokeWidth = stroke, gapSize = 0.dp, modifier = modifier)
    }
}

// --- Settings rows ---------------------------------------------------------

@Composable
fun AppSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, tag: String, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Palette.onAccent,
            checkedTrackColor = Palette.accent,
            checkedBorderColor = Palette.accent,
            uncheckedThumbColor = Palette.fg3,
            uncheckedTrackColor = Palette.field,
            uncheckedBorderColor = Palette.borderStrong,
        ),
        modifier = Modifier.testTag(tag),
    )
}

/** A setting: a label and a muted hint, its switch at the end; the whole row toggles it. */
@Composable
fun SwitchRow(label: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit, tag: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickableNoRipple { onChange(!checked) }
            .semantics(mergeDescendants = true) { role = Role.Switch; this.selected = checked }
            .heightIn(min = Dimens.touchTarget).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = Type.row, color = Palette.fg)
            if (hint != null) Text(hint, style = Type.meta, color = Palette.fg3)
        }
        AppSwitch(checked, null, tag)
    }
}
