// The download activity log: the Activity card of the chat and people panel
// (#social-activity; social.ts shows or hides it). Every download job of
// everyone, live: who asked for what, where it is now, and how it ended.
// Watching only, no actions. Approved accounts only: the server sends a
// pending account neither the list nor the events, and social.ts leaves the
// card hidden for it.
//
// Data: GET /api/activity/downloads, then socket activity:job (a row is new or
// changed) and activity:progress (a running row's progress line). The rules
// are in activity-rules.ts; the wording and badges are jobs.ts's.
import { badgeLabel, jobStatusText, thumbHtml, BADGES } from '../library/jobs.ts';
import { MAX_ROWS, mergeJob, applyLoad, applyProgress, progressOf, failureKey, activeCount, isActive, rowTitle, rowTime } from './activity-rules.ts';
import { formatLastSeen, escapeText } from './chat-format.ts';
import { navigateTo, t } from '../../shared/ui.ts';
import { maybeById } from '../../shared/dom.ts';
import type { WorkerCounts } from '../library/jobs.ts';
import type { ActivityJobPayload, ActivityListResponse, ActivityRow } from '../../shared/types.ts';

/** A row's <li>; _meta is the meta line's last HTML, so an unchanged one is not rewritten. */
type RowElement = HTMLLIElement & { _meta?: string };

const A: {
  jobs: ActivityRow[];
  workers: WorkerCounts;
  loaded: boolean;
  failed: boolean;
  loadSeq: number;
  buffer: ActivityRow[] | null;
  visible: boolean;
  rows: Map<string, RowElement>;
  reloadTimer: ReturnType<typeof setTimeout> | null;
} = {
  jobs: [],
  workers: { online: 0, idle: 0, busy: 0 },
  loaded: false,
  failed: false,
  loadSeq: 0,   // the latest load(); an older one's answer is dropped
  buffer: null, // rows that arrived while a load is on its way
  visible: false,
  rows: new Map(), // job id -> its <li>
  reloadTimer: null,
};

const tf = (key: string, fallback: string, vars: Record<string, string | number>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? String(vars[k]) : m));

// English fallbacks of the failure sentences (activity.fail.* in the locales).
const FAILURE_TEXT: Readonly<Record<string, string>> = {
  unavailable: 'The video is unavailable',
  private: 'The video is private',
  signIn: 'The video needs a sign-in',
  ageRestricted: 'The video is age-restricted',
  region: "The video is not available in the downloader's country",
  drm: 'The video is DRM-protected',
  botCheck: 'YouTube is blocking the downloader (bot check)',
  refused: 'YouTube refused the download',
  noFormat: 'The video has no usable audio format',
  ytdlp: "The downloader's yt-dlp could not download it",
  network: 'Network error on the downloader',
  noResults: 'No search results',
  badAudio: 'The downloaded audio could not be used',
  noTags: 'The title and artist could not be worked out',
  duplicate: 'It is already in the library',
  songDeleted: 'The song to replace was deleted from the library',
  workerLost: 'The downloader went away too many times',
  nothing: 'Nothing was downloaded',
  server: 'The server refused the upload',
  generic: 'Download failed',
};

// The row as jobStatusText words it: the server sends a failed job's code and a
// running job's stage and percent, never the downloader's own text, so the
// sentences are made here.
function worded(job: ActivityRow): ActivityRow & { error_message?: string } {
  if (job.status === 'failed') {
    const key = failureKey(job.error_code);
    return { ...job, error_message: t(`activity.fail.${key}`, FAILURE_TEXT[key]) };
  }
  const p = progressOf(job);
  if (!p) return job;
  const progress = p.key === 'searching' ? t('activity.searching', 'Searching')
    : p.percent === null ? t('activity.uploading', 'Uploading')
      : tf('activity.uploadingPercent', 'Uploading {percent}%', { percent: p.percent });
  return { ...job, progress };
}

function titleOf(job: ActivityRow): string {
  return rowTitle(job) || (job.kind === 'playlist' ? t('activity.aPlaylist', 'YouTube playlist') : t('activity.aVideo', 'YouTube video'));
}

// "Asked by Ada · for Road trip · 5m ago". The playlist is there only when the
// server put it on the row, which it does only for someone who can see it.
function metaHtml(job: ActivityRow): string {
  const parts = [escapeText(job.requested_by ? tf('activity.askedBy', 'Asked by {name}', { name: job.requested_by }) : t('activity.askedBySomeone', 'Asked by someone'))];
  if (job.replace) parts.push(escapeText(t('activity.replacing', 'replacing a song')));
  if (job.playlist_id) {
    const link = `<a class="activity-playlist" href="/playlist/${encodeURIComponent(job.playlist_id)}" data-activity-playlist="${escapeText(job.playlist_id)}">${escapeText(job.playlist_name || job.playlist_id)}</a>`;
    parts.push(tf('activity.forPlaylist', 'for {playlist}', { playlist: link }));
  }
  const when = formatLastSeen(rowTime(job));
  if (when) parts.push(`<time datetime="${escapeText(new Date(rowTime(job)).toISOString())}">${escapeText(when)}</time>`);
  return parts.join(' · ');
}

function createRow(job: ActivityRow): RowElement {
  const li: RowElement = document.createElement('li');
  li.className = 'activity-row';
  li.dataset.job = job.id;
  li.innerHTML = `${thumbHtml(job, 'activity-thumb')}<div class="min-w-0 flex-grow-1">`
    + '<div class="d-flex align-items-center gap-2 min-w-0"><span class="fw-medium text-truncate activity-title"></span><span class="badge badge-subtle ms-auto flex-shrink-0 activity-badge"></span></div>'
    + '<div class="fs-sm fg-2 activity-status"></div><div class="fs-xs fg-3 activity-meta"></div></div>';
  return li;
}

// Only what changed is written, so a progress tick touches one text node:
// no flicker, the thumbnail does not reload and a text selection survives.
function setText(el: Element, text: string) { if (el.textContent !== text) el.textContent = text; }

// The elements are createRow's.
function updateRow(li: RowElement, job: ActivityRow) {
  li.classList.toggle('is-active', isActive(job));
  const title = titleOf(job);
  const titleEl = li.querySelector('.activity-title') as HTMLElement;
  setText(titleEl, title);
  if (titleEl.title !== title) titleEl.title = title;
  const [theme, word] = BADGES[job.status] || ['theme-secondary', job.status];
  const label = badgeLabel(job.status, word);
  const badge = li.querySelector('.activity-badge') as HTMLElement;
  const badgeClass = `badge badge-subtle ms-auto flex-shrink-0 activity-badge ${theme}`;
  if (badge.className !== badgeClass) badge.className = badgeClass;
  setText(badge, label);
  const status = jobStatusText(worded(job), A.workers);
  const statusEl = li.querySelector('.activity-status') as HTMLElement;
  setText(statusEl, status);
  if (statusEl.title !== status) statusEl.title = status;
  const meta = metaHtml(job);
  if (li._meta !== meta) { li._meta = meta; (li.querySelector('.activity-meta') as HTMLElement).innerHTML = meta; }
}

// What is in progress: a count on the rail button, "2 in progress" on the card's head.
function renderCount() {
  const n = activeCount(A.jobs);
  // Not [data-activity-count]: those are the profile's own count badges (profile-activity.ts).
  for (const el of document.querySelectorAll<HTMLElement>('[data-activity-active-count]')) {
    el.textContent = n > 99 ? '99+' : String(n);
    el.hidden = n === 0;
  }
  const text = n === 1 ? t('activity.oneActive', '1 in progress') : tf('activity.nActive', '{count} in progress', { count: n });
  for (const el of document.querySelectorAll<HTMLElement>('[data-activity-progress]')) {
    el.textContent = n ? text : '';
    el.hidden = n === 0;
  }
}

function render() {
  renderCount();
  const list = maybeById('activity-list');
  const empty = maybeById('activity-empty');
  if (!list || !empty) return;
  empty.hidden = A.jobs.length > 0;
  if (!A.jobs.length) {
    empty.textContent = !A.loaded ? t('activity.loading', 'Loading…')
      : A.failed ? t('activity.loadFailed', 'Could not load the downloads.')
        : t('activity.empty', 'No downloads yet. Songs that people ask for show up here while they are downloaded.');
  }
  const keep = new Set(A.jobs.map((j) => j.id));
  for (const [id, li] of A.rows) if (!keep.has(id)) { li.remove(); A.rows.delete(id); }
  // Rows keep their element; one is moved only when it is out of place.
  let at = list.firstElementChild;
  for (const job of A.jobs) {
    let li = A.rows.get(job.id);
    if (!li) { li = createRow(job); A.rows.set(job.id, li); }
    updateRow(li, job);
    if (li === at) at = at.nextElementSibling;
    else list.insertBefore(li, at);
  }
}

async function load() {
  // Loads can overlap (a reconnect, then a playlist change) and answer out of
  // order: only the latest one's list is used. Rows that change meanwhile are
  // kept until it has applied, since they are newer than any list on its way.
  const seq = ++A.loadSeq;
  if (!A.buffer) A.buffer = [];
  let data: ActivityListResponse | null = null;
  try {
    const res = await fetch('/api/activity/downloads', { credentials: 'same-origin' });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    data = await res.json() as ActivityListResponse;
  } catch { /* keep what is shown */ }
  if (seq !== A.loadSeq) return;
  if (data) {
    A.jobs = applyLoad(data.jobs, A.buffer as ActivityRow[], MAX_ROWS); // set above; only the latest load clears it
    if (data.workers) A.workers = data.workers;
  }
  A.failed = !data && !A.loaded;
  A.buffer = null;
  A.loaded = true;
  render();
}

// A playlist changed somewhere (it may have gone private, or been renamed):
// what each row may name is the server's call, so ask again.
function reloadSoon() {
  if (!A.loaded || A.reloadTimer) return;
  A.reloadTimer = setTimeout(() => { A.reloadTimer = null; load(); }, 500);
}

/** The card came on screen or left it (social.js: the panel opened, closed or went to the background). */
export function setActivityVisible(visible: boolean): void {
  if (A.visible === visible) return;
  A.visible = visible;
  if (visible) render(); // relative times have aged
}

/** Start the log on the panel's socket. Call only for an approved account. */
export function setupActivity(socket: AppSocket): void {
  socket.on('connect', load); // also after a reconnect: events were missed
  if (socket.connected) load();
  socket.on('activity:job', ({ job }: Partial<ActivityJobPayload> = {}) => {
    if (!job) return;
    if (A.buffer) A.buffer.push(job);
    if (!A.loaded) return;
    A.jobs = mergeJob(A.jobs, job, MAX_ROWS);
    render();
  });
  socket.on('activity:progress', (p) => {
    const next = applyProgress(A.jobs, p);
    if (next === A.jobs) return;
    A.jobs = next;
    const li = A.rows.get(p.id);
    const job = next.find((j) => j.id === p.id);
    if (li && job) updateRow(li, job);
  });
  // "Waiting — none is online" depends on who is connected.
  socket.on('workers:update', (stats) => {
    if (!stats) return;
    A.workers = stats;
    if (A.jobs.some((j) => j.status === 'queued')) render();
  });
  socket.on('playlists:changed', reloadSoon);
  maybeById('activity-list')?.addEventListener('click', (e) => {
    const link = (e.target as Element).closest<HTMLElement>('[data-activity-playlist]');
    // /dashboard is not the app: there the link is a plain one.
    if (!link || e.defaultPrevented || e.button || e.metaKey || e.ctrlKey || e.shiftKey || window.location.pathname.startsWith('/dashboard')) return;
    e.preventDefault();
    navigateTo(`/playlist/${encodeURIComponent(link.dataset.activityPlaylist as string)}`);
  });
  setInterval(() => { if (A.visible) render(); }, 60_000);
  render();
}
