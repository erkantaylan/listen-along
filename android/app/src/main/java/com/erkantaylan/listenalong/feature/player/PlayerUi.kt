package com.erkantaylan.listenalong.feature.player

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.CardShape
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.DownloadMark
import com.erkantaylan.listenalong.core.designsystem.DownloadMarkIcon
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PlayButton
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.designsystem.coverShape
import com.erkantaylan.listenalong.core.designsystem.pressable
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.CoverArt
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.formatDuration
import com.erkantaylan.listenalong.core.player.NowPlaying
import com.erkantaylan.listenalong.core.player.PlayerControls
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.DownloadingRing
import com.erkantaylan.listenalong.core.ui.LocalOnline
import com.erkantaylan.listenalong.core.ui.LocalReports
import com.erkantaylan.listenalong.core.ui.ReportIcon
import com.erkantaylan.listenalong.core.ui.SongArt
import com.erkantaylan.listenalong.core.ui.SongMenu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The player's position, refreshed twice a second while it plays. */
@Composable
private fun rememberPosition(player: PlayerControls, now: NowPlaying): LongState {
    val position = remember { mutableLongStateOf(player.positionMs()) }
    LaunchedEffect(now.entryId, now.isPlaying, now.buffering) {
        while (true) {
            position.longValue = player.positionMs()
            if (!now.isPlaying) break
            delay(500)
        }
    }
    return position
}

@Composable
private fun rememberArtwork(bytes: ByteArray?): ImageBitmap? = remember(bytes) {
    bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
}

/** The playing song's cover: the picture embedded in the file when the player found one, else the song's. */
@Composable
private fun NowCover(now: NowPlaying, size: Dp, modifier: Modifier = Modifier) {
    val art = rememberArtwork(now.artwork)
    if (art != null) {
        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.size(size).clip(coverShape(size)))
        return
    }
    Box(modifier) {
        SongArt(now.songId, now.youtubeId, now.artist, size = size)
        val large = if (size >= 200.dp) CoverArt.largeUrl(now.youtubeId) else null
        // Not every video has the largest picture: then the one under it stays.
        if (large != null) AsyncImage(model = large, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(coverShape(size)))
    }
}

/**
 * The mini player above the tabs: cover, title and artist, play / pause, next,
 * and a 2dp progress line along its inside bottom. Tap opens the full player,
 * a swipe left or right is next or previous, a long-press the song menu.
 */
@Composable
fun MiniPlayer(now: NowPlaying, player: PlayerControls, onOpen: () -> Unit, onMenu: () -> Unit) {
    val position = rememberPosition(player, now)
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val reach = with(LocalDensity.current) { 72.dp.toPx() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.gap)
            .pressable(CardShape, Palette.raised, Palette.pressed, onClickLabel = "Open the player", onLongClickLabel = "Song actions", onLongClick = onMenu, onClick = onOpen)
            .draggable(
                rememberDraggableState { d -> scope.launch { shift.snapTo((shift.value + d).coerceIn(-reach * 1.4f, reach * 1.4f)) } },
                Orientation.Horizontal,
                onDragStopped = {
                    val moved = shift.value
                    if (moved < -reach && now.hasNext) player.next() else if (moved > reach) player.previous()
                    shift.animateTo(0f, tween(180))
                },
            )
            .drawWithContent {
                drawContent()
                val inset = 12.dp.toPx()
                val h = 2.dp.toPx()
                val y = size.height - h
                val w = size.width - inset * 2
                val done = if (now.durationMs > 0) (position.longValue.toFloat() / now.durationMs).coerceIn(0f, 1f) else 0f
                drawRect(Palette.tonalHover, Offset(inset, y), Size(w, h))
                drawRect(Palette.accent, Offset(inset, y), Size(w * done, h))
            }
            .heightIn(min = 64.dp).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 10.dp).testTag("mini-player"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).graphicsLayer { translationX = shift.value; alpha = 1f - abs(shift.value) / (reach * 2f) }, verticalAlignment = Alignment.CenterVertically) {
            NowCover(now, 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(now.title.ifBlank { "Untitled" }, style = Type.rowStrong, color = Palette.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = now.artist.ifBlank { now.from.orEmpty() }
                if (sub.isNotBlank()) Text(sub, style = Type.meta, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconAction(if (now.isPlaying) AppIcons.Pause else AppIcons.Play, if (now.isPlaying) "Pause" else "Play", tag = "mini:toggle", tint = Palette.fg,
                   iconSize = 30.dp, pressedFill = Palette.bg4, onClick = player::togglePlay)
        IconAction(AppIcons.Next, "Next", tag = "mini:next", enabled = now.hasNext, iconSize = 28.dp, pressedFill = Palette.bg4, onClick = player::next)
    }
}

/** A full-screen sheet that follows the finger down and closes past a quarter of the height (or on a flick). */
internal class SheetDrag(private val scope: CoroutineScope, private val onClose: () -> Unit) {
    private companion object {
        /** Longer than the sheet takes to leave (AppUi); this scope ends with it. */
        const val REOPENED_MS = 300L
    }

    val offset = Animatable(0f)
    var height by mutableFloatStateOf(1f)
    private var closing = false

    fun drag(dy: Float) {
        if (!closing) scope.launch { offset.snapTo((offset.value + dy).coerceAtLeast(0f)) }
    }

    fun settle(velocity: Float) {
        if (closing || offset.value == 0f) return
        if (offset.value > height / 4 || velocity > 2200f) {
            closing = true
            onClose()
            // Opened again before it was gone: it is the same sheet, so it has to come back up.
            scope.launch {
                delay(REOPENED_MS)
                offset.animateTo(0f, tween(200))
                closing = false
            }
        } else scope.launch { offset.animateTo(0f, tween(200)) }
    }

    /** What a scrolling child leaves over at its top moves the sheet; pushing back up first puts the sheet back. */
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0 || offset.value <= 0f) return Offset.Zero
            val used = available.y.coerceAtLeast(-offset.value)
            drag(used)
            return Offset(0f, used)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (offset.value <= 0f) return Velocity.Zero
            settle(available.y)
            return available
        }
    }
}

@Composable
internal fun PlayerSheet(tag: String, onClose: () -> Unit, header: @Composable () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val drag = remember { SheetDrag(scope, onClose) }
    Column(
        Modifier.fillMaxSize().onSizeChanged { drag.height = it.height.toFloat() }.offset { IntOffset(0, drag.offset.value.roundToInt()) }
            .background(Palette.surface)
            // Nothing under the sheet gets a touch that misses its controls.
            .draggable(rememberDraggableState(drag::drag), Orientation.Vertical, onDragStopped = { drag.settle(it) })
            .nestedScroll(drag.connection)
            .windowInsetsPadding(WindowInsets.safeDrawing).testTag(tag),
    ) {
        header()
        content()
    }
}

/** What the full player asks of the app beyond the transport. */
class PlayerLinks(
    val download: DownloadState,
    /** The artists the credit names (none: plain text). */
    val artists: List<Artist>,
    /** Opens what "Playing from" names; null when that leads nowhere. */
    val openContext: ((PlayContext) -> Unit)?,
)

/** The full player: the cover at a sensible size, the title and who it is by, the seek bar and every control. */
@Composable
fun FullPlayer(now: NowPlaying, player: PlayerControls, links: PlayerLinks, actions: AppActions, onQueue: () -> Unit, onClose: () -> Unit) {
    val song = now.song
    val menu = { if (song != null) actions.songMenu(SongMenu(song, queueItems = false)) }
    PlayerSheet("full-player", onClose, header = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(AppIcons.ChevronDown, "Close the player", tag = "back", iconSize = 30.dp, onClick = onClose)
            val from = now.from
            val open = links.openContext.takeIf { !now.manual && now.context != null }
            Column(
                Modifier.weight(1f).padding(horizontal = 4.dp)
                    .pressable(onClickLabel = "Open", onClick = open?.let { { it(now.context!!) } }).padding(vertical = 4.dp).testTag("player:from"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (from != null) {
                    Text("Playing from", style = Type.small, color = Palette.fg3)
                    Text(from, style = Type.metaMedium, color = Palette.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconAction(AppIcons.More, "Song actions", tag = "player:menu", onClick = menu)
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val side = minOf(320.dp, if (wide) maxHeight - 32.dp else maxHeight * 0.44f, maxWidth - 48.dp).coerceAtLeast(96.dp)
            val cover: @Composable () -> Unit = { NowCover(now, side, Modifier.testTag("player:cover")) }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    cover()
                    Column(Modifier.weight(1f).padding(start = 32.dp).widthIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                        Controls(now, player, links, actions, onQueue, menu)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    cover()
                    Column(Modifier.widthIn(max = 480.dp).padding(top = 16.dp)) { Controls(now, player, links, actions, onQueue, menu) }
                }
            }
        }
    }
}

@Composable
private fun Controls(now: NowPlaying, player: PlayerControls, links: PlayerLinks, actions: AppActions, onQueue: () -> Unit, onMenu: () -> Unit) {
    val song = now.song
    val reports = song?.let { LocalReports.current[it.id] }.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(now.title.ifBlank { "Untitled" }, style = Type.heading.copy(fontSize = 22.sp()), color = Palette.fg, maxLines = 1,
                     modifier = Modifier.weight(1f, fill = false).basicMarquee(iterations = 1, initialDelayMillis = 1500).testTag("player:title"))
                if (song != null) ReportIcon(song, reports, size = 32.dp)
            }
            if (now.artist.isNotBlank()) {
                val open: (() -> Unit)? = when (links.artists.size) {
                    0 -> null
                    1 -> { { actions.openArtist(links.artists[0].key) } }
                    else -> onMenu // Several: the menu asks which.
                }
                Text(now.artist, style = Type.row, color = Palette.fg2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                     modifier = Modifier.pressable(onClickLabel = "Go to artist", onClick = open).padding(vertical = 4.dp).testTag("player:artist"))
            }
        }
        IconAction(AppIcons.AddCircle, "Add to playlist", tag = "player:add", enabled = song != null && LocalOnline.current, iconSize = 28.dp, modifier = Modifier.offset(x = 10.dp)) {
            song?.let { actions.addToPlaylist(listOf(it)) }
        }
    }
    Spacer(Modifier.height(12.dp))
    SeekBar(now, player)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val radio = now.context?.type == ContextType.RADIO
        IconAction(AppIcons.Shuffle, if (radio) "Shuffle, always on in Radio" else "Shuffle", tag = "player:shuffle", enabled = !radio, toggled = now.shuffle, onClick = player::toggleShuffle,
                   modifier = Modifier.offset(x = (-12).dp))
        IconAction(AppIcons.Previous, "Previous", tag = "player:previous", tint = Palette.fg, size = 56.dp, iconSize = 36.dp, onClick = player::previous)
        PlayButton(now.isPlaying, player::togglePlay, size = 64.dp, tag = "player:toggle")
        IconAction(AppIcons.Next, "Next", tag = "player:next", tint = Palette.fg, size = 56.dp, iconSize = 36.dp, enabled = now.hasNext, onClick = player::next)
        IconAction(
            if (now.repeatMode == Player.REPEAT_MODE_ONE) AppIcons.RepeatOne else AppIcons.Repeat,
            when (now.repeatMode) {
                Player.REPEAT_MODE_ALL -> "Repeat all"
                Player.REPEAT_MODE_ONE -> "Repeat one"
                else -> "Repeat"
            },
            tag = "player:repeat", toggled = now.repeatMode != Player.REPEAT_MODE_OFF, onClick = player::cycleRepeat, modifier = Modifier.offset(x = 12.dp),
        )
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DownloadStateAction(links.download, song != null, actions, { song?.let { actions.download(listOf(it)) } }, { song?.let { actions.cancelDownload(it.id) } })
        Spacer(Modifier.weight(1f))
        IconAction(AppIcons.Queue, "Queue", tag = "player:queue", onClick = onQueue, modifier = Modifier.offset(x = 12.dp))
    }
}

@Composable
private fun Int.sp() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

/** Whether this song is on the phone, and a tap to get it there. */
@Composable
private fun DownloadStateAction(state: DownloadState, known: Boolean, actions: AppActions, onDownload: () -> Unit, onCancel: () -> Unit) {
    when (state) {
        is DownloadState.Queued -> DownloadingRing(null, onCancel)
        is DownloadState.InProgress -> DownloadingRing(state.fraction, onCancel)
        is DownloadState.Done -> Row(Modifier.height(Dimens.touchTarget).testTag("player:download"), verticalAlignment = Alignment.CenterVertically) {
            DownloadMarkIcon(DownloadMark.Downloaded, size = 20.dp)
            Text("On this phone", style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(start = 8.dp))
        }
        else -> IconAction(AppIcons.DownloadCircleOutline, "Download", tag = "player:download", enabled = known && LocalOnline.current, onClick = onDownload, modifier = Modifier.offset(x = (-12).dp))
    }
}

/** Wider than its place by [by] on both sides: a slider keeps half its thumb free there, and its track should line up with the times. */
private fun Modifier.reachOut(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx() * 2
    val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
}

/** A 4dp track with the accent fill and a round thumb; the times under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(now: NowPlaying, player: PlayerControls) {
    val position by rememberPosition(player, now)
    var dragging by remember { mutableStateOf(false) }
    var value by remember { mutableFloatStateOf(0f) }
    // After letting go, the thumb stays where it was put until the player is there.
    var sought by remember(now.entryId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(sought) {
        if (sought != null) {
            delay(600)
            sought = null
        }
    }
    val duration = now.durationMs.coerceAtLeast(0)
    val at = if (dragging) (value * duration).toLong() else sought ?: position
    Slider(
        value = if (duration > 0) (at.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        onValueChange = { dragging = true; value = it },
        onValueChangeFinished = {
            if (duration > 0) {
                sought = (value * duration).toLong()
                player.seekTo(sought!!)
            }
            dragging = false
        },
        enabled = duration > 0,
        thumb = { Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(if (dragging) 18.dp else 12.dp).clip(CircleShape).background(if (duration > 0) Palette.accent else Palette.fg4)) } },
        track = { state ->
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.tonalHover)) {
                Box(Modifier.fillMaxWidth(state.value.coerceIn(0f, 1f)).fillMaxHeight().background(Palette.accent))
            }
        },
        modifier = Modifier.fillMaxWidth().reachOut(10.dp).heightIn(min = 40.dp).semantics { contentDescription = "Position" }.testTag("player:seek"),
    )
    Row(Modifier.fillMaxWidth()) {
        Text(formatDuration((at / 1000).toInt()), style = Type.small, color = Palette.fg3)
        Spacer(Modifier.weight(1f))
        Text(if (duration > 0) formatDuration((duration / 1000).toInt()) else if (now.buffering) "loading…" else "", style = Type.small, color = Palette.fg3, textAlign = TextAlign.End)
    }
}
