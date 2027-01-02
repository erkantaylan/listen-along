// What was played and searched lately, in this browser only (DESIGN.md 6.2): for
// Jump back in, the "Recently played" sort and the recent searches. Never sent
// anywhere. One object per account in localStorage, listen-recents:<users.id>:
//   { v: 1, contexts: [{ type, id, name, at }], songs: [libraryId…], searches: [{ text | item, at }] }
// A name in it is only a note: what is shown is resolved against the live lists
// (resolveContexts), so a playlist that is gone or went private never shows.
// The first half is pure (recents.test.ts).

export type RecentType = 'playlist' | 'artist' | 'album' | 'radio';
export interface RecentContext { type: RecentType; id: string; name: string; at: number }
/** A search that was used: the words, or the artist / playlist / album it led to. */
export interface RecentItem { type: 'artist' | 'playlist' | 'album'; id: string; name: string }
export interface RecentSearch { text?: string; item?: RecentItem; at: number }
export interface Recents { v: 1; contexts: RecentContext[]; songs: string[]; searches: RecentSearch[] }

export const MAX_CONTEXTS = 30;
export const MAX_SONGS = 50;
export const MAX_SEARCHES = 10;
/** A context counts once one of its songs has played this long. */
export const PLAYED_S = 10;

const TYPES: readonly string[] = ['playlist', 'artist', 'album', 'radio'];
const isObject = (v: unknown): v is Record<string, unknown> => !!v && typeof v === 'object';
const isItem = (v: unknown): v is RecentItem => isObject(v) && ['artist', 'playlist', 'album'].includes(String(v.type)) && typeof v.id === 'string' && typeof v.name === 'string';

export const emptyRecents = (): Recents => ({ v: 1, contexts: [], songs: [], searches: [] });

/** What storage holds, whatever it is: bad parts are dropped one by one. */
export function parseRecents(raw: string | null | undefined): Recents {
  let data: unknown;
  try { data = JSON.parse(raw || ''); } catch { return emptyRecents(); }
  if (!isObject(data) || data.v !== 1) return emptyRecents();
  const list = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);
  return {
    v: 1,
    contexts: list(data.contexts).filter((c): c is RecentContext => isObject(c) && TYPES.includes(String(c.type)) && typeof c.id === 'string' && typeof c.name === 'string' && Number.isFinite(c.at)).slice(0, MAX_CONTEXTS),
    songs: list(data.songs).filter((s): s is string => typeof s === 'string').slice(0, MAX_SONGS),
    searches: list(data.searches).filter((s): s is RecentSearch => isObject(s) && Number.isFinite(s.at) && ((typeof s.text === 'string' && !!s.text) || isItem(s.item))).slice(0, MAX_SEARCHES),
  };
}

// A playlist's name is never written: it may be a private one's, and storage outlives the sign-in.
const unnamed = <T extends { type: string; name: string }>(c: T): T => (c.type === 'playlist' ? { ...c, name: '' } : c);

export function withContext(r: Recents, entry: RecentContext): Recents {
  const c = unnamed(entry);
  return { ...r, contexts: [c, ...r.contexts.filter((x) => x.type !== c.type || x.id !== c.id)].slice(0, MAX_CONTEXTS) };
}

export function withSong(r: Recents, id: string): Recents {
  return { ...r, songs: [id, ...r.songs.filter((x) => x !== id)].slice(0, MAX_SONGS) };
}

const searchKey = (s: RecentSearch): string => (s.item ? `${s.item.type}:${s.item.id}` : `text:${String(s.text).toLocaleLowerCase('tr')}`);
export function withSearch(r: Recents, entry: RecentSearch): Recents {
  const s = entry.item ? { ...entry, item: unnamed(entry.item) } : entry;
  return { ...r, searches: [s, ...r.searches.filter((x) => searchKey(x) !== searchKey(s))].slice(0, MAX_SEARCHES) };
}
export function withoutSearch(r: Recents, index: number): Recents {
  return { ...r, searches: r.searches.filter((_, i) => i !== index) };
}

/** The live lists an entry is looked up in; undefined: not loaded, its entries wait. */
export interface LiveLists<P, A, B> {
  playlists?: readonly P[];
  artists?: readonly A[];
  albums?: readonly B[];
}
export type Resolved<P, A, B> =
  | { type: 'playlist'; item: P; at: number } | { type: 'artist'; item: A; at: number }
  | { type: 'album'; item: B; at: number } | { type: 'radio'; at: number };

/** The contexts that exist now, newest first, as the live things they are. */
export function resolveContexts<P extends { id: string }, A extends { key: string }, B extends { key: string }>(contexts: readonly RecentContext[], live: LiveLists<P, A, B>): Resolved<P, A, B>[] {
  return contexts.flatMap((c): Resolved<P, A, B>[] => {
    if (c.type === 'radio') return [{ type: 'radio', at: c.at }];
    if (c.type === 'playlist') { const item = live.playlists?.find((p) => p.id === c.id); return item ? [{ type: 'playlist', item, at: c.at }] : []; }
    if (c.type === 'artist') { const item = live.artists?.find((a) => a.key === c.id); return item ? [{ type: 'artist', item, at: c.at }] : []; }
    const item = live.albums?.find((a) => a.key === c.id);
    return item ? [{ type: 'album', item, at: c.at }] : [];
  });
}

// ------------------------------------------------------------ this browser's

let key: string | null = null;
let now: Recents = emptyRecents();
const listeners = new Set<() => void>();

const notify = (): void => { for (const fn of listeners) { try { fn(); } catch (err) { console.error(err); } } };

function save(next: Recents): void {
  now = next;
  if (key) { try { localStorage.setItem(key, JSON.stringify(next)); } catch { /* storage blocked: this page load only */ } }
  notify();
}

/** Once the account is known. */
export function setupRecents(userId: string): void {
  key = `listen-recents:${userId}`;
  const read = (): void => { try { now = parseRecents(localStorage.getItem(key as string)); } catch { now = emptyRecents(); } };
  read();
  // Another tab of this browser wrote.
  window.addEventListener('storage', (e) => { if (e.key === key) { read(); notify(); } });
}

export const recents = (): Recents => now;
export function onRecents(fn: () => void): void { listeners.add(fn); }
export const recordContext = (type: RecentType, id: string, name: string): void => save(withContext(now, { type, id, name, at: Date.now() }));
export const recordSong = (id: string): void => save(withSong(now, id));
export const recordSearch = (s: Omit<RecentSearch, 'at'>): void => save(withSearch(now, { ...s, at: Date.now() }));
export const forgetSearch = (index: number): void => save(withoutSearch(now, index));
export const clearSearches = (): void => save({ ...now, searches: [] });
export const playlistLastPlayed = (id: string): number | null => now.contexts.find((c) => c.type === 'playlist' && c.id === id)?.at ?? null;
