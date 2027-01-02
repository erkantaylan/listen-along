// Shelves (DESIGN.md 5.5): one row of cards that scrolls sideways. With a mouse,
// while it does not fit, ‹ › stand in its heading; on touch it is swiped. Every
// [data-shelf] list in a .landing-section gets this once (setupShelves).
import { t } from './ui.ts';

const PREV = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M15.41 7.41 14 6l-6 6 6 6 1.41-1.41L10.83 12z"/></svg>';
const NEXT = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/></svg>';

function setupShelf(list: HTMLElement): void {
  const head = list.closest('.landing-section')?.querySelector('.landing-section-head');
  if (!head) return;
  const nav = document.createElement('span');
  nav.className = 'shelf-nav';
  nav.hidden = true;
  const button = (icon: string, dir: 1 | -1): HTMLButtonElement => {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'btn-text theme-secondary btn-icon btn-sm';
    b.innerHTML = icon;
    b.addEventListener('click', () => list.scrollBy({ left: dir * Math.max(list.clientWidth * 0.8, 160), behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' }));
    nav.append(b);
    return b;
  };
  const prev = button(PREV, -1);
  const next = button(NEXT, 1);
  head.append(nav);
  const label = (): void => {
    for (const [b, text] of [[prev, t('artists.scrollBack', 'Scroll back')], [next, t('artists.scrollOn', 'Scroll on')]] as const) { b.setAttribute('aria-label', text); b.title = text; }
  };
  const sync = (): void => {
    nav.hidden = list.scrollWidth - list.clientWidth <= 1;
    prev.disabled = list.scrollLeft <= 1;
    next.disabled = list.scrollLeft >= list.scrollWidth - list.clientWidth - 1;
  };
  list.addEventListener('scroll', sync, { passive: true });
  if (window.ResizeObserver) new ResizeObserver(sync).observe(list);
  new MutationObserver(sync).observe(list, { childList: true });
  window.addEventListener('languageChanged', label);
  label();
  sync();
}

export function setupShelves(): void {
  document.querySelectorAll<HTMLElement>('[data-shelf]').forEach(setupShelf);
}
