package com.erkantaylan.listenalong.app

import androidx.compose.ui.semantics.clearAndSetSemantics
import com.erkantaylan.listenalong.core.designsystem.shortAndWide
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.CardShape
import com.erkantaylan.listenalong.core.designsystem.CountBadge
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PillShape
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.Type

/** The three tabs. Each keeps its own back stack. */
enum class Tab(val label: String, val icon: ImageVector, val tag: String) {
    HOME("Home", AppIcons.Home, "tab:home"),
    SEARCH("Search", AppIcons.Search, "tab:search"),
    LIBRARY("Library", AppIcons.Library, "tab:library"),
}

/**
 * The app's frame: the page edge to edge on the page colour, and under it one
 * opaque block with the mini player (only when something is loaded) and the
 * tabs. Content never runs under that block; the keyboard covers it.
 */
@Composable
fun AppShell(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    badge: (Tab) -> String?,
    miniPlayer: (@Composable () -> Unit)?,
    /** How tall the block at the bottom is, system bar included (the snackbar stands on it). */
    onBottomHeight: (Dp) -> Unit,
    /** Under the full player: nothing here can be reached, by TalkBack neither. */
    covered: Boolean = false,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var bottom by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().let { if (covered) it.clearAndSetSemantics {} else it }.background(Palette.page)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().statusBarsPadding()
                // The block below already holds this much of the keyboard's height away.
                .consumeWindowInsets(PaddingValues(bottom = with(density) { bottom.toDp() })).imePadding(),
        ) { content() }
        Column(
            Modifier.fillMaxWidth().background(Palette.page).onSizeChanged {
                bottom = it.height
                onBottomHeight(with(density) { it.height.toDp() })
            },
        ) {
            if (miniPlayer != null && shortAndWide()) {
                // On its side the tabs stand next to the mini player, as icons: the list gets their height.
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { miniPlayer() }
                    Tab.entries.forEach { tab -> TabButton(tab, tab == selected, badge(tab), Modifier.width(72.dp), iconOnly = true) { onSelect(tab) } }
                }
            } else {
                if (miniPlayer != null) {
                    Spacer(Modifier.size(4.dp))
                    miniPlayer()
                }
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp)) {
                    Tab.entries.forEach { tab -> TabButton(tab, tab == selected, badge(tab), Modifier.weight(1f)) { onSelect(tab) } }
                }
            }
        }
    }
}

/** A tab: an icon over its label; the one on screen has the accent tint behind the icon and accent text. */
@Composable
private fun TabButton(tab: Tab, active: Boolean, badge: String?, modifier: Modifier, iconOnly: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint = if (active) Palette.accentFg else Palette.fg3
    // A phone on its side has little height to give away: the label goes beside the icon.
    val short = LocalConfiguration.current.screenHeightDp < 480
    val touch = modifier.heightIn(min = if (short) 48.dp else 64.dp)
        .clickable(interaction, indication = null, role = Role.Tab, onClick = onClick)
        .semantics { this.selected = active; if (badge != null) contentDescription = "${tab.label}, $badge downloading" else if (iconOnly) contentDescription = tab.label }
        .padding(vertical = if (short) 4.dp else 6.dp).testTag(tab.tag)
    val content: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.clip(PillShape).background(if (active) Palette.accentSubtle else if (pressed) Palette.pressed else Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 3.dp),
            ) { Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp)) }
            if (badge != null) CountBadge(badge, modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-3).dp))
        }
        if (!iconOnly) Text(tab.label, style = Type.small, color = tint, maxLines = 1)
    }
    if (short) Row(touch, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { content() }
    else Column(touch, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { content() }
}

/** One short message at a time, bottom centre above the player: `overlay`, an outline, and Undo when there is one. */
@Composable
fun AppSnackbar(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Row(
            Modifier.padding(horizontal = 12.dp).shadow(12.dp, CardShape).clip(CardShape).background(Palette.overlay).border(1.dp, Palette.borderStrong, CardShape)
                .heightIn(min = 48.dp).padding(start = 16.dp, end = if (data.visuals.actionLabel != null) 6.dp else 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }.testTag("snackbar"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.visuals.message, style = Type.meta.copy(fontSize = Type.row.fontSize), color = Palette.fg, maxLines = 3, overflow = TextOverflow.Ellipsis,
                 modifier = Modifier.weight(1f, fill = data.visuals.actionLabel != null).padding(vertical = 12.dp))
            data.visuals.actionLabel?.let {
                Spacer(Modifier.width(8.dp))
                QuietButton(it, data::performAction, tag = "snackbar-action")
            }
        }
    }
}

/** The space under the last thing on a page. */
internal val SnackbarGap = Dimens.gap
