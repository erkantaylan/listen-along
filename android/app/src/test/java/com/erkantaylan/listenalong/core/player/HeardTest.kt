package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.player.QueueRules.Item
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** Turning shuffle on: the cases of the web's up-next.test.ts, and what only the phone's player does. Capitals are hand-added. */
class HeardTest {
    private val heard = Heard()
    private var list = ""
    private var order: List<String> = emptyList()
    private var on = ' '

    private fun items() = list.map { Item(it.toString(), it.isUpperCase()) }

    private fun tell(repeatAll: Boolean = false, sounding: Boolean = true) =
        heard.follow(items(), order.ifEmpty { list.map { it.toString() } }, Item("$on", on.isUpperCase()), repeatAll, sounding)

    private fun start(songs: String, at: Char) {
        list = songs
        order = emptyList()
        play(at)
    }

    private fun play(song: Char, repeatAll: Boolean = false, sounding: Boolean = true) {
        on = song
        tell(repeatAll, sounding)
    }

    /** Shuffle on: what lies behind (the current song last) and what is to come. */
    private fun shuffle(seed: Int = 1): Pair<String, String> {
        order = QueueRules.shuffled(heard.upTo("$on"), items(), "$on", Random(seed))
        val at = order.indexOf("$on")
        return order.take(at + 1).joinToString("") to order.drop(at + 1).joinToString("")
    }

    private fun String.sorted() = toList().sorted().joinToString("")

    @Test
    fun `what was heard stays behind, everything else comes after, started past or not`() {
        start("abcdef", 'c')
        play('d')
        val (behind, next) = shuffle()
        assertEquals("cd", behind)
        assertEquals("abef", next.sorted())
    }

    @Test
    fun `from song 300 of 320 the other 319 are to come, in more than one order`() {
        val items = (1..320).map { Item("$it", false) }
        heard.follow(items, items.map { it.id }, items[299], repeatAll = false, sounding = true)
        val orders = (1..5).map { QueueRules.shuffled(heard.upTo("300"), items, "300", Random(it)) }
        assertEquals("300", orders[0][0])
        assertEquals(320, orders[0].toSet().size)
        assertEquals(5, orders.toSet().size)
    }

    @Test
    fun `songs jumped over are still to come`() {
        start("abcdef", 'a')
        play('e')
        val (behind, next) = shuffle()
        assertEquals("ae", behind)
        assertEquals("bcdf", next.sorted())
    }

    @Test
    fun `songs skipped because they could not play are still to come`() {
        start("abcdef", 'a')
        play('b', sounding = false)
        play('c')
        val (behind, next) = shuffle()
        assertEquals("ac", behind)
        assertEquals("bdef", next.sorted())
    }

    @Test
    fun `the current song leads even before it sounds`() {
        list = "abc"
        play('b', sounding = false)
        assertEquals("b", shuffle().first)
    }

    @Test
    fun `another context starts afresh`() {
        start("abc", 'a')
        play('b')
        start("xyz", 'y')
        val (behind, next) = shuffle()
        assertEquals("y", behind)
        assertEquals("xz", next.sorted())
    }

    @Test
    fun `a song taken out stays out, heard or not`() {
        start("abcdef", 'a')
        play('b')
        play('c')
        list = "bcdf"
        tell()
        val (behind, next) = shuffle()
        assertEquals("bc", behind)
        assertEquals("df", next.sorted())
    }

    @Test
    fun `hand-added songs count for no context and wait right after the current one`() {
        start("abXYcd", 'b')
        play('X')
        val (behind, next) = shuffle()
        assertEquals("Previous goes to the context song heard last", "bX", behind)
        assertEquals('Y', next[0])
        assertEquals("acd", next.drop(1).sorted())
        list = "abYcd" // X was played and left
        play('Y')
        list = "abcd"
        play('c')
        assertEquals("bc", heard.upTo("c").joinToString(""))
    }

    @Test
    fun `heard in a shuffled order counts when shuffle is turned off and on again`() {
        start("abcdef", 'c')
        shuffle()
        val second = order[1][0]
        play(second)
        order = emptyList()
        val (behind, next) = shuffle()
        assertEquals("c$second", behind)
        assertEquals(4, next.length)
    }

    @Test
    fun `gone back to a heard song, it is the one that plays and the other stays behind it`() {
        start("abcdef", 'c')
        play('d')
        play('c')
        val (behind, next) = shuffle()
        assertEquals("dc", behind)
        assertEquals("abef", next.sorted())
    }

    @Test
    fun `repeat all begins a new round`() {
        start("abcd", 'c')
        play('d', repeatAll = true)
        play('a', repeatAll = true)
        play('b', repeatAll = true)
        val (behind, next) = shuffle()
        assertEquals("ab", behind)
        assertEquals("cd", next.sorted())
    }

    @Test
    fun `when everything was heard, going back leaves the others to come`() {
        start("ab", 'a')
        play('b')
        play('a')
        assertEquals("a" to "b", shuffle())
    }
}
