// What a song's cover is (pure, unit tested in covers.test.ts): its YouTube
// thumbnail, else a music note on a colour picked from the artist, so the same
// artist always has the same colour (DESIGN.md "Covers"; the Android app's
// CoverArt.kt does the same). The note is also what shows while the picture loads
// and when it fails (setupCovers in ui.ts takes a failed picture away).
//
// mqdefault.jpg is 16:9 without black bars; default.jpg and hqdefault.jpg are 4:3
// with the bars burnt in, so nothing drawn at 40px or more uses them.
import { foldText, playlistCoverIndex } from '../features/playlists/playlist-filter.ts';

/** Anything with a song's fields: a queue entry, a library song, a player track. */
export interface CoverSource {
  youtubeId?: string | null;
  youtube_id?: string | null;
  url?: string | null;
  thumbnail?: string | null;
  artist?: string | null;
  artistName?: string | null;
}

export type CoverSize = 'mqdefault' | 'default';

export interface SongCover {
  /** The picture, or null: only the note. */
  src: string | null;
  /** 1..6 (--app-cover-N), or null when the artist is unknown (the raised surface). */
  colour: number | null;
}

const YOUTUBE_URL = /(?:[?&]v=|youtu\.be\/|\/shorts\/|\/embed\/|ytimg\.com\/vi(?:_webp)?\/)([A-Za-z0-9_-]{11})/;

export function youtubeIdOf(song: CoverSource): string | null {
  const id = song.youtubeId || song.youtube_id;
  if (id) return id;
  for (const url of [song.url, song.thumbnail]) {
    const m = YOUTUBE_URL.exec(String(url || ''));
    if (m) return m[1];
  }
  return null;
}

/** The colour an artist's songs (and their own placeholder) get, or null for no known artist. */
export function artistColour(artist: string | null | undefined): number | null {
  const name = foldText(artist);
  return name && name !== 'unknown' ? playlistCoverIndex(name) : null;
}

export function songCover(song: CoverSource, size: CoverSize = 'mqdefault'): SongCover {
  const colour = artistColour(song.artistName || song.artist);
  const id = youtubeIdOf(song);
  if (id) return { src: `https://i.ytimg.com/vi/${encodeURIComponent(id)}/${size}.jpg`, colour };
  const other = String(song.thumbnail || '');
  return { src: /^(https?:\/\/|\/(?!\/))/i.test(other) ? other : null, colour };
}

const ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
const escape = (value: string): string => value.replace(/[&<>"']/g, (c) => ESCAPES[c]);

export const NOTE_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"/></svg>';

/** A cover box: the note on its colour with the picture over it. extra: trusted markup inside the box. */
export function coverHtml(song: CoverSource, cls = '', extra = ''): string {
  const { src, colour } = songCover(song);
  return `<span class="app-thumb${colour ? ` cover-${colour}` : ''}${cls ? ` ${cls}` : ''}" aria-hidden="true">${NOTE_SVG}`
    + `${src ? `<img src="${escape(src)}" alt="" loading="lazy" decoding="async" referrerpolicy="no-referrer">` : ''}${extra}</span>`;
}
