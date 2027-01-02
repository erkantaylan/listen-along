package com.erkantaylan.listenalong.core.player

import com.erkantaylan.listenalong.core.data.RecentsStore
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.storage.MemoryTextStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What counts as listened to: ten seconds of sound, and the list it came from. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecentsRecorderTest {
    private val store = MemoryTextStore()
    private val recents = RecentsStore({ "k" }, { store })
    private val state = MutableStateFlow(NowPlaying())
    private val road = PlayContext.playlist("p1", "Road")

    private fun TestScope.record() = RecentsRecorder(state, recents, backgroundScope, now = { currentTime })

    private fun play(id: String, context: PlayContext? = road, manual: Boolean = false, playing: Boolean = true) {
        state.value = NowPlaying(songId = id, entryId = "e-$id", context = context, manual = manual, isPlaying = playing)
    }

    @Test
    fun `ten seconds count, less does not`() = runTest {
        record()
        play("s1")
        advanceTimeBy(9_000)
        play("s2")
        advanceTimeBy(9_000)
        assertTrue(recents.recents.value.songs.isEmpty())
        advanceTimeBy(1_500)
        assertEquals(listOf("s2"), recents.recents.value.songs)
        assertEquals(listOf("playlist:p1"), recents.recents.value.contexts.map { it.key })
    }

    @Test
    fun `a pause does not start the count again, and silence does not count`() = runTest {
        record()
        play("s1")
        advanceTimeBy(6_000)
        play("s1", playing = false)
        advanceTimeBy(60_000)
        assertTrue(recents.recents.value.songs.isEmpty())
        play("s1")
        advanceTimeBy(4_500)
        assertEquals(listOf("s1"), recents.recents.value.songs)
    }

    @Test
    fun `a hand-added or searched song counts for itself only`() = runTest {
        record()
        play("s1", manual = true)
        advanceTimeBy(11_000)
        play("s2", PlayContext.Search)
        advanceTimeBy(11_000)
        assertEquals(listOf("s2", "s1"), recents.recents.value.songs)
        assertTrue(recents.recents.value.contexts.isEmpty())
    }
}
