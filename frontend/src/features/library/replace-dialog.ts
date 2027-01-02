// The one dialog that edits or replaces a library song ("Replace with…" in the
// song menu, and the library row's swap button). What it does follows from what
// changed, and the primary button says so:
//   a file chosen          "Replace"            uploaded now; the link is its label
//   another YouTube link   "Replace from link"  a download job for a downloader
//                                               (la worker); the song keeps playing
//                                               the old audio until it is done
//   title, artist, album   "Save"               saved now; the audio is untouched
//   nothing                disabled
// The server enforces every rule again (backend/src/core/jobs/jobRoutes.ts, core/library/libraryRoutes.ts).
import { reportLines } from './song-reports.ts';
import { showToast, trapFocus, formatDuration, t, tf } from '../../shared/ui.ts';
import { jobStatusText, onJobChange, handleJobUpdate } from './jobs.ts';
import type { WorkerCounts } from './jobs.ts';
import type {
  ApiError, DownloadJob, JobStatus, LibrarySong, LibrarySongResponse, ReplaceJobState, ReplacePreviewResponse, WorkerStats,
} from '../../shared/types.ts';

/** GET /api/jobs/replace/:songId, or the start value before (or without) it. */
type ReplaceJobInfo = Omit<ReplaceJobState, 'workers'> & { workers: WorkerStats | null };

/** What the fields hold now. */
interface Values {
  title: string;
  artist: string;
  album: string;
  link: string;
  file: File | null;
}

/** What the primary button does (the top of the file). */
type Mode = 'file' | 'link' | 'details' | 'none';

/** The preview of a new link (POST /api/jobs/replace/preview), or "could not look it up". */
type LinkPreview = ReplacePreviewResponse | { resolved: false; problem: null };

type LinkLookup =
  | { state: 'idle'; link: null; data: null }
  | { state: 'pending'; link: string; data: null }
  | { state: 'done'; link: string; data: LinkPreview }
  | { state: 'bad'; link: string; data: null; message: string };

const CLOSE_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>';
const OPEN_ICON = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"/></svg>';

const LOOKUP_DELAY_MS = 400;
const FAILED_JOB_SHOWN_MS = 24 * 3600 * 1000;

function escapeHtml(value: unknown): string {
  return String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' } as Record<string, string>)[c]);
}

const squeeze = (value: unknown): string => String(value ?? '').replace(/\s+/g, ' ').trim();

function youtubeIdFromUrl(url: string): string | null {
  const m = /(?:[?&]v=|youtu\.be\/|\/shorts\/|\/embed\/)([A-Za-z0-9_-]{11})/.exec(String(url || ''));
  return m ? m[1] : (/^[A-Za-z0-9_-]{11}$/.test(String(url || '')) ? url : null);
}

function currentLink(song: LibrarySong): string {
  return song.source_url || (song.youtube_id ? `https://www.youtube.com/watch?v=${song.youtube_id}` : '');
}

/** The real, openable link, or null (only http(s) ever becomes an href). */
function safeHref(url: string): string | null {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' || u.protocol === 'http:' ? u.href : null;
  } catch { return null; }
}

function percentOf(job: DownloadJob): number | null {
  const m = /(\d{1,3})%\s*$/.exec(job.progress || '');
  return job.status === 'assigned' && m ? Math.min(100, Number(m[1])) : null;
}

const JOB_THEME: Readonly<Record<JobStatus, string>> = { queued: 'theme-warning', assigned: 'theme-primary', done: 'theme-success', failed: 'theme-danger', cancelled: 'theme-secondary' };

function showableJob(job: DownloadJob | null | undefined): DownloadJob | null {
  if (!job) return null;
  if (job.status === 'queued' || job.status === 'assigned') return job;
  if (job.status === 'failed' && Date.now() - Date.parse(job.finished_at || job.created_at) < FAILED_JOB_SHOWN_MS) return job;
  return null;
}

let closeOpen: (() => void) | null = null;

export function closeReplaceDialog(): void {
  if (closeOpen) closeOpen();
}

/** Open the dialog for a library song. returnFocus gets focus back on close. */
export async function openReplaceDialog({ songId, returnFocus = null }: { songId: string; returnFocus?: HTMLElement | null }): Promise<void> {
  closeReplaceDialog();
  const back = (returnFocus || document.activeElement) as HTMLElement | null;
  let song: LibrarySong;
  let jobInfo: ReplaceJobInfo = { job: null, active: false, workers: null };
  try {
    const [songRes, jobRes] = await Promise.all([
      fetch(`/api/library/${encodeURIComponent(songId)}`, { credentials: 'same-origin' }),
      fetch(`/api/jobs/replace/${encodeURIComponent(songId)}`, { credentials: 'same-origin' }).catch(() => null),
    ]);
    const data = await songRes.json().catch(() => ({})) as Partial<LibrarySongResponse & ApiError>;
    if (!songRes.ok || !data.song) throw new Error(data.error || `HTTP ${songRes.status}`);
    song = data.song;
    if (jobRes && jobRes.ok) jobInfo = await jobRes.json() as ReplaceJobState;
  } catch (err) {
    showToast(tf('replace.openFailed', 'Could not open the song: {error}', { error: (err as Error).message }), 'error');
    return;
  }
  renderDialog(song, jobInfo, back);
}

function renderDialog(initial: LibrarySong, jobInfo: ReplaceJobInfo, back: HTMLElement | null): void {
  let song = initial;
  let job = showableJob(jobInfo.job);
  let someoneElseActive = !!jobInfo.active && !(job && (job.status === 'queued' || job.status === 'assigned'));
  let finishedNote: string | null = null;
  let workers: WorkerCounts | null = jobInfo.workers;
  let baseline = { title: squeeze(song.title), artist: squeeze(song.artist), album: squeeze(song.album), link: currentLink(song) };
  let busy: string | false = false;
  let lookup: LinkLookup = { state: 'idle', link: null, data: null }; // idle | pending | done | bad
  let lookupTimer: ReturnType<typeof setTimeout> | undefined = undefined;
  let lookupSeq = 0;

  const reports = song.reports || [];
  const dialog = document.createElement('div');
  dialog.id = 'replace-dialog';
  dialog.className = 'app-modal replace-overlay';
  dialog.setAttribute('role', 'dialog');
  dialog.setAttribute('aria-modal', 'true');
  dialog.setAttribute('aria-labelledby', 'replace-title');
  dialog.innerHTML = `<form class="card app-modal-card replace-form" novalidate>
    <div class="card-header d-flex flex-row align-items-center justify-content-between gap-2">
      <h2 id="replace-title" class="h6 mb-0 text-truncate">${escapeHtml(t('songMenu.replaceWith', 'Replace with…'))}</h2>
      <button class="btn-text theme-secondary btn-icon btn-sm replace-close" type="button" aria-label="${escapeHtml(t('common.close', 'Close'))}">${CLOSE_ICON}</button>
    </div>
    <div class="card-body vstack gap-4">
      <p class="fs-sm fg-3 mb-0"><span class="fg-2 replace-song-name"></span>${initial.duration_sec ? ` · ${escapeHtml(formatDuration(initial.duration_sec))}` : ''}. ${escapeHtml(t('replace.explain', 'Changes apply for everyone and are logged; a replaced file cannot be brought back.'))}</p>
      ${reports.length ? `<div class="alert theme-warning fs-sm mb-0 replace-reports"><div class="min-w-0 flex-grow-1"><div class="fw-medium">${escapeHtml(t('replace.markedBroken', 'Marked as broken'))}</div><ul class="list-unstyled mb-0 mt-1">${reportLines(reports).map((line) => `<li>${escapeHtml(line)}</li>`).join('')}</ul></div></div>` : ''}
      <div class="alert fs-sm mb-0 replace-job" role="status" aria-live="polite" hidden></div>
      <div><label class="form-label" for="replace-song-title">${escapeHtml(t('replace.fieldTitle', 'Title'))}</label>
        <input class="form-control" id="replace-song-title" maxlength="300" required autocomplete="off"></div>
      <div><label class="form-label" for="replace-artist">${escapeHtml(t('replace.fieldArtist', 'Artist'))}</label>
        <input class="form-control" id="replace-artist" maxlength="300" required autocomplete="off"></div>
      <div><label class="form-label" for="replace-album">${escapeHtml(t('replace.fieldAlbum', 'Album'))} <span class="fg-3">${escapeHtml(t('common.optional', '(optional)'))}</span></label>
        <input class="form-control" id="replace-album" maxlength="300" autocomplete="off"></div>
      <div>
        <label class="form-label" for="replace-source">${escapeHtml(t('replace.fieldLink', 'YouTube or source link'))}</label>
        <div class="input-group">
          <input class="form-control" id="replace-source" type="url" maxlength="2048" autocomplete="off" placeholder="https://www.youtube.com/watch?v=…" aria-describedby="replace-link-note">
          <a class="btn btn-icon replace-open" target="_blank" rel="noopener noreferrer" aria-label="${escapeHtml(t('replace.openLink', 'Open the current link in a new tab'))}" title="${escapeHtml(t('replace.openLink', 'Open the current link in a new tab'))}" hidden>${OPEN_ICON}</a>
        </div>
        <div class="fs-sm mt-1 fg-3 replace-link-note" id="replace-link-note" aria-live="polite"></div>
        <div class="alert theme-warning fs-sm mb-0 mt-2 replace-link-warning" role="alert" hidden></div>
      </div>
      <div><label class="form-label" for="replace-file">${escapeHtml(t('replace.fieldFile', 'Audio file'))} <span class="fg-3">${escapeHtml(t('replace.fileKinds', '(optional, .m4a AAC or .opus)'))}</span></label>
        <input class="form-control" type="file" id="replace-file" accept=".m4a,.opus,audio/mp4,audio/ogg">
        <div class="fs-xs fg-3 mt-1">${escapeHtml(t('replace.fileHint', 'A file is used at once, instead of downloading the link; the link then only says where it came from.'))}</div></div>
      <div class="alert theme-danger fs-sm mb-0 replace-error" role="alert" hidden></div>
    </div>
    <div class="card-footer d-flex justify-content-end gap-2">
      <button class="btn replace-cancel" type="button">${escapeHtml(t('landing.cancel', 'Cancel'))}</button>
      <button class="btn-solid theme-primary replace-submit" type="submit" disabled>${escapeHtml(t('common.save', 'Save'))}</button>
    </div>
  </form>`;
  document.body.appendChild(dialog);

  // The dialog's own markup above: every lookup finds its element.
  const $ = <T extends HTMLElement = HTMLElement>(sel: string): T => dialog.querySelector<T>(sel) as T;
  const fields = { title: $<HTMLInputElement>('#replace-song-title'), artist: $<HTMLInputElement>('#replace-artist'), album: $<HTMLInputElement>('#replace-album'), link: $<HTMLInputElement>('#replace-source'), file: $<HTMLInputElement>('#replace-file') };
  const submit = $<HTMLButtonElement>('.replace-submit');
  const err = $('.replace-error');
  const showError = (msg: string) => { err.textContent = msg; err.hidden = !msg; };

  function fill() {
    $('.replace-song-name').textContent = `${song.title}${song.artist ? ` · ${song.artist}` : ''}`;
    fields.title.value = song.title || '';
    fields.artist.value = song.artist || '';
    fields.album.value = song.album || '';
    fields.link.value = currentLink(song);
    const open = $<HTMLAnchorElement>('.replace-open');
    const href = safeHref(currentLink(song));
    open.hidden = !href;
    if (href) open.href = href; else open.removeAttribute('href');
  }

  function values(): Values {
    return {
      title: squeeze(fields.title.value),
      artist: squeeze(fields.artist.value),
      album: squeeze(fields.album.value),
      link: fields.link.value.trim(),
      file: (fields.file.files as FileList)[0] || null,
    };
  }

  const linkId = (link: string) => youtubeIdFromUrl(link);
  // The same video in other words (a youtu.be link, an added &t=) is no change.
  const linkChanged = (v: Values) => !!v.link && v.link !== baseline.link && !(linkId(v.link) && linkId(v.link) === (song.youtube_id || linkId(baseline.link)));
  const sameVideoTyped = (v: Values) => !!v.link && v.link !== baseline.link && !linkChanged(v);
  const detailsChanged = (v: Values) => v.title !== baseline.title || v.artist !== baseline.artist || v.album !== baseline.album;

  function mode(v: Values): Mode {
    if (v.file) return 'file';
    if (linkChanged(v)) return 'link';
    if (detailsChanged(v)) return 'details';
    return 'none';
  }

  const hasActiveJob = () => !!(job && (job.status === 'queued' || job.status === 'assigned'));

  /** What stops the button, as a message for the link note (or '' when only disabled). */
  function linkProblem(v: Values): string | null {
    if (lookup.link !== v.link) return null;
    if (lookup.state === 'bad') return lookup.message;
    if (lookup.state === 'done' && lookup.data.problem) return lookup.data.problem.message;
    return null;
  }

  function refresh() {
    const v = values();
    const m = mode(v);
    submit.textContent = busy ? busy : { file: t('replace.replace', 'Replace'), link: t('replace.fromLink', 'Replace from link'), details: t('common.save', 'Save'), none: t('common.save', 'Save') }[m];
    const missing = !v.title || !v.artist;
    const blocked = m === 'none' || missing
      || (m === 'link' && (hasActiveJob() || someoneElseActive || !!linkProblem(v)))
      || (m === 'file' && job && job.status === 'assigned');
    submit.disabled = !!busy || !!blocked;
    for (const [el, value] of [[fields.title, v.title], [fields.artist, v.artist]] as [HTMLInputElement, string][]) {
      if (value) el.removeAttribute('aria-invalid'); else el.setAttribute('aria-invalid', 'true');
    }
    renderLinkNote(v, m);
    renderJob();
  }

  function renderLinkNote(v: Values, m: Mode) {
    const note = $('.replace-link-note');
    const warning = $('.replace-link-warning');
    let text = '';
    let tone = 'fg-3';
    let warn = '';
    if (m === 'file') {
      text = v.link ? t('replace.fileWins', 'The file is used; this link only says where it came from.') : '';
    } else if (sameVideoTyped(v)) {
      text = t('replace.sameVideo', 'That is the video this song already uses, so there is nothing to replace.');
    } else if (m === 'link') {
      const problem = linkProblem(v);
      if (problem) {
        text = problem;
        tone = 'replace-note-danger';
      } else if (lookup.link === v.link && lookup.state === 'pending') {
        text = t('replace.lookingUp', 'Looking up the video…');
      } else if (lookup.link === v.link && lookup.state === 'done') {
        const d = lookup.data;
        if (d.resolved) {
          const bits = [d.title ? `“${d.title}”` : null, d.channel, d.duration_sec ? formatDuration(d.duration_sec) : t('replace.lengthUnknown', 'length unknown')].filter(Boolean);
          text = `${bits.join(' · ')}. ${t('replace.keeps', 'The song keeps its title, artist and album above.')}`;
          if (d.duration_differs) {
            warn = tf('replace.differs', 'This video is {video}, the song is {song}. That changes the song for everyone, and it cannot be undone.', { video: formatDuration(d.duration_sec), song: formatDuration(d.current_duration_sec) });
          }
        } else {
          text = t('replace.lookupFailed', 'Could not look up this video. You can still replace from it; if the downloader cannot get it, nothing changes.');
        }
      } else if (hasActiveJob() || someoneElseActive) {
        text = t('replace.inProgress', 'A replacement is already in progress for this song.');
      }
    }
    note.textContent = text;
    note.className = `fs-sm mt-1 replace-link-note ${tone}`;
    warning.textContent = warn;
    warning.hidden = !warn;
  }

  function renderJob() {
    const box = $('.replace-job');
    if (finishedNote) {
      box.className = 'alert theme-success fs-sm mb-0 replace-job';
      box.textContent = finishedNote;
      box.hidden = false;
      return;
    }
    if (!job) {
      box.hidden = !someoneElseActive;
      if (someoneElseActive) {
        box.className = 'alert theme-secondary fs-sm mb-0 replace-job';
        box.textContent = t('replace.someoneElse', 'Someone is already replacing this song from a link.');
      }
      return;
    }
    const pct = percentOf(job);
    const hint = job.status === 'queued' ? `. ${t('replace.canUpload', 'You can still upload a file instead.')}` : '';
    const statusHtml = `<div class="replace-job-status">${escapeHtml(jobStatusText(job, workers || undefined))}${escapeHtml(hint)}</div>`;
    const barHtml = pct === null ? '' : `<div class="progress mt-2" role="progressbar" aria-label="${escapeHtml(t('replace.progress', 'Upload progress'))}" aria-valuenow="${pct}" aria-valuemin="0" aria-valuemax="100"><div class="progress-bar" style="width:${pct}%"></div></div>`;
    const cancelHtml = job.status === 'queued' ? `<button class="btn btn-sm mt-2 replace-job-cancel" type="button">${escapeHtml(t('replace.stopWaiting', 'Stop waiting'))}</button>` : '';
    const html = `<div class="min-w-0 flex-grow-1">${statusHtml}${barHtml}${cancelHtml}</div>`;
    // Progress comes about once a second: keep the Cancel button (and focus) when nothing else changed.
    if (box.dataset.html !== html) {
      box.innerHTML = html;
      box.dataset.html = html;
    }
    box.className = `alert ${JOB_THEME[job.status] || 'theme-secondary'} fs-sm mb-0 replace-job`;
    box.hidden = false;
  }

  function scheduleLookup() {
    clearTimeout(lookupTimer);
    const v = values();
    if (v.file || !linkChanged(v)) { lookup = { state: 'idle', link: null, data: null }; lookupSeq++; return; }
    if (lookup.link === v.link) return;
    lookup = { state: 'pending', link: v.link, data: null };
    const seq = ++lookupSeq;
    lookupTimer = setTimeout(async () => {
      try {
        const res = await fetch('/api/jobs/replace/preview', {
          method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ song_id: song.id, input: v.link }),
        });
        // The preview when ok, an ApiError when not.
        const data = await res.json().catch(() => ({})) as ReplacePreviewResponse & Partial<ApiError>;
        if (seq !== lookupSeq) return;
        if (res.ok) {
          if (data.problem && data.problem.code === 'BAD_INPUT') data.problem.message = t('replace.onlyYoutube', 'Only a YouTube video can be downloaded. To keep this link as a label, choose a file.');
          lookup = { state: 'done', link: v.link, data };
        }
        else if (res.status === 404) lookup = { state: 'bad', link: v.link, data: null, message: data.error || t('replace.songGone', 'This song is no longer in the library.') };
        else lookup = { state: 'done', link: v.link, data: { resolved: false, problem: null } };
      } catch {
        if (seq !== lookupSeq) return;
        lookup = { state: 'done', link: v.link, data: { resolved: false, problem: null } };
      }
      refresh();
    }, LOOKUP_DELAY_MS);
  }

  const onInput = () => { showError(''); scheduleLookup(); refresh(); };
  for (const el of [fields.title, fields.artist, fields.album, fields.link]) el.addEventListener('input', onInput);
  fields.file.addEventListener('change', onInput);

  async function reloadSong() {
    try {
      const res = await fetch(`/api/library/${encodeURIComponent(song.id)}`, { credentials: 'same-origin' });
      if (!res.ok) return;
      const data = await res.json() as LibrarySongResponse;
      song = data.song;
      baseline = { title: squeeze(song.title), artist: squeeze(song.artist), album: squeeze(song.album), link: currentLink(song) };
      fill();
      refresh();
    } catch {}
  }

  // Live: this dialog's job, and how many downloaders are around.
  const offJob = onJobChange((change) => {
    if (change.workers) workers = change.workers;
    const updated = change.job;
    const mine = !!(updated && updated.replace && updated.replace.song_id === song.id);
    if (mine) {
      if (updated.status === 'done') {
        job = null;
        someoneElseActive = false;
        finishedNote = t('replace.finished', 'Replaced. Every playlist with this song now plays the new audio.');
        delete $('.replace-job').dataset.html;
        reloadSong();
      } else {
        job = showableJob(updated);
        finishedNote = null;
        someoneElseActive = false;
        lookup = { state: 'idle', link: null, data: null };
      }
    }
    refresh();
    return mine; // on screen here: no toast on top of the dialog as well
  });

  function close() {
    closeOpen = null;
    offJob();
    clearTimeout(lookupTimer);
    lookupSeq++;
    dialog.remove();
    if (back && document.contains(back)) back.focus({ preventScroll: true });
  }
  closeOpen = close;

  $('.replace-close').addEventListener('click', close);
  $('.replace-cancel').addEventListener('click', close);
  dialog.addEventListener('click', (e) => {
    if (e.target === dialog) close();
    if ((e.target as Element).closest('.replace-job-cancel')) cancelJob((e.target as Element).closest('.replace-job-cancel') as HTMLButtonElement);
  });
  dialog.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') { e.stopPropagation(); close(); return; }
    trapFocus(dialog, e);
  });

  async function cancelJob(btn: HTMLButtonElement) {
    btn.disabled = true;
    try {
      // The button is there only while the job waits.
      const res = await fetch(`/api/jobs/${encodeURIComponent((job as DownloadJob).id)}/cancel`, { method: 'POST', credentials: 'same-origin' });
      const data = await res.json().catch(() => ({})) as Partial<{ job: DownloadJob } & ApiError>;
      if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
      handleJobUpdate({ job: data.job });
    } catch (ex) {
      showError((ex as Error).message);
      btn.disabled = false;
    }
  }

  async function saveDetails(v: Values) {
    const res = await fetch(`/api/library/${encodeURIComponent(song.id)}`, {
      method: 'PATCH', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: v.title, artist: v.artist, album: v.album }),
    });
    // The song when ok, an ApiError when not.
    const data = await res.json().catch(() => ({})) as LibrarySongResponse & Partial<ApiError>;
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    close();
    showToast(tf('replace.saved', 'Saved “{title}”', { title: data.song.title }), 'success');
  }

  async function replaceFromLink(v: Values) {
    const res = await fetch('/api/jobs/replace', {
      method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ song_id: song.id, input: v.link, title: v.title, artist: v.artist, album: v.album }),
    });
    // { job, workers } when ok (jobRoutes POST /api/jobs/replace), an ApiError when not.
    const data = await res.json().catch(() => ({})) as { job: DownloadJob; workers: WorkerStats } & Partial<ApiError>;
    if (!res.ok) {
      if (data.code === 'replace_job_active') someoneElseActive = !hasActiveJob();
      throw new Error(data.error || `HTTP ${res.status}`);
    }
    if (data.workers) workers = data.workers;
    job = data.job;
    finishedNote = null;
    // These details travel with the job now: the fields are no longer an unsaved change.
    baseline = { ...baseline, title: v.title, artist: v.artist, album: v.album };
    handleJobUpdate({ job: data.job, workers: data.workers });
  }

  async function uploadFile(v: Values & { file: File }) {
    if (!/\.(m4a|opus)$/i.test(v.file.name)) throw new Error(t('replace.badFile', 'Only .m4a (AAC) and .opus (Opus) files are accepted.'));
    if (v.link && !/^https?:\/\//i.test(v.link)) throw new Error(t('replace.badLink', 'The source link must start with http:// or https://'));
    const fd = new FormData();
    fd.append('file', v.file, v.file.name);
    fd.append('title', v.title);
    fd.append('artist', v.artist);
    if (v.album) fd.append('album', v.album);
    if (v.link) {
      fd.append('source_url', v.link);
      const yt = /^https?:/i.test(v.link) ? youtubeIdFromUrl(v.link) : null;
      if (yt) fd.append('youtube_id', yt);
    }
    const res = await fetch(`/api/library/${encodeURIComponent(song.id)}/replace`, { method: 'POST', body: fd, credentials: 'same-origin' });
    // The song when ok; an ApiError when not, with the other song on a duplicate.
    const data = await res.json().catch(() => ({})) as LibrarySongResponse & Partial<ApiError>;
    if (!res.ok) {
      const other = data.song && data.song.id !== song.id ? ` (“${data.song.title}”${data.song.artist ? ` · ${data.song.artist}` : ''})` : '';
      throw new Error((data.error || `HTTP ${res.status}`) + other);
    }
    close();
    showToast(tf('jobs.toastReplaced', 'Replaced the audio of “{title}”', { title: data.song.title }), 'success');
  }

  $<HTMLFormElement>('form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = values();
    const m = mode(v);
    showError('');
    if (submit.disabled || m === 'none') return;
    busy = { file: t('replace.uploading', 'Uploading…'), link: t('replace.queuing', 'Queuing…'), details: t('replace.saving', 'Saving…') }[m];
    refresh();
    try {
      if (m === 'file') await uploadFile(v as Values & { file: File }); // mode 'file': a file is chosen
      else if (m === 'link') await replaceFromLink(v);
      else await saveDetails(v);
    } catch (ex) {
      const error = (ex as Error).message;
      showError(m === 'details' ? tf('replace.saveFailed', 'Could not save: {error}', { error }) : tf('replace.replaceFailed', 'Could not replace: {error}', { error }));
    }
    busy = false;
    if (closeOpen === close) refresh();
  });

  fill();
  refresh();
  fields.title.focus();
}
