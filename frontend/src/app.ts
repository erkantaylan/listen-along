// Listen-Along Frontend — Entry point and orchestrator (served as /app.js)
import { state, elements, auth, socket, STORAGE_KEYS, viewActivators, setSocket, storageSet } from './shared/state.ts';
import { showView, showToast, setupCovers, setupLanguageSelector, setupAppMeta, t, setupRangeFill, navigateTo } from './shared/ui.ts';
import { setupAudioPlayer } from './shared/audio.ts';
import { player, setupPlayer } from './player/player.ts';
import { setupPlaybackFailures } from './player/playback-failures.ts';
import { setupPlayerBar, setupPlayerBarControls, refreshPlayerBar, setResume } from './player/player-bar.ts';
import { setupFullPlayer } from './player/full-player.ts';
import { setupOverlays } from './shared/overlay-history.ts';
import { setupSpeed } from './player/speed.ts';
import { setupSoundPanel } from './player/sound-panel.ts';
import { setupSleepTimer } from './player/sleep-timer.ts';
import { setupAudioGraph } from './player/audio-graph.ts';
import { setupSkipSilence, forgetSilence } from './player/skip-silence.ts';
import { checkAuth, setupLoginView, showPendingCard, setupProfilePage, loadProfilePage } from './features/account/auth.ts';
import { setupSocial, applySocialRoute, toggleSocial, refreshPeople, reportNowPlaying as reportPresence } from './features/social/social.ts';
import type { SocialOptions } from './features/social/social.ts';
import { setupListenAlong, listenAlongWith, isListeningWith, stopListenAlong, onListenChange } from './features/social/listen-along.ts';
import { checkUrlForDashboard, dashboardJoinPlaylist, dashboardRemovePlaylist, dashboardApproveUser, dashboardRejectUser } from './features/admin/dashboard.ts';
import { setupLibraryPage, openLibraryPage, closeLibraryPage, isLibraryOpen, showLibraryRoute, handleLibraryUpdated, handleRequestsUpdated } from './features/library/library.ts';
import { handleJobUpdate, handleWorkersUpdate } from './features/library/jobs.ts';
import { loadReports } from './features/library/song-reports.ts';
import { parseRoute, legacyRedirect } from './router.ts';
import { openNewPlaylistDialog } from './features/playlists/new-playlist.ts';
import { setupSidebar } from './features/playlists/sidebar.ts';
import { setupAppPage } from './features/account/app-page.ts';
import { setupRadio, openRadioPage, closeRadioPage, handleRadioLibraryUpdated, refreshRadio, playRadioFromTop } from './features/radio/radio.ts';
import { setupArtists, openArtistsPage, closeArtistsPage, handleArtistsLibraryUpdated } from './features/artists/artists.ts';
import { setupArtistPage, openArtistPage, closeArtistPage, handleArtistLibraryUpdated, playArtistFromTop } from './features/artists/artist-page.ts';
import { setupHome, handleHomeLibraryUpdated } from './features/home/home.ts';
import { setupLibraryChips } from './features/library/library-chips.ts';
import { getAlbum, handleAlbumsLibraryUpdated, onAlbums, preloadAlbums } from './features/library/album-store.ts';
import { playAlbumFromTop } from './features/library/albums.ts';
import { artistByKey, onArtists } from './features/artists/artists.ts';
import { onRecents, recents, resolveContexts, setupRecents } from './shared/recents.ts';
import { setupRecentPlays } from './player/recent-plays.ts';
import { setupRowDoubleClick } from './shared/row-double-click.ts';
import { getPlaylists, onPlaylists, scheduleReload } from './features/playlists/playlist-store.ts';
import { scheduleFolderReload } from './features/playlists/folder-store.ts';
import { sharePlaylist, handlePlaylistCreated, handlePlaylistJoined, handlePlaylistNotFound, handlePlaylistError, handlePlaylistRenamed, handlePlaylistUpdated, openPlaylistHeaderMenu, handleUserJoined, handleUserLeft, handlePlaylistClosed, joinPlaylistFromCard, playlistTitle, updatePinButton, togglePin, quickPlayPlaylist, togglePlaylistPlayback, openPlaylistPage, closePlaylistPage, syncMembership, resyncMembership, reportNowPlaying } from './features/playlists/playlist.ts';
import { handleDownloadStatus, handleDownloadProgress, handleUsersUpdated, cycleRepeatMode, toggleShuffle, togglePlayback, playPrevious, playNext, seekTo, updatePlayButton, updatePlaybackModeUI, updateNowPlaying, _setQueueFns } from './player/playback.ts';
import { closePickDialog } from './features/picker/pick-dialog.ts';
import { setupSearch, openSearchPage, closeSearchPage, searchRouteChanged, handleSearchLibraryUpdated } from './features/search/search.ts';
import { handleQueueUpdated, handleSongAdded, removeSong, cancelPlaylistDownload, moveSongUp, moveSongDown, playSongAt, setupQueueInteractions, setupQueueSearch, updateQueue, updateListeners, resetPlaylistUI, openSource, copySourceUrl } from './features/queue/queue.ts';

// Wire up cross-module dependencies
_setQueueFns(updateQueue, updateListeners);

// Register profile view activator
viewActivators.profile = () => { loadProfilePage(); };

// Socket.IO Setup
// Never giving up: a deploy may take longer than a few tries, and a tab that stopped
// trying looks fine but hears of nothing until it is reloaded.
const SOCKET_OPTIONS = { reconnection: true, reconnectionDelay: 1000, reconnectionDelayMax: 10000 };

function setupSocket(): void {
  const sock = io(SOCKET_OPTIONS);
  setSocket(sock);
  // Global chat + people panel, and now-playing reports from the player.
  setupSocial(sock, {
    name: auth.user && auth.user.name,
    emoji: auth.user && auth.user.emoji,
    reportPlayback: true,
    activity: true,
    queue: true,
    listenAlong: listenAlongWith,
    isListeningWith,
    stopListening: stopListenAlong,
  });
  // Listen along with another user (people panel -> listen-along.ts).
  setupListenAlong(sock, { report: reportPresence });
  onListenChange(refreshPeople);

  // We need to re-import socket after setSocket to get the live binding
  import('./shared/state.ts').then(mod => {
    const s = mod.socket;

    // Events emitted before the first connect are buffered; after a reconnect
    // the server has forgotten this socket, so ask for everything again.
    let connectedBefore = false;
    s.on('connect', () => {
      console.log('Connected to server');
      if (connectedBefore) { showToast(t('toast.reconnected', 'Reconnected!'), 'success'); resyncMembership(); loadReports(); scheduleReload(0); scheduleFolderReload(0); refreshRadio(); handleArtistsLibraryUpdated(); handleArtistLibraryUpdated(); handleAlbumsLibraryUpdated(); handleHomeLibraryUpdated(); }
      connectedBefore = true;
    });
    s.on('disconnect', () => { console.log('Disconnected from server'); showToast(t('toast.connectionLost', 'Connection lost. Reconnecting...'), 'error'); });

    // Playlist Events (playlist:* on the wire)
    s.on('playlist:created', (data) => handlePlaylistCreated(data, updatePinButton));
    s.on('playlist:joined', (data) => handlePlaylistJoined(data, updatePinButton, updateListeners, updateQueue));
    s.on('playlist:not-found', handlePlaylistNotFound);
    s.on('playlist:error', handlePlaylistError);
    s.on('playlist:user-joined', (data) => handleUserJoined(data, updateListeners));
    s.on('playlist:user-left', (data) => handleUserLeft(data, updateListeners));
    s.on('playlist:closed', (data) => { if ((data.playlistId || state.playlistId) === state.playlistId) closeLibraryPage(); handlePlaylistClosed(data, resetPlaylistPage); });
    s.on('playlist:renamed', handlePlaylistRenamed);
    s.on('playlist:updated', handlePlaylistUpdated);
    // The list changed somewhere: refetch it (sidebar, landing rows, pin button).
    s.on('playlists:changed', () => { scheduleReload(); scheduleFolderReload(); });

    // Queue Events
    s.on('queue:update', (data) => { handleQueueUpdated(data); scheduleReload(1000); });
    s.on('queue:song-added', handleSongAdded);
    s.on('queue:error', (data) => showToast(data.message, 'error'));
    s.on('queue:adding', (data) => showToast(data.status, 'info'));
    s.on('queue:requested', (data) => showToast(data.message, 'info'));
    s.on('request:fulfilled', (data) => showToast(data.message, 'success'));

    // Library Events
    s.on('library:updated', handleLibraryUpdated);
    s.on('library:updated', handleRadioLibraryUpdated);
    s.on('library:updated', handleArtistsLibraryUpdated);
    s.on('library:updated', handleArtistLibraryUpdated);
    s.on('library:updated', handleSearchLibraryUpdated);
    s.on('library:updated', handleAlbumsLibraryUpdated);
    s.on('library:updated', handleHomeLibraryUpdated);
    // A replaced file has new silence numbers (skip silence).
    s.on('library:updated', (data) => { if (data && 'replaced' in data) forgetSilence(); });
    s.on('requests:updated', handleRequestsUpdated);
    // Download jobs (Download tab) and downloaders online.
    s.on('jobs:update', handleJobUpdate);
    s.on('workers:update', handleWorkersUpdate);

    // Download Events
    s.on('download:status', handleDownloadStatus);
    s.on('download:progress', handleDownloadProgress);

    // Mode Events
    s.on('users:updated', handleUsersUpdated);
  });
}

// Event Listeners Setup
function setupEventListeners(): void {
  elements.newPlaylistBtn.addEventListener('click', () => openNewPlaylistDialog(elements.newPlaylistBtn));
  if (elements.playlistMenuBtn) elements.playlistMenuBtn.addEventListener('click', openPlaylistHeaderMenu);
  setupHome({ newPlaylist: openNewPlaylistDialog });

  // Back only navigates: playback and the playback context are untouched.
  elements.backBtn.addEventListener('click', () => navigateTo('/'));
  elements.shareBtn.addEventListener('click', sharePlaylist);
  if (elements.pinBtn) elements.pinBtn.addEventListener('click', togglePin);

  // Playback Controls
  elements.playBtn.addEventListener('click', togglePlayback);
  elements.prevBtn.addEventListener('click', playPrevious);
  elements.nextBtn.addEventListener('click', playNext);
  elements.repeatBtn.addEventListener('click', cycleRepeatMode);
  // The bar's shuffle, and the one in a page's header: the same switch.
  for (const btn of document.querySelectorAll('#shuffle-btn, [data-shuffle]')) btn.addEventListener('click', toggleShuffle);
  // The stored repeat / shuffle (or the default, Replay list) from the start.
  updatePlaybackModeUI();
  elements.progressBar.addEventListener('input', seekTo);

  // The sidebar's "Library & Downloads" (over the playlist on screen, if any; the
  // phone's tab is home.ts). A modified click opens a tab.
  document.getElementById('plnav-nav-library')?.addEventListener('click', (e) => {
    if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    if (!isLibraryOpen()) openLibraryPage('library');
  });
  document.getElementById('places-friends')?.addEventListener('click', (e) => {
    if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    if (parseRoute(window.location.pathname).view !== 'social') toggleSocial();
  });
  setupLibraryPage();

  setupQueueInteractions();
  setupQueueSearch();

  if (elements.pdlCancel) elements.pdlCancel.addEventListener('click', cancelPlaylistDownload);

  // Browser navigation
  window.addEventListener('popstate', applyRoute);
}

// Switching or leaving a playlist page: clear its lists.
function resetPlaylistPage(): void {
  resetPlaylistUI();
}

type ViewElement = 'landingView' | 'playlistView' | 'profileView' | 'radioView' | 'appView' | 'artistsView' | 'artistView' | 'searchView';
const routeViews: Record<string, ViewElement> = { landing: 'landingView', playlist: 'playlistView', profile: 'profileView', radio: 'radioView', app: 'appView', artists: 'artistsView', artist: 'artistView', search: 'searchView' };
// The path applyRoute last showed (an artist page's back button returns to /artists from there).
let lastPath: string | null = null;
function isViewActive(view: string): boolean {
  const el = elements[routeViews[view]] as HTMLElement | undefined;
  return !!el && el.classList.contains('active');
}

// Make the UI match the address bar (see router.ts for the URL scheme). Runs
// on load and on Back/Forward; in-app navigation pushes the URL itself.
function applyRoute(): void {
  // A choice left open belongs to the page that was left.
  closePickDialog();
  // Old /lobby/<id> links (bookmarks, history entries) become /playlist/<id>.
  const moved = legacyRedirect(window.location.pathname, window.location.search);
  if (moved) history.replaceState(history.state, '', moved);
  const route = parseRoute(window.location.pathname, window.location.search);
  if (route.view === 'dashboard') { window.location.reload(); return; }
  applySocialRoute(route.view === 'social');
  if (route.view !== 'radio') closeRadioPage();
  if (route.view !== 'artists') closeArtistsPage();
  if (route.view !== 'artist') closeArtistPage();
  if (route.view !== 'search') closeSearchPage();
  searchRouteChanged(route);
  if (route.view === 'social') {
    // Phones: the Social view covers the page; desktop: the sidebar over the
    // landing page (a playlist page under it would be left anyway).
    closePlaylistPage(resetPlaylistPage);
    if (!isViewActive('landing') && !isViewActive('profile')) showView('landing');
  } else if (route.playlistId) {
    // The playlist view (#playlist-view) shows once playlist:joined arrives.
    if (route.playlistId !== state.playlistId) openPlaylistPage(route.playlistId, resetPlaylistPage);
  } else {
    closePlaylistPage(resetPlaylistPage);
    if (!isViewActive(route.view)) showView(route.view);
    if (route.view === 'radio') openRadioPage();
    if (route.view === 'artists') openArtistsPage();
    // parseRoute sets artistKey on the artist view and searchQuery on the search view.
    if (route.view === 'artist') openArtistPage(route.artistKey as string, { from: lastPath });
    if (route.view === 'search') openSearchPage(route.searchQuery as string, { from: lastPath });
  }
  lastPath = window.location.pathname.replace(/\/+$/, '') || '/';
  refreshPlayerBar();
  if (route.library) showLibraryRoute(route.library);
  else if (isLibraryOpen()) closeLibraryPage();
}

// Initialize Application
async function init(): Promise<void> {
  setupCovers();
  if (window.i18n) { await window.i18n.init(); setupLanguageSelector(updateQueue, updateListeners); }
  setupAppMeta();
  setupPlayerBar();
  if (checkUrlForDashboard(initDashboardSocial)) return;
  await setupLoginView();
  const authData = await checkAuth();
  if (!authData.authenticated) { showView('login'); return; }
  if (authData.user && authData.user.status === 'pending') {
    // /app works before approval: the app can be installed, a token has to wait.
    if (parseRoute(window.location.pathname).view === 'app') { setupAppPage(); showView('app'); initPendingSocial(); return; }
    showPendingCard(); showView('login'); initPendingSocial(); return;
  }
  if (authData.user && authData.user.status === 'denied') {
    showPendingCard();
    const pendingTitle = document.querySelector('.pending-title');
    const pendingMsg = document.querySelector('.pending-message');
    if (pendingTitle) pendingTitle.textContent = t('pending.unavailableTitle', 'Access unavailable');
    if (pendingMsg) pendingMsg.textContent = t('pending.unavailable', 'This is a private application. If you believe you should have access, contact the administrator directly.');
    showView('login');
    return;
  }
  initAuthenticatedApp();
}

// Pending users can already use the global chat (and see who is around),
// nothing else: a socket for the social panel only.
function initPendingSocial(): void {
  initSocialOnly();
  const btn = document.getElementById('pending-chat-btn');
  if (btn) { btn.hidden = false; btn.addEventListener('click', toggleSocial); }
}

function initSocialOnly(opts: Partial<SocialOptions> = {}): void {
  const sock = io(SOCKET_OPTIONS);
  setupSocial(sock, { name: auth.user && auth.user.name, emoji: auth.user && auth.user.emoji, ...opts });
  const sync = () => applySocialRoute(parseRoute(window.location.pathname).view === 'social');
  window.addEventListener('popstate', sync);
  sync();
}

// /dashboard has no player or playlists of its own, but whoever is also signed
// in to the app keeps the chat and people panel here. (The admin login alone is
// not an account: no panel.)
let dashboardSocialStarted = false;
async function initDashboardSocial(): Promise<void> {
  if (dashboardSocialStarted) return;
  dashboardSocialStarted = true;
  const authData = await checkAuth().catch(() => null);
  const status = authData && authData.authenticated && authData.user && authData.user.status;
  if (status !== 'approved' && status !== 'pending') return;
  initSocialOnly({ noListenHint: t('social.cardListenInApp', 'Open the app to listen along.'), activity: status === 'approved' });
}

function initAuthenticatedApp(): void {
  // Old account-link redirects land on /#profile.
  if (window.location.hash === '#profile') history.replaceState(null, '', '/profile');
  const moved = legacyRedirect(window.location.pathname, window.location.search);
  if (moved) history.replaceState(null, '', moved);
  const route = parseRoute(window.location.pathname, window.location.search);
  setupOverlays();
  setupRecents((auth.user && auth.user.id) || 'dev');
  setupSidebar();
  setupAppPage();
  const ownView = ['profile', 'radio', 'app', 'artists', 'artist', 'search'].includes(route.view);
  showView(ownView ? route.view : 'landing');
  setupSocket();
  setupEventListeners();
  setupProfilePage();
  applyRoute();
  setupRangeFill();
  setupAudioPlayer();
  setupPlayer();
  setupPlaybackFailures();
  setupPlayerBarControls();
  setupFullPlayer();
  // The listener's own sound settings (sound panel): speed, the sleep timer,
  // the equalizer and the volume boost, skip silence.
  setupSpeed();
  setupSleepTimer();
  setupAudioGraph();
  setupSkipSilence();
  setupSoundPanel();
  setupRadio();
  setupArtists({ play: playArtistFromTop });
  setupArtistPage();
  setupSearch();
  setupLibraryChips();
  preloadAlbums();
  setupRecentPlays();
  setupResume();
  setupRowDoubleClick((rowId) => {
    // Every row the gesture knows carries an id (row-double-click.ts ROWS).
    const id = rowId as string;
    if (id === 'radio') playRadioFromTop();
    else if (id.startsWith('artist:')) playArtistFromTop(id.slice('artist:'.length));
    else quickPlayPlaylist(id);
  });
  // Songs marked "needs replacement" (badges everywhere; song-reports.ts).
  loadReports();
  // The full player and the playlist page follow the app-wide player.
  player.on('state', updatePlayButton);
  player.on('track', (track) => {
    updateNowPlaying(track);
    updateQueue();
    reportNowPlaying();
  });
  // Starting a song in another playlist moves the server membership there.
  player.on('context', () => syncMembership());

  if (auth.authenticated && auth.user) {
    if (auth.user.name) { state.username = auth.user.name; storageSet(STORAGE_KEYS.USERNAME, auth.user.name); }
    if (auth.user.emoji) { state.emoji = auth.user.emoji; storageSet(STORAGE_KEYS.EMOJI, auth.user.emoji); }
  }
}

// "Resume <name>" in the empty player bar: the newest of Jump back in that exists.
function setupResume(): void {
  setResume(() => {
    const live = { playlists: getPlaylists(), artists: recents().contexts.flatMap((c) => (c.type === 'artist' && artistByKey(c.id)) || []), albums: recents().contexts.flatMap((c) => (c.type === 'album' && getAlbum(c.id)) || []) };
    const last = resolveContexts(recents().contexts, live)[0];
    if (!last) return null;
    if (last.type === 'playlist') return { name: playlistTitle(last.item.name, last.item.id), play: () => quickPlayPlaylist(last.item.id) };
    if (last.type === 'artist') return { name: last.item.name, play: () => playArtistFromTop(last.item.key) };
    if (last.type === 'album') return { name: last.item.name, play: () => playAlbumFromTop(last.item.key) };
    return { name: t('radio.title', 'Radio'), play: playRadioFromTop };
  });
  for (const on of [onPlaylists, onArtists, onAlbums, onRecents]) on(refreshPlayerBar);
}

// Expose API for inline onclick handlers
declare global {
  interface Window {
    app: {
      removeSong: typeof removeSong;
      moveSongUp: typeof moveSongUp;
      moveSongDown: typeof moveSongDown;
      playSongAt: typeof playSongAt;
      openSource: typeof openSource;
      copySourceUrl: typeof copySourceUrl;
      joinPlaylistFromCard: typeof joinPlaylistFromCard;
      quickPlayPlaylist: typeof quickPlayPlaylist;
      togglePlaylistPlayback: typeof togglePlaylistPlayback;
      playRadio: () => void;
      newPlaylist: (btn: HTMLElement | null) => void;
    };
    dashboardJoinPlaylist: typeof dashboardJoinPlaylist;
    dashboardRemovePlaylist: typeof dashboardRemovePlaylist;
    dashboardApproveUser: typeof dashboardApproveUser;
    dashboardRejectUser: typeof dashboardRejectUser;
  }
}
window.app = {
  removeSong, moveSongUp, moveSongDown, playSongAt,
  openSource, copySourceUrl,
  // Keys named in generated HTML (playlist.ts onclick="window.app.…").
  joinPlaylistFromCard,
  quickPlayPlaylist, togglePlaylistPlayback,
  playRadio: () => playRadioFromTop(),
  newPlaylist: (btn: HTMLElement | null) => openNewPlaylistDialog(btn)
};
window.dashboardJoinPlaylist = dashboardJoinPlaylist;
window.dashboardRemovePlaylist = dashboardRemovePlaylist;
window.dashboardApproveUser = dashboardApproveUser;
window.dashboardRejectUser = dashboardRejectUser;

// Initialize on DOM ready
if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', init);
} else {
  init();
}
