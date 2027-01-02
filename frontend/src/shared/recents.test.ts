import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import * as r from './recents.ts';
import type { RecentContext } from './recents.ts';

const ctx = (id: string, at: number, type: RecentContext['type'] = 'playlist'): RecentContext => ({ type, id, name: `n${id}`, at });

describe('recents', () => {
  it('the last one played is first, once, and the list has an end', () => {
    let s = r.emptyRecents();
    for (let i = 0; i < 40; i++) s = r.withContext(s, ctx(`p${i}`, i));
    assert.equal(s.contexts.length, r.MAX_CONTEXTS);
    s = r.withContext(s, ctx('p20', 99));
    assert.equal(s.contexts[0].id, 'p20');
    assert.equal(s.contexts.filter((c) => c.id === 'p20').length, 1);
    s = r.withContext(s, ctx('p20', 100, 'artist'));
    assert.equal(s.contexts.filter((c) => c.id === 'p20').length, 2, 'an artist and a playlist are not the same');
    for (let i = 0; i < 60; i++) s = r.withSong(s, `s${i % 55}`);
    assert.equal(s.songs.length, r.MAX_SONGS);
    assert.equal(s.songs[0], 's4');
  });
  it('searches: by words or by what was opened, each once, removable', () => {
    let s = r.emptyRecents();
    s = r.withSearch(s, { text: 'sezen', at: 1 });
    s = r.withSearch(s, { item: { type: 'artist', id: 'duman', name: 'Duman' }, at: 2 });
    s = r.withSearch(s, { text: 'SEZEN', at: 3 });
    assert.deepEqual(s.searches.map((x) => x.text || x.item?.name), ['SEZEN', 'Duman']);
    assert.deepEqual(r.withoutSearch(s, 0).searches.map((x) => x.item?.id), ['duman']);
    for (let i = 0; i < 20; i++) s = r.withSearch(s, { text: `q${i}`, at: i });
    assert.equal(s.searches.length, r.MAX_SEARCHES);
  });
  it('survives a round trip and drops what it does not know', () => {
    const s = r.withSearch(r.withContext(r.emptyRecents(), ctx('a', 1)), { text: 'x', at: 2 });
    assert.deepEqual(r.parseRecents(JSON.stringify(s)), s);
    for (const raw of [null, '', 'x', '[]', '{"v":2,"contexts":[]}']) assert.deepEqual(r.parseRecents(raw), r.emptyRecents());
    const mixed = r.parseRecents(JSON.stringify({ v: 1, contexts: [ctx('a', 1), { type: 'x' }, null], songs: ['1', 2], searches: [{ at: 1 }, { text: 'ok', at: 1 }] }));
    assert.deepEqual([mixed.contexts.length, mixed.songs, mixed.searches.length], [1, ['1'], 1]);
  });
  it('never writes a playlist\'s name: it may be private, and storage outlives the sign-in', () => {
    const s = r.withSearch(r.withContext(r.withContext(r.emptyRecents(), ctx('duman', 1, 'artist')), ctx('a', 2)), { item: { type: 'playlist', id: 'a', name: 'Secret' }, at: 3 });
    assert.deepEqual(s.contexts.map((c) => c.name), ['', 'nduman']);
    assert.equal(s.searches[0].item?.name, '');
    assert.deepEqual(r.parseRecents(JSON.stringify(s)), s);
  });
  it('what is gone (or went private) is dropped; its name never comes from the record', () => {
    const contexts = [ctx('gone', 4), ctx('a', 3), { ...ctx('duman', 2, 'artist') }, ctx('all', 1, 'radio')];
    const out = r.resolveContexts(contexts, { playlists: [{ id: 'a', name: 'Live name' }], artists: [{ key: 'duman' }] });
    assert.deepEqual(out.map((x) => x.type), ['playlist', 'artist', 'radio']);
    assert.equal(out[0].type === 'playlist' && out[0].item.name, 'Live name');
    assert.deepEqual(r.resolveContexts(contexts, {}).map((x) => x.type), ['radio']);
  });
});
