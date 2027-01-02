package com.erkantaylan.listenalong.core.domain

import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.testing.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fixtures of the web's search-rules.test.ts. */
class SearchRulesTest {
    private val artists = listOf(
        Artist("lanenova", "Lane Nova", 9), Artist("nova", "Nova", 2), Artist("novalane", "Nova Lane", 5), Artist("barismanco", "Barış Manço", 30),
    )

    @Test
    fun `artists, the best name first, then most songs`() {
        assertEquals(listOf("nova", "novalane", "lanenova"), SearchRules.rankArtists(artists, "nova").map { it.key })
        assertEquals("Turkish-aware", listOf("barismanco"), SearchRules.rankArtists(artists, "baris").map { it.key })
        assertTrue(SearchRules.rankArtists(artists, "").isEmpty())
        assertEquals(2, SearchRules.rankArtists(artists, "a", 2).size)
    }

    @Test
    fun `playlists by name or owner, best name first, then pinned`() {
        val list = listOf(
            Playlist("1", "Summer hits", ownerName = "Bora"),
            Playlist("2", "Late summer", ownerName = "Ada", pinnedByMe = true),
            Playlist("3", "Workout", ownerName = "Summer Smith"),
            Playlist("4", "Jazz", ownerName = "Ada"),
        )
        assertEquals(listOf("1", "2", "3"), SearchRules.rankPlaylists(list, "summer").map { it.id })
        assertEquals(listOf("2", "4"), SearchRules.rankPlaylists(list, "ada").map { it.id })
        assertTrue(SearchRules.rankPlaylists(list, "").isEmpty())
    }

    @Test
    fun `songs on the phone are ranked as the server ranks`() {
        val songs = listOf(
            song("1", "Gone with the Duman", "X"), song("2", "Her Şeyi Yak", "Duman"), song("3", "Duman", "Y"), song("4", "Dumanlı", "Z"),
        )
        assertEquals(listOf("3", "2", "4", "1"), SearchRules.rankSongs(songs, "duman").map { it.id })
    }
}
