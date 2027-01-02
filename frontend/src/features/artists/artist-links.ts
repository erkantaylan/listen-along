// Which artists a song's credit names, for links in rows and "Go to artist"
// (pure, unit tested in artist-links.test.ts; the Android app has the same rule).
// The artists are GET /api/artists; the server's own splitting
// (artistCredits.ts) decides who exists, this only finds them in the text.
import { foldText } from '../playlists/playlist-filter.ts';
import type { Artist } from '../../shared/types.ts';

export type LinkableArtist = Pick<Artist, 'key' | 'name'>;

/** A piece of the credit: plain text, or an artist's name (key set). Joined, they are the credit again. */
export interface CreditPart {
  text: string;
  key: string | null;
}

// Letters and digits only: "Mor ve Ötesi" = "mor ve otesi", "AC/DC" = "acdc".
const foldName = (name: string): string => foldText(name).replace(/[^\p{L}\p{N}]/gu, '');

export type ArtistIndex = ReadonlyMap<string, LinkableArtist>;

export function artistIndex(artists: readonly LinkableArtist[]): ArtistIndex {
  const out = new Map<string, LinkableArtist>();
  for (const a of artists) {
    const k = foldName(a.name);
    if (k && !out.has(k)) out.set(k, a);
  }
  return out;
}

const SEPARATORS = /(\s*[,;]\s*| \/ | & | feat\. | ft\. | x )/i;

export function artistLinks(credit: string | null | undefined, artists: ArtistIndex): CreditPart[] {
  const text = String(credit || '');
  if (!text) return [];
  const find = (part: string): LinkableArtist | undefined => artists.get(foldName(part));
  // The whole credit first: "Earth, Wind & Fire" is one artist.
  const whole = find(text);
  if (whole) return [{ text, key: whole.key }];
  const parts: CreditPart[] = [];
  const plain = (s: string): void => {
    const last = parts[parts.length - 1];
    if (last && !last.key) last.text += s;
    else if (s) parts.push({ text: s, key: null });
  };
  text.split(SEPARATORS).forEach((piece, i) => {
    const artist = i % 2 === 0 && piece ? find(piece) : undefined;
    if (artist) parts.push({ text: piece, key: artist.key });
    else plain(piece);
  });
  return parts;
}
