package com.erkantaylan.listenalong.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Playlist
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.storage.LocalSong

/** What screens can ask of the app, so they need not know about the activity or each other. */
class AppActions(
    /**
     * Play [songs] from [index], "Playing from" [context]. [shuffle] starts a
     * random one and shuffles the rest. [rest]: the whole list, when [songs]
     * are only the rows loaded so far.
     */
    val play: (songs: List<Song>, index: Int, context: PlayContext, shuffle: Boolean, rest: (suspend () -> List<Song>)?) -> Unit,
    val togglePlay: () -> Unit,
    val toggleShuffle: () -> Unit,
    /** Play next (true) or Add to queue (false). */
    val enqueue: (List<Song>, next: Boolean) -> Unit,
    val addToPlaylist: (List<Song>) -> Unit,
    /** Opens the one song menu. */
    val songMenu: (SongMenu) -> Unit,
    /** Opens a playlist's menu from a card, a tile or a row. */
    val playlistMenu: (Playlist) -> Unit,
    val download: (List<Song>) -> Unit,
    val cancelDownload: (songId: String) -> Unit,
    val removeDownload: (LocalSong) -> Unit,
    /** Asks for the notification (and on old Androids storage) permission before the first download. */
    val beforeDownload: () -> Unit,
    val message: (String) -> Unit,
    val openPlaylist: (id: String) -> Unit,
    val openArtist: (key: String) -> Unit,
    val openAlbum: (key: String) -> Unit,
    val openRadio: () -> Unit,
    /** The Library tab on one of its kinds ("playlists", "artists", ...). */
    val openLibrary: (kind: String) -> Unit,
    val openSettings: () -> Unit,
    /** Opens the central login's sign-in page in a Custom Tab (auth/AuthController). */
    val signIn: () -> Unit,
    /** The source repository, the same link as the web footer. */
    val openSource: () -> Unit,
    val openExternal: (LocalSong) -> Unit,
    /** "music.etaylan.com", for hints. */
    val serverName: () -> String,
) {
    /** A page's Play: pause or go on when this list is the one playing, else start it. */
    fun playOrPause(now: PlayingNow, context: PlayContext, songs: List<Song>, rest: (suspend () -> List<Song>)? = null) {
        if (now.contextKey == context.key) togglePlay() else play(songs, 0, context, false, rest)
    }

    /** A page's Shuffle: the setting while this list plays, else "start it shuffled". */
    fun shufflePlay(now: PlayingNow, context: PlayContext, songs: List<Song>, rest: (suspend () -> List<Song>)? = null) {
        if (now.contextKey == context.key) toggleShuffle() else play(songs, 0, context, true, rest)
    }
}

/**
 * Tapping the tab you are on asks its screen to scroll to the top. The flow
 * says so; a screen's list listens with [ScrollToTop].
 */
val LocalScrollToTop = staticCompositionLocalOf<kotlinx.coroutines.flow.SharedFlow<Unit>> { kotlinx.coroutines.flow.MutableSharedFlow() }

@androidx.compose.runtime.Composable
fun ScrollToTop(list: androidx.compose.foundation.lazy.LazyListState) {
    val asked = LocalScrollToTop.current
    androidx.compose.runtime.LaunchedEffect(asked, list) {
        asked.collect {
            // From far down, jump near first: an animation over a thousand rows is a blur.
            if (list.firstVisibleItemIndex > 30) list.scrollToItem(12)
            list.animateScrollToItem(0)
        }
    }
}
