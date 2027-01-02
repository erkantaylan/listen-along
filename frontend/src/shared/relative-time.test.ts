import { afterEach, describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dateLocale, relativeTime } from './relative-time.ts';

const now = Date.UTC(2027, 0, 2, 12);
const g = globalThis as unknown as { window?: unknown };
const page = (language: string): void => {
  const words = (JSON.parse(readFileSync(new URL(`../../locales/${language}.json`, import.meta.url), 'utf8')) as { time: Record<string, string> }).time;
  g.window = { i18n: { getLanguage: () => language, t: (key: string, vars: { n: number }) => words[key.split('.')[1]].replace('{n}', String(vars.n)) } };
};
const all = (): string[] => [5, 5 * 60, 3 * 3600, 2 * 86400].map((s) => relativeTime(now - s * 1000, now));

describe('relative times', () => {
  afterEach(() => { delete g.window; });
  it('English, also without a page', () => {
    const english = ['just now', '5m ago', '3h ago', '2d ago'];
    assert.deepEqual(all(), english);
    page('en');
    assert.deepEqual(all(), english);
  });
  it('the page in Turkish: words and dates', () => {
    page('tr');
    assert.deepEqual(all(), ['az önce', '5 dk önce', '3 sa önce', '2 gün önce']);
    assert.equal(dateLocale(), 'tr');
    assert.equal(relativeTime(Date.UTC(2026, 2, 3, 12), now), '03.03.2026');
  });
  it('nothing for no time, and never the future', () => {
    assert.equal(relativeTime(null, now), '');
    assert.equal(relativeTime(NaN, now), '');
    assert.equal(relativeTime(now + 60_000, now), 'just now');
  });
});
