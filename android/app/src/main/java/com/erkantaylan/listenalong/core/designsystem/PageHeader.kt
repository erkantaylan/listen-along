package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A phone on its side: little height, width to spare. Bars that stand over each other share a line then. */
@Composable
fun shortAndWide(): Boolean = LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp >= 600 }

/** The title row of a tab's root (Home, Library): the name in Display, actions at the end. */
@Composable
fun RootHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = Dimens.inset, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Type.display, color = Palette.fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.weight(1f).semantics { heading() })
        actions()
    }
}

/** Whether a page's header (the list's first item) has scrolled out from under the top bar. */
@Composable
fun rememberCollapsed(list: LazyListState): State<Boolean> = remember(list) {
    derivedStateOf { list.firstVisibleItemIndex > 0 }
}

/**
 * The 56dp bar of a page inside a tab: Back, then the page's name and its
 * Play once the header has scrolled away ([collapsed]).
 */
@Composable
fun PageTopBar(
    title: String,
    collapsed: Boolean,
    onBack: () -> Unit,
    play: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val alpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(150), label = "title")
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(AppIcons.Back, "Back", tag = "back", onClick = onBack)
        Text(title, style = Type.title, color = Palette.fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.weight(1f).padding(horizontal = 8.dp).alpha(alpha).let { if (collapsed) it else it.clearAndSetSemantics {} })
        actions()
        if (play != null) AnimatedVisibility(collapsed, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) { play() }
    }
}

/** The side of a page header's cover. */
val HeaderCover: Dp = 96.dp

/**
 * The block on top of a playlist, an artist, an album and Radio: the cover,
 * what it is, its name, the facts. It scrolls away with the list. With very
 * large text the cover goes above the text, which then has the full width.
 */
@Composable
fun PageHeader(
    kind: String,
    title: String,
    facts: @Composable ColumnScope.() -> Unit,
    kindIcon: ImageVector? = null,
    cover: @Composable () -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val text: @Composable ColumnScope.() -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (kindIcon != null) {
                Icon(kindIcon, contentDescription = null, tint = Palette.fg3, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(kind, style = Type.metaMedium, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // A long name steps down a size rather than being cut after two words.
        Text(title, style = if (title.length > 22) Type.heading.copy(fontWeight = Type.display.fontWeight) else Type.display, color = Palette.fg,
             maxLines = if (title.length > 22) 3 else 2, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.padding(vertical = 2.dp).testTag("page-title").semantics { heading() })
        facts()
    }
    if (stacked) {
        Column(Modifier.fillMaxWidth().padding(start = Dimens.inset, end = Dimens.inset, bottom = 8.dp)) {
            cover()
            Column(Modifier.padding(top = 12.dp), content = text)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(start = Dimens.inset, end = Dimens.inset, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            cover()
            Column(Modifier.weight(1f).padding(start = 16.dp), content = text)
        }
    }
}

/** A header's facts: who in `fg` and semibold, the rest muted. */
@Composable
fun FactsLine(lead: String?, rest: List<String>) {
    val parts = rest.filter { it.isNotBlank() }
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
            if (!lead.isNullOrBlank()) {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.fg, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                append(lead)
                pop()
                if (parts.isNotEmpty()) append(" · ")
            }
            append(parts.joinToString(" · "))
        },
        style = Type.meta, color = Palette.fg3, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
}

/** Play, Shuffle and the page's own icon buttons, in one row under the header. */
@Composable
fun ActionRow(
    playing: Boolean,
    enabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: (() -> Unit)?,
    extra: @Composable RowScope.() -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().padding(start = Dimens.inset, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayButton(playing, onPlay, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        if (onShuffle != null) IconAction(AppIcons.Shuffle, "Shuffle play", tag = "shuffle-all", enabled = enabled, onClick = onShuffle)
        extra()
    }
}
