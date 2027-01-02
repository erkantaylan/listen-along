package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Song
import kotlin.random.Random

/**
 * The order of Radio's songs: a port of the web's radio-order.ts, same rules,
 * same tests. The order is this phone's own; the server stays out of it.
 */
object RadioOrder {
    /** The next round when the list ran out: a new shuffle that does not start with the song that just ended. */
    fun nextRound(songs: List<Song>, lastId: String?, random: Random = Random): List<Song> {
        val out = songs.shuffled(random).toMutableList()
        if (out.size > 1 && out[0].id == lastId) {
            val j = 1 + random.nextInt(out.size - 1)
            out[0] = out[j].also { out[j] = out[0] }
        }
        return out
    }

    /** "Reshuffle" while a song of the list plays: it stays on top, the rest moves. */
    fun reshuffledAround(songs: List<Song>, currentId: String?, random: Random = Random): List<Song> {
        val current = songs.firstOrNull { it.id == currentId }
        val rest = songs.filter { it !== current }.shuffled(random)
        return if (current != null) listOf(current) + rest else rest
    }

    /**
     * [order] in line with what the station holds now ([fresh]): songs that
     * left go away (the one playing stays until the player moves on), new ones
     * land at a random place after the current one, nothing else moves.
     */
    fun reconcile(order: List<Song>, fresh: List<Song>, currentId: String? = null, random: Random = Random): List<Song> {
        val byId = fresh.associateBy { it.id }
        val kept = order.mapNotNull { byId[it.id] ?: it.takeIf { s -> s.id == currentId } }.toMutableList()
        val known = order.mapTo(HashSet()) { it.id }
        val firstFree = kept.indexOfFirst { it.id == currentId } + 1
        for (song in fresh) if (song.id !in known) kept.add(firstFree + random.nextInt(kept.size - firstFree + 1), song)
        return kept
    }
}
