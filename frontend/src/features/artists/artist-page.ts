// One artist's songs at /artist/<key>, read-only: no owner, no edit mode,
// nothing stored (backend/src/artists.js groups the library by artist). It acts
// like Radio without the shuffle: opening it plays nothing, Play starts at the
// top, a row plays from there, in the order shown (title, or the sort chosen
// here). The player context is { type: 'artist', key, name }, so the player's own
// shuffle and repeat apply.
import { state } from '../../shared/state.ts';
import { byId, maybeById } from '../../shared/dom.ts';
import { copyToClipboard, escapeHtml, navigateTo, showToast, t } from '../../shared/ui.ts';
import { closeContextMenu, openContextMenu } from '../../shared/context-menu.ts';
import { queueSongs } from '../../player/queue-panel.ts';
import { player } from '../../player/player.ts';
import type { PlayerContext, PlayerContextInput } from '../../player/player.ts';
import { libraryTrack } from '../library/library.ts';
import { artistPath } from '../../router.ts';
import { songsAndLength } from '../queue/queue.ts';
import { bindSongMenu } from '../library/song-reports.ts';
import { bindSongTable, emptyRowHtml, paintPlaying, skeletonListHtml, songHeadHtml, songRowHtml } from '../library/song-table.ts';
import { createListTools, noMatchHtml } from '../../shared/list-tools.ts';
import type { ListTools } from '../../shared/list-tools.ts';
import { BAR_HEIGHT, setupPageBar, syncPlayButtons } from '../../shared/page-head.ts';
import { cycleSort, matchesWords, sortBy, wordsOf } from '../../shared/song-sort.ts';
import type { Sort, SortKey } from '../../shared/song-sort.ts';
import { foldText } from '../playlists/playlist-filter.ts';
import { onArtistIndex } from './artist-credit.ts';
import { isUnplayable, unplayableBadgeHtml, onFailuresChange } from '../../player/playback-failures.ts';
import { createVirtualList } from '../../shared/virtual-list.ts';
import type { VirtualList } from '../../shared/virtual-list.ts';
import { keepCurrent } from './artist-rules.ts';
import { renderArtistAlbums } from '../library/albums.ts';
import { onAlbums } from '../library/album-store.ts';
import { artistByKey, artistCoverHtml } from './artists.ts';
import type { ArtistWithSongs, Track } from '../../shared/types.ts';

const REFRESH_MS = 1000;
// The page opens A-Z, as the server lists the songs.
const HOME_SORT: Sort = { key: 'title', dir: 'asc' };
const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));

interface ArtistPage {
  open: boolean;
  key: string | null;
  name: string;
  cover: string | null;
  loading: boolean;
  failed: boolean;
  missing: boolean;
  songs: Track[];
  shown: number[];
  load: number;
  autoplay: string | null;
}

const page: ArtistPage = {
  open: false,
  key: null,
  name: '',
  cover: null,
  loading: false,
  failed: false,
  missing: false,  // no song has this artist (any more)
  songs: [],       // every song, in the order shown (the sort)
  shown: [],       // positions in songs the search leaves
  load: 0,         // the latest fetch; older answers are dropped
  autoplay: null,  // the key to play from the top once its list is here
};
let refreshTimer: ReturnType<typeof setTimeout> | null = null;
let backPath = '/'; // where the back button goes: /artists when opened from there
let liveIds: Set<string | undefined> | null = null; // the playing artist's song ids at the last look (songs that left drop once the player moves on)

// The sort of the artist on screen and of the one playing (the list that plays keeps its order).
const sorts = new Map<string, Sort>();
const sortFor = (key: string | null): Sort => (key && sorts.get(key)) || HOME_SORT;
const inOrder = (songs: readonly Track[], key: string | null): Track[] => sortBy(songs, sortFor(key), (s, k) => (k === 'duration' ? s.duration || 0 : s.title));
let tools: ListTools | null = null;

const activeKey = (): string | null => (player.track && player.context && player.context.type === 'artist' ? player.context.key : null);
const isActive = (key: string | null | undefined): boolean => !!key && activeKey() === key;
const currentId = (): string | null | undefined => (isActive(page.key) ? (player.track as Track).libraryId : null);
const contextFor = (key: string | null, name: string | null | undefined): PlayerContextInput => ({ type: 'artist', key, name: name || key });

async function fetchArtist(key: string): Promise<ArtistWithSongs | null> {
  const res = await fetch(`/api/artists/${encodeURIComponent(key)}/songs`, { credentials: 'same-origin' });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json() as Promise<ArtistWithSongs>;
}

// ------------------------------------------------------------------- the page

function rowHtml(track: Track, index: number): string {
  return songRowHtml({
    index,
    number: index + 1,
    title: track.title,
    artist: track.artist,
    cover: track,
    duration: track.duration,
    playing: isCurrentRow(index),
    unplayable: isUnplayable(track),
    badges: unplayableBadgeHtml(track),
    attrs: `data-id="${escapeHtml(track.libraryId)}"`,
  });
}
const isCurrentRow = (index: number): boolean => !!page.songs[index] && page.songs[index].libraryId === currentId();

function renderHead(): void {
  const name = page.name || page.key || '';
  const h1 = byId('artist-name');
  if (h1.textContent !== name) { h1.textContent = name; h1.title = name; }
  document.title = `${name} · listen-along`;
  byId('artist-bar-name').textContent = name;
  const coverEl = byId('artist-cover');
  const html = artistCoverHtml({ name, cover_youtube_id: page.cover }, 'page-cover page-cover-round');
  if (coverEl.dataset.html !== html) {
    const box = document.createElement('template');
    box.innerHTML = html;
    const next = box.content.firstElementChild as HTMLElement;
    next.id = 'artist-cover';
    next.dataset.html = html;
    coverEl.replaceWith(next);
  }
  // Songs and total length; the artists and "top artist" facts would only repeat the name.
  const facts = page.songs.length ? songsAndLength(page.songs) : { text: '', title: '' };
  const el = byId('artist-stats');
  if (el.textContent !== facts.text) el.textContent = facts.text;
  el.title = facts.title;
  syncPlayButtons(['artist-play', 'artist-bar-play'], { sounding: isActive(page.key) && player.isPlaying, disabled: !page.songs.length, play: t('player.play', 'Play'), pause: t('player.pause', 'Pause') });
  // With nothing loaded, the player bar's Play starts the list on screen too.
  state.viewPlay = page.open && page.songs.length ? () => playAt(0) : null;
  const barPlay = maybeById<HTMLButtonElement>('play-btn');
  if (barPlay && !player.track) barPlay.disabled = !state.viewPlay;
}

let view: VirtualList | null = null;
function listView(): VirtualList {
  if (!view) {
    view = createVirtualList({
      list: byId('artist-list'),
      scroller: byId('artist-body'),
      stickyTop: () => BAR_HEIGHT + (byId('artist-head').offsetHeight || 0),
    });
  }
  return view;
}

interface RenderOptions {
  anchor?: boolean;
}

function renderList({ anchor = true }: RenderOptions = {}): void {
  const head = byId('artist-head');
  const headHtml = songHeadHtml(['num', 'title', 'dur', 'menu'], sortFor(page.key), ['title', 'duration']);
  if (head.dataset.html !== headHtml) { head.innerHTML = headHtml; head.dataset.html = headHtml; }
  const words = wordsOf(tools?.query);
  page.shown = page.songs.flatMap((s, i) => (!words.length || matchesWords(foldText(`${s.title} ${s.artist || ''}`), words) ? [i] : []));
  head.hidden = !page.shown.length;
  const lang = (window.i18n && window.i18n.getLanguage && window.i18n.getLanguage()) || undefined;
  tools?.setCount(words.length && page.songs.length ? tf('radio.matchCount', '{shown} of {total} songs', { shown: page.shown.length.toLocaleString(lang), total: page.songs.length.toLocaleString(lang) }) : '');
  if (!page.songs.length) {
    let html: string;
    if (page.loading) html = skeletonListHtml();
    else if (page.failed) html = `<li class="queue-empty"><div class="alert theme-danger mt-4 mb-4" role="alert">${escapeHtml(t('artists.loadOneFailed', 'Could not load this artist'))}</div><button type="button" class="btn artist-retry">${escapeHtml(t('radio.retry', 'Try again'))}</button></li>`;
    else html = emptyRowHtml(t('artists.notFound', 'No songs by this artist'), `<a class="btn" href="/artists" data-spa-link>${escapeHtml(t('artists.showAllArtists', 'All artists'))}</a>`);
    listView().clear(html);
    return;
  }
  if (!page.shown.length) {
    listView().clear(noMatchHtml(tf('radio.noMatch', 'No songs match “{query}”', { query: (tools?.query || '').trim() })));
    return;
  }
  const { songs, shown } = page;
  const positions = new Map(shown.map((i, pos) => [songs[i].libraryId, pos]));
  listView().setSource({
    count: shown.length,
    keyOf: (pos) => songs[shown[pos]].libraryId,
    indexOfKey: (key) => (positions.has(key) ? positions.get(key) as number : -1),
    renderRow: (pos) => rowHtml(songs[shown[pos]], shown[pos]), // this list's own songs: the page may be left (and emptied) first
  }, { anchor });
}

function render(options?: RenderOptions): void {
  renderHead();
  renderList(options);
  renderArtistAlbums(page.songs.length ? page.name : null);
  settleAutoplay();
}

function settleAutoplay(): void {
  if (!page.autoplay || page.autoplay !== page.key || page.loading) return;
  page.autoplay = null;
  if (page.songs.length) playAt(0);
  else if (!page.failed) showToast(t('artists.notFound', 'No songs by this artist'), 'info');
}

/** A card's play button or a double-click: the artist already on air just resumes; else open it and play from the top. */
export function playArtistFromTop(key: string | null | undefined): void {
  if (!key) return;
  if (isActive(key)) {
    if (!player.isPlaying) player.play();
    return;
  }
  page.autoplay = key;
  if (!page.open || page.key !== key) navigateTo(artistPath(key));
  settleAutoplay();
}

function refreshRows(): void {
  if (page.open && view) paintPlaying(view, isCurrentRow);
}

// What plays follows what is shown: the list on air takes the new order too.
function setSort(sort: Sort): void {
  if (!page.key) return;
  sorts.set(page.key, sort);
  page.songs = inOrder(page.songs, page.key);
  if (isActive(page.key)) player.replaceQueue(player.context, page.songs);
  tools?.refresh();
  render({ anchor: false });
}

function scrollToCurrent(): void {
  const id = currentId();
  const pos = id ? page.shown.findIndex((i) => page.songs[i].libraryId === id) : -1;
  if (pos >= 0) listView().scrollToIndex(pos, { align: 'center' });
}

// Play from a row, or from the top. The song already playing here is resumed if
// paused, never restarted.
function playAt(index: number): void {
  const track = page.songs[index];
  if (!track) return;
  if (track.libraryId === currentId()) {
    if (!player.isPlaying) player.play();
    return;
  }
  player.playFrom(contextFor(page.key, page.name), page.songs, index);
}

function pressPlay(): void {
  if (isActive(page.key)) player.toggle();
  else playAt(0);
}

function applyData(data: ArtistWithSongs | null): Track[] {
  page.missing = !data;
  if (data) {
    page.name = data.name;
    page.cover = data.cover_youtube_id || null;
  }
  return data ? data.songs.map(libraryTrack) : [];
}

async function loadFresh(): Promise<void> {
  const load = ++page.load;
  const key = page.key;
  page.loading = true;
  page.failed = false;
  page.songs = [];
  render();
  try {
    const data = await fetchArtist(key as string);
    if (load !== page.load || !page.open) return;
    page.songs = inOrder(applyData(data), key);
  } catch {
    if (load !== page.load) return;
    page.failed = true;
  }
  page.loading = false;
  render();
}

/** The route opened /artist/<key>; from = the path it was opened from. */
export function openArtistPage(key: string, { from = null }: { from?: string | null } = {}): void {
  if (page.open && page.key === key) { renderHead(); return; }
  // Artist to artist keeps the way back; otherwise /artists only when opened from there.
  if (!(from && from.startsWith('/artist/'))) backPath = from === '/artists' ? '/artists' : '/';
  page.open = true;
  page.key = key;
  page.load++;
  const known = artistByKey(key);
  page.name = (isActive(key) && (player.context as PlayerContext).name) || (known && known.name) || key;
  page.cover = known ? known.cover_youtube_id : null;
  page.missing = false;
  page.failed = false;
  byId('artist-body').scrollTop = 0;
  // Another artist opens A-Z; the one playing keeps the order it plays in.
  for (const k of [...sorts.keys()]) if (k !== activeKey()) sorts.delete(k);
  tools?.clear();
  tools?.refresh();
  if (isActive(key)) {
    // What the player plays from, in its order, also while it is paused.
    page.songs = player.queue.slice();
    page.loading = false;
    render({ anchor: false });
    scrollToCurrent();
    // The name and cover may not be known yet (a reload on the page).
    if (!known) fetchArtist(key).then((data) => { if (data && page.open && page.key === key) { page.name = data.name; page.cover = data.cover_youtube_id || null; renderHead(); } }).catch(() => {});
    return;
  }
  loadFresh();
}

/** The route left /artist/<key>. */
export function closeArtistPage(): void {
  if (!page.open) return;
  page.open = false;
  page.autoplay = null;
  page.load++;
  page.loading = false;
  page.songs = [];
  page.key = null;
  state.viewPlay = null;
  document.title = 'listen-along';
}

// ------------------------------------------------------------ library changes

// The library changed (upload, removal, a new name, a song marked broken or
// unmarked): the artist on air and the one on screen follow.
async function applyLibraryChange(): Promise<void> {
  const playing = activeKey();
  const keys = [...new Set([playing, page.open ? page.key : null].filter(Boolean) as string[])];
  const load = ++page.load;
  for (const key of keys) {
    let data: ArtistWithSongs | null;
    try {
      data = await fetchArtist(key);
    } catch {
      if (load !== page.load) return;
      if (page.open && page.key === key && !page.songs.length) page.failed = true;
      continue;
    }
    if (load !== page.load) return;
    if (page.open && page.key === key) page.failed = false;
    const fresh = data ? data.songs.map(libraryTrack) : [];
    if (key === activeKey()) {
      liveIds = new Set(fresh.map((s) => s.libraryId));
      const next = keepCurrent(inOrder(fresh, key), player.queue, player.contextTrack?.libraryId ?? null);
      player.replaceQueue(contextFor(key, data ? data.name : (player.context as PlayerContext).name), next);
      if (page.open && page.key === key) { applyData(data); page.songs = next; }
    } else if (page.open && page.key === key) {
      page.songs = inOrder(applyData(data), key);
    }
  }
  if (load !== page.load) return;
  page.loading = false;
  if (page.open) render();
}

// A song that left the artist while on air was kept to mark the place. Once the
// player has moved on it goes too.
function dropLeftSongs(): void {
  const key = activeKey();
  if (!liveIds || !key) return;
  const ids = liveIds;
  const id = player.contextTrack?.libraryId;
  const next = player.queue.filter((s) => s.libraryId === id || ids.has(s.libraryId));
  if (next.length === player.queue.length) return;
  player.replaceQueue(player.context, next);
}

/** Socket library:updated, or a reconnect. */
export function handleArtistLibraryUpdated(): void {
  if (!page.open && !activeKey()) return;
  clearTimeout(refreshTimer ?? undefined);
  refreshTimer = setTimeout(applyLibraryChange, REFRESH_MS);
}

// ---------------------------------------------------------------------- setup

export function setupArtistPage(): void {
  byId('artist-back').addEventListener('click', () => navigateTo(backPath));
  for (const id of ['artist-play', 'artist-bar-play']) byId(id).addEventListener('click', pressPlay);
  setupPageBar(byId('artist-body'));

  tools = createListTools(byId('artist-tools'), {
    inputId: 'artist-search',
    placeholder: () => t('artists.searchOne', 'Search this artist'),
    onSearch: () => renderList({ anchor: false }),
    toList: () => listView().scrollToIndex(0)?.focus({ preventScroll: true }),
    getSort: () => sortFor(page.key),
    onSort: setSort,
    sorts: [{ key: 'title', label: () => t('sort.title', 'Title') }, { key: 'duration', label: () => t('sort.duration', 'Time') }],
  });
  byId('artist-head').addEventListener('click', (e) => {
    const key = (e.target as HTMLElement).closest<HTMLElement>('[data-sort]')?.dataset.sort as SortKey | undefined;
    if (!key) return;
    setSort(cycleSort(sortFor(page.key), key, HOME_SORT));
    byId('artist-head').querySelector<HTMLElement>(`[data-sort="${key}"]`)?.focus({ preventScroll: true });
  });

  const list = byId('artist-list');
  const rowIndex = (el: HTMLElement) => parseInt(el.dataset.index as string, 10);
  list.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    if (target.closest('.artist-retry')) { loadFresh(); return; }
    if (target.closest('.list-clear')) { tools?.clear(); renderList({ anchor: false }); }
  });
  bindSongTable({ list, view: listView, play: playAt, before: () => (tools?.query ? tools.input : null) });
  // The usual song menu (Add to playlist, source link, broken, Replace with…):
  // it acts on the library song, never on this list.
  bindSongMenu(list, '.queue-item[data-index]', (el) => {
    const track = page.songs[rowIndex(el)];
    return track ? { songId: track.libraryId, url: track.url, title: track.title, artist: track.artist, youtubeId: track.youtubeId, track } : null;
  });

  onArtistIndex(() => { if (page.open) render(); });
  onAlbums(() => { if (page.open) renderArtistAlbums(page.songs.length ? page.name : null); });
  // ⋮: the whole artist into the queue.
  byId('artist-menu-btn').addEventListener('click', (e) => {
    const btn = e.currentTarget as HTMLElement;
    if (btn.getAttribute('aria-expanded') === 'true') { closeContextMenu(); return; }
    const off = { disabled: !page.songs.length || !!player.driver };
    openContextMenu({ anchor: btn }, [
      { header: page.name },
      { label: t('queue.playNext', 'Play next'), ...off, onSelect: () => queueSongs(page.songs, 'next') },
      { label: t('queue.addToQueue', 'Add to queue'), ...off, onSelect: () => queueSongs(page.songs, 'last') },
      { divider: true },
      { label: t('playlistMenu.copyLink', 'Copy link'), onSelect: () => copyToClipboard(window.location.origin + artistPath(page.key as string)) },
    ], { label: page.name, trigger: btn, focusFirst: (e as MouseEvent).detail === 0, sheet: true });
  });

  const repaint = () => { refreshRows(); if (page.open) renderHead(); };
  player.on('track', () => { dropLeftSongs(); repaint(); });
  // A song failed to play, or plays again: its row greys or clears.
  onFailuresChange(() => { if (page.open) render(); });
  player.on('state', repaint);
  player.on('context', () => { if (!activeKey()) liveIds = null; repaint(); });
  player.on('queue', (songs) => {
    if (!page.open || !isActive(page.key) || !songs.length || songs === page.songs) return;
    const sameList = songs.length === page.songs.length && songs.every((s, i) => s === page.songs[i]);
    page.songs = songs.slice();
    if (!sameList) render();
  });
  // The player bar's song, while this page is already open.
  document.addEventListener('app:reveal-playing', () => { if (page.open) scrollToCurrent(); });
  window.addEventListener('languageChanged', () => { if (page.open) render(); });
}
