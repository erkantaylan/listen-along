// The queue's rules (DESIGN.md 5.11). The Android app's QueueRules has the same cases.
import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import * as q from './up-next.ts';
import type { UpNext } from './up-next.ts';

interface S { id: string; url: string }
const song = (id: string): S => ({ id, url: `u${id}` });
const list = (ids: string): S[] => [...ids].map(song);
const ids = (songs: readonly S[]): string => songs.map((s) => s.id).join('');
const start = (order: string, at = 0, shuffled = false, random: () => number = () => 0): UpNext<S> => q.startContext(q.emptyUpNext<S>(), list(order), at, shuffled, random);
const step = (s: { state: UpNext<S>; song: S } | null): { state: UpNext<S>; song: S } => { assert.ok(s); return s; };
const manual = (s: UpNext<S>): string => s.manual.map((e) => e.song.id).join('');
/** Play on to the end: what is heard. */
const walk = (s: UpNext<S>, opts: q.StepOptions<S> = {}, max = 20): string => {
  let out = '';
  for (let i = 0; i < max; i++) { const n = q.next(s, { ...opts, auto: true }); if (!n) break; out += n.song.id; s = n.state; }
  return out;
};

describe('up-next: adding by hand', () => {
  it('a drag moves the songs it was over, whatever the list did meanwhile', () => {
    let s = q.add(start('abc'), list('vwxyz')).state;
    const uid = Object.fromEntries(s.manual.map((e) => [e.song.id, e.uid]));
    assert.equal(manual(q.moveEntry(s, uid.x, uid.z)), 'vwyzx');
    s = step(q.next(s)).state; // v plays during the drag
    assert.equal(manual(q.moveEntry(s, uid.x, uid.z)), 'wyzx');
    assert.equal(manual(q.moveEntry(s, uid.x, uid.v)), 'xwyz'); // its target has gone: the first place
    assert.equal(q.moveEntry(s, uid.v, uid.z), s); // it has gone itself
  });

  it('Play next goes first, Add to queue last; the same song may be there twice', () => {
    let s = start('abc');
    s = q.add(s, [song('x')]).state;
    s = q.add(s, [song('x')]).state;
    s = q.playNext(s, [song('y')]).state;
    assert.equal(manual(s), 'yxx');
    assert.notEqual(s.manual[1].uid, s.manual[2].uid);
    assert.equal(walk(s), 'yxxbc');
  });
  it('a hand-added song plays once and the context goes on after the context song that played last', () => {
    const s = q.add(start('abc', 1), [song('x')]).state;
    const x = step(q.next(s));
    assert.equal(x.song.id, 'x');
    assert.equal(manual(x.state), '');
    assert.ok(x.state.manualPlaying);
    const c = step(q.next(x.state));
    assert.equal(c.song.id, 'c');
    assert.ok(!c.state.manualPlaying);
  });
  it('a whole playlist keeps its order, and Undo takes exactly those out', () => {
    const a = q.add(start('abc'), [song('x')]).state;
    const b = q.playNext(a, list('123'));
    assert.equal(manual(b.state), '123x');
    assert.equal(manual(q.remove(b.state, b.uids)), 'x');
  });
  it('moves and refuses nonsense', () => {
    const s = q.add(start('a'), list('123')).state;
    assert.equal(manual(q.move(s, 0, 2)), '231');
    assert.equal(manual(q.move(s, 2, 0)), '312');
    assert.equal(q.move(s, 0, 3), s);
    assert.equal(q.move(s, 5, 0), s);
  });
  it('starting another context keeps them', () => {
    const s = q.startContext(q.add(start('abc'), [song('x')]).state, list('de'), 0, false);
    assert.equal(walk(s), 'xe');
  });
  it('they play with no context at all', () => {
    const s = q.add(q.emptyUpNext<S>(), list('xy')).state;
    assert.equal(walk(s), 'xy');
  });
});

describe('up-next: repeat', () => {
  it('repeat one repeats at the end of a song; Next still goes to the hand-added one', () => {
    const s = q.add(start('abc'), [song('x')]).state;
    const again = step(q.next(s, { repeat: 'one', auto: true, current: song('a') }));
    assert.equal(again.song.id, 'a');
    assert.equal(again.state, s);
    assert.equal(step(q.next(s, { repeat: 'one', current: song('a') })).song.id, 'x');
  });
  it('repeat one never repeats a context song that is not the one playing', () => {
    const x = step(q.next(q.add(start('abc'), [song('x')]).state));
    assert.equal(step(q.next(x.state, { repeat: 'one' })).song.id, 'b');
    assert.equal(step(q.next(x.state, { repeat: 'one', auto: true, current: song('x') })).song.id, 'x');
    assert.equal(step(q.next(x.state, { repeat: 'one', auto: true, current: song('x'), blocked: (t) => t.id === 'x' })).song.id, 'b');
  });
  it('repeat all covers the context only', () => {
    const s = q.add(start('ab'), [song('x')]).state;
    assert.equal(walk(s, { repeat: 'all' }, 6), 'xbabab');
  });
});

describe('up-next: shuffle is an order', () => {
  it('the chosen song first, then every other song once', () => {
    const s = start('abcdef', 2, true, Math.random);
    assert.equal(s.contextOrder[0].id, 'c');
    assert.equal([...ids(s.contextOrder)].sort().join(''), 'abcdef');
    assert.equal(walk(s), ids(s.contextOrder).slice(1));
  });
  it('on: what was heard stays behind, everything else comes after, started past or not', () => {
    let s = start('abcdef', 2);
    s = step(q.next(s)).state; // heard c, on d
    s = q.setShuffle(s, list('abcdef'), true, Math.random);
    assert.equal(ids(s.contextOrder).slice(0, 2), 'cd');
    assert.equal(s.contextIndex, 1);
    assert.equal([...walk(s)].sort().join(''), 'abef');
  });
  it('off: on from the current song in list order', () => {
    const s = start('abcdef', 2, true, () => 0.5);
    const off = q.setShuffle(s, list('abcdef'), false);
    assert.equal(off.contextIndex, 2);
    assert.equal(walk(off), 'def');
  });
  it('shows the order it plays', () => {
    const s = start('abcdef', 0, true, Math.random);
    assert.equal(q.upcoming(s).context.map((c) => c.song.id).join(''), walk(s));
  });
});

describe('up-next: previous', () => {
  it('the context song before; never a hand-added song again', () => {
    const x = step(q.next(q.add(start('abc', 1), [song('x')]).state));
    const back = step(q.previous(x.state));
    assert.equal(back.song.id, 'b');
    assert.equal(manual(back.state), '');
    assert.equal(step(q.previous(back.state)).song.id, 'a');
    assert.equal(q.previous(start('abc')), null);
    assert.equal(step(q.previous(start('abc'), { repeat: 'all' })).song.id, 'c');
  });
});

describe('up-next: songs that cannot play are passed', () => {
  const blocked = (t: S) => 'xb'.includes(t.id);
  it('in the hand-added list and in the context', () => {
    const s = q.add(start('abc'), list('xy')).state;
    const y = step(q.next(s, { blocked }));
    assert.equal(y.song.id, 'y');
    assert.equal(manual(y.state), '');
    assert.equal(step(q.next(y.state, { blocked })).song.id, 'c');
    assert.equal(step(q.next(q.add(start('abc'), list('x')).state, { blocked })).song.id, 'c');
    assert.equal(q.next(start('ab'), { blocked }), null);
  });
});

describe('up-next: picking in the queue', () => {
  it('a context song jumps there and the hand-added ones stay', () => {
    const s = q.add(start('abcd'), [song('x')]).state;
    const d = step(q.jumpTo(s, 3));
    assert.equal(d.song.id, 'd');
    assert.equal(manual(d.state), 'x');
  });
  it('a hand-added one plays now, the others stay', () => {
    const s = q.add(start('ab'), list('xyz')).state;
    const y = step(q.takeManual(s, s.manual[1].uid));
    assert.equal(y.song.id, 'y');
    assert.equal(manual(y.state), 'xz');
    assert.equal(q.takeManual(s, -1), null);
  });
  it('a context song taken out stays out when the list changes or is shuffled', () => {
    let s = q.removeUpcoming(start('abcd'), 2);
    assert.equal(walk(s), 'bd');
    s = q.reconcile(s, list('abcde'));
    assert.equal(walk(s), 'bde');
    assert.equal([...walk(q.setShuffle(s, list('abcde'), true))].sort().join(''), 'bde');
    assert.equal(q.removeUpcoming(s, 0), s, 'not the one playing');
  });
});

describe('up-next: the list changes while it plays', () => {
  it('in list order: takes the new list, from the same song', () => {
    const s = q.reconcile(start('abcd', 1), list('xadbc'));
    assert.equal(s.contextIndex, 3);
    assert.equal(walk(s), 'c');
  });
  it('the current song was removed: on with what came after it', () => {
    assert.equal(walk(q.reconcile(start('abcd', 1), list('acd'))), 'cd');
    assert.equal(walk(q.reconcile(start('abcd', 3), list('abc'))), '');
    assert.equal(walk(q.reconcile(start('abcd', 1), list('da'))), 'da');
    assert.equal(walk(q.reconcile(start('a'), [])), '');
  });
  it('shuffled: nothing known moves, a song that left goes, a new one is still to come', () => {
    let s = start('abcdef', 0, true, Math.random);
    s = step(q.next(s)).state;
    const before = ids(s.contextOrder);
    const gone = before[3];
    const after = q.reconcile(s, list('abcdefg'.replace(gone, '')));
    assert.equal(ids(after.contextOrder).replace('g', ''), before.replace(gone, ''));
    assert.ok(ids(after.contextOrder).indexOf('g') > after.contextIndex);
    assert.equal(after.contextOrder[after.contextIndex].id, before[1]);
  });
  it('new details touch every copy of a song', () => {
    const s = q.mapSongs(q.add(start('ab'), [song('a')]).state, (t) => (t.id === 'a' ? { ...t, url: 'new' } : t));
    assert.equal(s.contextOrder[0].url, 'new');
    assert.equal(s.manual[0].song.url, 'new');
  });
});

describe('up-next: what the queue shows', () => {
  it('the hand-added songs and the next of the context, with how many more', () => {
    const s = q.add(start('abcdef', 1), [song('x')]).state;
    const up = q.upcoming(s, 3);
    assert.equal(up.manual.length, 1);
    assert.deepEqual(up.context.map((c) => [c.song.id, c.index]), [['c', 2], ['d', 3], ['e', 4]]);
    assert.equal(up.more, 1);
    assert.equal(q.upcoming(q.emptyUpNext<S>()).more, 0);
  });
});
