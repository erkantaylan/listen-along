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
 * - Shuffle is an order, not a dice roll: what was heard ([Heard]) stays behind
 *   the current song, everything else is shuffled once after it, and that order
 *   is what the queue shows.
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

    /** A new queue from [start]: the hand-added songs that wait are kept, right after its first song. */
    fun <T> keepWaiting(context: List<T>, start: Int, waiting: List<T>): List<T> =
        if (waiting.isEmpty() || context.isEmpty()) context else context.take(start + 1) + waiting + context.drop(start + 1)
}

/**
 * The context's songs that were really heard since it was started, in the
 * order they were: what stays behind when shuffle is turned on. Songs the
 * listener started past, jumped over or that could not be played are not in
 * it, so they are still to come. Goes by the items' own ids: a new context has
 * new ones, which empties it, and a song taken out of the queue leaves it.
 */
class Heard {
    private val ids = LinkedHashSet<String>()
    /** The context song that played last; a hand-added one does not move it. */
    private var at: String? = null

    /** The list is [items] now and [current] is on, sounding or not. [order]: the items' ids as they play. */
    fun follow(items: List<QueueRules.Item>, order: List<String>, current: QueueRules.Item, repeatAll: Boolean, sounding: Boolean) {
        val context = items.filter { !it.manual }.mapTo(HashSet()) { it.id }
        ids.retainAll(context)
        if (current.manual) return
        if (current.id != at) {
            val from = order.indexOf(at)
            val to = order.indexOf(current.id)
            // Back to the top by repeat all (one step back is Previous): a new round, nothing of it was heard yet.
            val again = repeatAll && from >= 0 && to < from - 1
            if (again || (current.id in ids && ids.size == context.size)) ids.clear()
            at = current.id
        }
        if (sounding) {
            ids.remove(current.id)
            ids.add(current.id)
        }
    }

    /** The start of a shuffled order: what was heard, then [current]. */
    fun upTo(current: String): List<String> = ids.filter { it != current } + current
}
