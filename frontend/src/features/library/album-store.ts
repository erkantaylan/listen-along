// The library's albums for everything that names one: the Albums tab, an album's
// page, an artist's page, the song menu, Home and search. Made in the browser from
// GET /api/stations/all/songs (the one list that has every song and its album);
// songs with an open report are not in it. Loaded once, soon after start-up, and
// again when the library changes.
import { MIN_ALBUMS, albumKey, groupAlbums } from './album-rules.ts';
import type { Album } from './album-rules.ts';
import type { StationWithSongs } from '../../shared/types.ts';

export type LibraryAlbum = Album<StationWithSongs['songs'][number]>;

const REFRESH_MS = 1500;
let albums: LibraryAlbum[] = [];
let byKey = new Map<string, LibraryAlbum>();
let loaded = false;
let failed = false;
let stale = true;
let loading: Promise<void> | null = null;
let timer: ReturnType<typeof setTimeout> | undefined;
const listeners = new Set<() => void>();

export const getAlbums = (): LibraryAlbum[] => albums;
export const getAlbum = (key: string): LibraryAlbum | null => byKey.get(key) || null;
export const albumsLoaded = (): boolean => loaded;
export const albumsFailed = (): boolean => failed;
/** Enough albums to be worth a chip, a tile and a menu item. */
export const albumsOffered = (): boolean => (loaded ? albums.length >= MIN_ALBUMS : remembered());
// Before the list is here: as it was last time, so the chips do not jump.
const OFFERED_KEY = 'listen-albumsOffered';
const remembered = (): boolean => { try { return localStorage.getItem(OFFERED_KEY) === '1'; } catch { return false; } };
export function onAlbums(fn: () => void): void { listeners.add(fn); }

/** The album a song is on, when it is one that is shown. */
export function albumOf(album: string | null | undefined, artist: string | null | undefined): LibraryAlbum | null {
  const key = albumsOffered() ? albumKey(album, artist) : null;
  return key ? getAlbum(key) : null;
}

export function ensureAlbums(): Promise<void> {
  if (loaded && !stale) return Promise.resolve();
  if (loading) return loading;
  loading = (async () => {
    try {
      const res = await fetch('/api/stations/all/songs', { credentials: 'same-origin' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = await res.json() as StationWithSongs;
      albums = groupAlbums(data.songs || []);
      byKey = new Map(albums.map((a) => [a.key, a]));
      loaded = true;
      failed = false;
      stale = false;
      try { localStorage.setItem(OFFERED_KEY, albums.length >= MIN_ALBUMS ? '1' : '0'); } catch { /* storage blocked */ }
    } catch {
      failed = true; // what was loaded before stays
    } finally {
      loading = null;
    }
    for (const fn of listeners) { try { fn(); } catch (err) { console.error(err); } }
  })();
  return loading;
}

/** Socket library:updated, or a reconnect. */
export function handleAlbumsLibraryUpdated(): void {
  stale = true;
  clearTimeout(timer);
  timer = setTimeout(ensureAlbums, REFRESH_MS);
}

/** After the page has settled: the song menu and Home want to know which albums there are. */
export function preloadAlbums(): void {
  setTimeout(() => { ensureAlbums(); }, 1500);
}
