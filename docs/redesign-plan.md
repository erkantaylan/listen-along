# Redesign build plan

The spec is `DESIGN.md` (section numbers below are its). Two engineers build in parallel: one web, one Android. Neither needs the
other. The shared contract is: the token table (2), type and font files (3), sizes (4, 5.1), chip and menu order (5.4, 5.7), the queue rules (5.11), the recents rules (6.2)
and the album key (9.7). Changing one of those means changing `DESIGN.md` first.

Each item is a commit (or a few) that leaves the app working. Stop after any phase and the result is shippable.

## What was weak

Seen at 1440, 1024 and 390px on the web and on a 1080x2400 emulator, with 420 songs, 13 playlists, long and Turkish titles.

1. **No queue anywhere.** You cannot see or change what plays next; web shuffle picks at random, so it could not even be shown.
2. **Lists without tools.** A playlist sorts only by date on the web, its filter ignores the artist's spelling (no Turkish folding), and sorting does not change what plays. On Android a playlist of 320 songs has no search and no sort. Artist pages have neither on the web and do not exist on Android.
3. **Library in pages of 20** on the web, 21 pages for 420 songs; playing one queues that page only. On Android Play and Shuffle take only the 100 rows loaded, while the title says 420.
4. **Phone web**: five unlabelled icons on top, a ☰ with the same places again, an empty player bar always on screen, no full player, page content showing under the bar, and library rows three lines tall with four buttons.
5. **Android has no Home, no search page and no way to add songs from inside a playlist**; the tabs are Library, Playlists, On device, Settings.
6. **Hierarchy**: every list is a bordered table with rules between rows, so nothing stands out; page titles are 18px; Radio is the loudest thing in the sidebar on every page.
7. **Colour**: blue-grey surfaces and one blue for everything: selection, links, play, unread, other people.
8. **Density**: at 1024px Home's tiles show "Sab…", "Lat…", because hidden buttons keep their space; Activity is two lines tall under People and Chat.
9. Most rows show the same grey box as a cover.

## Ground rules for both

- No accent edges; no Spotify green or icons; dark only.
- Strings: web in `en.json` and `tr.json`; Android English.
- Pure rules go in their own tested module. Existing rule modules and their tests stay; change a test only where this plan says so.
- No pushes, tags or releases as part of this work.

---

## Web

Verify each item with `npm run typecheck`, `npm run build`, `npm test`, and screenshots at 1440, 1160, 1024, 768, 390 and 320px, in `tr` too. `make up` from the worktree gives a seeded server on port 3100.

### Phase 1: look

| # | Work | Files |
| --- | --- | --- |
| W1 | Font and tokens: `@font-face`, every `--app-*` and `--bs-*` value, radii, type sizes, buttons, inputs, badges, toasts, dialogs, menus | `theme.css`, `vendor/figtree-5.2.10/`, `index.html`, `changelog.html`, `manifest.json` |
| W2 | Chips and ghost toggles; rows without outlines and dividers; colour placeholders by artist; `mqdefault` covers | `theme.css`, `app.css`, new `shared/covers.ts` (pure: `songCover(song, size)`, tested), `queue.ts`, `radio.ts`, `artist-page.ts`, `library.ts`, `search.ts`, `jobs.ts` |
| W3 | Page header, action row, sticky bar, `list-tools.ts` | `index.html`, `app.css`, new `shared/list-tools.ts`, `shared/song-sort.ts` (pure, tested), `queue.ts`, `radio.ts`, `artist-page.ts`, `artists.ts` |

### Phase 2: lists and queue

| # | Work | Files |
| --- | --- | --- |
| W4 | Playlist: sort by every column and direction, folded search over title, artist, added by; play in the shown order. Stored per playlist (`listen-playlistSort`, last 50); old `listen-queueSort` `newest` / `oldest` read as Date added. While a sorted playlist is the player's context, a live `queue:update` is sorted the same way before `player.updateQueue`; edit mode always shows the custom order | `queue.ts`, `queue-edit.ts`, `app.ts`, `state.ts` |
| W5 | Shuffle as an order and the hand-added queue (rules 5.11). New pure `player/up-next.ts`: `{ contextOrder, contextIndex, manual }` with `next`, `previous`, `add`, `playNext`, `move`, `remove`, `reconcile`, `upcoming`. `player.ts` uses it in `next`, `previous`, `playIndex`, `setContext`, `updateQueue`, `replaceQueue`, and emits `'upnext'`. `nextIndex` / `previousIndex` stay for the unshuffled walk | `player/up-next.ts` + test, `player.ts`, `player-queue.ts`, `playback.ts`, `player-bar.ts` |
| W6 | Right panel tabs, the Queue tab, its rail button, the bar's Queue button, drag in the queue | `index.html`, `app.css`, `social.ts`, new `player/queue-panel.ts` |
| W7 | Song and playlist menus in the new order, Play next, Add to queue, Go to artist / album; artist links | `song-reports.ts`, `song-menu-rules.ts` + test, `playlist-actions.ts`, new `artists/artist-links.ts` (pure, tested) |
| W8 | Library as one list; play the whole result; `?page=` scrolls | `library.ts`, `virtual-list.ts` (only if a source needs "not loaded yet"), `router.ts` |

### Phase 3: navigation and discovery

| # | Work | Files |
| --- | --- | --- |
| W9 | Phones: bottom tab bar, mini player, full player with queue, Library chips, playlists as a page, no ☰ | `index.html`, `app.css`, `sidebar.ts`, `player-bar.ts`, new `player/full-player.ts`, `router.ts` (history state), `layout-rules.ts` unchanged |
| W10 | Recents; Home; remove the "Back to your last playlist?" prompt | new `shared/recents.ts` (pure part tested), `playlist.ts`, `app.ts`, `social.ts` (Friends listening), `sidebar.ts` and `playlist-filter.ts` (Recently played sort, chips without All) |
| W11 | Search: chips, recent searches, browse | `search.ts`, `search-rules.ts` |
| W12 | Albums | new `library/albums.ts`, `library/album-rules.ts` + test, `router.ts` + test |
| W13 | Profile, app page, login, pending, dashboard, changelog pass | `index.html`, `app.css`, `dashboard*.ts` |
| W14 | `CHANGELOG.md`, `CLAUDE.md` (the lines on UI, search, sidebar, phone navigation, people panel) | docs |

**Backend**: nothing is required. One existing fault worth a small fix in W13: dashboard ▸ Users shows a blank name for accounts without a `username`, because `/api/dashboard/users` does not select a name. Add `COALESCE(display_name, name) AS name` to that SELECT (`app/adminRoutes.ts`); the page already reads `name`.

**Tests to change on purpose** in `frontend/src/markup.test.ts`: the sidebar filter (three chips, no `.app-seg`), the library tabs (chips, plus `albums`), and "header, then one toolbar" on the playlist page. `playlist-filter.test.ts`, `router.test.ts` gain cases. The top-bar, side-column, GitHub-link, language and "never an edge" tests must pass as they are, and a new one should check every `border-left`, `border-inline-start` and inset `box-shadow` in both CSS files against an empty allow list.

### Must not regress (web)

- **Player**: one `<audio>`; one tab at a time; `setEndHook`, `setStartAt`, `setSkip`, `setRefill`, `setDriver` keep their meaning. Order at a song's end: end hook → driver → repeat one → hand-added → context → refill. Repeat default `all`; Radio and search repeat rules (`contextRepeat`); Previous restarts after 3s.
- **Listen along**: any own action ends it; a follower gets the song only, never the playlist; followers see no queue and cannot add to it.
- **Privacy**: a hand-added song reports no context. Recents never show the name of a playlist the viewer cannot see now. `/api/playlists` is the only source of playlist names.
- **Failures**: three in a row stop; greyed songs are skipped; automatic reports go through the existing filter. A 5xx keeps what is on screen.
- **Live**: `queue:update` mid-drag waits; someone else's edit keeps the scroll place; focus survives re-render; `library:updated` details and replaced; `playlists:changed`.
- **Search**: target rules (`startTarget`, `keepTarget`), duplicate question, IME safety, 30/min YouTube lookups only on request, links.
- **Shell**: widths, rail, drag handles and `resolveColumns`; page column never under 416px; document scroll on touch; safe areas; `--app-player-height` is right with and without the tab bar, and when the strip shows.
- Windowed lists only: 2,000-song playlists, Radio, library and queue keep about 40 rows in the DOM. Row height is fixed.
- Old tabs: no lazy imports; all new modules are imported from `app.ts`.
- Strings escaped everywhere, recents and album names included.

---

## Android

Verify with `./gradlew :app:testDebugUnitTest` and screenshots on the emulator, always with the serial named: `ANDROID_SERIAL=emulator-5554 ./dev.sh --stub`, `adb -s emulator-5554 …`. **Never a bare `adb`, `installDebug` or `dev.sh`: a real phone may be attached.** Font scale 1.3 and 2.0, and airplane mode, for every screen.

First extend `tools/stub_server.py`, since it lacks what the new screens call: `sort=relevance`, `/api/artists`, `/api/artists/:key/songs`, `/api/stations/all` and `/songs`, `PUT|DELETE /api/playlists/:id/pin` with `pinnedByMe` / `pinnedAt`, `added_at` on playlist songs, an album on some samples, `mqdefault.jpg`, and `--many N` for a long library. The shapes are in `frontend/src/shared/types.ts`. Against the real dev server (`make up`, port 3100, `adb -s emulator-5554 reverse tcp:3100 tcp:3100`, a session from the dev sign-in) all of them answer 200 to the app's session today.

### Phase 1: look

| # | Work | Files |
| --- | --- | --- |
| A1 | Font, `Palette`, `Dimens`, `TextSizes`, typography, Material mapping | `res/font/figtree.ttf`, `designsystem/Theme.kt`, `PlaylistCover.kt` (colours only) |
| A2 | Components: kind and filter chips, song row, `PageHeader`, `ListTools`, tile, card, shelf, skeletons, one song sheet for ⋮ and long-press; placeholders by artist | `designsystem/Components.kt`, `Controls.kt`, `Icons.kt`, `core/ui/SongRows.kt`, `SongMenu.kt`, `SongArt.kt`, `model/CoverArt.kt` |

### Phase 2: navigation and lists

| # | Work | Files |
| --- | --- | --- |
| A3 | Three tabs, Library with kind chips, Settings behind the gear, update card on Home | `app/Routes.kt`, `AppUi.kt`, `AppShell.kt`, `AppViewModel.kt`, `AppViewModels.kt`, `feature/library`, `playlists`, `downloads`, `settings` |
| A4 | Search and sort in playlist, songs, downloads; `core/domain/ListRules.kt` (fold, match, sort; the web's fixtures). Play and Shuffle take the whole library result: start with the loaded rows, then append the rest | `PlaylistViewModel/Screen`, `LibraryViewModel/Screen`, `OnDeviceViewModel/Screen`, `model/Models.kt` (`added_at`, `pinnedByMe`, `pinnedAt`), `PlayLauncher.kt`, `OfflineLibrary.kt` |
| A5 | Artists, artist page, Go to artist | `ListenAlongApi.kt`, `LibraryClient.kt`, new `data/ArtistRepository.kt` (saved per server and account), new `feature/artists` |
| A6 | Search tab | new `feature/search`, `core/domain/SearchRules.kt` (ports `rankArtists`, `rankPlaylists`), `SortOrder.RELEVANCE` |
| A7 | Add songs in a playlist; Add to playlist as a searchable sheet. Undo needs the new entry's id: the add answer already has `results[].entry_id` and `status`, the model does not read them yet | `feature/playlists`, `model/Models.kt` (`AddSongsResult.results`) |

### Phase 3: queue and discovery

| # | Work | Files |
| --- | --- | --- |
| A8 | Queue: `NowPlaying` is joined by `upcoming`, built by walking `timeline.getNextWindowIndex` with shuffle; add, move, remove, clear, jump through the controller; hand-added items carry an extra. With shuffle on, the **service** puts added items right after the current one by setting a `ShuffleOrder.DefaultShuffleOrder(order, seed)` on the ExoPlayer (a controller cannot); the order is a pure, tested function. Check early that the controller's timeline carries the shuffled order; if not, publish it through the session extras | `player/PlayerConnection.kt`, `PlaybackService.kt`, `MediaItems.kt`, new `player/QueueRules.kt`, `feature/player` |
| A9 | Full player and mini player | `feature/player/PlayerUi.kt` |
| A10 | Recents, Home, pins | new `data/RecentsStore.kt`, new `feature/home`, `PlaylistRepository.kt` |
| A11 | Radio, then Albums | new `data/StationRepository.kt`, `domain/RadioOrder.kt`, `AlbumRules.kt`, `feature/radio`, `feature/albums` |
| A12 | README: "What it does", Architecture, Design; the web's `/app` page quotes Settings labels, so list any that changed for the web engineer | `android/README.md` |

### Must not regress (Android)

- Only endpoints that exist today. A 404 on a new one hides its section. Unknown JSON fields are ignored, new ones optional.
- **Sign-in**: only a 401 `SESSION_ENDED` signs out. Redirects, PKCE and the encrypted store are untouched.
- **Downloads and playlist sync**: `PlaylistSyncPlanner`, the `manual` flag, the 24-hour guard, per server and account records, two at a time, Wi-Fi and storage rules. None of this changes; only its screens move.
- **Offline**: validated network plus the one-minute rule; streamed entries are skipped; saved playlists are read-only; reports are disabled. New screens show saved data or hide.
- **Player**: a 404 skips, a 5xx means offline; previous / next only in the session (no seek ±); notification opens the full player; audio focus and becoming noisy. Hand-added songs follow the same local-or-stream choice (`PlayQueue.sourceFor`).
- **Android Auto**: `CarTree` ids, browsing, search and covers are unchanged, and the phone's queue edits show up in the car by themselves.
- **Edit mode**: one move per drag, Undo before sending, TalkBack Move up / down, no edits from a saved copy. Sorting never changes the server's order.
- Back: sheet → search field → page → tab root → Home → leave. Each tab keeps its stack; the full player is an overlay, not a destination.
- Architecture rules in the README (feature → core only, one network interface, view models with fakes in tests).
- Release build: R8 keeps the new serializable classes; run one minified build against the stub with `--central-sessions`.
