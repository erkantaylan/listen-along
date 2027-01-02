// The artists the library knows, for links in a song's credit (artist-links.ts
// has the rule). artists.ts fills it each time it loads GET /api/artists; rows
// drawn before that show plain text and are drawn again by onArtistIndex.
import { escapeHtml } from '../../shared/ui.ts';
import { artistPath } from '../../router.ts';
import { artistIndex, artistLinks } from './artist-links.ts';
import type { ArtistIndex, LinkableArtist } from './artist-links.ts';

let index: ArtistIndex = new Map();
let signature = '';
const listeners = new Set<() => void>();

export function setArtistIndex(artists: readonly LinkableArtist[]): void {
  const next = artists.map((a) => `${a.key}\n${a.name}`).sort().join('\n');
  if (next === signature) return;
  signature = next;
  index = artistIndex(artists);
  for (const fn of listeners) { try { fn(); } catch (err) { console.error(err); } }
}

/** The known artists changed: rows with credits can be drawn again. */
export function onArtistIndex(fn: () => void): void { listeners.add(fn); }

/** The artists a credit names, each once. */
export function artistsOf(credit: string | null | undefined): { key: string; name: string }[] {
  const seen = new Set<string>();
  return artistLinks(credit, index).flatMap((p) => {
    if (!p.key || seen.has(p.key)) return [];
    seen.add(p.key);
    return [{ key: p.key, name: p.text.trim() }];
  });
}

/** A credit as markup: every artist the library knows is a link to their page. */
export function creditHtml(credit: string | null | undefined): string {
  return artistLinks(credit, index).map((p) => (p.key
    ? `<a class="artist-link" href="${escapeHtml(artistPath(p.key))}" data-spa-link>${escapeHtml(p.text)}</a>`
    : escapeHtml(p.text))).join('');
}
