// "Mark as broken — needs replacement" for library songs, plus the song
// context menu built on context-menu.ts.
//
// - A store of every song with an open report (GET /api/library?reported=1),
//   indexed by song id, YouTube id and source link so a playlist entry
//   (`library:<id>` or a YouTube URL) finds its song. Refreshed on
//   library:updated; listeners (library page, queue, player bar) re-render.
// - reportIconHtml(): the small warning icon button on a reported song; it
//   opens a popover with the report count, reasons and reporters.
// - songMenuItems(): the menu items for one song. Add new song actions here.
// - bindSongMenu(): context menu on rows of a list.
import { relativeTime } from '../../shared/relative-time.ts';
import { navigateTo, showToast, t, copyToClipboard, tf } from '../../shared/ui.ts';
import { coverHtml } from '../../shared/covers.ts';
import { artistPath } from '../../router.ts';
import { player } from '../../player/player.ts';
import { queueSongs } from '../../player/queue-panel.ts';
import { isFullPlayerOpen } from '../../player/full-player.ts';
import { leaveOverlays } from '../../shared/overlay-history.ts';
import { artistsOf } from '../artists/artist-credit.ts';
import { albumOf } from './album-store.ts';
import { albumPath } from './albums.ts';
import { bindContextMenu, openContextMenu, closeContextMenu, isContextMenuOpen } from '../../shared/context-menu.ts';
import { addToPlaylistItem } from '../playlists/add-to-playlist.ts';
import { openReplaceDialog } from './replace-dialog.ts';
import { songMenuGroups, songSourceLink, sourceSubmenu } from './song-menu-rules.ts';
import type { SongMenuKey } from './song-menu-rules.ts';
import { maybeById } from '../../shared/dom.ts';
import type { MenuItem } from '../../shared/context-menu.ts';
import type { ApiError, LibraryListResponse, LibrarySong, LibrarySongResponse, SongReport, SongReportResponse, Track } from '../../shared/types.ts';

/** Which song: a library song id, or a queue / player url (`library:<id>` or a YouTube url). */
export interface SongRef {
  songId?: string | null;
  url?: string | null;
}

/** One song as the song menu sees it (a row's describe(), the player bar's current song). */
export interface MenuSong extends SongRef {
  title?: string;
  artist?: string | null;
  youtubeId?: string | null;
  sourceUrl?: string | null;
  /** The song as the player plays it: Play next and Add to queue. */
  track?: Track | null;
  album?: string | null;
  /** Only on a row of the queue: out of it. */
  onRemoveFromQueue?: (() => void) | null;
  /** Only on a playlist row the viewer may edit (song-menu-rules.ts canRemoveFromPlaylist). */
  onRemove?: (() => void) | null;
}

export interface ReportDialogOptions {
  songId: string;
  title?: string;
  artist?: string | null;
  /** The viewer's own open report: the dialog edits it. */
  current?: SongReport | null;
  returnFocus?: HTMLElement | null;
}

// The dialog element keeps where focus goes back to on close.
type ReportDialog = HTMLDivElement & { _returnFocus?: HTMLElement | null };

const MAX_REASON = 200;
// Stored in English whoever picks them, shown in the reader's language.
const PRESET_REASONS: readonly [reason: string, key: string][] = [
  ['Wrong song', 'wrongSong'], ['Bad audio', 'badAudio'], ['Cut off', 'cutOff'], ['Too quiet / too loud', 'loudness'],
];
const presetText = ([reason, key]: readonly [string, string]): string => t(`reports.reason.${key}`, reason);
const shownReason = (reason: string): string => { const p = PRESET_REASONS.find(([r]) => r === reason); return p ? presetText(p) : reason; };
const storedReason = (text: string): string => PRESET_REASONS.find((p) => presetText(p) === text)?.[0] ?? text;

const store: {
  byId: Map<string, LibrarySong>;
  byYoutube: Map<string, string>;
  bySource: Map<string, string>;
  loaded: boolean;
  timer: ReturnType<typeof setTimeout> | undefined;
  seq: number;
} = {
  byId: new Map(),     // song id -> public song (with reports)
  byYoutube: new Map(),
  bySource: new Map(),
  loaded: false,
  timer: undefined,
  seq: 0,
};
const listeners = new Set<() => void>();
// An undefined url is cached too (resolveSongId without a url), as before.
const resolved = new Map<string | null | undefined, string | null>(); // queue url -> song id | null (cache of lookups)
const songDetails = new Map<string, Partial<LibrarySong>>(); // song id -> { youtube_id, source_url } (cache for the menu)

function escapeHtml(value: unknown): string {
  return String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' } as Record<string, string>)[c]);
}

function youtubeIdFromUrl(url: string | null | undefined): string | null {
  const m = /(?:[?&]v=|youtu\.be\/|\/shorts\/|\/embed\/)([A-Za-z0-9_-]{11})/.exec(String(url || ''));
  return m ? m[1] : null;
}

export function onReportsChange(fn: () => void): () => boolean {
  listeners.add(fn);
  return () => listeners.delete(fn);
}

function setSongs(songs: LibrarySong[]): void {
  store.byId.clear(); store.byYoutube.clear(); store.bySource.clear();
  for (const s of songs) {
    if (!s || !s.report_count) continue;
    store.byId.set(s.id, s);
    if (s.youtube_id) store.byYoutube.set(s.youtube_id, s.id);
    if (s.source_url) store.bySource.set(s.source_url, s.id);
  }
  store.loaded = true;
  listeners.forEach((fn) => { try { fn(); } catch (err) { console.error(err); } });
}

export async function loadReports(): Promise<void> {
  const mine = ++store.seq;
  try {
    const res = await fetch('/api/library?reported=1&limit=1000', { credentials: 'same-origin' });
    if (!res.ok) return;
    const data = await res.json() as LibraryListResponse;
    if (mine !== store.seq) return;
    setSongs(data.songs || []);
  } catch {}
}

// library:updated (any change: upload, replace, delete, reports) -> reload, coalesced.
export function handleReportsUpdated(): void {
  // Also on uploads: a song that was "not in the library" may be there now.
  resolved.clear();
  songDetails.clear();
  clearTimeout(store.timer);
  store.timer = setTimeout(loadReports, 150);
}

export function reportsLoaded(): boolean {
  return store.loaded;
}

export function reportedCount(): number {
  return store.byId.size;
}

/** The library song id a queue/player url refers to, if known without asking the server. */
function knownSongId(url: string | null | undefined): string | null | undefined {
  if (!url) return null;
  if (url.startsWith('library:')) return url.slice(8);
  const yt = youtubeIdFromUrl(url);
  if (yt && store.byYoutube.has(yt)) return store.byYoutube.get(yt);
  if (store.bySource.has(url)) return store.bySource.get(url);
  return resolved.get(url) || null;
}

/** Open reports of a song, by song id or by a queue url. */
export function reportsFor({ songId, url }: SongRef = {}): SongReport[] {
  const id = songId || knownSongId(url);
  const song = id ? store.byId.get(id) : null;
  return song ? song.reports || [] : [];
}

/** Resolve a queue / player url to a library song id (asks the server for YouTube urls). */
export async function resolveSongId({ songId, url }: SongRef = {}): Promise<string | null> {
  if (songId) return songId;
  const known = knownSongId(url);
  if (known) return known;
  if (resolved.has(url)) return resolved.get(url) as string | null;
  const yt = youtubeIdFromUrl(url);
  let id: string | null = null;
  if (yt) {
    try {
      const res = await fetch(`/api/library?youtube_id=${encodeURIComponent(yt)}&limit=1`, { credentials: 'same-origin' });
      if (res.ok) { const data = await res.json() as LibraryListResponse; id = data.songs && data.songs[0] ? data.songs[0].id : null; }
    } catch {}
  }
  resolved.set(url, id);
  return id;
}

const relative = (value: string): string => relativeTime(Date.parse(value));
const reporter = (r: SongReport): string => (r.mine ? t('social.you', 'you') : r.reported_by);

// What a report says: its reason, or that the player filed it by itself.
function reasonText(r: SongReport): string {
  if (r.auto) return t('reports.autoReason', 'Failed to play (reported automatically)');
  return r.reason ? shownReason(r.reason) : t('reports.noReason', 'No reason given');
}

/** One line per report: "“Wrong song” · Ayşe, 2h ago". */
export function reportLines(reports: SongReport[] | null | undefined): string[] {
  return (reports || []).map((r) => `${r.reason && !r.auto ? `“${shownReason(r.reason)}”` : reasonText(r)} · ${reporter(r)}, ${relative(r.updated_at || r.created_at)}`);
}

function reportSummary(n: number): string {
  return n === 1 ? t('reports.summaryOne', 'Needs replacement: marked as broken by 1 person') : tf('reports.summaryMany', 'Needs replacement: marked as broken by {count} people', { count: n });
}

const WARN_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"/></svg>';

/**
 * The small warning icon on a reported song (empty string when there are no
 * reports). A real button: clicking it opens the details popover
 * (bindSongMenu / bindReportIcons wire the click).
 */
export function reportIconHtml(reports: SongReport[] | null | undefined): string {
  if (!reports || !reports.length) return '';
  const label = `${reportSummary(reports.length)}. ${t('reports.showDetails', 'Show details')}`;
  return `<button type="button" class="btn-text theme-warning btn-icon btn-xs song-broken-btn" aria-haspopup="dialog" aria-expanded="false" aria-label="${escapeHtml(label)}" title="${escapeHtml(reportSummary(reports.length))}">${WARN_ICON}</button>`;
}

/** The details popover of a reported song, under its icon. */
export function openReportPopover(anchor: HTMLElement, reports: SongReport[] | null | undefined): void {
  if (!reports || !reports.length) return;
  if (isContextMenuOpen() && anchor.getAttribute('aria-expanded') === 'true') { closeContextMenu(); return; }
  const n = reports.length;
  const items: MenuItem[] = [{ header: n === 1 ? t('reports.headOne', 'Needs replacement · 1 report') : tf('reports.headMany', 'Needs replacement · {count} reports', { count: n }) }];
  for (const r of reports) {
    items.push({ text: reasonText(r) });
    items.push({ text: `${reporter(r)}, ${relative(r.updated_at || r.created_at)}`, muted: true });
  }
  openContextMenu({ anchor }, items, { kind: 'popover', label: reportSummary(n), trigger: anchor });
}

/** Clicks on report icons inside root open the popover. describe(icon) -> reports. */
export function bindReportIcons(root: HTMLElement | null, getReports: (icon: HTMLElement) => SongReport[] | null | undefined): void {
  if (!root) return;
  root.addEventListener('click', (e) => {
    const icon = (e.target as Element).closest<HTMLElement>('.song-broken-btn');
    if (!icon || !root.contains(icon)) return;
    e.preventDefault();
    e.stopPropagation();
    openReportPopover(icon, getReports(icon));
  });
}

// --- Mark / unmark ---------------------------------------------------------

// auto: the player's own report of a song that failed to play (playback-failures.ts).
export async function sendReport(songId: string, reason: string | undefined, { auto = false }: { auto?: boolean } = {}): Promise<SongReportResponse> {
  const res = await fetch(`/api/library/${encodeURIComponent(songId)}/report`, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(auto ? { auto: true } : { reason }),
  });
  const data = await res.json().catch(() => ({})) as SongReportResponse & Partial<ApiError>;
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

export async function unmarkBroken(songId: string): Promise<void> {
  try {
    const res = await fetch(`/api/library/${encodeURIComponent(songId)}/report`, { method: 'DELETE', credentials: 'same-origin' });
    const data = await res.json().catch(() => ({})) as Partial<ApiError>;
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    showToast(t('reports.unmarked', 'Unmarked: no longer reported by you'), 'success');
    loadReports();
  } catch (err) {
    showToast(tf('reports.unmarkFailed', 'Could not unmark: {error}', { error: (err as Error).message }), 'error');
  }
}

function closeReportDialog(): void {
  const d = maybeById<ReportDialog>('report-dialog');
  if (d) {
    const back = d._returnFocus;
    d.remove();
    if (back && document.contains(back)) back.focus({ preventScroll: true });
  }
}

export function isReportDialogOpen(): boolean {
  return !!maybeById('report-dialog');
}

/** The "Mark as broken" dialog: optional reason (presets or free text). */
export function openReportDialog({ songId, title, artist, current = null, returnFocus = null }: ReportDialogOptions): void {
  closeReportDialog();
  const dialog: ReportDialog = document.createElement('div');
  dialog.id = 'report-dialog';
  dialog.className = 'app-modal report-overlay';
  dialog.setAttribute('role', 'dialog');
  dialog.setAttribute('aria-modal', 'true');
  dialog.setAttribute('aria-labelledby', 'report-title');
  dialog._returnFocus = returnFocus || document.activeElement as HTMLElement | null;
  const editing = !!current;
  dialog.innerHTML = `<form class="card app-modal-card report-form" novalidate>
    <div class="card-header d-flex flex-row align-items-center justify-content-between gap-2">
      <h2 id="report-title" class="h6 mb-0 text-truncate">${escapeHtml(editing ? t('reports.editTitle', 'Edit your report') : t('songMenu.markBroken', 'Mark as broken'))}</h2>
      <button class="btn-text theme-secondary btn-icon btn-sm report-close" type="button" aria-label="${escapeHtml(t('common.close', 'Close'))}"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg></button>
    </div>
    <div class="card-body vstack gap-4">
      <p class="fs-sm fg-3 mb-0"><span class="fg-2">${escapeHtml([title || t('library.unknownSong', 'Unknown song'), artist].filter(Boolean).join(' · '))}</span>. ${escapeHtml(t('reports.explain', 'It gets a warning icon for everyone until someone replaces its audio.'))}</p>
      <div>
        <div class="form-label" id="report-presets-label">${escapeHtml(t('reports.whatIsWrong', 'What is wrong?'))} <span class="fg-3">${escapeHtml(t('common.optional', '(optional)'))}</span></div>
        <div class="d-flex flex-wrap gap-2 mb-3" role="group" aria-labelledby="report-presets-label">
          ${PRESET_REASONS.map((p) => `<button type="button" class="btn btn-sm report-preset" data-reason="${escapeHtml(presetText(p))}">${escapeHtml(presetText(p))}</button>`).join('')}
        </div>
        <input class="form-control" id="report-reason" maxlength="${MAX_REASON}" autocomplete="off" placeholder="${escapeHtml(t('reports.describe', 'Or describe it…'))}" aria-label="${escapeHtml(t('reports.reasonLabel', 'Reason'))}" aria-describedby="report-count" value="${escapeHtml(current && current.reason ? shownReason(current.reason) : '')}">
        <div class="fs-xs fg-4 text-end mt-1" id="report-count"></div>
      </div>
      <div class="alert theme-danger fs-sm mb-0 report-error" role="alert" hidden></div>
    </div>
    <div class="card-footer d-flex justify-content-end gap-2">
      <button class="btn report-cancel" type="button">${escapeHtml(t('landing.cancel', 'Cancel'))}</button>
      <button class="btn-solid theme-primary report-submit" type="submit">${escapeHtml(editing ? t('reports.update', 'Update') : t('songMenu.markBroken', 'Mark as broken'))}</button>
    </div>
  </form>`;
  document.body.appendChild(dialog);
  const input = dialog.querySelector('#report-reason') as HTMLInputElement;
  const count = dialog.querySelector('#report-count') as HTMLElement;
  const err = dialog.querySelector('.report-error') as HTMLElement;
  const syncCount = () => {
    count.textContent = `${input.value.length}/${MAX_REASON}`;
    dialog.querySelectorAll<HTMLButtonElement>('.report-preset').forEach((b) => {
      const on = b.dataset.reason === input.value.trim();
      b.classList.toggle('active', on);
      b.setAttribute('aria-pressed', String(on));
    });
  };
  syncCount();
  input.addEventListener('input', syncCount);
  dialog.querySelectorAll<HTMLButtonElement>('.report-preset').forEach((b) => b.addEventListener('click', () => {
    input.value = input.value.trim() === b.dataset.reason ? '' : b.dataset.reason as string;
    syncCount();
    input.focus();
  }));
  (dialog.querySelector('.report-close') as HTMLButtonElement).addEventListener('click', closeReportDialog);
  (dialog.querySelector('.report-cancel') as HTMLButtonElement).addEventListener('click', closeReportDialog);
  dialog.addEventListener('click', (e) => { if (e.target === dialog) closeReportDialog(); });
  dialog.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); closeReportDialog(); } });
  (dialog.querySelector('form') as HTMLFormElement).addEventListener('submit', async (e) => {
    e.preventDefault();
    err.hidden = true;
    const submit = dialog.querySelector('.report-submit') as HTMLButtonElement;
    submit.disabled = true;
    try {
      await sendReport(songId, storedReason(input.value.trim()));
      closeReportDialog();
      showToast(editing ? t('reports.updated', 'Report updated') : tf('reports.marked', 'Marked “{title}” as broken', { title: title || t('library.unknownSong', 'Unknown song') }), 'success');
      loadReports();
    } catch (ex) {
      err.textContent = tf('reports.markFailed', 'Could not mark it: {error}', { error: (ex as Error).message });
      err.hidden = false;
      submit.disabled = false;
    }
  });
  input.focus();
}

// --- Menu ------------------------------------------------------------------

const ICONS = {
  open: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"/></svg>',
  link: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M3.9 12a3.1 3.1 0 0 1 3.1-3.1h4V7H7a5 5 0 0 0 0 10h4v-1.9H7A3.1 3.1 0 0 1 3.9 12zM8 13h8v-2H8v2zm9-6h-4v1.9h4a3.1 3.1 0 0 1 0 6.2h-4V17h4a5 5 0 0 0 0-10z"/></svg>',
  broken: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"/></svg>',
  unmark: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.47 2 2 6.47 2 12s4.47 10 10 10 10-4.47 10-10S17.53 2 12 2zm5 13.59L15.59 17 12 13.41 8.41 17 7 15.59 10.59 12 7 8.41 8.41 7 12 10.59 15.59 7 17 8.41 13.41 12 17 15.59z"/></svg>',
  next: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M3 10h11v2H3zm0-4h11v2H3zm0 8h7v2H3zm13-1v8l6-4z"/></svg>',
  queue: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>',
  artist: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z"/></svg>',
  album: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 14.5c-2.49 0-4.5-2.01-4.5-4.5S9.51 7.5 12 7.5s4.5 2.01 4.5 4.5-2.01 4.5-4.5 4.5zm0-5.5c-.55 0-1 .45-1 1s.45 1 1 1 1-.45 1-1-.45-1-1-1z"/></svg>',
  replace: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M6.99 11 3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z"/></svg>',
  source: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm0 14H4V6h16v12zM9.5 8.5v7l6-3.5-6-3.5z"/></svg>',
  remove: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 11v2h10v-2H7zm5-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"/></svg>',
  edit: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/></svg>',
};

async function loadSongDetails(songId: string): Promise<Partial<LibrarySong>> {
  if (songDetails.has(songId)) return songDetails.get(songId) as Partial<LibrarySong>;
  let details: Partial<LibrarySong> = {};
  try {
    const res = await fetch(`/api/library/${encodeURIComponent(songId)}`, { credentials: 'same-origin' });
    if (res.ok) {
      // GET /api/library/:id answers { song }; a bare song is taken as is.
      const data = await res.json() as Partial<LibrarySongResponse> & Partial<LibrarySong>;
      details = data.song || data;
      songDetails.set(songId, details);
    }
  } catch {}
  return details;
}

// Source ▸ Open in new tab / Copy YouTube link. No source link: no item at all.
function sourceItems(link: ReturnType<typeof songSourceLink>): MenuItem[] {
  const plan = sourceSubmenu(link);
  if (!plan) return [];
  const label = t('songMenu.source', 'Source');
  return [{
    label,
    icon: ICONS.source,
    submenu: {
      label,
      backLabel: t('addTo.back', 'Back'),
      items: () => [
        { label: t('songMenu.openNewTab', 'Open in new tab'), icon: ICONS.open, onSelect: () => window.open(plan.openUrl, '_blank', 'noopener,noreferrer') },
        { label: t(plan.copyKey, plan.copyFallback), icon: ICONS.link, onSelect: () => copyToClipboard(plan.copyUrl) },
      ],
    },
  }];
}

// Out of the full player the sheet goes first, so Back does not pass it again.
const goTo = (path: string): void => { if (isFullPlayerOpen()) leaveOverlays(() => navigateTo(path)); else navigateTo(path); };

function artistItem(credit: string | null | undefined): MenuItem | null {
  const artists = artistsOf(credit);
  const label = t('songMenu.goToArtist', 'Go to artist');
  if (!artists.length) return null;
  if (artists.length === 1) return { label, icon: ICONS.artist, onSelect: () => goTo(artistPath(artists[0].key)) };
  return {
    label,
    icon: ICONS.artist,
    submenu: { label, backLabel: t('addTo.back', 'Back'), items: () => artists.map((a) => ({ label: a.name, onSelect: () => goTo(artistPath(a.key)) })) },
  };
}

/**
 * Menu items for one song, in the one order of song-menu-rules.ts songMenuGroups.
 * song: { songId?, url?, title, artist, youtubeId?, sourceUrl?, track?, onRemove?,
 * onRemoveFromQueue? }. Resolves the library song first (a playlist entry may be a
 * YouTube url).
 */
export async function songMenuItems(song: MenuSong, { returnFocus = null }: { returnFocus?: HTMLElement | null } = {}): Promise<MenuItem[]> {
  const songId = await resolveSongId(song);
  // The row may not know them: a queue entry is only a url, the player a track.
  const details = songId && (!(song.youtubeId || song.sourceUrl) || song.album === undefined) ? await loadSongDetails(songId) : {};
  const known = { youtubeId: song.youtubeId || details.youtube_id, sourceUrl: song.sourceUrl || details.source_url, url: song.url };
  const link = songSourceLink(songId ? known : song);
  const album = albumOf(song.album ?? details.album, song.artist || details.artist);
  const goToArtist = artistItem(song.artist || details.artist);
  const reports = songId ? reportsFor({ songId }) : [];
  const mine = reports.find((rep) => rep.mine);
  const target = { songId: songId || '', title: song.title, artist: song.artist, returnFocus };
  // Following someone there is no queue: they choose what plays.
  const track = songId && song.track && !player.driver ? song.track : null;
  const noQueue = !songId ? t('addTo.notYet', 'Not in the library yet') : player.driver ? t('queue.notWhileFollowing', 'Not while listening along') : undefined;

  const items: Record<SongMenuKey, () => MenuItem[]> = {
    removeFromQueue: () => [{ label: t('queue.remove', 'Remove from queue'), icon: ICONS.remove, onSelect: song.onRemoveFromQueue as () => void }],
    playNext: () => [{ label: t('queue.playNext', 'Play next'), icon: ICONS.next, disabled: !track, description: noQueue, onSelect: () => queueSongs([track as Track], 'next') }],
    addToQueue: () => [{ label: t('queue.addToQueue', 'Add to queue'), icon: ICONS.queue, disabled: !track, onSelect: () => queueSongs([track as Track], 'last') }],
    addToPlaylist: () => [addToPlaylistItem(songId ? { ...known, songId, title: song.title } : {})],
    goToArtist: () => [goToArtist as MenuItem],
    goToAlbum: () => [{ label: t('songMenu.goToAlbum', 'Go to album'), icon: ICONS.album, onSelect: () => goTo(albumPath((album as { key: string }).key)) }],
    source: () => sourceItems(link),
    broken: () => {
      if (!songId) return [{ label: t('songMenu.markBroken', 'Mark as broken'), icon: ICONS.broken, disabled: true }];
      if (mine) {
        return [
          { label: t('songMenu.editReport', 'Edit broken report…'), icon: ICONS.edit, description: reasonText(mine), onSelect: () => openReportDialog({ ...target, current: mine }) },
          { label: t('songMenu.unmarkBroken', 'Unmark broken'), icon: ICONS.unmark, onSelect: () => unmarkBroken(songId) },
        ];
      }
      return [{
        label: t('songMenu.markBroken', 'Mark as broken'),
        icon: ICONS.broken,
        description: !reports.length ? undefined : reports.length === 1 ? t('songMenu.reportedByOne', 'Already reported by 1 person') : tf('songMenu.reportedByMany', 'Already reported by {count} people', { count: reports.length }),
        onSelect: () => openReportDialog(target),
      }];
    },
    replace: () => [{ label: t('songMenu.replaceWith', 'Replace with…'), icon: ICONS.replace, onSelect: () => openReplaceDialog({ songId: songId as string, returnFocus }) }],
    removeFromPlaylist: () => [{ label: t('songMenu.removeFromPlaylist', 'Remove from playlist'), icon: ICONS.remove, theme: 'danger', onSelect: song.onRemove as () => void }],
  };
  const groups = songMenuGroups({
    inQueue: !!song.onRemoveFromQueue, inLibrary: !!songId, artists: goToArtist ? 1 : 0, hasAlbum: !!album,
    hasSource: !!sourceSubmenu(link), removable: typeof song.onRemove === 'function',
  });
  return [
    { header: song.title || t('library.unknownSong', 'Unknown song'), sub: song.artist || '', cover: coverHtml({ ...known, artist: song.artist, thumbnail: song.track?.thumbnail }) },
    ...groups.flatMap((g, i) => [...(i ? [{ divider: true }] : []), ...g.flatMap((k) => items[k]())]),
  ];
}

/**
 * Context menu on a list's song rows. describe(row) -> { songId?, url?, title, artist } | null.
 */
export function bindSongMenu(root: HTMLElement | null, rowSelector: string, describe: (row: HTMLElement) => MenuSong | null | undefined): void {
  bindReportIcons(root, (icon) => {
    const row = icon.closest<HTMLElement>(rowSelector);
    const d = row ? describe(row) : null;
    return d ? reportsFor(d) : [];
  });
  bindContextMenu(root, {
    rowSelector,
    triggerSelector: '.song-menu-btn',
    label: (row) => { const d = describe(row); return d && d.title ? tf('songMenu.actionsFor', 'Actions for {title}', { title: d.title }) : t('songMenu.actions', 'Song actions'); },
    getItems: (row) => {
      const d = describe(row);
      return d ? songMenuItems(d, { returnFocus: row.querySelector<HTMLElement>('.song-menu-btn') || row }) : null;
    },
  });
}

/** The visible "⋮" button that opens a row's menu (keyboard / touch). */
export function songMenuButtonHtml(title: string | null | undefined, extraClass = ''): string {
  return `<button class="btn-text theme-secondary btn-icon btn-sm song-menu-btn${extraClass ? ` ${extraClass}` : ''}" type="button" aria-haspopup="menu" aria-expanded="false" aria-label="${escapeHtml(tf('songMenu.moreFor', 'More actions for {title}', { title: title || t('songMenu.thisSong', 'this song') }))}" title="${escapeHtml(t('songMenu.more', 'More actions'))}"><svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"/></svg></button>`;
}
