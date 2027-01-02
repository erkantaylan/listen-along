# listen-along design guide

The spec for the web app (`frontend/`) and the Android app (`android/`). Both are built from this file, so a
name, a colour, a size or an order given here is the same on both unless it says otherwise. What to build first is in
`docs/redesign-plan.md`. Parts marked **NEW** did not exist before the redesign and say where their data comes from;
everything else describes behaviour that exists and must keep working.

## 1. Principles

1. **The list is the product.** Songs, playlists, artists and the queue are rows. Every list that can be longer than a
   screen has the same three tools in the same place: search, sort, and filter chips where there is something to filter.
2. **What you see is what you hear.** Playing a row plays the list in the order on screen, from that row. The queue
   shows exactly what comes next, shuffle included.
3. **Apricot is you, sky is other people.** The logo is two people's lines meeting, one orange, one blue. Accent
   (apricot) marks your selection, your playback, your main action. Together (sky) marks anyone else: listening along, a
   friend's song, unread chat. Never swap them, never use either as decoration.
4. **One row, one menu.** A song looks and behaves the same in a playlist, the library, search, an artist page and the
   queue, and its menu has the same items in the same order.
5. **Quiet chrome.** No boxes around lists, no rules between rows, no bordered pills for facts. Space, type weight and
   the row's own hover fill do the work. Outlines are for things you type into and for cards that hold a form.
6. **No accent edges, anywhere, on either platform.** Never a coloured or thicker bar on one side of anything: not with
   `border-left`, an inset `box-shadow`, a pseudo-element, a gradient, or a Material component with an indicator (`TabRow`,
   `NavigationBar`). Selected, current and playing are a **background tint**. Full uniform outlines, plain dividers and
   the focus ring are fine.
7. **Spotify's conventions, not its brand.** Same places for things (queue, filter in a playlist, sort headers, long-press menu);
   no green, no copied icons, no full-bleed cover art, no embedded video.
8. **Dark only.** No light mode, no `light-dark()`, no toggle.

## 2. Colour

Warm ink surfaces (brown-black, hue about 15-20°) instead of blue-grey, with text in warm off-white. Measured with the
WCAG 2.x formula and rounded down. AA needs 4.5:1 for text and 3:1 for parts that identify a control or a state. A new
colour goes into this table with its ratios, and into both `theme.css` and `Theme.kt`.

| Role | CSS variable | Hex | Compose `Palette` | Contrast (WCAG 2.x ratio against…) |
| --- | --- | --- | --- | --- |
| **Surfaces** | | | | |
| Page, behind everything; the whole page on phones | `--app-page-bg` | `#110d0b` | `page` |  |
| Surface: shell panels | `--app-surface` | `#1f1917` | `surface` | 1.11 page (decorative) |
| Raised: player bar, tiles, cards in a page | `--app-raised` | `#2a2220` | `raised` | 1.11 surface, 1.24 page (decorative) |
| Overlay: menus, sheets, dialogs, toasts | `--app-overlay` | `#352b28` | `overlay` | 1.26 surface (decorative) |
| Input well | `--app-field-bg` | `#191412` | `field` |  |
| Row hover | `--app-hover` = `--bs-bg-1` | `#2b2320` | `hover` | 1.12 surface |
| Row pressed; drag-lifted row | `--app-pressed` = `--bs-bg-2` | `#382e2a` | `pressed` | 1.31 surface |
| Hover / pressed on an overlay (menu items) | `--app-overlay-hover` (new) | `#43372f` | `overlayHover` | text 9.96 |
| Tonal fill: secondary buttons, idle chips | `--app-btn-tonal` | `#40342f` | `tonal` | text 10.39 |
| Tonal hover; range track | `--app-btn-tonal-hover` | `#4d3f39` | `tonalHover` | text 8.72 |
| Tonal pressed | `--bs-bg-3` | `#463933` | `bg3` | text 9.61 |
| Ghost pressed on the player bar | `--bs-bg-4` | `#584942` | `bg4` | text 7.43 |
| **Text** | | | | |
| Primary | `--app-text` | `#f6ede8` | `fg` | 16.75 page, 15.04 surface, 13.49 raised, 11.91 overlay, 11.13 accentSubtle |
| Secondary; icon buttons | `--app-text-secondary` | `#d6c8c0` | `fg2` | 10.64 surface, 9.55 raised, 8.43 overlay |
| Muted: meta lines, times, hints | `--app-text-muted` | `#b3a39a` | `fg3` | 7.93 page, 7.12 surface, 6.39 raised, 5.64 overlay, 5.27 accentSubtle, 5.41 pressed |
| Faint: placeholders in a well, disabled, drag handles. Never text on overlay, pressed or a tint | `--app-text-faint` | `#9a8a81` | `fg4` | 5.50 field, 5.82 page, 5.22 surface, 4.69 raised, 4.14 overlay |
| **Borders** | | | | |
| Subtle: the one rule under a table head, dividers inside menus | `--app-border-subtle` | `#342a26` | `borderSubtle` | 1.24 surface (decorative) |
| Default: outline of form cards and alerts | `--app-border` | `#4a3d37` | `border` | 1.66 surface (decorative) |
| Strong: inputs, outline buttons, filter chips, overlay edge | `--app-border-strong` | `#8b7a70` | `borderStrong` | 4.44 field, 4.22 surface, 3.79 raised, 3.34 overlay |
| Strong hovered; radios and checkboxes | `--app-border-hover` | `#a8968b` | `borderHover` | 6.11 surface, 4.84 overlay |
| **Accent: you** (apricot, from the logo's orange arm) | | | | |
| Fill: play button, primary button, seek and volume fill, switch on | `--app-accent` | `#f2a17c` | `accent` | 9.35 page, 8.40 surface, 7.53 raised, 6.65 overlay |
| Fill hovered | `--app-accent-hover` | `#f8b798` | `accentHover` | on-accent 10.28 |
| Fill pressed | `--app-accent-pressed` | `#e08b64` | `accentPressed` | on-accent 6.77 |
| On the accent, the chosen chip and the warning fill | `--app-on-accent` | `#2a1208` | `onAccent` | 8.55 accent, 12.59 chosen chip, 9.18 warningSolid |
| Accent text: links, toggled icons, current tab | `--app-accent-text` | `#f7b394` | `accentFg` | 10.89 page, 9.77 surface, 8.77 raised, 7.74 overlay, 7.23 accentSubtle |
| Strong: title of the playing / selected row; fill of the chosen chip | `--app-accent-text-strong` | `#ffd0b8` | `accentFgStrong` | 12.37 surface, 9.15 accentSubtle, 8.55 tonal |
| Tint: selected, current, playing | `--app-accent-subtle` | `#472b20` | `accentSubtle` | 1.35 surface, 1.19 hover (title colour and weight carry the state too) |
| Accent outline: drop target, chosen preset | `--app-accent-border` | `#b3714f` | `accentBorder` | 4.45 surface, 3.29 accentSubtle |
| Focus ring | `--app-focus` | `#ffe2d3` | `focus` | 15.71 page, 14.11 surface, 11.17 overlay; the 2px gap separates it from an accent fill |
| **Together: other people** (sky, from the logo's blue arm) | | | | |
| Text and icons: listening along, a friend's now-playing, unread | `--app-together` (new) = `--app-info` | `#9cbff5` | `together` (new) = `info` | 10.29 page, 9.24 surface, 8.29 raised, 7.32 overlay, 6.96 togetherSubtle |
| Fill, white text | `--app-together-solid` = `--app-info-solid` | `#3a68ae` | `togetherSolid` = `infoSolid` | white 5.56 |
| Tint | `--app-together-subtle` = `--app-info-subtle` | `#22314a` | `togetherSubtle` = `infoSubtle` | text 11.32, muted 5.36 |
| Outline | `--app-together-border` = `--app-info-border` | `#5c80ba` | `togetherBorder` = `infoBorder` | 4.34 surface |
| **Status** | | | | |
| Danger text and icon | `--app-danger` | `#ff9aa2` | `danger` | 8.59 surface, 6.80 overlay, 6.74 dangerSubtle |
| Danger fill, white text | `--app-danger-solid` | `#c73b4c` | `dangerSolid` | white 5.05 |
| Danger tint | `--app-danger-subtle` | `#4c2026` | `dangerSubtle` | text 11.80 |
| Danger outline | `--app-danger-border` | `#bd5f69` | `dangerBorder` | 4.13 surface, 3.27 overlay |
| Success text and icon | `--app-success` | `#8fd3a0` | `success` | 9.91 surface, 7.85 overlay, 7.07 successSubtle |
| Success fill, white text | `--app-success-solid` | `#2a7a45` | `successSolid` | white 5.29 |
| Success tint | `--app-success-subtle` | `#1f3a29` | `successSubtle` | text 10.73 |
| Success outline | `--app-success-border` | `#559a6a` | `successBorder` | 5.13 surface, 4.06 overlay |
| Warning text and icon | `--app-warning` | `#ebcb62` | `warning` | 10.95 surface, 8.67 overlay, 7.60 warningSubtle |
| Warning fill, dark text | `--app-warning-solid` | `#ddb73e` | `warningSolid` | on-accent 9.18 |
| Warning tint | `--app-warning-subtle` | `#40351a` | `warningSubtle` | text 10.44 |
| Warning outline | `--app-warning-border` | `#9c853b` | `warningBorder` | 4.82 surface, 3.81 overlay |
| Danger button pressed | `--bs-danger-bg-muted` | `#632a32` | `dangerMuted` | danger 5.44 |
| **Placeholder covers** (`text` on each) | | | | |
| Cover 1, rust | `--app-cover-1` | `#8f4a30` | `cover1` | 5.70 |
| Cover 2, violet | `--app-cover-2` | `#6d4f94` | `cover2` | 5.69 |
| Cover 3, teal | `--app-cover-3` | `#2c6c6b` | `cover3` | 5.25 |
| Cover 4, ochre | `--app-cover-4` | `#7a5b1e` | `cover4` | 5.44 |
| Cover 5, raspberry | `--app-cover-5` | `#8f4060` | `cover5` | 5.92 |
| Cover 6, moss | `--app-cover-6` | `#4b6936` | `cover6` | 5.39 |

- **CSS**: `--app-*` names are unchanged, so existing rules pick up the new values; the mapping of Bootstrap's `--bs-*`
  onto them in `theme.css` stays. The `theme-color` meta tag, `manifest.json` and the `changelog.html` head use `#110d0b`.
- **Compose**: `Palette` keeps its names. `info*` are kept as aliases of `together*`. Material 3 roles: `background`,
  `surfaceContainerLowest`, `surfaceDim` = page; `surface`, `surfaceContainerLow`, `surfaceContainer` = surface;
  `surfaceContainerHigh`, `surfaceVariant` = raised; `surfaceContainerHighest`, `surfaceBright` = overlay; `primary` / `onPrimary` =
  accent / onAccent; `primaryContainer` / `onPrimaryContainer` = accentSubtle / accentFg; `secondaryContainer` = tonal; `tertiary` =
  together; `onSurface` = fg; `onSurfaceVariant` = fg3; `outline` = borderStrong; `outlineVariant` = borderSubtle; `error` = danger;
  `errorContainer` = dangerSubtle; `scrim` = backdrop.
- **Backdrop** behind dialogs and sheets: black at 60% (`--app-backdrop: rgb(0 0 0 / .6)`, `Palette.backdrop = 0x99000000`).
- Literal colours are not used in rules or composables. One exception: the white quiet zone behind the QR code.

### State fills

| State | Fill | Also |
| --- | --- | --- |
| Hover (mouse) | `hover`; on an overlay `overlayHover` | icon buttons brighten to `text` |
| Pressed | `pressed`; on an overlay `overlayHover` | |
| Selected, current page, chosen row | `accentSubtle` | title `accentStrong`, weight 600 |
| Playing | `accentSubtle` | the same, plus the equaliser in place of `#` (web table) or before the title |
| Someone else is on it | none | text and icon in `together` |
| Focused (keyboard) | none | 2px `focus` ring, 2px gap; inset -2px inside rows, chips and menus |
| Disabled | `hover` | text `faint`, 70% opacity; never a live colour |

### Covers

- **Playlists** are initials on a cover colour: `playlistInitials` + `playlistCoverIndex(id)` on the web, `PlaylistCover` on Android.
  Same id, same index, same colour on both. The functions and their fixtures do not change, only the six colours do.
- **Songs** show the YouTube thumbnail, cropped to a square with `object-fit: cover` / `ContentScale.Crop`. Use
  `mqdefault.jpg` (16:9, no black bars) for anything drawn at 40px or more; `default.jpg` and `hqdefault.jpg` are 4:3 with bars burnt in.
  The Android saved cover (`CoverStore`) may stay `hqdefault`, drawn with 1.34x zoom so the bars fall outside.
- **A song without a thumbnail** (**NEW**, no data needed): a music note at 70% `text` on `cover-N`, where N =
  `playlistCoverIndex(foldText(artist))`, or `raised` when the artist is unknown. The same artist always has the same colour. The same while
  an image loads and when it fails. It replaces the grey box that fills most lists today.
- **Artists** are the newest song's thumbnail in a circle, else the artist's initials on their cover colour.

## 3. Type

**Figtree** (SIL OFL 1.1), one variable file, weights 300-900, on both platforms: a warm geometric sans with the full Turkish alphabet
(checked: ğĞşŞıİçÇöÖüÜ âîû). Digits are tabular with `tnum`. It is self-hosted; nothing loads from a CDN.

| Platform | File | Source | SHA-256 |
| --- | --- | --- | --- |
| Web | `frontend/vendor/figtree-5.2.10/figtree-latin-wght-normal.woff2` (20 KB) | npm `@fontsource-variable/figtree@5.2.10`, `files/` | `4ba7d3d096695818fe0686be4f1e82c6b05134e18a22260336130335027462dd` |
| Web | `frontend/vendor/figtree-5.2.10/figtree-latin-ext-wght-normal.woff2` (10 KB) | same | `bf7828e2c258cffcfa50a048ee388a36b95bc16b452e8d36fa797635dbe15965` |
| Android | `android/app/src/main/res/font/figtree.ttf` | `github.com/google/fonts`, `ofl/figtree/Figtree[wght].ttf` | `26ad3db9b31ff7dde67a91ff515d022d2f495cd506590699cf264f0bfe6fb714` |

Ship the `LICENSE` / `OFL.txt` next to each. Web: two `@font-face` rules with the package's `unicode-range`s, `font-display: swap`, a
`preload` for the latin file, fallback `system-ui, sans-serif`. Android: `FontFamily` of `Font(R.font.figtree, weight,
variationSettings = FontVariation.Settings(FontVariation.weight(n)))` for 400, 500, 600, 700, 800 (minSdk 26 supports it).
Monospace stays the system's.

| Style | Web | Android | Weight | Line height | Use |
| --- | --- | --- | --- | --- | --- |
| Display | 2rem (1.75rem under 576px) | 28sp | 800, -0.02em | 1.15 | page title: a playlist's, artist's or page's name |
| Heading | 1.25rem | 20sp | 700, -0.01em | 1.25 | section and shelf headings, full player title |
| Title | 1rem | 16sp | 600 | 1.35 | dialog and panel titles, collapsed page title |
| Row | 0.9375rem | 15sp | 500 (600 selected / playing) | 1.35 | row titles, buttons, menu items, inputs (16px on touch, or iOS zooms) |
| Meta | 0.8125rem | 13sp | 400 | 1.4 | second lines, table cells, chips (weight 500) |
| Small | 0.75rem | 12sp | 500 | 1.35 | badges, tab labels, times, table head |

Nothing is smaller than 12. Times, counts and table numbers use `font-variant-numeric: tabular-nums` / `fontFeatureSettings = "tnum"`.
Titles take one line with an ellipsis in rows and two lines on cards and tiles. The full text is always in `title` (web) or readable by opening the item.
No upper-case headings (Turkish İ/I breaks with `text-transform`): section labels are Meta, weight 600, `muted`, sentence case.

## 4. Space, shape, depth, motion

| Token | Web | Android | Use |
| --- | --- | --- | --- |
| Space steps | 4 6 8 12 16 20 24 32px (Bootstrap's scale, section 15) | `Dimens.space1…8` the same in dp | everything |
| Page inset | 24px; 16px in a page column under 576px | 16dp | left and right of page content. Rows extend 8px beyond it so their fill has air and their text lines up with headings |
| Section gap | 32px | 28dp | between shelves and sections |
| Shell gap | `--app-gap` 8px | 8dp around the mini player only | between desktop panels |
| Radius S | 6px | 6dp | song thumbs, badges |
| Radius M | 8px | 8dp | rows, buttons, inputs, tiles, menu items |
| Radius L | `--app-panel-radius` 12px | 12dp | panels, cards, dialogs, menus, mini player |
| Radius XL | 20px | 20dp | top corners of bottom sheets |
| Full | 999px | `CircleShape` | chips, search fields, play buttons, avatars |

- **Depth** is the surface steps. Shadows only on things that float over content: menus, dialogs, sheets, toasts (`0 8px 24px rgb(0 0 0 / .5)`),
  and the play button on a card. Overlays also have a 1px `borderStrong` outline.
- **Motion**: 120ms for fills and colour, 200ms ease-out for menus and sheets in, 150ms ease-in out; the full player rises in 250ms. Nothing
  loops except the equaliser. `prefers-reduced-motion` / `ANIMATOR_DURATION_SCALE = 0`: no movement, the equaliser stands still. Lists never animate on load.

## 5. Components

### 5.1 Song row

| | Web table row | Web compact row (page column < 480px, and the queue) | Android |
| --- | --- | --- | --- |
| Height | 56px (`--vl-row-height`) | 56px | 60dp min, grows with font scale |
| Cover | 40px, radius S | 40px | 44dp |
| Line 1 | title (Row) + broken icon | same | same |
| Line 2 | artist, each name a link (Meta) | artist · time | downloaded mark, artist · time |
| Columns | by page width, section 9.5 | none | none |
| End | time, ⋮ | ⋮ | ⋮ only (the download button leaves the row; Download is in the menu) |

- No outline around the list and no dividers. Row radius M. States as in section 2.
- Web: the whole row plays on click in playlists, library, Radio, artist pages and the queue. Search is the one exception: a click there selects and a double-click or the play button plays, because a song played from search replaces the queue's context with that one song (9.4). Android: tap plays, long-press opens the menu; a song tapped in search plays the results from there ("Playing from Search"), which Jump back in does not remember.
- Web `#` cell: the number; on hover or focus a play icon, pause on the song sounding; the equaliser on the playing row.
- **Artist links** (**NEW**): each artist in the second line opens their page. Data: the names of `GET /api/artists` (loaded once, refreshed on
  `library:updated` / pull to refresh). Pure rule `artistLinks(credit, artists)`: split the credit on `,`, `;`, ` / `, ` & `, ` feat. `, ` ft. `, ` x `; fold each part and
  drop everything but letters and digits; link it only if an artist's folded name equals it. If the whole credit is an artist ("Earth, Wind & Fire") that wins and is
  not split. No match: plain text. On Android the names are not separate targets in the row; the menu has **Go to artist**.
- Variants: **not in the library** (request), **could not play** (web), **offline and not on the phone** (Android): cover at 45%, title `muted`, weight 400, and a word saying why on line 2.
- A badge never replaces text: "Private" and "In library" are a small icon plus the word in the meta line.

### 5.2 Page header

The same block on playlist, artist, album and Radio pages. It scrolls away with the content; it is a header, not a hero.

- **Web, page column >= 576px**: cover 112px (artist: circle), kind in Meta ("Public playlist", "Private playlist" with a lock, "Artist", "Album", "Radio"), name in Display (two
  lines at most), a facts line (owner in `text` weight 600, then `muted`: songs · length · listeners). Under it the **action row**.
- **Web under 576px and Android**: cover 88px / 96dp beside the text, same content, name at most two lines.
- **Action row**: Play (52px round accent; 48px under 576px, 52dp Android), Shuffle (icon toggle), page-specific icon buttons, ⋮; then the list tools at the far
  end (5.3). One accent button per page: this is it.
- When the header has scrolled away, a 56px **sticky bar** shows the name (Title) and a 36px Play button, above the sticky table head. Android: the top app bar fades the name in, with Play at its end.
- No stat pills. Extra facts (top artist, most added by) move to the ⋮ menu's **Playlist details** popover, with the rules in 9.5.

### 5.3 List tools: search, sort, filter

One component per platform: `list-tools.ts` (markup + bindings) and `ListTools` in `core/designsystem`.

- **Search in list**: a round icon button that opens into a field in place (220px wide on the web; full width under 576px and on Android, where it pushes the
  sort button to its own line). Open and focused at once; typing filters as you type; × or Escape clears, and closes when empty; Back closes it on Android.
  Placeholder names the list: "Search in playlist". Every word must match; `foldText` rules (ı/i/İ, ş/s, ğ/g, ç/c, ö/o, ü/u). While there is text the count reads "12 of 320 songs".
  Web: `/` and Ctrl+F do not get hijacked.
- **Sort**: a ghost button with the current key and an arrow, "Date added ↓". It opens a menu of radio choices (Android: a bottom sheet); choosing the current key flips the direction. On the web, **column
  heads are buttons** too: Title, Added by, Date added, Time. `aria-sort` is on the head; a column cycles through its first direction (Date added: newest first; the others ascending), the other one, then custom order. The library's songs are sorted by the server, one way per key: there only Title and Date added are heads, and a second press goes back to Recently added.
- **Filter chips**: a row under the header (5.4). Chips filter together with search and sort.
- Sorting and filtering are in the client over the loaded list, except the library's Songs, which the server sorts and searches.
- A filtered or sorted row keeps its real number in `#` under custom order; under another sort `#` is the position on screen.
- Changing the sort of the list that is playing changes what plays next too: the song on air goes on from its new place.
- **Playback**: a row plays the whole list in the current sort from that song; a search does not shorten what plays. (Before, a sorted playlist played in queue order.)
- No match: "No songs match “…”" with a tonal **Clear search**.

| List | Search | Sort (first = default) | Chips | Data |
| --- | --- | --- | --- | --- |
| Playlist | title, artist, added by | Custom order, Title, Artist, Added by, Date added, Time | none | web: queue in memory; Android: `GET /api/playlists/:id/songs` (`added_at`, `added_by` are on the wire today) |
| Library Songs | title, artist, album | Recently added, Title, Artist | Broken; Android also Downloaded | `GET /api/library?q&sort&reported&limit&offset` |
| Artist page **NEW** | title | Title, Time | none | `GET /api/artists/:key/songs` |
| Artists | name | Name, Most songs **NEW** | none | `GET /api/artists` |
| Albums **NEW** | album, artist | Name, Artist, Most songs | none | `GET /api/stations/all/songs` grouped (9.7) |
| Radio | title, artist, album | none (the shuffle is the order) | none | `GET /api/stations/all/songs` |
| Playlists | name, owner | Recently played **NEW**, Date created, Name | Mine, Public, Private; Android also Downloaded | `GET /api/playlists` + recents (6.2) |
| Downloads (Android) | title, artist | Recently added, Title, Artist, Size | none | download index |
| Add to playlist | name | pinned, then recently played, then name | none | playlist list + recents |

### 5.4 Chips

32px tall (36dp on Android inside a 48dp target), Full radius, Meta weight 500, 8px apart, on one line that scrolls sideways with a 16px fade at the cut end, never wraps.

- **Kind chips** switch between views of the same place (Library's Songs / Artists / Albums…, Search's All / Songs / …). Idle: `tonal` fill, `text`. Chosen: `accentStrong` fill, `onAccent`, weight 600. One is always
  chosen. They are links with `aria-current="page"` when they change the URL, else buttons with `aria-pressed`; not `role="tab"`. They may carry a count ("Broken 3").
- **Filter chips** narrow a list. Idle: no fill, 1px `borderStrong`. On: `accentSubtle` fill, `accentText`, a check, no outline. None on means everything, so there is no "All" chip. Mine, Public and Private exclude
  each other; Downloaded and Broken combine.
- The segmented control (`.app-seg`, `SegmentedControl`) remains only where every option must be visible and equal: the sleep timer's presets, the profile's activity tabs, and public / private in forms.

### 5.5 Cards, tiles, shelves

- **Tile** (Home's top grid): 56px tall, `raised`, radius M, cover flush left, name (Row 600, two lines), a 36px play button over the end on hover / focus, the equaliser there on the tile that is playing. No meta line, no ⋮ (right-click / long-press). The name gets the
  whole width: today's hidden buttons cut it to three letters at 1024px.
- **Card** (shelves): cover 160px (136px / 136dp on phones), name (Row, two lines), one meta line. Web: no card fill at rest, `hover` fill on hover with 12px padding, a 44px play button on the cover's corner on hover / focus. On touch there is no button on the cover: tap opens, Play is the page's own button.
- **Shelf**: Heading, **Show all** at the end when there is a page for it, one row that scrolls sideways and snaps; ‹ › buttons with a mouse while it overflows. Up to 20 cards. A shelf with nothing in it is not rendered.

### 5.6 Buttons

| Tier | Web markup | Looks like | Use |
| --- | --- | --- | --- |
| Play | `.btn-play` | round accent, `onAccent` icon | the page's play, player, cards |
| Primary | `.btn-solid.theme-primary` / `PrimaryButton` | accent fill, `onAccent`, 600, radius Full | the one main action of a dialog or form |
| Secondary | `.btn` / `SecondaryButton` | `tonal` fill, no outline, radius Full | everything else with a label |
| Outline | `.btn-outline.theme-secondary` | 1px `borderStrong`, radius Full | a neutral action on `raised` or `overlay` |
| Ghost | `.btn-text.theme-secondary(.btn-icon)` / `IconAction` | `text2` icon; `hover` fill on hover | icon buttons. Toggled on: `accentText` icon and a 4px dot under it (shuffle, repeat, queue open), no box |
| Danger | `.btn-outline.theme-danger`, `.btn-solid.theme-danger` in a confirm | danger text and outline; solid red | delete, revoke, sign out |
| Success | `.btn-subtle.theme-success` | green tint | Approve on the dashboard only |

Heights: 40px (48dp Android), small 32px. Icon buttons 40px (48dp). On coarse pointers nothing interactive is under 40px. Pressed fills need `--bs-btn-hover-*` set under `:active` (Bootstrap only paints `.active`).

### 5.7 Sheets, menus, dialogs, toasts

- **Context menu** on the web with a mouse; **bottom sheet** under 576px and on Android (both for ⋮ and long-press: one form, not a dropdown and a sheet). A sheet has radius XL, a 4x32 handle, a header with the song's cover, title and artist, 48px items, and closes by swipe, backdrop or Back.
- **Song menu order, everywhere**: **Play next** (NEW), **Add to queue** (NEW), **Add to playlist ▸**, divider, **Go to artist ▸** (NEW; a submenu when the credit names several), **Go to album** (NEW, when it has one), **Source ▸** (web), **Download / Remove download** (Android), **Open in another app** (Android, downloaded), divider,
  broken-song items, **Replace with…** (web), then on an editable playlist's rows a divider and **Remove from playlist** in danger. In the queue: **Remove from queue** comes first.
- **Playlist menu order**: Play, **Play next** and **Add to queue** (NEW, all its songs), Download (Android), Pin / Unpin, Move to folder ▸, Copy link, divider, Rename, Make private / public, Playlist details, divider, Delete playlist.
- **Dialogs** are for forms and for confirming what cannot be undone. Prefer Undo over a confirm. Cancel is secondary and focused first in a destructive confirm.
- **Toast / snackbar**: `overlay`, bottom centre above the player, 4s (6s with an action), one at a time. Status is an icon in the status colour, not a tinted box.

### 5.8 Player bar (web, >= 768px)

One persistent bar, `raised`, 80px, three zones `3fr 4fr 3fr` centred on the window.

- Left: cover 56px, title, artist links · "from <context>" (opens the context), broken icon, ⋮.
- Centre: shuffle, previous, Play (40px), next, repeat; seek line with times.
- Right: sound, **Queue** (NEW, list icon; toggles the Queue tab), friends (unread count in `together`), mute, volume.
- The title is the song's title alone; the artist is on the second line. Today the title carries " - Artist" too: use `songParts`.
- Seek and volume: 4px track (`tonalHover`), accent fill, 12px thumb on hover / focus and always on touch.
- Nothing playing: "Nothing playing" and the last queue's context as a **Resume <name>** button (plays the most recent entry of Jump back in); controls disabled.

### 5.9 Mini player (web < 768px, Android)

A `raised` rounded bar with 8px around it, above the tab bar: 64px tall, cover 44, title, artist (`together` text "Listening along with Ayşe" while following), play / pause, next. A 2px progress line across its inside bottom, not draggable. Tap opens the full player; swipe left / right is
next / previous on Android; long-press opens the song menu. Nothing loaded: it is not shown at all (today an empty bar takes a tenth of the phone screen).

### 5.10 Full player (web < 1010px **NEW**; Android redesigned)

A full-screen sheet over the shell, `surface`, closed by ⌄, Back, Escape or a swipe down. Top to bottom: ⌄, "Playing from" + context name (tap opens it), ⋮; the cover, square,
**at most 320px wide and 40% of the height**, radius L; title (Heading, scrolls sideways once if too long) and artist link(s), with an **Add to playlist** button at the end; seek bar with times; shuffle, previous, Play (64px), next, repeat;
a bottom row: sound / sleep timer, download state (Android), friends (web), **Queue** at the far right. In landscape the cover goes left of the controls. Data: the player's own state.

### 5.11 Queue **NEW**

Web from 1010px: the Queue tab of the right panel. Web below that and Android: a sheet over the full player.

- Sections: **Now playing**; **Next in queue** (songs added by hand) with **Clear**; **Next from <context>** (the rest of the context in real play order).
- A row is the compact row with a remove button. Tap plays it: a context song jumps there, songs between stay unplayed, the hand-added ones stay. Hand-added rows have a drag handle (web: keyboard ↑ / ↓ on the handle, as in edit mode).
- Long contexts are windowed (`virtual-list.ts` / `LazyColumn`); show at most the next 200 with "and 1,908 more".
- Empty: "Nothing queued. Use “Add to queue” on any song."
- Toast on add: "Added to queue" / "Plays next", with Undo.

Rules (pure, tested, the same on both):

1. Play next puts a song first in Next in queue; Add to queue puts it last. The same song may be there twice.
2. When a song ends or Next is pressed, the first hand-added song plays and leaves the list; when none is left the context goes on after the context song that played last.
3. Repeat one repeats at a song's end; Next still goes to the hand-added song. Repeat all covers the context only.
4. Starting another playlist, artist or station replaces the context and **keeps** the hand-added songs.
5. Shuffle is an order, not a dice roll: turning it on keeps the songs heard from this context behind the current one and shuffles every other song after it, also those before the place it was started at (Android goes by what really sounded: a song jumped over, or skipped because it could not play, is still to come); turning it off continues from the current song in list order. The queue shows that order.
6. Songs that failed to play (web) or cannot be reached offline (Android) are skipped here too, and greyed.
7. Previous restarts the song after 3 seconds, else goes to the context song before. It never re-adds a hand-added song.
8. While a hand-added song plays, the "from" line reads "Queue", and presence sends **no context** (the song may come from a private playlist).
9. While you follow someone, the Queue tab shows only their current song and "Ayşe chooses what plays"; the add items are disabled.

Data: web: `player.ts` in memory, gone on reload. Android: the Media3 playlist; no server call.

### 5.12 Empty, loading, error

- **Loading**: skeleton rows (cover box and two bars in `raised`, still, no shimmer) after 200ms; the page header shows what is already known from the list. Never a spinner alone on a page. Saved data first on Android.
- **Empty**: one sentence and one action, left-aligned where the list would start; no illustration. "This playlist is empty." + **Add songs**.
- **Error**: an alert (tint and full outline) with what failed and **Try again**, above whatever is still shown. A failed refresh keeps the old rows. Never an empty list for a failed load: the server answers 503 for that on purpose.
- **Offline** (Android): one line under the page title, "Offline. Showing what is on this phone." with the saved copy's time.

## 6. Shared features

### 6.1 Home

Sections in order, each hidden when empty:

| Section | Content | Data |
| --- | --- | --- |
| Tiles | up to 8 (6 on phones): pinned playlists, then most recently played, then your newest. **Radio** is always the last tile; where tiles stand three a row it takes what the row has left | `GET /api/playlists` (`pinnedByMe`, `isOwner`, `createdAt`), recents |
| Friends listening **NEW** (web only) | cards: avatar, name, song, **Listen along**, in `together` | presence already in `social.ts`; no Android, there is no HTTP endpoint for it |
| Jump back in **NEW** | playlists, artists, albums and Radio you played, newest first | recents |
| Recently added **NEW** | song cards; a tap plays the shelf from there | `GET /api/library?sort=recent&limit=20` |
| Artists | the shelf of artists with the most songs | `GET /api/artists` |
| Your playlists | cards, **Show all** opens the playlists | `GET /api/playlists` |
| Public playlists | other people's | same |

The "Back to your last playlist?" prompt and "Have a link?" line go: Jump back in and the search field do their jobs. New playlist is the + next to "Your playlists" and in the playlists list.

### 6.2 Recents **NEW**

Local to the device, never sent anywhere. Web: `localStorage` `listen-recents:<users.id>`. Android: a JSON `TextStore` per server and account, cleared on sign-out. One versioned object: `{ v: 1, contexts: [{ type, id, name, at }], songs: [libraryId…], searches: [{ text | item, at }] }`, at most 30 contexts, 50 songs, 10 searches.

- A context is recorded when one of its songs has played for 10 seconds (not while listening along, not for search or hand-added songs).
- Entries are resolved against the live lists when drawn: a playlist that is gone or went private is dropped silently, its name never shown from the record.
- A playlist's `name` is stored empty on the web (it may be a private one's, and the storage outlives the sign-in); the live list has it.
- Searches are recorded when a result is used, not per keystroke. **Clear** empties them.

### 6.3 Search page

- Empty field: **Recent searches** (each removable, Clear), then **Browse**: Radio, Artists, Albums, Recently added as tiles.
- With text: kind chips **All, Songs, Artists, Playlists** (**NEW**), and YouTube on the web. All shows up to 6 songs, 6 artists, 6 playlists with "Show all songs"; a chip shows that kind alone, longer.
- Ranking is the server's (`sort=relevance`). Names of artists and playlists are ranked in the client (`rankArtists`, `rankPlaylists`; port them to Kotlin with the same tests).
- Data: `GET /api/library?sort=relevance&q&limit=50` (folds Turkish; the plain sorts do not), `GET /api/artists`, `GET /api/playlists`.

## 7. Web shell and navigation

`body.has-plnav` is the signed-in app. Desktop keeps the floating panels: sidebar, page, right panel, player bar. Phones lose them: the page is the background, edge to edge.

| Width | Navigation | Page | Right panel | Player |
| --- | --- | --- | --- | --- |
| >= 1010px | sidebar (expanded or rail, 9.1) + top search field | panel | docked, or its rail | bar |
| 768-1009px | sidebar rail or expanded + top search field | panel | full-screen on `/social`; queue in the full player | bar; its Queue button opens the full player |
| < 768px | **bottom tab bar**: Home, Search, Library, Friends | full width on `page` | Friends tab = `/social` | mini player + full player |

- **Top search field**: unchanged (`#app-search`, 9.4), restyled as a 44px pill in `surface`.
- **Sidebar, upper panel**: brand, GitHub, profile, collapse; places Home, Radio, Artists, Library & Downloads. Radio becomes an ordinary place (its teal box goes); its song count stays as its second line.
- **Right panel** (was three stacked cards): a head with the tabs **Friends**, **Queue**, **Activity** and the collapse chevron, one tab at a time. Friends holds People (at most 40% of the height) over Chat, both visible. Tabs are kind chips, small. The choice is kept in `listen-socialTab`. Pending accounts have Friends only. Full-screen on `/social` (below 1010px) it has Friends and Activity; the queue is in the full player there. The rail has the same three icons with
  their counts. Stacked, the three cards left Activity two lines tall at 1440x900 and there was no room for a queue.
- **Bottom tab bar** (`#app-places`, moved from the top, < 768px): 56px + the safe area, `page` colour, icon over a Small label, always labelled. Current: `accentText` icon and label on an `accentSubtle` pill behind the icon. Unread chat is a `together` count on Friends. The bar and the mini player sit on one opaque `page`-coloured block, so content never shows between or under them (it does
  today). `--app-player-height` covers the whole block.
- **Library on phones** starts with the kind chips **Playlists, Songs, Artists, Albums, Requests, Downloads, Broken**. Playlists is the sidebar's lower panel shown as a page (`plnav-open`; no drawer, no ☰, no backdrop); Songs, Albums, Requests, Downloads, Broken are `/library` tabs; Artists is `/artists`. The tab opens the chip used last (Playlists first).
  Opening Playlists pushes a history entry with the same URL and its name in `state.overlays` (`overlay-history.ts`; the full player and its queue do the same), so Back closes it, and Back from a playlist opened there returns to it. On Artists the chips show on phones only. From 768px the library page shows the chips without Playlists.
- **Page heads on phones**: no row with ☰. Root pages show their name in Display with profile (avatar) at the end of Home's; inner pages have a back arrow.
- The library overlay keeps its routes (`/library`, `/playlist/<id>/library`) and its place over the page; it looks like any page.
- Login, pending, `/dashboard`, `/changelog` keep their layouts and take the new tokens and type.

## 8. Web pages

- **Login / pending**: one centred card, 26rem; logo, name, a primary **Sign in** (`#central-login-btn`), the dev note, and `#login-error` with a fixed sentence per code. Pending: status, chat, sign out, link to `/app`.
- **Home** (`/`): 6.1. Tiles 4 columns from 50rem of page column, 3 from 36rem, 2 below. A double-click on a tile, card or sidebar row plays (9.2).
- **Playlist** (`/playlist/<id>`): header (5.2) with Play, Shuffle, **Add songs** (starts the search with this playlist as target; editors), Pin, Share, ⋮; **Edit** is in the same row ("Done", primary, while editing); then search and sort. Download all and Clear queue move into ⋮ (Clear only in edit mode, asks first). Columns and edit mode: 9.5, 9.6.
  Cannot be seen: the toast and back to Home. Empty: "This playlist is empty." + Add songs, or "Nothing here yet" for people who cannot edit.
- **Artist** (`/artist/<key>`): header, list tools, song table, then **Albums** by this artist when there are any. 9.3.
- **Artists** (`/artists`): title, count, tools, the grid.
- **Albums** (**NEW**, `/library?tab=albums`, one album `/library?tab=albums&album=<key>`; an additive tab in `router.ts`): grid of cards, then an album page with the header and the song table. 9.7.
- **Radio** (`/radio`): header (kind "Radio", name "All songs"), Play, Reshuffle in the shuffle's place, search. 9.3.
- **Library Songs** (`/library`): table with #, Title, Album, Added by, Added, Time, ⋮; **one continuous list**, windowed, instead of 20 rows a page (data: `GET /api/library`, 100 at a time by offset as you scroll; `total` sizes the list; unloaded rows are skeletons). `?page=n` from an old bookmark scrolls to song (n-1)*20. The row's inline play, swap and Add buttons go: click plays, and Add to playlist and Replace with… are in the menu. When the library is opened over an editable playlist, each row has an **Add** button (+; a check once added).
  Above the table: a 40px Play, Shuffle and the count, with the list tools at the end. Under the Broken chip every row is as tall as its reports (few rows, no window).
  Playing a row plays the whole result: start at once with what is loaded, fetch the rest (1000 a request), then `player.replaceQueue({ type: 'library' }, all)`.
- **Requests, Downloads, Broken**: the Download box and job rows as in 9.8, without list outlines.
- **Search** (`/search`): 6.3 and 9.4.
- **Profile**: as 9.9. **Android app** page, **dashboard**: 9.9, 9.10.

## 9. Web behaviour reference

The code relies on these. They hold in the new look unless a section above says otherwise.

### 9.1 Columns and breakpoints

Automatic widths, with nobody having touched the sidebar's toggle or dragged a column (L = sidebar, R = the right panel, "chat" below and in `layout-rules.ts`, or its rail):

| Viewport | Chat open: L / page / R | Chat closed: L / page / R |
| --- | --- | --- |
| < 768px | none (bottom tab bar) / full width / only on `/social`, full-screen | same |
| 768–1009px | 72 / width − 72 / only on `/social`, full-screen, covering the sidebar too | same |
| 1010–1100px | 72 / width − 352 / 280 docked | 72 / width − 128 / 56 rail |
| 1101–1159px | **72** / width − 352 / 280 docked | 264 / width − 320 / 56 rail |
| 1160–1199px | 264 / width − 544 / 280 docked | 264 / width − 320 / 56 rail |
| 1200–1439px | 264 / width − 584 / 320 docked | 264 / width − 320 / 56 rail |
| >= 1440px | 304 / width − 624 / 320 docked | 304 / width − 360 / 56 rail |

- **The library collapses first, the chat stays docked.** Modelled on Spotify's layout (the main column has a
  floor and the right panel never overlays). `sidebarRail()` in `layout-rules.ts` is the one rule: automatically,
  the sidebar is a rail up to 1100px (`RAIL_MAX`, as the layout mockup has it), and above that whenever
  expanding it would leave the page column under 616px. So with the chat closed it is a rail at 768–1100px and
  expanded from 1101px; with the chat docked (from 1010px) a rail at 1010–1159px and expanded from 1160px:
  the docked range is the wider one, never the narrower. Opening or closing the chat between 1101 and 1159px
  changes the sidebar too.
- The user's toggle wins (`listen-sidebarMode` in localStorage: `rail`, `expanded`, absent = automatic) at every
  width from 768px. The floor holds by construction: an expanded sidebar with the chat docked leaves 466px at 1010px,
  the narrowest case, and 504px at 768px with no chat. The page column is never under 416px from 768px up.
- **Dragged widths** (`panel-widths.ts` applies, `resolveColumns()` in `layout-rules.ts` decides). The sidebar
  takes 200–420px, or 72 as the rail; the chat 280–420px. Only a width the user dragged or stepped is stored
  (`listen-sidebarWidth`, `listen-chatWidth`), never one a small window squeezed: the result of `resolveColumns()`
  is applied and the wish stays, so it returns when there is room. Without storage it all works for the session.
  - The page column's floor is 416px (`MAIN_FLOOR`). The chat gives way only once a chosen sidebar is down to 200.
  - Automatic sidebar: the rail up to 1100px whatever was dragged; above that it keeps the page at 616. A dragged
    one shrinks to that, down to 200, then becomes the rail; one never dragged is still 264 or the rail, so the
    table above stays exact. A chat dragged wide counts as its
    real width in that sum, so it can rail the library, live during the drag.
  - Dragging the sidebar below 200 snaps to the rail and sets `rail`, like the toggle; its width stays for the next
    expand. Dragging out of the rail, or past the automatic 616, sets `expanded`, so the floor becomes 416.
  - Double-click, double-tap or Enter resets: for the sidebar the width and the toggle's choice, as if never touched.
    Escape cancels a drag. A click or a drag that ends where it began stores nothing.
- The chat panel docks from 1010px (`DOCK_MIN`). Below that it never sits beside the page, whatever the user
  chose: the chat button opens the full-screen `/social` and closes it again, and a remembered open or closed
  choice applies again from 1010px. From 1010px the right rail is on screen whenever the column is not, so chat
  and people are never hidden behind one icon.
- Rules about what fits in the page column use `@container page (…)`: `#landing-view`, `#playlist-view`,
  `#profile-view`, `#search-view` and `.library-page` are size containers, so a rule such as `width < 576px` fires
  in a column of 504px at 768px. `@media (width …)` is for what follows the viewport (the two columns, the
  player bar's slim form).
- The 19rem step still takes 39px at 1440px with the chat open (855px at 1439px, 816px at 1440px), at a width where that
  does no harm; it used to fall on 1280px. The automatic steps: at 1101px with the chat closed the column drops
  from 972px to 781px, at 1160px with it docked from 807px to 616px.
- With a mouse (`pointer: fine`) the page column scrolls, not the document, so the chat panel and the player
  bar never move and no scrollbar sits beyond them. The column's own scrollbar takes 15px from it when
  the page overflows. Touch keeps document scrolling. Bootstrap's `scrollbar-gutter: stable` is overridden
  (`theme.css`).
- The narrowest page columns beside a sidebar: 616px automatically (1160 and 1200px with the chat docked),
  466px with the sidebar kept expanded at 1010px, 504px kept expanded at 768px. Check new page content there,
  not only on phones.
- The player bar always spans the full viewport, and its centre zone is centred on the viewport, not
  on the page column. Login and the standalone pages have neither column; pending has only the chat panel;
  `/dashboard` has its own section list and, for someone also signed in to the app, the chat panel.

- **Column drag handles** (`.panel-resizer`, `#plnav-resizer`, `#social-resizer`): only where a column sits beside the
  page, so from 768px for the sidebar and on the docked panel from 1010px; never on phones or the full-screen
  `/social`. `/dashboard` has its own section list and no sidebar handle, but its chat panel is the same panel with the
  same saved width. They fill the `--app-gap` between the two panels (12px with a coarse pointer), full column height.
  Nothing shows at rest; on hover, focus or drag a 1px `--app-border-hover` line appears in the middle of the gap with
  a short 4px grip at its middle, neutral, never an accent edge. Pointer events with capture, one update per animation frame through `--app-sidebar-width` and
  `--app-social-width`, so `@container page` rules respond during the drag. `role="separator"`,
  `aria-orientation="vertical"`, `aria-valuenow/min/max` in pixels (the max is what fits now); the arrows move the
  divider 16px, Home and End go to the smallest and largest, Enter resets.

### 9.2 Playlists sidebar

One `nav#app-sidebar` in `index.html`, driven by `sidebar.ts` (list in `playlist-store.ts`, search in `playlist-filter.ts`; hooks prefixed `plnav-`). Shown by body classes, never `[hidden]`: `has-plnav` (approved account), `plnav-open` (the phone page), `plnav-rail`. Not on login, pending or `/dashboard`.

- Lower panel: "Playlists", sort, New folder, New playlist; the filter chips Mine, Public, Private (**no All chip**: pressing the chosen one again shows everything, and the stored value stays `all`); search; the list. Filter and sort are in `listen-sidebarFilter`, `listen-sidebarSort`.
- Sort: **Recently played** (NEW, from recents; the rest follow by date), **Date created** (default), **Name** (`localeCompare('tr', { numeric: true })`).
- Groups by date: **Pinned**, **Folders**, **Your playlists**, **Public playlists**; by name or recency one list under Pinned and Folders. Empty groups vanish (`arrangePlaylists`).
- Row: 44px cover, name, "by you · 320 songs" with a lock when private; pin and ⋮ on hover / focus, always on touch, laid **over** the row's end rather than keeping space, so names are not cut short. A pinned row shows its pin. The playlist on air has the equaliser.
- Rail: cover only, tooltip with name, owner and count; right-click and long-press open the same menu; follows the sort, lists everything.
- The text block is the `role="link"`: `bindContextMenu` keeps the browser's menu on real links.
- **Folders** (the user's own, like Spotify's; nobody else sees them and they change nothing about a playlist; one level;
  `folder-tree.ts` decides what shows where, `folder-actions.ts` the dialogs and menus):
  - A folder is a row like a playlist's: a 2.5rem `--app-btn-tonal` box with a folder icon (open while expanded), the name
    over a muted "3 playlists" ("Empty"), a chevron (› closed, ⌄ open) and ⋮. The row is a disclosure button
    (`aria-expanded`, `aria-controls` its list): click, Enter or Space toggles, → opens, ← closes. Its playlists follow in
    a list of their own indented 1rem (`aria-label` the folder's name), the same rows as anywhere. An open empty folder
    says how to fill it. Open / closed is remembered per folder in the browser (`listen-sidebarFolders`); new folders open.
    A collapsed folder holding the playlist on air shows the equaliser and the playing row's accent name.
  - No filter (`all`) and **Mine**, no search: a **Folders** section after Pinned, before Your playlists / Public playlists (or the
    A–Z list). A filed playlist is inside its folder and not repeated in its group; **Pinned** still shows it (a shortcut),
    with "in <folder>" on its line. The sort applies inside each folder and to the folders (Name: A–Z by folder name; Date:
    newest folder first; Recently played: by its most recently played playlist). Mine shows only your playlists inside; a folder left with none of yours is hidden there, an empty
    folder always shows. **Public** and **Private** are flat as before (a folder is neither), filed rows saying "in <folder>".
  - **Search**: flat. Matching playlists in their groups, a filed one with "in <folder>"; above them the folders whose
    name matches, open (closing one lasts for that search only), holding their playlists, not repeated below.
  - Any playlist you can see can be filed (yours and public ones); one that goes private or is deleted simply leaves the
    folder, and comes back to it if it is public again.
  - **Actions**: New folder (the title row; also "New folder…" in a playlist's Move to folder ▸, which files it at once).
    The folder's ⋮ / right-click / long-press: Rename (dialog) and a danger **Delete folder** that asks first ("Its 3
    playlists go back to the list. No playlist is deleted."). A playlist's **Move to folder ▸** (sidebar rows, Home's
    tiles and cards): the folders A–Z as radio choices (the current one checked; a search box from eight folders), then
    New folder… and "Remove from “<folder>”". Changes apply at once and are put back with a danger toast if refused; a
    move toasts "Moved to “…”". Other tabs of the same account follow (`playlists:changed`).
  - **Drag** (mouse only, `(hover: hover) and (pointer: fine)`; touch keeps scrolling and the long-press menu, and
    keyboards have the menu): a playlist row dragged onto a folder (its row or its playlists) files it there; dropped
    anywhere else in the list it leaves its folder. The target folder row is the selection tint with a full 2px
    `--app-accent-border` outline; the list as a target gets a full dashed outline; the dragged row dims. Never an edge or
    an insertion line. The list does not re-render under a drag.
  - **Rail**: each folder is one 2.5rem icon after Pinned (its playlists are not listed); clicking it expands the sidebar
    with that folder open and focused. **Phones** (Library ▸ Playlists): as the expanded sidebar; the menus are bottom sheets.
- **Double-click** (`row-double-click.ts`, mouse only): a sidebar row, a rail avatar, a Home tile or card, Radio's row or an artist card plays, as Play does (`quickPlayPlaylist`,
  `playRadioFromTop`, `playArtistFromTop`): from the top, shuffle taking over after the first song; the one already playing is left alone, or resumed if paused; empty gives the usual toast. The first click opens without any delay
  and the second press is taken whole, whatever is under it by then. Row controls keep their clicks. No hint, no keyboard equivalent (Enter opens; Play is in ⋮), no double tap. Rows are `user-select: none`.
- **Live**: refetches on socket `playlists:changed`, on `queue:update`, on reconnect and every 30s.
  It only touches the DOM when the markup changed, and focus follows the control when a row moves.

### 9.3 Radio and artists

- **Radio** is every song in the listener's own shuffled order.
- **Search** (`radio-search.ts`): filters the rows as you type by title, artist and album, every word, Turkish-folded as in
  the sidebar. It changes what is SHOWN only: rows keep their # (their place in the order), ↓ from the field goes to the
  first row and ↑ from it back, Escape clears, a new opening starts empty. No match: "No songs match “…”" with a grey Clear
  search. **Playback rule**: the station order is untouched. A row picked from the results plays from its place in the
  full shuffled order, and Radio goes on from there through every song (not only the matches); Play starts at the first
  row shown. Typing never touches the song on air.
- **Behaviour**: opening plays nothing. Play starts at the top, so what you see is what you hear; a row plays from there (the song already playing is resumed, never
  restarted). The order is made in the browser per opening and stays while the view is open and while Radio is the player's source, playing or paused, also across navigation (with the
  current row scrolled into view). Opened when it is not the source: a fresh shuffle. Picking a song or playlist elsewhere replaces it, like any context.
  At the end of the list a new shuffle starts that does not open with the song that just ended; Previous at its first song restarts that song.
  Player bar: "artist · Radio", which opens `/radio`; the shuffle button is disabled (the list is the shuffle). The Queue shows the rest of this order, then "A new shuffle follows".
- **Broken songs** (a default we can reverse): songs with an open report are not in Radio. Marked while it plays, the song on air finishes first.
- **Library changes** (`library:updated`): songs that left go away, new ones land at a random place after the current song, nothing else moves.
- **Artists.** An artist is every song whose credit names them, as on Spotify: the server splits a credit (`backend/src/features/artists/artistCredits.ts`), so
  "RAYE, 070 Shake" is on both pages while "Earth, Wind & Fire" stays one artist, and spellings fold to one key. The name shown is the spelling most of
  their songs use; a row always shows the full credit. Songs with an open report are left out, as in Radio.
- The Home shelf has the 20 artists with the most songs, without one-song artists unless nobody has more (`shelfArtists`). `/artists` is A-Z in the Turkish alphabet.
- An artist page is read-only: no edit, remove or reorder.
- **Behaviour**: opening plays nothing; Play starts at the top, a row plays from there (the song already playing is resumed). The player
  context is `{ type: 'artist', key, name }`: the player bar reads "artist · name" (once, when they are the same) and opens the page; the
  player's own shuffle and repeat apply. Library changes update the list on screen and the one playing; a song that left while on air
  finishes first. Presence shows "from <artist>" to everyone.

### 9.4 Search

One field for the whole signed-in app and one page (`search.ts`, rules in `search-rules.ts`, relevance in `backend/src/core/library/songSearch.ts`).

- **The field** (`form#app-search[role=search]`, `#app-search-input`): the shell's **top bar**, one element that never
  moves: at the top of the page column and centred in it (not in the window), above the page panel, from 768px (landing, playlist, Radio, artists, an artist, search, profile, `/app`, and
  the library overlay while it is open), shown or hidden by `search.ts` (`body.has-topbar`). Not on login, pending or `/dashboard`. A
  pill, 44px, max 32rem, with the search icon inside at the start and a `kbd` hint at the end ("Ctrl K", "⌘K" on a Mac; hidden
  while there is text and on touch). Placeholder "Search songs, artists, playlists, or paste a link"; "Find songs to add to <name>"
  while an editable playlist page is on screen or the search has that playlist as its target (`placeholderTarget`). **Ctrl+K / Cmd+K** focuses and selects it from anywhere, also from another input (not over a
  dialog, not on `/dashboard`); Escape clears it, a second Escape leaves it. Below 768px it is only on the search page, which the
  **Search** tab opens (`#places-search`); tapping the tab again focuses the field.
- **Typing** opens `/search?q=` once (one history entry from the page you were on), then replaces the URL as you type (150ms;
  350ms for a link). IME-safe: nothing happens during a composition, Enter and Escape of a composition are the IME's. Back returns
  to the page you came from; the page's own back button too. The title is "<query> · Search · listen-along".
- **The page**: the kind chips (6.3); a line saying where a one-step add goes ("Adding to <name>" as a
  filter chip, with × when the search was started on that playlist's page, else a muted "the playlist you last played"; without one, a muted
  "Play a playlist to add to it here in one step"); then sections, each a Heading over rows
  (`.search-row`, the song row of 5.1 with buttons at the end):
  - **Songs — in the library**, as you type (`GET /api/library?sort=relevance&limit=50`): six under All with "Show all songs", up to 50 under the Songs chip and a note
    to narrow it. Relevance: the title, the artist, "artist title", a title or artist that starts with it, every word starting a
    word, a substring, then the rest (Turkish i/ı/İ and accents fold); ties A–Z. Row: cover, title, "artist · length", play on the cover on hover / focus
    (pause on the song sounding), **Add** (one step to the target; "Add to…" opens the playlist chooser when there is none), ⋮.
    The play button's tooltip says a song played from here repeats.
  - **Artists** (up to six, from `/api/artists`, the name first, then most songs): round cover, name, "Artist · n songs"; opens
    the artist page. **Playlists** (up to six, from the viewer's own list, so nothing they may not see): cover of initials, name,
    "by … · n songs · Private"; opens the playlist.
  - **From YouTube**: never per keystroke (30 lookups a minute per client). A row "Search YouTube for “…”" with an `Enter` hint;
    Enter in the field or the row runs `POST /api/jobs/picks { query }` and scrolls to it. States: "Searching YouTube…", "YouTube
    found nothing for “…”", rate limited (warning alert + Try again), failed (danger alert + Try again). A result the library has
    is a library row with a success "In library" badge; any other has a 16:9 thumbnail, title, "channel · length", **Request**
    ("Request and add to <name>" with a target; without one it asks where: a playlist or **Library only**), an icon link to
    YouTube (new tab) and ⋮ (Request and add to ▸, Library only, Open on YouTube, Copy YouTube link). Requested = disabled
    "Requested"; progress is in Activity. While an add, a request or an import is on its way its button is `aria-busy` /
    `aria-disabled` (dimmed, still focusable) and a second press does nothing: the server does not dedupe jobs.
  - Nothing matches: a centred empty state, "Nothing in the library matches “…”." with a grey "Search YouTube for “…”" button.
  - Empty field: recent searches and the browse tiles (6.3).
  - A chip hides the other sections; it never changes the query, and is not in the URL.
- **A link** (exact, never fuzzy; `POST /api/jobs/picks { input }` classifies it): a video, a bare 11-character id (only with a
  digit, "-" or "_"; one YouTube cannot name is searched as words) or a Spotify **track** shows that one song ("From the link":
  a library row with "In library", or a YouTube row), then **Similar in the library** (title words of the video, a hint, never in
  the way). A Spotify track resolves as it does elsewhere (the library's exact title and artist, else the top YouTube hit) with a
  muted "Spotify track: Artist - Title". An unsupported link is a warning alert with the server's reason in the page's language
  ("Only Spotify track links are supported…"). A **YouTube playlist** is an import card (`.card`, a cover with a list icon, the
  playlist's name, "17 videos · 2 already in the library", "The first 100 of …" over 100) with one primary **Import…**.
- **Import…** opens the pick dialog's checklist (`importPlaylist` in `pick-dialog.ts`) with **Add to** at the top: a
  `select.form-control`, "New playlist named “<YouTube title>”" (the default; the usual create path, public) or one of the user's
  editable playlists, and a muted line under it ("Checking what is already in it…", "1 is already in it and is left unticked.").
  Rows say "In library, added now" or "Will be requested"; a row already in the chosen playlist (the same video or library song)
  starts unticked with a warning "Already in playlist" badge, re-decided when the destination changes (a tick changed by hand
  stays). The primary button says the outcome: "Add 12 now, request 30" / "Add 2 now" / "Request 15". The first 100 only. A
  summary toast repeats it with **Open**. It is one `POST /api/jobs { picks, playlist_id, allow_duplicates }` (a ticked row is
  wanted as it is; without a readable destination the flag is left out and duplicates are skipped). A taken name says so and
  suggests importing into that playlist. If the songs cannot be queued after a new playlist was made, the playlist is kept
  (a lost answer may still have queued downloads into it) and the toast says so, with **Open**. Select all / none count as the
  user's own ticks: a destination change re-decides only the automatic "Already in playlist" ones.
- **Keys**: ↓ from the field goes to the first row; ↑ / ↓ walk every row of every section (↑ from the first goes back to the field),
  Page Up / Down, Home / End; Enter plays a song, opens an artist or playlist, runs the YouTube search or opens a YouTube row's
  menu; **A** adds the focused row to the target (its tooltip says "(A)"); Shift+F10 / the menu key opens the song menu.
- **Rows**: a click selects (focus and the selection tint), a double-click plays (as in Spotify's search), the play button plays,
  a tap on touch plays. Selected (`:focus-within`) and playing (`.is-playing`, accent semibold title) are the
  `--app-accent-subtle` tint, hover `--app-hover`, pressed `--app-pressed`, the focus ring inset; never an edge. Right-click,
  long-press or ⋮: the usual song menu (Add to playlist ▸, Source ▸, broken, Replace with…; no Remove).
- **Playing from search**: the song is a context of its own, `{ type: 'search', query }`, with that one song; it repeats until
  something else is chosen, whatever the saved repeat mode (which is not touched); Next and Previous restart it; shuffle is
  disabled. The player bar reads "artist · Search “query”" and opens the search again. Presence sends no context (a search is
  nobody's business); listen-along followers just get the song.
- **The current playlist** (the one-step target) is, for one search, the playlist whose page was on screen when the search
  **started** (the field focused or clicked, Ctrl+K, the phone's Search place, a playlist's Add songs) if the viewer may
  edit it (`pageTarget` / `startTarget` in `search-rules.ts`): the "Adding to" chip with × to drop it, kept on the search page and
  back on that playlist (not its library), ended by any other page (`keepTarget`). Otherwise it is the playlist last **played**
  from (`listen-lastPlayedPlaylist` in this browser). Either only while it is in the viewer's list and editable, else there is none.
- Narrow page columns (< 576px): Add and Request become icon buttons, the "In library" badge and the YouTube link go (both stay in
  the menu), thumbs shrink. On touch every row button is 2.5rem.

### 9.5 Song table, stats, long lists

- With a mouse the artists' names in a row are links; on touch they are not targets of their own (a finger aims at the row, and the menu has Go to artist).
- Right-click, long-press, ⋮, Shift+F10 open the song menu. The song already playing is resumed by a click, never restarted. Buttons and links inside a row never trigger it.
- **Playlist rows are a table** (`queue.ts`, "Song table" in `app.css`), 56px high: `#` (position; on hover or
  keyboard focus a play button, pause on the song sounding, whose number is an equaliser), Title with artist
  under it (+ 2.5rem thumb, status badges, per-row progress), Added by, Added (date, full time in its `title`),
  Duration, ⋮ at the far right (on hover / focus, always on touch; it keeps its place). The label row
  `#queue-head` shares the grid and sticks under the sticky bar; its cells are sort buttons (5.3), so it is no longer `aria-hidden`; the row cells keep their own
  visually hidden labels. Columns go by **page column** width, `@container page`, never the viewport:

  | Page column | Columns |
  | --- | --- |
  | >= 800px | #, Title, Added by, Added, Duration, ⋮ |
  | 650–799px | #, Title, Added by, Duration, ⋮ |
  | 480–649px | #, Title, Duration, ⋮ |
  | < 480px | compact: no head, no #; thumb, title, a line of artist / duration / added by, ⋮ |

  Data: `addedBy` (a display name, never an id) and `addedAt` were always on queue entries; `artistName` is additive
  (from the library song, not stored on the entry, null for requests) and only strips the artist off the combined title (`songParts`).
  `anonymous` (the placeholder of old rows) and missing values show blank.

- **A song that failed to play** (`playback-failures.ts`; playlist, Radio and artist rows) is greyed with `.is-unplayable`: the title in
  `--app-text-muted` at normal weight, the cover at 45% and desaturated, and a `.badge.badge-subtle.theme-secondary` "could not play" on the
  meta line whose `title` says a click tries again. Nothing else changes: the row stays the play target with its hover fill and menu, no
  bar or border marks it, and the playing tint wins while the song is loaded. It is this page load's memory only: it clears when the song
  plays, when its audio is replaced, or on reload. The player skips greyed songs; three failures in a row stop playback with one danger
  toast ("… could not be played. Check your connection and try again.", or "… are not in the library yet." when that is all they were). A failure toast says "Could not play …" (+ "Skipping it." when another song came up); an automatic report gets an info toast
  with **Undo** (8s). There is no filter for unplayable songs: they stay in the list, greyed.

**Facts** (`playlist-stats.ts`). Songs and length are in the page header; the others are in Playlist details. Always over the whole playlist, whatever the search shows, and live.

| Fact | Shown when |
| --- | --- |
| "2,500 songs" | always, requests included |
| "6 h 12 min" (seconds below a minute, rounded minutes above) | always; "0 min" when empty; hidden when no song has a length; "about …" with a `title` saying how many are known when only some have one |
| "72 artists" | some song has a known artist (from the library; a request has none) |
| "Top artist: X (500)" | at least two artists, and X has at least two songs |
| "Most added by: X (33)" | at least two people added songs, and X at least two; the `anonymous` placeholder is nobody |

A tie goes to the first in playlist order. Only `addedBy` display names, never an id. Turkish takes no plural after a number
(`stats.songOne` and `stats.songMany` read the same there); numbers use the page language's grouping (2.500).

**Long lists** (`virtual-list.ts`, styles `.vlist`). The playlist page holds the whole queue, because `queue:update` delivers it and
the player, stats, Add to playlist and filter need it; only the **rows** are windowed, inside the existing `.playlist-body`
scroller. No "load more", no pager, and the sticky head and scrollbar act as if every row were there.

- Rows are exactly `--vl-row-height` (3.5rem = 56px) at every width, one fact per line and clipped, so never let a row grow.
- The DOM has the rows in view plus 12 either side, and the row holding focus, wherever it has scrolled to.
- Screen readers: `role="list"`, `aria-setsize` and `aria-posinset` on each row. `#` numbers survive a filter.
- Keyboard: on a row, ↑ / ↓ walk rows, Page keys a screenful, Home / End the ends, rendered or not. Enter / Space plays. Tab goes through a row's buttons.
- Someone else's edit keeps your place: the song at the top of the viewport stays put. Your own move or removal does not anchor, so the rows shift as they did under your hand.
- The player bar's song opens its playlist and brings the current song to the centre. Playback never scrolls the list by itself.
- Radio, artists and the queue use it too, and the library's Songs, whose source reports `total` rows and draws a skeleton for one it has not loaded. For another long list call `createVirtualList` and set `--vl-row-height`.

### 9.6 Edit mode

**Edit mode** (playlist queue only; "Edit" → "Done" in the page header, only for users who may edit;
leaving the page always ends it; `queue-edit.ts`):

- The handle takes the `#` cell, so nothing moves. Each row gets a drag handle on the left (`.queue-item-handle`, `.btn-text.theme-secondary.btn-icon.btn-sm`,
  `touch-action: none`) and a remove button on the right (`.queue-item-remove`, `.btn-text.theme-danger.btn-icon.btn-sm`,
  minus-circle). Handles and remove grow to 2.5rem on coarse pointers. The list always shows the real
  playlist order (sort and search are cleared and disabled).
- Clicking a row does nothing. Drag the handle (pointer events: mouse, touch and pen alike) — the row
  lifts (`--bs-bg-2` + shadow) and the others slide out of its way; the list auto-scrolls near the
  edges, speeding up the longer you hold there (up to six times), and a drag can cross any number of rows that were not
  rendered when it began; Escape cancels. Keyboard: focus the handle and press ↑ / ↓ (Alt+↑ / ↓ anywhere on the row);
  a run of presses goes to the server as one move, 250ms after the last. Delete removes the focused row. Focus stays on the moved row.
- Moves and removals apply at once locally and go through `queue:reorder` / `queue:remove`, so every
  viewer updates live. A removal shows a toast with an **Undo** action (6s; `showToast(msg, type,
  { action, duration })` in `ui.ts`) that sends `queue:restore` — the server puts the song back where
  it was, within a minute. Prefer undo over confirm dialogs for reversible removals.

### 9.7 Albums **NEW**

`GET /api/stations/all/songs` (one request, already used by Radio, has `album`). Pure rule `groupAlbums(songs)`: key = `foldText(album)` + `|` + folded first artist of the credit (before `,` or `feat.`); songs without an album are left out; the name is the most used spelling, the cover the first song with a video. Only albums with **two songs or more** get a card. Songs are by title: no track numbers exist. Many uploads have no album, so the Albums chip, tile and menu item are hidden while there are fewer than three albums. Broken songs are left out.

### 9.8 Context menu, dialogs, library jobs

**Modal dialogs.**

Every dialog (share, replace with, mark as broken, new playlist) is the same plain markup —
no `<dialog>`, no Bootstrap JS:

```html
<div id="…-dialog" class="app-modal" role="dialog" aria-modal="true" aria-labelledby="…-title">
  <form class="card app-modal-card" novalidate>
    <div class="card-header d-flex flex-row align-items-center justify-content-between gap-2">
      <h2 id="…-title" class="h6 mb-0">Title</h2> <!-- + ghost × close button (aria-label) -->
    </div>
    <div class="card-body vstack gap-5">fields, .alert.theme-danger[hidden] for errors</div>
    <div class="card-footer d-flex justify-content-end gap-2">
      <button class="btn" type="button">Cancel</button>
      <button class="btn-solid theme-primary" type="submit">Do it</button>
    </div>
  </form>
</div>
```

Behaviour: built and appended to `body` when opened, removed when closed. Focus goes to the
first field (or the primary button); Tab / Shift+Tab stay inside (`trapFocus(dialog, event)`
from `ui.ts` in the keydown handler); Escape, ×, Cancel and a backdrop click close it, and
focus returns to the button that opened it. Enter submits (it is a `<form>`). Field errors go
in red (`--app-danger`) under the field with `aria-invalid`; other errors in the alert. While
busy the primary button is disabled and says "…ing…".

**Context menu.**

One reusable component, `frontend/src/shared/context-menu.ts` (styles: "Context menu" in `app.css`),
Bootstrap 6 `.menu` / `.menu-item` / `.menu-header` / `.menu-divider` markup, no Bootstrap JS.

- `openContextMenu({ x, y } | { anchor, alignLeft? }, items, { label, trigger, returnFocus, focusFirst, kind, sheet, className })`
  opens one fixed `.menu.app-ctx-menu` (z-index `--bs-z-popover`, above the player bar and the
  library overlay) at the pointer, or under an element right-aligned; it flips and clamps to stay
  inside the viewport (8px margin). Items: `{ label, description?, icon?, theme?, disabled?, onSelect }`,
  `{ header }`, `{ divider: true }`, `{ text, muted? }`; `checked` makes a radio choice (`menuitemradio`, `aria-checked`, a check mark). `kind: 'popover'` renders the same box as
  `role="dialog"` for details (a song's reports, a person's card); Tab cycles inside it.
  A popover item can be `{ html, onAction }` (trusted markup the caller escaped; its
  `[data-ctx-action]` buttons call `onAction` and close). `sheet: true` makes it a bottom
  sheet below 576px; `updateContextMenu(items)` re-renders the open box (live data) keeping
  focus; `returnFocus` may be a function (rows that re-render).
- **Submenu**: an item `{ label, icon, submenu: { label, backLabel?, searchLabel?, items(query), footer?, emptyText?, onOpen? } }`
  gets a chevron (`aria-haspopup="menu"`, `aria-expanded`) and opens a second box (`.app-ctx-sub`, 18rem) beside the menu: to the
  right, flipped left when it would cross the viewport edge, clamped vertically (`submenuPosition`, pure and tested in
  `context-menu-rules.ts`). Without a search box or footer it is **plain** (`.app-ctx-sub-plain`, as wide as its items, itself
  `role="menu"`; with a search box it is a `role="dialog"` holding the `role="menu"` list). Below 576px it replaces the menu as a
  bottom sheet with a back button (tap the parent: no hover needed), and sits above the on-screen keyboard. Mouse: on hover (150ms), and
  hovering a sibling closes it (250ms). Click, Enter or → open it and focus its first item (or the search box). In it, ↑/↓ cycle through the search box and items, Tab
  switches between the box and the first item, Enter in the box takes the first match; Escape clears the search, then closes just the
  submenu (focus back on its parent item), as ← does; a second Escape closes the menu.
  Touch does not focus the search box, so the keyboard does not cover the list. `refreshSubmenu()` re-renders it.
- `bindContextMenu(root, { rowSelector, triggerSelector, getItems, label })` wires a list
  (delegated, rows may re-render): right-click, a 500ms long-press on touch/pen (cancelled by
  >10px movement; swallows the click that follows), the keyboard context-menu key / Shift+F10
  on a focused row (anchored to the row), and a visible ⋮ trigger in each row
  (`.btn-text.theme-secondary.btn-icon.btn-sm`, `aria-haspopup="menu"`, `aria-expanded`).
  The browser's own menu is suppressed **only on rows**, and kept on links/inputs and with Shift held.
- ARIA and keys: `role="menu"` + `role="menuitem"` buttons; ↑/↓ (wrapping), Home/End, Enter/Space;
  Escape and Tab close and return focus to the trigger/row; outside click, any scroll, resize and
  window blur close it (the closing tap or click does not also press a song row, nor anything under a sheet; on touch, nothing under it at all). Opened from the keyboard, focus goes to the first item. Coarse pointers get
  2.75rem items.
- **Song rows** use it through `song-reports.ts` (`bindSongMenu`, `songMenuItems`) everywhere, and the player bar's current song does too. The order is in 5.7; add new actions to `songMenuItems` and keep labels short.
- **Source ▸** has **Open in new tab** (`noopener`) and **Copy YouTube link**, or "Copy link"
  for a non-YouTube http(s) source. It exists only with a `youtube_id` or an http(s) source: no link, no item (never an
  empty submenu). Song rows and the player bar carry no source link of their own. A song not in the library: Play next, Add to queue, Add and Mark as
  broken are disabled, Source and Remove remain. The decisions are pure and tested in `song-menu-rules.ts` (`songSourceLink`,
  `sourceSubmenu`, `canRemoveFromPlaylist`).
- **Remove from playlist**: only on rows of the playlist on screen, and only when the viewer may edit it (`state.canEdit`;
  not the library, Radio, artist pages or the player bar). It is Edit mode's remove (`removeSong` in `queue.ts`: gone at once,
  `queue:remove`, the 6s **Undo** toast sending `queue:restore`, which puts it back at the same position); no confirm. The
  server checks the right to edit again.
- **Add to playlist** (`add-to-playlist.ts`, a submenu): search with `matchesQuery` (Turkish-aware), groups Pinned /
  Your playlists / Public playlists from `playlist-store.ts`, only `canEdit` playlists, and a fixed **New playlist** at the bottom (the usual
  dialog, "Create and add"; it stays on the page). Rows say "by … · Private", and "Already added" for the playlist on screen and the
  one playing, whose queues the page holds; such a row is still choosable. Goes through `addSongToPlaylist` (`add-to-playlist.ts`), the
  one way the web adds a library song to a playlist (this menu, the library's Add, the search page): `POST /api/playlists/:id/songs`;
  when the server answers `already_in_playlist` (the same library song / YouTube video is in it; another video of the same song is
  not a duplicate) the **duplicate question** opens (`confirmDialog` in `playlist-actions.ts`: "Already in “X”", "Already in this
  playlist. Add again?", Cancel focused first, primary "Add again"), and only a yes sends it again with `allow_duplicates`. A toast
  names the playlist. Nothing here touches playback or navigates.

**Replace with…** (`replace-dialog.ts`, an `.app-modal`, any approved user, on every library song: playlist
rows, library rows, the Broken tab, the player bar). One dialog, whatever is being
changed. Fields, top to bottom: a muted line naming the song, a warning alert with the song's report reasons (if any), the job
status, Title, Artist, Album, "YouTube or source link" with an icon link that opens the current one in a new tab (a real
`<a target="_blank">`, so playback goes on), and an optional audio file. **The primary button says what will happen:**

| What changed | Button | What happens |
| --- | --- | --- |
| A file is chosen (wins over the link, which is then its label) | Replace | Uploaded at once ("Uploading…"), the dialog closes. Refused while a downloader is running a job for the song; a job still waiting is dropped. |
| Another YouTube link, no file | Replace from link | A download job. The dialog stays, with the job's live status and percent. The song plays its old audio until the job is done and keeps the title, artist and album in the fields. |
| Only title, artist or album | Save | Saved at once, the dialog closes. The audio plays on. |
| Nothing | Save, disabled | |

As soon as a link is entered it is looked up (debounced; the server's metadata-only yt-dlp and oEmbed) and the line under the field
gives the video's title, channel and length. A warning alert appears when the length differs by more than 15 seconds and 10%: it
changes the song for everyone and there is no undo. A failed lookup is a muted note and does not stop anything. A red line under
the field, with the button disabled, says that the video belongs to another song (with its name) or that a replacement is
already running; the same video as now, in other words, is a muted "nothing to replace". Job status is a tinted alert: warning
while it waits ("Waiting for a downloader", with Stop waiting; the file field stays usable), primary while it runs (with a `.progress` bar), danger when it failed
(nothing changed), success when it is done. Only the requester sees the job; others see "Someone is already replacing this song".
Replace jobs also show on the Download tab, under "Asked for" on the profile, and in the dashboard's Download jobs.

**Pick the video** (`pick-dialog.ts`, rules in `pick-rules.ts`; an `.app-modal` with a 36rem card whose body scrolls).
It opens from the Download box before anything is queued, and only if there is
something to choose: a song the library already has is added without it, and an answer that arrives within 300ms
never flashes a dialog. The text stays in the input until the choice is made.

| Input | The dialog shows | Primary button |
| --- | --- | --- |
| Search text, Spotify track link | "Results for …" and up to five results, the first selected | Download ("Use the library song" when the selected one is in the library) |
| YouTube video link | That one video | Download |
| YouTube playlist link | Every video (the first 100) ticked, a count line with Select all / none, each row with **Swap** | Download n songs |
| Swap (of a playlist row) | The playlist's own video first, then five results for its title, the current pick selected | Use this one; Cancel becomes Back |

- A result is a `.list-group-item.pick-option` in a `role="listbox"`: 16:9 thumbnail (`.app-thumb.pick-thumb`), title,
  "channel · length", a success badge "In library", and a ghost icon link that opens it on YouTube in a new tab. The
  selected one is the accent tint plus a semibold accent title (`aria-selected`), never an edge.
- Keys: the listbox is one tab stop; ↑ / ↓, Home, End move the selection, Enter confirms from anywhere but a button,
  double-click confirms, Esc cancels (in Swap it goes back to the playlist). Focus is trapped and returns to the input.
- The playlist is a windowed list (`virtual-list.ts`, 4rem rows in `.pick-scroll`): a real checkbox and a Swap button
  per row, ↑ / ↓ move between rows, → opens Swap. An unticked row is dimmed; a swapped one gets a neutral "Swapped" badge.
  Alternatives are searched only when Swap is pressed, once per row.
- States: "Searching YouTube…"; "No videos found for …" with **Request it anyway**; and on a failed or rate-limited
  search a danger alert with **Try again** and **Take the first match without asking**. Both buttons do what happened
  before the dialog (a request or download by name). A held Enter never confirms, and the dialog closes by itself when
  the page changes or the playlist is left.

**Broken songs ("needs replacement").** A reported song shows a small muted-warning icon button
(`.song-broken-btn`, warning triangle, `aria-label` + `title` "Needs replacement — marked as broken
by n people") right after its title in library rows, queue rows and the player bar — never a text
badge on rows. Clicking it opens the details popover (count, each reason, reporter, time). The
"Mark as broken" dialog is an `.app-modal` card: preset reason buttons (Wrong song, Bad audio,
Cut off, …; `.active` when chosen), a free-text input (max 200, counter), Cancel + primary
"Mark as broken" / "Update". The library's **Broken** chip (`?tab=broken`, with the
count) is the Songs list filtered to reported songs with every report listed under the row; `/dashboard`
has a **Broken songs** section (reasons, reporters, per-report Dismiss, Dismiss all). Short labels
("Broken") are fine on tabs, cards and badges there. A report the player filed by itself (`auto`) has no reason: wherever
a reason is shown it reads "Failed to play (reported automatically)" (`reports.autoReason`), with a secondary "Automatic"
badge on `/dashboard`. Same icon, same count, and its owner edits or unmarks it like their own. The server stores one only
after checking the song itself; when it does not, the player says nothing and the song just stays greyed. `/dashboard` → Broken
songs shows an outline **Dismiss automatic (n)** button next to Refresh while there are any.

**Downloads tab** (`jobs.ts`, `?tab=downloads`).

The chip counts your waiting and running jobs. The page is
  a card with the Download box — text input (YouTube video / playlist link, Spotify track
  link or a search) with a one-line muted hint, "Add it to" `select.form-control` (the
  library only, or a playlist you can see; defaults to the playlist the library was opened
  from), primary "Download" button and next to it a status line with a small dot (success =
  a downloader is online, grey = none: "No downloader online — jobs wait until someone runs
  `la worker`"), a danger alert for errors — then "Your downloads": rows of your
  jobs (Download-box jobs and the jobs of songs you requested in a playlist), newest first.
  Row: thumb, title, one `fg-2` status line ("Waiting for a downloader", "Downloading on
  living-room-pc (Ayşe) · Uploading Artist - Title… 42%", "In the library: … · added to Road trip",
  "Failed: … (AGE_RESTRICTED)"), a muted origin line, a subtle status badge (warning
  waiting, primary downloading, success done, danger failed, secondary cancelled) and a
  grey Cancel (waiting) / Retry (failed, cancelled) button. Live over the socket
  (`jobs:update`, `workers:update`); a finished or failed Download-box job also toasts when
  the tab is not on screen. Song rows elsewhere in the library read "uploaded by
  <worker> (<owner>)" when a downloader uploaded them, plus "asked by <name>".

### 9.9 Profile and the Android page

- **Profile**: title, avatar + display-name card (the only place to edit your
  name/avatar; the chat and people panel show them); a **Language** card (the only language control:
  label + `select#language-selector`, English / Türkçe in their own names, a muted "Saved in this browser";
  `setupLanguageSelector` in ui.ts, stored by i18n.ts; login and pending have none and follow the browser);
  Sign out; last, the
  About card (version, Changelog, GitHub). The pending-approval card has no route here (app.ts stops at it).
  Approved accounts also get a "CLI tokens" card (`/profile#tokens` scrolls to it and focuses the label; it links to `/app`): label input + grey "Create token"
  button (the display-name Save stays the one primary), a success alert that shows a new
  token once (read-only input + Copy, a `pre` "how to use" snippet that scrolls sideways,
  Done), and a list group of active tokens (label, prefix, created, last used, danger
  Revoke). Then **Your activity** (`profile-activity.ts`, approved accounts, only ever
  your own; "Only you can see this" in the header): a one-line `fg-2` summary of counts,
  tabs (`.app-seg`) with count badges, on one line that scrolls sideways inside its outline when the column is too narrow — Uploaded (also by your downloaders), Asked for (song
  requests + Download-box jobs, with status badge and "uploaded by <worker> (<owner>)"),
  Fulfilled (what your downloaders fulfilled, with "asked by"), Downloaders (yours: name, jobs done, online /
  busy / offline badge; never host, OS or IP) — and one list group below them.
- **Android app** (`/app`, `app-page.ts`; `a[data-spa-link]` is its in-app link, so playback continues): title with back, `.app-narrow` column, no art, three cards.
  **Download**: the view's primary "Download APK" (GitHub's asset URL, new tab), a line of version · size · date, the SHA-256 with a grey Copy, a ghost link to all releases and "Needs Android 8 or newer". While checking, or when GitHub cannot be reached, a muted line replaces the button and the releases link stays.
  **Install**: numbered steps (`.app-steps`), then short notes with a bold lead-in: Play Protect, Updates, Developer builds. **Connect your account**: numbered steps quoting the app's Settings labels exactly (the app is English only, so the Turkish text keeps them in English; keep them in step with `SettingsScreen.kt`), the Address step showing this site's origin, a grey link to `/profile#tokens` and a Revoking note.
  A pending account gets the page too, from a link on its pending card: a warning alert says tokens need approval, and the tokens link is hidden. No sidebar or player there. iOS has no section.
- **/changelog**: navbar + narrow column of cards; Bootstrap and
  utilities only.

### 9.10 Dashboard

- **Dashboard** (`dashboard.ts`, `dashboard-admin.ts`; `/admin` 301s here): navbar (hamburger below 1024px),
  15rem section list (sticky, a drawer below 1024px; `#section` in the URL), main area up to 64rem. Until the admin login
  it shows only a centred login card (`#adm-gate`, no player bar, no sections); Log out is under the section list. Sections, one at a time, each `h2.h5` + a
  muted hint + a list group: **Overview** (stat cards, below); **Playlists** (public ones; private ones are only
  counted, never listed); **Users**; **Downloaders** (every `la worker` ever connected: name · owner, host /
  platform / OS, IP and versions in muted lines (a subtle warning "outdated" badge after an la version older than
  the one the server ships, `cli_outdated`), online / busy / offline badge, Refresh — the only place
  machine details appear); **Download jobs** (status filter select, counts, rows with requester, playlist, worker,
  error code, status badge and Cancel / Retry); **Broken songs** (see "Context menu"); **CLI tokens** (list, Revoke);
  **Song requests** (status filter, Dismiss); **Library** (search, Play, Delete). Downloaders, jobs and broken songs refresh every 10s.
  The dashboard does not start the app-wide player (the bar stays empty there), so Play is a preview on one in-memory `Audio`; this is the
  only exception to "one player".
  **Stat cards**: `.dashboard-stats` is `repeat(auto-fit, minmax(min(100%, 14rem), 1fr))`; every card is a `.card` (surface, `--app-border`
  outline, no shadow). One fact per line and no line wraps: `.stat-label` (`fs-sm fg-3`), `.stat-value` (`fs-2xl`), then optional
  `.stat-meta` lines (`fs-xs`) for what used to be crammed into the value: "1,234 private", "1,234 files", the warning-coloured
  "12 unregistered (1.2 GB)". Longer facts get a `.stat-meta` line, not a wider value.
- **Dashboard → Users, Allow new accounts**: a `.card.card-body` above the counts holding one
  `.form-field` with a Bootstrap `.switch` (`role="switch"`), its label (`fw-medium`) and a
  muted `fs-sm` hint; a second muted line says when the value is the server's
  `REGISTRATIONS_DEFAULT` (not saved yet). Toggling saves at once and toasts; a failed save puts the switch back.

### 9.11 Player and sound panel

`player.ts` is the only thing that touches `<audio id="audio-player">`; `player-bar.ts` does visibility and padding, `playback.ts` title, art, times and buttons.

- Listen-along strip (`#listen-strip`, `role="status"`, hidden when idle): one line in
  Small `--app-together` text with a headphones icon above the row (on phones above the mini player's row, and in the full player). Follower: "Listening along
  with Ayşe" + a `.btn-text.theme-secondary.btn-xs` "Stop listening along" (after the
  leader goes offline: "Ayşe went offline · stops after this song"). The person being
  listened to: "Ayşe and 2 others are listening along", no button. While listening
  along the second line reads "artist · Listening along with Ayşe" and the open button
  is disabled — never a playlist name (it may be private).
- Repeat cycles off → all → one and is kept in `listen-repeatMode`; no stored choice means **all** (`DEFAULT_REPEAT`). Radio never replays its list (`contextRepeat`), a follower never loops on their own.
- The room the bar (and on phones the tab bar) takes is `--app-player-height` on `body`; every fixed bottom element, toast and column uses it. The bar is above the library overlay (`--bs-z-fixed` + 1) and hidden on login and pending.
- Focus order: song, ⋮, transport, seek, sound, queue, friends, mute, volume. The seek input keeps a 40px hit area on touch.

**Sound panel.**

The listener's own sound settings (`#sound-panel` in `index.html`; `sound-panel.ts`; settings in `sound.ts` /
`sound-settings.ts`, kept in this browser as one versioned object, `listen-sound`, next to repeat and shuffle; never
synced to the account). Each listener hears their own; listening along uses the follower's own (speed aside).

- **Opening**: `#sound-btn` (`aria-haspopup="dialog"`, `aria-expanded`, `aria-controls`; its label says "(changed)"
  and the sleep countdown when they apply). A non-modal `role="dialog"` box labelled by its title: an `--app-overlay`
  surface with a `--app-border-strong` edge, `--app-panel-radius` corners and `--bs-box-shadow-lg`, 24rem wide, above
  the player bar's right end (`bottom` = `--app-player-height` + a gap) and left of the chat column when it is docked
  (`right` = `--app-social-inset` + a gap), so it never covers the bar or the chat. Below 576px it is a sheet across the
  window (a gap each side) above the bar; from the full player it covers that. Its body scrolls inside; it is never taller than the room above the bar.
- **Closing**: the × button, the sound button again, Escape, or a press outside. Focus moves to the panel on opening and
  back to the sound button on closing (not after a press outside).
- **Sections**, top to bottom, divided by `--app-border-subtle` lines:
  - **Speed**: a `.form-range` over nine steps (0.5×-2×; arrow keys move one step; `aria-valuetext` "1.25×"), the value
    beside the label, Reset. While listening along a note says it plays at 1× and the listener's speed comes back after.
  - **Sleep timer**: a status ("Off", "Stops in 14:32", "Stops at the end of this song"; `role="timer"`), Cancel timer,
    an `.app-seg.app-seg-fill` of 15 / 30 / 45 / 60 min / End of song (`aria-pressed`), and a custom field (minutes or
    h:mm, 1 minute to 12 hours) with Start; a wrong value shows a danger line under it.
  - **Equalizer**: a `.switch` (on/off), Reset, a `select` of presets (Flat, Bass boost, Treble boost, Vocal / speech, Rock,
    Electronic, Classical / acoustic, Small speakers, Custom: too many for a segmented control at 360px), then ten band
    rows (frequency, slider -12..+12 dB in half-dB steps whose fill runs from 0 dB in the middle, value). Dragging a band
    makes the curve Custom and switches the equalizer on; so does choosing a preset. Off, the rows are dimmed.
  - **Volume boost**: a slider 0..+100% (steps of 5), Reset, a note on the limiter. A warning-coloured status line under it
    when effects cannot run ("off on this device", "start with your next tap", "this browser cannot").
  - **Skip silence**: a `.switch`, on by default, and a note (not while listening along).
- **Phones and tablets** (coarse pointer or a mobile browser): above the equalizer, a note that effects can stop the music
  when the screen locks or the browser is in the background, and a switch "Use them on this device anyway". Until it is on,
  the equalizer and boost controls are disabled and nothing of Web Audio runs.
- Volume and mute stay where they are (the player bar); the boost multiplies after them.

### 9.12 Friends and Activity

One `aside#social-panel`, driven by `social.ts`; shown by body classes, never `[hidden]`: `has-social`, `social-collapsed` (remembered), `social-route` (`/social`). Collapsing returns focus to the rail. Present on every signed-in page, next to the pending card, and on `/dashboard` when the browser is also signed in to the app.

- **Chat**: a scrolling list (`.chat-scroll`) of messages — avatar, bold name, faint time,
  then the text in `fg-2`, `white-space: pre-wrap`; consecutive messages from one author
  within 5 minutes drop the avatar/name. Newest 50 first; scrolling to the top loads the
  next older page (keyset cursor) and keeps the scroll position. Text is always escaped;
  http(s) URLs become links (`target=_blank`, `rel="noopener noreferrer nofollow"`).
  Composer at the bottom: `.input-group` with the input and a primary send icon button.
  Admins (admin cookie) get a small danger trash button per message (on hover; always on
  touch screens), with a confirm.
- **People**: two lists of rounded rows (no dividers) under section labels, "Online · n" and
  "Offline — n". Row (Discord-like, no buttons in it): round avatar (photo, emoji or
  initials) with a presence dot (success = online, grey = offline), name (+ subtle "you" /
  warning "pending" badges), and one activity line: an animated three-bar equaliser
  (`.person-eq`, still under reduced motion) + "Title · Artist" in `--app-together` while playing,
  muted pause icon + "Paused · Title" when paused, nothing when idle, "Last seen 5m ago"
  when offline. Offline rows are dimmed.
- **Person card**: the whole row is a `role="button"` (`aria-haspopup="dialog"`; the selection tint while its card
  is open); click or Enter / Space opens a `context-menu.ts` popover (`kind: 'popover'`, `{ html }` item)
  anchored under the row — a **bottom sheet** below 576px (`sheet: true`, page dimmed).
  It shows a big avatar + presence ("Online" in green / "Last seen …"), the current song
  (cover thumbnail or a music placeholder, "Listening to" with the equaliser or "Paused",
  title, artist, "from <playlist / Music Library / Radio>" only when the viewer may see it),
  "N listening along" when they have followers (a count from `people:listeners`, no
  names), and one full-width action: primary **Listen along**, or tonal **Stop listening
  along** while you follow them (or whomever they follow). Disabled with a muted hint for
  yourself, offline / idle people and unapproved accounts. Escape closes and focus returns
  to the row; Tab stays inside; it re-renders live while open. A private playlist's name
  or id is never sent to anyone but its owner, so the card shows only the song.
- **Activity** (`activity.ts`, rules in `activity-rules.ts`): a list of rounded rows (no dividers), one row per download job of
  anyone, newest first by when it was asked for, so a row never moves while its state changes. Row: a 2.25rem
  thumbnail (the video's, else the music placeholder); the title on one line with an ellipsis and the status
  badge at its right (the Download tab's badges: waiting, downloading, done, failed, cancelled); the status
  sentence in `fg-2`, built like "Your downloads" (`jobStatusText`), up to three lines, except that a failure's reason
  is a fixed sentence for its error code (`activity.fail.*`, "Download failed" for an unknown code) and progress is
  "Searching" / "Uploading 42%": the downloader's own text is never shown here; then a faint
  line "Asked by Ada · for <playlist> · 5m ago". The playlist is a link and is there only when the server
  sent it, which it does only to someone who can open that playlist. A waiting or running row has a bright
  title and its badge; finished rows have a quieter title (no tint: the accent tint means selected or playing).
  No buttons: it is for watching, and cancel / retry stay in Library → Download. A progress tick rewrites one
  text node; rows keep their elements, so thumbnails do not reload and nothing flickers. The newest 60 jobs
  plus everything still active; empty state "No downloads yet. …".
- **Unread**: messages from others that arrive while the chat is not on screen (panel
  collapsed or on another tab, page hidden, or the browser tab in the background) count up on
  every `[data-social-unread]` badge (player bar, rail, the Friends tab, the phone tab bar, pending card) and
  reset when the chat is shown.

Every page works from 320px wide without sideways page scroll. Check 320, 390, 768, 1010, 1160 and 1440.

## 10. Android shell and navigation

- **Full width, no page panel.** The page colour is behind everything, edge to edge with light system icons. Content scrolls under nothing: mini player and tab bar sit on an opaque page-coloured block.
- **Three tabs**: **Home**, **Search**, **Library**. 64dp, icon over a 12sp label; the current one has an `accentSubtle` pill behind the icon and `accentFg` icon and label. Drawn by hand, no `NavigationBar`. Each tab keeps its back stack; tapping the current tab goes to its root, again scrolls to the top; on Search it focuses the field. Back from any tab's root returns to Home, then leaves.
- **Library** is the old Library, Playlists and On device in one place: kind chips **Playlists, Songs, Artists, Albums, Downloads**. The last chosen is remembered. The download queue's count is on the Downloads chip and the Library tab.
- **Settings** is the gear at the end of Home's and Library's title row. Signed out, Home shows the sign-in page; Library ▸ Downloads still works.
- **On its side** (under 480dp high, 600dp or wider) bars share a line so that lists keep three rows or more: the tabs stand next to the mini player as icons, and Library's buttons next to its kind chips, without the title.
- The update notice is a dismissible card at the top of Home only, `together` tint and outline.
- The app is English only, as today. Labels match the web's English ones.

Everything the app calls exists on the production server today and answers the app's `lam_` session (checked against this commit): `/api/library` with `sort=relevance`, `/api/artists`, `/api/artists/:key/songs`, `/api/stations/all`, `/api/stations/all/songs`, `/api/playlists` and its songs, pin and move routes, `/api/playlist-folders`, `/api/jobs`, `/api/jobs/picks`, `/api/me`, `/api/app/latest`. If one fails with 404 on an older self-hosted server, its section is hidden, not an error.

## 11. Android screens

- **Home**: 6.1, title "Home". Pull to refresh. Saved answers first, per server and account. Offline: tiles for downloaded playlists, Jump back in with what can play, no network shelves.
- **Search**: the field is at the top, 48dp, and is the page. 6.3. Typing waits 250ms. Offline it searches the phone ("Searching this phone"). **Search YouTube for “…”** under the results is later (12).
- **Library ▸ Playlists**: title row with +, kind chips, filter chips, list tools, rows (48dp cover, name, "by you · 320 songs", downloaded mark, pin). Pinned first. **Pin** is NEW on Android: `pinnedByMe`, `PUT|DELETE /api/playlists/:id/pin`.
- **Library ▸ Songs**: a search in the default order asks for `sort=relevance` and the sort reads "Best match", because the plain sorts do not fold Turkish letters. Count, Play and Shuffle at the end of the tools row, filter chips Downloaded and Broken. **Play and Shuffle take the whole result** (`listAll`), not the 100 loaded rows as today; playback starts at once from what is loaded. "Download all" is in the page's ⋮.
- **Library ▸ Artists / Albums** and their pages (**NEW**): 5.2, 5.3, 9.7. An artist page's ⋮ has Download all.
- **Radio** (**NEW**): from Home's tile; the page and its rules are the web's (9.3). `RadioOrder` ports `radio-order.ts`. The next round is added when the last song starts. Shuffle reorders what plays, or starts Radio when nothing from it is loaded.
- **Playlist**: header (5.2); action row Play, Shuffle, **Download** (an icon toggle with the states below), **Add songs**, ⋮ with Edit; the status line under the facts. List tools. Edit mode as today: handle, remove with Undo, Done; custom order, no search.
- **Add songs** (**NEW**; editors): a page over the playlist (the mini player and tabs stay), search field, then Recently played and Recently added until you type. A row has a + that becomes a check. Data: `GET /api/library`, `POST /api/playlists/:id/songs`; `already_in_playlist` in the answer shows "Already in this playlist".
- **Add to playlist**: a bottom sheet instead of the dialog, with search (**NEW**), New playlist first, covers of initials; only `editable` ones. Adding says where, with Undo.
- **Library ▸ Downloads**: the old On device: running queue, downloaded playlists, songs on their own; search and sort; total size; "Find songs already in the folder".
- **Shuffle** in an action row or a tools row starts the list shuffled; while that list plays it is the shuffle setting, with the dot.
- **Add to queue with nothing loaded** plays the song.
- **Full player and queue**: 5.10, 5.11. The full player lays `maxresdefault.jpg` over `hqdefault.jpg` where a video has it. **Settings**: the same cards and texts, `raised`, no header band.

### Android behaviour that stays

**Downloaded playlists.** A playlist's action row has a **Download**
toggle: the download icon (outlined when off, a ring while it runs, the filled `success` circle when on), and under the facts
its status line while on (`PlaylistDownloadLine`: the mark + *Downloaded · n songs · size* / *Downloading n of
m* / *Waiting for Wi-Fi* / *Paused while offline* / *Download stopped: …* in `danger` with a **Retry**
/ *No longer available*); ⋮ has *Download* / *Stop downloading*. Turning it off
asks with a dialog (Cancel, secondary *Keep songs*, solid danger *Remove*). Playlist rows and song
rows carry the mark before their muted line. Downloads lists the downloaded playlists first (cover,
name, status line), then the songs downloaded on their own. Offline, songs that are not on the phone
are dimmed (cover at 45%, muted title, "not on this device").
- Song covers: the public thumbnail through Coil's own client (never the session), the saved cover offline. Rows that are downloading show the ring; tapping it cancels.
- A reported song has the warning icon after its title, a real button with a TalkBack label. Broken rows show reasons, who and when.
- Controls reach 48dp, test tags stay resource ids. Kept: `song:`, `playlist:`, `menu:`, `mini-player`, `full-player`, `player:*`, `edit-entry:`, `drag:`, `download-switch`. Tabs become `tab:home`, `tab:search`, `tab:library`; chips `kind:<name>`, `filter:<name>`; `queue`, `queue:<n>`.

## 12. New features, ranked

| # | Web | Data |
| --- | --- | --- |
| 1 | Queue: panel, Play next, Add to queue, visible shuffle order | player state |
| 2 | Sort by any column, search by artist too, playback in the shown order | queue in memory |
| 3 | Phone: bottom tabs, mini and full player | existing |
| 4 | Recents: Jump back in, recent searches, sort by recently played | `localStorage` |
| 5 | Library as one continuous list; plays the whole result | `GET /api/library` |
| 6 | Artist links and Go to artist; artist page search and sort | `GET /api/artists…` |
| 7 | Search kind chips and browse page | existing |
| 8 | Home: Recently added, Friends listening | `GET /api/library`, presence |
| 9 | Albums | `GET /api/stations/all/songs` |

| # | Android | Data (all exist today) |
| --- | --- | --- |
| 1 | Queue screen, Play next, Add to queue, reorder | Media3 |
| 2 | Home | playlists, library, artists, recents |
| 3 | Search tab over songs, artists, playlists | `sort=relevance`, `/api/artists` |
| 4 | Search and sort inside a playlist and every other list | loaded lists |
| 5 | Artists and artist pages, Go to artist | `/api/artists…` |
| 6 | Add songs from inside a playlist; search in Add to playlist | library, playlist songs |
| 7 | Radio | `/api/stations/all/songs` |
| 8 | Recents, pins | local store, pin routes |
| 9 | Albums | `/api/stations/all/songs` |
| 10 | Later: sleep timer, resume the queue after the app was killed, request a song from YouTube (`/api/jobs/picks`, `/api/jobs`), folders | Media3, local, existing |

Not planned: likes, play counts and "popular" (no data; would need tables), lyrics, crossfade, chat and listening along on Android (they need the socket).

## 13. Where every feature lives

| Feature | Web | Android |
| --- | --- | --- |
| Play, pause, next, previous, seek, shuffle, repeat | player bar; mini + full player | mini + full player, notification, car |
| Speed, sleep timer, equalizer, boost, skip silence | sound button (bar, full player) | not there (sleep timer later) |
| Volume, mute | player bar from 768px; phones: the device's keys | device keys |
| Listen along, followers strip | Friends ▸ person card, Home ▸ Friends listening; strip on the player | no |
| People, chat, unread | right panel ▸ Friends; phone tab Friends | no |
| Download activity of everyone | right panel ▸ Activity; `/social` has the tab on phones | no |
| Global search, links, YouTube, playlist import | top field, `/search` | Search tab (library part) |
| Library songs | Library ▸ Songs | Library ▸ Songs |
| Requests, Download box, your downloads | Library ▸ Requests, Downloads | no |
| Broken songs: list, mark, edit, unmark, reasons | Library ▸ Broken, song menu, icon | Songs ▸ Broken chip, song menu, icon |
| Replace with…, source links | song menu | no |
| Artists, Radio | sidebar, Home, Library chips | Library ▸ Artists, Home ▸ Radio |
| Playlists: create, rename, visibility, delete | sidebar, Home, ⋮ | Library ▸ Playlists, ⋮ |
| Pins | sidebar row, playlist page, ⋮ | ⋮ |
| Folders | sidebar | later |
| Edit mode, remove with Undo, clear | playlist page | playlist page |
| Share link and QR | playlist page ▸ Share | no |
| Save a playlist's files | playlist ⋮ ▸ Download all | Download toggle, kept in sync |
| Single download, open in another app, delete | no | song menu, Library ▸ Downloads |
| Downloaded playlists and their settings | no | playlist page, Downloads, Settings |
| Profile, avatar, language, CLI tokens, your activity, about, sign out | avatar / profile icon | account, sign out and about in Settings |
| Android app page | Profile ▸ About, `/app` | update card on Home, check in Settings |
| Server address, test connection, music access, storage | no | Settings |
| Collapse and drag the columns | sidebar toggle, handles | no |
| Admin | `/dashboard` | no |
| Android Auto | no | unchanged |

## 14. Accessibility

- Text 4.5:1, control parts 3:1, from the table in section 2. `faint` is never used for information on an overlay, a pressed row or a tint.
- State is never colour alone: selected has weight and `aria-current` / `selected` semantics, playing has the equaliser and "playing" in its label, toggles have a dot and `aria-pressed`, chips a check.
- Every icon-only button has a name (`aria-label` + `title`; `contentDescription`). Decorative icons are hidden.
- Focus is always visible. Opening a sheet, dialog or the full player moves focus in, traps it while modal, and returns it. The queue panel is not modal.
- Real `<button>` / `<a>` first. A clickable row has `tabindex="0"`, a role and Enter / Space; its inner links are reachable by Tab.
- Sort heads have `aria-sort`; the result count of a search is a polite live region; track changes are not announced.
- Touch: 48dp on Android, 40px on the web with a coarse pointer, and 8px between neighbours. Swipes always have a button that does the same. TalkBack: drag has Move up / Move down actions.
- 200% zoom and Android font scale 1.3 and 2.0: rows grow, nothing is cut except with an ellipsis.
- Both web locales have every string. Turkish takes no plural after a number, and is about a third longer: check chips, tabs and menu items in `tr` at 320px.

## 15. Web CSS and Bootstrap

**Bootstrap 6 stays as the base and its look is fully overridden.** It gives the reset, form controls, utilities and cascade layers that 1,200 lines of `index.html`, every template in `src/` and `changelog.html` are written with; ripping it out would rewrite all that markup for no visible gain. Its look comes from variables, so `theme.css` replaces all of it: palette, font, radii, buttons, inputs, chips, lists. New components (`.song-row`, `.chip`, `.list-tools`, `.page-head`, `.queue-*`, `.full-player`, `.tab-bar`) are our own classes and use tokens only. `.card` and `.list-group` remain for forms, settings and the dashboard; song and playlist lists stop using `.list-group`'s borders.

| File | Loaded by | What it holds |
| --- | --- | --- |
| `frontend/vendor/bootstrap-6.0.0-alpha.1/` | every page | Bootstrap, vendored |
| `frontend/vendor/figtree-5.2.10/` | every page | the font |
| `frontend/theme.css` | every page | tokens, Bootstrap mapping, shared components (buttons, chips, inputs, rows) |
| `frontend/app.css` | `index.html` | layout and the app's own components |

### Bootstrap version

**6.0.0-alpha.1** (the only 6.x release on npm when this was set up; `next` dist-tag).
It is a pre-release, and its API differs from Bootstrap 5:

- Buttons are `.btn-solid` / `.btn-outline` / `.btn-subtle` / `.btn-text` combined
  with a theme class (`.theme-primary`, `.theme-secondary`, `.theme-danger`,
  `.theme-success`, `.theme-warning`). Plain `.btn` is a neutral grey button.
  There is no `.btn-primary`.
- `.btn-icon` is a square icon button. Sizes: `.btn-xs`, `.btn-sm`, `.btn-lg`.
- Badges: `.badge` (+ `.badge-subtle` + theme class). Alerts: `.alert.theme-*`.
- Responsive utilities use a prefix: `sm:d-inline`, `md:d-none` (escaped `sm\:` in CSS).
- Spacing scale is finer: `1`=.25rem `2`=.375rem `3`=.5rem `4`=.75rem `5`=1rem
  `6`=1.25rem `7`=1.5rem … `12`=3rem. So `p-3` is **0.5rem**, not 1rem.
- Text colour utilities are `fg-*` (`fg-3` = muted, `fg-primary`), font sizes `fs-xs|sm|md|lg|xl|2xl…`.
- Checkbox: `<input type="checkbox" class="check">`. Select: `select.form-control` (no `.form-select`).
- Range: `<div class="form-range"><input type="range" class="form-range-input"></div>`;
  the filled track is painted from `--bs-range-fill` (0..1). `ui.ts` keeps it in step
  on user input; after setting `.value` from code call `syncRangeFill(input)` from `ui.ts`.
- `.card-header` is `flex-direction: column`; add `flex-row` when you `d-flex` it.
- Adjacent `.card-body` siblings get a divider line between them; use one body if you don't want it.
- Modals are `.dialog` (native `<dialog>`), offcanvas is `.drawer`. **We do not load
  Bootstrap's JS**: our overlays are plain elements (9.8).

To upgrade: `npm pack bootstrap@<version>`, copy `dist/css/bootstrap.min.css`, its map and
`LICENSE` into a new `frontend/vendor/bootstrap-<version>/`, update the `<link>` in the three
HTML files, delete the old folder, and re-check the notes above. The version in the path busts
caches (Cloudflare rewrites cache headers, so never reuse a path for new content).

### CSS layers

Bootstrap 6 ships its CSS in cascade layers:
`colors, config, root, reboot, layout, content, forms, components, custom, helpers, utilities`.

- Token overrides (`:root { --bs-… }`) in `theme.css` are **unlayered** and win by coming after Bootstrap.
- All other rules in `theme.css` and `app.css` go inside **`@layer custom { … }`**. That beats
  Bootstrap's components regardless of specificity, but **utilities still win**, so `d-none`,
  `mb-3`, `text-truncate` on an element always work. Never write unlayered rules.
- `[hidden]` is `display: none !important` in Bootstrap's reboot layer and beats everything;
  the JS shows/hides with the `hidden` attribute, so don't fight it.

### Adding something

- **A view**: a `<div id="…-view" class="view">` in `index.html`, registered in `ui.ts` `showView` and `router.ts`. Statically imported: an old tab must never fetch a renamed module.
- **JS-rendered markup**: selectors on ids, `data-*` and hook classes, never on styling classes. Escape everything.
- **Icons**: inline SVG, Material paths, `fill="currentColor"`, `aria-hidden="true"`; 20px in buttons, 24px in tab bars. Android: `core/designsystem/Icons.kt`.
- **A standalone page**: the `<head>` of `changelog.html`, Bootstrap and `theme.css` only.
- Before finishing: 320px and desktop, `tr`, keyboard focus, the console.
