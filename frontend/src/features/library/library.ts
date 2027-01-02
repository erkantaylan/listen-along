// The library (an overlay over the page, like any page of its own): every song as
// one continuous list, requests, downloads, albums (albums.ts) and the songs marked
// broken. The list is windowed and loads 100 songs at a time as it is scrolled;
// playing a row plays the whole result, started with what is here and completed
// while it plays.
import { state } from '../../shared/state.ts';
import { escapeHtml, navigateTo, showToast, notifyViewChange, t } from '../../shared/ui.ts';
import { byId, maybeById } from '../../shared/dom.ts';
import { libraryPath, basePath } from '../../router.ts';
import type { LibraryState, LibraryTab, LibrarySort, RequestStatus } from '../../router.ts';
import { player } from '../../player/player.ts';
import { setupDownloads, showDownloads, hideDownloads } from './jobs.ts';
import { clearReplacedFailure } from '../../player/playback-failures.ts';
import { createVirtualList } from '../../shared/virtual-list.ts';
import type { VirtualList } from '../../shared/virtual-list.ts';
import { createListTools, noMatchHtml } from '../../shared/list-tools.ts';
import type { ListTools } from '../../shared/list-tools.ts';
import { BAR_HEIGHT, setupPageBar, syncPlayButtons } from '../../shared/page-head.ts';
import { coverHtml } from '../../shared/covers.ts';
import { bindSongTable, emptyRowHtml, paintPlaying, rowIndexOf, skeletonListHtml, skeletonRowHtml, songHeadHtml, songRowHtml } from './song-table.ts';
import { addedDateLabel } from '../queue/queue-format.ts';
import { onArtistIndex } from '../artists/artist-credit.ts';
import { isUnplayable, onFailuresChange, unplayableBadgeHtml } from '../../player/playback-failures.ts';
import { hideAlbums, pressAlbumPlay, setupAlbums, showAlbums } from './albums.ts';
import { playlistTitle } from '../playlists/playlist.ts';
import type { Sort, SortKey } from '../../shared/song-sort.ts';
import { bindSongMenu, songMenuButtonHtml, reportIconHtml, reportLines, reportsFor, onReportsChange, reportedCount, reportsLoaded, handleReportsUpdated, isReportDialogOpen } from './song-reports.ts';
import { isContextMenuOpen } from '../../shared/context-menu.ts';
import { addSongToPlaylist } from '../playlists/add-to-playlist.ts';
import type { ApiError, LibraryListResponse, LibrarySong, LibraryUpdatedPayload, RequestListResponse, SongRequest, Track } from '../../shared/types.ts';

/** What libraryTrack needs of a song: a LibrarySong, or the lean StationSong / ArtistSong rows (Radio, the artist page). */
export type TrackSource = Pick<LibrarySong, 'id' | 'title' | 'artist' | 'youtube_id' | 'file_version' | 'duration_sec'>;

/** library:updated as read here: every LibraryUpdatedPayload variant fits, each field optional. */
export interface LibraryUpdatedView {
  removed?: string;
  reports?: { id: string };
  song?: LibrarySong;
  replaced?: Extract<LibraryUpdatedPayload, { replaced: unknown }>['replaced'];
  details?: Extract<LibraryUpdatedPayload, { details: unknown }>['details'];
}

// The overlay's own state: the URL's LibraryState plus what the page keeps.
interface LibraryPage extends LibraryState {
  open: boolean;
  /** By position in the result; a hole is a song not loaded yet. */
  songs: (LibrarySong | undefined)[];
  loaded: boolean;
  failed: boolean;
  total: number;
  searchTimer: ReturnType<typeof setTimeout> | undefined;
  loadSeq: number;
}

const PAGE_SIZE = 100;
/** What an old bookmark's ?page= counted in. */
const OLD_PAGE_SIZE = 20;
/** The most the server gives in one answer. */
const FETCH_MAX = 1000;

let tools: ListTools | null = null;

const lib: LibraryPage = {
  open: false,
  tab: 'library',
  songs: [],
  loaded: false,
  failed: false,
  total: 0,
  page: 0,
  query: '',
  sort: 'recent',
  requestStatus: 'pending',
  searchTimer: undefined,
  loadSeq: 0,
};

const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));
const language = (): string | undefined => (window.i18n && window.i18n.getLanguage && window.i18n.getLanguage()) || undefined;
const numberText = (n: number): string => n.toLocaleString(language());

// --- Playing ----------------------------------------------------------------

// Library songs as player tracks. Queue entries refer to library songs as
// `library:<id>`, so the same song playing from a playlist also counts.
export function libraryTrack(song: TrackSource): Track {
  return {
    libraryId: song.id,
    url: `library:${song.id}`,
    // The file version makes the url change when the audio is replaced.
    src: `/api/library/${encodeURIComponent(song.id)}/file${song.file_version ? `?v=${encodeURIComponent(song.file_version)}` : ''}`,
    title: song.title,
    artist: song.artist || '',
    youtubeId: song.youtube_id || null,
    thumbnail: song.youtube_id ? `https://i.ytimg.com/vi/${encodeURIComponent(song.youtube_id)}/hqdefault.jpg` : null,
    duration: song.duration_sec || 0,
  };
}

// songId: a row's data-id (always set on the rows this page renders).
function isCurrentSong(songId: string | undefined): boolean {
  const t = player.track;
  return !!t && !!songId && (t.libraryId === songId || t.url === `library:${songId}`);
}

const isCurrentRow = (index: number): boolean => isCurrentSong(lib.songs[index]?.id);
const isContext = (): boolean => !!player.track && player.context?.type === 'library';

function syncPlay(): void {
  syncPlayButtons(lib.album ? ['libpage-play'] : ['libpage-play', 'libpage-bar-play'], { sounding: isContext() && player.isPlaying, disabled: !lib.total, play: t('player.play', 'Play'), pause: t('player.pause', 'Pause') });
}
function paint(): void {
  if (!lib.open) return;
  if (view) paintPlaying(view, isCurrentRow);
  syncPlay();
}

// Play from a row: everything the list would show, in its order. What is loaded
// starts at once; the rest is fetched (1000 at a time) and takes its place in the
// player while the song plays. The song already playing is only resumed.
let fillSeq = 0;
async function playFrom(index: number): Promise<void> {
  const song = lib.songs[index];
  if (!song) return;
  if (isCurrentSong(song.id)) { if (!player.isPlaying) player.play(); return; }
  const here = lib.songs.filter((s): s is LibrarySong => !!s);
  player.playFrom({ type: 'library' }, here.map(libraryTrack), here.indexOf(song));
  const seq = ++fillSeq;
  if (here.length >= lib.total) return;
  const params = songParams();
  const all: LibrarySong[] = [];
  try {
    for (let total = Infinity; all.length < total;) {
      const data = await fetchSongs(params, all.length, FETCH_MAX);
      if (!data.songs.length) break;
      all.push(...data.songs);
      total = data.total;
    }
  } catch { return; } // what was loaded plays on
  // Another list (or another search of this one) plays by now.
  if (seq !== fillSeq || player.context?.type !== 'library') return;
  player.replaceQueue({ type: 'library' }, all.map(libraryTrack));
}

function relativeDate(value: string | number): string {
  const ts = typeof value === 'number' ? value : Date.parse(value);
  if (!Number.isFinite(ts)) return '';
  const s = Math.max(0, (Date.now() - ts) / 1000);
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)}m ago`;
  if (s < 86400) return `${Math.floor(s / 3600)}h ago`;
  if (s < 86400 * 30) return `${Math.floor(s / 86400)}d ago`;
  return new Date(ts).toLocaleDateString();
}

function thumbHtml(youtubeId: string | null, artist?: string | null): string {
  return coverHtml({ youtubeId, artist }, 'libpage-thumb');
}

// Who a song is from: its uploader; the whole story ("uploaded by
// living-room-pc (Ayşe), asked by Ada") is the cell's tooltip.
function uploaderTitle(song: LibrarySong): string {
  const who = song.uploaded_by || '';
  const by = song.uploaded_by_worker ? tf('library.uploadedBy', 'uploaded by {worker} ({name})', { worker: song.uploaded_by_worker, name: who }) : who;
  return song.requested_by ? `${by} · ${tf('library.askedBy', 'asked by {name}', { name: song.requested_by })}` : by;
}

// Opened over a playlist: where Add puts a song, and the way back to it.
function updateContext(): void {
  const el = maybeById('libpage-context');
  if (!el) return;
  const over = !!state.playlistId;
  el.hidden = !over || !state.canEdit || lib.tab !== 'library';
  el.textContent = over ? tf('search.addingTo', 'Adding to: {name}', { name: playlistTitle(state.playlistName, state.playlistId) }) : '';
  byId('libpage-close').hidden = !over && !lib.album;
  if (!lib.album) byId('libpage-bar-name').textContent = t('library.title', 'Library');
}

// --- Songs ----------------------------------------------------------------

// Queue entries point at library songs by url: `library:<uuid>`, or the
// YouTube watch URL for songs with a YouTube id (backend library.queueUrlFor).
// Older entries may carry the song's source_url instead.
function youtubeIdFromUrl(url: string): string | null {
  const m = /(?:[?&]v=|youtu\.be\/|\/shorts\/|\/embed\/)([A-Za-z0-9_-]{11})/.exec(url);
  return m ? m[1] : null;
}

function queuedKeys(): Set<string> {
  const keys = new Set<string>();
  for (const item of state.queue || []) {
    if (!item || !item.url) continue;
    keys.add(item.url);
    const yt = youtubeIdFromUrl(item.url);
    if (yt) keys.add(`yt:${yt}`);
  }
  return keys;
}

function isQueued(song: LibrarySong, keys: Set<string>): boolean {
  return keys.has(`library:${song.id}`)
    || (!!song.youtube_id && keys.has(`yt:${song.youtube_id}`))
    || (!!song.source_url && keys.has(song.source_url));
}

const ADD_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M13 7h-2v4H7v2h4v4h2v-4h4v-2h-4V7zm-1-5C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z"/></svg>';
const ADDED_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/></svg>';
const adding = (): boolean => !!state.playlistId && state.canEdit;

// Over an editable playlist every row has a one-step Add: +, a check once it is in
// (it can still be added again, after a question).
function setAddButton(btn: HTMLButtonElement, song: LibrarySong, keys: Set<string>): void {
  const queued = isQueued(song, keys);
  btn.classList.toggle('added', queued);
  btn.innerHTML = queued ? ADDED_SVG : ADD_SVG;
  const label = queued ? tf('library.addAgain', '{title} is in this playlist. Add it again', { title: song.title }) : tf('library.addNamed', 'Add {title} to this playlist', { title: song.title });
  btn.setAttribute('aria-label', label);
  btn.title = label;
}

// Called whenever the queue (or the playlist) changes, so the buttons follow
// songs being added elsewhere or removed from the queue.
let addsShown = false;
export function refreshLibraryAddButtons(): void {
  if (!lib.open) return;
  updateContext();
  if (addsShown !== adding()) { renderSongs(); return; }
  const keys = queuedKeys();
  document.querySelectorAll<HTMLButtonElement>('#libpage-list .libpage-add').forEach((btn) => {
    const song = lib.songs[Number(btn.dataset.index)];
    if (song) setAddButton(btn, song, keys);
  });
}

let view: VirtualList | null = null;
function listView(): VirtualList {
  if (!view) {
    view = createVirtualList({
      list: byId('libpage-list'),
      scroller: byId('libpage-body'),
      stickyTop: () => BAR_HEIGHT + (byId('libpage-head').offsetHeight || 0),
    });
  }
  return view;
}

function songRow(index: number): string {
  const song = lib.songs[index];
  if (!song) { wantPage(index); return skeletonRowHtml(index); }
  // Open "needs replacement" reports: the live store, else what the list sent.
  const reports = reportsLoaded() ? reportsFor({ songId: song.id }) : (song.reports || []);
  const track = { url: `library:${song.id}`, libraryId: song.id };
  const created = Date.parse(song.created_at);
  const broken = lib.tab === 'broken' && reports.length
    ? `<ul class="list-unstyled libpage-reports">${reportLines(reports).map((l) => `<li>${escapeHtml(l)}</li>`).join('')}</ul>` : '';
  const add = adding() ? `<button class="btn-text theme-secondary btn-icon btn-sm libpage-add" type="button" data-index="${index}"></button>` : '';
  return songRowHtml({
    index,
    number: index + 1,
    title: song.title,
    artist: song.artist === 'Unknown' ? '' : song.artist,
    album: song.album,
    cover: song,
    duration: song.duration_sec,
    playing: isCurrentSong(song.id),
    unplayable: isUnplayable(track),
    addedBy: song.uploaded_by,
    addedOn: addedDateLabel(created, language()),
    addedTitle: `${new Date(created).toLocaleString(language())} · ${uploaderTitle(song)}`,
    titleExtra: reportIconHtml(reports),
    badges: unplayableBadgeHtml(track),
    below: broken,
    actions: add + songMenuButtonHtml(song.title),
    attrs: `data-id="${escapeHtml(song.id)}"`,
  });
}

const HOME_SORT: Sort = { key: 'recent', dir: 'desc' };
const sortNow = (): Sort => ({ key: lib.sort, dir: lib.sort === 'recent' ? 'desc' : 'asc' });

function renderSongs({ anchor = true }: { anchor?: boolean } = {}): void {
  if (lib.tab !== 'library' && lib.tab !== 'broken') return;
  const broken = lib.tab === 'broken';
  addsShown = adding();
  byId('libpage-songs-panel').classList.toggle('has-adds', addsShown);
  renderBrokenCount();
  syncPlay();
  const count = byId('libpage-count');
  count.textContent = !lib.loaded ? '' : lib.query ? tf('library.matchCount', '{count} found', { count: numberText(lib.total) })
    : lib.total === 1 ? t('artists.oneSong', '1 song') : tf('artists.songCount', '{count} songs', { count: numberText(lib.total) });
  const head = byId('libpage-head');
  head.hidden = !lib.total;
  // The server sorts, each column one way: Title, and Date added (the newest first).
  const sort = sortNow();
  const headHtml = songHeadHtml(['num', 'title', 'album', 'by', 'date', 'dur', 'menu'], sort.key === 'recent' ? { key: 'addedAt', dir: 'desc' } : sort, ['title', 'addedAt']);
  if (head.dataset.html !== headHtml) { head.innerHTML = headHtml; head.dataset.html = headHtml; }
  const list = listView();
  if (!lib.total) {
    if (lib.failed) list.clear(`<li><div class="alert theme-danger mb-4" role="alert">${escapeHtml(t('library.loadFailed', 'Could not load the library'))}</div><button type="button" class="btn libpage-retry">${escapeHtml(t('radio.retry', 'Try again'))}</button></li>`);
    else if (!lib.loaded) list.clear(skeletonListHtml());
    else if (lib.query) list.clear(noMatchHtml(tf('radio.noMatch', 'No songs match “{query}”', { query: lib.query })));
    else list.clear(emptyRowHtml(broken ? t('library.noBroken', 'Nothing needs replacement.') : t('library.empty', 'The library is empty.'), '', broken
      ? t('library.noBrokenHint', 'Mark a song as broken in its menu and it shows here.') : t('library.emptyHint', 'Songs show here once they are uploaded.')));
    return;
  }
  if (broken) {
    // Few, and each as tall as its reports: no window.
    list.clear(lib.songs.map((_, i) => songRow(i)).join(''));
  } else {
    const at = new Map<string, number>();
    lib.songs.forEach((s, i) => { if (s) at.set(s.id, i); });
    list.setSource<string>({
      count: lib.total,
      keyOf: (pos) => lib.songs[pos]?.id || `#${pos}`,
      indexOfKey: (key) => (key.startsWith('#') ? Number(key.slice(1)) : at.get(key) ?? -1),
      renderRow: songRow,
    }, { anchor });
  }
  paintAdds();
}

// Rows come and go as the list scrolls: their Add buttons are filled in as they appear.
function paintAdds(): void {
  if (!addsShown) return;
  const keys = queuedKeys();
  document.querySelectorAll<HTMLButtonElement>('#libpage-list .libpage-add:empty').forEach((btn) => {
    const song = lib.songs[Number(btn.dataset.index)];
    if (song) setAddButton(btn, song, keys);
  });
}

function renderBrokenCount(): void {
  setChipCount('broken', reportedCount());
}

const songParams = (): Record<string, string> => ({ q: lib.query, sort: lib.sort, ...(lib.tab === 'broken' ? { reported: '1' } : {}) });

async function fetchSongs(params: Record<string, string>, offset: number, limit: number): Promise<LibraryListResponse> {
  const res = await fetch(`/api/library?${new URLSearchParams({ ...params, limit: String(limit), offset: String(offset) })}`, { credentials: 'same-origin' });
  const data = await res.json().catch(() => ({})) as LibraryListResponse & Partial<ApiError>;
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

// Pages (of 100) that rows on screen asked for, fetched once each, together.
const asked = new Set<number>();
let pagesQueued = false;
function wantPage(index: number): void {
  const page = Math.floor(index / PAGE_SIZE);
  if (asked.has(page)) return;
  asked.add(page);
  if (pagesQueued) return;
  pagesQueued = true;
  // After the scroll has settled a little: flying past costs nothing.
  setTimeout(() => {
    pagesQueued = false;
    const inView = [...(view ? view.rendered().keys() : [])].map((i) => Math.floor(i / PAGE_SIZE));
    for (const p of [...asked]) if (!lib.songs[p * PAGE_SIZE]) { if (inView.includes(p)) loadPage(p); else asked.delete(p); }
  }, 80);
}

async function loadPage(page: number): Promise<void> {
  const seq = lib.loadSeq;
  try {
    const data = await fetchSongs(songParams(), page * PAGE_SIZE, PAGE_SIZE);
    if (seq !== lib.loadSeq) return; // another search, sort or tab meanwhile
    data.songs.forEach((s, i) => { lib.songs[page * PAGE_SIZE + i] = s; });
    lib.total = data.total;
    renderSongs();
  } catch {
    if (seq === lib.loadSeq) setTimeout(() => asked.delete(page), 3000); // asked again by the next scroll
  }
}

// A new list: another search, sort or tab. from: the song to open at (an old
// bookmark's ?page=). refresh: the same list again, kept on screen meanwhile.
async function loadSongs({ from = 0, refresh = false }: { from?: number; refresh?: boolean } = {}): Promise<void> {
  if (lib.tab !== 'library' && lib.tab !== 'broken') return;
  const seq = ++lib.loadSeq;
  const first = refresh ? 0 : Math.floor(from / PAGE_SIZE) * PAGE_SIZE;
  const count = lib.tab === 'broken' ? FETCH_MAX : refresh ? Math.min(FETCH_MAX, Math.max(PAGE_SIZE, lib.songs.length)) : PAGE_SIZE;
  if (!refresh) { lib.songs = []; lib.total = 0; lib.loaded = false; lib.failed = false; asked.clear(); renderSongs({ anchor: false }); }
  try {
    const data = await fetchSongs(songParams(), first, count);
    if (seq !== lib.loadSeq) return; // a newer search superseded this one
    asked.clear();
    const songs: (LibrarySong | undefined)[] = [];
    data.songs.forEach((s, i) => { songs[first + i] = s; });
    for (let p = 0; p * PAGE_SIZE < songs.length; p++) if (songs[p * PAGE_SIZE]) asked.add(p);
    lib.songs = songs;
    lib.total = data.total;
    lib.loaded = true;
    lib.failed = false;
    renderSongs({ anchor: refresh });
    if (!refresh && from > 0) listView().scrollToIndex(Math.min(from, data.total - 1), { align: 'center' });
  } catch {
    if (seq !== lib.loadSeq) return;
    // A failed refresh keeps the rows it has.
    if (!refresh) { lib.failed = true; renderSongs(); }
    else showToast(t('library.loadFailed', 'Could not load the library'), 'error');
  }
}

// The same path as the song menu's Add to playlist: the server refuses the same
// song twice, and the user is asked before it is added again.
async function addToQueue(song: LibrarySong, btn: HTMLButtonElement | null): Promise<void> {
  if (!state.playlistId) return;
  if (btn) btn.disabled = true;
  try {
    await addSongToPlaylist({ id: state.playlistId, name: state.playlistName }, { songId: song.id, title: song.title }, { returnFocus: btn });
  } finally {
    // The queue:update that follows marks it "Added".
    if (btn && document.contains(btn)) btn.disabled = false;
  }
}

// --- Requests -------------------------------------------------------------

const STATUS_THEMES: Record<SongRequest['status'], string> = { pending: 'theme-warning', fulfilled: 'theme-success', dismissed: 'theme-secondary' };
function statusBadge(status: SongRequest['status']): string {
  const label = { pending: t('library.waiting', 'waiting'), fulfilled: t('library.uploaded', 'uploaded'), dismissed: t('library.notFound', 'not found') }[status] || status;
  return `<span class="badge badge-subtle ${STATUS_THEMES[status] || 'theme-secondary'} libpage-badge ${escapeHtml(status)}">${escapeHtml(label)}</span>`;
}

async function loadRequests(): Promise<void> {
  const list = maybeById('libpage-requests');
  try {
    const res = await fetch(`/api/requests?status=${encodeURIComponent(lib.requestStatus)}`);
    const data = await res.json() as RequestListResponse & Partial<ApiError>;
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    const requests = data.requests || [];
    if (lib.requestStatus === 'pending') setRequestCount(requests.length);
    if (!list) return;
    if (!requests.length) {
      list.innerHTML = `<li class="app-empty">${escapeHtml(lib.requestStatus === 'pending' ? t('library.noRequests', 'No songs are waiting. A song someone asks for that is not in the library shows here.') : t('queue.emptyReadOnly', 'Nothing here yet'))}</li>`;
      return;
    }
    list.innerHTML = requests.map((r) => {
      const title = r.title || r.youtube_id || r.url || t('library.unknownSong', 'Unknown song');
      const sub = [r.artist, r.youtube_id ? `YouTube ${r.youtube_id}` : (r.url || '')].filter(Boolean).map(escapeHtml).join(' · ');
      const link = r.youtube_id ? `https://www.youtube.com/watch?v=${encodeURIComponent(r.youtube_id)}` : (r.url && /^https?:\/\//.test(r.url) ? r.url : null);
      return `<li class="libpage-item">
        ${thumbHtml(r.youtube_id, r.artist)}
        <div class="libpage-info min-w-0">
          <div class="text-truncate libpage-title" title="${escapeHtml(title)}">${link ? `<a href="${escapeHtml(link)}" target="_blank" rel="noopener noreferrer">${escapeHtml(title)}</a>` : escapeHtml(title)}</div>
          <div class="fs-sm fg-3 text-truncate libpage-sub">${sub}</div>
          <div class="fs-sm fg-3 libpage-meta">${escapeHtml(tf('library.requestedBy', 'asked for by {name}', { name: r.requested_by }))} · ${relativeDate(r.created_at)}</div>
        </div>
        ${statusBadge(r.status)}
      </li>`;
    }).join('');
  } catch (err) {
    if (list) list.innerHTML = `<li><div class="alert theme-danger" role="alert">${escapeHtml(tf('library.requestsFailed', 'Could not load the requests: {error}', { error: (err as Error).message }))}</div></li>`;
  }
}

// The counts on the chips (library-chips.ts draws them wherever the chips are).
export type ChipCount = 'requests' | 'downloads' | 'broken';
export function setChipCount(name: ChipCount, n: number): void {
  for (const el of document.querySelectorAll<HTMLElement>(`[data-chip-count="${name}"]`)) { el.textContent = n ? numberText(n) : ''; el.hidden = !n; }
}
function setRequestCount(n: number): void { setChipCount('requests', n); }

async function refreshRequestCount(): Promise<void> {
  try {
    const res = await fetch('/api/requests?status=pending');
    if (!res.ok) return;
    const data = await res.json() as RequestListResponse;
    setRequestCount((data.requests || []).length);
  } catch {}
}

// --- URL ------------------------------------------------------------------
// The address bar follows the library state (frontend/src/router.ts has the
// scheme): tabs and pages push a history entry, search/sort/filter replace it.
// history.state.libDepth counts the library entries pushed since it was opened
// in-app, so closing it can step back past them instead of adding another.

function syncUrl(mode: 'push' | 'replace'): void {
  const url = libraryPath(state.playlistId, lib);
  if (window.location.pathname + window.location.search === url) return;
  if (mode === 'push') {
    const depth: number | null | undefined = history.state && history.state.libDepth;
    history.pushState(depth ? { libDepth: depth + 1 } : null, '', url);
  } else {
    history.replaceState(history.state, '', url);
  }
}

function syncControls(): void {
  if (tools && tools.query.trim() !== lib.query) tools.setQuery(lib.query);
  tools?.refresh();
  byId<HTMLSelectElement>('libpage-request-status').value = lib.requestStatus;
}

export function isLibraryOpen(): boolean {
  return lib.open;
}

// Show the library in the state a URL asks for (direct load, Back/Forward).
// Leaves the address bar alone; it already says this.
export function showLibraryRoute(route: LibraryState): void {
  const page = maybeById('library-page');
  if (!page) return;
  const wasOpen = lib.open;
  const songsChanged = !wasOpen || !lib.loaded || route.query !== lib.query || route.sort !== lib.sort || route.page !== lib.page;
  const requestsChanged = route.requestStatus !== lib.requestStatus;
  clearTimeout(lib.searchTimer);
  lib.query = route.query;
  lib.sort = route.sort;
  lib.requestStatus = route.requestStatus;
  lib.page = route.page;
  lib.album = route.album;
  syncControls();
  if (!wasOpen) {
    lib.open = true;
    page.hidden = false;
    document.body.classList.add('libpage-open');
    refreshRequestCount();
    notifyViewChange();
  }
  updateContext();
  const tabChanged = route.tab !== lib.tab;
  if (!wasOpen || tabChanged || (route.tab === 'requests' && requestsChanged)) switchTab(route.tab);
  else if (route.tab === 'albums') showAlbums(route.album || '');
  if (songsChanged || tabChanged) loadSongs({ from: route.page * OLD_PAGE_SIZE });
  updateContext();
}

// Close button / Escape: step back to the page the library was opened from,
// or (opened from a link) go to the view underneath it.
function requestCloseLibrary(): void {
  // One album's page: back to the grid.
  if (lib.tab === 'albums' && lib.album) { history.state && history.state.libDepth ? history.back() : navigateTo(libraryPath(state.playlistId, { tab: 'albums' })); return; }
  const depth: number | null | undefined = history.state && history.state.libDepth;
  closeLibraryPage();
  if (depth) history.go(-depth);
  else history.pushState(null, '', basePath({ view: state.playlistId ? 'playlist' : 'landing', playlistId: state.playlistId }));
}

// --- Page -----------------------------------------------------------------

// "Broken" (needs replacement) is the Songs panel filtered to reported songs.
function switchTab(tab: LibraryTab): void {
  lib.tab = tab;
  const songs = tab === 'library' || tab === 'broken';
  byId('libpage-songs-panel').hidden = !songs;
  byId('libpage-broken-hint').hidden = tab !== 'broken';
  byId('libpage-list').classList.toggle('is-broken', tab === 'broken');
  byId('libpage-albums-panel').hidden = tab !== 'albums';
  byId('libpage-requests-panel').hidden = tab !== 'requests';
  byId('libpage-downloads-panel').hidden = tab !== 'downloads';
  byId('libpage-body').scrollTop = 0;
  if (tab === 'requests') loadRequests();
  if (tab === 'downloads') showDownloads(); else hideDownloads();
  if (tab === 'albums') showAlbums(lib.album || ''); else hideAlbums();
  updateContext();
  notifyViewChange(); // the chips follow
}

export const libraryTab = (): LibraryTab | null => (lib.open ? lib.tab : null);

/** The library's chips: another tab of the open library, or the library at that tab. */
export function showLibraryTab(tab: LibraryTab): void {
  if (!lib.open) { openLibraryPage(tab); return; }
  if (tab === lib.tab && !(tab === 'albums' && lib.album)) return;
  lib.album = undefined;
  lib.page = 0;
  const songs = tab === 'library' || tab === 'broken';
  switchTab(tab);
  if (songs) loadSongs();
  syncUrl('push');
}

export function openLibraryPage(tab: LibraryTab = 'library'): void {
  const page = maybeById('library-page');
  if (!page) return;
  // From the full-screen Friends page: a route change, so that page goes too.
  if (document.body.classList.contains('social-route')) { navigateTo(libraryPath(null, { tab })); return; }
  lib.open = true;
  lib.album = undefined;
  lib.page = 0;
  page.hidden = false;
  document.body.classList.add('libpage-open');
  switchTab(tab);
  loadSongs();
  refreshRequestCount();
  syncControls();
  history.pushState({ libDepth: 1 }, '', libraryPath(state.playlistId, lib));
  notifyViewChange();
  const dlInput = maybeById<HTMLInputElement>('dl-input');
  if (dlInput && tab === 'downloads' && window.matchMedia('(pointer: fine)').matches) dlInput.focus();
}

export function closeLibraryPage(): void {
  const page = maybeById('library-page');
  if (!page) return;
  lib.open = false;
  page.hidden = true;
  document.body.classList.remove('libpage-open');
  hideDownloads();
  hideAlbums();
  notifyViewChange();
}

// payload.replaced: a song's audio was replaced (same id). Whatever is
// playing it reloads the new file at the same position (player.ts).
// payload.details: only its title, artist or album changed; the audio plays on.
export function handleLibraryUpdated(payload: LibraryUpdatedView | null | undefined): void {
  if (payload && payload.replaced) { clearReplacedFailure(payload.replaced); player.reloadReplaced(payload.replaced, payload.song); }
  if (payload && payload.details) player.updateDetails(payload.details, payload.song);
  handleReportsUpdated();
  if (lib.open && lib.loaded) loadSongs({ refresh: true });
}

export function handleRequestsUpdated(): void {
  if (!lib.open) return;
  if (lib.tab === 'requests') loadRequests();
  else refreshRequestCount();
}

export function setupLibraryPage(): void {
  const page = maybeById('library-page');
  if (!page) return;
  byId('libpage-close').addEventListener('click', requestCloseLibrary);
  setupDownloads();
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && lib.open && !maybeById('replace-dialog') && !isReportDialogOpen() && !isContextMenuOpen()) requestCloseLibrary();
  });
  const list = byId('libpage-list');
  setupAlbums();
  for (const event of ['state', 'track', 'context'] as const) player.on(event, paint);
  // Marked / unmarked anywhere, a song that failed to play, the artists' names: the rows follow.
  const redraw = (): void => { if (lib.open) renderSongs(); };
  onReportsChange(redraw);
  onFailuresChange(redraw);
  onArtistIndex(redraw);
  // Right-click / long-press / ⋮ on a song row: the song menu (song-reports.ts).
  bindSongMenu(list, '.queue-item[data-index]', (row) => {
    const song = lib.songs[rowIndexOf(row)];
    return song ? { songId: song.id, title: song.title, artist: song.artist, album: song.album, youtubeId: song.youtube_id, sourceUrl: song.source_url, track: libraryTrack(song) } : null;
  });
  const setSort = (sort: LibrarySort): void => {
    if (sort === lib.sort) return;
    lib.sort = sort;
    lib.page = 0;
    tools?.refresh();
    loadSongs();
    syncUrl('replace');
  };
  tools = createListTools(byId('libpage-tools'), {
    inputId: 'libpage-search',
    placeholder: () => t('library.search', 'Search title, artist, album'),
    onSearch: (text) => {
      clearTimeout(lib.searchTimer);
      lib.searchTimer = setTimeout(() => { if (text.trim() === lib.query) return; lib.query = text.trim(); lib.page = 0; loadSongs(); syncUrl('replace'); }, 250);
    },
    toList: () => listView().scrollToIndex(0)?.focus({ preventScroll: true }),
    getSort: sortNow,
    onSort: (sort) => setSort(sort.key as LibrarySort),
    sorts: [
      { key: 'recent', label: () => t('library.sortRecent', 'Recently added'), fixed: true },
      { key: 'title', label: () => t('sort.title', 'Title'), fixed: true },
      { key: 'artist', label: () => t('sort.artist', 'Artist'), fixed: true },
    ],
  });
  byId('libpage-head').addEventListener('click', (e) => {
    const key = (e.target as HTMLElement).closest<HTMLElement>('[data-sort]')?.dataset.sort as SortKey | undefined;
    if (!key) return;
    setSort(key === 'title' && lib.sort !== 'title' ? 'title' : HOME_SORT.key as LibrarySort);
    byId('libpage-head').querySelector<HTMLElement>(`[data-sort="${key}"]`)?.focus({ preventScroll: true });
  });
  for (const id of ['libpage-play', 'libpage-bar-play']) {
    byId(id).addEventListener('click', () => { if (lib.album) pressAlbumPlay(); else if (isContext()) player.toggle(); else playFrom(lib.songs.findIndex((s) => !!s)); });
  }
  setupPageBar(byId('libpage-body'));
  byId('libpage-request-status').addEventListener('change', (e) => { lib.requestStatus = (e.target as HTMLSelectElement).value as RequestStatus; loadRequests(); syncUrl('replace'); });
  bindSongTable({ list, view: listView, play: playFrom, before: () => (tools?.query ? tools.input : null) });
  list.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    if (target.closest('.libpage-retry')) { loadSongs(); return; }
    if (target.closest('.list-clear')) { tools?.clear(); lib.query = ''; loadSongs(); syncUrl('replace'); return; }
    const btn = target.closest<HTMLButtonElement>('.libpage-add');
    const song = btn ? lib.songs[Number(btn.dataset.index)] : undefined;
    if (btn && song) addToQueue(song, btn);
  });
  // The window's rows are drawn by the list as it scrolls.
  new MutationObserver(paintAdds).observe(list, { childList: true });
  window.addEventListener('languageChanged', () => { if (lib.open) { renderSongs(); updateContext(); if (lib.tab === 'requests') loadRequests(); } });
}
