import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { artistIndex, artistLinks } from './artist-links.ts';

const index = artistIndex([
  { key: 'raye', name: 'RAYE' }, { key: '070shake', name: '070 Shake' }, { key: 'earthwindfire', name: 'Earth, Wind & Fire' },
  { key: 'sebnemferah', name: 'Şebnem Ferah' }, { key: 'acdc', name: 'AC/DC' }, { key: 'x', name: 'X' },
]);
const keys = (credit: string) => artistLinks(credit, index).filter((p) => p.key).map((p) => p.key);

describe('artist links in a credit', () => {
  it('links each artist the library knows', () => {
    assert.deepEqual(artistLinks('RAYE, 070 Shake', index), [{ text: 'RAYE', key: 'raye' }, { text: ', ', key: null }, { text: '070 Shake', key: '070shake' }]);
    assert.deepEqual(keys('raye feat. 070 shake'), ['raye', '070shake']);
    assert.deepEqual(keys('RAYE x 070 Shake'), ['raye', '070shake']);
    assert.deepEqual(keys('RAYE ft. Nobody; Şebnem Ferah / AC/DC'), ['raye', 'sebnemferah', 'acdc']);
  });
  it('a whole credit that is one artist is never split', () => {
    assert.deepEqual(artistLinks('Earth, Wind & Fire', index), [{ text: 'Earth, Wind & Fire', key: 'earthwindfire' }]);
  });
  it('folds spellings', () => assert.deepEqual(keys('SEBNEM FERAH'), ['sebnemferah']));
  it('no match is plain text, and the parts always join to the credit', () => {
    assert.deepEqual(artistLinks('Nobody & Someone', index), [{ text: 'Nobody & Someone', key: null }]);
    for (const c of ['RAYE, 070 Shake', 'A, RAYE & B', ', RAYE', 'RAYE;']) assert.equal(artistLinks(c, index).map((p) => p.text).join(''), c);
    assert.deepEqual(artistLinks('', index), []);
    assert.deepEqual(artistLinks(null, index), []);
  });
});
