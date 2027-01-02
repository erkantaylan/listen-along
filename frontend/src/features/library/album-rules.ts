// Albums, made from the songs the library has (pure, unit tested in
// album-rules.test.ts; DESIGN.md 9.7, the Android app's AlbumRules.kt has the same
// rule). Nothing is stored: an album is every song with the same album name and
// the same first artist. No track numbers exist, so its songs are by title.
import { foldText } from '../playlists/playlist-filter.ts';
import { compareText, matchesWords, wordsOf } from '../../shared/song-sort.ts';
import type { Sort } from '../../shared/song-sort.ts';

export interface AlbumSong {
  id: string;
  title: string;
  artist?: string | null;
  album?: string | null;
  youtube_id?: string | null;
  duration_sec?: number | null;
}

export interface Album<S extends AlbumSong = AlbumSong> {
  key: string;
  name: string;
  artist: string;
  /** The first song that has a video: the cover. */
  youtubeId: string | null;
  songs: S[];
}

/** One song is not an album to show. */
export const MIN_SONGS = 2;
/** With fewer albums than this they are not offered at all. */
export const MIN_ALBUMS = 3;

/** The credit's first artist: before a comma or "feat.". */
export const firstArtist = (credit: string | null | undefined): string => String(credit || '').split(/,|\bfeat\./i)[0].trim();

export function albumKey(album: string | null | undefined, credit: string | null | undefined): string | null {
  const name = foldText(album);
  return name ? `${name}|${foldText(firstArtist(credit))}` : null;
}

// The most used spelling, the first seen when two are used alike.
function mostUsed(values: string[]): string {
  const counts = new Map<string, number>();
  for (const v of values) counts.set(v, (counts.get(v) || 0) + 1);
  let best = '';
  for (const [v, n] of counts) if (!best || n > (counts.get(best) as number)) best = v;
  return best;
}

export function groupAlbums<S extends AlbumSong>(songs: readonly S[], minSongs = MIN_SONGS): Album<S>[] {
  const groups = new Map<string, S[]>();
  for (const s of songs) {
    const key = albumKey(s.album, s.artist);
    if (!key) continue;
    const group = groups.get(key);
    if (group) group.push(s); else groups.set(key, [s]);
  }
  const out: Album<S>[] = [];
  for (const [key, list] of groups) {
    if (list.length < minSongs) continue;
    out.push({
      key,
      name: mostUsed(list.map((s) => String(s.album).trim())),
      artist: mostUsed(list.map((s) => firstArtist(s.artist))),
      youtubeId: list.find((s) => s.youtube_id)?.youtube_id || null,
      songs: list.slice().sort((a, b) => compareText(a.title, b.title)),
    });
  }
  return sortAlbums(out, { key: 'name', dir: 'asc' });
}

export function sortAlbums<A extends Pick<Album, 'key' | 'name' | 'artist' | 'songs'>>(albums: readonly A[], sort: Sort): A[] {
  const byName = (a: A, b: A): number => compareText(a.name, b.name) || (a.key < b.key ? -1 : 1);
  const by = sort.key === 'artist' ? (a: A, b: A) => compareText(a.artist, b.artist)
    : sort.key === 'count' ? (a: A, b: A) => a.songs.length - b.songs.length
      : (a: A, b: A) => compareText(a.name, b.name);
  const sign = sort.dir === 'asc' ? 1 : -1;
  return albums.slice().sort((a, b) => sign * by(a, b) || byName(a, b));
}

/** Every word in the album's or the artist's name. */
export function filterAlbums<A extends Pick<Album, 'name' | 'artist'>>(albums: A[], query: string): A[] {
  const words = wordsOf(query);
  return words.length ? albums.filter((a) => matchesWords(foldText(`${a.name} ${a.artist}`), words)) : albums;
}
