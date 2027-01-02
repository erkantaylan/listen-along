// Sorting and searching a list of songs (pure, unit tested in song-sort.test.ts;
// DESIGN.md "List tools"). The Android app's ListRules.kt follows the same rules.
//
// A sort is a key and a direction; 'custom' (the list's own order) has none.
// Titles and names sort in the Turkish alphabet with numbers as numbers; ties
// keep the list's own order, in both directions, so a sort is always stable.
import { foldText } from '../features/playlists/playlist-filter.ts';

export type SortKey = 'custom' | 'title' | 'artist' | 'addedBy' | 'addedAt' | 'duration' | 'name' | 'count' | 'recent';
export type SortDir = 'asc' | 'desc';
export interface Sort {
  key: SortKey;
  dir: SortDir;
}

export const CUSTOM: Readonly<Sort> = Object.freeze({ key: 'custom', dir: 'asc' });

/** The direction a key starts in: newest first, most first; everything else A-Z / shortest first. */
export const firstDir = (key: SortKey): SortDir => (key === 'addedAt' || key === 'count' || key === 'recent' ? 'desc' : 'asc');
const flip = (dir: SortDir): SortDir => (dir === 'asc' ? 'desc' : 'asc');

/** The sort menu: another key starts in its own direction, the current one flips. */
export function chooseSort(current: Sort, key: SortKey): Sort {
  if (key === 'custom') return { ...CUSTOM };
  return current.key === key ? { key, dir: flip(current.dir) } : { key, dir: firstDir(key) };
}

/** A column head: its first direction, then the other, then back to the list's own order. */
export function cycleSort(current: Sort, key: SortKey, home: Sort = CUSTOM): Sort {
  if (current.key !== key) return { key, dir: firstDir(key) };
  if (current.dir === firstDir(key)) return { key, dir: flip(current.dir) };
  return { ...home };
}

const collator = new Intl.Collator('tr', { sensitivity: 'base', numeric: true });
export const compareText = (a: string, b: string): number => collator.compare(a.trim(), b.trim());

/** What a song is sorted by: text or a number; null / '' / 0 dates sort last in both directions. */
export type SortValue = string | number | null | undefined;

export function sortBy<T>(list: readonly T[], sort: Sort, valueOf: (item: T, key: SortKey) => SortValue): T[] {
  if (sort.key === 'custom') return list.slice();
  const sign = sort.dir === 'asc' ? 1 : -1;
  const rows = list.map((item, at) => ({ item, at, value: valueOf(item, sort.key) }));
  const missing = (v: SortValue): boolean => v === null || v === undefined || v === '' || (typeof v === 'number' && !(v > 0));
  rows.sort((a, b) => {
    const ma = missing(a.value);
    const mb = missing(b.value);
    if (ma || mb) return ma && mb ? a.at - b.at : ma ? 1 : -1;
    const by = typeof a.value === 'number' && typeof b.value === 'number'
      ? a.value - b.value
      : compareText(String(a.value), String(b.value));
    return by ? sign * by : a.at - b.at;
  });
  return rows.map((r) => r.item);
}

/** The folded words of a query. */
export const wordsOf = (query: string | null | undefined): string[] => foldText(query).split(' ').filter(Boolean);

/** Every word must be in the (already folded) text. */
export const matchesWords = (hay: string, words: readonly string[]): boolean => words.every((w) => hay.includes(w));

// ------------------------------------------------- the sort kept per playlist

export const SORT_STORE_MAX = 50;
const KEYS: readonly SortKey[] = ['custom', 'title', 'artist', 'addedBy', 'addedAt', 'duration'];

const isSort = (v: unknown): v is [string, SortKey, SortDir] => Array.isArray(v) && typeof v[0] === 'string'
  && KEYS.includes(v[1] as SortKey) && (v[2] === 'asc' || v[2] === 'desc');

/** listen-playlistSort: [[playlistId, key, dir], …], the most recently set first. */
export function readSorts(raw: string | null | undefined): [string, SortKey, SortDir][] {
  let data: unknown;
  try { data = JSON.parse(raw || '[]'); } catch { return []; }
  return Array.isArray(data) ? data.filter(isSort).slice(0, SORT_STORE_MAX) : [];
}

/** The sort of one playlist. Without one of its own, the old page-wide choice (listen-queueSort) still counts. */
export function playlistSort(raw: string | null | undefined, id: string | null | undefined, legacy?: string | null): Sort {
  const own = readSorts(raw).find((e) => e[0] === id);
  if (own) return { key: own[1], dir: own[2] };
  if (legacy === 'newest') return { key: 'addedAt', dir: 'desc' };
  if (legacy === 'oldest') return { key: 'addedAt', dir: 'asc' };
  return { ...CUSTOM };
}

/** The stored value after setting one playlist's sort (a custom one is kept too: it overrides the old choice). */
export function withSort(raw: string | null | undefined, id: string, sort: Sort): string {
  return JSON.stringify([[id, sort.key, sort.dir], ...readSorts(raw).filter((e) => e[0] !== id)].slice(0, SORT_STORE_MAX));
}
