// Static checks on frontend/index.html and the locales: the library place's
// label, the language setting living on the profile page only, and the tab sets
// sharing one segmented-control style. (Moved from
// backend/src/frontend-settings-markup.test.js.)
import { describe, it } from 'node:test';
import assert from 'node:assert';
import fs from 'node:fs';
import path from 'node:path';

const FRONTEND = path.join(import.meta.dirname, '..');
const read = (f: string): string => fs.readFileSync(path.join(FRONTEND, f), 'utf8');
const locale = (lang: string) => JSON.parse(read(`locales/${lang}.json`));
const html = read('index.html');
// The markup of one top-level view, from its opening tag to the next view's.
const viewHtml = (id: string): string => {
  const start = html.indexOf(`<div id="${id}"`);
  assert.ok(start >= 0, id);
  const next = html.indexOf('<div id="', html.indexOf('\n  <!--', start));
  return html.slice(start, next > start ? next : undefined);
};

describe('frontend: Library & Downloads label', () => {
  it('both locales name the place', () => {
    assert.equal(locale('en').landing.library, 'Library & Downloads');
    assert.equal(locale('tr').landing.library, 'Kütüphane ve İndirmeler');
  });
  it('no default text or fallback keeps the old name', () => {
    for (const f of ['index.html', 'src/features/playlists/playlist.ts', 'src/app.ts']) assert.doesNotMatch(read(f), /Music library (&amp;|&) requests/, f);
    const bound = html.match(/<[^>]*data-i18n(-title|-aria-label)?="landing\.library"[^>]*>[^<]*/g) || [];
    assert.ok(bound.length >= 3, 'the sidebar (title and label) and the phone tab use the key');
    for (const el of bound) assert.match(el, /Library &amp; Downloads/, el);
  });
});

describe('frontend: language setting', () => {
  it('is one labelled select on the profile page, not on Home', () => {
    assert.equal(html.match(/id="language-selector"/g)?.length, 1);
    const profile = viewHtml('profile-view');
    assert.match(profile, /<label for="language-selector"[^>]*data-i18n="language\.select"/);
    assert.match(profile, /<select id="language-selector"[^>]*>\s*<option value="en"[^>]*>English<\/option>\s*<option value="tr"[^>]*>Türkçe<\/option>/);
    assert.doesNotMatch(viewHtml('landing-view'), /language-selector/);
  });
  it('both locales have the same language keys', () => {
    assert.deepEqual(Object.keys(locale('tr').language).sort(), Object.keys(locale('en').language).sort());
    assert.ok(locale('en').language.hint && locale('tr').language.hint);
  });
});

describe('frontend: tabs', () => {
  it('the sidebar filter is three chips: none pressed is everything, so there is no All', () => {
    assert.match(html, /<div id="plnav-chips" class="chips plnav-chips" role="group"/);
    assert.deepEqual([...html.matchAll(/class="chip chip-filter chip-sm" data-plnav-filter="(\w+)" aria-pressed="false"/g)].map((x) => x[1]), ['mine', 'public', 'private']);
    assert.doesNotMatch(html, /data-plnav-filter="all"/);
  });
  it('the library’s kind chips are one row everywhere, Albums among them', () => {
    const chips = read('src/features/library/library-chips.ts');
    assert.match(chips, /\['playlists', 'library', 'artists', 'albums', 'requests', 'downloads', 'broken'\]/);
    assert.equal((html.match(/data-library-chips/g) || []).length, 3, 'the library, Artists and the phone’s playlists page');
    assert.doesNotMatch(html, /libpage-tab"|role="tab"/);
    for (const lang of ['en', 'tr']) for (const k of ['tabRequests', 'tabDownloads', 'tabBroken', 'sections']) assert.ok(locale(lang).library[k], `${lang} library.${k}`);
  });
  it('the segmented control stays where every option must be seen', () => {
    assert.match(html, /<nav class="app-seg[^"]*profile-activity-tabs"/);
    assert.equal((html.match(/data-activity-tab="(uploaded|asked|fulfilled|workers)"/g) || []).length, 4);
    assert.match(html, /class="app-seg app-seg-fill sound-seg"/);
    assert.doesNotMatch(html, /nav-underline/);
  });
  it('the current tab is a tint, never an edge', () => {
    const css = read('theme.css');
    const rule = css.match(/\.app-seg > :is\(\.active, \[aria-pressed="true"\]\)[^{]*\{([^}]*)\}/);
    assert.ok(rule, 'current-tab rule');
    assert.match(rule[1], /background-color: var\(--app-accent-subtle\)/);
    assert.doesNotMatch(rule[1], /border|box-shadow|outline/);
    assert.doesNotMatch(css, /\.app-seg[^{]*::?(before|after)/);
  });
});

describe('frontend: the shell top bar and the playlist header', () => {
  const css = read('app.css');
  it('the search field is one top bar outside every view, before the views in the tab order', () => {
    const form = html.match(/<form id="app-search"[^>]*>/);
    assert.ok(form, 'form');
    assert.match(form[0], /role="search"/);
    assert.equal((html.match(/id="app-search-input"/g) || []).length, 1);
    const at = html.indexOf('<form id="app-search"');
    assert.ok(at < html.indexOf('<div id="search-view"') && at < html.indexOf('<div id="landing-view"'), 'before the views');
    for (const id of ['search-view', 'landing-view', 'playlist-view', 'profile-view']) assert.doesNotMatch(viewHtml(id), /id="app-search"/, id);
    assert.doesNotMatch(read('src/features/search/search.ts'), /\.prepend\(bar\)|is-stuck/, 'never moved into a page');
  });
  it('the side columns are full height; the page column starts under it (--app-top), field centred in that column, no rule or accent edge', () => {
    for (const sel of ['body.has-plnav .app-sidebar {', 'body.has-social .social-rail {', 'body.has-social:not(.social-collapsed) .social-panel {']) {
      const rule = css.slice(css.indexOf(sel), css.indexOf('}', css.indexOf(sel)));
      assert.match(rule, /top: var\(--app-gap\)/, sel);
      assert.doesNotMatch(rule, /--app-top/, sel);
    }
    assert.match(css, /\.library-page \{[^}]*inset: var\(--app-top\)/);
    assert.match(css, /body\.has-plnav \.view \{[^}]*margin: var\(--app-top\)/);
    const bar = css.match(/body\.has-topbar \.app-search \{([^}]*)\}/);
    assert.ok(bar, 'top bar rule');
    assert.match(bar[1], /justify-content: center/);
    assert.match(bar[1], /padding: var\(--app-gap\)/);
    // It spans the page column: between the sidebar and the chat column (or its rail).
    assert.match(bar[1], /left: 0/);
    assert.match(bar[1], /right: var\(--app-social-inset, 0px\)/);
    assert.match(css, /body\.has-plnav\.has-topbar \.app-search \{ left: var\(--app-sidebar-width\); \}/);
    assert.doesNotMatch(bar[1], /border|box-shadow/);
  });
  it('the playlist page: a sticky bar, the header with its facts, one action row with the list tools at its end, then the list', () => {
    const playlist = viewHtml('playlist-view');
    assert.doesNotMatch(playlist, /browse-library-btn|class="playlist-stats"|queue-toolbar|clear-queue-btn|download-queue-btn/);
    const order = ['class="page-bar"', 'class="page-head"', 'class="page-actions"', 'id="queue-tools"', 'id="queue-head"', 'id="queue-list"'].map((s) => playlist.indexOf(s));
    assert.ok(order.every((at) => at > 0), 'every part is there');
    assert.deepEqual(order, [...order].sort((a, b) => a - b));
    assert.match(playlist, /id="playlist-meta-text"[^>]*>.*id="playlist-owner".*id="playlist-stats".*id="user-count"/);
    assert.equal((playlist.match(/class="btn-play"/g) || []).length, 1, 'one accent button');
    const actions = playlist.slice(order[2], order[3]);
    for (const id of ['playlist-play', 'playlist-shuffle', 'add-songs-btn', 'pin-btn', 'share-btn', 'playlist-menu-btn', 'edit-queue-btn']) assert.match(actions, new RegExp(`id="${id}"`), id);
    for (const lang of ['en', 'tr']) {
      const l = locale(lang);
      for (const k of ['openLibrary', 'musicLibrary']) assert.equal(l.search[k], undefined, `${lang} search.${k}`);
      for (const k of ['empty', 'emptyReadOnly', 'searchLabel']) assert.ok(l.queue[k], `${lang} queue.${k}`);
      for (const k of ['custom', 'title', 'artist', 'addedBy', 'addedAt', 'duration']) assert.ok(l.sort[k], `${lang} sort.${k}`);
      assert.ok(l.playlist.addSongs);
    }
  });
  it('both locales have the same strings', () => {
    const keys = (o: Record<string, unknown>, at = ''): string[] => Object.entries(o).flatMap(([k, v]) => (v && typeof v === 'object' ? keys(v as Record<string, unknown>, `${at}${k}.`) : [`${at}${k}`]));
    assert.deepEqual(keys(locale('tr')).sort(), keys(locale('en')).sort());
  });
  it('the library is as wide as the page panel', () => {
    assert.match(css, /\.libpage-container \{ max-width: none;/);
    assert.doesNotMatch(css, /\.libpage-header > \.container \{ max-width: 56rem/);
  });
});

// No accent edges: nothing in our CSS may put a bar on one side of anything.
describe('frontend: no one-sided edges', () => {
  const ALLOWED: string[] = [];
  const edges = (css: string): string[] => {
    const plain = css.replace(/\/\*[\s\S]*?\*\//g, '');
    return [
      ...(plain.match(/border-(left|inline-start|inline-end)(-width|-color|-style)?:[^;}]*/g) || []),
      ...(plain.match(/box-shadow:[^;}]*\binset\b[^;}]*/g) || []),
    ].map((d) => d.trim()).filter((d) => !/:\s*(0|none)$/.test(d));
  };
  for (const f of ['theme.css', 'app.css']) {
    it(`${f} has no border-left, border-inline-start or inset shadow`, () => {
      assert.deepEqual(edges(read(f)).filter((d) => !ALLOWED.includes(d)), []);
    });
  }
  it('the check itself finds one', () => {
    assert.deepEqual(edges('a { border-left: 3px solid red; } b { box-shadow: inset 2px 0 0 red; }'), ['border-left: 3px solid red', 'box-shadow: inset 2px 0 0 red']);
  });
});

describe('frontend: the font', () => {
  it('is self-hosted, with its licence', () => {
    const css = read('theme.css');
    const files = [...css.matchAll(/url\("(\/vendor\/figtree-[^"]+)"\)/g)].map((m) => m[1]);
    assert.equal(files.length, 2);
    for (const f of files) assert.ok(fs.existsSync(path.join(FRONTEND, f)), f);
    assert.ok(fs.existsSync(path.join(FRONTEND, 'vendor/figtree-5.2.10/LICENSE')));
    assert.doesNotMatch(css + read('app.css') + html, /fonts\.(googleapis|gstatic)\.com/);
  });
});

describe('frontend: GitHub link in the sidebar', () => {
  const head = (() => {
    const start = html.indexOf('class="d-flex align-items-center gap-1 plnav-head"');
    assert.ok(start >= 0, 'sidebar head');
    return html.slice(start, html.indexOf('</div>', start));
  })();
  it('is a real new-tab link in the top panel head, next to profile and the toggle', () => {
    const link = head.match(/<a id="plnav-github"[^>]*>/);
    assert.ok(link, 'link in the head');
    assert.match(link[0], /href="https:\/\/github\.com\/erkantaylan\/listen-along"/);
    assert.match(link[0], /target="_blank"/);
    assert.match(link[0], /rel="noopener"/);
    assert.match(link[0], /class="btn-text theme-secondary btn-icon[^"]*"/);
    assert.match(link[0], /data-i18n-aria-label="appMeta\.source"/);
    assert.ok(head.indexOf('plnav-github') < head.indexOf('plnav-profile') && head.indexOf('plnav-profile') < head.indexOf('plnav-toggle'));
  });
  it('keeps the About card link and has a name in both locales', () => {
    assert.match(viewHtml('profile-view'), /href="https:\/\/github\.com\/erkantaylan\/listen-along"/);
    assert.ok(locale('en').appMeta.source && locale('tr').appMeta.source);
  });
});

describe('frontend: the page is well formed', () => {
  it('no id twice', () => {
    const ids = [...html.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]);
    assert.deepEqual(ids.filter((id, i) => ids.indexOf(id) !== i), []);
  });
});
