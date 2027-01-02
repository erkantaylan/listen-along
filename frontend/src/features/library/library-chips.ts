// The library's kind chips (DESIGN.md 7): the same row on the library page, on
// phones also on Artists and on the playlists page (the sidebar shown as a page).
// Below 768px it starts with Playlists; above, the sidebar has the playlists.
import { escapeHtml, navigateTo, t } from '../../shared/ui.ts';
import { storageGet, storageSet } from '../../shared/state.ts';
import { parseRoute } from '../../router.ts';
import type { LibraryTab } from '../../router.ts';
import { leaveOverlays } from '../../shared/overlay-history.ts';
import { libraryTab, setChipCount, showLibraryTab } from './library.ts';
import { albumsOffered, onAlbums } from './album-store.ts';
import { activeJobCount } from './jobs.ts';
import { reportedCount, onReportsChange } from './song-reports.ts';
import { isPlaylistsPageOpen, openPlaylistsPage } from '../playlists/sidebar.ts';

type Chip = 'playlists' | 'artists' | LibraryTab;
const ORDER: readonly Chip[] = ['playlists', 'library', 'artists', 'albums', 'requests', 'downloads', 'broken'];
const LAST_KEY = 'listen-libraryChip';
const phone = window.matchMedia('(width < 768px)');

const label = (chip: Chip): string => ({
  playlists: () => t('landing.playlists', 'Playlists'),
  library: () => t('search.songs', 'Songs'),
  artists: () => t('artists.title', 'Artists'),
  albums: () => t('albums.title', 'Albums'),
  requests: () => t('library.tabRequests', 'Requests'),
  downloads: () => t('library.tabDownloads', 'Downloads'),
  broken: () => t('library.tabBroken', 'Broken'),
}[chip]());

function current(): Chip | null {
  if (isPlaylistsPageOpen()) return 'playlists';
  const tab = libraryTab();
  if (tab) return tab;
  return parseRoute(window.location.pathname, window.location.search).view === 'artists' ? 'artists' : null;
}

const pathOf = (chip: Chip): string => (chip === 'artists' ? '/artists' : chip === 'library' || chip === 'playlists' ? '/library' : `/library?tab=${chip}`);

function open(chip: Chip): void {
  if (chip === 'playlists') { openPlaylistsPage(); return; }
  const go = (): void => { if (chip === 'artists') navigateTo('/artists'); else showLibraryTab(chip); };
  // From the playlists page: it is left, Back does not pass it again.
  if (isPlaylistsPageOpen()) leaveOverlays(go); else go();
}

/** The phone's Library tab: the chip used last, Playlists the first time. */
export function openLibraryHome(): void {
  const last = storageGet(LAST_KEY) as Chip | null;
  const chip = last && ORDER.includes(last) && !(last === 'albums' && !albumsOffered()) ? last : 'playlists';
  if (current() === chip) return;
  open(chip);
}

function render(): void {
  const now = current();
  if (now && phone.matches) storageSet(LAST_KEY, now);
  for (const box of document.querySelectorAll<HTMLElement>('[data-library-chips]')) {
    const shown = ORDER.filter((c) => (c !== 'playlists' || phone.matches) && (c !== 'albums' || albumsOffered() || now === 'albums'));
    const html = `<nav class="chips library-chips" aria-label="${escapeHtml(t('library.sections', 'Library sections'))}">${shown.map((c) => {
      const count = c === 'requests' || c === 'downloads' || c === 'broken' ? `<span class="chip-count" data-chip-count="${c}" hidden></span>` : '';
      return `<a class="chip" href="${pathOf(c)}" data-chip="${c}"${c === now ? ' aria-current="page"' : ''}>${escapeHtml(label(c))}${count}</a>`;
    }).join('')}</nav>`;
    if (box.dataset.html === html) continue;
    const had = box.contains(document.activeElement);
    const scroll = box.querySelector('.chips')?.scrollLeft || 0;
    const counts = [...box.querySelectorAll<HTMLElement>('[data-chip-count]')].map((el) => [el.dataset.chipCount, el.textContent, el.hidden] as const);
    box.innerHTML = html;
    box.dataset.html = html;
    for (const [name, text, hidden] of counts) { const el = box.querySelector<HTMLElement>(`[data-chip-count="${name}"]`); if (el) { el.textContent = text; el.hidden = hidden; } }
    const row = box.querySelector('.chips') as HTMLElement;
    row.scrollLeft = scroll;
    watchFade(row);
    revealChip(row);
    if (had) box.querySelector<HTMLElement>('[aria-current="page"]')?.focus({ preventScroll: true });
  }
  setChipCount('downloads', activeJobCount());
  setChipCount('broken', reportedCount());
}

const FADE = 24;
function revealChip(row: HTMLElement): void {
  const on = row.querySelector<HTMLElement>('[aria-current="page"]');
  if (!on) return;
  const left = on.offsetLeft - row.offsetLeft;
  // Clear of the fade at either end.
  if (left < row.scrollLeft + FADE || left + on.offsetWidth > row.scrollLeft + row.clientWidth - FADE) row.scrollLeft = left - FADE;
}

/** The fade at a cut end of a row of chips. */
export function watchFade(row: HTMLElement): void {
  const sync = (): void => {
    row.classList.toggle('fade-start', row.scrollLeft > 2);
    row.classList.toggle('fade-end', row.scrollLeft + row.clientWidth < row.scrollWidth - 2);
  };
  row.addEventListener('scroll', sync, { passive: true });
  if (window.ResizeObserver) new ResizeObserver(sync).observe(row);
  sync();
}

export function setupLibraryChips(): void {
  document.addEventListener('click', (e) => {
    const chip = (e.target as HTMLElement).closest<HTMLElement>('[data-chip]');
    if (!chip || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    open(chip.dataset.chip as Chip);
  });
  document.addEventListener('app:viewchange', render);
  window.addEventListener('popstate', () => setTimeout(render, 0));
  window.addEventListener('languageChanged', render);
  phone.addEventListener('change', render);
  onAlbums(render);
  onReportsChange(() => setChipCount('broken', reportedCount()));
  render();
}
