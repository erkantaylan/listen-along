// The playlist page's sort, kept per playlist in this browser, and the songs in
// that order: what the page shows is what the player plays (song-sort.ts has the
// rules). Edit mode always works on the playlist's own order.
import { state, storageGet, storageSet, STORAGE_KEYS } from '../../shared/state.ts';
import { playlistSort, sortBy, withSort } from '../../shared/song-sort.ts';
import type { Sort, SortKey, SortValue } from '../../shared/song-sort.ts';
import { addedByLabel, songParts } from './queue-format.ts';
import type { QueueEntry } from '../../shared/types.ts';

const KEY = 'listen-playlistSort';

export function sortOf(playlistId: string | null | undefined): Sort {
  return playlistSort(storageGet(KEY), playlistId, storageGet(STORAGE_KEYS.QUEUE_SORT));
}

export function saveSort(playlistId: string, sort: Sort): void {
  storageSet(KEY, withSort(storageGet(KEY), playlistId, sort));
}

function valueOf(song: QueueEntry, key: SortKey): SortValue {
  if (key === 'title') return songParts(song).title;
  if (key === 'artist') return songParts(song).artist;
  if (key === 'addedBy') return addedByLabel(song.addedBy);
  if (key === 'addedAt') return Number(song.addedAt) || 0;
  if (key === 'duration') return Number(song.duration) || 0;
  return null;
}

export function sortQueue(songs: readonly QueueEntry[], sort: Sort): QueueEntry[] {
  return sortBy(songs, sort, valueOf);
}

/** A playlist's songs in the order its page shows and its rows play. */
export const inShownOrder = (playlistId: string | null | undefined, songs: readonly QueueEntry[]): QueueEntry[] => sortQueue(songs, sortOf(playlistId));

/** The playlist on screen, in the order shown. */
export const viewedQueue = (): QueueEntry[] => inShownOrder(state.playlistId, state.queue);
