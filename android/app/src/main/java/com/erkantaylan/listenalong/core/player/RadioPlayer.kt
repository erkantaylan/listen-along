package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.data.StationRepository
import com.erkantaylan.listenalong.core.domain.RadioOrder
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest

/**
 * Radio while it plays (DESIGN.md 9.3): its order belongs to the app, not to
 * the page, so the page shows what is really coming when it is opened again,
 * and the next round follows when the last song starts, page or no page.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RadioPlayer(
    private val player: PlayerControls,
    private val launcher: PlayLauncher,
    private val stations: StationRepository,
    scope: CoroutineScope,
) {
    private val _order = MutableStateFlow<List<Song>>(emptyList())
    /** The round Radio is on; empty until it was played. */
    val order: StateFlow<List<Song>> = _order.asStateFlow()

    val isSource: Boolean get() = player.state.value.context?.type == ContextType.RADIO

    init {
        combine(player.state, player.upNext) { now, next ->
            val last = now.context?.type == ContextType.RADIO && !now.manual && !now.isEmpty && next.context.isEmpty()
            if (last) now.entryId to now.songId else null
        }.distinctUntilChanged().mapLatest { last ->
            // What follows is told a moment after what plays: look again before believing there is nothing.
            delay(SETTLE_MS)
            if (last != null && isSource && player.upNext.value.context.isEmpty()) nextRound(last.second)
        }.launchIn(scope)
    }

    fun start(order: List<Song>, index: Int): PlayOutcome {
        _order.value = order
        return launcher.play(order, index, PlayContext.Radio, shuffle = false)
    }

    /** Another order: the song on air stays and the rest moves. Only tells the order when Radio is not playing. */
    fun reshuffle(songs: List<Song>): List<Song> {
        if (!isSource) return RadioOrder.reshuffledAround(songs, null)
        val playing = player.state.value.let { if (it.manual) null else it.songId }
        return change(RadioOrder.reshuffledAround(songs, playing), playing)
    }

    /** The library changed: what left goes, what is new lands later in this round. */
    fun follow(fresh: List<Song>) {
        if (!isSource || _order.value.isEmpty()) return
        val playing = player.state.value.let { if (it.manual) null else it.songId }
        val next = RadioOrder.reconcile(_order.value, fresh, playing)
        if (next.map { it.id } != _order.value.map { it.id }) change(next, playing)
    }

    private fun change(order: List<Song>, playing: String?): List<Song> {
        _order.value = order
        launcher.replaceUpcoming(order.drop(order.indexOfFirst { it.id == playing } + 1), PlayContext.Radio)
        return order
    }

    private fun nextRound(lastId: String?) {
        val round = RadioOrder.nextRound(stations.songs.value.value.orEmpty().ifEmpty { _order.value }, lastId)
        if (round.isEmpty()) return
        _order.value = round
        launcher.append(round, PlayContext.Radio)
    }

    private companion object {
        const val SETTLE_MS = 400L
    }
}
