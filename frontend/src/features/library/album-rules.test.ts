import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { albumKey, filterAlbums, firstArtist, groupAlbums, sortAlbums } from './album-rules.ts';

const song = (id: string, title: string, artist: string, album: string | null, youtube_id: string | null = null) => ({ id, title, artist, album, youtube_id });
const songs = [
  song('1', 'Ünzile', 'Sezen Aksu', 'Gülümse'),
  song('2', 'Hadi Bakalım', 'Sezen Aksu, Onno Tunç', 'GÜLÜMSE', 'vid2'),
  song('3', 'Gülümse', 'Sezen Aksu feat. Someone', 'Gülümse '),
  song('4', 'One', 'Metallica', 'Hits'), song('5', 'Two', 'Metallica', 'Hits'),
  song('6', 'Other', 'Queen', 'Hits'),
  song('7', 'Loose', 'Queen', null), song('8', 'Blank', 'Queen', '  '),
];

describe('albums from songs', () => {
  it('same album name and first artist, whatever the spelling', () => {
    const [a, b, ...rest] = groupAlbums(songs);
    assert.equal(rest.length, 0, 'one song is no album; songs without one are left out');
    assert.equal(a.name, 'Gülümse');
    assert.equal(a.artist, 'Sezen Aksu');
    assert.equal(a.key, 'gulumse|sezen aksu');
    assert.equal(a.youtubeId, 'vid2');
    assert.deepEqual(a.songs.map((s) => s.title), ['Gülümse', 'Hadi Bakalım', 'Ünzile']);
    assert.equal(b.name, 'Hits');
    assert.deepEqual(b.songs.map((s) => s.id), ['4', '5'], 'another artist’s album of the same name is another album');
  });
  it('finds the first artist and the key', () => {
    assert.equal(firstArtist('RAYE, 070 Shake'), 'RAYE');
    assert.equal(firstArtist('A feat. B'), 'A');
    assert.equal(firstArtist('Defeat. Me'), 'Defeat. Me');
    assert.equal(firstArtist(null), '');
    assert.equal(albumKey('', 'x'), null);
    assert.equal(albumKey('In Rainbows', null), 'in rainbows|');
  });
  it('sorts and searches', () => {
    const albums = groupAlbums(songs);
    assert.deepEqual(sortAlbums(albums, { key: 'name', dir: 'desc' }).map((a) => a.name), ['Hits', 'Gülümse']);
    assert.deepEqual(sortAlbums(albums, { key: 'artist', dir: 'asc' }).map((a) => a.artist), ['Metallica', 'Sezen Aksu']);
    assert.deepEqual(sortAlbums(albums, { key: 'count', dir: 'desc' }).map((a) => a.songs.length), [3, 2]);
    assert.deepEqual(filterAlbums(albums, 'sezen gulum').map((a) => a.name), ['Gülümse']);
    assert.equal(filterAlbums(albums, '').length, 2);
  });
});
