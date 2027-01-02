package com.erkantaylan.listenalong.app

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.coroutines.flow.first
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.erkantaylan.listenalong.core.auth.AuthEvent
import com.erkantaylan.listenalong.core.auth.SignInUi
import com.erkantaylan.listenalong.core.designsystem.ConfirmDialog
import com.erkantaylan.listenalong.core.domain.ArtistRules
import com.erkantaylan.listenalong.core.download.DownloadState
import com.erkantaylan.listenalong.core.model.ContextType
import com.erkantaylan.listenalong.core.model.PlayContext
import com.erkantaylan.listenalong.core.model.Song
import com.erkantaylan.listenalong.core.player.PlayOutcome
import com.erkantaylan.listenalong.core.storage.LocalSong
import com.erkantaylan.listenalong.core.storage.MediaStoreAudio
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.CoverSource
import com.erkantaylan.listenalong.core.ui.LocalCovers
import com.erkantaylan.listenalong.core.ui.LocalMusicAccess
import com.erkantaylan.listenalong.core.ui.LocalOnline
import com.erkantaylan.listenalong.core.ui.LocalPlaying
import com.erkantaylan.listenalong.core.ui.LocalReportActions
import com.erkantaylan.listenalong.core.ui.LocalReports
import com.erkantaylan.listenalong.core.ui.LocalScrollToTop
import com.erkantaylan.listenalong.core.ui.MusicAccessUi
import com.erkantaylan.listenalong.core.ui.PlayingNow
import com.erkantaylan.listenalong.core.ui.ReportActions
import com.erkantaylan.listenalong.core.ui.SongMenu
import com.erkantaylan.listenalong.core.ui.SongSheet
import com.erkantaylan.listenalong.feature.albums.AlbumScreen
import com.erkantaylan.listenalong.feature.artists.ArtistScreen
import com.erkantaylan.listenalong.feature.downloads.OnDeviceViewModel
import com.erkantaylan.listenalong.feature.home.HomeScreen
import com.erkantaylan.listenalong.feature.home.UpdateCard
import com.erkantaylan.listenalong.feature.player.FullPlayer
import com.erkantaylan.listenalong.feature.player.MiniPlayer
import com.erkantaylan.listenalong.feature.player.PlayerLinks
import com.erkantaylan.listenalong.feature.player.QueueSheet
import com.erkantaylan.listenalong.feature.playlists.AddSongsScreen
import com.erkantaylan.listenalong.feature.playlists.AddToPlaylistSheet
import com.erkantaylan.listenalong.feature.playlists.NewPlaylistDialog
import com.erkantaylan.listenalong.feature.playlists.PlaylistActionsViewModel
import com.erkantaylan.listenalong.feature.playlists.PlaylistMenuHost
import com.erkantaylan.listenalong.feature.playlists.PlaylistScreen
import com.erkantaylan.listenalong.feature.playlists.rememberPlaylistMenu
import com.erkantaylan.listenalong.feature.radio.RadioScreen
import com.erkantaylan.listenalong.feature.reports.ReportDetailsDialog
import com.erkantaylan.listenalong.feature.reports.ReportDialog
import com.erkantaylan.listenalong.feature.search.SearchScreen
import com.erkantaylan.listenalong.feature.settings.SettingsScreen
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

/** What only the activity can do: the browser, other apps, permission prompts. */
interface PlatformActions {
    /** Opens the central login's sign-in page in a Custom Tab (core/auth/AuthController). */
    fun signIn()
    fun openSource()
    fun openExternal(song: LocalSong)
    /** Deleting a file an earlier install created: asks the system for the user's consent. */
    fun deleteWithConsent(song: LocalSong)
    /** Notifications (and storage on Android 9 and older) before the first playback or download. */
    fun askPermissions(forDownload: Boolean)
    /** A web page in the browser (the update's download). */
    fun openUrl(url: String)
}

/** Music access (READ_MEDIA_AUDIO) as the activity knows it, and how to ask. */
class MusicAccessState(
    val granted: Boolean,
    val promptDismissed: Boolean,
    val request: () -> Unit,
    val dismiss: () -> Unit,
)

/** Shows [text], taking the place of whatever is shown; true when its action was tapped. */
private suspend fun SnackbarHostState.showOne(text: String, action: String?): Boolean {
    currentSnackbarData?.dismiss()
    return withTimeoutOrNull(if (action != null) 6000L else 4000L) { showSnackbar(text, action, duration = SnackbarDuration.Indefinite) } == SnackbarResult.ActionPerformed
}

/**
 * The whole app below the activity: three tabs, each with its own navigation
 * host and back stack, in the shell (mini player, tab bar); over them the full
 * player and its queue; and what every screen shares: the song menu, the
 * playlist menu, Add to playlist, the report dialogs and the messages.
 */
@Composable
fun AppUi(
    container: AppContainer,
    appVm: AppViewModel,
    platform: PlatformActions,
    music: MusicAccessState,
    openPlayerRequest: Boolean,
    onOpenPlayerHandled: () -> Unit,
) {
    val config by appVm.config.collectAsStateWithLifecycle()
    val online by appVm.online.collectAsStateWithLifecycle()
    val reports by appVm.reportMap.collectAsStateWithLifecycle()
    val pending by appVm.pendingDownloads.collectAsStateWithLifecycle()
    val downloads by appVm.downloadState.collectAsStateWithLifecycle()
    val hasDownloads by appVm.hasDownloads.collectAsStateWithLifecycle()
    val nowPlaying by container.player.state.collectAsStateWithLifecycle()
    val reportDialog by appVm.reportDialog.collectAsStateWithLifecycle()
    val reportDetails by appVm.reportDetails.collectAsStateWithLifecycle()
    val savedCovers by container.covers.known.collectAsStateWithLifecycle()
    val update by appVm.update.collectAsStateWithLifecycle()
    val signIn by container.auth.ui.collectAsStateWithLifecycle()
    val artists by container.artists.artists.collectAsStateWithLifecycle()
    val station by container.stations.songs.collectAsStateWithLifecycle()
    val albums by container.stations.albums.collectAsStateWithLifecycle()
    val statuses by container.playlistStatuses.collectAsStateWithLifecycle()
    val playlistActions: PlaylistActionsViewModel = viewModel(factory = AppViewModels.playlistActions(container))
    val device: OnDeviceViewModel = viewModel(factory = AppViewModels.onDevice(container))

    val navs = Tab.entries.associateWith { rememberNavController() }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var kind by rememberSaveable { mutableStateOf(container.listPrefs.libraryKind ?: LibraryKinds.PLAYLISTS) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var addingToPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    var songMenu by remember { mutableStateOf<SongMenu?>(null) }
    var removing by remember { mutableStateOf<LocalSong?>(null) }
    var creating by remember { mutableStateOf(false) }
    var bottomHeight by remember { mutableStateOf(0.dp) }
    val playlistMenu = rememberPlaylistMenu()
    val snackbar = remember { SnackbarHostState() }
    val toTop = remember { Tab.entries.associateWith { MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST) } }
    val currentTab by rememberUpdatedState(tab)
    val nav = { navs.getValue(currentTab) }

    LaunchedEffect(openPlayerRequest) {
        if (openPlayerRequest) {
            // The app may only just be connecting to the service that plays.
            if (withTimeoutOrNull(3000L) { container.player.state.first { !it.isEmpty } } != null) showPlayer = true
            onOpenPlayerHandled()
        }
    }
    // Opened over a search that is being typed (the notification does that): the keyboard would cover it.
    val focusManager = LocalFocusManager.current
    LaunchedEffect(showPlayer) { if (showPlayer) focusManager.clearFocus() }
    LaunchedEffect(Unit) { container.messages.notices.collectLatest { if (snackbar.showOne(it.text, it.action)) it.onAction() } }
    LaunchedEffect(Unit) { container.player.errors.collect { container.messages.say(it) } }
    LaunchedEffect(Unit) {
        container.auth.events.collect { event ->
            when (event) {
                is AuthEvent.SignedIn -> {
                    tab = Tab.HOME
                    navs.values.forEach { it.toRoot() }
                    container.messages.say(event.name?.let { "Signed in as $it" } ?: "Signed in")
                }
                AuthEvent.SessionEnded -> container.messages.say("Your session ended. Sign in again on Home.")
            }
        }
    }
    // Signed out, or another server: pages opened as someone else close (Settings stays, where that was done).
    var pagesOf by rememberSaveable { mutableStateOf(container.owner()) }
    LaunchedEffect(config) {
        val now = container.owner()
        // "server|" first and then "server|id" is the same person, whose account was only just learnt.
        val same = now == pagesOf || (pagesOf.endsWith("|") && now.startsWith(pagesOf))
        pagesOf = now
        if (!same) navs.forEach { (of, n) -> if (of != currentTab || n.currentBackStackEntry?.destination?.hasRoute<SettingsRoute>() != true) n.toRoot() }
    }
    LaunchedEffect(Unit) {
        playlistActions.deleted.collect { id ->
            nav().let { n -> if (n.currentBackStackEntry?.runCatching { toRoute<PlaylistRoute>() }?.getOrNull()?.id == id) n.popBackStack() }
        }
    }
    if (nowPlaying.isEmpty && showPlayer) {
        showPlayer = false
        showQueue = false
    }

    val played = { outcome: PlayOutcome ->
        when (outcome) {
            is PlayOutcome.Nothing -> container.messages.say(
                if (outcome.offline) "Offline, and none of these songs are on this phone" else "Nothing to play. Sign in first.",
            )
            is PlayOutcome.Started -> {
                platform.askPermissions(false)
                if (outcome.skipped > 0) container.messages.say("Offline: playing the ${outcome.count} songs on this phone")
            }
        }
    }
    /** Pages open in the tab you are in, and the player gets out of their way. */
    val open = { route: Any ->
        showQueue = false
        showPlayer = false
        nav().navigate(route) { launchSingleTop = true }
    }
    val openLibrary = { to: String ->
        showQueue = false
        showPlayer = false
        kind = to
        container.listPrefs.libraryKind = to
        navs.getValue(Tab.LIBRARY).toRoot()
        tab = Tab.LIBRARY
    }

    val actions = remember {
        AppActions(
            play = { songs, index, context, shuffle, rest -> played(container.playLauncher.play(songs, index, context, shuffle, rest)) },
            togglePlay = container.player::togglePlay,
            toggleShuffle = container.player::toggleShuffle,
            enqueue = { songs, next ->
                val empty = container.player.state.value.isEmpty
                val undo = container.playLauncher.enqueue(songs, next)
                when {
                    undo == null -> container.messages.say(if (songs.size == 1) "Offline, and this song is not on this phone" else "Offline, and none of these songs are on this phone")
                    empty -> platform.askPermissions(false)
                    else -> container.messages.offerUndo(
                        if (songs.size == 1) (if (next) "Plays next" else "Added to queue") else (if (next) "${songs.size} songs play next" else "${songs.size} songs added to queue"), undo,
                    )
                }
            },
            addToPlaylist = { addingToPlaylist = it },
            songMenu = { songMenu = it },
            playlistMenu = playlistMenu::open,
            download = { songs -> platform.askPermissions(true); appVm.download(songs) },
            cancelDownload = appVm::cancelDownload,
            removeDownload = { removing = it },
            beforeDownload = { platform.askPermissions(true) },
            message = container.messages::say,
            openPlaylist = { open(PlaylistRoute(it)) },
            openArtist = { open(ArtistRoute(it)) },
            openAlbum = { open(AlbumRoute(it)) },
            openRadio = { open(RadioRoute) },
            openLibrary = { openLibrary(it) },
            openSettings = { open(SettingsRoute) },
            signIn = platform::signIn,
            openSource = platform::openSource,
            openExternal = platform::openExternal,
            serverName = { container.settings.config.value.baseUrl.host },
        )
    }
    val reportActions = remember { ReportActions(mark = appVm::markBroken, edit = appVm::editReport, unmark = appVm::unmark, details = appVm::showReportDetails) }
    val offerUndo: suspend (String) -> Boolean = remember { { text -> snackbar.showOne(text, "Undo") } }

    val kinds = LibraryKinds.shown(hasArtists = artists.supported, hasAlbums = albums.isNotEmpty(), downloading = pending)

    /** The pages any tab can open over its root. */
    fun NavGraphBuilder.pages(nav: NavHostController) {
        composable<PlaylistRoute> { entry ->
            val id = entry.toRoute<PlaylistRoute>().id
            PlaylistScreen(
                viewModel(factory = AppViewModels.playlist(container, id)), playlistActions, statuses, online, actions, offerUndo,
                onAddSongs = { nav.navigate(AddSongsRoute(id)) { launchSingleTop = true } }, onBack = { nav.popBackStack() },
            )
        }
        composable<AddSongsRoute> { entry ->
            AddSongsScreen(viewModel(factory = AppViewModels.addSongs(container, entry.toRoute<AddSongsRoute>().id)), onBack = { nav.popBackStack() })
        }
        composable<ArtistRoute> { entry ->
            ArtistScreen(viewModel(factory = AppViewModels.artist(container, entry.toRoute<ArtistRoute>().key)), downloads, online, actions, onBack = { nav.popBackStack() })
        }
        composable<AlbumRoute> { entry ->
            AlbumScreen(viewModel(factory = AppViewModels.album(container, entry.toRoute<AlbumRoute>().key)), downloads, online, actions, onBack = { nav.popBackStack() })
        }
        composable<RadioRoute> {
            RadioScreen(viewModel(factory = AppViewModels.radio(container)), downloads, online, actions, onOutcome = { played(it) }, onBack = { nav.popBackStack() })
        }
        composable<SettingsRoute> { SettingsScreen(viewModel(factory = AppViewModels.settings(container)), actions, onBack = { nav.popBackStack() }) }
    }

    CompositionLocalProvider(
        LocalReports provides reports,
        LocalOnline provides online,
        LocalReportActions provides reportActions,
        LocalCovers provides remember(savedCovers) { CoverSource(savedCovers, container.covers::file) },
        LocalPlaying provides PlayingNow(nowPlaying.songId, nowPlaying.isPlaying, nowPlaying.context?.key, nowPlaying.shuffle),
        LocalScrollToTop provides toTop.getValue(tab),
        LocalMusicAccess provides MusicAccessUi(
            granted = music.granted,
            // Worth asking only when nothing is known to be here and a server can match files.
            offerPrompt = !music.granted && !music.promptDismissed && config.signedIn && !hasDownloads,
            request = music.request,
            dismiss = music.dismiss,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Back from a tab's root: Home first, then out. Composed before the pages, so theirs come first.
            val entry by navs.getValue(tab).currentBackStackEntryAsState()
            val atRoot = entry == null || navs.getValue(tab).previousBackStackEntry == null
            BackHandler(enabled = tab != Tab.HOME && atRoot) { tab = Tab.HOME }

            AppShell(
                selected = tab,
                onSelect = { to ->
                    val n = navs.getValue(to)
                    when {
                        to != tab -> tab = to
                        n.previousBackStackEntry != null -> n.toRoot()
                        else -> toTop.getValue(to).tryEmit(Unit)
                    }
                },
                badge = { if (it == Tab.LIBRARY && pending > 0) (if (pending > 99) "99+" else "$pending") else null },
                miniPlayer = if (!nowPlaying.isEmpty) {
                    {
                        MiniPlayer(nowPlaying, container.player, onOpen = { showPlayer = true },
                                   onMenu = { nowPlaying.song?.let { actions.songMenu(SongMenu(it, queueItems = false)) } })
                    }
                } else null,
                onBottomHeight = { bottomHeight = it },
                covered = showPlayer && !nowPlaying.isEmpty,
            ) {
                val places = rememberSaveableStateHolder()
                places.SaveableStateProvider(tab.name) {
                    val n = navs.getValue(tab)
                    NavHost(
                        n, startDestination = when (tab) { Tab.HOME -> HomeRoute; Tab.SEARCH -> SearchRoute; Tab.LIBRARY -> LibraryRoute },
                        enterTransition = { fadeIn(tween(200)) + slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 12 } },
                        exitTransition = { fadeOut(tween(120)) },
                        popEnterTransition = { fadeIn(tween(200)) },
                        popExitTransition = { fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { it / 12 } },
                    ) {
                        when (tab) {
                            Tab.HOME -> composable<HomeRoute> {
                                HomeScreen(
                                    viewModel(factory = AppViewModels.home(container)), actions,
                                    signInNote = (signIn as? SignInUi.Idle)?.takeIf { it.error }?.message,
                                    update = update?.let { u -> UpdateCard(u.version, { platform.openUrl(u.downloadUrl) }, appVm::updateLater) },
                                    onNewPlaylist = { creating = true },
                                )
                            }
                            Tab.SEARCH -> composable<SearchRoute> {
                                SearchScreen(
                                    viewModel(factory = AppViewModels.search(container)), downloads, statuses, online,
                                    hasAlbums = albums.isNotEmpty(), hasArtists = artists.supported, hasRadio = station.supported, actions, focusAsked = toTop.getValue(Tab.SEARCH),
                                )
                            }
                            Tab.LIBRARY -> composable<LibraryRoute> {
                                LibraryTab(
                                    container, kind, LibraryKinds.shown(artists.supported, albums.isNotEmpty(), pending),
                                    onKind = { k ->
                                        if (k == LibraryKinds.valid(kind, kinds)) toTop.getValue(Tab.LIBRARY).tryEmit(Unit)
                                        kind = k
                                        container.listPrefs.libraryKind = k
                                    },
                                    config.signedIn, online, device, actions,
                                )
                            }
                        }
                        pages(n)
                    }
                }
            }

            AnimatedVisibility(
                visible = showPlayer && !nowPlaying.isEmpty,
                enter = slideInVertically(tween(250, easing = FastOutSlowInEasing)) { it }, exit = slideOutVertically(tween(200)) { it },
            ) {
                BackHandler { showPlayer = false }
                val named = remember(nowPlaying.artist, artists) { ArtistRules.named(nowPlaying.artist, container.artists.byName) }
                // Under the queue, TalkBack does not find the player either.
                Box(if (showQueue) Modifier.clearAndSetSemantics {} else Modifier) {
                    FullPlayer(
                        nowPlaying, container.player,
                        PlayerLinks(
                            download = nowPlaying.songId?.let(downloads::stateOf) ?: DownloadState.Absent, artists = named,
                            openContext = nowPlaying.context?.let { c -> contextRoute(c)?.let { { _ -> open(it) } } ?: libraryKind(c)?.let { { _ -> openLibrary(it) } } },
                        ),
                        actions, onQueue = { showQueue = true }, onClose = { showPlayer = false },
                    )
                }
            }
            AnimatedVisibility(
                visible = showPlayer && showQueue && !nowPlaying.isEmpty,
                enter = slideInVertically(tween(250, easing = FastOutSlowInEasing)) { it }, exit = slideOutVertically(tween(200)) { it },
            ) {
                BackHandler { showQueue = false }
                QueueSheet(nowPlaying, container.player, actions, onCleared = { undo -> container.messages.offerUndo("Queue cleared", undo) }, onClose = { showQueue = false })
            }

            AppSnackbar(
                snackbar,
                Modifier.align(Alignment.BottomCenter).let { if (showPlayer) it.navigationBarsPadding().padding(bottom = 16.dp) else it.padding(bottom = bottomHeight + SnackbarGap) },
            )
        }

        songMenu?.let { menu ->
            SongSheet(
                menu, menu.song?.let { downloads.stateOf(it.id) } ?: DownloadState.Absent,
                artists = remember(menu, artists) { ArtistRules.named(menu.artist, container.artists.byName) },
                album = remember(menu, albums) { container.stations.albumFor(menu.song?.id) },
                actions, onDismiss = { if (songMenu === menu) songMenu = null },
            )
        }
        PlaylistMenuHost(playlistMenu, playlistActions, statuses, online, actions)
        addingToPlaylist?.let { songs ->
            AddToPlaylistSheet(songs, viewModel(factory = AppViewModels.addToPlaylist(container)), onDismiss = { addingToPlaylist = null })
        }
        if (creating) NewPlaylistDialog(
            onCreate = { name, visibility -> creating = false; playlistActions.create(name, visibility) { actions.openPlaylist(it) } },
            onDismiss = { creating = false },
        )
        removing?.let { song ->
            val holding = device.playlistsHolding(song.songId)
            ConfirmDialog(
                "Remove this download?",
                "“${song.title.ifBlank { song.displayName }}” will be deleted from ${MediaStoreAudio.RELATIVE_PATH}. It stays in the library and can be downloaded again." +
                    if (holding.isEmpty()) "" else "\n\nIt is in the downloaded playlist ${holding.joinToString { "“$it”" }}, which will download it again. " +
                        "Turn that playlist's Download off to keep it off this phone.",
                "Remove", destructive = true,
                onConfirm = { removing = null; device.delete(song, platform::deleteWithConsent) }, onDismiss = { removing = null },
            )
        }
        reportDialog?.let { d -> ReportDialog(d.song, d.current, d.busy, d.error, onSubmit = appVm::submitReport, onDismiss = appVm::dismissReport) }
        reportDetails?.let { (song, list) ->
            // Live: if a report is withdrawn while it is open, show what is left.
            ReportDetailsDialog(song, reports[song.id] ?: list, onDismiss = appVm::hideReportDetails)
        }
    }
}

/** The page a context is ("Playing from ..."), if it has one of its own. */
private fun contextRoute(context: PlayContext): Any? = when (context.type) {
    ContextType.PLAYLIST -> PlaylistRoute(context.id)
    ContextType.ARTIST -> ArtistRoute(context.id)
    ContextType.ALBUM -> AlbumRoute(context.id)
    ContextType.RADIO -> RadioRoute
    else -> null
}

/** ... or the Library kind it is. */
private fun libraryKind(context: PlayContext): String? = when (context.type) {
    ContextType.LIBRARY, ContextType.RECENT -> LibraryKinds.SONGS
    ContextType.DOWNLOADS -> LibraryKinds.DOWNLOADS
    else -> null
}

/** Back to a tab's own page. Does nothing for a tab that was not opened yet. */
private fun NavHostController.toRoot() {
    while (previousBackStackEntry != null && popBackStack()) Unit
}
