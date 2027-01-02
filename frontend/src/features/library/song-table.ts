// One song row and one table head for every list of songs (DESIGN.md 5.1, 9.5):
// a playlist, Radio, an artist, an album, the library, the queue. The pages keep
// their data and decide what playing a row means; this draws the rows, walks them
// with the keyboard and turns clicks into "play this one".
import { escapeHtml, formatDuration, t } from '../../shared/ui.ts';
import { player } from '../../player/player.ts';
import { coverHtml } from '../../shared/covers.ts';
import type { CoverSource } from '../../shared/covers.ts';
import { creditHtml } from '../artists/artist-credit.ts';
import { songMenuButtonHtml } from './song-reports.ts';
import type { VirtualList } from '../../shared/virtual-list.ts';
import type { Sort, SortKey } from '../../shared/song-sort.ts';

const PLAY_PATH = 'M8 5v14l11-7z';
const PAUSE_PATH = 'M6 19h4V5H6v14zm8-14v14h4V5h-4z';
export const EQ_HTML = '<span class="person-eq queue-item-eq" aria-hidden="true"><i></i><i></i><i></i></span>';

/** A row's # cell: the number, which becomes play / pause on hover and focus; the equaliser on the song sounding. */
export function playCellHtml(position: number | string, isPlaying: boolean): string {
  const sounding = isPlaying && player.isPlaying;
  return (sounding ? EQ_HTML : `<span class="queue-item-pos">${position}</span>`)
    + `<svg class="queue-item-glyph" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="${sounding ? PAUSE_PATH : PLAY_PATH}"/></svg>`;
}

export function playCellLabel(title: string, sounding: boolean): string {
  return sounding ? t('queue.pauseNamed', `Pause ${title}`, { title }) : t('queue.playNamed', `Play ${title}`, { title });
}

export interface SongRowView {
  /** The row's place in the page's own list (data-index), whatever is shown. */
  index: number;
  /** What the # cell says. */
  number: number;
  title: string;
  /** The title with the artist, where the list has it that way (tooltips, labels). */
  fullTitle?: string;
  artist?: string | null;
  cover: CoverSource;
  /** Seconds. */
  duration?: number | null;
  playing: boolean;
  unplayable?: boolean;
  /** Extra columns; a table shows the ones its class has room for. */
  album?: string | null;
  addedBy?: string;
  addedOn?: string;
  addedTitle?: string;
  /** Trusted markup: a report icon after the title, badges on line two, a row of its own under it, avatars. */
  titleExtra?: string;
  badges?: string;
  below?: string;
  coverExtra?: string;
  aside?: string;
  /** In edit mode: the handle in the # cell, the remove button at the end. */
  handle?: string;
  actions?: string;
  /** More attributes on the row, already escaped. */
  attrs?: string;
  cls?: string;
}

const hidden = (key: string, fallback: string): string => `<span class="visually-hidden">${escapeHtml(t(key, fallback))}: </span>`;

export function songRowHtml(s: SongRowView): string {
  const full = s.fullTitle || s.title;
  const title = escapeHtml(s.title);
  const duration = s.duration ? formatDuration(s.duration) : '';
  const label = escapeHtml(playCellLabel(full, s.playing && player.isPlaying));
  const num = s.handle
    || `<button class="btn-text theme-secondary btn-icon btn-sm queue-item-play" type="button" data-position="${s.number}" data-title="${escapeHtml(full)}" aria-label="${label}" title="${label}">${playCellHtml(s.number, s.playing)}</button>`;
  const credit = s.artist ? `<span class="queue-item-artist">${creditHtml(s.artist)}</span>` : '';
  const by = escapeHtml(s.addedBy || '');
  const album = escapeHtml(s.album || '');
  return `<li class="queue-item${s.playing ? ' playing' : ''}${s.unplayable ? ' is-unplayable' : ''}${s.cls ? ` ${s.cls}` : ''}" data-index="${s.index}" tabindex="0"${s.playing ? ' aria-current="true"' : ''}${s.attrs ? ` ${s.attrs}` : ''}>`
    + `<div class="queue-item-num${s.handle ? ' is-editing' : ''}">${num}</div>`
    + `<div class="queue-item-main">${coverHtml(s.cover, 'queue-item-thumb', s.coverExtra)}`
    + `<div class="queue-item-info"><div class="queue-item-line"><div class="queue-item-title" title="${escapeHtml(full)}">${title}</div>${s.titleExtra || ''}</div>`
    + `<div class="queue-item-meta">${credit}${duration ? `<span class="queue-item-compact queue-item-duration">${duration}</span>` : ''}${s.badges || ''}</div>${s.below || ''}</div>${s.aside || ''}</div>`
    + `<div class="queue-col-album queue-cell" title="${album}">${album ? hidden('queue.colAlbum', 'Album') + album : ''}</div>`
    + `<div class="queue-col-by queue-cell" title="${by}">${by ? hidden('queue.colAddedBy', 'Added by') + by : ''}</div>`
    + `<div class="queue-col-date queue-cell" title="${escapeHtml(s.addedTitle || '')}">${s.addedOn ? hidden('queue.colAdded', 'Date added') + escapeHtml(s.addedOn) : ''}</div>`
    + `<div class="queue-col-dur queue-cell">${duration}</div>`
    + `<div class="queue-item-actions">${s.actions ?? songMenuButtonHtml(full)}</div></li>`;
}

/** A row that is not loaded yet, or a page still loading. */
export function skeletonRowHtml(seed = 0): string {
  const wide = 30 + ((seed * 37) % 35);
  return `<li class="queue-item is-loading" aria-hidden="true"><div class="queue-item-num"></div>`
    + `<div class="queue-item-main"><span class="skeleton-box queue-item-thumb"></span><div class="queue-item-info"><span class="skeleton-bar mb-2" style="width:${wide}%"></span><span class="skeleton-bar" style="width:${Math.round(wide * 0.6)}%"></span></div></div></li>`;
}

export const skeletonListHtml = (rows = 8): string => Array.from({ length: rows }, (_, i) => skeletonRowHtml(i).replace('class="queue-item', 'class="skeleton queue-item')).join('');

/** Nothing in the list: one sentence and, maybe, one action. */
export function emptyRowHtml(text: string, action = '', hint = ''): string {
  return `<li class="app-empty queue-empty"><p class="mb-0 text-break">${escapeHtml(text)}</p>${hint ? `<p class="fs-sm mt-1 mb-0 hint">${escapeHtml(hint)}</p>` : ''}${action ? `<div class="mt-4">${action}</div>` : ''}</li>`;
}

// ------------------------------------------------------------------- the head

export type SongColumn = 'num' | 'title' | 'album' | 'by' | 'date' | 'dur' | 'menu';
const COLUMN_KEY: Partial<Record<SongColumn, SortKey>> = { title: 'title', by: 'addedBy', date: 'addedAt', dur: 'duration' };

function columnLabel(col: SongColumn): string {
  if (col === 'title') return t('queue.colTitle', 'Title');
  if (col === 'album') return t('queue.colAlbum', 'Album');
  if (col === 'by') return t('queue.colAddedBy', 'Added by');
  if (col === 'date') return t('queue.colAdded', 'Date added');
  if (col === 'dur') return t('queue.colDuration', 'Time');
  return '';
}

/**
 * The label row. sort given: its columns are buttons (data-sort) and the sorted
 * one says so (aria-sort and an arrow); keys: which of them can be sorted here.
 */
export function songHeadHtml(columns: readonly SongColumn[], sort: Sort | null = null, keys: readonly SortKey[] = ['title', 'addedBy', 'addedAt', 'duration']): string {
  const cells = columns.map((col) => {
    if (col === 'num') return '<span role="columnheader" class="queue-head-num">#</span>';
    if (col === 'menu') return '<span aria-hidden="true"></span>';
    const label = escapeHtml(columnLabel(col));
    const key = COLUMN_KEY[col];
    const cls = ` queue-col-${col}`;
    if (!sort || !key || !keys.includes(key)) return `<span role="columnheader" class="queue-head-cell${cls}">${label}</span>`;
    const on = sort.key === key || (col === 'title' && sort.key === 'artist');
    const aria = on ? ` aria-sort="${sort.dir === 'asc' ? 'ascending' : 'descending'}"` : '';
    const shown = col === 'title' && sort.key === 'artist' ? escapeHtml(t('sort.artist', 'Artist')) : label;
    return `<span role="columnheader" class="queue-head-cell${cls}${on ? ' is-sorted' : ''}"${aria}><button type="button" class="queue-head-sort" data-sort="${key}">${shown}${on ? `<span aria-hidden="true">${sort.dir === 'asc' ? '↑' : '↓'}</span>` : ''}</button></span>`;
  });
  return `<div role="row" class="queue-head-row">${cells.join('')}</div>`;
}

// ------------------------------------------------------------------- behaviour

export const rowIndexOf = (row: HTMLElement): number => parseInt(row.dataset.index as string, 10);

export interface SongTableOptions {
  list: HTMLElement;
  view: () => VirtualList;
  /** A row was chosen (click, tap, Enter): play it; the song already on air is only resumed. */
  play: (index: number) => void;
  /** ↑ on the first row: where focus goes (the search field), if anywhere. */
  before?: () => HTMLElement | null;
  /** Rows do nothing now (edit mode). */
  inert?: () => boolean;
}

/** Clicks and keys on a windowed song list. Buttons and links in a row keep their own clicks. */
export function bindSongTable({ list, view, play, before, inert = () => false }: SongTableOptions): void {
  const rowOf = (e: Event): HTMLElement | null => (e.target as HTMLElement).closest<HTMLElement>('.queue-item[data-index]');
  list.addEventListener('click', (e) => {
    const row = rowOf(e);
    if (!row) return;
    const target = e.target as HTMLElement;
    if (target.closest('.queue-item-play')) {
      if (row.classList.contains('playing') && player.isPlaying) player.pause();
      else play(rowIndexOf(row));
      return;
    }
    if (target.closest('button, a[href], input, select, textarea') || inert()) return;
    play(rowIndexOf(row));
  });
  list.addEventListener('keydown', (e) => {
    const row = rowOf(e);
    if (!row || e.target !== row || e.altKey || e.ctrlKey || e.metaKey) return;
    if (walkRows(view(), row, e, before)) { e.preventDefault(); return; }
    if ((e.key === 'Enter' || e.key === ' ') && !inert()) { e.preventDefault(); play(rowIndexOf(row)); }
  });
}

/** ↑ ↓ Page keys Home End over every row, rendered or not. True when it moved. */
export function walkRows(v: VirtualList, row: HTMLElement, e: KeyboardEvent, before?: () => HTMLElement | null): boolean {
  const pos = v.positionOf(row);
  const steps: Record<string, number> = { ArrowDown: 1, ArrowUp: -1, PageDown: v.pageSize, PageUp: -v.pageSize };
  let to: number;
  if (e.key in steps) to = pos + steps[e.key];
  else if (e.key === 'Home') to = 0;
  else if (e.key === 'End') to = v.count - 1;
  else return false;
  const up = to < 0 && e.key === 'ArrowUp' && before ? before() : null;
  if (up) { up.focus(); return true; }
  v.scrollToIndex(Math.max(0, Math.min(v.count - 1, to)))?.focus({ preventScroll: true });
  return true;
}

/**
 * The song on air changed, or play / pause: paint the two rows and the # cell in
 * place. A re-render would close an open menu.
 */
export function paintPlaying(v: VirtualList, isCurrent: (index: number) => boolean): void {
  for (const row of v.rendered().values()) {
    const btn = row.querySelector<HTMLElement>('.queue-item-play');
    if (!btn) continue;
    const playing = isCurrent(rowIndexOf(row));
    if (!playing && !row.classList.contains('playing')) continue;
    row.classList.toggle('playing', playing);
    if (playing) row.setAttribute('aria-current', 'true'); else row.removeAttribute('aria-current');
    const label = playCellLabel(btn.dataset.title as string, playing && player.isPlaying);
    btn.innerHTML = playCellHtml(btn.dataset.position as string, playing);
    btn.setAttribute('aria-label', label);
    btn.title = label;
  }
}
