// What plays next (pure, unit tested in up-next.test.ts; DESIGN.md 5.11, the
// Android app follows the same rules). The player keeps one of these:
//
//   contextOrder   the context's songs in the order they play: the list itself,
//                  or, with shuffle on, the list shuffled once. Shuffle is an
//                  order, not a dice roll, so the queue can show it.
//   contextIndex   the context song that played last (or plays now); -1 before the first
//   manual         songs added by hand ("Play next", "Add to queue"); they play
//                  before the context goes on, and leave the list as they start
//   manualPlaying  the song on air came from `manual`: the context waits at contextIndex
//
// Every function returns a new state; nothing here knows about audio or the DOM.
import { findTrackIndex, nextIndex, previousIndex } from './player-queue.ts';
import type { RepeatMode, TrackKey } from './player-queue.ts';

/** A song added by hand. uid tells two of the same song apart. */
export interface ManualEntry<T> {
  uid: number;
  song: T;
}

export interface UpNext<T> {
  contextOrder: T[];
  contextIndex: number;
  manual: ManualEntry<T>[];
  manualPlaying: boolean;
  shuffled: boolean;
  /** Where in contextOrder this context was started: what lies between it and contextIndex has been heard. */
  from: number;
  /** Songs taken out of what is to come, in this queue only (trackKey): a change of the list does not bring them back. */
  dropped: string[];
}

export type Blocked<T> = ((song: T) => boolean) | null | undefined;
type Random = () => number;

export const emptyUpNext = <T>(): UpNext<T> => ({ contextOrder: [], contextIndex: -1, manual: [], manualPlaying: false, shuffled: false, from: 0, dropped: [] });

// By entry id first: a playlist may hold the same song twice.
const trackKey = (t: TrackKey): string => (t.id != null ? `id:${String(t.id)}` : `url:${String(t.url)}`);

/** Fisher-Yates on a copy. */
export function shuffle<T>(list: readonly T[], random: Random = Math.random): T[] {
  const out = list.slice();
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1));
    [out[i], out[j]] = [out[j], out[i]];
  }
  return out;
}

/**
 * A context starts (or takes a new list) at songs[index]. With shuffle the chosen
 * song comes first and everything else follows in a shuffled order. Hand-added
 * songs stay.
 */
export function startContext<T>(s: UpNext<T>, songs: readonly T[], index: number, shuffled: boolean, random: Random = Math.random): UpNext<T> {
  const valid = index >= 0 && index < songs.length;
  const base = { ...s, manualPlaying: false, shuffled, dropped: [] };
  if (!shuffled) return { ...base, contextOrder: songs.slice(), contextIndex: valid ? index : -1, from: Math.max(0, index) };
  const rest = songs.filter((_, i) => i !== index);
  return { ...base, contextOrder: valid ? [songs[index], ...shuffle(rest, random)] : shuffle(rest, random), contextIndex: valid ? 0 : -1, from: 0 };
}

/**
 * Shuffle on: what has been heard from this context stays behind the current
 * song and everything that is left is shuffled after it, songs the listener
 * started past included (starting at song 300 of 320 must not leave 20 to
 * shuffle). Off: the list's own order again, from the current song.
 */
export function setShuffle<T extends TrackKey>(s: UpNext<T>, songs: readonly T[], on: boolean, random: Random = Math.random): UpNext<T> {
  const current = s.contextOrder[s.contextIndex] as T | undefined;
  const list = s.dropped.length ? songs.filter((t) => !s.dropped.includes(trackKey(t))) : songs.slice();
  if (!on) {
    const at = current ? findTrackIndex(list, current) : -1;
    return { ...s, contextOrder: list, contextIndex: at, from: Math.max(0, at), shuffled: false };
  }
  const behind = current ? s.contextOrder.slice(Math.min(s.from, s.contextIndex), s.contextIndex + 1) : [];
  const heard = new Set(behind.map(trackKey));
  return { ...s, contextOrder: [...behind, ...shuffle(list.filter((t) => !heard.has(trackKey(t))), random)], contextIndex: behind.length - 1, from: 0, shuffled: true };
}

/** What plays after the current song. source 'repeat': the same song again. */
export type Step<T> = { song: T; source: 'context' | 'manual' | 'repeat'; state: UpNext<T> };

export interface StepOptions<T> {
  repeat?: RepeatMode;
  /** The song ended by itself (repeat one only counts then). */
  auto?: boolean;
  current?: T | null;
  blocked?: Blocked<T>;
}

/** Ended or Next: repeat one, then the songs added by hand, then the context. null: nothing left. */
export function next<T extends TrackKey>(s: UpNext<T>, { repeat = 'off', auto = false, current = null, blocked = null }: StepOptions<T> = {}): Step<T> | null {
  if (auto && repeat === 'one' && current && !(blocked && blocked(current))) return { song: current, source: 'repeat', state: s };
  const at = s.manual.findIndex((e) => !blocked || !blocked(e.song));
  // Songs skipped on the way (they failed to play) leave with the one that plays.
  if (at >= 0) return { song: s.manual[at].song, source: 'manual', state: { ...s, manual: s.manual.slice(at + 1), manualPlaying: true } };
  const i = nextIndex({
    length: s.contextOrder.length,
    current: s.contextIndex,
    repeat: repeat === 'one' ? 'one' : repeat,
    auto: auto && !s.manualPlaying,
    blocked: blocked && ((n) => blocked(s.contextOrder[n])),
  });
  if (i < 0) return null;
  return { song: s.contextOrder[i], source: 'context', state: { ...s, contextIndex: i, manualPlaying: false } };
}

/**
 * Previous: the context song before. While a hand-added song plays, that is the
 * context song that played last. Never a hand-added song again. null: restart
 * what plays.
 */
export function previous<T extends TrackKey>(s: UpNext<T>, { repeat = 'off', blocked = null }: Pick<StepOptions<T>, 'repeat' | 'blocked'> = {}): Step<T> | null {
  const open = (i: number): boolean => !blocked || !blocked(s.contextOrder[i]);
  if (s.manualPlaying && s.contextIndex >= 0 && open(s.contextIndex)) {
    return { song: s.contextOrder[s.contextIndex], source: 'context', state: { ...s, manualPlaying: false } };
  }
  const i = previousIndex({ length: s.contextOrder.length, current: s.contextIndex, repeat, blocked: blocked && ((n) => blocked(s.contextOrder[n])) });
  if (i < 0) return null;
  return { song: s.contextOrder[i], source: 'context', state: { ...s, contextIndex: i, manualPlaying: false } };
}

let lastUid = 0;
const entry = <T>(song: T): ManualEntry<T> => ({ uid: ++lastUid, song });

/** Add to queue: last of the songs added by hand. Returns the new entries' uids (for Undo). */
export function add<T>(s: UpNext<T>, songs: readonly T[]): { state: UpNext<T>; uids: number[] } {
  const entries = songs.map(entry);
  return { state: { ...s, manual: [...s.manual, ...entries] }, uids: entries.map((e) => e.uid) };
}

/** Play next: first of them (several keep their own order). */
export function playNext<T>(s: UpNext<T>, songs: readonly T[]): { state: UpNext<T>; uids: number[] } {
  const entries = songs.map(entry);
  return { state: { ...s, manual: [...entries, ...s.manual] }, uids: entries.map((e) => e.uid) };
}

export function move<T>(s: UpNext<T>, from: number, to: number): UpNext<T> {
  if (from === to || !s.manual[from] || to < 0 || to >= s.manual.length) return s;
  const manual = s.manual.slice();
  manual.splice(to, 0, ...manual.splice(from, 1));
  return { ...s, manual };
}

/** The same by song, for a drag: the list may have moved on meanwhile. A target that has played counts as the first place. */
export function moveEntry<T>(s: UpNext<T>, uid: number, targetUid: number): UpNext<T> {
  const placeOf = (id: number): number => s.manual.findIndex((e) => e.uid === id);
  return move(s, placeOf(uid), Math.max(0, placeOf(targetUid)));
}

/** Take hand-added songs out. */
export function remove<T>(s: UpNext<T>, uids: readonly number[]): UpNext<T> {
  const gone = new Set(uids);
  const manual = s.manual.filter((e) => !gone.has(e.uid));
  return manual.length === s.manual.length ? s : { ...s, manual };
}

/** Take a context song out of what is to come (this listener's queue only; the playlist keeps it). */
export function removeUpcoming<T extends TrackKey>(s: UpNext<T>, index: number): UpNext<T> {
  if (index <= s.contextIndex || index >= s.contextOrder.length) return s;
  return { ...s, contextOrder: s.contextOrder.filter((_, i) => i !== index), dropped: [...s.dropped, trackKey(s.contextOrder[index])] };
}

/** A hand-added song was picked in the queue: it plays now and leaves; the others stay. */
export function takeManual<T>(s: UpNext<T>, uid: number): Step<T> | null {
  const e = s.manual.find((m) => m.uid === uid);
  return e ? { song: e.song, source: 'manual', state: { ...s, manual: s.manual.filter((m) => m !== e), manualPlaying: true } } : null;
}

/** A context song was picked in the queue: the context jumps there; the hand-added ones stay. */
export function jumpTo<T>(s: UpNext<T>, index: number): Step<T> | null {
  if (index < 0 || index >= s.contextOrder.length) return null;
  return { song: s.contextOrder[index], source: 'context', state: { ...s, contextIndex: index, manualPlaying: false } };
}

/**
 * The context's list changed (someone edited the playlist, the library changed):
 * fresh is the whole new list. In list order it is taken as it is. Shuffled, the
 * order stays: songs that left go, new ones land at random places after the
 * current song. The current song keeps its place when it left, until the player
 * moves on.
 */
export function reconcile<T extends TrackKey>(s: UpNext<T>, list: readonly T[], random: Random = Math.random): UpNext<T> {
  const fresh = s.dropped.length ? list.filter((t) => !s.dropped.includes(trackKey(t))) : list;
  const current = s.contextOrder[s.contextIndex] as T | undefined;
  const placeOf = (t: T | undefined): number => (t ? findTrackIndex(fresh, t) : -1);
  if (!s.shuffled) {
    let at = placeOf(current);
    // It was removed: go on with what came after it. Stand right before the next
    // song that is still here, so the walk neither starts again nor skips one.
    if (at < 0 && current) {
      const after = s.contextOrder.slice(s.contextIndex + 1).map(placeOf).find((n) => n >= 0);
      at = after === undefined ? fresh.length - 1 : after - 1;
    }
    const from = placeOf(s.contextOrder[s.from]);
    return { ...s, contextOrder: fresh.slice(), contextIndex: at, from: from >= 0 ? Math.min(from, Math.max(0, at)) : Math.max(0, at) };
  }
  const byKey = new Map(fresh.map((t) => [trackKey(t), t]));
  const known = new Set(s.contextOrder.map(trackKey));
  const order: T[] = [];
  let index = -1;
  s.contextOrder.forEach((t, i) => {
    const now = byKey.get(trackKey(t));
    if (!now) return;
    if (i <= s.contextIndex) index = order.length;
    order.push(now);
  });
  for (const t of fresh) {
    if (known.has(trackKey(t))) continue;
    const first = index + 1;
    order.splice(first + Math.floor(random() * (order.length - first + 1)), 0, t);
  }
  return { ...s, contextOrder: order, contextIndex: index, from: 0 };
}

/** The same songs with new details (a title, a file): nothing moves. */
export function mapSongs<T>(s: UpNext<T>, fn: (song: T) => T): UpNext<T> {
  return { ...s, contextOrder: s.contextOrder.map(fn), manual: s.manual.map((e) => ({ ...e, song: fn(e.song) })) };
}

export interface Upcoming<T> {
  manual: ManualEntry<T>[];
  /** The context's next songs in real play order; index is the place in contextOrder. */
  context: { song: T; index: number }[];
  /** How many more there are than `context` holds. */
  more: number;
}

/** What the queue shows after the current song, at most `limit` of the context. */
export function upcoming<T>(s: UpNext<T>, limit = 200): Upcoming<T> {
  const from = s.contextIndex + 1;
  const left = Math.max(0, s.contextOrder.length - from);
  const context = s.contextOrder.slice(from, from + limit).map((song, i) => ({ song, index: from + i }));
  return { manual: s.manual, context, more: left - context.length };
}
