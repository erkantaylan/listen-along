package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.player.QueueRules.Item
import com.erkantaylan.listenalong.core.player.QueueRules.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Items are written as a string: lower case from the context, upper case added by hand. */
class QueueRulesTest {
    private fun items(s: String) = s.map { Item("$it", it.isUpperCase()) }

    /** What the player's list looks like after the moves. */
    private fun tidied(s: String, current: Char): String {
        val list = s.toMutableList()
        QueueRules.tidy(items(s), s.indexOf(current)).forEach { (from, to) -> list.add(to, list.removeAt(from)) }
        return list.joinToString("")
    }

    @Test
    fun `waiting songs that are in place are left alone`() {
        assertTrue(QueueRules.tidy(items("abXYcd"), 1).isEmpty())
        assertTrue(QueueRules.tidy(items("abcd"), 2).isEmpty())
        assertTrue(QueueRules.tidy(emptyList(), 0).isEmpty())
        assertEquals(listOf(Move(2, 1)), QueueRules.tidy(items("abX"), 0))
    }

    @Test
    fun `they follow the listener to another song of the context`() {
        assertEquals("abcdXYe", tidied("abXYcde", 'd'))
        assertEquals("aXYbcde", tidied("abXYcde", 'a'))
    }

    @Test
    fun `jumping to a later one keeps the earlier ones waiting behind it`() {
        assertEquals("abZXYc", tidied("abXYZc", 'Z'))
        assertEquals("abYXZc", tidied("abXYZc", 'Y'))
        assertEquals("abXYZc", tidied("abXYZc", 'X'))
    }

    @Test
    fun `shuffle keeps what was played and shuffles the rest once`() {
        val list = items("abcdefgh")
        val played = QueueRules.playedSoFar(list, 2)
        assertEquals(listOf("a", "b", "c"), played)
        val order = QueueRules.shuffled(played, list, "c", Random(1))
        assertEquals(listOf("a", "b", "c"), order.take(3))
        assertEquals("abcdefgh".toSet(), order.joinToString("").toSet())
        assertEquals("the same order until something changes", order, QueueRules.shuffled(order, list, order[4], Random(2)))
    }

    @Test
    fun `a new context starts with the song asked for`() {
        val order = QueueRules.shuffled(listOf("x", "y", "z"), items("abcdef"), "d", Random(3))
        assertEquals("d", order[0])
        assertEquals("abcdef".toSet(), order.joinToString("").toSet())
    }

    @Test
    fun `waiting songs play next in a shuffled order too, in the order they were added`() {
        val order = QueueRules.shuffled(listOf("c", "a", "e", "b", "d"), items("abXYcde"), "a", Random(4))
        assertEquals(listOf("c", "a", "X", "Y", "e", "b", "d"), order)
        // Jumped to one of the context: they come along.
        assertEquals(listOf("c", "a", "e", "X", "Y", "b", "d"), QueueRules.shuffled(order, items("abXYcde"), "e", Random(4)))
        // One is playing: it holds the place, the other waits behind it.
        assertEquals(listOf("c", "a", "X", "Y", "e", "b", "d"), QueueRules.shuffled(order, items("abXYcde"), "X", Random(4)))
    }

    @Test
    fun `songs appended later land after the current one`() {
        repeat(50) { seed ->
            val order = QueueRules.shuffled(listOf("b", "a", "c"), items("abcdefg"), "a", Random(seed))
            assertEquals(listOf("b", "a"), order.take(2))
            assertEquals(7, order.toSet().size)
        }
        val seen = (0 until 200).map { QueueRules.shuffled(listOf("a", "b"), items("abz"), "a", Random(it)).indexOf("z") }.toSet()
        assertEquals("anywhere after it", setOf(1, 2), seen)
    }

    @Test
    fun `another queue keeps the waiting songs right after its first song`() {
        assertEquals("abXYc".toList(), QueueRules.keepWaiting("abc".toList(), 1, "XY".toList()))
        assertEquals("abc".toList(), QueueRules.keepWaiting("abc".toList(), 0, emptyList()))
    }
}
