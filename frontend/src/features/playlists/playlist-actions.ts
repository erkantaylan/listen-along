// Playlist actions shared by the landing rows and the playlist page header:
// the ⋮ menu items (context-menu.ts) and the Rename / Delete dialogs
// (.app-modal, DESIGN.md "Modal dialogs"). Owner-only actions (Rename, Make
// private / public, Delete) only appear for the owner (`canManage`); the
// server enforces the same rule.
//
// pl = { id, name, visibility, canManage, songCount, pinnedByMe }
import { escapeHtml, showToast, t, trapFocus, copyToClipboard } from '../../shared/ui.ts';
import { playlistPath } from '../../router.ts';
import type { MenuItem } from '../../shared/context-menu.ts';
import { player } from '../../player/player.ts';
import { queueSongs } from '../../player/queue-panel.ts';
import { inShownOrder } from '../queue/queue-sort.ts';
import type { PlaylistSongsResponse, PlaylistSummary, QueueEntry, Visibility } from '../../shared/types.ts';

// A playlist as the menu and dialogs read it: a /api/playlists item, or the
// playlist page's own { id, name, visibility, canManage } (playlist.ts).
export type PlaylistMenuTarget = Pick<PlaylistSummary, 'id' | 'name' | 'visibility' | 'canManage'>
  & Partial<Pick<PlaylistSummary, 'songCount' | 'pinnedByMe'>>;

// Where focus goes when a dialog closes: an element, or a function finding it
// then (rows re-render).
export type ReturnFocus = HTMLElement | null | (() => HTMLElement | null);

export interface PlaylistMenuHooks {
  onPlay?: () => void;
  onTogglePin?: () => void;
  /** The playlist page only: save its files (or stop), empty it (edit mode), its details. */
  onDownload?: () => void;
  downloading?: boolean;
  onClear?: () => void;
  onDetails?: () => void;
  /** PATCH /api/playlists/:id answer (core/playlists/playlistRoutes.ts playlistInfo). */
  onChanged?: (info: PlaylistSummary) => void;
  onDeleted?: () => void;
  returnFocus?: ReturnFocus;
  /** "Move to folder ▸" (folder-actions.ts), after Pin: where the menu offers the user's folders. */
  folderItem?: MenuItem | null;
}

// An api() failure: the server's `error` as message, plus the HTTP status.
type ApiError = Error & { status?: number };

export interface DialogControl {
  d: HTMLDivElement;
  close(opts?: { restore?: boolean }): void;
  error(msg: string | null | undefined): void;
  busy(on: boolean): void;
}

export interface DialogOptions {
  id: string;
  title: string;
  body: string;
  submitLabel: string;
  submitClass: string;
  busyLabel: string;
  returnFocus?: ReturnFocus;
  onSubmit: (c: DialogControl) => void | Promise<void>;
  /** Selector of what gets focus first (else the submit button). */
  focus?: string;
  onClose?: (() => void) | null;
}

const MAX_NAME = 50;
const CLOSE_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>';
export const LOCK_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/></svg>';
export const GLOBE_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/></svg>';
const PEN_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/></svg>';
const TRASH_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>';
const LINK_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z"/></svg>';
const PIN_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M16 12V4h1V2H7v2h1v8l-2 2v2h5.2v6h1.6v-6H18v-2l-2-2z"/></svg>';
const DOWNLOAD_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/></svg>';
const NEXT_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 10h11v2H3zm0-4h11v2H3zm0 8h7v2H3zm13-1v8l6-4z"/></svg>';
const QUEUE_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>';
const INFO_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M11 7h2v2h-2zm0 4h2v6h-2zm1-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"/></svg>';
const CLEAR_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 11v2h10v-2H7zm5-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"/></svg>';
const PLAY_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>';

/** The current visibility as a badge: "Private" (lock) only; public shows nothing. */
export function privateBadgeHtml(extraClass = ''): string {
  return `<span class="badge badge-subtle theme-secondary playlist-private-badge ${extraClass}">${LOCK_SVG.replace('<svg ', '<svg class="icon-sm" ')}${escapeHtml(t('landing.private', 'Private'))}</span>`;
}

const api = <T = unknown>(id: string, init: RequestInit): Promise<T> => fetch(`/api/playlists/${id.split('/').map(encodeURIComponent).join('/')}`, { credentials: 'same-origin', ...init })
  .then(async (res) => {
    const body = await res.json().catch(() => ({})) as T & { error?: string };
    if (!res.ok) { const err: ApiError = new Error(body.error || 'Request failed'); err.status = res.status; throw err; }
    return body;
  });

export function setPlaylistVisibility(id: string, visibility: Visibility): Promise<PlaylistSummary | null> {
  return api<PlaylistSummary>(id, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ visibility }) })
    .catch(() => { showToast(t('playlistVisibilityError', 'Failed to update visibility'), 'error'); return null; });
}

// All songs of a playlist the library has, in the order its page shows.
async function queuePlaylist(pl: PlaylistMenuTarget, where: 'next' | 'last'): Promise<void> {
  try {
    const { songs } = await api<PlaylistSongsResponse>(`${pl.id}/songs`, {});
    const entries: QueueEntry[] = songs.filter((s) => s.available !== false).map((s) => ({
      id: s.entry_id, url: s.url, title: s.artist && !s.title.endsWith(` - ${s.artist}`) ? `${s.title} - ${s.artist}` : s.title,
      duration: s.duration_sec || 0, addedBy: s.added_by || '', thumbnail: s.thumbnail, artistName: s.artist, addedAt: s.added_at || 0,
    }));
    if (entries.length) queueSongs(inShownOrder(pl.id, entries), where);
    else showToast(t('landing.emptyPlaylist', 'This playlist has no songs yet'), 'info');
  } catch (err) {
    showToast((err as Error).message || t('error.generic', 'Something went wrong'), 'error');
  }
}

/**
 * ⋮ menu items for a playlist.
 * hooks: { onPlay?, onTogglePin?, onChanged(info), onDeleted(), returnFocus }
 */
export function playlistMenuItems(pl: PlaylistMenuTarget, hooks: PlaylistMenuHooks = {}): MenuItem[] {
  const items: MenuItem[] = [];
  if (hooks.onPlay && (pl.songCount as number) > 0) items.push({ label: t('playlistMenu.play', 'Play'), icon: PLAY_SVG, onSelect: hooks.onPlay });
  if ((pl.songCount as number) > 0) {
    const off = player.driver ? { disabled: true, description: t('queue.notWhileFollowing', 'Not while listening along') } : {};
    items.push({ label: t('queue.playNext', 'Play next'), icon: NEXT_SVG, ...off, onSelect: () => queuePlaylist(pl, 'next') });
    items.push({ label: t('queue.addToQueue', 'Add to queue'), icon: QUEUE_SVG, ...off, onSelect: () => queuePlaylist(pl, 'last') });
  }
  if (hooks.onDownload) {
    items.push({ label: hooks.downloading ? t('playlistMenu.stopDownload', 'Stop downloading') : t('playlistMenu.downloadAll', 'Download all'), icon: DOWNLOAD_SVG, onSelect: hooks.onDownload });
  }
  if (hooks.onTogglePin) {
    items.push({ label: pl.pinnedByMe ? t('sidebar.unpin', 'Unpin playlist') : t('playlist.pinPlaylist', 'Pin playlist'), icon: PIN_SVG, onSelect: hooks.onTogglePin });
  }
  if (hooks.folderItem) items.push(hooks.folderItem);
  items.push({
    label: t('playlistMenu.copyLink', 'Copy link'), icon: LINK_SVG,
    onSelect: () => copyToClipboard(`${window.location.origin}${playlistPath(pl.id)}`),
  });
  if (pl.canManage || hooks.onDetails) items.push({ divider: true });
  if (pl.canManage) {
    const priv = pl.visibility === 'private';
    items.push({ label: t('playlistMenu.rename', 'Rename'), icon: PEN_SVG, onSelect: () => openRenameDialog(pl, hooks) });
    items.push({
      label: priv ? t('playlist.makePublic', 'Make public') : t('playlist.makePrivate', 'Make private'),
      description: priv ? t('playlistMenu.publicHint', 'Every signed-in user can see and edit it.') : t('playlistMenu.privateHint', 'Only you can see it.'),
      icon: priv ? GLOBE_SVG : LOCK_SVG,
      onSelect: () => setPlaylistVisibility(pl.id, priv ? 'public' : 'private').then((info) => {
        if (!info) return;
        showToast(priv ? t('toast.nowPublic', 'Playlist is now public.') : t('toast.nowPrivate', 'Playlist is now private. Only you can see it.'), 'success');
        if (hooks.onChanged) hooks.onChanged(info);
      }),
    });
  }
  if (hooks.onDetails) items.push({ label: t('playlistMenu.details', 'Playlist details'), icon: INFO_SVG, onSelect: hooks.onDetails });
  if (pl.canManage || hooks.onClear) items.push({ divider: true });
  if (hooks.onClear) items.push({ label: t('queue.clearAll', 'Remove every song'), icon: CLEAR_SVG, theme: 'danger', onSelect: hooks.onClear });
  if (pl.canManage) items.push({ label: t('playlist.deletePlaylist', 'Delete playlist'), icon: TRASH_SVG, theme: 'danger', onSelect: () => openDeleteDialog(pl, hooks) });
  return items;
}

// ------------------------------------------------------------- dialogs

// The usual dialog (DESIGN.md "Modal dialogs"); also the folder dialogs (folder-actions.ts).
export function openDialog({ id, title, body, submitLabel, submitClass, busyLabel, returnFocus, onSubmit, focus, onClose = null }: DialogOptions): DialogControl {
  document.getElementById(id)?.remove();
  const d = document.createElement('div');
  d.id = id;
  d.className = 'app-modal';
  d.setAttribute('role', 'dialog');
  d.setAttribute('aria-modal', 'true');
  d.setAttribute('aria-labelledby', `${id}-title`);
  const back = returnFocus || document.activeElement as HTMLElement | null;
  d.innerHTML = `<form class="card app-modal-card" novalidate>
    <div class="card-header d-flex flex-row align-items-center justify-content-between gap-2">
      <h2 id="${id}-title" class="h6 mb-0">${escapeHtml(title)}</h2>
      <button class="btn-text theme-secondary btn-icon btn-sm" type="button" data-dialog-close aria-label="${escapeHtml(t('landing.cancel', 'Cancel'))}" title="${escapeHtml(t('landing.cancel', 'Cancel'))}">${CLOSE_SVG}</button>
    </div>
    <div class="card-body vstack gap-5">${body}<div class="alert theme-danger fs-sm mb-0" data-dialog-error role="alert" hidden></div></div>
    <div class="card-footer d-flex justify-content-end gap-2">
      <button class="btn" type="button" data-dialog-close>${escapeHtml(t('landing.cancel', 'Cancel'))}</button>
      <button class="${submitClass}" type="submit" data-dialog-submit>${escapeHtml(submitLabel)}</button>
    </div>
  </form>`;
  document.body.appendChild(d);
  const close = ({ restore = true }: { restore?: boolean } = {}) => {
    if (!d.isConnected) return;
    d.remove();
    const target = typeof back === 'function' ? back() : back;
    if (restore && target && document.contains(target)) target.focus({ preventScroll: true });
    if (onClose) onClose();
  };
  const form = d.querySelector('form') as HTMLFormElement;
  const submit = d.querySelector('[data-dialog-submit]') as HTMLButtonElement;
  const errEl = d.querySelector('[data-dialog-error]') as HTMLElement;
  const ctl: DialogControl = {
    d, close,
    error(msg) { errEl.textContent = msg || ''; errEl.hidden = !msg; },
    busy(on) { submit.disabled = on; submit.textContent = on ? busyLabel : submitLabel; form.setAttribute('aria-busy', String(on)); },
  };
  d.querySelectorAll('[data-dialog-close]').forEach(b => b.addEventListener('click', () => close()));
  d.addEventListener('click', (e) => { if (e.target === d) close(); });
  d.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') { e.stopPropagation(); close(); return; }
    trapFocus(d, e);
  });
  form.addEventListener('submit', (e) => { e.preventDefault(); if (!submit.disabled) onSubmit(ctl); });
  (focus ? d.querySelector(focus) as HTMLElement : submit).focus();
  return ctl;
}

export function openRenameDialog(pl: PlaylistMenuTarget, hooks: PlaylistMenuHooks = {}): void {
  const ctl = openDialog({
    id: 'rename-playlist-dialog',
    title: t('playlist.renamePlaylist', 'Rename playlist'),
    body: `<div><label for="rename-playlist-name" class="form-label fw-medium">${escapeHtml(t('landing.playlistName', 'Playlist name'))}</label>
      <input type="text" id="rename-playlist-name" class="form-control" maxlength="${MAX_NAME}" required autocomplete="off" value="${escapeHtml(pl.name || '')}" aria-describedby="rename-playlist-error">
      <div id="rename-playlist-error" class="fs-sm mt-1 new-playlist-field-error" aria-live="polite"></div></div>`,
    submitLabel: t('playlistMenu.save', 'Save'),
    busyLabel: t('playlistMenu.saving', 'Saving…'),
    submitClass: 'btn-solid theme-primary',
    returnFocus: hooks.returnFocus,
    focus: '#rename-playlist-name',
    onSubmit: async (c) => {
      const input = c.d.querySelector('#rename-playlist-name') as HTMLInputElement;
      const fieldErr = c.d.querySelector('#rename-playlist-error') as HTMLElement;
      const fail = (msg: string) => { fieldErr.textContent = msg; input.classList.add('is-invalid'); input.setAttribute('aria-invalid', 'true'); input.focus(); };
      const name = input.value.trim();
      if (!name) return fail(t('landing.nameRequired', 'Give the playlist a name.'));
      if (name === pl.name) return c.close();
      c.busy(true);
      try {
        const info = await api<PlaylistSummary>(pl.id, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ name }) });
        c.close();
        if (hooks.onChanged) hooks.onChanged(info);
      } catch (e) {
        const err = e as ApiError;
        c.busy(false);
        if (err.status === 400 || err.status === 409) fail(err.message);
        else c.error(err.message || t('error.generic', 'Something went wrong'));
      }
    },
  });
  (ctl.d.querySelector('#rename-playlist-name') as HTMLInputElement).select();
}

export function openDeleteDialog(pl: PlaylistMenuTarget, hooks: PlaylistMenuHooks = {}): void {
  const name = pl.name || pl.id;
  openDialog({
    id: 'delete-playlist-dialog',
    title: t('playlist.deletePlaylist', 'Delete playlist'),
    body: `<p class="mb-0">${escapeHtml(t('playlistMenu.confirmDelete', `Delete “${name}”? It is removed for everyone, permanently.`, { name }))}</p>`,
    submitLabel: t('playlistMenu.delete', 'Delete'),
    busyLabel: t('playlistMenu.deleting', 'Deleting…'),
    submitClass: 'btn-solid theme-danger',
    returnFocus: hooks.returnFocus,
    // Focus the safe choice first.
    focus: '.card-footer .btn',
    onSubmit: async (c) => {
      c.busy(true);
      try {
        await api(pl.id, { method: 'DELETE' });
        c.close({ restore: false });
        showToast(t('toast.playlistDeleted', 'Playlist deleted'), 'success');
        if (hooks.onDeleted) hooks.onDeleted();
      } catch (err) {
        c.busy(false);
        c.error((err as Error).message || t('playlistDeleteError', 'Failed to delete playlist'));
      }
    },
  });
}

/**
 * A yes / no question in the usual dialog: resolves true when confirmed, false
 * on Cancel, ×, Escape or a click outside. Cancel has focus first (the safe choice).
 */
export function confirmDialog({ title, message, confirmLabel, danger = false, returnFocus = null }: { title: string; message: string; confirmLabel: string; danger?: boolean; returnFocus?: ReturnFocus }): Promise<boolean> {
  return new Promise((resolve) => {
    let answer = false;
    openDialog({
      id: 'confirm-dialog',
      title,
      body: `<p class="mb-0">${escapeHtml(message)}</p>`,
      submitLabel: confirmLabel,
      busyLabel: confirmLabel,
      submitClass: `btn-solid ${danger ? 'theme-danger' : 'theme-primary'}`,
      returnFocus,
      focus: '.card-footer .btn',
      onSubmit: (c) => { answer = true; c.close(); },
      onClose: () => resolve(answer),
    });
  });
}
