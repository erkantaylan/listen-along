// Albums (DESIGN.md 9.7): the grid on the library's Albums tab, one album's page
// (/library?tab=albums&album=<key>) and the shelf on an artist's page. Read-only,
// like an artist: Play starts at the top, a row plays from there, the player
// context is { type: 'album', key, name }.
import { byId, maybeById } from '../../shared/dom.ts';
import { escapeHtml, navigateTo, t } from '../../shared/ui.ts';
import { libraryPath } from '../../router.ts';
import { player } from '../../player/player.ts';
import { coverHtml } from '../../shared/covers.ts';
import { createListTools, noMatchHtml } from '../../shared/list-tools.ts';
import type { ListTools } from '../../shared/list-tools.ts';
import { syncPlayButtons } from '../../shared/page-head.ts';
import type { Sort } from '../../shared/song-sort.ts';
import { songCountText } from '../artists/artists.ts';
import { creditHtml, onArtistIndex } from '../artists/artist-credit.ts';
import { isUnplayable, onFailuresChange, unplayableBadgeHtml } from '../../player/playback-failures.ts';
import { songsAndLength } from '../queue/queue.ts';
import { filterAlbums, firstArtist, sortAlbums } from './album-rules.ts';
import { albumsFailed, albumsLoaded, ensureAlbums, getAlbum, getAlbums, onAlbums } from './album-store.ts';
import type { LibraryAlbum } from './album-store.ts';
import { libraryTrack } from './library.ts';
import { bindSongMenu } from './song-reports.ts';
import { emptyRowHtml, rowIndexOf, skeletonListHtml, songHeadHtml, songRowHtml } from './song-table.ts';
import { foldText } from '../playlists/playlist-filter.ts';
import type { Track } from '../../shared/types.ts';

const PLAY_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>';
const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));

export const albumPath = (key: string): string => libraryPath(null, { tab: 'albums', album: key });
const activeKey = (): string | null => (player.track && player.context && player.context.type === 'album' ? player.context.key : null);

let open = false;
let current: string | null = null; // the album page on screen
let songs: Track[] = [];
let tools: ListTools | null = null;
let sort: Sort = { key: 'name', dir: 'asc' };

/** An album's card: on the grid, a shelf, Home. */
export function albumCardHtml(a: LibraryAlbum): string {
  const playing = a.key === activeKey();
  const name = escapeHtml(a.name);
  const play = escapeHtml(tf('artists.play', 'Play {name}', { name: a.name }));
  return `<li class="playlist-card media-card${playing ? ' is-playing' : ''}" data-album-key="${escapeHtml(a.key)}">`
    + `<span class="playlist-card-media">${coverHtml({ youtubeId: a.youtubeId, artist: a.artist }, 'playlist-card-art')}<button type="button" class="btn-play card-play" aria-label="${play}" title="${play}">${PLAY_ICON}</button></span>`
    + `<a class="card-link" href="${escapeHtml(albumPath(a.key))}" title="${name}">${name}</a>`
    + `<span class="playlist-card-meta"><span class="text-truncate">${escapeHtml([a.artist, songCountText(a.songs.length)].filter(Boolean).join(' · '))}</span></span></li>`;
}

const tracksOf = (a: LibraryAlbum): Track[] => a.songs.map(libraryTrack);

export function playAlbumFromTop(key: string): void {
  if (activeKey() === key) { if (!player.isPlaying) player.play(); return; }
  const a = getAlbum(key);
  if (a) player.playFrom({ type: 'album', key, name: a.name }, tracksOf(a), 0);
}

/** Clicks on album cards in a list: the card opens, its button plays. */
export function bindAlbumCards(list: HTMLElement): void {
  list.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    const card = target.closest<HTMLElement>('[data-album-key]');
    if (!card) return;
    const key = card.dataset.albumKey as string;
    if (target.closest('.card-play')) { playAlbumFromTop(key); return; }
    if (target.closest('a[href]') && (e.metaKey || e.ctrlKey || e.shiftKey || e.altKey)) return;
    e.preventDefault();
    navigateTo(albumPath(key));
  });
}

function setHtml(el: HTMLElement, html: string): void {
  if (el.dataset.html === html) return;
  const row = el.contains(document.activeElement) ? document.activeElement?.closest<HTMLElement>('[data-index]')?.dataset.index : undefined;
  el.innerHTML = html;
  el.dataset.html = html;
  if (row !== undefined) el.querySelector<HTMLElement>(`[data-index="${row}"]`)?.focus({ preventScroll: true });
}

// ------------------------------------------------------------------ the grid

function renderGrid(): void {
  const grid = byId('libpage-albums-grid');
  const count = byId('libpage-albums-count');
  const all = getAlbums();
  if (!albumsLoaded()) {
    count.textContent = '';
    setHtml(grid, albumsFailed()
      ? `<li class="artists-empty"><div class="alert theme-danger mb-4" role="alert">${escapeHtml(t('albums.loadFailed', 'Could not load the albums'))}</div><button type="button" class="btn albums-retry">${escapeHtml(t('radio.retry', 'Try again'))}</button></li>`
      : `<li class="app-empty artists-empty skeleton">${escapeHtml(t('landing.loading', 'Loading…'))}</li>`);
    return;
  }
  const query = tools?.query || '';
  const shown = filterAlbums(sortAlbums(all, sort), query);
  const lang = (window.i18n && window.i18n.getLanguage && window.i18n.getLanguage()) || undefined;
  const n = (v: number): string => v.toLocaleString(lang);
  count.textContent = query.trim() ? tf('artists.matchCount', '{shown} of {total}', { shown: n(shown.length), total: n(all.length) })
    : all.length === 1 ? t('albums.one', '1 album') : tf('albums.count', '{count} albums', { count: n(all.length) });
  setHtml(grid, shown.length ? shown.map(albumCardHtml).join('')
    : all.length ? noMatchHtml(tf('albums.noMatch', 'No albums match “{query}”', { query: query.trim() }))
      : `<li class="app-empty artists-empty">${escapeHtml(t('albums.empty', 'No albums yet. An album shows here once two of its songs are in the library.'))}</li>`);
}

// ------------------------------------------------------------- one album's page

function renderAlbum(): void {
  const a = current ? getAlbum(current) : null;
  const list = byId('album-list');
  const head = byId('album-head');
  const title = a ? a.name : '';
  byId('album-name').textContent = title;
  byId('album-name').title = title;
  byId('libpage-bar-name').textContent = title;
  byId('album-artist').innerHTML = a ? creditHtml(a.artist) : '';
  byId('album-artist').hidden = !a || !a.artist;
  const cover = byId('album-cover');
  setHtml(cover, a ? coverHtml({ youtubeId: a.youtubeId, artist: a.artist }, 'page-cover') : '<span class="skeleton-box page-cover"></span>');
  songs = a ? tracksOf(a) : [];
  const facts = a ? songsAndLength(songs.map((s) => ({ duration: s.duration }))) : { text: '', title: '' };
  byId('album-stats').textContent = facts.text;
  const active = activeKey() === current && !!current;
  syncPlayButtons(['album-play', 'libpage-bar-play'], { sounding: active && player.isPlaying, disabled: !songs.length, play: t('player.play', 'Play'), pause: t('player.pause', 'Pause') });
  head.hidden = !songs.length;
  setHtml(head, songHeadHtml(['num', 'title', 'dur', 'menu']));
  if (!a) {
    setHtml(list, albumsLoaded() ? emptyRowHtml(t('albums.notFound', 'This album is not in the library'), `<button type="button" class="btn albums-all">${escapeHtml(t('albums.all', 'All albums'))}</button>`)
      : albumsFailed() ? `<li><div class="alert theme-danger mb-4" role="alert">${escapeHtml(t('albums.loadFailed', 'Could not load the albums'))}</div><button type="button" class="btn albums-retry">${escapeHtml(t('radio.retry', 'Try again'))}</button></li>` : skeletonListHtml(6));
    return;
  }
  // An album is a few dozen songs at most: no window needed.
  setHtml(list, songs.map((track, index) => songRowHtml({
    index, number: index + 1, title: track.title, artist: track.artist, cover: track, duration: track.duration,
    playing: active && player.track?.libraryId === track.libraryId, unplayable: isUnplayable(track), badges: unplayableBadgeHtml(track),
  })).join(''));
}

function playAt(index: number): void {
  const a = current ? getAlbum(current) : null;
  const track = songs[index];
  if (!a || !track) return;
  if (activeKey() === a.key && player.track?.libraryId === track.libraryId) { if (!player.isPlaying) player.play(); return; }
  player.playFrom({ type: 'album', key: a.key, name: a.name }, songs, index);
}

/** The album page's Play (its header's and the sticky bar's). */
export function pressAlbumPlay(): void {
  if (current && activeKey() === current) player.toggle(); else playAt(0);
}

function render(): void {
  byId('library-page').classList.toggle('is-album', open && !!current);
  if (!open) return;
  byId('libpage-album-view').hidden = !current;
  byId('libpage-albums-view').hidden = !!current;
  if (current) renderAlbum(); else renderGrid();
}

/** The Albums tab is on screen; album: the key of one album's page, '' for the grid. */
export function showAlbums(album: string): void {
  const next = album || null;
  if (open && next === current) { render(); return; }
  if (!open && !next) tools?.clear();
  open = true;
  current = next;
  render();
  ensureAlbums();
}

export function hideAlbums(): void {
  open = false;
  current = null;
  render();
}


/** An artist's page: their albums, when there are any. */
export function renderArtistAlbums(name: string | null): void {
  const section = maybeById('artist-albums');
  if (!section) return;
  const who = foldText(name);
  const mine = who ? sortAlbums(getAlbums().filter((a) => foldText(firstArtist(a.artist)) === who), { key: 'name', dir: 'asc' }) : [];
  section.hidden = !mine.length;
  setHtml(byId('artist-albums-list'), mine.map(albumCardHtml).join(''));
}

export function setupAlbums(): void {
  tools = createListTools(byId('libpage-albums-tools'), {
    inputId: 'libpage-albums-search',
    placeholder: () => t('albums.search', 'Search albums'),
    onSearch: renderGrid,
    toList: () => byId('libpage-albums-grid').querySelector<HTMLElement>('.card-link')?.focus(),
    getSort: () => sort,
    onSort: (next) => { sort = next; renderGrid(); },
    sorts: [{ key: 'name', label: () => t('sort.name', 'Name') }, { key: 'artist', label: () => t('sort.artist', 'Artist') }, { key: 'count', label: () => t('sort.count', 'Most songs') }],
  });
  const grid = byId('libpage-albums-grid');
  bindAlbumCards(grid);
  bindAlbumCards(byId('artist-albums-list'));
  const panel = byId('libpage-albums-panel');
  panel.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    if (target.closest('.albums-retry')) ensureAlbums();
    if (target.closest('.albums-all')) navigateTo(libraryPath(null, { tab: 'albums' }));
    if (target.closest('.list-clear')) { tools?.clear(); renderGrid(); }
  });
  byId('album-play').addEventListener('click', pressAlbumPlay);
  const list = byId('album-list');
  list.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    const row = target.closest<HTMLElement>('.queue-item[data-index]');
    if (!row) return;
    if (target.closest('.queue-item-play') && row.classList.contains('playing') && player.isPlaying) { player.pause(); return; }
    if (target.closest('.queue-item-play') || !target.closest('button, a[href]')) playAt(rowIndexOf(row));
  });
  list.addEventListener('keydown', (e) => {
    const row = e.target as HTMLElement;
    if (!row.matches('.queue-item[data-index]')) return;
    const at = rowIndexOf(row);
    const steps: Record<string, number> = { ArrowDown: at + 1, ArrowUp: at - 1, Home: 0, End: songs.length - 1 };
    if (e.key in steps) { e.preventDefault(); list.querySelector<HTMLElement>(`[data-index="${Math.max(0, Math.min(songs.length - 1, steps[e.key]))}"]`)?.focus(); }
    else if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); playAt(at); }
  });
  bindSongMenu(list, '.queue-item[data-index]', (row) => {
    const track = songs[rowIndexOf(row)];
    return track ? { songId: track.libraryId, url: track.url, title: track.title, artist: track.artist, youtubeId: track.youtubeId, track } : null;
  });
  onAlbums(render);
  onArtistIndex(render);
  onFailuresChange(render);
  for (const event of ['track', 'state', 'context'] as const) player.on(event, render);
  window.addEventListener('languageChanged', () => { delete grid.dataset.html; render(); });
}
