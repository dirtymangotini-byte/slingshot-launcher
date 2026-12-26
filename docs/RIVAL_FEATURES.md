# How Slingshot compares with Nova Launcher, Smart Launcher and other launchers

Updated 2026-12-26 for **Slingshot 2.0.13** (small wins patch after 2.0.12).

This file compares the features Mango asked about, side by side, and says what Slingshot does
about each one. The full research with a source link for every claim, the date each source was
read and "not found" / "not verified" marks is in
[LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md). The ranked build list is in section 4 of that
file and in [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).

The rule for every row: free, local, no account, no analytics, no tracking. Anything that
stays out is listed with its reason here and in [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).

## Versions read on 2026-12-25

- **Nova Launcher 9.0.8** on Google Play (listing updated Dec 22, 2026), **9.0.9** rolling out
  through mirrors (Dec 23, 2026). Owned by Instabridge Sweden AB since Jan 2026. The official
  beta page still ends at 8.1.1 BETA (Jun 2024), so the current beta build is **not verified**.
  Sources: https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher ,
  https://www.apkmirror.com/apk/instabridge-sweden-ab/nova-launcher/ ,
  https://novalauncher.com/beta , https://novalauncher.com/nova-is-here-to-stay .
- **Smart Launcher 6.6**, newest announced build 034 (official Telegram channel); Play listing
  updated Dec 1, 2026; the Play version string itself is not shown on Play. Sources:
  https://docs.smartlauncher.net/products/faq/changelog/6.6 ,
  https://www.smartlauncher.net/blog/the-sticky-update , https://t.me/s/smartlauncher .
- **Lawnchair 16 Beta 1** (`v16.0.0-beta1.0`, Dec 23, 2026), the base of Slingshot.
  Sources: https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0 ,
  https://lawnchair.app/blog/lawnchair-16 .
- **Pixel Launcher 17 (907)** per third-party trackers (no Google version number published).
  **Niagara Launcher 1.16.43** (Dec 24, 2026, GitHub channel). **Action Launcher 53.0** (Play,
  Oct 11, 2026). **Kvaesitso v1.42.2**, **Olauncher v6.9.17**, Trebuchet (LineageOS),
  Fugueti (Lawnchair 16 fork), Neo-Launcher (dormant) and LaunchTime. Details and sources in
  [LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md).

## Comparison table

| Feature | Nova 9.0.x | Smart Launcher 6.6 | Slingshot 2.0.0 | Decision | Reason |
|---|---|---|---|---|---|
| App categories and automatic sorting | Smart Folders from 8.1 ("Nova can automatically organize your apps into Smart Folders"); no automatic category list in the 9.0.x notes read. FAQ says drawer items sort alphabetically, no manual sort | Automatic category sorting; user categories; "Custom app sorting" needs Pro; category bar in the App page; alphabetical index on the App page (build 031) | **Yes (1.9.0).** 12 built-in categories plus your own; suggestion from the Android category and a built-in package list; hand choice wins and stays on update; grouping: flat (default), sections, category pages; one sort order everywhere (A to Z, most used, recently installed, recently used) | **Built, local and free** | Smart Launcher's app list leaves the phone only with explicit consent for server sorting. Slingshot uses local rules, so no list is shared and no Pro tier is needed |
| Flower grid (icon groups) | No. Folders and Cards | App page grouped by categories; "Icon Groups" named in the docs. Explicit "flower grid" drawer style name: not verified in the pages read | **Partly (1.9.0): flower grid in the app drawer.** Packed honeycomb layout with its own row count (3 to 10). Home screen Icon Groups stay out | **Built for the drawer** | Home Icon Groups need a widget-like container, a database field and an editor; listed high in the ranked build list |
| Adaptive icons and icon packs | Thousands of icon themes; themed icon pack on Play. "Adaptive icons" as a named feature: not found | Icon packs, adaptive icons; 5 shapes free, 30 with Pro; 6.6 better icon pack colour support | **Yes.** Icon packs, adaptive shapes, themed icons, "use icon pack for all apps" | **Equal** | Already in the base plus the 1.2.0 addition |
| Search across apps and the web | Apps, contacts, services, "Micro Results" (calculations, unit conversions, package tracking), shortcuts inside apps (9.0.8), Google web suggestions | Apps, contacts, web, calculations, unit conversions, shipment tracking, search shortcuts (weather, date, battery, notification count), file search (build 034); custom providers need Pro | **Yes.** Apps, contacts, files, web providers, calculator, launcher settings search, offline unit conversion (2.0.0) and **Play Store suggestions plus a universal dock search bar (new in 2.0.1)**: the dock bar opens Slingshot search with sources for apps, contacts, files, Android settings shortcuts, Play Store and web; web provider choice Google, DuckDuckGo or Bing; old direct-to-Google action kept as a toggle | **Equal on core and units; shipment tracking stays out** | Shipment tracking needs an online carrier service. Slingshot answers the offline parts locally and sends only the typed words to the web or Play Store suggestion service |
| Weather clock | A Weather card (moved to Nova Now in 8.1). "Weather clock" as a feature: not found | Built-in weather widget; AccuWeather provider since build 010; Smart Widgets include clock, clock with weather and weather | **Yes, as cards of the Combo widget (1.8.0).** Clock card and local weather card (Open-Meteo, last known coarse location, no account) | **Built** | Fits free, local, no account |
| Notification badges | Prime only: Dynamic Badges, Notification Dots or Numeric Dots; cannot mix two types | Badges in the app page need Pro; notification count option | **Yes.** Notification dots from the base, with count, colour and contrast options in Slingshot settings | **Equal, and free** | Badges are not behind a paid tier in Slingshot |
| Gesture anywhere | Prime: pinch, swipe, two-finger swipe, double tap; 9.0.9 edge swipe to any app or action (Prime). Gestures inside other apps: not found | Gestures and hotkeys; 6.6 two-finger pinch and rotate with "consistency across all home pages"; four full screen gestures; per-icon swipe actions; two-finger gestures need Pro | **Partly.** Home screen gestures (double tap, swipe, pinch in/out, two-finger rotate, left/right edge swipe, news panel), per-icon swipe gestures, drawer pinch. Gestures inside other apps: not built | **Equal on the home screen; stays out elsewhere** | Gestures inside other apps need an always-on accessibility service; only the optional sleep action uses accessibility |
| Hide and lock apps | Hide apps (Prime); hidden apps still show on the home screen and in search. Lock apps: not found | Hide apps free with PIN or fingerprint; Private Space button can open Samsung Secure Folder | **Hide apps: yes** (base). **App lock: no** | **Hide: equal. App lock stays out** | Lawnchair rejects a launcher-level lock because it is not a security boundary; Android Private Space is the right tool |
| Feed panel | Nova Now: cards left of the home screen, part of an online service; Google/Smartspacer feed with an extra swipe; Nova Google Companion | "Your Feed": RSS reader, reading mode, topic browsing, provider filtering, **bookmarks**, better RSS handling (6.6) | **Yes (1.8.0), plus saved stories (2.0.0).** Off by default. Google News RSS UK top stories, topics, keyword search, built-in BBC/Guardian/Sky/Reuters feeds, add any RSS or Atom URL. **New: a bookmark button on each story and a Saved chip; saved stories stay on the phone and survive Clear cache** | **Built** | RSS and saved stories need no account. Reading mode inside the panel is ranked next |
| Widget stacks | Widget stacks: not found. 8.1 "Cards" (app cards, widget cards) | Widget Stack holds several widgets and scrolls between them; stacks can hold icon groups (build 032), remember their cover; popup widgets need Pro | **Yes (1.8.0).** Combo widget stacks clock, weather, headline, calendar, battery and now playing. It holds Slingshot's own cards only | **Built for Slingshot cards; other apps' widgets ranked next** | An open widget container for other apps' widgets needs a new host view, database fields and a drag model |
| Quick lock | Double tap to sleep | Smart Display Off through accessibility (Pro) | **Yes, free.** Sleep gesture action through an optional helper or device admin | **Built, and free** | Fits the rules |
| Multi-row dock with pages | Customizable dock; dock placement improvements (8.0.18) | New in 6.6: multiple rows and columns, widgets and multiple dock pages | **Yes (base):** dock rows 1 or 2, dock columns, dock pages. More dock rows and columns ranked next | **Mostly equal** | Base dock covers rows, columns and pages; more rows is a small follow-up |
| Backup and restore plus Nova import | Local or cloud backup; 9.0.8 keeps widgets when restoring on the same phone | Local backup; **Nova backup import (6.6)**; missing items keep their place; newer-version backups refused | **Yes.** `.slingshotbackup` file, restore, Nova backup import with a log (1.7.0). **New in 2.0.0: the backup also holds Slingshot's own data** (app categories and sort, news sources and saved stories, Combo widget stacks) | **Equal, with local extras** | Lawnchair's backup covered the layout and Lawnchair settings only; 2.0.0 adds the Slingshot files. Older backups without them leave current files alone |
| App drawer side drawer and edge swipes | Edge swipe to app or action (9.0.9, Prime) | Not a separate feature | **Yes (1.2.0):** left/right edge swipe action, side drawer | **Equal** | Taken from Lawnchair PR #7698 |
| Subgrid placement | Yes: "snap icons and widgets in between grid cells" | Fluid Grid System with precise placement; foldable and landscape layouts (6.6) | **Yes (2.0.1).** Home screen -> Widgets -> Subgrid placement: a drop in the second half of a cell sets a half-cell X/Y offset for icons and widgets, stored in the item database (schema 34) | **Built** | Nova's exact snap rule is not published. Chosen rule: second-half snap, whole-cell overlap checks, no offset at the grid edge |
| Drag an app between categories | Not applicable (no automatic categories) | Yes in the App page | **Yes (2.0.1).** In sections or category pages mode, long-press a category header or tab to turn on drag mode, then drag an app onto a tab or header. Edit categories keeps working | **Built** | The drop writes the same per-app override as Edit categories, so it survives an app update |
| Home screen Icon Groups | No | Yes (flower / honeycomb / arch groups as widgets) | Not built | **Ranked next** | New container, database field and editor |
| Widgets and widgets in dock | Widgets, subgrid, fit improvements (9.0.8) | Smart widgets, widget picker with Smart and Apps tabs | **Yes.** Widget picker, resize, widgets in the dock (from Lawnchair 16 base) | **Equal** | Base features |
| Google Discover feed | Nova Now plus optional Google feed | News page uses its own RSS reader | Not built; the news panel covers it | **Stays out** | Discover has been broken in third-party launchers since late 2026 (Lawnchair 16 notes) and needs the Google app |
| AI themes and AI widgets | Nova 9 AI Themes, AI widgets, Nova Agents | No | Not built | **Stays out** | Needs an online AI service and an account |
| AMOLED pure black | Dark theme with pure black backgrounds (AMOLED option in Nova themes) | AMOLED and immersive mode need Pro | **Built (2.0.13).** Icon style -> Theme -> Pure black dark theme: #000000 for settings, sheets, drawer, folders, header and bottom sheet in dark theme; light theme unchanged; status bars black | **Built, free** | Simple surface override, no new renderer or permission. A custom folder colour wins |
| Ultra immersive home screen | Status bar options; navigation bar changes need Prime or system tools | Immersive mode needs Pro | **Built (2.0.13).** Gestures and inputs -> Ultra immersive hides status and navigation bars on the home screen only; both return when an app or panel opens. Gestures can be harder to use; the first swipe may only reveal the bars again | **Built, with limits** | Uses the standard WindowsInsets controller; some ROMs may refuse to hide the navigation bar |
| Scheduled dark theme | Night mode schedule in Nova settings (time window or follow system) | Dark theme follows system or schedule | **Built (2.0.13).** Icon style -> Theme -> Dark theme schedule: Follow system (uses Android 12+ dark switch) or a start/end time window, default 20:00 to 07:00, wraps past midnight. Manual Light/Dark still wins | **Built, free** | Local SharedPreferences value, included in backup and settings schema |
| Swipe up on a folder (large folder view) | Folder styles are popup/immersive; swipe up on folder icon is not a listed gesture | Folder styles and gestures; large folder view is a folder style | **Built (2.0.13).** Folders -> Swipe up on a folder: swipe up on a folder icon opens it as a full-screen grid, swipe down closes it. Normal tap still opens the small popup; cover mode keeps its own swipe-up action | **Built, off by default** | The popup stays the default, as asked |
| Face-down screen off | Not found | "Face down to lock" style gestures are not in the public 6.6 notes read | **Built (2.0.13).** Gestures and inputs -> Face-down screen off: proximity sensor on the home screen only, no new permission. No sensor -> row disabled with a plain reason | **Built, with limits** | Turning the screen off still uses the existing Sleep action method (root, accessibility or device admin); some phones report the sensor as near at max range |
| Drawer letter index | Alphabet fast scroll in the app drawer (base) | Alphabetical index on the App page (build 031) | **Built (2.0.13).** App drawer -> Advanced -> Drawer letter index: A-Z plus # down the right edge of the vertical drawer; tap or drag jumps to the first app in that letter. Shows only in the flat name-sorted vertical list with at least 20 items; hidden in paged, grouped and flower modes | **Built, off by default** | Local list mapping only, no network |
| Liquid Glass and hidden-app blur | Blur officially not supported (FAQ) | Liquid Glass theme (6.6); blur needs Pro | Not built | **Stays out** | Needs a new theme renderer; the base keeps blur and the Material 3 Expressive look. Pure black and ultra immersive are now built (2.0.13) |
| Paid tiers | Free with ads; Prime yearly or lifetime ($29.99 lifetime on Play); Nova Plus layer named in notes, price not verified | Pro via subscription or lifetime; exact price not verified | No paid tier | **Stays out** | Slingshot is free with no ads and no paid tier |
| KWGT backup import | No | Smart Launcher Pro | Not built | **Stays out** | Paid tier and a separate app |

## What 2.0.13 built (small wins)

1. **Pure black dark theme**: Icon style -> Theme, true #000000 surfaces and black status bars in dark theme only.
2. **Ultra immersive**: Gestures and inputs, hide both system bars on the home screen only; restored when an app or panel opens. Gestures can be harder to use.
3. **Dark theme schedule**: Icon style -> Theme, Follow system (Android 12+ switch) or time window default 20:00 to 07:00, past-midnight handled. In backup and settings schema.
4. **Swipe up on a folder**: Folders, swipe up opens a full-screen grid, swipe down closes; the normal small popup stays the default.
5. **Face-down screen off**: Gestures and inputs, proximity sensor while home is visible, no new permission; row disabled with a reason when no sensor exists. Screen off uses the existing Sleep action method.
6. **Drawer letter index**: App drawer -> Advanced, A-Z plus # for the flat name-sorted vertical drawer with enough apps; hidden in paged/grid/flower modes.

## What 2.0.1 built (patch after 2.0.0)

1. **Drag an app to a category page tab or section header** (Smart Launcher App page):
   long-press a header or tab in the drawer to enter drag mode, drag an app onto a category,
   the same override store as Edit categories is written.
2. **Subgrid placement on the home screen** (Nova "snap icons and widgets in between grid
   cells"): Home screen -> Widgets -> Subgrid placement, half-cell X/Y offsets in favorites
   (schema 34 and migration), applied on drop and at layout.
3. **Universal dock search bar** (Mango's request, Nova search style): the dock bar opens
   Slingshot search with apps, contacts, files, Android settings shortcuts, calculator and
   units, Play Store suggestions and web suggestions; new Dock search bar settings screen with
   source switches, web provider (Google, DuckDuckGo, Bing) and the old direct-Google toggle.

## What 2.0.0 built from the research

1. **Offline unit conversion in search** (Nova Micro Results, Smart Search unit answers):
   `UnitConverter` converts length, mass, volume, time, speed, data (binary multiples) and
   temperature in the search answer row, for queries like "5 km to miles", "10 kg in lb",
   "100 f to c" or "1 gb = mb". Same calculator setting, nothing sent out.
2. **Saved stories in the news panel** (Smart Launcher 6.6 bookmarks): a bookmark button on
   each story, a Saved chip at the start of the chip row, newest first, up to 300 stories,
   kept when Clear cache runs.
3. **Backup and restore now includes Slingshot's own data**: app categories and sort, news
   panel sources and saved stories, Combo widget stacks. Older backups without these files
   leave the current files alone.
4. **New research page**: [LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md) covers 12 launchers
   with a source link for every claim, read dates and a ranked build list.

## What 1.9.0 built (categories, sorting and flower grid)

1. **App categories**: 12 built-in categories plus your own, local suggestions, hand choice
   kept on update, Edit categories with Up/Down order.
2. **Drawer grouping**: flat, sections by category, category pages with a bar.
3. **One sort order everywhere**: A to Z, most used, recently installed, recently used.
4. **Flower grid**: packed honeycomb drawer layout with its own row count (3 to 10).

## What 1.8.0 built from the earlier review

1. **News panel** (Smart Launcher's Your Feed, Nova Now feed): off by default, RSS and Atom
   feeds, topics, search, on-phone cache, plain error reasons.
2. **Combo widget** (Smart Widgets and Widget Stack): clock, local weather, headline,
   next calendar event, battery and now playing in one card.
3. **Comparison and gap list**: this table and the 1.8.0 section of
   [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).

## What stays out and why

- **AI themes, AI widgets, Nova Agents** (Nova 9): online AI service and account.
- **Server-side automatic sorting** (Smart Launcher): would send the app list to a server.
- **Reading mode inside the news panel**: ranked next, not in 2.0.1.
- **Home Icon Groups, other apps' widgets in a widget stack, gestures inside other apps**:
  too big for this patch; each has a short plan at the top of
  [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).
- **Blur of hidden apps and Liquid Glass themes**: separate rendering path; Smart Launcher puts
  them behind Pro.
- **App lock with PIN**: Lawnchair rejects it as a false sense of security; Android Private
  Space is the correct tool.
- **Google Discover integration**: broken in third-party launchers as of December 2026.
- **Paid tiers, KWGT import, shipment tracking**: paid tiers, a separate app, or an online
  service.
- **Gestures inside other apps**: needs an always-on accessibility service.

## Earlier rounds (what 1.1.0 to 1.7.0 took from this review)

- **1.1.0**: home and drawer scroll effects engine; Nova hidden apps, icon and label sizes,
  margins, drawer grid, drawer background and search bar toggles from the backup; Nova action
  tokens.
- **1.2.0**: "use icon pack for all apps" (Lawnchair PR #7697), edge swipe gestures and side
  drawer (PR #7698), pinch on the home screen for the page overview, pinch in the drawer for
  grid columns, multi-row dock with pages.
- **1.3.0**: assignable pinch in/out actions and "Show page overview" for Nova "Show previews";
  lip rework.
- **1.4.0**: per-folder colour (new folder column and schema migration 33), folder sorting.
- **1.5.0**: Immersive folder skin, home search bar position, page indicator styles, two-finger
  rotate gesture.
- **1.6.0**: most used and predicted rows at the top of the app drawer, local-only usage counts
  and optional learned places.
- **1.7.0**: Nova import fixes (stream reading, entry choice, SQLite checks, rollback) and the
  import log with copy, save and share; settings search across Slingshot settings.
