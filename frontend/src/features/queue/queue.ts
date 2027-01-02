// The playlist page: its song table (search, sort, play), edit mode's moves and
// removals, and saving its files.
import { state, elements, socket } from '../../shared/state.ts';
import { showToast, escapeHtml, getInitials, formatDuration, t, tf } from '../../shared/ui.ts';
import { playViewedFromTop, viewedContext } from '../../player/playback.ts';
import { refreshLibraryAddButtons } from '../library/library.ts';
import { player } from '../../player/player.ts';
import { refreshPlayerBar } from '../../player/player-bar.ts';
import { bindSongMenu, songMenuButtonHtml, reportIconHtml, reportsFor, onReportsChange } from '../library/song-reports.ts';
import { bindSongTable, emptyRowHtml, paintPlaying, skeletonListHtml, songHeadHtml, songRowHtml } from '../library/song-table.ts';
import { onArtistIndex } from '../artists/artist-credit.ts';
import { isUnplayable, unplayableBadgeHtml, onFailuresChange } from '../../player/playback-failures.ts';
import { addedByLabel, addedDateLabel, songParts } from './queue-format.ts';
import { inShownOrder, saveSort, sortOf, sortQueue } from './queue-sort.ts';
import { CUSTOM, cycleSort, matchesWords, wordsOf } from '../../shared/song-sort.ts';
import type { Sort, SortKey } from '../../shared/song-sort.ts';
import { foldText } from '../playlists/playlist-filter.ts';
import { createListTools, noMatchHtml } from '../../shared/list-tools.ts';
import type { ListTools } from '../../shared/list-tools.ts';
import { BAR_HEIGHT, setupPageBar, syncPlayButtons } from '../../shared/page-head.ts';
import { playlistStats, lengthParts } from '../playlists/playlist-stats.ts';
import { createVirtualList } from '../../shared/virtual-list.ts';
import { isEditMode, setEditMode, onEditModeChange, isDragging, bindDragReorder } from './queue-edit.ts';
import { canRemoveFromPlaylist } from '../library/song-menu-rules.ts';
import { confirmDialog } from '../playlists/playlist-actions.ts';
import { byId, maybeById } from '../../shared/dom.ts';
import type { DownloadState } from '../../shared/state.ts';
import type { VirtualList } from '../../shared/virtual-list.ts';
import type { StatsSong } from '../playlists/playlist-stats.ts';
import type { QueueEntry, QueueSongAddedPayload, QueueUpdatePayload, Track } from '../../shared/types.ts';

// queue:update arrives for the playlist on screen and for the playlist being played
// from (the socket stays in that one); they may be the same playlist.
// `queue` is an older name for `songs`; the server sends only `songs`.
export function handleQueueUpdated(data: QueueUpdatePayload & { queue?: QueueEntry[] }) {
  const songs = data.songs || data.queue || [];
  // The list being played from keeps the order it was started in (its page's sort).
  player.updateQueue(data.playlistId, inShownOrder(data.playlistId, songs));
  if (data.playlistId && data.playlistId !== state.playlistId) return;
  // This list is about to be out of date: the send below brings the final one.
  if (pendingMove) return;
  state.queue = songs;
  state.queuePlaylistId = state.playlistId;
  updateQueue();
  // Quick play: start this playlist from the top.
  if (state.autoplayPlaylistId && state.autoplayPlaylistId === (data.playlistId || state.playlistId)) {
    state.autoplayPlaylistId = null;
    playViewedFromTop();
  }
}

export function handleSongAdded(data: QueueSongAddedPayload) {
  if (data.playlistId && data.playlistId !== state.playlistId) return;
  state.queue.push(data.song);
  updateQueue();
  showToast(t('queue.added', 'Added “{title}”', { title: data.song.title }).replace('{title}', data.song.title), 'success');
}

// Remove a song (edit mode, or the song menu). Shown gone at once; the toast offers Undo, which
// asks the server to put it back where it was (queue:restore, within a minute).
export function removeSong(index: number) {
  const song = state.queue[index];
  if (!song) return;
  // The queue's songs are on screen only on a playlist page, so there is a playlist id.
  const playlistId = state.playlistId as string;
  socket.emit('queue:remove', { playlistId, songId: song.id });
  const next = rowAfter(index);
  state.queue = state.queue.filter((s) => s.id !== song.id);
  updateQueue({ anchor: false });
  if (next) focusRow(next.id, '.queue-item-remove');
  showToast(t('queue.removed', `Removed "${song.title}"`, { title: song.title }), 'info', {
    duration: 6000,
    action: { label: t('queue.undo', 'Undo'), onClick: () => socket.emit('queue:restore', { playlistId, songId: song.id }) },
  });
}

// From the song menu: the list may have changed while it was open.
function removeSongById(songId: string, playlistId: string | null) {
  if (!state.canEdit || state.playlistId !== playlistId) return;
  const index = state.queue.findIndex((s) => s.id === songId);
  if (index >= 0) removeSong(index);
}

function rowAfter(index: number) {
  return state.queue[index + 1] || state.queue[index - 1] || null;
}

/** ⋮ in edit mode: everything goes, for everyone, so it asks. */
export async function clearQueue(returnFocus: HTMLElement | null = null) {
  if (!state.queue.length) return;
  const playlistId = state.playlistId;
  const yes = await confirmDialog({
    title: t('queue.clearTitle', 'Remove every song?'),
    message: t('queue.clearMessage', 'All songs leave this playlist, for everyone. The songs stay in the library.'),
    confirmLabel: t('queue.clearConfirm', 'Remove all'),
    danger: true,
    returnFocus,
  });
  if (!yes || state.playlistId !== playlistId) return;
  socket.emit('queue:clear', { playlistId: state.playlistId as string });
}

// --- Playlist download (to device) ---------------------------------------
// Downloads every queued song to the user's device, ONE AT A TIME. The
// server already has the audio cached on disk, so this just pulls each file
// over; doing it sequentially (await per song) is the concurrency control —
// it never kicks off 100 transfers at once. Files land in the device's
// Downloads folder where apps like VLC can pick them up.

let playlistDownloadActive = false;
let playlistDownloadController: AbortController | null = null;

function padNum(n: number, width: number) {
  let s = String(n);
  while (s.length < width) s = '0' + s;
  return s;
}

// Make a title safe to use as a filename (client side; the server also sets
// a Content-Disposition fallback for direct hits).
function safeFileName(title: string | null | undefined) {
  return String(title || 'audio')
    .replace(/[\/\\?%*:|"<>]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 120) || 'audio';
}

function showDownloadProgress(done: number, total: number, title: string) {
  const el = elements.playlistDownloadProgress;
  if (!el) return;
  el.hidden = false;
  if (elements.pdlLabel) elements.pdlLabel.textContent = tf('saveFiles.progress', 'Downloading {done}/{total}: {title}', { done, total, title: title || '' }).trim();
  if (elements.pdlBarFill) elements.pdlBarFill.style.width = `${Math.round((done / total) * 100)}%`;
}

function hideDownloadProgress() {
  const el = elements.playlistDownloadProgress;
  if (el) el.hidden = true;
  if (elements.pdlBarFill) elements.pdlBarFill.style.width = '0%';
}

export function cancelPlaylistDownload() {
  if (!playlistDownloadActive) return;
  playlistDownloadActive = false;
  if (playlistDownloadController) playlistDownloadController.abort();
}

// File extension for a downloaded song. Library uploads are AAC m4a
// (audio/mp4) or Opus (.opus, served as audio/ogg); migrated legacy cache files
// are mp3. The server's file name (Content-Disposition) knows best; the
// Content-Type is the fallback.
const AUDIO_EXTENSIONS: Record<string, string> = { 'audio/mp4': 'm4a', 'audio/x-m4a': 'm4a', 'audio/m4a': 'm4a', 'audio/aac': 'm4a', 'audio/mpeg': 'mp3', 'audio/webm': 'webm', 'audio/ogg': 'ogg', 'audio/opus': 'opus', 'audio/wav': 'wav', 'audio/x-wav': 'wav' };
function audioExtension(contentType: string, disposition: string | null) {
  const named = /filename="[^"]*\.([a-z0-9]{2,5})"/i.exec(String(disposition || ''));
  if (named) return named[1].toLowerCase();
  const type = String(contentType || '').split(';')[0].trim().toLowerCase();
  return AUDIO_EXTENSIONS[type] || 'm4a';
}

export const isDownloadingPlaylist = () => playlistDownloadActive;

export async function downloadPlaylist() {
  if (playlistDownloadActive) { cancelPlaylistDownload(); return; }

  const songs = (state.queue || []).filter(s => s && s.url);
  if (!songs.length) { showToast(t('landing.emptyPlaylist', 'This playlist has no songs yet'), 'info'); return; }

  playlistDownloadActive = true;

  const width = String(songs.length).length;
  let ok = 0, failed = 0;

  for (let i = 0; i < songs.length; i++) {
    if (!playlistDownloadActive) break;
    const song = songs[i];
    showDownloadProgress(i, songs.length, song.title);

    playlistDownloadController = new AbortController();
    try {
      const res = await fetch(`/api/stream?q=${encodeURIComponent(song.url)}&dl=1`, {
        credentials: 'include',
        signal: playlistDownloadController.signal
      });
      if (!res.ok) throw new Error('HTTP ' + res.status);
      const blob = await res.blob();
      const ext = audioExtension(blob.type, res.headers.get('Content-Disposition'));

      const objUrl = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = objUrl;
      a.download = `${padNum(i + 1, width)} - ${safeFileName(song.title)}.${ext}`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(objUrl), 4000);
      ok++;
    } catch (err) {
      if (err && (err as Error).name === 'AbortError') break;
      console.error('Download failed for', song.title, err);
      failed++;
    }
  }

  showDownloadProgress(ok + failed, songs.length, '');
  const wasCancelled = !playlistDownloadActive;
  playlistDownloadActive = false;
  playlistDownloadController = null;
  setTimeout(hideDownloadProgress, 1200);

  if (wasCancelled) showToast(tf('saveFiles.cancelled', 'Download stopped. Songs saved: {count}', { count: ok }), 'info');
  else if (failed) showToast(tf('saveFiles.some', 'Songs saved: {count}, failed: {failed}', { count: ok, failed }), failed > ok ? 'error' : 'info');
  else showToast(tf('saveFiles.done', 'Songs saved to your device: {count}', { count: ok }), 'success');
}

// Move a song (edit mode): applied locally at once, the server's queue:update
// confirms it and tells everyone else. Arrow keys send one move for a whole run
// of presses (settle: true): with a long list the echo of an earlier press would
// otherwise arrive mid-run and put the row back where it was.
const MOVE_SETTLE_MS = 250;
interface PendingMove {
  playlistId: string | null;
  songId: string;
  timer: ReturnType<typeof setTimeout>;
}
let pendingMove: PendingMove | null = null;

function sendPendingMove() {
  if (!pendingMove) return;
  const { playlistId, songId, timer } = pendingMove;
  clearTimeout(timer);
  pendingMove = null;
  const newIndex = state.queue.findIndex((s) => s.id === songId);
  if (playlistId === state.playlistId && newIndex >= 0) socket.emit('queue:reorder', { playlistId: playlistId as string, songId, newIndex });
}

export function moveSong(fromIndex: number, toIndex: number, { settle = false }: { settle?: boolean } = {}) {
  const song = state.queue[fromIndex];
  if (!song || toIndex < 0 || toIndex >= state.queue.length || toIndex === fromIndex) return;
  if (pendingMove && pendingMove.songId !== song.id) sendPendingMove();
  if (settle) {
    if (pendingMove) clearTimeout(pendingMove.timer);
    pendingMove = { playlistId: state.playlistId, songId: song.id, timer: setTimeout(sendPendingMove, MOVE_SETTLE_MS) };
  } else {
    sendPendingMove();
    socket.emit('queue:reorder', { playlistId: state.playlistId as string, songId: song.id, newIndex: toIndex });
  }
  const songs = [...state.queue];
  songs.splice(fromIndex, 1);
  songs.splice(toIndex, 0, song);
  state.queue = songs;
  updateQueue({ anchor: false });
}

export function moveSongUp(index: number) { moveSong(index, index - 1); }
export function moveSongDown(index: number) { moveSong(index, index + 1); }

// Playing a song makes this playlist the playback context (if it was not).
// The song already playing from here is resumed if paused, never restarted.
export function playSongAt(index: number) {
  const song = state.queue[index];
  if (!song) return;
  const ctx = player.context;
  // Only a playlist's context has a playlistId (the others give undefined).
  if (ctx && (ctx as { playlistId?: string }).playlistId === state.playlistId && player.track && player.track.id === song.id) {
    if (!player.isPlaying) player.play();
    return;
  }
  const songs = inShownOrder(state.playlistId, state.queue);
  player.playFrom(viewedContext(), songs, songs.findIndex((s) => s.id === song.id));
}

// Focus a row by song, rendering it (and scrolling to it) if it is outside the window.
function focusRow(songId: string, selector?: string | null, { scroll = true }: { scroll?: boolean } = {}) {
  const pos = shown.findIndex(({ song }) => song.id === songId);
  if (pos < 0) return;
  const row = scroll ? listView().scrollToIndex(pos) : listView().rowAt(pos);
  if (!row) return;
  const target = (selector && row.querySelector<HTMLElement>(selector)) || row;
  target.focus({ preventScroll: true });
}

// Edit mode on/off: header button, tools, rows.
function applyEditMode(on: boolean) {
  sendPendingMove();
  const btn = elements.editQueueBtn;
  if (btn) {
    syncEditButton();
    btn.classList.toggle('btn-solid', on);
    btn.classList.toggle('theme-primary', on);
    btn.classList.toggle('btn', !on);
    btn.setAttribute('aria-pressed', on ? 'true' : 'false');
  }
  elements.queueList.classList.toggle('is-editing', on);
  // The playlist's own order, all of it: that is what gets reordered.
  if (on) tools?.clear();
  tools?.disable(on);
  tools?.refresh();
  updateQueue();
}

function syncEditButton() {
  const on = isEditMode();
  elements.editQueueBtn.textContent = on ? t('queue.done', 'Done') : t('queue.edit', 'Edit');
  elements.editQueueBtn.title = on ? '' : t('queue.editHint', 'Reorder or remove songs');
}

export function toggleEditMode() {
  setEditMode(!isEditMode() && state.canEdit);
}

export function exitEditMode() {
  setEditMode(false);
}

// Row interactions. Normal mode: click / tap / Enter / Space plays from that
// song. Edit mode: drag the handle (mouse, touch, pen), or focus the handle
// and press ↑/↓ (Alt+↑/↓ anywhere on the row) to move; Delete removes.
export function setupQueueInteractions() {
  const list = elements.queueList;
  // Right-click / long-press / ⋮ on a queue row: the song menu (song-reports.ts).
  // "Remove from playlist" (editors only) takes the edit mode's path, Undo included.
  bindSongMenu(list, '.queue-item[data-index]', (row) => {
    const song = state.queue[parseInt(row.dataset.index as string, 10)];
    if (!song) return null;
    const page = { playlistId: state.playlistId, queuePlaylistId: state.queuePlaylistId, canEdit: state.canEdit };
    const removable = canRemoveFromPlaylist({ context: 'playlist', entryId: song.id }, page);
    const parts = songParts(song);
    return { url: song.url, title: parts.title, artist: parts.artist, track: song, onRemove: removable ? () => removeSongById(song.id, page.playlistId) : undefined };
  });
  // A song marked broken anywhere, one that failed to play or plays again, the
  // library's artists arriving (their names are links): the rows follow.
  const redraw = () => { if (state.playlistId) updateQueue(); };
  onReportsChange(redraw);
  onFailuresChange(redraw);
  onArtistIndex(redraw);
  onEditModeChange(applyEditMode);
  player.on('state', () => { paintPlaying(listView(), isCurrentRow); syncPlay(); });
  syncEditButton();
  elements.editQueueBtn.addEventListener('click', toggleEditMode);
  window.addEventListener('languageChanged', syncEditButton);
  for (const id of ['playlist-play', 'playlist-bar-play']) byId(id).addEventListener('click', pressPlay);
  byId('add-songs-btn').addEventListener('click', () => document.dispatchEvent(new CustomEvent('app:focus-search')));
  setupPageBar(list.closest('.playlist-body') as HTMLElement);
  byId('queue-head').addEventListener('click', (e) => {
    const head = (e.target as HTMLElement).closest<HTMLElement>('[data-sort]');
    if (!head || isEditMode()) return;
    const key = head.dataset.sort as SortKey;
    setSort(cycleSort(shownSort(), key));
    byId('queue-head').querySelector<HTMLElement>(`[data-sort="${key}"]`)?.focus({ preventScroll: true });
  });

  const rowIndex = (row: HTMLElement) => parseInt(row.dataset.index as string, 10);

  list.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    // The empty playlist's "Add songs": the global search, adding here (search.ts).
    if (target.closest('[data-search-focus]')) { document.dispatchEvent(new CustomEvent('app:focus-search')); return; }
    if (target.closest('.list-clear')) { tools?.clear(); updateQueue({ anchor: false }); return; }
    const remove = target.closest('.queue-item-remove');
    const row = target.closest<HTMLElement>('.queue-item[data-index]');
    if (remove && row) removeSong(rowIndex(row));
  });
  bindSongTable({ list, view: listView, play: playSongAt, before: () => (isEditMode() ? null : tools?.query ? tools.input : null), inert: isEditMode });

  list.addEventListener('keydown', (e) => {
    const row = (e.target as HTMLElement).closest<HTMLElement>('.queue-item[data-index]');
    if (!row) return;
    const index = rowIndex(row);
    const onRow = e.target === row;
    const onHandle = !!(e.target as HTMLElement).closest('.queue-item-handle');
    if (!isEditMode() || e.defaultPrevented) return; // walking and playing: bindSongTable
    if ((e.key === 'ArrowUp' || e.key === 'ArrowDown') && (onHandle || e.altKey)) {
      e.preventDefault();
      const to = index + (e.key === 'ArrowUp' ? -1 : 1);
      const song = state.queue[index];
      if (!song || to < 0 || to >= state.queue.length) return;
      moveSong(index, to, { settle: true });
      focusRow(song.id, onHandle ? '.queue-item-handle' : null);
      return;
    }
    if ((e.key === 'Delete' || e.key === 'Backspace') && (onRow || onHandle)) {
      e.preventDefault();
      removeSong(index);
    }
  });

  applyDragShift = bindDragReorder(list, {
    view: listView(),
    rowSelector: '.queue-item[data-index]',
    handleSelector: '.queue-item-handle',
    scroller: list.closest('.playlist-body') as HTMLElement,
    onDrop: (from, to) => moveShownSong(shown[from].song, shown[to].song),
    onEnd: () => { if (renderPending) updateQueue(); },
  });
  document.addEventListener('app:reveal-playing', revealPlaying);
}

// By song, not by index: a queue:update may have landed during the drag.
function moveShownSong(song: QueueEntry, target: QueueEntry) {
  moveSong(state.queue.findIndex((s) => s.id === song.id), state.queue.findIndex((s) => s.id === target.id));
}

// The player bar's song opens its playlist: show the song that is playing, which
// may be thousands of rows down. Waits here for the queue if it is still loading.
function revealPlaying() {
  const ctx = player.context;
  if (!ctx || !player.track || (ctx as { playlistId?: string }).playlistId !== state.playlistId || !shown.length) return;
  const pos = shown.findIndex(({ song }) => song.id === (player.track as Track).id);
  state.revealPlayingIn = null;
  if (pos >= 0) listView().scrollToIndex(pos, { align: 'center' });
}

// What a song's download says about its row: a badge, a bar while it comes in.
function downloadHtml(info: DownloadState | undefined): { badge: string; bar: string; away: boolean } {
  const badge = (theme: string, text: string, title = '') => `<span class="badge badge-subtle ${theme} queue-item-badge"${title ? ` title="${escapeHtml(title)}"` : ''}>${text}</span>`;
  const percent = info ? info.percent || 0 : 0;
  switch (info?.status) {
    case 'pending': return { badge: badge('theme-secondary', escapeHtml(t('queue.statusPending', 'waiting'))), bar: '', away: true };
    case 'downloading': return { badge: badge('theme-primary', `<span class="queue-item-percent">${percent}%</span>`), bar: `<div class="progress queue-item-progress" role="progressbar" aria-label="${escapeHtml(t('queue.downloading', 'Downloading...'))}"><div class="progress-bar queue-item-progress-bar" style="width: ${percent}%"></div></div>`, away: true };
    case 'unavailable': return { badge: badge('theme-secondary', escapeHtml(t('queue.statusMissing', 'not in the library')), t('queue.statusMissingHint', 'It plays once someone uploads it')), bar: '', away: true };
    default: return { badge: '', bar: '', away: false };
  }
}

function getListenersForSong(songTitle: string) {
  return state.listeners.filter(user => user.currentTrack && user.currentTrack.title === songTitle);
}

function getQueueListenersHtml(songTitle: string) {
  const listeners = getListenersForSong(songTitle);
  if (listeners.length === 0) return '';
  const maxVisible = 3;
  const visible = listeners.slice(0, maxVisible);
  const overflow = listeners.length - maxVisible;
  const avatars = visible.map(user => { const avatar = user.emoji || getInitials(user.username); return `<div class="queue-listener-avatar${user.emoji ? ' emoji' : ''}" title="${escapeHtml(user.username)}">${escapeHtml(avatar)}</div>`; }).join('');
  const overflowBadge = overflow > 0 ? `<div class="queue-listener-avatar overflow" title="${escapeHtml(tf('queue.moreListeners', '{count} more', { count: overflow }))}">+${overflow}</div>` : '';
  return `<div class="queue-item-listeners">${avatars}${overflowBadge}</div>`;
}

const DRAG_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 15h18v-2H3v2zm0 4h18v-2H3v2zm0-8h18V9H3v2zm0-6v2h18V5H3z"/></svg>';
const REMOVE_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 11v2h10v-2H7zm5-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"/></svg>';
const addedLocale = () => (window.i18n && window.i18n.getLanguage && window.i18n.getLanguage()) || undefined;

// A queue:update during a drag waits until the drop.
let renderPending = false;

// The rows on offer right now, in display order: { song, index in state.queue,
// number shown in the # cell }. The DOM only holds those near the viewport.
interface ShownRow {
  song: QueueEntry;
  index: number;
  number: number;
}
let shown: ShownRow[] = [];
let applyDragShift: (() => void) | null = null;

let view: VirtualList | null = null;
function listView(): VirtualList {
  if (!view) {
    const scroller = elements.queueList.closest('.playlist-body') as HTMLElement;
    view = createVirtualList({
      list: elements.queueList,
      scroller,
      stickyTop: () => BAR_HEIGHT + (maybeById('queue-head')?.offsetHeight || 0),
      onRender: () => { if (applyDragShift) applyDragShift(); },
    });
  }
  return view;
}

// Is this playlist the one the player plays from?
const isContext = () => !!player.track && !!player.context && (player.context as { playlistId?: string }).playlistId === state.playlistId;
const isCurrentRow = (index: number) => isContext() && !!state.queue[index] && state.queue[index].id === (player.track as Track).id;

function queueRowHtml(pos: number) {
  const { song, index, number } = shown[pos];
  const editing = isEditMode();
  const parts = songParts(song);
  const title = escapeHtml(song.title);
  const download = downloadHtml(state.downloadStatus[song.url]);
  const addedBy = addedByLabel(song.addedBy);
  const addedOn = addedDateLabel(song.addedAt, addedLocale());
  const moveLabel = escapeHtml(t('queue.moveNamed', 'Move {title} (drag, or press up / down)', { title: song.title }).replace('{title}', song.title));
  const removeLabel = escapeHtml(t('queue.removeNamed', 'Remove {title}', { title: song.title }).replace('{title}', song.title));
  return songRowHtml({
    index,
    number,
    title: parts.title,
    fullTitle: song.title,
    artist: parts.artist,
    cover: song,
    duration: song.duration,
    playing: isCurrentRow(index),
    unplayable: isUnplayable(song),
    cls: download.away ? 'is-away' : '',
    addedBy,
    addedOn,
    addedTitle: addedOn ? new Date(Number(song.addedAt)).toLocaleString(addedLocale()) : '',
    titleExtra: reportIconHtml(reportsFor({ url: song.url })),
    badges: (addedBy ? `<span class="queue-item-compact queue-item-added-by">${escapeHtml(addedBy)}</span>` : '') + download.badge + unplayableBadgeHtml(song),
    below: download.bar,
    aside: editing ? '' : getQueueListenersHtml(song.title),
    handle: editing ? `<button class="btn-text theme-secondary btn-icon btn-sm queue-item-handle" type="button" aria-label="${moveLabel}" title="${escapeHtml(t('queue.moveHint', 'Drag to reorder (or focus and press ↑ / ↓)'))}">${DRAG_ICON}</button>` : undefined,
    actions: editing ? `<button class="btn-text theme-danger btn-icon btn-sm queue-item-remove" type="button" aria-label="${removeLabel}" title="${escapeHtml(t('songMenu.removeFromPlaylist', 'Remove from playlist'))}">${REMOVE_ICON}</button>` : songMenuButtonHtml(title ? song.title : ''),
    attrs: `data-song-id="${escapeHtml(song.id)}" data-url="${escapeHtml(song.url)}"`,
  });
}

// An empty playlist: editors get Add songs (the search, adding here).
function emptyQueueHtml() {
  if (!state.canEdit) return emptyRowHtml(t('queue.emptyReadOnly', 'Nothing here yet'));
  return emptyRowHtml(t('queue.empty', 'This playlist is empty.'),
    `<button type="button" class="btn queue-empty-search" data-search-focus>${escapeHtml(t('playlist.addSongs', 'Add songs'))}</button>`);
}

const numberText = (n: number) => new Intl.NumberFormat(addedLocale()).format(n);
const fill = (text: string, vars: Record<string, string>) => text.replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));

/** "320 songs" in the page's language. */
export const songCountLabel = (n: number): string => (n === 1
  ? fill(t('stats.songOne', '{n} song', { n: numberText(1) }), { n: numberText(1) })
  : fill(t('stats.songMany', '{n} songs', { n: numberText(n) }), { n: numberText(n) }));

/** The facts about a list of songs, each as text, or null when there is nothing to say (playlist-stats.ts). */
export function songFacts(songs: readonly StatsSong[]) {
  const stats = playlistStats(songs);
  let length: string | null = null;
  let lengthTitle = '';
  if (stats.lengthKnown) {
    const { hours, minutes, seconds } = lengthParts(stats.totalSeconds);
    const vars = { h: numberText(hours), m: numberText(minutes), s: numberText(seconds) };
    if (hours && minutes) length = fill(t('stats.lengthHoursMinutes', '{h} h {m} min', vars), vars);
    else if (hours) length = fill(t('stats.lengthHours', '{h} h', vars), vars);
    else if (minutes || !seconds) length = fill(t('stats.lengthMinutes', '{m} min', vars), vars);
    else length = fill(t('stats.lengthSeconds', '{s} sec', vars), vars);
    if (stats.lengthPartial) {
      length = fill(t('stats.about', 'about {length}', { length }), { length });
      const v = { known: numberText(stats.timed), total: numberText(stats.songs) };
      lengthTitle = fill(t('stats.aboutTitle', 'Length known for {known} of {total} songs', v), v);
    }
  }
  const named = (key: string, text: string, top: { name: string; count: number } | null) => {
    if (!top) return null;
    const v = { name: top.name, n: numberText(top.count) };
    return fill(t(key, text, v), v);
  };
  const n = numberText(stats.artists);
  return {
    songs: songCountLabel(stats.songs),
    length,
    lengthTitle,
    artists: stats.artists ? fill(stats.artists === 1 ? t('stats.artistOne', '{n} artist', { n }) : t('stats.artistMany', '{n} artists', { n }), { n }) : null,
    topArtist: named('stats.topArtist', 'Top artist: {name} ({n})', stats.topArtist),
    topAdder: named('stats.topAdder', 'Most added by: {name} ({n})', stats.topAdder),
  };
}

/** "320 songs · 16 h 51 min", for a page's facts line (text, not markup). */
export function songsAndLength(songs: readonly StatsSong[]): { text: string; title: string } {
  const f = songFacts(songs);
  return { text: [f.songs, f.length].filter(Boolean).join(' · '), title: f.lengthTitle };
}

function renderStats() {
  const el = maybeById('playlist-stats');
  if (!el) return;
  // Off the playlist page there is nothing to count; until the songs are here, nothing to say.
  const facts = state.playlistId && state.queuePlaylistId === state.playlistId ? songsAndLength(state.queue) : { text: '', title: '' };
  if (el.textContent !== facts.text) el.textContent = facts.text;
  el.title = facts.title;
}

/** ⋮ ▸ Playlist details: everything there is to say, one fact a line. */
export function playlistDetailLines(): string[] {
  const f = songFacts(state.queue);
  return [f.songs, f.length && f.lengthTitle ? `${f.length} (${f.lengthTitle})` : f.length, f.artists, f.topArtist, f.topAdder].filter((s): s is string => !!s);
}

// ------------------------------------------------------------ search and sort

let tools: ListTools | null = null;
// Edit mode works on the playlist's own order.
const shownSort = (): Sort => (isEditMode() ? CUSTOM : sortOf(state.playlistId));

// What plays follows what is shown: the playlist on air takes the new order too.
function setSort(sort: Sort) {
  if (!state.playlistId) return;
  saveSort(state.playlistId, sort);
  player.updateQueue(state.playlistId, sortQueue(state.queue, sort));
  tools?.refresh();
  updateQueue({ anchor: false });
}

// The folded text a song is searched in, made once per song.
const haystacks = new WeakMap<QueueEntry, string>();
function haystackOf(song: QueueEntry): string {
  let hay = haystacks.get(song);
  if (hay === undefined) { hay = foldText(`${song.title || ''} ${song.artistName || ''} ${addedByLabel(song.addedBy)}`); haystacks.set(song, hay); }
  return hay;
}

/** The page's Play: this playlist's own pause, resume, or a start from the top. */
function pressPlay() {
  if (isContext()) player.toggle();
  else playViewedFromTop();
}

function syncPlay() {
  if (!state.playlistId) return;
  const sounding = isContext() && player.isPlaying;
  syncPlayButtons(['playlist-play', 'playlist-bar-play'], { sounding, disabled: !state.queue.length, play: t('player.play', 'Play'), pause: t('player.pause', 'Pause') });
}

export function updateQueue({ anchor = true }: { anchor?: boolean } = {}) {
  if (isDragging()) { renderPending = true; return; }
  renderPending = false;
  refreshLibraryAddButtons();
  refreshPlayerBar();
  renderStats();
  syncPlay();
  const sort = shownSort();
  const head = byId('queue-head');
  const headHtml = songHeadHtml(['num', 'title', 'by', 'date', 'dur', 'menu'], isEditMode() ? null : sort);
  if (head.dataset.html !== headHtml) { head.innerHTML = headHtml; head.dataset.html = headHtml; }
  // By song: a row knows its place in the playlist's own order (data-index), which moves and removals use.
  const indexOf = new Map(state.queue.map((song, index) => [song, index]));
  const numbered = sortQueue(state.queue, sort).map((song, at) => ({ song, index: indexOf.get(song) as number, number: at + 1 }));
  const words = isEditMode() ? [] : wordsOf(tools?.query);
  const next = words.length ? numbered.filter(({ song }) => matchesWords(haystackOf(song), words)) : numbered;
  head.hidden = next.length === 0;
  tools?.setCount(words.length && state.queue.length
    ? fill(t('radio.matchCount', '{shown} of {total} songs', { shown: numberText(next.length), total: numberText(state.queue.length) }), { shown: numberText(next.length), total: numberText(state.queue.length) })
    : '');
  // Keep keyboard focus on the same row (and the same handle / button) across re-renders.
  const active = document.activeElement;
  const focusedRow = active && elements.queueList.contains(active) ? active.closest<HTMLElement>('.queue-item') : null;
  const focusedId = focusedRow ? focusedRow.dataset.songId : null;
  // A focused row means `active` is set.
  const focusedPart = !focusedRow || active === focusedRow ? null
    : ['.queue-item-handle', '.queue-item-remove', '.queue-item-play', '.song-menu-btn'].find((sel) => (active as Element).matches(sel)) || null;
  shown = next;
  if (!next.length) {
    if (state.queue.length) listView().clear(noMatchHtml(fill(t('radio.noMatch', 'No songs match “{query}”', { query: (tools?.query || '').trim() }), { query: (tools?.query || '').trim() })));
    // Not here yet (the queue follows playlist:joined): still boxes, not "empty".
    else if (state.playlistId && state.queuePlaylistId !== state.playlistId) listView().clear(skeletonListHtml());
    else listView().clear(emptyQueueHtml());
    return;
  }
  let positions: Map<string, number> | null = null;
  listView().setSource({
    count: next.length,
    keyOf: (pos) => next[pos].song.id,
    indexOfKey: (id) => {
      if (!positions) positions = new Map(next.map(({ song }, pos) => [song.id, pos]));
      return positions.has(id) ? positions.get(id) as number : -1;
    },
    renderRow: queueRowHtml,
  }, { anchor });
  if (focusedId && !elements.queueList.contains(document.activeElement)) focusRow(focusedId, focusedPart, { scroll: false });
  if (state.revealPlayingIn && state.revealPlayingIn === state.playlistId) revealPlaying();
}

export function setupQueueSearch() {
  const label = (key: string, text: string) => () => t(key, text);
  tools = createListTools(byId('queue-tools'), {
    inputId: 'queue-search-input',
    placeholder: label('queue.searchLabel', 'Search in playlist'),
    onSearch: () => updateQueue({ anchor: false }),
    toList: () => listView().scrollToIndex(0)?.focus({ preventScroll: true }),
    getSort: shownSort,
    onSort: setSort,
    sorts: [
      { key: 'custom', label: label('sort.custom', 'Custom order') },
      { key: 'title', label: label('sort.title', 'Title') },
      { key: 'artist', label: label('sort.artist', 'Artist') },
      { key: 'addedBy', label: label('sort.addedBy', 'Added by') },
      { key: 'addedAt', label: label('sort.addedAt', 'Date added') },
      { key: 'duration', label: label('sort.duration', 'Time') },
    ],
  });
  window.addEventListener('languageChanged', () => { if (state.playlistId) updateQueue(); });
}

// The playlist header's listener count. Who is listening and what they play
// is the global people panel (social.ts).
export function updateListeners() {
  const listenerWord = state.listeners.length !== 1 ? t('playlist.listeners', 'listeners') : t('playlist.listener', 'listener');
  elements.userCount.textContent = `${state.listeners.length} ${listenerWord}`;
}

// Clear the playlist page's lists (switching or leaving a playlist page). The full
// player follows player.ts and is left alone.
export function resetPlaylistUI() {
  setEditMode(false);
  tools?.clear();
  tools?.refresh();
  byId('queue-list').closest('.playlist-body')?.scrollTo({ top: 0 });
  updateQueue();
  updateListeners();
}

export function openSource(index: number) {
  const song = state.queue[index];
  if (song && song.url && song.url.startsWith('http')) window.open(song.url, '_blank', 'noopener,noreferrer');
}

export function copySourceUrl(index: number) {
  const song = state.queue[index];
  if (song && song.url && song.url.startsWith('http')) {
    navigator.clipboard.writeText(song.url).then(() => showToast(t('queue.urlCopied', 'YouTube link copied to clipboard'))).catch(() => showToast(song.url));
  }
}
