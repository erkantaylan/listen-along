package com.erkantaylan.listenalong.feature.player

import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.ControlShape
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.GroupLabel
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.QuietButton
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.dragHandle
import com.erkantaylan.listenalong.core.designsystem.rememberReorderState
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.player.NowPlaying
import com.erkantaylan.listenalong.core.player.PlayerControls
import com.erkantaylan.listenalong.core.player.QueueItem
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.LocalOnline
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongRow

/**
 * The queue, over the full player: what plays now, the songs added by hand
 * (drag them, Clear), then the rest of the context in the order it will really
 * play, shuffle included. Tapping a row plays it.
 */
@Composable
fun QueueSheet(now: NowPlaying, player: PlayerControls, actions: AppActions, onCleared: (undo: () -> Unit) -> Unit, onClose: () -> Unit) {
    val next by player.upNext.collectAsStateWithLifecycle()
    val online = LocalOnline.current
    val list = rememberLazyListState()

    // While a row is dragged the order on screen is ours; then the player's again.
    var manual by remember { mutableStateOf(next.manual) }
    var moving by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(next.manual) { if (moving == null) manual = next.manual }
    // What changed during the drag was not shown: catch up once the move has come back from the player.
    LaunchedEffect(moving) {
        if (moving == null) {
            delay(400)
            manual = player.upNext.value.manual
        }
    }
    val ids = remember(manual) { manual.mapTo(HashSet()) { it.entryId } }
    val reorder = rememberReorderState(
        list, isDraggable = { it is String && it in ids }, onStart = { moving = it },
        onOver = { over ->
            val from = manual.indexOfFirst { it.entryId == moving }
            val to = manual.indexOfFirst { it.entryId == over }
            if (from >= 0 && to >= 0) manual = manual.toMutableList().apply { add(to, removeAt(from)) }
        },
        onEnd = {
            moving?.let { id -> player.moveManual(id, manual.indexOfFirst { it.entryId == id }) }
            moving = null
        },
    )

    PlayerSheet("queue-sheet", onClose, header = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(AppIcons.ChevronDown, "Close the queue", tag = "back", iconSize = 30.dp, onClick = onClose)
            Text("Queue", style = Type.title, color = Palette.fg, modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() })
        }
    }) {
        LazyColumn(Modifier.fillMaxSize().testTag("queue"), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            val song = now.song
            if (song != null) {
                item(key = "now-label") { GroupLabel("Now playing") }
                item(key = "now") { SongRow("queue:now", song, onClick = player::togglePlay, onMenu = { actions.songMenu(SongMenu(song, queueItems = false)) }) }
            }
            if (manual.isNotEmpty()) {
                item(key = "manual-label") {
                    GroupLabel("Next in queue", Modifier.padding(top = 8.dp)) { QuietButton("Clear", { onCleared(player.clearManual()) }, accent = false, tag = "queue-clear") }
                }
                itemsIndexed(manual, key = { _, i -> i.entryId }, contentType = { _, _ -> "manual" }) { n, item ->
                    val dragging = reorder.draggingKey == item.entryId
                    val moves = listOfNotNull(
                        if (n > 0) CustomAccessibilityAction("Move up") { player.moveManual(item.entryId, n - 1); true } else null,
                        if (n < manual.size - 1) CustomAccessibilityAction("Move down") { player.moveManual(item.entryId, n + 1); true } else null,
                    )
                    QueueRow(
                        "queue:$n", item, online, player, actions,
                        Modifier.then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                            .graphicsLayer { translationY = reorder.translationOf(item.entryId) }
                            .shadow(if (dragging) 8.dp else 0.dp, ControlShape).semantics { customActions = moves },
                        handle = {
                            Box(Modifier.dragHandle(reorder, item.entryId).size(width = 40.dp, height = 48.dp).testTag("drag:$n"), contentAlignment = Alignment.Center) {
                                Icon(AppIcons.DragHandle, contentDescription = "Drag to reorder", tint = Palette.fg3, modifier = Modifier.size(22.dp))
                            }
                        },
                    )
                }
            }
            if (next.context.isNotEmpty()) {
                item(key = "context-label") { GroupLabel("Next from ${now.context?.name?.ifBlank { null } ?: "this list"}", Modifier.padding(top = 8.dp)) }
                itemsIndexed(next.context, key = { _, i -> i.entryId }, contentType = { _, _ -> "context" }) { n, item ->
                    QueueRow("queue:${manual.size + n}", item, online, player, actions, Modifier.animateItem())
                }
            }
            item(key = "end") {
                val after = when {
                    next.more > 0 -> "and ${String.format(java.util.Locale.US, "%,d", next.more)} more"
                    now.context?.type == ContextType.RADIO -> "A new shuffle follows"
                    now.repeatMode == Player.REPEAT_MODE_ALL && next.context.isNotEmpty() -> "Then it starts again"
                    else -> null
                }
                if (manual.isEmpty() && next.context.isEmpty() && now.context?.type != ContextType.RADIO) EmptyState("Nothing queued. Use “Add to queue” on any song.")
                else if (after != null) Text(after, style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(horizontal = Dimens.inset, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun QueueRow(
    tag: String, item: QueueItem, online: Boolean, player: PlayerControls, actions: AppActions, modifier: Modifier, handle: (@Composable () -> Unit)? = null,
) {
    val playable = online || item.local
    SongRow(
        tag = tag, song = item.song, modifier = modifier, marksPlaying = false, leading = handle,
        unavailable = if (playable) null else "not on this device",
        onClick = if (playable) { { player.jumpTo(item.entryId) } } else null,
        onMenu = { actions.songMenu(SongMenu(item.song, onRemoveFromQueue = { player.removeEntries(listOf(item.entryId)) })) },
        trailing = {
            IconAction(AppIcons.Close, "Remove ${item.song.title} from the queue", tag = "unqueue", tint = Palette.fg3, iconSize = 20.dp) { player.removeEntries(listOf(item.entryId)) }
        },
    )
}
