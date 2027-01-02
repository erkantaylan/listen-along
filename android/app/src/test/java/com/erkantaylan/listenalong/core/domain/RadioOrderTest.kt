package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.testing.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web's radio-order.test.ts. */
class RadioOrderTest {
    private fun songs(n: Int) = List(n) { song("s$it") }
    private fun ids(list: List<Song>) = list.map { it.id }

    @Test
    fun `the next round never starts with the song that just ended`() {
        repeat(300) {
            val out = RadioOrder.nextRound(songs(3), "s1")
            assertNotEquals("s1", out[0].id)
            assertEquals(3, ids(out).toSet().size)
        }
        assertEquals(listOf("s0"), ids(RadioOrder.nextRound(songs(1), "s0")))
        assertTrue(RadioOrder.nextRound(emptyList(), null).isEmpty())
    }

    @Test
    fun `a reshuffle keeps the playing song on top`() {
        val out = RadioOrder.reshuffledAround(songs(20), "s7")
        assertEquals("s7", out[0].id)
        assertEquals(20, ids(out).toSet().size)
        assertEquals(5, ids(RadioOrder.reshuffledAround(songs(5), null)).toSet().size)
    }

    private val a = song("a")
    private val b = song("b")
    private val c = song("c")

    @Test
    fun `what stays keeps its order, what left goes, the one playing stays`() {
        assertEquals(listOf("a", "b"), ids(RadioOrder.reconcile(listOf(c, a, b), listOf(a, b))))
        assertEquals(listOf("a", "b", "c"), ids(RadioOrder.reconcile(listOf(a, b, c), listOf(a, c), "b")))
        assertEquals(listOf("s1"), ids(RadioOrder.reconcile(songs(3), emptyList(), "s1")))
        assertTrue(RadioOrder.reconcile(songs(3), emptyList()).isEmpty())
    }

    @Test
    fun `new songs land after the current one`() {
        val order = listOf(a, b, c)
        repeat(100) {
            val out = ids(RadioOrder.reconcile(order, order + song("new"), "b"))
            assertTrue(out.indexOf("new") > 1)
            assertEquals(listOf("a", "b", "c"), out - "new")
        }
        val places = (1..200).map { ids(RadioOrder.reconcile(listOf(a, b), listOf(a, b, song("new")))).indexOf("new") }.toSet()
        assertEquals(setOf(0, 1, 2), places)
    }

    @Test
    fun `it takes the fresh title`() =
        assertEquals("new", RadioOrder.reconcile(listOf(song("a", "old")), listOf(song("a", "new")))[0].title)
}
