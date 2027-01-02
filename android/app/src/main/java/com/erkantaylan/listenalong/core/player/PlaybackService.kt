package com.erkantaylan.listenalong.core.player

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.erkantaylan.listenalong.core.ui.AppEntry
import com.erkantaylan.listenalong.R
import com.erkantaylan.listenalong.core.network.Connectivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * The one player. ExoPlayer inside a MediaLibraryService, so playback goes on
 * with the app in the background, Media3 provides the media notification,
 * lock-screen and Bluetooth/headset controls from the session, and Android
 * Auto can browse and play the library ([CarLibrary]).
 *
 * - Audio focus: handled by ExoPlayer (`handleAudioFocus = true`): another
 *   app's playback or a call pauses us, a short notification ducks us.
 * - Headphones unplugged / Bluetooth gone: `setHandleAudioBecomingNoisy`
 *   pauses.
 * - Sources: downloaded songs are MediaStore content:// URIs; everything else
 *   is `/api/library/:id/file`, fetched through the app's OkHttp client, whose
 *   interceptor adds `Authorization: Bearer <token>` for the configured
 *   server only. Range requests make seeking in a stream cheap.
 * - Controls: previous / next, never seek back / forward ([CarLibrary.onConnectAsync]).
 * - No connection: streamed entries are skipped, not waited on (see
 *   [skipStreamsIfOffline]); a stream that fails because the server cannot be
 *   reached tells [Connectivity], and the queue goes on with the downloads.
 *
 * The UI talks to this through a MediaController ([PlayerConnection]), never
 * directly.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var connectivity: Connectivity
    /** The item that was current before the last event, to take a hand-added song out once it was played. */
    private var lastItem: QueueRules.Item? = null
    /** The shuffled play order as item ids ([QueueRules.shuffled]); empty while shuffle is off. */
    private var shuffleOrder: List<String> = emptyList()
    private val heard = Heard()

    /** Songs that failed since one last played. */
    private var failedInARow = 0

    /** The item index before the last transition, to tell "previous" from "next". */
    private var lastIndex = C.INDEX_UNSET

    override fun onCreate() {
        super.onCreate()
        val deps = (application as PlayerHost).playerDependencies
        connectivity = deps.connectivity
        val dataSource = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(deps.streamHttp))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSource).setLoadErrorHandlingPolicy(OfflineAwareRetries(connectivity)),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            // One song that cannot be played (deleted file, a 404, the
            // connection dropped mid-stream) must not stop the whole queue.
            override fun onPlayerError(error: PlaybackException) {
                val index = player.currentMediaItemIndex
                val stream = !MediaItems.isLocal(player.currentMediaItem)
                val status = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                Log.w(TAG, "Playback error on item $index (${if (stream) "stream" else "file"}): ${error.errorCodeName}", error)
                if (stream && PlayQueue.meansUnreachable(error.errorCode, status)) {
                    connectivity.reportServerUnreachable()
                }
                // Every song fails (the account may no longer listen): stop asking. Radio's rounds never run out by themselves.
                if (++failedInARow >= MAX_FAILED_IN_A_ROW) {
                    failedInARow = 0
                    Log.w(TAG, "Stopped after $MAX_FAILED_IN_A_ROW songs that could not be played")
                    player.pause()
                    return
                }
                val target = nextIndex(player, index, forward = true, onlyLocal = !connectivity.online.value)
                if (target != C.INDEX_UNSET) {
                    player.seekTo(target, 0L)
                    player.prepare()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previous = lastIndex
                lastIndex = player.currentMediaItemIndex
                if (mediaItem == null || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
                skipStreamsIfOffline(player, cameFrom = previous)
            }

            override fun onEvents(changed: Player, what: Player.Events) {
                if (what.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)) {
                    tidyQueue(player, shuffleTurned = what.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    // The buffer ran out (or a stream is starting) with no connection: move on now
                    // rather than wait for the read to time out.
                    Player.STATE_BUFFERING -> skipStreamsIfOffline(player, cameFrom = C.INDEX_UNSET)
                    Player.STATE_READY -> {
                        failedInARow = 0
                        if (!MediaItems.isLocal(player.currentMediaItem)) connectivity.reportServerReachable()
                    }
                }
            }
        })

        // The connection went away: a stream that is still waiting for data
        // will not get it; go to the next downloaded song.
        connectivity.online.drop(1).onEach { online ->
            if (!online && player.playbackState != Player.STATE_READY) skipStreamsIfOffline(player, C.INDEX_UNSET)
        }.launchIn(scope)

        val openApp = PendingIntent.getActivity(
            this, 0,
            AppEntry.intent(this).putExtra(AppEntry.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val library = MediaLibrarySession.Builder(this, player, CarLibrary(deps.car, scope, packageName))
            .setSessionActivity(openApp)
            .build()
        session = library

        // The car's "On device" list follows downloads and deletions.
        deps.car.index.entries.drop(1).onEach {
            library.notifyChildrenChanged(CarNode.Songs(CarList.Device).id, it.size, null)
        }.launchIn(scope)

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_stat_music)
            }
        )
    }

    /**
     * Keeps the queue as [QueueRules] says, after any change by anyone: a
     * hand-added song that was played leaves, the ones that wait stand right
     * after the current song, and with shuffle on the play order is ours, not a
     * new dice roll. A change made here comes back as another event, which then
     * finds nothing to do.
     */
    private fun tidyQueue(player: ExoPlayer, shuffleTurned: Boolean) {
        val index = player.currentMediaItemIndex
        if (player.mediaItemCount == 0 || index !in 0 until player.mediaItemCount) {
            lastItem = null
            shuffleOrder = emptyList()
            return
        }
        var items = List(player.mediaItemCount) { i -> player.getMediaItemAt(i).let { QueueRules.Item(MediaItems.entryId(it), MediaItems.isManual(it)) } }
        val current = items[index]
        heard.follow(items, shuffleOrder.ifEmpty { items.map { it.id } }, current, player.repeatMode == Player.REPEAT_MODE_ALL, player.isPlaying)
        val before = lastItem
        lastItem = current
        if (before != null && before.manual && before.id != current.id) {
            val played = items.indexOfFirst { it.id == before.id }
            if (played >= 0) {
                player.removeMediaItem(played)
                items = items.filterIndexed { i, _ -> i != played }
            }
        }
        for (move in QueueRules.tidy(items, items.indexOf(current))) {
            player.moveMediaItem(move.from, move.to)
            items = items.toMutableList().apply { add(move.to, removeAt(move.from)) }
        }
        // Indices moved: "previous or next" is told from here on.
        lastIndex = player.currentMediaItemIndex

        if (!player.shuffleModeEnabled) {
            shuffleOrder = emptyList()
            return
        }
        // Turned on while a list plays: what was heard stays, the rest is shuffled. A list started shuffled begins with its song.
        val soFar = if (shuffleTurned && shuffleOrder.isEmpty()) heard.upTo(current.id) else shuffleOrder
        val order = QueueRules.shuffled(soFar, items, current.id)
        shuffleOrder = order
        val places = items.withIndex().associate { (i, item) -> item.id to i }
        val wanted = IntArray(order.size) { places.getValue(order[it]) }
        if (!wanted.contentEquals(playOrder(player))) {
            player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(wanted, /* randomSeed = */ 0L))
        }
    }

    /** The player's shuffled order, as indices. */
    private fun playOrder(player: Player): IntArray {
        val timeline = player.currentTimeline
        val out = ArrayList<Int>(timeline.windowCount)
        var i = timeline.getFirstWindowIndex(true)
        while (i != C.INDEX_UNSET && out.size < timeline.windowCount) {
            out += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
        }
        return out.toIntArray()
    }

    /**
     * When the server cannot be reached and the current entry streams, jump to
     * the nearest downloaded entry in the direction the user was going
     * (backwards after "previous"), or pause when there is none.
     */
    private fun skipStreamsIfOffline(player: Player, cameFrom: Int) {
        if (connectivity.online.value || player.mediaItemCount == 0) return
        if (MediaItems.isLocal(player.currentMediaItem)) return
        val index = player.currentMediaItemIndex
        val backwards = cameFrom != C.INDEX_UNSET && previousIndexOf(player, cameFrom) == index
        var target = nextIndex(player, index, forward = !backwards, onlyLocal = true)
        // "Previous" with nothing downloaded before: the next downloaded song instead.
        if (target == C.INDEX_UNSET && backwards) target = nextIndex(player, index, forward = true, onlyLocal = true)
        if (target != C.INDEX_UNSET) {
            Log.i(TAG, "Offline: skipping streamed item $index for downloaded item $target")
            player.seekTo(target, 0L)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        } else {
            Log.i(TAG, "Offline: no downloaded song to go to from item $index")
            player.pause()
        }
    }

    /** The next index in play order (shuffle and repeat included), optionally downloaded entries only. */
    private fun nextIndex(player: Player, from: Int, forward: Boolean, onlyLocal: Boolean): Int {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || from == C.INDEX_UNSET) return C.INDEX_UNSET
        val step: (Int) -> Int = { i ->
            if (forward) timeline.getNextWindowIndex(i, player.repeatModeForSkipping(), player.shuffleModeEnabled)
            else timeline.getPreviousWindowIndex(i, player.repeatModeForSkipping(), player.shuffleModeEnabled)
        }
        val found = PlayQueue.nextPlayable(from, player.mediaItemCount, step) { i ->
            !onlyLocal || MediaItems.isLocal(player.getMediaItemAt(i))
        }
        return if (found < 0) C.INDEX_UNSET else found
    }

    private fun previousIndexOf(player: Player, index: Int): Int {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || index >= timeline.windowCount) return C.INDEX_UNSET
        return timeline.getPreviousWindowIndex(index, player.repeatModeForSkipping(), player.shuffleModeEnabled)
    }

    /** As the player's own next / previous: repeat-one walks the list as if repeat were off. */
    private fun Player.repeatModeForSkipping(): Int =
        if (repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else repeatMode

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /** Swiped away from recents: keep playing if it is playing, otherwise go. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /**
     * ExoPlayer retries a failed load a few times with growing pauses, which is
     * right for a blip but means a minute of silence per song when there is no
     * connection at all. Offline, give up at once so the queue moves on.
     */
    private class OfflineAwareRetries(private val connectivity: Connectivity) : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if (!connectivity.online.value) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }

    private companion object {
        const val TAG = "PlaybackService"
        const val MAX_FAILED_IN_A_ROW = 20
    }
}
