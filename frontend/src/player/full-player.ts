// The full player (DESIGN.md 5.10), below 1010px: a full-screen sheet with the
// cover, the song, seek, transport, sound, friends and the queue as a second
// sheet over it. It draws what the player says and holds no state of its own;
// Back, ⌄, Escape or a swipe down close it (overlay-history.ts).
import { byId } from '../shared/dom.ts';
import { formatTime, navigateTo, syncRangeFill, t, trapFocus } from '../shared/ui.ts';
import { state } from '../shared/state.ts';
import { NOTE_SVG, songCover } from '../shared/covers.ts';
import { DOCK_MIN } from '../shared/layout-rules.ts';
import { closeOverlay, leaveOverlays, openOverlay, registerOverlay } from '../shared/overlay-history.ts';
import { creditHtml, onArtistIndex } from '../features/artists/artist-credit.ts';
import { openPlaylistChooser } from '../features/playlists/add-to-playlist.ts';
import { bindReportIcons, bindSongMenu, onReportsChange, reportIconHtml, reportsFor, resolveSongId } from '../features/library/song-reports.ts';
import { listenState, onListenChange, stopListenAlong } from '../features/social/listen-along.ts';
import { toggleSocial } from '../features/social/social.ts';
import { player } from './player.ts';
import { contextLabel, contextPath, currentSong, fillListenStrip, isSelfShuffled } from './player-bar.ts';
import { cycleRepeatMode, paintPlayIcon, repeatLook, togglePlayback } from './playback.ts';
import { createQueueView, trackParts } from './queue-panel.ts';
import type { QueueView } from './queue-panel.ts';

const NAME = 'player';
const QUEUE = 'player-queue';
const wide = window.matchMedia(`(min-width: ${DOCK_MIN}px)`);

let open = false;
let queueOpen = false;
let opener: HTMLElement | null = null;
let queueView: QueueView | null = null;
let seeking = false;

const root = (): HTMLElement => byId('full-player');

export const isFullPlayerOpen = (): boolean => open;

export function openFullPlayer({ queue = false }: { queue?: boolean } = {}): void {
  if (wide.matches || (!player.track && !queue)) return;
  if (!open) opener = document.activeElement as HTMLElement | null;
  openOverlay(NAME);
  if (queue) openOverlay(QUEUE);
}

function setOpen(on: boolean): void {
  if (on && (wide.matches || (!player.track && !queueOpen && !player.upcoming(1).manual.length))) return;
  open = on;
  const el = root();
  el.hidden = !on;
  document.body.classList.toggle('full-player-open', on);
  if (on) {
    render();
    el.focus({ preventScroll: true });
  } else {
    if (queueOpen) setQueueOpen(false);
    el.style.transform = '';
    if (opener && document.contains(opener)) opener.focus({ preventScroll: true });
    opener = null;
  }
}

function setQueueOpen(on: boolean): void {
  if (on && !open) return;
  queueOpen = on;
  const el = byId('fp-queue');
  el.hidden = !on;
  byId('fp-queue-btn').setAttribute('aria-expanded', String(on));
  if (on) {
    queueView?.refresh();
    byId('fp-queue-body').scrollTop = 0;
    el.focus({ preventScroll: true });
  } else if (open) byId('fp-queue-btn').focus({ preventScroll: true });
}

// ------------------------------------------------------------------ drawing

function renderTime(): void {
  const { currentTime, duration } = player;
  byId('fp-current').textContent = formatTime(currentTime);
  byId('fp-duration').textContent = formatTime(duration || player.track?.duration || 0);
  if (seeking) return;
  const bar = byId<HTMLInputElement>('fp-progress');
  bar.value = String(duration ? (currentTime / duration) * 100 : 0);
  bar.setAttribute('aria-valuetext', `${formatTime(currentTime)} / ${formatTime(duration)}`);
  syncRangeFill(bar);
}

function render(): void {
  if (!open) return;
  const track = player.track;
  const parts = track ? trackParts(track) : { title: t('player.nothingPlaying', 'Nothing playing'), artist: '' };
  const title = byId('fp-title');
  if (title.textContent !== parts.title) {
    title.textContent = parts.title;
    title.title = parts.title;
    title.classList.remove('is-long');
    // Too long for its line: it slides to its end once, and back.
    requestAnimationFrame(() => {
      const over = title.scrollWidth - (title.parentElement as HTMLElement).clientWidth;
      if (over <= 0) return;
      title.style.setProperty('--over', `${-over}px`);
      title.style.setProperty('--slide', `${Math.max(3, over / 30)}s`);
      title.classList.add('is-long');
    });
  }
  const artist = byId('fp-artist');
  const artistHtml = creditHtml(parts.artist);
  if (artist.dataset.html !== artistHtml) { artist.innerHTML = artistHtml; artist.dataset.html = artistHtml; }

  const cover = track ? songCover(track) : { src: null, colour: null };
  const art = byId('fp-art');
  art.className = `app-thumb${cover.colour ? ` cover-${cover.colour}` : ''}`;
  const src = cover.src || '';
  if (art.dataset.src !== src || !art.firstChild) {
    art.innerHTML = NOTE_SVG;
    art.dataset.src = src;
    if (src) { const img = document.createElement('img'); img.alt = ''; img.referrerPolicy = 'no-referrer'; img.src = src; art.append(img); }
  }

  const from = player.fromQueue ? t('queue.title', 'Queue') : contextLabel(player.context);
  byId('fp-context-name').textContent = from;
  byId<HTMLButtonElement>('fp-context').disabled = !from || (!player.fromQueue && !contextPath(player.context));
  byId('fp-context').style.visibility = from ? '' : 'hidden';
  const broken = byId('fp-broken');
  const song = currentSong();
  broken.innerHTML = song ? reportIconHtml(reportsFor(song)) : '';
  broken.hidden = !broken.innerHTML;
  byId('fp-menu').hidden = !track;
  byId<HTMLButtonElement>('fp-add').disabled = !track;

  paintPlayIcon(byId('fp-play'), player.isPlaying);
  const look = repeatLook(state.repeatMode);
  const repeat = byId<HTMLButtonElement>('fp-repeat');
  repeat.innerHTML = look.icon;
  repeat.classList.toggle('active', state.repeatMode !== 'off');
  repeat.setAttribute('aria-label', look.label);
  repeat.title = look.label;
  for (const id of ['fp-prev', 'fp-next', 'fp-repeat', 'fp-progress', 'fp-play']) byId<HTMLButtonElement>(id).disabled = !track;
  byId<HTMLButtonElement>('fp-shuffle').disabled = !track || isSelfShuffled();
  fillListenStrip(byId('fp-strip'), byId('fp-strip-text'), byId('fp-stop'));
  renderTime();
}

// ------------------------------------------------------------------- swipes

// Down: close. The sheet follows the finger and goes on or springs back.
function setupSwipeDown(): void {
  const el = root();
  let start: { x: number; y: number; id: number; at: number } | null = null;
  let moving = false;
  el.addEventListener('pointerdown', (e) => {
    if (e.pointerType === 'mouse' || queueOpen || (e.target as HTMLElement).closest('input, .fp-seek')) return;
    start = { x: e.clientX, y: e.clientY, id: e.pointerId, at: performance.now() };
    moving = false;
  });
  el.addEventListener('pointermove', (e) => {
    if (!start || e.pointerId !== start.id) return;
    const dy = e.clientY - start.y;
    if (!moving) {
      if (Math.abs(e.clientX - start.x) > 12 && Math.abs(e.clientX - start.x) > dy) { start = null; return; }
      if (dy < 12) return;
      moving = true;
      el.style.transition = 'none';
    }
    el.style.transform = `translateY(${Math.max(0, dy)}px)`;
  });
  const end = (e: PointerEvent): void => {
    if (!start || e.pointerId !== start.id) return;
    const dy = e.clientY - start.y;
    const fast = dy / Math.max(1, performance.now() - start.at) > 0.6;
    start = null;
    if (!moving) return;
    el.style.transition = '';
    // The tap a swipe ends in must not press what is under the finger.
    const swallow = (c: Event): void => { c.stopPropagation(); c.preventDefault(); };
    window.addEventListener('click', swallow, { capture: true, once: true });
    setTimeout(() => window.removeEventListener('click', swallow, { capture: true }), 50);
    if (e.type === 'pointerup' && (dy > el.clientHeight * 0.25 || (fast && dy > 40))) closeOverlay(NAME);
    else el.style.transform = '';
  };
  el.addEventListener('pointerup', end);
  el.addEventListener('pointercancel', end);
}

export function setupFullPlayer(): void {
  registerOverlay(NAME, () => open, setOpen);
  registerOverlay(QUEUE, () => queueOpen, setQueueOpen);
  const el = root();
  queueView = createQueueView(byId('fp-queue-body'), () => queueOpen);

  byId('fp-close').addEventListener('click', () => closeOverlay(NAME));
  byId('fp-queue-btn').addEventListener('click', () => openOverlay(QUEUE));
  byId('fp-queue-close').addEventListener('click', () => closeOverlay(QUEUE));
  el.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && !e.defaultPrevented) { e.preventDefault(); e.stopPropagation(); closeOverlay(queueOpen ? QUEUE : NAME); return; }
    trapFocus(queueOpen ? byId('fp-queue') : el, e);
  });

  byId('fp-play').addEventListener('click', togglePlayback);
  byId('fp-next').addEventListener('click', () => player.next());
  byId('fp-prev').addEventListener('click', () => player.previous());
  byId('fp-repeat').addEventListener('click', () => { cycleRepeatMode(); render(); });
  byId('fp-stop').addEventListener('click', () => stopListenAlong());
  const bar = byId<HTMLInputElement>('fp-progress');
  bar.addEventListener('input', () => { seeking = true; syncRangeFill(bar); byId('fp-current').textContent = formatTime((Number(bar.value) / 100) * (player.duration || 0)); });
  bar.addEventListener('change', () => { seeking = false; if (player.duration) player.seek((Number(bar.value) / 100) * player.duration); });

  // Links out of here leave the sheet behind, so Back does not pass it again.
  el.addEventListener('click', (e) => {
    const link = (e.target as HTMLElement).closest<HTMLAnchorElement>('a[data-spa-link]');
    if (!link || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    e.preventDefault();
    e.stopPropagation();
    leaveOverlays(() => navigateTo(link.getAttribute('href') as string));
  });
  byId('fp-context').addEventListener('click', () => {
    if (player.fromQueue) { openOverlay(QUEUE); return; }
    const path = contextPath(player.context);
    if (!path) return;
    leaveOverlays(() => {
      state.revealPlayingIn = (player.context as { playlistId?: string } | null)?.playlistId || null;
      navigateTo(path);
      document.dispatchEvent(new CustomEvent('app:reveal-playing'));
    });
  });
  byId('fp-friends').addEventListener('click', () => leaveOverlays(toggleSocial));
  byId('fp-add').addEventListener('click', async () => {
    const song = currentSong();
    if (!song) return;
    const songId = await resolveSongId(song);
    openPlaylistChooser(byId('fp-add'), { songId, url: song.url, title: song.title });
  });
  bindSongMenu(el.querySelector<HTMLElement>('.fp-main'), '.fp-head .song-menu-btn, .fp-cover', () => currentSong());
  bindReportIcons(byId('fp-broken'), () => { const song = currentSong(); return song ? reportsFor(song) : []; });

  for (const event of ['track', 'state', 'context', 'queue'] as const) player.on(event, render);
  player.on('time', () => { if (open) renderTime(); });
  onListenChange(render);
  onReportsChange(render);
  onArtistIndex(render);
  window.addEventListener('languageChanged', render);
  // Nothing left to show, or the window grew: the bar and the docked panel take over.
  player.on('track', (track) => { if (!track && open) closeOverlay(NAME); });
  wide.addEventListener('change', () => { if (wide.matches && open) closeOverlay(NAME); });
  setupSwipeDown();
}
