import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { CUSTOM, SORT_STORE_MAX, chooseSort, cycleSort, matchesWords, playlistSort, readSorts, sortBy, withSort, wordsOf } from './song-sort.ts';
import type { Sort, SortKey } from './song-sort.ts';
import { foldText } from '../features/playlists/playlist-filter.ts';

interface S { t: string; n?: number }
const val = (s: S, key: SortKey) => (key === 'duration' ? s.n : s.t);
const titles = (list: S[], sort: Sort) => sortBy(list, sort, val).map((s) => s.t);

describe('sorting songs', () => {
  it('sorts in the Turkish alphabet, numbers as numbers', () => {
    const list = ['Zaman', 'Çiçek', 'Cam', 'ırmak', 'İstanbul', 'Şarkı', 'Su', 'Song 10', 'Song 9'].map((t) => ({ t }));
    assert.deepEqual(titles(list, { key: 'title', dir: 'asc' }), ['Cam', 'Çiçek', 'ırmak', 'İstanbul', 'Song 9', 'Song 10', 'Su', 'Şarkı', 'Zaman']);
    assert.equal(titles(list, { key: 'title', dir: 'desc' })[0], 'Zaman');
  });
  it('is stable in both directions, keeps the input, and puts missing values last', () => {
    const list: S[] = [{ t: 'a', n: 5 }, { t: 'b' }, { t: 'c', n: 5 }, { t: 'd', n: 1 }, { t: 'e', n: 0 }];
    assert.deepEqual(titles(list, { key: 'duration', dir: 'asc' }), ['d', 'a', 'c', 'b', 'e']);
    assert.deepEqual(titles(list, { key: 'duration', dir: 'desc' }), ['a', 'c', 'd', 'b', 'e']);
    assert.deepEqual(titles(list, CUSTOM), ['a', 'b', 'c', 'd', 'e']);
    assert.deepEqual(list.map((s) => s.t), ['a', 'b', 'c', 'd', 'e']);
  });
  it('the menu flips the current key; a column cycles through both directions and back', () => {
    assert.deepEqual(chooseSort(CUSTOM, 'title'), { key: 'title', dir: 'asc' });
    assert.deepEqual(chooseSort({ key: 'title', dir: 'asc' }, 'title'), { key: 'title', dir: 'desc' });
    assert.deepEqual(chooseSort({ key: 'title', dir: 'desc' }, 'addedAt'), { key: 'addedAt', dir: 'desc' });
    let s: Sort = CUSTOM;
    const seen: string[] = [];
    for (let i = 0; i < 4; i++) { s = cycleSort(s, 'title'); seen.push(`${s.key} ${s.dir}`); }
    assert.deepEqual(seen, ['title asc', 'title desc', 'custom asc', 'title asc']);
    assert.deepEqual(cycleSort({ key: 'addedAt', dir: 'desc' }, 'addedAt'), { key: 'addedAt', dir: 'asc' });
  });
  it('every word must match, Turkish-folded', () => {
    const hay = foldText('Şarkı Lights İSTANBUL Sezen');
    assert.ok(matchesWords(hay, wordsOf('sezen sarki')));
    assert.ok(matchesWords(hay, wordsOf('ıstanbul')));
    assert.ok(!matchesWords(hay, wordsOf('sezen duman')));
    assert.ok(matchesWords(hay, wordsOf('  ')));
  });
});

describe('the sort kept per playlist', () => {
  it('reads and writes, the last set first, at most 50', () => {
    let raw: string | null = null;
    for (let i = 0; i < 60; i++) raw = withSort(raw, `p${i}`, { key: 'title', dir: 'asc' });
    assert.equal(readSorts(raw).length, SORT_STORE_MAX);
    assert.equal(readSorts(raw)[0][0], 'p59');
    assert.deepEqual(playlistSort(raw, 'p0'), CUSTOM);
    raw = withSort(raw, 'p20', { key: 'artist', dir: 'desc' });
    assert.deepEqual(playlistSort(raw, 'p20'), { key: 'artist', dir: 'desc' });
    assert.equal(readSorts(raw).filter((e) => e[0] === 'p20').length, 1);
  });
  it('the old page-wide choice counts until the playlist has its own', () => {
    assert.deepEqual(playlistSort(null, 'a', 'newest'), { key: 'addedAt', dir: 'desc' });
    assert.deepEqual(playlistSort(null, 'a', 'oldest'), { key: 'addedAt', dir: 'asc' });
    assert.deepEqual(playlistSort(null, 'a', 'default'), CUSTOM);
    assert.deepEqual(playlistSort(withSort(null, 'a', CUSTOM), 'a', 'newest'), CUSTOM);
  });
  it('ignores junk in storage', () => {
    for (const raw of ['', 'x', '{}', '[1,["a","nope","asc"],["a","title","up"]]']) assert.deepEqual(readSorts(raw), [], raw);
  });
});
