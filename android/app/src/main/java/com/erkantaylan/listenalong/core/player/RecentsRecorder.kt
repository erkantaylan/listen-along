package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.data.RecentsStore
import com.erkantaylan.listenalong.core.model.ContextType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Writes down what is listened to (core/data/RecentsStore): a song that has
 * sounded for ten seconds counts, and so does the playlist, artist, album or
 * Radio it came from. A song added by hand, or found by a search, counts for
 * itself only.
 */
class RecentsRecorder(state: StateFlow<NowPlaying>, recents: RecentsStore, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private var entry: String? = null
    private var heard = 0L
    private var done = false

    init {
        scope.launch {
            state.map { Triple(it.entryId, it.isPlaying, it) }.distinctUntilChanged { a, b -> a.first == b.first && a.second == b.second }
                .collectLatest { (id, playing, song) ->
                    if (id != entry) {
                        entry = id
                        heard = 0
                        done = false
                    }
                    if (id == null || !playing || done) return@collectLatest
                    val since = now()
                    try {
                        delay((COUNTS_AFTER_MS - heard).coerceAtLeast(0))
                        done = true
                        val context = song.context?.takeIf { !song.manual && it.type != ContextType.SEARCH }
                        song.songId?.let { recents.played(context, it) }
                    } finally {
                        heard += now() - since
                    }
                }
        }
    }

    companion object {
        const val COUNTS_AFTER_MS = 10_000L
    }
}
