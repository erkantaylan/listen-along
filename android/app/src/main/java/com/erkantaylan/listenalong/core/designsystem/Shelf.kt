package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The side of a card's cover on a shelf. */
val CardCover: Dp = 136.dp

/** A heading and one row of cards that scrolls sideways and snaps; "Show all" when there is a page for it. */
@Composable
fun Shelf(title: String, tag: String, onShowAll: (() -> Unit)? = null, headerAction: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    Column(Modifier.fillMaxWidth().testTag(tag)) {
        SectionHeading(title) {
            headerAction?.invoke()
            if (onShowAll != null) QuietButton("Show all", onShowAll, accent = false, tag = "$tag:all")
        }
        LazyRow(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state, androidx.compose.foundation.gestures.snapping.SnapPosition.Start),
            contentPadding = PaddingValues(horizontal = Dimens.inset - 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/** A card on a shelf: the cover, the name on up to two lines, one muted line. */
@Composable
fun MediaCard(
    title: String,
    meta: String?,
    tag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    current: Boolean = false,
    playing: Boolean = false,
    centred: Boolean = false,
    size: Dp = CardCover,
    cover: @Composable () -> Unit,
) {
    val align = if (centred) TextAlign.Center else TextAlign.Start
    Column(
        Modifier.pressable(CardShape, if (current) Palette.accentSubtle else androidx.compose.ui.graphics.Color.Transparent, onLongClick = onLongClick, onClick = onClick)
            .padding(6.dp).width(size).testTag(tag),
    ) {
        cover()
        Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (current) {
                EqualizerIcon(playing)
                Spacer(Modifier.width(6.dp))
            }
            Text(title, style = if (current) Type.rowStrong else Type.row, color = if (current) Palette.accentFgStrong else Palette.fg,
                 maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.weight(1f))
        }
        if (!meta.isNullOrBlank()) {
            Text(meta, style = Type.meta, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * A tile of Home's top grid and of Search's Browse: a 56dp cover flush left
 * and a name on up to two lines. [colour] is the cover's: with large text the
 * tile grows and the cover with it.
 */
@Composable
fun Tile(
    title: String,
    colour: androidx.compose.ui.graphics.Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    current: Boolean = false,
    playing: Boolean = false,
    cover: @Composable () -> Unit,
) {
    Row(
        modifier.pressable(ControlShape, if (current) Palette.accentSubtle else Palette.raised, onLongClick = onLongClick, onClick = onClick)
            .height(IntrinsicSize.Min).heightIn(min = 56.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.fillMaxHeight().width(56.dp).background(colour), contentAlignment = Alignment.Center) { cover() }
        Text(title, style = Type.rowStrong.copy(fontSize = TextSizes.meta, lineHeight = androidx.compose.ui.unit.TextUnit(1.3f, androidx.compose.ui.unit.TextUnitType.Em)),
             color = if (current) Palette.accentFgStrong else Palette.fg, maxLines = 2, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp))
        if (current) EqualizerIcon(playing, Modifier.padding(end = 12.dp))
    }
}

// --- Loading ---------------------------------------------------------------

/** True once loading has lasted 200ms: a fast answer never flashes a skeleton. */
@Composable
fun rememberSlow(loading: Boolean): Boolean {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        slow = false
        if (loading) {
            delay(200)
            slow = true
        }
    }
    return loading && slow
}

/** A row of two tiles, as tall as the taller one. */
@Composable
fun TileRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = Dimens.inset, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Bar(width: Dp, height: Dp) = Box(Modifier.size(width, height).clip(ControlShape).background(Palette.raised))

/** Skeleton rows: a cover box and two bars, still. Shown after 200ms. */
@Composable
fun SkeletonRows(count: Int = 8, round: Boolean = false, modifier: Modifier = Modifier) {
    if (!rememberSlow(true)) return
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Loading" }.testTag("loading")) {
        repeat(count) { i ->
            Row(Modifier.clearAndSetSemantics {}.heightIn(min = Dimens.rowHeight).padding(horizontal = Dimens.inset), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(Dimens.songThumb).clip(if (round) PillShape else coverShape(Dimens.songThumb)).background(Palette.raised))
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bar(listOf(180.dp, 140.dp, 220.dp, 160.dp)[i % 4], 12.dp)
                    Bar(listOf(90.dp, 120.dp, 70.dp)[i % 3], 10.dp)
                }
            }
        }
    }
}

/** A shelf that is still loading. */
@Composable
fun SkeletonShelf(round: Boolean = false) {
    if (!rememberSlow(true)) return
    Column(Modifier.fillMaxWidth().padding(start = Dimens.inset, top = 12.dp).clearAndSetSemantics {}) {
        Bar(140.dp, 18.dp)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(3) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(CardCover).clip(if (round) PillShape else CardShape).background(Palette.raised))
                    Bar(100.dp, 12.dp)
                }
            }
        }
    }
}
