package com.erkantaylan.listenalong.core.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the mini player, the full player and the "playing" rows show. */
data class NowPlaying(
    val songId: String? = null,
    /** The queue entry (the same song may be there twice). */
    val entryId: String? = null,
    val title: String = "",
    val artist: String = "",
    val youtubeId: String? = null,
    /** The list it was played from; for a song added by hand, the list the queue goes on with. */
    val context: PlayContext? = null,
    /** Added by hand: the player then says "Queue", and it counts for no context. */
    val manual: Boolean = false,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Playing from the downloaded file rather than streaming. */
    val local: Boolean = false,
    /** Cover art embedded in the file, once the player has read it. */
    val artwork: ByteArray? = null,
) {
    val isEmpty: Boolean get() = songId == null
    /** "Playing from ...". */
    val from: String? get() = if (manual) "Queue" else context?.name?.takeIf { it.isNotBlank() }
    val song: Song? get() = songId?.let { Song(id = it, title = title, artist = artist, youtubeId = youtubeId, durationRaw = (durationMs / 1000.0).takeIf { d -> d > 0 }) }
}

/** One song that is to come. */
data class QueueItem(
    val entryId: String,
    val song: Song,
    val manual: Boolean,
    /** On the phone: plays with no connection. */
    val local: Boolean,
)

/** What plays next, in the order it will play: the songs added by hand, then the rest of the context. */
data class UpNext(
    val manual: List<QueueItem> = emptyList(),
    /** At most [PlayerConnection.SHOWN] of them; [more] says how many follow. */
    val context: List<QueueItem> = emptyList(),
    val more: Int = 0,
)

/** The player as the screens see it: what is playing, the queue, and the controls. */
interface PlayerControls {
    val state: StateFlow<NowPlaying>
    val upNext: StateFlow<UpNext>
    fun togglePlay()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun toggleShuffle()
    fun cycleRepeat()
    /** Plays an entry of the queue now. */
    fun jumpTo(entryId: String)
    fun removeEntries(entryIds: Collection<String>)
    /** Moves a hand-added song to [place] (0-based) among them. */
    fun moveManual(entryId: String, place: Int)
    /** Takes out every hand-added song that waits; returns how to put them back. */
    fun clearManual(): () -> Unit
    /** Current position; polled by the screens while they show a seek bar. */
    fun positionMs(): Long
}

/**
 * The app's handle on [PlaybackService]: a MediaController, plus the state
 * the screens draw from. One per process (it lives in AppContainer), connected
 * on first use. Commands sent before the controller is ready are run as soon
 * as it is.
 *
 * The queue is the Media3 playlist itself: the controller's timeline carries
 * the shuffled order, so walking it gives what will really play. The service
 * keeps it in order ([QueueRules]); here songs are only put in, moved and taken
 * out.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerConnection(
    private val context: Context,
    /** The saved cover of a downloaded song (see MediaItems.forEntry). */
    private val coverUri: (String) -> android.net.Uri? = { null },
) : PlayerControls {

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var queueJob: Job? = null

    /** Radio is its own shuffle: the setting is put aside while it plays, and comes back with the next list. */
    private var shuffleBeforeRadio: Boolean? = null

    private val _state = MutableStateFlow(NowPlaying())
    override val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val _upNext = MutableStateFlow(UpNext())
    override val upNext: StateFlow<UpNext> = _upNext.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** One message per song that failed to play (the service skips it). */
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                                   Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_POSITION_DISCONTINUITY)) {
                // A change made here shows first with a guessed order, then with the service's: wait for that one.
                queueJob?.cancel()
                queueJob = scope.launch {
                    delay(QUEUE_SETTLE_MS)
                    publishQueue()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val title = controller?.mediaMetadata?.title?.toString().orEmpty().ifBlank { "this song" }
            _errors.tryEmit("Could not play $title: ${describe(error)}")
        }
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull()
            if (c == null) {
                future = null
                return@addListener
            }
            controller = c
            c.addListener(listener)
            publish(c)
            publishQueue()
            val queued = pending.toList()
            pending.clear()
            queued.forEach { it(c) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else {
            pending += block
            connect()
        }
    }

    private fun MediaController.indexOf(entryId: String): Int =
        (0 until mediaItemCount).firstOrNull { MediaItems.entryId(getMediaItemAt(it)) == entryId } ?: C.INDEX_UNSET

    /** How many hand-added songs wait right after the current one. */
    private fun MediaController.waiting(): Int {
        var n = 0
        while (currentMediaItemIndex + 1 + n < mediaItemCount && MediaItems.isManual(getMediaItemAt(currentMediaItemIndex + 1 + n))) n++
        return n
    }

    /**
     * Replaces the queue's context with [queue] and starts playing at its
     * start index; the songs added by hand stay (the service puts them after
     * the first song). [shuffle] (the "Shuffle" button) turns shuffle on and
     * starts at a random song; otherwise the setting is left as it is.
     */
    fun play(queue: BuiltQueue, from: PlayContext, shuffle: Boolean = false) {
        if (queue.entries.isEmpty()) return
        val items = queue.entries.map { MediaItems.forEntry(it, from, coverUri) }
        val start = if (shuffle) items.indices.random() else queue.startIndex
        withController { c ->
            if (from.type == ContextType.RADIO) {
                if (shuffleBeforeRadio == null) shuffleBeforeRadio = c.shuffleModeEnabled
                c.shuffleModeEnabled = false
            } else {
                val before = shuffleBeforeRadio
                shuffleBeforeRadio = null
                if (shuffle) c.shuffleModeEnabled = true else if (before != null) c.shuffleModeEnabled = before
            }
            c.setMediaItems(items, start, 0L)
            c.prepare()
            c.play()
        }
    }

    /**
     * More songs of the context that plays ([from]), after the ones it has:
     * the rest of a long library list, Radio's next round. Nothing happens
     * when something else was started meanwhile.
     */
    fun append(entries: List<QueueEntry>, from: PlayContext, without: Boolean = true) {
        if (entries.isEmpty()) return
        withController { c ->
            if (contextOf(c)?.key != from.key) return@withController
            val have = if (without) (0 until c.mediaItemCount).filter { !MediaItems.isManual(c.getMediaItemAt(it)) }.mapTo(HashSet()) { c.getMediaItemAt(it).mediaId } else emptySet()
            c.addMediaItems(entries.filter { it.song.id !in have }.map { MediaItems.forEntry(it, from, coverUri) })
        }
    }

    /** Everything of the context after the current song, replaced by [entries] (Radio reshuffled or reloaded). */
    fun replaceUpcoming(entries: List<QueueEntry>, from: PlayContext) = withController { c ->
        if (contextOf(c)?.key != from.key) return@withController
        val first = c.currentMediaItemIndex + 1 + c.waiting()
        if (first < c.mediaItemCount) c.removeMediaItems(first, c.mediaItemCount)
        c.addMediaItems(entries.map { MediaItems.forEntry(it, from, coverUri) })
    }

    /**
     * Songs added by hand: [next] puts them first ("Play next"), else last.
     * With nothing in the player they start playing. Returns how to take them
     * out again.
     */
    fun enqueue(entries: List<QueueEntry>, from: PlayContext, next: Boolean): () -> Unit {
        val items = entries.map { MediaItems.forEntry(it, from, coverUri, manual = true) }
        withController { c ->
            if (c.mediaItemCount == 0) {
                c.setMediaItems(items)
                c.prepare()
                c.play()
            } else {
                c.addMediaItems(c.currentMediaItemIndex + 1 + if (next) 0 else c.waiting(), items)
            }
        }
        val ids = items.map(MediaItems::entryId)
        return { removeEntries(ids) }
    }

    override fun jumpTo(entryId: String) = withController { c ->
        val i = c.indexOf(entryId)
        if (i == C.INDEX_UNSET) return@withController
        c.seekTo(i, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    override fun removeEntries(entryIds: Collection<String>) = withController { c ->
        for (id in entryIds) c.indexOf(id).takeIf { it != C.INDEX_UNSET && it != c.currentMediaItemIndex }?.let(c::removeMediaItem)
    }

    override fun moveManual(entryId: String, place: Int) = withController { c ->
        val from = c.indexOf(entryId)
        val to = c.currentMediaItemIndex + 1 + place.coerceIn(0, (c.waiting() - 1).coerceAtLeast(0))
        if (from != C.INDEX_UNSET && from != to) c.moveMediaItem(from, to)
    }

    override fun clearManual(): () -> Unit {
        val gone = ArrayList<MediaItem>()
        withController { c ->
            val first = c.currentMediaItemIndex + 1
            val n = c.waiting()
            repeat(n) { gone += c.getMediaItemAt(first + it) }
            if (n > 0) c.removeMediaItems(first, first + n)
        }
        return { withController { c -> if (c.mediaItemCount > 0) c.addMediaItems(c.currentMediaItemIndex + 1, gone) } }
    }

    override fun togglePlay() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) {
                // Something was queued after the end: go on with it.
                if (c.hasNextMediaItem()) c.seekToNextMediaItem() else c.seekTo(c.currentMediaItemIndex, 0)
            }
            c.play()
        }
    }

    override fun next() = withController { it.seekToNext() }

    /** Back to the start of the song, or to the previous one in its first seconds. */
    override fun previous() = withController { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    override fun toggleShuffle() = withController {
        if (contextOf(it)?.type != ContextType.RADIO) {
            // The listener's choice now, not what was set before Radio (a list may have been started from the car since).
            shuffleBeforeRadio = null
            it.shuffleModeEnabled = !it.shuffleModeEnabled
        }
    }

    /** Off → all → one → off, like the web's repeat button. */
    override fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Current position; polled by the screens while they show a seek bar. */
    override fun positionMs(): Long = controller?.currentPosition ?: 0L

    /** The context of the queue: the current song's, or, while a hand-added one plays, the list it goes on with. */
    private fun contextOf(player: Player): PlayContext? {
        val item = player.currentMediaItem ?: return null
        if (!MediaItems.isManual(item)) return MediaItems.contextOf(item)
        val at = player.currentMediaItemIndex
        val near = ((at + 1) until player.mediaItemCount).asSequence() + (at - 1 downTo 0).asSequence()
        return near.map(player::getMediaItemAt).firstOrNull { !MediaItems.isManual(it) }?.let(MediaItems::contextOf)
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        if (item == null) {
            _state.value = NowPlaying(shuffle = player.shuffleModeEnabled, repeatMode = player.repeatMode)
            return
        }
        val meta = player.mediaMetadata
        val extras = item.mediaMetadata.extras
        _state.value = NowPlaying(
            songId = item.mediaId,
            entryId = MediaItems.entryId(item),
            title = (item.mediaMetadata.title ?: meta.title)?.toString().orEmpty(),
            // The server's placeholder artist means "none" (as MediaItems and the lists treat it).
            artist = (item.mediaMetadata.artist ?: meta.artist)?.toString().orEmpty().takeIf { it != "Unknown" }.orEmpty(),
            youtubeId = extras?.getString(MediaItems.EXTRA_YOUTUBE_ID),
            context = contextOf(player),
            manual = MediaItems.isManual(item),
            isPlaying = player.isPlaying,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            durationMs = player.duration.takeIf { it > 0 } ?: extras?.getInt(MediaItems.EXTRA_DURATION)?.times(1000L) ?: 0L,
            hasNext = player.hasNextMediaItem(),
            hasPrevious = player.hasPreviousMediaItem(),
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            local = extras?.getBoolean(MediaItems.EXTRA_LOCAL) ?: false,
            artwork = meta.artworkData,
        )
    }

    /** Walks the play order from the current song: what comes next, shuffle included. */
    private fun publishQueue() {
        val player = controller ?: return
        val timeline = player.currentTimeline
        if (timeline.isEmpty) {
            _upNext.value = UpNext()
            return
        }
        val manual = ArrayList<QueueItem>()
        val context = ArrayList<QueueItem>()
        var more = 0
        var i = player.currentMediaItemIndex
        while (true) {
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == C.INDEX_UNSET) break
            if (context.size >= SHOWN) {
                more++
                continue
            }
            val item = queueItem(player.getMediaItemAt(i))
            if (item.manual) manual += item else context += item
        }
        _upNext.value = UpNext(manual, context, more)
    }

    private fun queueItem(item: MediaItem): QueueItem {
        val extras = item.mediaMetadata.extras
        return QueueItem(
            entryId = MediaItems.entryId(item),
            song = Song(
                id = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                youtubeId = extras?.getString(MediaItems.EXTRA_YOUTUBE_ID),
                durationRaw = extras?.getInt(MediaItems.EXTRA_DURATION)?.takeIf { it > 0 }?.toDouble(),
            ),
            manual = MediaItems.isManual(item),
            local = extras?.getBoolean(MediaItems.EXTRA_LOCAL) ?: false,
        )
    }

    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "no connection"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            val code = (error.cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
            when (code) {
                401 -> "the server refused the session (401)"
                403 -> "the server refused it"
                404 -> "not on the server any more"
                null -> "server error"
                else -> "server error $code"
            }
        }
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "the downloaded file is gone"
        else -> error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')
    }

    companion object {
        /** How many songs of the context the queue lists. */
        const val SHOWN = 200
        private const val QUEUE_SETTLE_MS = 60L
    }
}
