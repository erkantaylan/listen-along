import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { artistColour, coverHtml, songCover, youtubeIdOf } from './covers.ts';
import { playlistCoverIndex } from '../features/playlists/playlist-filter.ts';

const ID = 'dQw4w9WgXcQ';

describe('song covers', () => {
  it('uses the bar-free thumbnail, whatever form the video is known in', () => {
    const want = `https://i.ytimg.com/vi/${ID}/mqdefault.jpg`;
    assert.equal(songCover({ youtubeId: ID }).src, want);
    assert.equal(songCover({ youtube_id: ID }).src, want);
    assert.equal(songCover({ url: `https://www.youtube.com/watch?v=${ID}` }).src, want);
    assert.equal(songCover({ url: 'library:x', thumbnail: `https://i.ytimg.com/vi/${ID}/hqdefault.jpg` }).src, want);
    assert.equal(songCover({ youtubeId: ID }, 'default').src, `https://i.ytimg.com/vi/${ID}/default.jpg`);
  });
  it('keeps another http(s) or same-site picture, and nothing else', () => {
    assert.equal(songCover({ thumbnail: 'https://img.example/a.jpg' }).src, 'https://img.example/a.jpg');
    assert.equal(songCover({ thumbnail: '/api/covers/1' }).src, '/api/covers/1');
    for (const thumbnail of ['javascript:alert(1)', '//evil.example/a', 'data:text/html,x', '']) assert.equal(songCover({ thumbnail }).src, null, thumbnail);
    assert.equal(youtubeIdOf({ url: 'library:0123456789ab' }), null);
  });
  it('the same artist always has the same colour, whatever the spelling', () => {
    const c = artistColour('Şebnem Ferah');
    assert.equal(c, playlistCoverIndex('sebnem ferah'));
    assert.equal(artistColour('ŞEBNEM  FERAH'), c);
    assert.equal(songCover({ artistName: 'Şebnem Ferah', artist: 'x' }).colour, c);
    for (const a of ['', null, undefined, 'Unknown']) assert.equal(artistColour(a), null);
  });
  it('escapes what it puts in the markup', () => {
    const html = coverHtml({ thumbnail: 'https://x.example/"><script>', artist: 'A' }, 'big');
    assert.doesNotMatch(html, /<script>/);
    assert.match(html, /class="app-thumb cover-\d big"/);
  });
});
