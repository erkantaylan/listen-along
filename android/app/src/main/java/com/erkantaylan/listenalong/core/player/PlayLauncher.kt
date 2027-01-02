package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.data.ServerConfig
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.erkantaylan.listenalong.core.network.ListenAlongApi
import com.erkantaylan.listenalong.core.network.NetworkMonitor
import com.erkantaylan.listenalong.core.storage.LocalSong
import kotlinx.coroutines.flow.StateFlow

/** What happened when a list was asked to play. */
sealed interface PlayOutcome {
    /** Playing; [skipped] songs were left out (offline, not on the phone). */
    data class Started(val count: Int, val skipped: Int) : PlayOutcome

    /** Nothing in the list can play: offline and none downloaded, or signed out. */
    data class Nothing(val offline: Boolean) : PlayOutcome
}

/**
 * "Play these songs from that one": builds the queue with the app's rules
 * ([PlayQueue.build]: downloaded songs from the file, the rest streamed,
 * offline only the downloaded ones) and hands it to the player.
 */
class PlayLauncher(
    private val player: PlayerConnection,
    private val config: StateFlow<ServerConfig>,
    private val network: NetworkMonitor,
    private val api: () -> ListenAlongApi,
    private val readableDownloads: () -> Map<String, LocalSong>,
    private val scope: CoroutineScope,
) {
    private var restJob: Job? = null

    private fun build(songs: List<Song>, index: Int): BuiltQueue {
        val client = api()
        return PlayQueue.build(
            songs = songs,
            startIndex = index,
            downloaded = readableDownloads(),
            streamUrl = if (config.value.signedIn) { id -> client.fileUrl(id).toString() } else null,
            online = network.online.value,
        )
    }

    /**
     * [rest]: the whole list, when [songs] are only its first ones (the library
     * loads a page at a time). Playback starts at once from what is there and
     * the others follow when they have arrived, unless something else plays by then.
     */
    fun play(songs: List<Song>, index: Int, context: PlayContext, shuffle: Boolean, rest: (suspend () -> List<Song>)? = null): PlayOutcome {
        val queue = build(songs, index)
        if (queue.entries.isEmpty()) return PlayOutcome.Nothing(offline = !network.online.value)
        player.play(queue, context, shuffle)
        restJob?.cancel()
        if (rest != null) {
            restJob = scope.launch {
                val all = try {
                    rest()
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    return@launch // What was loaded plays; the rest could not be listed.
                }
                player.append(build(all, 0).entries, context)
            }
        }
        return PlayOutcome.Started(queue.entries.size, queue.skipped)
    }

    /**
     * "Play next" / "Add to queue". Returns how to take them out again, or null
     * when none of them can play (offline and not on the phone, signed out).
     */
    fun enqueue(songs: List<Song>, next: Boolean, context: PlayContext = QUEUED): (() -> Unit)? {
        val entries = build(songs, 0).entries
        return if (entries.isEmpty()) null else player.enqueue(entries, context, next)
    }

    /** Radio's next round, after the songs it has. */
    fun append(songs: List<Song>, context: PlayContext) = player.append(build(songs, 0).entries, context, without = false)

    fun replaceUpcoming(songs: List<Song>, context: PlayContext) = player.replaceUpcoming(build(songs, 0).entries, context)

    private companion object {
        /** A hand-added song belongs to no list (it may come from a private playlist). */
        val QUEUED = PlayContext(ContextType.SEARCH, "", "Queue")
    }
}
