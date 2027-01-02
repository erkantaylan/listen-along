package com.erkantaylan.listenalong.feature.playlists

import com.erkantaylan.listenalong.core.designsystem.ResultsFromTop
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.LibraryLoad
import com.erkantaylan.listenalong.core.data.LibraryRepository
import com.erkantaylan.listenalong.core.data.PlaylistRepository
import com.erkantaylan.listenalong.core.data.Recents
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.EmptyState
import com.erkantaylan.listenalong.core.designsystem.GroupLabel
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.LoadError
import com.erkantaylan.listenalong.core.designsystem.OfflineLine
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.ProgressRing
import com.erkantaylan.listenalong.core.designsystem.SkeletonRows
import com.erkantaylan.listenalong.core.designsystem.TextInput
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.model.SortOrder
import com.erkantaylan.listenalong.core.ui.SongRow
import com.erkantaylan.listenalong.core.ui.UserMessages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddSongsUi(
    val playlistName: String = "",
    val query: String = "",
    /** Before typing: songs played lately, then the newest ones. */
    val recentlyPlayed: List<Song> = emptyList(),
    val recentlyAdded: List<Song> = emptyList(),
    val results: List<Song> = emptyList(),
    val loading: Boolean = true,
    val searching: Boolean = false,
    val error: String? = null,
    val offline: Boolean = false,
    /** Library ids in the playlist now: a check instead of a plus. */
    val inPlaylist: Set<String> = emptySet(),
    val adding: Set<String> = emptySet(),
)

/**
 * "Add songs" from inside a playlist: search the library (the server's best
 * match first), a + per song that becomes a check. Until something is typed:
 * what was played lately and the newest songs.
 */
class AddSongsViewModel(
    private val playlistId: String,
    private val library: LibraryRepository,
    private val repo: PlaylistRepository,
    private val recents: StateFlow<Recents>,
    private val messages: UserMessages,
    /** A song known from elsewhere by its id (the station's list), for Recently played. */
    private val findSong: (String) -> Song? = { null },
) : ViewModel() {

    private val _state = MutableStateFlow(
        AddSongsUi(
            playlistName = repo.cachedPlaylists()?.firstOrNull { it.id == playlistId }?.displayName.orEmpty(),
            inPlaylist = repo.cachedSongs(playlistId)?.songs.orEmpty().mapNotNullTo(HashSet()) { it.libraryId },
        ),
    )
    val state: StateFlow<AddSongsUi> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        loadStart()
    }

    private fun loadStart() {
        viewModelScope.launch {
            try {
                when (val load = library.firstPage("", SortOrder.RECENT, brokenOnly = false)) {
                    is LibraryLoad.Offline -> _state.update { it.copy(loading = false, offline = true) }
                    is LibraryLoad.Online -> {
                        val byId = load.page.songs.associateBy { it.id }
                        // Songs played lately are only kept by id.
                        val played = recents.value.songs.mapNotNull { byId[it] ?: findSong(it) ?: library.localSong(it) }.take(START_ROWS)
                        _state.update { s ->
                            s.copy(loading = false, offline = false, error = null, recentlyPlayed = played,
                                   recentlyAdded = load.page.songs.filter { a -> played.none { it.id == a.id } }.take(START_ROWS * 3))
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _state.update { it.copy(loading = false, error = PlaylistRepository.describe(t)) }
            }
        }
    }

    fun retry() {
        _state.update { it.copy(error = null, loading = true) }
        if (_state.value.query.isBlank()) loadStart() else search(_state.value.query, wait = 0)
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query, searching = query.isNotBlank(), results = if (query.isBlank()) emptyList() else it.results) }
        search(query, DEBOUNCE_MS)
    }

    private fun search(query: String, wait: Long) {
        searchJob?.cancel()
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(wait)
            try {
                val load = library.search(query, LIMIT)
                _state.update {
                    when (load) {
                        is LibraryLoad.Online -> it.copy(results = load.page.songs, searching = false, loading = false, error = null, offline = false)
                        is LibraryLoad.Offline -> it.copy(results = emptyList(), searching = false, loading = false, offline = true)
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _state.update { it.copy(searching = false, loading = false, error = PlaylistRepository.describe(t)) }
            }
        }
    }

    fun add(song: Song) {
        if (song.id in _state.value.adding) return
        _state.update { it.copy(adding = it.adding + song.id) }
        viewModelScope.launch {
            try {
                val result = repo.add(playlistId, listOf(song.id))
                _state.update { it.copy(inPlaylist = it.inPlaylist + song.id) }
                val entry = result.results.firstNotNullOfOrNull { it.entryId }
                if (result.summary.added == 0) messages.say("Already in this playlist")
                else if (entry == null) messages.say("Added “${song.title}”")
                else messages.offerUndo("Added “${song.title}”") { takeBack(song, entry) }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                messages.say("Could not add the song: ${PlaylistRepository.describe(t)}")
            } finally {
                _state.update { it.copy(adding = it.adding - song.id) }
            }
        }
    }

    private fun takeBack(song: Song, entryId: String) {
        viewModelScope.launch {
            runCatching { repo.takeBack(playlistId, listOf(entryId)) }
                .onSuccess { _state.update { it.copy(inPlaylist = it.inPlaylist - song.id) } }
                .onFailure { messages.say("Could not undo: ${PlaylistRepository.describe(it)}") }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val LIMIT = 50
        const val START_ROWS = 10
    }
}

@Composable
fun AddSongsScreen(viewModel: AddSongsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focused) {
            focused = true
            runCatching { focus.requestFocus() }
        }
    }
    val list = rememberLazyListState()
    // Dragging the list puts the keyboard away: there is a song to look for under it.
    ResultsFromTop(list, search = state.query, results = state.results, onDrag = { keyboard?.hide() })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(AppIcons.Close, "Close", tag = "back", onClick = onBack)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Add songs", style = Type.title, color = Palette.fg, modifier = Modifier.semantics { heading() })
                if (state.playlistName.isNotBlank()) Text("to ${state.playlistName}", style = Type.meta, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        TextInput(
            state.query, viewModel::onQueryChange, "Search the library", tag = "add-search", search = true, fieldModifier = Modifier.focusRequester(focus),
            onSubmit = { keyboard?.hide() }, onClear = if (state.query.isEmpty()) null else { { viewModel.onQueryChange("") } },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            val error = state.error
            when {
                state.offline -> item(key = "offline") { OfflineLine("Offline. Adding songs needs a connection.") }
                error != null -> item(key = "error") { LoadError(error, viewModel::retry) }
                state.query.isBlank() && state.loading -> item(key = "loading") { SkeletonRows() }
                state.query.isBlank() -> {
                    addable("Recently played", "played", state.recentlyPlayed, state, viewModel)
                    addable("Recently added", "added", state.recentlyAdded, state, viewModel)
                }
                state.results.isEmpty() && state.searching -> item(key = "searching") { SkeletonRows(6) }
                state.results.isEmpty() -> item(key = "none") { EmptyState("No songs match “${state.query.trim()}”") }
                else -> addable(null, "found", state.results, state, viewModel)
            }
        }
    }
}

private fun LazyListScope.addable(label: String?, prefix: String, songs: List<Song>, state: AddSongsUi, viewModel: AddSongsViewModel) {
    if (songs.isEmpty()) return
    if (label != null) item(key = "$prefix-label") { GroupLabel(label) }
    items(songs, key = { "$prefix:${it.id}" }, contentType = { "song" }) { song ->
        val there = song.id in state.inPlaylist
        SongRow(
            tag = "add:${song.id}", song = song, onClick = { viewModel.add(song) }, onMenu = null, marksPlaying = false,
            trailing = {
                when {
                    song.id in state.adding -> androidx.compose.foundation.layout.Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { ProgressRing(null, Modifier.size(22.dp)) }
                    there -> IconAction(AppIcons.CheckCircle, "${song.title}, already in this playlist", tag = "added:${song.id}", tint = Palette.success) { viewModel.add(song) }
                    else -> IconAction(AppIcons.AddCircle, "Add ${song.title}", tag = "plus:${song.id}") { viewModel.add(song) }
                }
            },
        )
    }
}
