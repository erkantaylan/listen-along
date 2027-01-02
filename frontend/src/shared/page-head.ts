// The sticky bar of a page with a header (DESIGN.md 5.2): a 56px row with the
// back arrow; once the header has scrolled away it also has the page's name and a
// small Play, on the surface colour, above the sticky table head.
import { maybeById } from './dom.ts';

/** Height of the bar: the table head sticks right under it. */
export const BAR_HEIGHT = 56;

/** scroller: the element that scrolls; its .page-bar reacts to the .page-head in it leaving the view. */
export function setupPageBar(scroller: HTMLElement): void {
  const bar = scroller.querySelector<HTMLElement>('.page-bar');
  // The library's scroller has two headers, one at a time: its own and an album's.
  const heads = [...scroller.querySelectorAll<HTMLElement>('.page-head')];
  const shownHead = (): HTMLElement => heads.find((h) => h.offsetParent !== null) || heads[0];
  if (!bar || !heads.length) return;
  const name = bar.querySelector<HTMLElement>('.page-bar-name');
  const play = bar.querySelector<HTMLButtonElement>('.page-bar-play');
  let on: boolean | null = null;
  const sync = (): void => {
    const next = scroller.scrollTop > 0 && shownHead().getBoundingClientRect().bottom <= scroller.getBoundingClientRect().top + BAR_HEIGHT + 4;
    if (next === on) return;
    on = next;
    bar.classList.toggle('is-stuck', next);
    if (name) name.setAttribute('aria-hidden', 'true'); // the h1 has said it
    if (play) play.tabIndex = next ? 0 : -1;
  };
  scroller.addEventListener('scroll', sync, { passive: true });
  if (window.ResizeObserver) { const observer = new ResizeObserver(sync); heads.forEach((h) => observer.observe(h)); }
  sync();
}

const PLAY_PATH = 'M8 5v14l11-7z';
const PAUSE_PATH = 'M6 19h4V5H6v14zm8-14v14h4V5h-4z';

/** The header's Play and the bar's small one say the same: play, or pause while this page is sounding. */
export function syncPlayButtons(ids: readonly string[], { sounding, disabled, play, pause }: { sounding: boolean; disabled: boolean; play: string; pause: string }): void {
  for (const id of ids) {
    const btn = maybeById<HTMLButtonElement>(id);
    if (!btn) continue;
    btn.disabled = disabled;
    (btn.querySelector('path') as SVGPathElement).setAttribute('d', sounding ? PAUSE_PATH : PLAY_PATH);
    const label = sounding ? pause : play;
    btn.setAttribute('aria-label', label);
    btn.title = label;
  }
}
