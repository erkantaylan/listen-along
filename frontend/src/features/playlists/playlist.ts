// Playlists (playlist:* socket events, playlistId fields):
// creating, opening, sharing, the landing list and the owner controls. The
// server decides who may see / edit what (backend/src/core/playlists/playlistAccess.ts); this
// only mirrors it in the UI.
import { state, elements, socket, STORAGE_KEYS, viewActivators, storageSet, storageRemove, setSuppressJoinToasts, setPlaylistsInterval } from '../../shared/state.ts';
import { showView, showToast, escapeHtml, formatAge, copyToClipboard, t, navigateTo, tf } from '../../shared/ui.ts';
import { maybeById, byId } from '../../shared/dom.ts';
import { parseRoute, playlistPath } from '../../router.ts';
import { player } from '../../player/player.ts';
import { playViewedFromTop } from '../../player/playback.ts';
import { desiredMembership, membershipActions } from '../../player/player-queue.ts';
import type { Membership, MembershipAction } from '../../player/player-queue.ts';
import { isEditMode, setEditMode } from '../queue/queue-edit.ts';
import { isNewPlaylistPending, newPlaylistCreated, newPlaylistFailed } from './new-playlist.ts';
import { playlistMenuItems, privateBadgeHtml, LOCK_SVG } from './playlist-actions.ts';
import { moveToFolderItem } from './folder-actions.ts';
import { openContextMenu, closeContextMenu } from '../../shared/context-menu.ts';
import { loadPlaylists, onPlaylists, isPinned, getPlaylist, togglePlaylistPin, getPlaylists, isLoaded } from './playlist-store.ts';
import { closePickDialog } from '../picker/pick-dialog.ts';
import { playlistCoverIndex, playlistInitials } from './playlist-filter.ts';
import { clearQueue, downloadPlaylist, isDownloadingPlaylist, playlistDetailLines } from '../queue/queue.ts';
import type {
  PlaylistClosedPayload, PlaylistCreatedPayload, PlaylistErrorPayload, PlaylistJoinedPayload, PlaylistNotFoundPayload,
  PlaylistRenamedPayload, PlaylistUpdatedPayload, PlaylistUser, PlaylistUserChangePayload, PlaylistDetail, PlaylistSummary, Visibility,
} from '../../shared/types.ts';

// Who owns a playlist, as ownerText reads it (a PlaylistSummary or the page's state).
export interface PlaylistOwnerInfo {
  isOwner: boolean;
  ownerId: string | null;
  ownerName: string | null;
}

// What applyPlaylistMeta copies into the page's state: playlist:joined,
// playlist:created, playlist:updated or a PATCH answer (fields it lacks stay).
interface PlaylistMeta {
  name: string | null;
  visibility?: Visibility;
  ownerId?: string | null;
  ownerName?: string | null;
  isOwner?: boolean;
  canEdit?: boolean;
}

// A playback context that may be a playlist's (only that kind has a playlistId).
type MaybePlaylistContext = { playlistId?: string };

export const playlistTitle = (name: string | null | undefined, id: string | null | undefined): string => name || `${t('playlist.playlist', 'Playlist')} ${id}`;

// "by you" / "by <name>" / "shared" (ownerless legacy playlists).
export function ownerText({ isOwner, ownerId, ownerName }: PlaylistOwnerInfo): string {
  if (isOwner) return t('landing.byYou', 'by you');
  if (!ownerId) return t('landing.noOwner', 'shared');
  return ownerName ? t('landing.byOwner', `by ${ownerName}`, { name: ownerName }) : '';
}

// Header of the playlist page: cover, kind, name, owner; the actions the viewer has.
function renderPlaylistHeader(): void {
  const title = playlistTitle(state.playlistName, state.playlistId);
  elements.playlistName.textContent = title;
  elements.playlistName.title = title;
  byId('playlist-bar-name').textContent = title;
  // The cover of initials, as in the sidebar and on the landing tiles.
  const avatar = byId('playlist-page-avatar');
  avatar.className = `playlist-avatar page-cover cover-${playlistCoverIndex(state.playlistId)}`;
  avatar.textContent = playlistInitials(title);
  document.title = `${title} · listen-along`;
  const priv = state.visibility === 'private';
  byId('playlist-kind').innerHTML = priv
    ? `${LOCK_SVG.replace('<svg ', '<svg class="icon-sm" ')}${escapeHtml(t('playlist.kindPrivate', 'Private playlist'))}`
    : escapeHtml(t('playlist.kindPublic', 'Public playlist'));
  if (elements.playlistOwner) {
    const text = ownerText({ isOwner: state.isOwner, ownerId: state.ownerId, ownerName: state.ownerName });
    elements.playlistOwner.textContent = text;
    elements.playlistOwner.hidden = !text;
  }
  if (elements.editQueueBtn) elements.editQueueBtn.hidden = !state.canEdit;
  byId('add-songs-btn').hidden = !state.canEdit;
  if (!state.canEdit && isEditMode()) setEditMode(false);
  // The search field's placeholder names this playlist when it may be added to (search.ts).
  document.dispatchEvent(new CustomEvent('app:playlistmeta'));
}

// The playlist page's ⋮: the usual playlist menu (the owner's part only for the
// owner), plus what only the page can do.
export function openPlaylistHeaderMenu(e?: MouseEvent | null): void {
  const btn = elements.playlistMenuBtn;
  if (!btn || !state.playlistId) return;
  if (btn.getAttribute('aria-expanded') === 'true') { closeContextMenu(); return; }
  const playlistId = state.playlistId;
  const listed = getPlaylist(playlistId);
  const pl = { id: playlistId, name: state.playlistName, visibility: state.visibility, canManage: state.isOwner, songCount: state.queue.length, pinnedByMe: isPinned(playlistId) };
  openContextMenu({ anchor: btn }, playlistMenuItems(pl, {
    returnFocus: btn,
    onPlay: playViewedFromTop,
    onTogglePin: listed ? togglePin : undefined,
    folderItem: listed ? moveToFolderItem(playlistId, { returnFocus: btn }) : null,
    onDownload: state.queue.length ? () => { downloadPlaylist(); } : undefined,
    downloading: isDownloadingPlaylist(),
    onClear: isEditMode() && state.queue.length ? () => { clearQueue(btn); } : undefined,
    onDetails: () => openContextMenu({ anchor: btn }, [
      { header: t('playlistMenu.details', 'Playlist details') },
      ...playlistDetailLines().map((text) => ({ text })),
    ], { kind: 'popover', label: t('playlistMenu.details', 'Playlist details'), trigger: btn, returnFocus: btn, sheet: true }),
    onChanged: (info) => {
      if (!info || info.id !== state.playlistId) return;
      applyPlaylistMeta(info);
      renderPlaylistHeader();
    },
    onDeleted: () => { if (state.playlistId === playlistId) navigateTo('/'); },
  }), { label: t('playlistMenu.label', 'Playlist actions'), trigger: btn, focusFirst: !!e && e.detail === 0, sheet: true });
}

function applyPlaylistMeta(data: PlaylistMeta): void {
  state.playlistName = data.name || null;
  if (data.visibility) state.visibility = data.visibility;
  if ('ownerId' in data) state.ownerId = data.ownerId || null;
  if ('ownerName' in data) state.ownerName = data.ownerName || null;
  if ('isOwner' in data) state.isOwner = !!data.isOwner;
  if ('canEdit' in data) state.canEdit = !!data.canEdit;
}

function clearPlaylistState(): void {
  state.isOwner = false;
  state.canEdit = false;
  state.ownerId = null;
  state.ownerName = null;
  state.visibility = 'public';
  state.playlistName = null;
  state.queue = [];
  state.queuePlaylistId = null;
  state.listeners = [];
}

// --- Server-side playlist membership ----------------------------------------
// The socket is a member of the playback-context playlist (or, with nothing
// playing, of the playlist on screen) and only views any other playlist on
// screen; see desiredMembership in player-queue.ts. `membership` is what has
// been asked of the server.
const membership: Membership = { member: null, viewing: null };

export function getMemberPlaylist(): string | null {
  return membership.member;
}

function emitMembership({ type, playlistId }: MembershipAction): void {
  if (type === 'join') socket.emit('playlist:join', { playlistId, username: state.username, emoji: state.emoji, userId: state.userId });
  else if (type === 'view') socket.emit('playlist:view', { playlistId, userId: state.userId });
  else if (type === 'unview') socket.emit('playlist:unview', { playlistId });
  else if (type === 'leave') socket.emit('playlist:leave', { playlistId });
}

// Bring the server in line with the page on screen and the playback context.
// refresh: the playlist page needs its state (playlist:joined + queue) even when
// the socket is already in that playlist.
export function syncMembership({ refresh = false }: { refresh?: boolean } = {}): void {
  const desired = desiredMembership({ viewedPlaylistId: state.playlistId, contextPlaylistId: player.context && (player.context as MaybePlaylistContext).playlistId });
  const actions = membershipActions(membership, desired);
  actions.forEach(emitMembership);
  membership.member = desired.member;
  membership.viewing = desired.viewing;
  if (refresh && state.playlistId && !actions.some(a => a.playlistId === state.playlistId && (a.type === 'join' || a.type === 'view'))) {
    emitMembership({ type: state.playlistId === membership.member ? 'join' : 'view', playlistId: state.playlistId });
  }
}

// After a reconnect the server knows nothing about this socket.
export function resyncMembership(): void {
  membership.member = null;
  membership.viewing = null;
  syncMembership({ refresh: true });
}

// Show a playlist page (the view itself appears once playlist:joined arrives).
export function openPlaylistPage(playlistId: string, resetPlaylistPage?: (() => void) | null): void {
  if (state.autoplayPlaylistId !== playlistId) state.autoplayPlaylistId = null;
  state.playlistId = playlistId;
  clearPlaylistState();
  if (resetPlaylistPage) resetPlaylistPage();
  syncMembership({ refresh: true });
}

// Leave the playlist page. Playback is not touched; the socket stays in the
// playlist being played from so its queue stays live.
export function closePlaylistPage(resetPlaylistPage?: (() => void) | null): void {
  state.autoplayPlaylistId = null;
  closePickDialog();
  if (!state.playlistId) return;
  state.playlistId = null;
  clearPlaylistState();
  document.title = 'listen-along';
  // The page stays in the document, hidden: not with the name of a playlist that may be private by now.
  for (const el of [elements.playlistName, byId('playlist-bar-name')]) { el.textContent = ''; el.title = ''; }
  if (resetPlaylistPage) resetPlaylistPage();
  syncMembership();
}

export function sharePlaylist(): void {
  const url = `${window.location.origin}${playlistPath(state.playlistId as string)}`;
  const qrUrl = `/api/qr/${state.playlistId}`;
  const existing = maybeById('share-dialog');
  if (existing) existing.remove();
  const dialog = document.createElement('div');
  dialog.id = 'share-dialog';
  dialog.className = 'app-modal share-overlay';
  dialog.setAttribute('role', 'dialog');
  dialog.setAttribute('aria-modal', 'true');
  dialog.setAttribute('aria-labelledby', 'share-title');
  // navigator.share is missing in some browsers (lib.dom types it as always there).
  dialog.innerHTML = `<div class="card app-modal-card share-dialog"><div class="card-header d-flex flex-row align-items-center justify-content-between gap-2"><h2 id="share-title" class="h6 mb-0">${escapeHtml(t('playlist.sharePlaylist', 'Share playlist'))}</h2><button class="btn-text theme-secondary btn-icon btn-sm share-close-btn" id="share-close-btn" type="button" aria-label="${escapeHtml(t('common.close', 'Close'))}"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg></button></div><div class="card-body text-center"><img class="share-qr d-block mx-auto mb-4" src="${escapeHtml(qrUrl)}" alt="${escapeHtml(t('share.qr', 'QR code for the playlist link'))}" width="200" height="200"><div class="form-control fs-sm text-break user-select-all share-url">${escapeHtml(url)}</div></div><div class="card-footer d-flex justify-content-end gap-2 share-actions">${(navigator.share as Navigator['share'] | undefined) ? `<button class="btn" id="share-native-btn" type="button">${escapeHtml(t('share.native', 'Share…'))}</button>` : ''}<button class="btn-solid theme-primary" id="share-copy-btn" type="button">${escapeHtml(t('share.copy', 'Copy link'))}</button></div></div>`;
  document.body.appendChild(dialog);
  byId<HTMLButtonElement>('share-copy-btn').addEventListener('click', function() { copyToClipboard(url); });
  if (navigator.share) {
    var nativeBtn = maybeById<HTMLButtonElement>('share-native-btn');
    if (nativeBtn) nativeBtn.addEventListener('click', function() { navigator.share({ title: t('share.nativeTitle', 'Listen to my playlist on listen-along'), text: t('share.nativeText', 'Listen to music together with me'), url }).catch(function() {}); });
  }
  byId<HTMLButtonElement>('share-close-btn').addEventListener('click', function() { dialog.remove(); });
  dialog.addEventListener('click', function(e) { if (e.target === dialog) dialog.remove(); });
  dialog.addEventListener('keydown', function(e) { if (e.key === 'Escape') dialog.remove(); });
  byId<HTMLButtonElement>('share-copy-btn').focus();
}

export function handlePlaylistCreated(data: PlaylistCreatedPayload, updatePinButton: () => void): void {
  if (data.viewing) membership.viewing = data.playlistId;
  else { membership.member = data.playlistId; membership.viewing = null; }
  state.playlistId = data.playlistId;
  clearPlaylistState();
  state.listeners = data.users || [];
  applyPlaylistMeta({ ...data, isOwner: true, canEdit: true });
  storageSet(STORAGE_KEYS.LAST_PLAYLIST, data.playlistId);
  newPlaylistCreated();
  pushPlaylistUrl(data.playlistId);
  renderPlaylistHeader();
  updatePinButton();
  showView('playlist');
  syncMembership();
  showToast(data.visibility === 'private' ? t('playlist.createdPrivate', 'Private playlist created. Only you can see it.') : t('playlist.createdPublic', 'Playlist created! Share the link to invite friends.'), 'success');
}

export function handlePlaylistJoined(data: PlaylistJoinedPayload, updatePinButton: () => void, updateListeners: () => void, updateQueue: () => void): void {
  if (player.context && (player.context as MaybePlaylistContext).playlistId === data.playlistId) {
    player.renameContext(data.playlistId, data.name);
    // A now-playing sent before the join completed was dropped by the server.
    if (!data.viewing) reportNowPlaying();
  }
  if (data.playlistId !== state.playlistId) return;
  applyPlaylistMeta(data);
  // The server never sends `listeners` (backend/src/core/playlists/playlistSockets.ts sends `users`); read as before.
  state.listeners = (data as PlaylistJoinedPayload & { listeners?: PlaylistUser[] }).listeners || data.users || [];
  setSuppressJoinToasts(true);
  setTimeout(function() { setSuppressJoinToasts(false); }, 2000);
  storageSet(STORAGE_KEYS.LAST_PLAYLIST, data.playlistId);
  renderPlaylistHeader();
  updatePinButton();
  showView('playlist');
  updateListeners();
  updateQueue();
}

// Tell the member playlist what this browser is playing.
export function reportNowPlaying(): void {
  const t = player.track;
  if (!player.context || !t) return;
  // A song added by hand may come from anywhere (a private playlist): the
  // playlist's other listeners are told nothing about it.
  const track = player.fromQueue ? null : { title: t.title, thumbnail: t.thumbnail };
  socket.emit('listener:now-playing', { playlistId: (player.context as MaybePlaylistContext).playlistId, track });
}

// Missing, deleted, or someone else's private playlist: the server answers
// all of them the same way, and so does the page.
export function handlePlaylistNotFound({ playlistId }: PlaylistNotFoundPayload): void {
  // The join/view did not happen. A failed join leaves the server in the
  // previous member playlist (only possible with nothing playing): leave it.
  if (membership.member === playlistId) { membership.member = null; socket.emit('playlist:leave', {}); }
  if (membership.viewing === playlistId) membership.viewing = null;
  if (storageGet_internal(STORAGE_KEYS.LAST_PLAYLIST) === playlistId) storageRemove(STORAGE_KEYS.LAST_PLAYLIST);
  if (state.autoplayPlaylistId === playlistId) state.autoplayPlaylistId = null;
  if (playlistId !== state.playlistId) return;
  showToast(t('playlist.notFound', 'Playlist not found'), 'error');
  navigateTo('/');
}

export function handlePlaylistError(data: PlaylistErrorPayload): void {
  if (isNewPlaylistPending()) { newPlaylistFailed(data.message); return; }
  if (data.message && data.message.toLowerCase().includes('not found')) {
    storageRemove(STORAGE_KEYS.LAST_PLAYLIST);
    }
  showToast(data.message || t('error.generic', 'Something went wrong'), 'error');
}

export function handlePlaylistRenamed(data: PlaylistRenamedPayload): void {
  player.renameContext(data.playlistId, data.name);
  if (data.playlistId !== state.playlistId) return;
  state.playlistName = data.name || null;
  renderPlaylistHeader();
  showToast(tf('playlist.renamed', 'Playlist renamed to “{name}”', { name: data.name || '' }), 'success');
}

// Name / visibility / owner changed (sent to everyone with the playlist open).
export function handlePlaylistUpdated(data: PlaylistUpdatedPayload): void {
  if (data.name !== undefined) player.renameContext(data.playlistId, data.name);
  if (data.playlistId !== state.playlistId) return;
  applyPlaylistMeta({ ...data, isOwner: state.isOwner, canEdit: state.canEdit });
  renderPlaylistHeader();
}

// The navbar's pin is the viewer's own pin (same as the sidebar's), not the old
// shared playlist:pin flag, which the web no longer sets or shows.
export function updatePinButton(): void {
  if (!elements.pinBtn) return;
  const pinned = !!state.playlistId && isPinned(state.playlistId);
  const label = pinned ? t('sidebar.unpin', 'Unpin playlist') : t('playlist.pinPlaylist', 'Pin playlist');
  elements.pinBtn.classList.toggle('active', pinned);
  elements.pinBtn.setAttribute('aria-pressed', pinned ? 'true' : 'false');
  elements.pinBtn.title = label;
  elements.pinBtn.setAttribute('aria-label', label);
}

export function togglePin(): void {
  if (state.playlistId) togglePlaylistPin(state.playlistId, { toast: true });
}

export function handleUserJoined(data: PlaylistUserChangePayload, updateListeners: () => void): void {
  if (data.playlistId && data.playlistId !== state.playlistId) return;
  if (data.users) { state.listeners = data.users; }
  else { state.listeners.push(data.user); }
  updateListeners();
  if (data.user.socketId === socket.id) return;
  // Use imported suppressJoinToasts from state (live binding)
  // We need to re-import it here to get the live binding
  import('../../shared/state.ts').then(mod => {
    if (mod.suppressJoinToasts) return;
    const joinDisplay = data.user.emoji ? `${data.user.emoji} ${data.user.username}` : data.user.username;
    showToast(tf('playlist.joined', '{name} joined', { name: joinDisplay }), 'success');
  });
}

export function handleUserLeft(data: PlaylistUserChangePayload, updateListeners: () => void): void {
  if (data.playlistId && data.playlistId !== state.playlistId) return;
  if (data.users) state.listeners = data.users;
  else if (data.user) state.listeners = state.listeners.filter(u => u.socketId !== data.user.socketId);
  updateListeners();
}

export function handlePlaylistClosed(data: PlaylistClosedPayload, resetPlaylistPage?: (() => void) | null): void {
  const playlistId = data.playlistId || state.playlistId;
  const wasContext = !!player.context && (player.context as MaybePlaylistContext).playlistId === playlistId;
  if (membership.member === playlistId) membership.member = null;
  if (membership.viewing === playlistId) membership.viewing = null;
  if (wasContext) player.stop();
  if (playlistId === state.playlistId) {
    showToast(t('playlist.unavailable', 'This playlist is no longer available.'), 'error');
    storageRemove(STORAGE_KEYS.LAST_PLAYLIST);
    closePlaylistPage(resetPlaylistPage);
    navigateTo('/');
  } else {
    if (wasContext) showToast(t('player.contextClosed', 'The playlist you were playing from is no longer available'), 'error');
    syncMembership();
  }
}

// Adds a history entry for the playlist unless the address bar is already on it.
function pushPlaylistUrl(playlistId: string): void {
  if (parseRoute(window.location.pathname).playlistId === playlistId) return;
  window.history.pushState({ playlistId }, '', playlistPath(playlistId));
}

// Internal import to avoid circular dependency
function storageGet_internal(key: string): string | null {
  try { return localStorage.getItem(key); } catch { return null; }
}

export function joinPlaylistFromCard(playlistId: string): void {
  navigateTo(playlistPath(playlistId));
}

// The playlist the player is playing from right now, or null.
export const playingPlaylistId = (): string | null => (player.isPlaying && player.track && player.context && player.context.type === 'playlist' ? player.context.playlistId : null);

// The tile / card button: pause the playlist playing now, else quick play.
export function togglePlaylistPlayback(playlistId: string): void {
  if (playingPlaylistId() === playlistId) { player.pause(); return; }
  quickPlayPlaylist(playlistId);
}

// Quick play (landing row, ⋮ Play, double-click on a row): the playlist already
// playing just resumes; otherwise open it and start from its first song, now if
// it is on screen with its queue, else once the queue arrives (handleQueueUpdated
// in queue.ts).
export function quickPlayPlaylist(playlistId: string): void {
  if (player.context && (player.context as MaybePlaylistContext).playlistId === playlistId && player.track) {
    if (!player.isPlaying) player.play();
    return;
  }
  if (state.playlistId === playlistId && state.queuePlaylistId === playlistId) {
    navigateTo(playlistPath(playlistId));
    playViewedFromTop();
    return;
  }
  state.autoplayPlaylistId = playlistId;
  navigateTo(playlistPath(playlistId));
}
