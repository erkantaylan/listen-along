// Full-player controls. Playback itself is player.ts; every listener plays at
// their own pace, and the server only learns what each listener is playing
// (listener:now-playing, presence:now-playing). Listening along with another
// user is listen-along.ts.
import { state, elements, STORAGE_KEYS, storageSet } from '../shared/state.ts';
import { escapeHtml, showToast, syncRangeFill, t } from '../shared/ui.ts';
import { NOTE_SVG, songCover } from '../shared/covers.ts';
import { player } from './player.ts';
import { refreshPlayerBar } from './player-bar.ts';
import { clearFailureFor } from './playback-failures.ts';
import { viewedQueue } from '../features/queue/queue-sort.ts';
import type { RepeatMode } from './player-queue.ts';
import type { DownloadProgressPayload, DownloadStatusPayload, Track, UsersUpdatedPayload } from '../shared/types.ts';

// These are imported lazily to avoid circular deps with queue.ts
let _updateQueue: (() => void) | undefined, _updateListeners: (() => void) | undefined;
export function _setQueueFns(updateQueue: () => void, updateListeners: () => void): void {
  _updateQueue = updateQueue;
  _updateListeners = updateListeners;
}

export function handleDownloadStatus(data: DownloadStatusPayload): void {
  state.downloadStatus[data.url] = { status: data.status, percent: data.percent || 0, error: data.error };
  if (data.status === 'ready') clearFailureFor(data.url); // it reached the library: worth playing again
  if (_updateQueue) _updateQueue();
}

export function handleDownloadProgress(data: DownloadProgressPayload): void {
  if (state.downloadStatus[data.url]) { state.downloadStatus[data.url].percent = data.percent; }
  else { state.downloadStatus[data.url] = { status: 'downloading', percent: data.percent }; }
  updateQueueProgress(data.url, data.percent);
}

// users:updated for the playlist on screen refreshes its listener list.
export function handleUsersUpdated(data: UsersUpdatedPayload): void {
  const playlistId = data.playlistId || state.playlistId;
  const users = data.users || [];
  if (playlistId !== state.playlistId) return;
  state.listeners = users;
  if (_updateListeners) _updateListeners();
  if (_updateQueue) _updateQueue();
}

// The playlist page's queue as a player context.
export function viewedContext(): { playlistId: string | null; name: string | null } {
  return { playlistId: state.playlistId, name: state.playlistName };
}

// Start the playlist on screen from its first song (shuffle, when on, takes over
// from the next one). Songs waiting as requests are not in the queue.
export function playViewedFromTop(): void {
  if (state.queue.length) player.playFrom(viewedContext(), viewedQueue(), 0);
  else showToast(t('landing.emptyPlaylist', 'This playlist has no songs yet'), 'info');
}

export function updateQueueProgress(url: string, percent: number): void {
  const queueItems = elements.queueList.querySelectorAll<HTMLElement>('.queue-item');
  for (const item of queueItems) {
    const progressBar = item.querySelector<HTMLElement>('.queue-item-progress-bar');
    if (progressBar && item.dataset.url === url) {
      progressBar.style.width = `${percent}%`;
      const percentText = item.querySelector('.queue-item-percent');
      if (percentText) percentText.textContent = `${percent}%`;
      break;
    }
  }
}

export function cycleRepeatMode(): void {
  const cycle: Record<RepeatMode, RepeatMode> = { 'off': 'all', 'all': 'one', 'one': 'off' };
  const newRepeat = cycle[state.repeatMode] || 'off';
  state.repeatMode = newRepeat;
  storageSet(STORAGE_KEYS.REPEAT_MODE, newRepeat);
  player.repeatChanged();
  updatePlaybackModeUI();
}

export function toggleShuffle(): void {
  const newShuffle = !state.isShuffleEnabled;
  state.isShuffleEnabled = newShuffle;
  storageSet(STORAGE_KEYS.SHUFFLE_ENABLED, String(newShuffle));
  player.setShuffle(newShuffle);
  updatePlaybackModeUI();
}

// Full-player buttons. With nothing loaded, Play starts the songs added by hand,
// else the playlist on screen.
export function togglePlayback(): void {
  if (player.track) { player.toggle(); return; }
  if (player.upcoming(0).manual.length) { player.next(); return; }
  if (state.viewPlay) { state.viewPlay(); return; }
  if (state.playlistId && state.queue.length) player.playFrom(viewedContext(), viewedQueue(), 0);
}

export function playPrevious(): void { player.previous(); }

export function playNext(): void { player.next(); }

export function seekTo(): void {
  const percent = Number(elements.progressBar.value);
  if (player.duration) player.seek((percent / 100) * player.duration);
}

// Player bar readout for the loaded track (or the empty state); the
// "artist · from" line and the enabled controls are player-bar.ts.
export function updateNowPlaying(track: Track | null | undefined): void {
  if (!track) { resetNowPlaying(); refreshPlayerBar(); return; }
  // The cover (covers.ts): the note on the artist's colour, the picture over it.
  const cover = songCover(track);
  elements.albumArt.className = `app-thumb album-art${cover.colour ? ` cover-${cover.colour}` : ''}`;
  elements.albumArt.innerHTML = NOTE_SVG + (cover.src ? `<img src="${escapeHtml(cover.src)}" alt="" referrerpolicy="no-referrer">` : '');
  refreshPlayerBar();
}

function resetNowPlaying(): void {
  elements.progressBar.value = String(0);
  syncRangeFill(elements.progressBar);
  elements.currentTime.textContent = '0:00';
  elements.duration.textContent = '0:00';
  elements.albumArt.className = 'app-thumb album-art';
  elements.albumArt.innerHTML = NOTE_SVG;
}


/** A play button's glyph and label: play, or pause while something sounds. */
export function paintPlayIcon(btn: HTMLElement, playing: boolean): void {
  (btn.querySelector('svg') as SVGSVGElement).innerHTML = playing ? '<path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/>' : '<path d="M8 5v14l11-7z"/>';
  const label = playing ? t('player.pause', 'Pause') : t('player.play', 'Play');
  btn.setAttribute('aria-label', label);
  btn.title = label;
}

export function updatePlayButton(): void {
  paintPlayIcon(elements.playBtn, player.isPlaying);
}

const REPEAT_PATH = 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z';
/** The repeat button's icon and label for a mode (the bar's and the full player's). */
export function repeatLook(mode: RepeatMode): { icon: string; label: string } {
  const one = mode === 'one' ? '<text x="12" y="15.5" text-anchor="middle" font-size="9" font-weight="700" fill="currentColor">1</text>' : '';
  return {
    icon: `<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="${REPEAT_PATH}"/>${one}</svg>`,
    label: mode === 'all' ? t('player.repeatAll', 'Repeat all') : mode === 'one' ? t('player.repeatOne', 'Repeat one') : t('player.repeatOff', 'Repeat off'),
  };
}

export function updatePlaybackModeUI(): void {
  const repeatBtn = elements.repeatBtn;
  const look = repeatLook(state.repeatMode);
  repeatBtn.classList.toggle('active', state.repeatMode !== 'off');
  repeatBtn.innerHTML = look.icon;
  repeatBtn.setAttribute('aria-label', look.label);
  repeatBtn.title = look.label;
  const shuffle = state.isShuffleEnabled ? t('player.shuffleOn', 'Shuffle on') : t('player.shuffleOff', 'Shuffle off');
  for (const btn of document.querySelectorAll<HTMLButtonElement>('#shuffle-btn, [data-shuffle]')) {
    btn.classList.toggle('active', state.isShuffleEnabled);
    btn.setAttribute('aria-pressed', String(state.isShuffleEnabled));
    btn.setAttribute('aria-label', shuffle);
    btn.title = shuffle;
  }
}
