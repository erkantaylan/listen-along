// Writes the recents (recents.ts): what one plays from counts once one of its songs
// has played for ten seconds. Not while listening along (that is their choice), not
// for a song from the search page and not for one added to the queue by hand.
import { PLAYED_S, recordContext, recordSong } from '../shared/recents.ts';
import { player } from './player.ts';

export function setupRecentPlays(): void {
  let played = 0;
  let last: number | null = null;
  let done = false;
  const restart = (): void => { played = 0; last = null; done = false; };
  player.on('start', restart);
  player.on('seeked', () => { last = null; });
  player.on('time', ({ currentTime }) => {
    if (done || !player.track || player.driver) { last = currentTime; return; }
    // Time heard, not the place in the song: a jump forward is not listening.
    if (last !== null && currentTime > last && currentTime - last < 3) played += currentTime - last;
    last = currentTime;
    if (played < PLAYED_S) return;
    done = true;
    const { track, context } = player;
    const id = track.libraryId || (track.url.startsWith('library:') ? track.url.slice(8) : null);
    if (id) recordSong(id);
    if (!context || player.fromQueue) return;
    if (context.type === 'playlist') recordContext('playlist', context.playlistId, context.name || '');
    else if (context.type === 'artist' || context.type === 'album') recordContext(context.type, context.key, context.name || '');
    else if (context.type === 'radio') recordContext('radio', context.stationId || 'all', 'Radio');
  });
}
