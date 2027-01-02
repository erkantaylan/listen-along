// "just now", "5m ago", "3h ago", "2d ago", then a date, in the page's language,
// and the locale dates are written in. Importable in Node (tests: English).
const i18n = (): Window['i18n'] | undefined => (typeof window === 'undefined' ? undefined : window.i18n);

/**
 * The locale for dates and times: the browser's own while it speaks the page's
 * language (en-GB keeps its 24 hours), else the page's language.
 */
export function dateLocale(): string | undefined {
  const lang = i18n()?.getLanguage?.();
  if (!lang) return undefined;
  const own = navigator.language || '';
  return own.toLowerCase().split('-')[0] === lang ? own : lang;
}

const STEPS: readonly [seconds: number, key: string, fallback: string][] = [
  [86400, 'time.daysAgo', '{n}d ago'],
  [3600, 'time.hoursAgo', '{n}h ago'],
  [60, 'time.minutesAgo', '{n}m ago'],
];
const MONTH_S = 30 * 86400;

export function relativeTime(ts: number | null | undefined, now = Date.now()): string {
  if (!ts || !Number.isFinite(ts)) return '';
  const s = Math.max(0, (now - ts) / 1000);
  if (s >= MONTH_S) return new Date(ts).toLocaleDateString(dateLocale());
  const say = (key: string, fallback: string, n = 0): string => {
    const text = i18n()?.t?.(key, { n });
    return (text && text !== key ? text : fallback).replace('{n}', String(n));
  };
  for (const [step, key, fallback] of STEPS) if (s >= step) return say(key, fallback, Math.floor(s / step));
  return say('time.justNow', 'just now');
}
