// The app-wide player: a bar at the bottom of every page from 768px, a mini
// player above the tab bar on phones (the same element, #player-bar), where a tap
// opens the full player (full-player.ts) and nothing shows with nothing loaded.
// The cover, times and play button are drawn by playback.ts / audio.ts; this
// module does visibility and the room the player takes, the song's lines, opening
// where it plays from, the Queue button and the listen-along strip.
import { state, elements } from '../shared/state.ts';
import { escapeHtml, navigateTo, t } from '../shared/ui.ts';
import { player } from './player.ts';
import { artistPath, libraryPath, playlistPath, searchPath } from '../router.ts';
import { DOCK_MIN } from '../shared/layout-rules.ts';
import { creditHtml, onArtistIndex } from '../features/artists/artist-credit.ts';
import { songParts } from '../features/queue/queue-format.ts';
import { openFullPlayer } from './full-player.ts';
import { toggleSocialTab } from '../features/social/social.ts';
import { listenState, onListenChange, followersText, stopListenAlong } from '../features/social/listen-along.ts';
import { bindSongMenu, bindReportIcons, reportIconHtml, reportsFor, onReportsChange } from '../features/library/song-reports.ts';
import { byId, maybeById } from '../shared/dom.ts';
import type { MenuSong } from '../features/library/song-reports.ts';
import type { PlayerContext } from './player.ts';

// The current song as the song menu / reports see it.
export function currentSong(): MenuSong | null {
  const track = player.track;
  if (!track) return null;
  const { title, artist } = songParts({ title: track.title, artistName: track.artistName || track.artist || null });
  return { songId: track.libraryId || null, url: track.url, title, artist, youtubeId: track.youtubeId, track };
}

// The warning icon (reported song) and the ⋮ button follow the track.
function refreshBroken(): void {
  const song = currentSong();
  const el = $('track-broken');
  if (el) {
    const html = song ? reportIconHtml(reportsFor(song)) : '';
    el.innerHTML = html;
    el.hidden = !html;
  }
  const btn = $('player-menu-btn');
  if (btn) btn.hidden = !song;
}

const $ = <T extends HTMLElement = HTMLElement>(id: string): T | null => maybeById<T>(id);
// t() with {placeholders} filled in the fallback too (t returns it raw).
const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));
const CONTROL_IDS = ['repeat-btn', 'shuffle-btn', 'prev-btn', 'next-btn', 'progress-bar'];

// Hidden only before sign-in (login / pending approval, the admin login).
function refreshVisibility(): void {
  const bar = $('player-bar');
  if (!bar) return;
  const signedOut = (elements.loginView && elements.loginView.classList.contains('active'))
    || (elements.pendingView && elements.pendingView.classList.contains('active'))
    || (elements.dashboardView && elements.dashboardView.classList.contains('active') && !byId('adm-gate').hidden);
  bar.hidden = signedOut;
  document.body.classList.toggle('has-player-bar', !signedOut);
  document.body.classList.toggle('has-mini-player', !signedOut && !!player.track);
}

// Where the music comes from, for the bar's second line and the open button.
export function contextLabel(ctx: PlayerContext | null | undefined): string {
  if (!ctx) return '';
  if (ctx.type === 'library') return t('player.fromLibrary', 'Music Library');
  if (ctx.type === 'radio') return t('radio.title', 'Radio');
  if (ctx.type === 'artist' || ctx.type === 'album') return ctx.name || ctx.key;
  if (ctx.type === 'search') return ctx.query ? tf('search.fromSearch', 'Search “{query}”', { query: ctx.query }) : t('search.title', 'Search');
  if (ctx.type === 'listen') {
    // Only while actually listening along (the track stays after stopping).
    const { leader } = listenState();
    return leader && leader.id === ctx.leaderId ? tf('listen.withName', 'Listening along with {name}', { name: leader.name }) : '';
  }
  return ctx.name || `Playlist ${ctx.playlistId}`;
}

/** Radio is its own shuffle; a song from the search page is one song on repeat; a leader chooses. */
export const isSelfShuffled = (): boolean => !!player.context && ['radio', 'search', 'listen'].includes(player.context.type);

export function contextPath(ctx: PlayerContext | null | undefined): string | null {
  if (!ctx) return null;
  if (ctx.type === 'library') return '/library';
  if (ctx.type === 'radio') return '/radio';
  if (ctx.type === 'artist') return artistPath(ctx.key);
  if (ctx.type === 'album') return libraryPath(null, { tab: 'albums', album: ctx.key });
  if (ctx.type === 'search') return searchPath(ctx.query);
  if (ctx.type === 'listen') return null;
  return playlistPath(ctx.playlistId);
}

// Empty state, enabled controls and the "artist · from" line.
export function refreshPlayerBar(): void {
  const bar = $('player-bar');
  if (!bar) return;
  const track = player.track;
  bar.classList.toggle('is-empty', !track);
  for (const id of CONTROL_IDS) { const el = $<HTMLButtonElement | HTMLInputElement>(id); if (el) el.disabled = !track; }
  const shuffle = $<HTMLButtonElement>('shuffle-btn');
  if (shuffle && isSelfShuffled()) shuffle.disabled = true;
  // With nothing loaded, Play starts the playlist or Radio on screen if it has songs.
  const play = $<HTMLButtonElement>('play-btn');
  if (play) play.disabled = !track && !state.viewPlay && !(state.playlistId && state.queue.length) && !player.upcoming(1).manual.length;
  const open = $<HTMLButtonElement>('player-open');
  const ctx = player.context;
  const path = player.fromQueue ? null : contextPath(ctx);
  const from = track ? (player.fromQueue ? t('queue.title', 'Queue') : contextLabel(ctx)) : '';
  if (open) {
    const phone = phoneMq.matches;
    open.disabled = !track || (!phone && !path);
    open.title = phone ? t('player.open', 'Open the player') : path && from ? t('player.openContext', 'Open {name}', { name: from }) : '';
    open.setAttribute('aria-label', open.title || t('player.label', 'Player'));
  }
  elements.trackTitle.classList.toggle('is-link', !!path);
  refreshListenStrip();
  refreshBroken();
  refreshResume(!track);
  document.body.classList.toggle('has-mini-player', !!track && document.body.classList.contains('has-player-bar'));
  if (!track) {
    elements.trackTitle.textContent = t('player.nothingPlaying', 'Nothing playing');
    elements.trackTitle.title = '';
    setArtistLine('');
    return;
  }
  const parts = songParts({ title: track.title, artistName: track.artistName || track.artist || null });
  elements.trackTitle.textContent = parts.title;
  elements.trackTitle.title = parts.title;
  // Each artist links to their page; from an artist's page the context is the song's own artist: say it once.
  const following = !!listenState().leader;
  const where = from && from !== parts.artist
    ? `<span class="player-from${following ? ' is-together' : ''}">${parts.artist ? '<span class="player-from-dot"> · </span>' : ''}${path ? `<a href="${escapeHtml(path)}" data-player-context>${escapeHtml(from)}</a>` : escapeHtml(from)}</span>` : '';
  setArtistLine(`<span class="player-artist">${creditHtml(parts.artist)}</span>${where}`);
}

// Nothing playing: the playlist, artist or album played last is one press away.
let resume: (() => { name: string; play: () => void } | null) | null = null;
export function setResume(fn: typeof resume): void { resume = fn; refreshPlayerBar(); }
function refreshResume(empty: boolean): void {
  const btn = $<HTMLButtonElement>('player-resume');
  if (!btn) return;
  const last = empty && resume ? resume() : null;
  btn.hidden = !last;
  if (!last) { btn.textContent = ''; btn.title = ''; return; }
  const text = tf('player.resume', 'Resume {name}', { name: last.name });
  btn.textContent = text;
  btn.title = text;
  btn.onclick = last.play;
}

const phoneMq = window.matchMedia('(width < 768px)');

function setArtistLine(html: string): void {
  const el = elements.trackArtist;
  if (el.dataset.html === html) return;
  el.innerHTML = html;
  el.dataset.html = html;
}

// The strip above the song: following someone, or being listened to. The bar's
// and the full player's.
export function fillListenStrip(strip: HTMLElement, text: HTMLElement, stop: HTMLElement): void {
  const { leader, ending, followers } = listenState();
  if (leader) {
    text.textContent = ending
      ? tf('listen.endingStrip', '{name} went offline · stops after this song', { name: leader.name })
      : tf('listen.withName', 'Listening along with {name}', { name: leader.name });
  } else if (followers.count > 0) text.textContent = followersText(followers);
  stop.hidden = !leader;
  strip.hidden = !leader && !(followers.count > 0);
}

function refreshListenStrip(): void {
  const strip = $('listen-strip');
  if (strip) fillListenStrip(strip, byId('listen-strip-text'), byId('listen-stop'));
}

export function setupPlayerBar(): void {
  const bar = $('player-bar');
  if (!bar) return;
  // Keep page content clear of the player whatever its height. The bar floats: its
  // room is its height plus the gaps under and above it. On phones it is one block
  // with the tab bar (app.css): both heights, the tab bar alone with nothing loaded.
  const tabs = $('app-places');
  const measure = () => {
    let room = tabs ? tabs.offsetHeight : 0;
    if (bar.offsetHeight) {
      const cs = getComputedStyle(bar);
      room += Math.ceil(bar.offsetHeight + (phoneMq.matches ? 0 : (parseFloat(cs.bottom) || 0) + (parseFloat(cs.marginTop) || 0)));
    }
    document.body.style.setProperty('--app-player-height', `${room}px`);
  };
  if (window.ResizeObserver) {
    const observer = new ResizeObserver(measure);
    observer.observe(bar);
    if (tabs) observer.observe(tabs);
  }
  window.addEventListener('resize', measure);
  document.addEventListener('app:viewchange', () => { refreshVisibility(); measure(); });
  refreshVisibility();
  measure();
}

// The mini player: a swipe to the left is next, to the right previous.
function setupMiniSwipe(box: HTMLElement): void {
  let start: { x: number; y: number; id: number } | null = null;
  const row = box.querySelector('.player-zone-left') as HTMLElement;
  box.addEventListener('pointerdown', (e) => {
    start = e.pointerType !== 'mouse' && phoneMq.matches && !(e.target as HTMLElement).closest('button:not(#player-open)') ? { x: e.clientX, y: e.clientY, id: e.pointerId } : null;
  });
  box.addEventListener('pointermove', (e) => {
    if (!start || e.pointerId !== start.id) return;
    const dx = e.clientX - start.x;
    if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(e.clientY - start.y)) row.style.transform = `translateX(${dx * 0.5}px)`;
  });
  const end = (e: PointerEvent): void => {
    if (!start || e.pointerId !== start.id) return;
    const dx = e.clientX - start.x;
    start = null;
    if (!row.style.transform) return;
    row.style.transform = '';
    const swallow = (c: Event): void => { c.stopPropagation(); c.preventDefault(); };
    window.addEventListener('click', swallow, { capture: true, once: true });
    setTimeout(() => window.removeEventListener('click', swallow, { capture: true }), 50);
    if (e.type !== 'pointerup' || Math.abs(dx) < 60) return;
    if (dx < 0) player.next(); else player.previous();
  };
  box.addEventListener('pointerup', end);
  box.addEventListener('pointercancel', end);
}

// Interactive parts (only in the signed-in app, after the player is set up).
export function setupPlayerBarControls(): void {
  const openContext = (): void => {
    const path = player.fromQueue ? null : contextPath(player.context);
    if (!path) return;
    // The playlist page brings the current song into view (queue.ts).
    // A path means a context; only a playlist's has a playlistId (the others give null).
    state.revealPlayingIn = (player.context as { playlistId?: string }).playlistId || null;
    navigateTo(path);
    document.dispatchEvent(new CustomEvent('app:reveal-playing'));
  };
  const box = document.querySelector('#player-bar .player-box') as HTMLElement;
  box.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    // Phones: anywhere but a button opens the full player.
    if (phoneMq.matches) {
      if (!target.closest('button:not(#player-open)') && player.track) { e.preventDefault(); openFullPlayer(); }
      return;
    }
    const context = target.closest('[data-player-context]');
    if (context && (e.metaKey || e.ctrlKey || e.shiftKey || e.altKey)) return;
    if (context || target.closest('#player-open, .track-title.is-link')) { e.preventDefault(); openContext(); }
  }, true);
  setupMiniSwipe(box);
  byId('queue-btn').addEventListener('click', () => {
    if (window.matchMedia(`(min-width: ${DOCK_MIN}px)`).matches) toggleSocialTab('queue');
    else openFullPlayer({ queue: true });
  });
  const progress = byId('mini-progress').firstElementChild as HTMLElement;
  player.on('time', ({ currentTime, duration }) => { progress.style.transform = `scaleX(${duration ? Math.min(1, currentTime / duration) : 0})`; });
  phoneMq.addEventListener('change', () => { refreshPlayerBar(); window.dispatchEvent(new Event('resize')); });
  onArtistIndex(refreshPlayerBar);
  window.addEventListener('languageChanged', refreshPlayerBar);
  player.on('track', refreshPlayerBar);
  player.on('context', refreshPlayerBar);
  player.on('queue', refreshPlayerBar);
  // Songs added to the queue with nothing loaded: Play has something to start.
  player.on('upnext', () => { if (!player.track) refreshPlayerBar(); });
  onListenChange(refreshPlayerBar);
  $('listen-stop')?.addEventListener('click', () => stopListenAlong());
  // Right-click / long-press the current song, or its ⋮ button: the song menu.
  bindSongMenu(box, '.player-zone-left', () => currentSong());
  bindReportIcons($('track-broken'), () => { const song = currentSong(); return song ? reportsFor(song) : []; });
  onReportsChange(refreshBroken);
  refreshPlayerBar();
}
