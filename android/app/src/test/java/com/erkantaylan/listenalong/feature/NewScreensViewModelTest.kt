package com.erkantaylan.listenalong.feature

import com.erkantaylan.listenalong.core.data.ArtistRepository
import com.erkantaylan.listenalong.core.data.LibraryRepository
import com.erkantaylan.listenalong.core.data.ListPrefs
import com.erkantaylan.listenalong.core.data.PlaylistCache
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.data.RecentItem
import com.erkantaylan.listenalong.core.data.RecentsStore
import com.erkantaylan.listenalong.core.data.ReportRepository
import com.erkantaylan.listenalong.core.data.StationRepository
import com.erkantaylan.listenalong.core.domain.PlaylistDownloadStatus
import com.erkantaylan.listenalong.core.domain.SortBy
import com.erkantaylan.listenalong.core.domain.SortKey
import com.erkantaylan.listenalong.core.model.Artist
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.network.ApiException
import com.erkantaylan.listenalong.core.storage.DownloadIndex
import com.erkantaylan.listenalong.core.storage.MemoryTextStore
import com.erkantaylan.listenalong.core.ui.Notice
import com.erkantaylan.listenalong.core.ui.UserMessages
import com.erkantaylan.listenalong.feature.artists.ArtistViewModel
import com.erkantaylan.listenalong.feature.home.HomeViewModel
import com.erkantaylan.listenalong.feature.home.Jump
import com.erkantaylan.listenalong.feature.playlists.AddSongsViewModel
import com.erkantaylan.listenalong.feature.playlists.AddToPlaylistViewModel
import com.erkantaylan.listenalong.feature.search.SearchUi
import com.erkantaylan.listenalong.feature.search.SearchViewModel
import com.erkantaylan.listenalong.testing.FakeApi
import com.erkantaylan.listenalong.testing.FakeNetwork
import com.erkantaylan.listenalong.testing.MainDispatcherRule
import com.erkantaylan.listenalong.testing.local
import com.erkantaylan.listenalong.testing.signedIn
import com.erkantaylan.listenalong.testing.song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

/** Home, Search, Add songs, an artist's page, and Undo of Add to playlist. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewScreensViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val api = FakeApi().apply {
        library += listOf(song("1", "Duman", "X"), song("2", "Yak", "Duman"), song("3", "Zil", "Queen"))
        artistList = listOf(Artist("duman", "Duman", 3), Artist("queen", "Queen", 1))
        addPlaylist("p1", "Duman mix", listOf("1", "2"))
        addPlaylist("p2", "Theirs", listOf("3"), owner = false)
    }
    private val network = FakeNetwork()
    private val config = MutableStateFlow(signedIn())
    private val index = DownloadIndex(MemoryTextStore())
    private val stores = mutableMapOf<String, MemoryTextStore>()
    private fun store(name: String) = stores.getOrPut(name) { MemoryTextStore() }
    private val playlists = PlaylistRepository({ api }, PlaylistCache(store("list"), { store("songs-$it") }, { stores.remove("songs-$it") }))
    private val library = LibraryRepository({ api }, index.entries, ReportRepository({ api }, MemoryTextStore()))
    private val artists = ArtistRepository({ api }, { "k" }, store("artists"), { store("artist-$it") }, io = main.dispatcher)
    private val stations = StationRepository({ api }, { "k" }, store("station"), io = main.dispatcher)
    private var clock = 1L
    private val recents = RecentsStore({ "k" }, { store("recents") }, { clock++ })
    private val statuses = MutableStateFlow<Map<String, PlaylistDownloadStatus>>(emptyMap())
    private val messages = UserMessages()
    private val notices = mutableListOf<Notice>()

    private fun home() = HomeViewModel(config, network, playlists, library, artists, stations, recents.recents, statuses, store("newest"), { "k" })
    private fun search() = SearchViewModel(config, network, library, artists, playlists, recents)
    private fun collect() = CoroutineScope(main.dispatcher).launch { messages.notices.collect { notices += it } }

    @Test
    fun `Home gathers tiles, the newest songs, artists and playlists`() {
        val s = home().state.value
        assertFalse(s.loading)
        assertEquals(listOf("p1"), s.tiles.map { it.id })
        assertTrue(s.radio)
        assertEquals(3, s.recentlyAdded.size)
        assertEquals("one-song artists wait for Show all", listOf("duman"), s.artists.map { it.key })
        assertEquals(listOf("p1"), s.yours.map { it.id })
        assertEquals(listOf("p2"), s.others.map { it.id })
        assertTrue(s.jumpBack.isEmpty())
    }

    @Test
    fun `Jump back in shows what was played, and never a playlist that is gone`() {
        recents.played(PlayContext.playlist("gone", "Secret name"), "1")
        recents.played(PlayContext.playlist("p2", "Old name"), "3")
        recents.played(PlayContext.artist("duman", "Duman"), "2")
        recents.played(PlayContext.Radio, "2")
        val jump = home().state.value.jumpBack
        assertEquals(listOf("radio:all", "artist:duman", "playlist:p2"), jump.map { it.key })
        assertEquals("the live name", "Theirs", (jump[2] as Jump.OfPlaylist).playlist.name)
    }

    @Test
    fun `offline Home keeps the downloaded playlists and hides the network shelves`() {
        home()
        statuses.value = mapOf("p2" to PlaylistDownloadStatus.Downloaded(1, 10))
        api.fail = IOException("offline")
        network.online.value = false
        val s = home().state.value
        assertEquals(listOf("p2"), s.others.map { it.id })
        assertTrue(s.yours.isEmpty() && s.recentlyAdded.isEmpty() && s.artists.isEmpty() && !s.radio)
        assertEquals(null, s.error)
    }

    @Test
    fun `Home shows its saved copies when the server is down`() {
        home()
        api.fail = ApiException(503, "down")
        val s = home().state.value
        assertEquals(3, s.recentlyAdded.size)
        assertEquals(listOf("p1"), s.yours.map { it.id })
    }

    @Test
    fun `a server without stations has no Radio`() {
        api.station = null
        assertFalse(home().state.value.radio)
    }

    @Test
    fun `search waits for a pause in the typing, then ranks every kind`() = runTest(main.dispatcher) {
        val vm = search()
        playlists.playlists()
        vm.onQueryChange("du")
        advanceTimeBy(100)
        vm.onQueryChange("duman")
        assertTrue(api.calls.none { it.startsWith("list:du") })
        assertEquals("names are there at once", listOf("duman"), vm.state.value.artists.map { it.key })
        assertEquals(listOf("p1"), vm.state.value.playlists.map { it.id })
        advanceTimeBy(300)
        assertEquals(1, api.calls.count { it.startsWith("list:du") })
        assertEquals(listOf("1"), vm.state.value.songs.map { it.id })
        assertFalse(vm.state.value.searching)
        vm.setKind("songs")
        vm.onQueryChange("")
        assertTrue(vm.state.value.songs.isEmpty())
        assertEquals("a new search starts with everything", SearchUi.ALL, vm.state.value.kind)
    }

    @Test
    fun `offline it searches the phone`() = runTest(main.dispatcher) {
        index.put(local("9", "Şarkı", "MFÖ"))
        api.fail = IOException("no route")
        val vm = search()
        vm.onQueryChange("sarki mfo")
        advanceTimeBy(300)
        assertTrue(vm.state.value.offline)
        assertEquals(listOf("9"), vm.state.value.songs.map { it.id })
    }

    @Test
    fun `recent searches drop a playlist that went away`() = runTest(main.dispatcher) {
        playlists.playlists()
        val vm = search()
        vm.used(api.playlists["p1"]!!)
        recents.searchedItem(RecentItem("playlist", "gone", "Secret name"))
        vm.used(song("2", "Yak", "Duman"))
        assertEquals(listOf("Yak", "Duman mix"), vm.state.value.recents.map { it.title })
        vm.removeRecent(vm.state.value.recents[0])
        assertEquals(listOf("Duman mix"), vm.state.value.recents.map { it.title })
        vm.clearRecents()
        assertTrue(vm.state.value.recents.isEmpty())
    }

    @Test
    fun `Add songs adds one, says so, and can take it back`() = runTest(main.dispatcher) {
        val job = collect()
        playlists.songs("p1")
        recents.played(null, "3")
        val vm = AddSongsViewModel("p1", library, playlists, recents.recents, messages)
        assertEquals(setOf("1", "2"), vm.state.value.inPlaylist)
        assertEquals(listOf("3"), vm.state.value.recentlyPlayed.map { it.id })
        assertEquals(listOf("1", "2"), vm.state.value.recentlyAdded.map { it.id })
        vm.add(song("3", "Zil"))
        assertTrue("3" in vm.state.value.inPlaylist)
        assertEquals("Added “Zil”", notices.last().text)
        notices.last().onAction()
        assertFalse("3" in vm.state.value.inPlaylist)
        assertEquals(2, api.entries["p1"]!!.size)
        vm.add(song("1", "Duman"))
        assertEquals("Already in this playlist", notices.last().text)
        job.cancel()
    }

    @Test
    fun `Add to playlist offers Undo, and searches the playlists`() = runTest(main.dispatcher) {
        val job = collect()
        val vm = AddToPlaylistViewModel(playlists, messages, recents.recents)
        vm.refresh()
        vm.onQueryChange("thei")
        assertEquals(listOf("p2"), vm.state.value.shown.map { it.id })
        vm.add(api.playlists["p2"]!!, listOf(song("1"), song("3")))
        assertEquals("Added 1 song to Theirs (1 already there)", notices.single().text)
        assertEquals("Undo", notices.single().action)
        notices.single().onAction()
        assertEquals(listOf("3"), api.entries["p2"]!!.map { it.libraryId })
        job.cancel()
    }

    @Test
    fun `an artist's page sorts, searches and survives the server going away`() {
        api.artistSongs["duman"] = listOf(song("2", "Yak", "Duman", 50.0), song("4", "Aman", "Duman", 200.0))
        val prefs = ListPrefs(MemoryTextStore())
        val vm = ArtistViewModel("duman", artists, network, prefs)
        assertEquals(listOf("4", "2"), vm.state.value.list.songs.map { it.id })
        vm.sortBy(SortKey.TIME)
        assertEquals(listOf("2", "4"), vm.state.value.list.songs.map { it.id })
        vm.onQueryChange("aman")
        assertEquals(listOf("4"), vm.state.value.list.shown.map { it.id })
        assertEquals("a search does not shorten what plays", 2, vm.state.value.list.songs.size)

        api.fail = IOException("no route")
        val later = ArtistViewModel("duman", artists, network, prefs).state.value
        assertTrue(later.list.fromCache)
        assertEquals("the sort is kept", SortBy(SortKey.TIME), later.sort)
        assertEquals(2, later.list.songs.size)
    }

    @Test
    fun `an artist nobody is any more`() {
        val s = ArtistViewModel("nobody", artists, network, ListPrefs(MemoryTextStore())).state.value
        assertTrue(s.gone)
        assertEquals(null, s.list.error)
    }
}
