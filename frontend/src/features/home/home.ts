// Home (DESIGN.md 6.1): tiles for what you open most (pins, then lately played,
// then your newest, Radio last) over shelves: friends listening now, Jump back in,
// recently added songs, artists (artists.ts), your playlists and other people's
// public ones. A shelf with nothing in it is not there. Nothing here is stored but
// the recents (recents.ts, this browser only); every name comes from the live lists.
import { elements, setPlaylistsInterval, viewActivators } from '../../shared/state.ts';
import { byId } from '../../shared/dom.ts';
import { escapeHtml, navigateTo, t } from '../../shared/ui.ts';
import { player } from '../../player/player.ts';
import { bindContextMenu } from '../../shared/context-menu.ts';
import { coverHtml } from '../../shared/covers.ts';
import { onRecents, playlistLastPlayed, recents, resolveContexts } from '../../shared/recents.ts';
import { setupShelves } from '../../shared/shelf.ts';
import { artistCardHtml, bindArtistCards, ensureArtists, loadedArtists, onArtists } from '../artists/artists.ts';
import { albumCardHtml, bindAlbumCards } from '../library/albums.ts';
import { getAlbums, onAlbums } from '../library/album-store.ts';
import { libraryTrack, showLibraryTab } from '../library/library.ts';
import { bindSongMenu } from '../library/song-reports.ts';
import { openLibraryHome } from '../library/library-chips.ts';
import { playlistMenuItems } from '../playlists/playlist-actions.ts';
import { moveToFolderItem } from '../playlists/folder-actions.ts';
import { getPlaylists, isLoaded, loadPlaylists, onPlaylists, togglePlaylistPin } from '../playlists/playlist-store.ts';
import { playlistCoverIndex, playlistInitials } from '../playlists/playlist-filter.ts';
import { ownerText, playingPlaylistId, playlistTitle, quickPlayPlaylist, togglePlaylistPlayback, updatePinButton } from '../playlists/playlist.ts';
import { isRadioActive, playRadioFromTop } from '../radio/radio.ts';
import { friendsListening, listenTo, onPeople } from '../social/social.ts';
import { openPlaylistsPage } from '../playlists/sidebar.ts';
import type { LibraryListResponse, LibrarySong, PlaylistSummary, Track } from '../../shared/types.ts';

const TILES = 8;
const TILES_PHONE = 6;
const JUMP_MAX = 20;
const RECENT_MAX = 20;
const PLAY_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>';
const PAUSE_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>';
const RADIO_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3.24 6.15C2.51 6.43 2 7.17 2 8v12c0 1.1.89 2 2 2h16c1.11 0 2-.9 2-2V8c0-1.11-.89-2-2-2H8.3l8.26-3.34L15.88 1 3.24 6.15zM7 20c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-8h-2v-2h-2v2H4V8h16v4z"/></svg>';
const HEADPHONES = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 1c-4.97 0-9 4.03-9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0-3.87 3.13-7 7-7s7 3.13 7 7v2h-4v8h3c1.66 0 3-1.34 3-3v-7c0-4.97-4.03-9-9-9z"/></svg>';
const EQ_HTML = '<span class="person-eq playlist-eq" aria-hidden="true"><i></i><i></i><i></i></span>';
const LOCK = '<svg class="icon-sm flex-shrink-0" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/></svg>';

const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));
const shown = (): boolean => elements.landingView.classList.contains('active');

let added: LibrarySong[] = []; // the newest songs of the library
let addedStale = true;
let addedLoading = false;

// ------------------------------------------------------------------- markup

// Only when it changed (the lists are polled), with focus kept on the same card.
function setList(id: string, html: string): void {
  const list = byId(id);
  if (list.dataset.html === html) return;
  const active = list.contains(document.activeElement) ? document.activeElement as HTMLElement : null;
  const key = active?.closest<HTMLElement>('[data-card]')?.dataset.card;
  const onButton = !!active && active.tagName === 'BUTTON';
  const scroll = list.scrollLeft;
  list.innerHTML = html;
  list.dataset.html = html;
  list.scrollLeft = scroll;
  if (!key) return;
  const card = list.querySelector<HTMLElement>(`[data-card="${CSS.escape(key)}"]`);
  ((onButton && card?.querySelector<HTMLElement>('button')) || (card?.matches('[tabindex]') ? card : card?.querySelector<HTMLElement>('a')))?.focus({ preventScroll: true });
}
function setSection(id: string, html: string): void {
  byId(id).hidden = !html;
  setList(`${id}-list`, html);
}

const songsText = (n: number): string => (n === 1 ? t('sidebar.oneSong', '1 song') : tf('sidebar.songs', '{count} songs', { count: String(n) }));

// What a tile or a card says about a playlist, and its play button.
function playlistParts(l: PlaylistSummary) {
  const title = playlistTitle(l.name, l.id);
  const playing = l.id === playingPlaylistId();
  const priv = l.visibility === 'private';
  const owner = ownerText(l);
  const songs = songsText(l.songCount);
  const label = [title, priv ? t('landing.private', 'Private') : '', owner, songs, playing ? t('radio.nowPlaying', 'playing') : ''].filter(Boolean).join(', ');
  const playLabel = escapeHtml(playing ? tf('landing.pause', 'Pause {name}', { name: title }) : tf('landing.play', 'Play {name}', { name: title }));
  const play = (cls: string): string => (l.songCount > 0 || playing ? `<button type="button" class="btn-play ${cls}" data-play tabindex="-1" aria-label="${playLabel}" title="${playLabel}">${playing ? PAUSE_ICON : PLAY_ICON}</button>` : '');
  const open = (where: string): string => `data-card="${where}:${escapeHtml(l.id)}" data-playlist-id="${escapeHtml(l.id)}" tabindex="0" role="link" aria-label="${escapeHtml(label)}"`;
  const avatar = (cls = ''): string => `<span class="playlist-avatar ${cls} cover-${playlistCoverIndex(l.id)}" aria-hidden="true">${escapeHtml(playlistInitials(title))}</span>`;
  return { title, playing, priv, owner, songs, play, open, avatar };
}

/** A tile: cover flush left, the name over the whole width, play over its end. */
function tileHtml(l: PlaylistSummary): string {
  const p = playlistParts(l);
  return `<li class="landing-tile playlist-entry${p.playing ? ' is-playing' : ''}" ${p.open('tile')} title="${escapeHtml(p.title)}">${p.avatar()}`
    + `<span class="landing-tile-name">${escapeHtml(p.title)}</span>${p.playing ? EQ_HTML : ''}${p.play('tile-play')}</li>`;
}
function radioTileHtml(): string {
  const playing = isRadioActive() && player.isPlaying;
  const name = t('radio.title', 'Radio');
  const label = escapeHtml(playing ? tf('landing.pause', 'Pause {name}', { name }) : tf('landing.play', 'Play {name}', { name }));
  return `<li class="landing-tile${playing ? ' is-playing' : ''}" data-card="tile:radio" data-radio tabindex="0" role="link" aria-label="${escapeHtml(name)}"><span class="playlist-avatar cover-3" aria-hidden="true">${RADIO_ICON}</span>`
    + `<span class="landing-tile-name">${escapeHtml(name)}</span>${playing ? EQ_HTML : ''}<button type="button" class="btn-play tile-play" data-play tabindex="-1" aria-label="${label}" title="${label}">${playing ? PAUSE_ICON : PLAY_ICON}</button></li>`;
}

function cardHtml(l: PlaylistSummary, where: string): string {
  const p = playlistParts(l);
  const meta = l.isOwner ? p.songs : [p.owner, p.songs].filter(Boolean).join(' · ');
  return `<li class="playlist-card media-card playlist-entry${p.playing ? ' is-playing' : ''}" ${p.open(where)}>`
    + `<span class="playlist-card-media">${p.avatar('playlist-card-art')}${p.play('card-play')}</span>`
    + `<span class="playlist-card-title" title="${escapeHtml(p.title)}">${escapeHtml(p.title)}</span>`
    + `<span class="playlist-card-meta">${p.playing ? EQ_HTML : ''}${p.priv ? LOCK : ''}<span class="text-truncate">${escapeHtml(meta)}</span></span></li>`;
}
function radioCardHtml(): string {
  const playing = isRadioActive() && player.isPlaying;
  const name = t('radio.title', 'Radio');
  const label = escapeHtml(playing ? tf('landing.pause', 'Pause {name}', { name }) : tf('landing.play', 'Play {name}', { name }));
  return `<li class="playlist-card media-card${playing ? ' is-playing' : ''}" data-card="jump:radio" data-radio tabindex="0" role="link" aria-label="${escapeHtml(name)}">`
    + `<span class="playlist-card-media"><span class="playlist-avatar playlist-card-art cover-3" aria-hidden="true">${RADIO_ICON}</span><button type="button" class="btn-play card-play" data-play tabindex="-1" aria-label="${label}" title="${label}">${playing ? PAUSE_ICON : PLAY_ICON}</button></span>`
    + `<span class="playlist-card-title">${escapeHtml(name)}</span><span class="playlist-card-meta"><span class="text-truncate">${escapeHtml(t('radio.subtitleLoading', 'All songs, shuffled'))}</span></span></li>`;
}

function songCardHtml(s: LibrarySong, index: number): string {
  const playing = !!player.track && player.track.libraryId === s.id;
  const title = escapeHtml(s.title);
  const sounding = playing && player.isPlaying;
  const label = escapeHtml(sounding ? tf('queue.pauseNamed', 'Pause {title}', { title: s.title }) : tf('queue.playNamed', 'Play {title}', { title: s.title }));
  return `<li class="playlist-card media-card${playing ? ' is-playing' : ''}" data-card="song:${escapeHtml(s.id)}" data-song-index="${index}" tabindex="0" role="button" aria-label="${escapeHtml([s.title, s.artist].filter(Boolean).join(', '))}">`
    + `<span class="playlist-card-media">${coverHtml(s, 'playlist-card-art')}<button type="button" class="btn-play card-play" data-play tabindex="-1" aria-label="${label}" title="${label}">${sounding ? PAUSE_ICON : PLAY_ICON}</button></span>`
    + `<span class="playlist-card-title" title="${title}">${title}</span><span class="playlist-card-meta">${sounding ? EQ_HTML : ''}<span class="text-truncate">${escapeHtml(s.artist === 'Unknown' ? '' : s.artist)}</span></span></li>`;
}

// ------------------------------------------------------------------- drawing

function tiles(playlists: readonly PlaylistSummary[]): PlaylistSummary[] {
  const max = (window.matchMedia('(width < 768px)').matches ? TILES_PHONE : TILES) - 1; // Radio is the last
  const pinned = playlists.filter((p) => p.pinnedByMe).sort((a, b) => (b.pinnedAt || 0) - (a.pinnedAt || 0));
  const played = playlists.filter((p) => playlistLastPlayed(p.id)).sort((a, b) => (playlistLastPlayed(b.id) || 0) - (playlistLastPlayed(a.id) || 0));
  const newest = playlists.filter((p) => p.isOwner).sort((a, b) => b.createdAt - a.createdAt);
  return [...new Set([...pinned, ...played, ...newest])].slice(0, max);
}

function render(): void {
  if (!shown()) return;
  const playlists = getPlaylists();
  const loaded = isLoaded();
  byId('home-tiles').toggleAttribute('aria-busy', !loaded);
  setList('home-tiles', loaded ? tiles(playlists).map(tileHtml).join('') + radioTileHtml()
    : Array.from({ length: 4 }, () => '<li class="landing-tile skeleton" aria-hidden="true"></li>').join(''));

  setSection('home-friends', friendsListening().map((f) => `<li class="friend-card" data-card="friend:${escapeHtml(f.id)}">`
    + `<div class="friend-card-head">${f.avatarHtml}<span class="friend-name text-truncate">${escapeHtml(f.name)}</span>${EQ_HTML.replace(' playlist-eq', '')}</div>`
    + `<div class="friend-song"><span class="text-truncate" title="${escapeHtml(f.title)}">${escapeHtml(f.title)}</span><span class="text-truncate fg-3">${escapeHtml(f.artist)}</span></div>`
    + `<button type="button" class="btn btn-sm friend-listen" data-person="${escapeHtml(f.id)}">${HEADPHONES}<span class="text-truncate">${escapeHtml(f.following ? t('listen.stop', 'Stop listening along') : t('listen.listenAlong', 'Listen along'))}</span></button></li>`).join(''));

  const live = { playlists: loaded ? playlists : undefined, artists: loadedArtists() || undefined, albums: getAlbums() };
  setSection('home-jump', resolveContexts(recents().contexts, live).slice(0, JUMP_MAX).map((r) => (r.type === 'playlist' ? cardHtml(r.item, 'jump')
    : r.type === 'artist' ? artistCardHtml(r.item) : r.type === 'album' ? albumCardHtml(r.item) : radioCardHtml())).join(''));
  setSection('home-recent', added.map(songCardHtml).join(''));

  const mine = playlists.filter((p) => p.isOwner).sort((a, b) => b.createdAt - a.createdAt);
  const others = playlists.filter((p) => !p.isOwner).sort((a, b) => b.createdAt - a.createdAt);
  setList('my-playlists-section-list', mine.length ? mine.map((p) => cardHtml(p, 'mine')).join('')
    : loaded ? `<li class="app-empty home-empty"><p class="mb-4">${escapeHtml(t('landing.noPlaylists', 'No playlists yet'))}. ${escapeHtml(t('landing.emptyHint', 'Make one, add songs, and share the link to listen together.'))}</p><button type="button" class="btn" data-new-playlist aria-haspopup="dialog">${escapeHtml(t('landing.newPlaylist', 'New playlist'))}</button></li>` : '');
  setSection('playlists-section', others.map((p) => cardHtml(p, 'public')).join(''));
}

// Several things change together when a song starts: draw once.
let queued = false;
function soon(): void {
  if (queued) return;
  queued = true;
  queueMicrotask(() => { queued = false; render(); });
}

async function loadAdded(): Promise<void> {
  if (!addedStale || addedLoading) return;
  addedLoading = true;
  try {
    const res = await fetch(`/api/library?sort=recent&limit=${RECENT_MAX}`, { credentials: 'same-origin' });
    if (!res.ok) return; // what is shown stays
    added = (await res.json() as LibraryListResponse).songs || [];
    addedStale = false;
  } catch { /* offline: the next visit asks again */ } finally { addedLoading = false; }
  soon();
}

/** Socket library:updated. */
let addedTimer: ReturnType<typeof setTimeout> | undefined;
export function handleHomeLibraryUpdated(): void {
  addedStale = true;
  clearTimeout(addedTimer);
  addedTimer = setTimeout(() => { if (shown()) loadAdded(); }, 1500);
}

viewActivators.landing = () => {
  render();
  loadPlaylists();
  loadAdded();
  setPlaylistsInterval(setInterval(loadPlaylists, 10000));
};

// -------------------------------------------------------------------- acting

function activate(card: HTMLElement, play: boolean): void {
  if (card.dataset.radio !== undefined) {
    if (!play) navigateTo('/radio');
    else if (isRadioActive() && player.isPlaying) player.pause();
    else playRadioFromTop();
    return;
  }
  if (card.dataset.songIndex !== undefined) {
    const index = Number(card.dataset.songIndex);
    const song = added[index];
    if (!song) return;
    if (player.track && player.track.libraryId === song.id) { if (play) player.toggle(); else if (!player.isPlaying) player.play(); return; }
    player.playFrom({ type: 'library', name: t('home.recentlyAdded', 'Recently added') }, added.map(libraryTrack), index);
    return;
  }
  const id = card.dataset.playlistId;
  if (!id) return;
  if (play) togglePlaylistPlayback(id); else navigateTo(`/playlist/${id}`);
}

export function setupHome({ newPlaylist }: { newPlaylist: (from: HTMLElement | null) => void }): void {
  setupShelves();
  const main = elements.landingView;
  main.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    if (target.closest('[data-new-playlist]')) { newPlaylist(target.closest<HTMLElement>('[data-new-playlist]')); return; }
    const person = target.closest<HTMLElement>('[data-person]');
    if (person) { listenTo(person.dataset.person as string); return; }
    const all = target.closest<HTMLElement>('[data-home-all]');
    if (all) {
      if (e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      e.preventDefault();
      if (all.dataset.homeAll === 'playlists') openPlaylistsPage(); else showLibraryTab('library');
      return;
    }
    const card = target.closest<HTMLElement>('[data-card]');
    if (card && !target.closest('a[href]')) activate(card, !!target.closest('[data-play]'));
  });
  main.addEventListener('keydown', (e) => {
    const card = e.target as HTMLElement;
    if (!card.matches('[data-card]') || (e.key !== 'Enter' && e.key !== ' ')) return;
    e.preventDefault();
    activate(card, false);
  });
  bindArtistCards(byId('home-jump-list'));
  bindAlbumCards(byId('home-jump-list'));

  for (const id of ['home-tiles', 'home-jump-list', 'my-playlists-section-list', 'playlists-section-list']) {
    bindContextMenu(byId(id), {
      rowSelector: '[data-playlist-id]',
      triggerSelector: '.none',
      label: (row) => tf('playlistMenu.labelFor', 'Actions for {name}', { name: getPlaylists().find((p) => p.id === row.dataset.playlistId)?.name || '' }),
      getItems: (row) => {
        const playlist = row.dataset.playlistId as string;
        const l = getPlaylists().find((p) => p.id === playlist);
        if (!l) return null;
        // Cards are drawn anew as things change: find this one again.
        const returnFocus = () => document.querySelector<HTMLElement>(`#${id} [data-playlist-id="${CSS.escape(playlist)}"]`);
        return playlistMenuItems(l, {
          returnFocus,
          onPlay: () => quickPlayPlaylist(playlist),
          onTogglePin: () => togglePlaylistPin(playlist),
          folderItem: moveToFolderItem(playlist, { returnFocus }),
          onChanged: () => loadPlaylists(),
          onDeleted: () => loadPlaylists(),
        });
      },
    });
  }
  bindSongMenu(byId('home-recent-list'), '[data-song-index]', (row) => {
    const s = added[Number(row.dataset.songIndex)];
    return s ? { songId: s.id, title: s.title, artist: s.artist, album: s.album, youtubeId: s.youtube_id, sourceUrl: s.source_url, track: libraryTrack(s) as Track } : null;
  });

  onPlaylists(soon);
  onPlaylists(updatePinButton);
  onRecents(soon);
  onArtists(soon);
  onAlbums(soon);
  onPeople(soon);
  for (const event of ['state', 'context', 'track'] as const) player.on(event, soon);
  window.matchMedia('(width < 768px)').addEventListener('change', soon);
  window.addEventListener('languageChanged', () => { updatePinButton(); render(); });
  ensureArtists().catch(() => {});
  // The phone's Library tab is the chip used last (library-chips.ts).
  byId('places-library').addEventListener('click', (e) => {
    if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    openLibraryHome();
  });
}
