// The queue (DESIGN.md 5.11): Now playing, Next in queue (songs added by hand,
// with Clear and drag handles) and Next from <where> in the order that plays.
// One view for two places: the right panel's Queue tab and the sheet over the
// full player. What it shows is player.upcoming(); the rules are up-next.ts.
import { escapeHtml, showToast, t } from '../shared/ui.ts';
import { player } from './player.ts';
import { contextLabel } from './player-bar.ts';
import { listenState, onListenChange } from '../features/social/listen-along.ts';
import { bindSongMenu, onReportsChange, reportIconHtml, reportsFor, songMenuButtonHtml } from '../features/library/song-reports.ts';
import { bindSongTable, emptyRowHtml, rowIndexOf, songRowHtml } from '../features/library/song-table.ts';
import { songParts } from '../features/queue/queue-format.ts';
import { bindDragReorder, isDragging } from '../features/queue/queue-edit.ts';
import { onArtistIndex } from '../features/artists/artist-credit.ts';
import { isUnplayable, onFailuresChange, unplayableBadgeHtml } from './playback-failures.ts';
import { createVirtualList } from '../shared/virtual-list.ts';
import { contextRepeat } from './player-queue.ts';
import { state } from '../shared/state.ts';
import type { ManualEntry } from './up-next.ts';
import type { Track } from '../shared/types.ts';

const SHOWN_MAX = 200;
const DRAG_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 15h18v-2H3v2zm0 4h18v-2H3v2zm0-8h18V9H3v2zm0-6v2h18V5H3z"/></svg>';
const REMOVE_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>';
const tf = (key: string, fallback: string, vars: Record<string, string>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? vars[k] : m));
const numberText = (n: number): string => n.toLocaleString((window.i18n && window.i18n.getLanguage && window.i18n.getLanguage()) || undefined);

/** A song's own title and artist, whether it came from a playlist ("Title - Artist") or the library. */
export function trackParts(track: Track): { title: string; artist: string } {
  const parts = songParts({ title: track.title, artistName: track.artistName || track.artist || null });
  return { title: parts.title, artist: parts.artist };
}

/** "Added to queue" / "Plays next", with Undo. */
export function queueSongs(songs: readonly Track[], where: 'next' | 'last'): void {
  const undo = where === 'next' ? player.addNext(songs) : player.addLast(songs);
  if (!undo) return;
  const n = songs.length;
  const text = where === 'next'
    ? (n === 1 ? t('queue.playsNext', 'Plays next') : tf('queue.playNextMany', '{count} songs play next', { count: numberText(n) }))
    : (n === 1 ? t('queue.addedToQueue', 'Added to queue') : tf('queue.addedToQueueMany', '{count} songs added to queue', { count: numberText(n) }));
  showToast(text, 'success', { action: { label: t('queue.undo', 'Undo'), onClick: undo } });
}

interface RowOptions {
  index: number;
  key: string;
  current?: boolean;
  manual?: boolean;
}

function rowHtml(track: Track, { index, key, current = false, manual = false }: RowOptions): string {
  const { title, artist } = trackParts(track);
  const removeLabel = escapeHtml(tf('queue.removeFromQueueNamed', 'Remove {title} from the queue', { title }));
  const remove = current ? '' : `<button class="btn-text theme-secondary btn-icon btn-sm queue-row-remove" type="button" aria-label="${removeLabel}" title="${escapeHtml(t('queue.remove', 'Remove from queue'))}">${REMOVE_ICON}</button>`;
  const moveLabel = escapeHtml(tf('queue.moveNamed', 'Move {title} (drag, or press up / down)', { title }));
  return songRowHtml({
    index,
    number: index + 1,
    title,
    fullTitle: title,
    artist,
    cover: track,
    duration: track.duration,
    playing: current,
    unplayable: isUnplayable(track),
    titleExtra: reportIconHtml(reportsFor({ songId: track.libraryId, url: track.url })),
    badges: unplayableBadgeHtml(track),
    handle: manual ? `<button class="btn-text theme-secondary btn-icon btn-sm queue-item-handle" type="button" aria-label="${moveLabel}" title="${escapeHtml(t('queue.moveHint', 'Drag to reorder (or focus and press ↑ / ↓)'))}">${DRAG_ICON}</button>` : undefined,
    actions: `${remove}${songMenuButtonHtml(title)}`,
    attrs: `data-key="${escapeHtml(key)}"`,
  });
}

export interface QueueView {
  refresh(): void;
}

/** scroller: an empty element that scrolls. isVisible: nothing is drawn while it is not on screen. */
export function createQueueView(scroller: HTMLElement, isVisible: () => boolean): QueueView {
  scroller.innerHTML = `<h2 class="people-heading" data-q="now-title"></h2><ul class="queue-list" role="list" data-q="now"></ul>
    <div data-q="manual-section"><div class="queue-section-head"><h2 class="people-heading" data-q="manual-title"></h2><button type="button" class="btn-text theme-secondary btn-sm" data-q="clear"></button></div><ul class="queue-list is-queue-manual" role="list" data-q="manual"></ul></div>
    <div data-q="context-section"><h2 class="people-heading text-truncate" data-q="context-title"></h2><ul class="queue-list" role="list" data-q="context"></ul></div>
    <p class="fs-sm fg-3 queue-note" data-q="note"></p>`;
  const $ = (name: string): HTMLElement => scroller.querySelector(`[data-q="${name}"]`) as HTMLElement;
  const now = $('now');
  const manualList = $('manual');
  const contextList = $('context');
  const overscan = 8;
  const manualView = createVirtualList({ list: manualList, scroller, overscan, onRender: () => applyShift() });
  const contextView = createVirtualList({ list: contextList, scroller, overscan });
  let manual: ManualEntry<Track>[] = [];
  let context: { song: Track; index: number }[] = [];
  let stale = true;
  let waiting = false;

  const applyShift = bindDragReorder(manualList, {
    view: manualView,
    rowSelector: '.queue-item[data-index]',
    handleSelector: '.queue-item-handle',
    scroller,
    // By song: one may have ended and left the list during the drag.
    onDrop: (from, to) => player.moveManualEntry(manual[from].uid, manual[to].uid),
    onEnd: () => { if (waiting) { waiting = false; refresh(); } },
  });

  function refresh(): void {
    if (!isVisible()) { stale = true; return; }
    if (isDragging()) { waiting = true; return; }
    stale = false;
    const { leader } = listenState();
    const track = player.track;
    const up = leader ? { manual: [], context: [], more: 0 } : player.upcoming(SHOWN_MAX);
    manual = up.manual;
    context = up.context;

    // The control with focus, to find again: rows are drawn anew.
    const active = scroller.contains(document.activeElement) ? document.activeElement as HTMLElement : null;
    const focusKey = active?.closest<HTMLElement>('[data-key]')?.dataset.key;
    const focusPart = active && ['queue-item-handle', 'queue-row-remove', 'song-menu-btn'].find((c) => active.classList.contains(c));

    $('now-title').textContent = track ? t('queue.nowPlaying', 'Now playing') : '';
    now.innerHTML = track ? rowHtml(track, { index: 0, key: 'now', current: true }) : '';
    $('manual-section').hidden = !manual.length;
    $('manual-title').textContent = t('queue.nextInQueue', 'Next in queue');
    $('clear').textContent = t('queue.clear', 'Clear');
    if (manual.length) {
      manualView.setSource({
        count: manual.length,
        keyOf: (pos) => manual[pos].uid,
        indexOfKey: (key) => manual.findIndex((m) => m.uid === key),
        renderRow: (pos) => rowHtml(manual[pos].song, { index: pos, key: `m${manual[pos].uid}`, manual: true }),
      }, { anchor: false });
    } else manualView.clear();
    $('context-section').hidden = !context.length;
    const from = contextLabel(player.context);
    $('context-title').textContent = from ? tf('queue.nextFrom', 'Next from {name}', { name: from }) : t('queue.next', 'Next');
    if (context.length) {
      contextView.setSource({
        count: context.length,
        keyOf: (pos) => context[pos].index,
        indexOfKey: (key) => context.findIndex((c) => c.index === key),
        renderRow: (pos) => rowHtml(context[pos].song, { index: pos, key: `c${context[pos].index}` }),
      }, { anchor: false });
    } else contextView.clear();
    const radio = player.context && player.context.type === 'radio';
    let note = '';
    if (leader) note = tf('queue.leaderChooses', '{name} chooses what plays.', { name: leader.name });
    else if (up.more) note = tf('queue.andMore', 'and {count} more', { count: numberText(up.more) });
    else if (radio) note = t('queue.newShuffle', 'A new shuffle follows');
    else if (!context.length && player.queue.length && contextRepeat(state.repeatMode, player.context) === 'all') note = t('queue.startsAgain', 'Then it starts again from the top');
    else if (!manual.length && !context.length) note = t('queue.nothing', 'Nothing queued. Use “Add to queue” on any song.');
    $('note').textContent = note;
    $('note').hidden = !note;

    if (focusKey && !scroller.contains(document.activeElement)) {
      const row = scroller.querySelector<HTMLElement>(`[data-key="${CSS.escape(focusKey)}"]`);
      ((focusPart && row?.querySelector<HTMLElement>(`.${focusPart}`)) || row)?.focus({ preventScroll: true });
    }
  }

  const trackOf = (row: HTMLElement): Track | null => {
    const list = row.parentElement;
    const i = rowIndexOf(row);
    return list === now ? player.track : list === manualList ? manual[i]?.song || null : context[i]?.song || null;
  };
  function removeRow(row: HTMLElement): void {
    const i = rowIndexOf(row);
    const list = row.parentElement as HTMLElement;
    const view = list === manualList ? manualView : contextView;
    if (list === manualList && manual[i]) player.removeManual([manual[i].uid]);
    else if (list === contextList && context[i]) player.removeUpcoming(context[i].index);
    else return;
    // On to the row that took its place.
    if (view.count) view.scrollToIndex(Math.min(i, view.count - 1))?.focus({ preventScroll: true });
  }

  now.addEventListener('click', (e) => {
    if (!(e.target as HTMLElement).closest('button, a[href]') && player.track && !player.isPlaying) player.play();
  });
  bindSongTable({ list: manualList, view: () => manualView, play: (i) => { if (manual[i]) player.playManual(manual[i].uid); } });
  bindSongTable({ list: contextList, view: () => contextView, play: (i) => { if (context[i]) player.playUpcoming(context[i].index); } });
  scroller.addEventListener('click', (e) => {
    const target = e.target as HTMLElement;
    if (target.closest('[data-q="clear"]')) {
      const kept = manual.map((m) => m.song);
      player.clearManual();
      showToast(t('queue.cleared', 'Queue cleared'), 'info', { action: { label: t('queue.undo', 'Undo'), onClick: () => player.addLast(kept) } });
      return;
    }
    const remove = target.closest('.queue-row-remove');
    const row = target.closest<HTMLElement>('.queue-item[data-index]');
    if (remove && row) removeRow(row);
  });
  scroller.addEventListener('keydown', (e) => {
    const row = (e.target as HTMLElement).closest<HTMLElement>('.queue-item[data-index]');
    if (!row) return;
    const onHandle = (e.target as HTMLElement).classList.contains('queue-item-handle');
    if (onHandle && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) {
      e.preventDefault();
      const i = rowIndexOf(row);
      player.moveManual(i, i + (e.key === 'ArrowUp' ? -1 : 1));
    } else if ((e.key === 'Delete' || e.key === 'Backspace') && (onHandle || e.target === row)) { e.preventDefault(); removeRow(row); }
  });
  for (const list of [now, manualList, contextList]) {
    bindSongMenu(list, '.queue-item[data-index]', (row) => {
      const track = trackOf(row);
      if (!track) return null;
      const { title, artist } = trackParts(track);
      return { songId: track.libraryId || null, url: track.url, title, artist, youtubeId: track.youtubeId, track, onRemoveFromQueue: list === now ? undefined : () => removeRow(row) };
    });
  }

  // Several of these arrive together when a song starts: draw once.
  let queued = false;
  const soon = (): void => {
    if (queued) return;
    queued = true;
    queueMicrotask(() => { queued = false; refresh(); });
  };
  for (const event of ['upnext', 'track', 'state', 'context'] as const) player.on(event, soon);
  onListenChange(soon);
  onFailuresChange(soon);
  onReportsChange(soon);
  onArtistIndex(soon);
  window.addEventListener('languageChanged', soon);
  return { refresh: () => { if (stale || isVisible()) refresh(); } };
}

/** The number on the rail's Queue button: the songs added by hand that are still to come. */
export function setupQueueCount(): void {
  const sync = (): void => {
    const n = listenState().leader ? 0 : player.upcoming(0).manual.length;
    for (const el of document.querySelectorAll<HTMLElement>('[data-queue-count]')) { el.textContent = n > 99 ? '99+' : String(n); el.hidden = !n; }
  };
  player.on('upnext', sync);
  onListenChange(sync);
  sync();
}
