// UI utilities, view management, and helper functions
import { elements, state, viewActivators, dashboardInterval, playlistsInterval, setDashboardInterval, setPlaylistsInterval } from './state.ts';
import { maybeById } from './dom.ts';

export function showView(viewName: string): void {
  if (elements.loginView) elements.loginView.classList.remove('active');
  elements.landingView.classList.remove('active');
  elements.playlistView.classList.remove('active');
  if (elements.radioView) elements.radioView.classList.remove('active');
  if (elements.artistsView) elements.artistsView.classList.remove('active');
  if (elements.artistView) elements.artistView.classList.remove('active');
  if (elements.searchView) elements.searchView.classList.remove('active');
  if (elements.appView) elements.appView.classList.remove('active');
  if (elements.dashboardView) elements.dashboardView.classList.remove('active');
  if (elements.pendingView) elements.pendingView.classList.remove('active');
  if (elements.profileView) elements.profileView.classList.remove('active');

  if (dashboardInterval) { clearInterval(dashboardInterval); setDashboardInterval(null); }
  if (playlistsInterval) { clearInterval(playlistsInterval); setPlaylistsInterval(null); }

  switch (viewName) {
    case 'login':
      if (elements.loginView) elements.loginView.classList.add('active');
      break;
    case 'landing':
      elements.landingView.classList.add('active');
      break;
    case 'playlist':
      elements.playlistView.classList.add('active');
      break;
    case 'radio':
      if (elements.radioView) elements.radioView.classList.add('active');
      break;
    case 'artists':
      if (elements.artistsView) elements.artistsView.classList.add('active');
      break;
    case 'artist':
      if (elements.artistView) elements.artistView.classList.add('active');
      break;
    case 'search':
      if (elements.searchView) elements.searchView.classList.add('active');
      break;
    case 'app':
      if (elements.appView) elements.appView.classList.add('active');
      break;
    case 'profile':
      if (elements.profileView) elements.profileView.classList.add('active');
      break;
    case 'dashboard':
      if (elements.dashboardView) elements.dashboardView.classList.add('active');
      break;
    case 'pending':
      if (elements.pendingView) elements.pendingView.classList.add('active');
      break;
  }

  // Call view-specific activator if registered
  const activator = viewActivators[viewName];
  if (activator) activator();
  notifyViewChange();
}

// Tells listeners (the player bar) that the visible page changed: a view
// switch, or the library overlay opening/closing.
export function notifyViewChange(): void {
  document.dispatchEvent(new CustomEvent('app:viewchange'));
}

// In-app navigation: add a history entry and let the router (app.ts, which
// listens to popstate) make the UI match it, as Back/Forward do.
export function navigateTo(path: string): void {
  if (window.location.pathname + window.location.search !== path) window.history.pushState({}, '', path);
  window.dispatchEvent(new PopStateEvent('popstate', { state: window.history.state }));
}

// Toast in #toast-container, bottom centre above the player: one at a time (a new
// one replaces it). type: info | success | error, told by an icon in the status
// colour, never by a tinted box.
export type ToastType = 'info' | 'success' | 'error';
const TOAST_ICONS: Record<string, string> = {
  success: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/></svg>',
  error: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-2h2v2zm0-4h-2V7h2v6z"/></svg>',
  info: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"/></svg>',
};
// options.action = { label, onClick }: a text button in the toast (e.g. Undo);
// options.duration in ms (default 4000, 6000 with an action).
export interface ToastOptions {
  action?: { label: string; onClick: () => void } | null;
  duration?: number;
}
export function showToast(message: string, type: ToastType = 'info', { action = null, duration = action ? 6000 : 4000 }: ToastOptions = {}): void {
  const toast = document.createElement('div');
  toast.className = `toast show app-toast app-toast-${type}`;
  toast.setAttribute('role', type === 'error' ? 'alert' : 'status');
  const body = document.createElement('div');
  body.className = 'toast-body';
  const icon = document.createElement('span');
  icon.className = 'app-toast-icon';
  icon.setAttribute('aria-hidden', 'true');
  icon.innerHTML = TOAST_ICONS[type] || TOAST_ICONS.info;
  const text = document.createElement('span');
  text.className = 'flex-grow-1 min-w-0 text-break';
  text.textContent = message;
  body.append(icon, text);
  toast.appendChild(body);
  let timer: ReturnType<typeof setTimeout> | undefined;
  const dismiss = () => {
    clearTimeout(timer);
    toast.classList.remove('show');
    setTimeout(() => toast.remove(), 300);
  };
  if (action) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'btn-text theme-primary btn-sm flex-shrink-0 app-toast-action';
    btn.textContent = action.label;
    btn.addEventListener('click', () => { dismiss(); action.onClick(); });
    body.appendChild(btn);
  }
  elements.toastContainer.replaceChildren(toast);
  timer = setTimeout(dismiss, duration);
}

// Bootstrap 6 range inputs paint their filled track from --bs-range-fill (0..1).
// User input is handled by the listener below; call this after setting .value
// from code.
export function syncRangeFill(input: HTMLInputElement | null | undefined): void {
  if (!input) return;
  const min = Number(input.min) || 0;
  const max = Number(input.max) || 100;
  const fill = max > min ? (Number(input.value) - min) / (max - min) : 0;
  input.style.setProperty('--bs-range-fill', String(Math.min(1, Math.max(0, fill))));
}

// Keep every range's fill in step with user input; called once at start-up.
export function setupRangeFill(): void {
  document.addEventListener('input', (e) => {
    const target = e.target as HTMLInputElement;
    if (target.matches?.('.form-range-input')) syncRangeFill(target);
  });
  document.querySelectorAll<HTMLInputElement>('.form-range-input').forEach(syncRangeFill);
}

export function t(key: string, fallback: string, replacements: Record<string, string | number> = {}): string {
  if (window.i18n && window.i18n.t) {
    const translation = window.i18n.t(key, replacements);
    return translation === key ? fallback : translation;
  }
  return fallback;
}

/** t() with {placeholders} filled in the fallback too. */
export const tf = (key: string, fallback: string, vars: Record<string, string | number>): string => t(key, fallback, vars).replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? String(vars[k]) : m));

export function formatTime(seconds: number | null | undefined): string {
  if (!seconds || !isFinite(seconds)) return '0:00';
  const mins = Math.floor(seconds / 60);
  const secs = Math.floor(seconds % 60);
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

export function formatDuration(seconds: number | null | undefined): string {
  if (!seconds || seconds === 0) return '0:00';
  const hours = Math.floor(seconds / 3600);
  const mins = Math.floor((seconds % 3600) / 60);
  const secs = Math.floor(seconds % 60);
  if (hours > 0) return `${hours}:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

export function formatUptime(seconds: number): string {
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const mins = Math.floor((seconds % 3600) / 60);
  const secs = Math.floor(seconds % 60);
  if (days > 0) return `${days}d ${hours}h`;
  if (hours > 0) return `${hours}h ${mins}m`;
  if (mins > 0) return `${mins}m ${secs}s`;
  return `${secs}s`;
}

export function formatAge(timestamp: number): string {
  const age = Date.now() - timestamp;
  const mins = Math.floor(age / 60000);
  const hours = Math.floor(age / 3600000);
  if (hours > 0) return `${hours}h ago`;
  if (mins > 0) return `${mins}m ago`;
  return 'just now';
}

export function formatFileSize(bytes: number | null | undefined): string {
  if (!bytes) return '-';
  if (bytes < 1024) return bytes + ' B';
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
  return (bytes / 1024 / 1024).toFixed(1) + ' MB';
}

// Turkish-safe case-insensitive lowercase (handles İ/ı/I/i correctly)
export function toLower(text: string): string {
  return text.toLocaleLowerCase('tr');
}

// Escapes text for HTML element content AND quoted attribute values.
// Not enough on its own inside a JS string in an inline handler (onclick=...);
// the browser HTML-decodes the attribute before running it. There, use
// escapeHtml(JSON.stringify(value)) and don't wrap it in extra quotes.
const HTML_ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
export function escapeHtml(text: unknown): string {
  return String(text ?? '').replace(/[&<>"']/g, ch => HTML_ESCAPES[ch]);
}

export function sanitizeUrl(url: string | null | undefined): string {
  if (!url) return '';
  try {
    const parsed = new URL(url, window.location.origin);
    if (parsed.protocol === 'https:' || parsed.protocol === 'http:') return url;
  } catch (e) { return ''; }
  return '';
}

export function getCoverUrl(songId: string | number | null | undefined, thumbnailUrl: string | null | undefined): string {
  // The server only caches a cover for songs that have a thumbnail (YouTube
  // ones); library songs without one (local uploads, migrated cache files)
  // would just 404 on /api/covers, so callers show their placeholder instead.
  if (!thumbnailUrl) return '';
  if (!songId) return sanitizeUrl(thumbnailUrl);
  return `/api/covers/${songId}?fallback=${encodeURIComponent(thumbnailUrl)}`;
}

export function getInitials(name: string): string {
  return name.split(/\s+/).map(w => w[0]).join('').toUpperCase().slice(0, 2);
}

export function copyToClipboard(text: string): void {
  navigator.clipboard.writeText(text).then(() => {
    showToast(t('toast.linkCopied', 'Link copied to clipboard!'), 'success');
  }).catch(() => {
    showToast(t('toast.copyFailed', 'Could not copy link'), 'error');
  });
}

// Pictures in cover boxes (covers.ts): one that fails, or YouTube's tiny grey
// stand-in for a video that is gone, is taken away and the note under it shows.
// load and error do not bubble, so this listens in the capture phase, once.
export function setupCovers(): void {
  const cover = (e: Event): HTMLImageElement | null => (e.target instanceof HTMLImageElement && e.target.parentElement?.classList.contains('app-thumb') ? e.target : null);
  document.addEventListener('error', (e) => { cover(e)?.remove(); }, true);
  document.addEventListener('load', (e) => {
    const img = cover(e);
    if (img && img.naturalWidth === 120 && /ytimg\.com\/.*\/mqdefault/.test(img.src)) img.remove();
  }, true);
}

// Keep Tab / Shift+Tab inside a modal. Call from the dialog's keydown handler.
export function trapFocus(container: HTMLElement, e: KeyboardEvent): void {
  if (e.key !== 'Tab') return;
  // Read as inputs: disabled / type / checked / name are undefined on the others, as before.
  const focusable = [...container.querySelectorAll<HTMLInputElement>('button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])')]
    .filter((el) => !el.disabled && el.offsetParent !== null && !(el.type === 'radio' && !el.checked && container.querySelector(`input[type="radio"][name="${el.name}"]:checked`)));
  if (!focusable.length) return;
  const first = focusable[0];
  const last = focusable[focusable.length - 1];
  if (e.shiftKey && (document.activeElement === first || !container.contains(document.activeElement))) { e.preventDefault(); last.focus(); }
  else if (!e.shiftKey && (document.activeElement === last || !container.contains(document.activeElement))) { e.preventDefault(); first.focus(); }
}

// The Language field on the profile page (the only language control).
export function setupLanguageSelector(updateQueue: () => void, updateListeners: () => void): void {
  const selector = maybeById<HTMLSelectElement>('language-selector');
  if (!selector || !window.i18n) return;
  selector.value = window.i18n.getLanguage();
  selector.addEventListener('change', async (e) => {
    await window.i18n.setLanguage((e.target as HTMLSelectElement).value);
    updateQueue();
    updateListeners();
  });
}

// The About row at the bottom of the profile page: its links are plain markup in
// index.html and open a new tab, so the player keeps playing. The version stays
// hidden unless /api/version answers with one.
export function setupAppMeta(): void {
  fetch('/api/version')
    .then((res): Promise<unknown> | null => (res.ok ? res.json() : null))
    .then((data) => {
      if (!data || typeof (data as { version?: unknown }).version !== 'string' || !(data as { version: string }).version) return;
      const version = (data as { version: string }).version;
      const el = document.getElementById('profile-about-version');
      if (el) { el.textContent = `v${version}`; el.hidden = false; }
    })
    .catch(() => {});
}
