package com.erkantaylan.listenalong.core.player

import kotlin.random.Random

/**
 * The order of the play queue (DESIGN.md 5.11), pure: [PlaybackService] applies
 * it to the player after every change, whoever made it (the app, the
 * notification, the car).
 *
 * The player's list holds the context's songs (the playlist, the artist, ...)
 * and the songs added by hand, each with an id of its own (the same song may be
 * there twice). Two rules keep it right:
 *
 * - Hand-added songs that wait stand right after the current one, in the order
 *   they were put in, wherever the listener jumps; one that was played is taken
 *   out. So they always play next, and the context goes on after them.
 * - Shuffle is an order, not a dice roll: what is left after the current song is
 *   shuffled once, and that order is what the queue shows.
 */
object QueueRules {
    data class Item(val id: String, val manual: Boolean)

    /** As `Player.moveMediaItem(from, to)`: [to] is the place in the list without the moved item. */
    data class Move(val from: Int, val to: Int)

    /** The moves that put the waiting hand-added songs right after [current]; none when they are. */
    fun tidy(items: List<Item>, current: Int): List<Move> {
        if (current !in items.indices) return emptyList()
        val now = items[current]
        val list = items.toMutableList()
        val moves = ArrayList<Move>()
        items.filter { it.manual && it.id != now.id }.forEachIndexed { i, waiting ->
            val from = list.indexOfFirst { it.id == waiting.id }
            val without = list.toMutableList().apply { removeAt(from) }
            val to = without.indexOfFirst { it.id == now.id } + 1 + i
            if (from != to) {
                moves += Move(from, to)
                without.add(to, waiting)
                list.clear()
                list += without
            }
        }
        return moves
    }

    /**
     * The shuffled play order, as item ids. [previous] is the order so far: what
     * was played keeps its place, what was to come keeps its order, and songs
     * that are new in the list (another context, a longer one) land at random
     * places after the current song. Hand-added songs come right after it.
     */
    fun shuffled(previous: List<String>, items: List<Item>, current: String, random: Random = Random): List<String> {
        val known = items.associateBy { it.id }
        if (current !in known) return items.map { it.id }
        val waiting = items.filter { it.manual && it.id != current }.map { it.id }
        val skip = waiting.toHashSet()
        val kept = previous.filter { it in known && it !in skip }.let { if (current in it) it else listOf(current) + it }
        val at = kept.indexOf(current)
        val head = kept.subList(0, at + 1)
        val tail = kept.subList(at + 1, kept.size).toMutableList()
        val seen = kept.toHashSet()
        val fresh = items.filter { !it.manual && it.id !in seen }.map { it.id }.shuffled(random)
        if (tail.isEmpty()) tail += fresh else fresh.forEach { tail.add(random.nextInt(tail.size + 1), it) }
        return head + waiting + tail
    }

    /** Turning shuffle on: what was played stays in list order, the rest is then shuffled by [shuffled]. */
    fun playedSoFar(items: List<Item>, current: Int): List<String> =
        items.take(current + 1).filter { !it.manual || it == items.getOrNull(current) }.map { it.id }

    /** A new queue from [start]: the hand-added songs that wait are kept, right after its first song. */
    fun <T> keepWaiting(context: List<T>, start: Int, waiting: List<T>): List<T> =
        if (waiting.isEmpty() || context.isEmpty()) context else context.take(start + 1) + waiting + context.drop(start + 1)
}
