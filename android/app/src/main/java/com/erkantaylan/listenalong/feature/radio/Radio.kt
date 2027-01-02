package com.erkantaylan.listenalong.feature.radio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.erkantaylan.listenalong.core.data.StationRepository
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.HeaderCover
import com.erkantaylan.listenalong.core.designsystem.IconAction
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.domain.ListRules
import com.erkantaylan.listenalong.core.domain.RadioOrder
import com.erkantaylan.listenalong.core.download.DownloadSnapshot
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.player.PlayOutcome
import com.erkantaylan.listenalong.core.player.RadioPlayer
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.IconArt
import com.erkantaylan.listenalong.core.ui.SongListPage
import com.erkantaylan.listenalong.core.ui.SongListUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Radio: every song in this listener's own shuffled order. Opening it plays
 * nothing. A fresh shuffle each time, unless Radio is what plays: then the
 * page shows that order.
 */
class RadioViewModel(private val stations: StationRepository, private val radio: RadioPlayer) : ViewModel() {
    private val _state = MutableStateFlow(SongListUi(loading = true))
    val state: StateFlow<SongListUi> = _state.asStateFlow()

    init {
        if (radio.isSource && radio.order.value.isNotEmpty()) show(radio.order.value)
        // The next round, a reshuffle: the page follows the order that plays.
        radio.order.onEach { if (radio.isSource && it.isNotEmpty()) show(it) }.launchIn(viewModelScope)
        stations.songs.onEach { shared ->
            val fresh = shared.value
            when {
                fresh == null -> _state.update { it.copy(loading = shared.error == null, error = shared.error) }
                radio.isSource && radio.order.value.isNotEmpty() -> radio.follow(fresh)
                _state.value.songs.isEmpty() -> show(fresh.shuffled())
                else -> show(RadioOrder.reconcile(_state.value.songs, fresh))
            }
        }.launchIn(viewModelScope)
        viewModelScope.launch { stations.refresh(force = false) }
    }

    private fun show(order: List<Song>) = _state.update { it.copy(songs = order, shown = ListRules.searchSongs(order, it.query), loading = false, error = null) }

    fun onQueryChange(text: String) = _state.update { it.copy(query = text, shown = ListRules.searchSongs(it.songs, text)) }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            stations.refresh()
            _state.update { it.copy(refreshing = false) }
        }
    }

    /** Another order. With nothing from Radio in the player it also starts it, from the top; then the outcome is returned. */
    fun shuffle(): PlayOutcome? {
        val playing = radio.isSource
        val order = radio.reshuffle(_state.value.songs)
        show(order)
        return if (playing) null else radio.start(order, 0)
    }

    /** From the top, or from the first song the search shows. */
    fun play(): PlayOutcome = playAt(_state.value.let { s -> s.songs.indexOfFirst { it.id == s.shown.firstOrNull()?.id }.coerceAtLeast(0) })

    fun playAt(index: Int): PlayOutcome = radio.start(_state.value.songs, index)
}

@Composable
fun RadioScreen(viewModel: RadioViewModel, downloads: DownloadSnapshot, online: Boolean, actions: AppActions, onOutcome: (PlayOutcome) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val label = if (LocalPlaying.current.contextKey == PlayContext.Radio.key) "Reshuffle" else "Shuffle play"
    SongListPage(
        state, "Every song, shuffled", "Radio", PlayContext.Radio, downloads, online, actions, "Search in Radio", sort = null,
        onQuery = viewModel::onQueryChange, onRefresh = viewModel::refresh, onBack = onBack, shuffle = false,
        onPlay = { onOutcome(viewModel.play()) }, onPlayAt = { onOutcome(viewModel.playAt(it)) },
        tools = { IconAction(AppIcons.Shuffle, label, tag = "reshuffle", enabled = state.songs.isNotEmpty()) { viewModel.shuffle()?.let(onOutcome) } },
        emptyText = "There is nothing to play yet.",
    ) { IconArt(AppIcons.Radio, Palette.cover5, size = HeaderCover) }
}
