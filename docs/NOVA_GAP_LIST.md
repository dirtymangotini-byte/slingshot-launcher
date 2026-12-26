# Nova Launcher feature gap list (updated 2026-12-26, Slingshot 2.0.15)

Base: Lawnchair `16-beta` (Lawnchair 16.0.0-beta1.0), which carries AOSP Launcher3 from Android 17 and targets SDK 37.
This list says what Lawnchair already does, what Slingshot adds, what is done in 1.4.0 and earlier versions, what is still open, and what is not possible on Android.
See [NOVA_MENU_MAP.md](NOVA_MENU_MAP.md) for the Nova settings and interaction map.
See [LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md) for the December 2026 research across Nova 9, Smart Launcher 6.6, Lawnchair 16, Pixel Launcher, Niagara, Action Launcher and the open source launchers, with a source link for every claim and the ranked build list.
See [FREE_PLACEMENT.md](FREE_PLACEMENT.md) for the free placement design, storage, backup and limits.


## Done in Slingshot 2.0.15 — part 2 of 2 (bundled release)

- **Smoke test and perf fixture**: the CI emulator test opens every Slingshot settings screen by deep link, runs settings search, opens the news panel, an open folder, the icon group dialog and the icon group app picker, and fails on a crash or empty UI. It enables a debug-only 320-app synthetic drawer fixture first. See [CI_LAUNCH_TEST.md](CI_LAUNCH_TEST.md). Limits: API 35 emulator, not a real phone; synthetic apps are not installed APKs.
- **Fast return-home**: `SlingshotPerf` logs launch-to-usable time on each cold start and warm resume, a debug row shows the last time, the drawer pre-inflates lazily, resume work waits for the first drawn frame, and Performance mode turns off launcher animations and page effects. Honest limit: before/after phone timings were not measured; only emulator CI logs and the debug row exist.
- **Backup preview and round-trip**: restore shows contents and what will be replaced before restoring; backups now cover the Slingshot settings files that were missing. Learned usage data, saved article text, the crash notification flag, widget host data and live wallpaper source still do not round-trip. The JVM round-trip test covers codecs and an in-memory layout fixture, not the Android staged restore.
- **Simple mode**: hides advanced rows (free placement, prediction rules/data, integration details, drawer effects) and matching search results; saved choices are kept.
- **Help pages**: Switching from Nova, Your data (accurate to the manifest and code; no account, ads, trackers or analytics), and OEM gesture help for Samsung, OnePlus and Xiaomi with the honest limits that system Home/Back/Recents cannot be replaced by a launcher.
- **Release**: version 2.0.15 (versionCode 29); no database schema change (stays 39). See `CHANGELOG.md` for the single bundled section.

## Built for 2.0.15 — part 1 of 2 (now shipped in 2.0.15)

These changes are on `main` for the bundled release. The release (tag, APK, release notes,
`android-latest`, CHANGELOG entry and version bump) comes in part 2.

- **Free placement (optional home screen mode, off by default)**: Home screen -> Widgets -> **Free placement** and **Alignment guides**. Icons, folders, groups, widgets and stacks can sit at page-relative free positions and sizes. While dragging, guides snap to page and item edges, centres and equal gaps. A long-press **Resize icon** row (apps and shortcuts) and **Free size** in the icon group editor resize an icon or group when the mode is on. Stored as four `favorites` columns (`freeX`, `freeY`, `freeW`, `freeH`, permille of the page), schema **39** with `downgrade_to_38: []`, and in `.slingshotbackup` as `free_placement.json` plus the database rows. Limits and details are in [FREE_PLACEMENT.md](FREE_PLACEMENT.md): home pages only, widgets move but do not free-resize, overlaps are not resolved, and the mode was not viewed on a device.
- **Drawer search actions**: typed queries can now act as well as open apps.
  - `message <contact>` opens the SMS composer for a device contact. A missing contact says **No contact matches "..."** and still shows app results. Without contacts permission the row says so in plain words and never asks.
  - `play <query>` sends `ACTION_MEDIA_PLAY_FROM_SEARCH`. It plays through whichever installed music app accepts it; if none does, the row says no music app was found.
  - `call <contact>` uses `ACTION_CALL` only if the call permission is already held; otherwise it opens the dialer with the number and says so. No permission is requested.
  - Web and contact results keep working.
  - Dock search bar settings has a **Search actions** section with three switches (message, music, call), each with a plain description and its limit. Settings search has matching rows.
  - Limits: contact matching uses device contacts only; message and call use only permissions already held, so on a fresh install they show the honest disabled reason until the user grants contacts (and call) elsewhere; music depends on the installed media app; `play` does not force a specific player. No new permissions.
- **Security and data-safety fixes from [CODE_REVIEW.md](CODE_REVIEW.md)**:
  - **H1 XXE**: `NovaPrefsParser` rejects DOCTYPE/entity declarations, disables DTDs, external entities, entity expansion and XInclude, accepts only the Nova `<map>` XML subset, rejects UTF-16/NUL input and caps input at 4 MB.
  - **H2 updater**: download URL must be https on this app's own GitHub release path; redirects are followed only to https GitHub asset hosts; the local file name is fixed; download size is capped; the downloaded APK's SHA-256 is checked against the release asset `digest` before install; a mismatch is refused with a plain message and the partial file is deleted.
  - **M1 Compose progress**: update progress is delivered on the main dispatcher; the update screen shows the exact download refusal reason.
  - **M2 backup/import ZIP limits**: one shared `ZipSafety` helper caps entry count, per-entry size and total uncompressed size, and rejects absolute paths, `..`, drive paths, NUL bytes, encrypted entries and symlinks. Used by Slingshot backup restore, the readable-entry reader, Nova archive extraction and the file-descriptor fallback.
  - Unit tests cover each fix: `SecurityFixesTest.kt`.
- **Tests**: free placement, search actions and security suites are new; the full local unit suite has 324 tests, 0 failures (2.0.14 had 286 in this tree). The release build was not run in part 1.
- **Not done / still open**: the other CODE_REVIEW findings (M5-M9 except schema M6, L1-L12; see the status line on each finding) were not in part 1's scope. Release tag, APK, release notes, `android-latest`, CHANGELOG and version bump are part 2.

## Done in Slingshot 2.0.14 (popup widgets and dragging into stacks)
- **Popup widgets (Smart Launcher, Niagara)**: long-press a home screen or dock app icon and choose **Popup widget**. If the app has no widget, the row stays in the menu, disabled, and says **No widget for this app**. A live widget is bound with the launcher's existing widget host and `AppWidgetHostView`, shown at the widget's real size with scroll and taps going to the widget, and the host view and widget id are released when the popup closes. A widget already on a page is not touched. Limits: home and dock only, not the app drawer; when an app has several widgets the first one listed is shown; a widget that needs a setup screen is refused with a plain message and must be added from the widget picker; a provider that refuses to draw in a popup or throws while binding gets the normal cannot-show message. The popup lives in its own window, so a system dialog or keyboard opened by the widget closes or covers the popup. Nothing new is saved in backup because a popup is not an item.
- **Drag a widget into and out of a widget stack**: long-press a widget on a page and drag it onto a stack. The same cell drop outline the launcher uses for icon drags shows over the stack, and the widget id moves into a new stack page on drop. To take a page out, open the stack editor and choose **Drag out current page**, then long-press the stack and drag the page to an empty home cell; it becomes a normal widget again with the same widget id. Dropping on an occupied cell or cancelling the drag leaves the stack unchanged. Limits: a one-page stack cannot lose its last page; a page that still needs setup, or an icon group page, cannot be dragged out. Stack, icon group and icon drags keep their existing behaviour. Long-press on a widget now starts the drag directly instead of the old Add to stack popup; the stack editor still has Add widget.
- **Drag an icon group into a widget stack**: in edit mode, long press and drag an icon group onto a stack. It becomes a group page and reuses its `icon_groups` row, the same way the 2.0.7 icon group pages work. A normal long press on a group still opens the group editor. Limits: offered on home screen cells only, not inside folders or the dock.
- **Search and words**: settings search now finds **Popup widget**, **Drag a widget into a stack** and **Drag an icon group into a stack** with plain descriptions. The long-press menu row is **Popup widget** / **No widget for this app**; the stack editor has **Drag out current page**.
- **Backup and schema**: a stack with a dragged widget page or icon group page round-trips through `.slingshotbackup` (`launcher.db` plus readable `widget_stacks.json`, now version 2, which still reads version 1). The launcher database schema is 38 with a compatible `downgrade_to_37` entry in `res/raw/downgrade_schema.json`; the stack tables themselves did not change. Older backups without version 2 still restore.
- **Tests**: stack page insert, remove and move (widget in, widget out with its id kept, group in), move after eject, backup version 2 round trip with a widget and a group page, old version 1 still loads, popup lifecycle (host view released and widget id deleted once on close, failed bind or view cleans up), popup rules, menu and search strings, and the whole existing suite.

## Done in Slingshot 2.0.13 (small wins, six settings)
- **Pure black dark theme (AMOLED)**: Icon style -> Theme -> Pure black dark theme (off by default). In dark theme, Compose surfaces (settings, sheets, panels) and the drawer, folder, header and bottom sheet use true #000000 instead of dark grey, and the status bar and navigation bar scrim stay black. Light theme is not changed. A custom per-folder colour still wins over pure black. Limit: blur and Liquid Glass themes remain out.
- **Ultra immersive**: Gestures and inputs -> Ultra immersive (off by default). Hides the status bar and navigation bar on the home screen only, with transient swipe reveal. Both bars return as soon as an app or panel opens, and again on pause. Limit: gestures can be harder to use because the first swipe may only bring the bars back; some ROMs may ignore a launcher's request to hide the navigation bar.
- **Dark theme schedule**: Icon style -> Theme -> Dark theme schedule (follow system by default). Follow system uses the Android 12+ dark theme switch. Time window defaults to 20:00 to 07:00, with start and end time pickers; a start later than the end wraps past midnight. Manual Light or Dark still wins. Stored in `slingshot_small_wins.xml`, in `.slingshotbackup` as `small_wins.json`, and in `docs/slingshot-settings.schema.json`.
- **Swipe up on a folder**: Folders -> Swipe up on a folder (off by default). Swipe up on a folder icon opens the folder as a full-screen grid; swipe down on that open folder closes it. A normal tap still opens the small popup, which stays the default. Limit: a folder in cover mode keeps its own swipe-up action (launch the cover app); swipe up expands only folders without cover mode.
- **Face-down screen off**: Gestures and inputs -> Face-down screen off (off by default). The proximity sensor turns the screen off when the phone is face down on a flat surface while Slingshot is the visible app on the home screen. No new permission is added. If the phone has no proximity sensor the row is disabled and says so. Limits: the screen-off call uses the existing Sleep action method (root, accessibility or device admin); without one configured, the Sleep helper is shown or the screen stays on. It does not act in other apps or on the lock screen. A value equal to or below the sensor's maximum range counts as near.
- **Drawer letter index**: App drawer -> Advanced -> Drawer letter index (off by default). A to Z plus # runs down the right edge of the vertical app drawer; a tap or drag jumps to the first app in that letter. It shows only when the drawer is a flat vertical list sorted by name with at least 20 items, and is hidden in sections/category pages, paged mode and the flower grid.
- **Tests**: schedule window including past midnight and equal times, effective theme choice, letter index mapping and show rules, face-down helper rules, settings JSON round trip, backup keys and schema coverage, and settings search rows. The emulator launch test stays green.

## Done in Slingshot 2.0.7 (icon groups)
- **Home screen icon groups** (ranked item 2 in [LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md); Smart Launcher Icon Groups): one home screen item (favorites itemType 13) that shows two or more apps as a small grid of icons inside a normal cell, each one tap from launch. A 1x1 group shows a 2x2 grid of four icons and a larger group shows up to nine in a 3x3 grid; extra apps sit behind a **+N** tile that opens them as a list. Create from the home screen long-press **Icon group** option (multi-select picker) or by dragging one app icon onto another (folders keep their old behaviour). Long press a group to reorder, remove, add, pick Auto/2x2/3x3, resize, **Ungroup** to single icons, or delete; an app's long-press menu has **Add to group**. Data: `icon_groups` and `icon_group_apps` tables, schema 36 with a non-destructive 35 to 36 upgrade, downgrade schema 36, `.slingshotbackup` with a readable `icon_groups.json`; a missing app after restore shows as a labelled placeholder. The flower/honeycomb/arch container looks are not built; the group is a tidy grid.
- **Icon groups as widget stack pages** (Smart Launcher 6.6 build 032): the stack editor has **Add icon group** and the widget picker **Widget stack** tab has an **Icon group** button. The stack's swipe paging and touch rules apply; taps launch the small icons. Stack pages store `kind` and `groupId`; `widget_stacks.json` keeps them.
- **Tests**: grid size and more-tile rules, order, add/remove, ungroup, persistence, backup round trip, missing app placeholder, stack with a group page, older backups and the schema statements. The emulator launch test also checks the new `icon_group_apps` and `icon_groups` tables.

## Done in Slingshot 2.0.6 (widget stacks)
- **Widget stacks** (ranked item 1 in [LAUNCHER_RESEARCH.md](LAUNCHER_RESEARCH.md)): one home screen block with two or more real app widgets as pages. Pick two or more widgets from the **Widget stack** tab in the widget picker; swipe up or down to change pages (dots, short settle animation, optional haptic tick in Home screen settings). Long press a stack to reorder, remove, open/set up, add a widget, resize and delete pages; long press a single widget for **Add to stack** when a stack exists. Touch rule: horizontal gestures and gestures that start on vertically scrollable widget children go to the widget; clear vertical swipes elsewhere page the stack. Data: favorites itemType 12, `widget_stack_pages` table, schema 35 with a non-destructive 34 → 35 upgrade, downgrade schema 35, restore re-binds pages or shows a labelled placeholder for a missing provider, and `.slingshotbackup` includes the stacks in `launcher.db` plus a readable `widget_stacks.json`. Apps and folders as stack pages (Smart Launcher icon groups) are not in 2.0.6.

## Done in Slingshot 2.0.1 (patch after 2.0.0)
- **Drag an app to a category page tab or section header** (ranked item 1): in Sections by category or Category pages drawer mode, long-press a category header or tab to turn on drag mode. Long-press an app and drag it onto a tab or header. On drop the app gets the same per-app category override that Edit categories writes (`CategoryDrop` + `AppCategoryStore.setOverride`), so it survives an app update and the drawer refreshes. Edit categories keeps working. Long-press a header or tab again to leave drag mode.
- **Subgrid placement on the home screen** (ranked item 2): Home screen -> Widgets -> Subgrid placement (off by default). Half-cell X and Y offsets are stored on each item (`favorites.subgridX`, `favorites.subgridY`; database schema 34 with a migration) and laid out in `ShortcutAndWidgetContainer`. A drop in the second half of a cell sets the half-cell offset. Nova's exact snap rule is not published; the chosen rule keeps whole-cell overlap checks and sets no offset at the right or bottom grid edge. The setting file `slingshot_subgrid.xml` is in backups.
- **Universal dock search bar**: the dock search bar opens Slingshot's own search (mobile search row in the drawer with direct focus) instead of launching the Google app. Sources: installed apps, contacts, files on the device (photos, videos, audio), Android settings shortcuts, calculator and unit answers, Play Store suggestions (new `PlayStoreSearchProvider`, `PlaySuggestions`), web suggestions via the chosen provider. Each result opens the right place: browser search, Play Store search page, the file or the app.
- **Dock search bar settings** (Slingshot settings -> Dock -> Search bar settings -> Dock search bar, also in settings search): Apps, Contacts, Files, Settings shortcuts, Play Store suggestions, Web suggestions and Calculator and unit answers on or off; web provider Google, DuckDuckGo or Bing (new `BingWebSearchProvider`); "Keep the old direct Google search" toggle. Contacts and file permissions are asked only when their source is turned on. The row says that nothing leaves the phone except the typed words sent to the web or Play Store suggestion service.
- **Defaults**: calculator and unit answers, settings shortcuts and Play Store suggestions are on by default; contacts and files stay off until turned on with permission.
- **Backup**: also includes `slingshot_subgrid.xml` and `slingshot_dock_search.xml`.
- **Versioning**: from 2.0.1, small improvements ship as patch versions in 0.0.1 steps (2.0.1, 2.0.2, ...), not major version bumps.
- **Tests**: category drop targets, subgrid snapping, web provider choice and Play Store suggestion parsing.

## Done in Slingshot 2.0.0 (from the December 2026 launcher research)
- **Offline unit conversion in search**: length, mass, volume, time, speed, data (binary multiples) and temperature, in queries like "5 km to miles", "10 kg in lb", "100 f to c" or "1 gb = mb". It uses the existing search answer row and the calculator setting; no network.
- **Saved stories in the news panel**: a bookmark button on each story and a Saved chip at the start of the chip row. Saved stories stay on the phone, newest first, up to 300, and Clear cache does not remove them.
- **Backup and restore includes Slingshot's own settings**: app categories and sort choice, news panel settings (sources and saved stories) and Combo widget stacks (`slingshot_app_categories.xml`, `slingshot_news.xml`, `slingshot_combo.xml`). Older backups without these files leave the current files in place.
- **Research docs**: `docs/LAUNCHER_RESEARCH.md` (new), updated `docs/RIVAL_FEATURES.md`, this list, CHANGELOG and README.
- **Tests**: 11 unit conversion tests and 7 saved stories tests.

## Ranked next (from the December 2026 research, biggest switching pain first; updated for 2.0.1)
Items 1 and 2 (drag to category, subgrid placement) are done in 2.0.1; widget stacks are done in 2.0.6 and home screen icon groups are done in 2.0.7. The rest, in rank order:
1. **Home screen Icon Groups (DONE in 2.0.7; flower / honeycomb / arch container looks are not built).** Smart Launcher Icon Groups are done as tidy icon grids in 2.0.7 (see above), with an editor and stack pages.
2. **Widget stacks that hold other apps' widgets (DONE in 2.0.6).** Smart Launcher, Action Launcher, Niagara; built with an app widget host pager, `widget_stack_pages` table, backup and restore.
3. **Gestures inside other apps ("gesture anywhere")** (Smart Launcher full-screen gestures). Plan: an optional accessibility service that only listens for edge swipes and edge double taps, off by default, collects no data, with a plain explanation before it is enabled. Medium; privacy-sensitive.
4. **Reading mode in the news panel (DONE in 2.0.12; no JavaScript, honest failure states).** Smart Launcher Your Feed: in-panel article view and reader toggle.
5. **Search shortcuts beside the search bar** (Smart Launcher 6.6: weather, date, battery, notification count). Plan: small local chips from on-phone data next to the search field. Small to medium.
6. **Local card page like Nova Now** (Nova Now is an online service). Plan: a local page with shortcuts, saved stories and Combo cards only; no online feed. Medium.
7. **More dock rows and columns** (Smart Launcher 6.6 dock; widget stacks and dock widgets already in the base). Plan: allow 3 dock rows and a dock column count in Dock settings. Small to medium.

Stays out (with reason):
- **App lock with a PIN**: Lawnchair rejects a launcher lock because it is not a security boundary; Android Private Space is the right tool.
- **Google Discover integration**: broken in third-party launchers as of December 2026 (Lawnchair 16 notes); the news panel covers the need.
- **AI themes, AI widgets, Nova Agents, online smart category sorting, paid tiers, KWGT import, shipment tracking**: online services, accounts, paid tiers or a separate app.
- **Liquid Glass theme, blur of hidden apps**: separate renderer; Smart Launcher puts them behind Pro.

## Done in Slingshot 1.9.0 (Smart Launcher categories, sorting and flower grid)
- **App categories**: 12 built-in categories plus categories you add; suggestion from the Android category and a built-in package list; a hand choice per app is kept on update; Edit categories (change an app's category, Up/Down order, add and remove).
- **Drawer grouping**: flat list (default), sections by category, category pages (category bar at the top). Works with search, hidden apps, most used and predicted rows, drawer folders and the drawer row count.
- **Sorting**: one setting everywhere (A to Z, most used, recently installed, recently used), also for apps inside drawer folders.
- **Flower grid**: packed honeycomb drawer layout with its own row count (3 to 10).
- **Settings**: App categories, Drawer grouping, Sort apps, Edit categories, Flower grid and Flower grid rows in App drawer; all in settings search.
- **Tests**: category suggestion, grouping and the four sort orders.

Stays out (with reason):
- Home screen Icon Groups: **built in 2.0.7** as icon groups (icon grids with an editor and stack pages). The flower / honeycomb / arch container looks are still not built; the drawer flower grid covers the packing request.
- Server-side automatic sorting: Smart Launcher used a server lookup of the app list. Slingshot uses local rules only, so no app list leaves the phone.
- Dragging an app between categories inside the drawer: replaced by Edit categories (tap an app, pick a category).

## Done in Slingshot 1.8.0 (from the Smart Launcher and Nova comparison)
- **News panel** (off by default): Google News RSS UK edition top stories, topics and keyword search; built-in BBC News, The Guardian, Sky News and Reuters feeds; add any RSS or Atom URL; headline, source, time and thumbnail; tap opens the browser; one cache file per feed on the phone; plain reasons with saved headlines on no network, slow feed or broken feed. Open it by swiping the last home page left, swiping in from the left edge (when no other left-edge action is set), or the new "Open news panel" gesture action / shortcut. Settings group: on/off, sources on/off, add a source, refresh interval, clear cache, privacy note.
- **Combo widget**: one resizable widget in the normal widget picker that stacks clock, local weather (Open-Meteo, last known coarse location), news headline, next calendar event, battery and now playing. Tap, swipe or the small arrows flip the cards; setup screen for the cards and size (Small 2×2, Medium 4×2, Large 4×3); several widgets can be added. Calendar permission is asked only when the calendar card is picked; notification access is only offered for the now playing card.
- **Comparison**: `docs/RIVAL_FEATURES.md` is now a table with feature, Nova 8/9, Smart Launcher 6.6, Slingshot 1.8.0, decision and reason, with sources from the Smart Launcher site, changelog and Google Play notes.
- **Unit tests**: feed parsing (RSS and Atom samples, broken and empty feeds, HTML and entities, dates), cache round trip, staleness and fetch-failure fallback, combo stack order, wrap and fallbacks.

## Stays out in 1.8.0 (with reasons)
- **App categories and automatic sorting** (Smart Launcher): needs a new drawer section model (category table, rules, section UI) beside the base tabs and folders. Slingshot keeps the drawer, Nova drawer tabs import and folders.
- **Flower grid / icon groups** (Smart Launcher): needs a new container view, drag-and-drop inside it, a database field and an editor. Folders, dock and pages already cover grouping.
- **Blur of hidden apps and home screen blur themes** (Smart Launcher Pro, Liquid Glass): needs a separate app-rendering path; Smart Launcher puts blur behind Pro. Slingshot keeps its own background colour and opacity options.
- **Dragging other apps' widgets into the combo stack** (Smart Launcher Widget Stack): the combo widget is a Slingshot widget with its own six cards; an open widget container needs a new host view, drag model and database field.
- **Smart Search extra answers** (unit conversion, shipment tracking, custom search providers): online answers or Smart Launcher Pro features. Slingshot keeps apps, contacts and web providers.
- **Gestures inside other apps** ("gesture anywhere"): would need an always-on accessibility service. Home screen gestures, drawer pinch and edge swipes are covered; only the optional sleep action uses accessibility, as a helper the user picks.
- **AI themes, AI widgets and Nova Agents** (Nova 9): online AI service and account.
- **Nova Prime / Smart Launcher Pro tiers and KWGT import**: Slingshot has no paid tier; KWGT is a separate app.

## Done in Slingshot 1.7.0
- **Nova import fixed**: the backup file is copied through `ContentResolver.openInputStream` with an `openFileDescriptor` fallback (streams are copied to a local temp file first). `nova.xml` wins over the consent-only `com.teslacoilsw.launcher_preferences.xml` in any archive order; `launcher.db` and other `.db` / `.xml` entries and a raw SQLite file are accepted; the `favorites` table is found by its columns; an encrypted or unusually compressed entry, an XML file picked instead of the backup, and unknown files fail with a clear reason. `RestoreDbTask.performRestore` is checked and the restored database verified; the previous launcher database and grid settings are saved and put back on failure, so a failed import leaves the setup untouched.
- **Nova import log**: every import records the file opened (name, size, first bytes), archive entries (names, sizes, compression, encryption flag), SQLite version, schema version, every table and column with row counts, each setting key with raw value marked decoded / unmapped / skipped, and exceptions with message and stack. It never records app names, icons, titles or other personal content. The import screen has a "View import log" row with Copy, Save .txt and Share (Android share sheet); after a failure the reason and log show expanded.
- **Settings search**: search box at the top of the Slingshot settings list. Filters every Slingshot setting by title and description across all groups, shows each result with its group, and opens that setting's screen on tap. Empty query shows the normal list.
- **Unit tests**: fake Nova 8 (`backup.db` + `shared_prefs/...xml`) and Nova 9 (`nova.db` + `nova.xml` + consent xml + extras) backups check import, entry choice and log output; settings search filter and registry tests.

## Added in Slingshot 1.6.0 (beyond Nova's settings)
- **Most used row** at the top of the app drawer: ranks apps by launcher launch count on this phone, shows the top N (1 to 8, default 5), uses the drawer icons and actions, skips hidden apps, and appears on the main drawer tab only. App drawer settings → Most used and predicted → Show most used apps, Apps in the most used row, Reset usage data.
- **Predicted row** at the top of the app drawer: local-only ranking from recent launches with a 72 hour half-life decay, time of day, day of week, and the current learned place. App drawer settings → Most used and predicted → Show predicted apps, Apps in the predicted row.
- **Optional location**: "Use location for predictions" is off by default, asks for the location permission itself, learns places on the phone (Home = most late night launches, Work = other place with most weekday work-hour launches), and uses the current place as a ranking signal. Turning it off removes saved coordinates. No network, no account.
- **Limits**: launch counts cover apps opened through the launcher (home, dock, folders, drawer), not apps opened from Recents. Both rows are hidden while search results show and do not appear on the work tab.

## Done in Slingshot 1.5.0
- **Immersive folder skin**: Folders settings → Folder style, Window or Immersive. Immersive opens the folder full screen (available width and height), makes the background opaque with square corners, hides the folder name, and keeps the folder open/close clip animation from the icon to the full screen. Nova `folder_window_config` style IMMERSIVE maps to it and WINDOW maps to Window.
- **Home search bar position**: Home screen settings → Home search bar, Off, Top or Above the dock. Off is the default. Top shows the workspace search bar and hides the dock search bar. Above the dock shows the dock search bar and hides the workspace search bar. Off hides both and does not place a search-bar-only top row. The bar style stays in the dock search bar settings.
- **Look pass**: navy splash with the Slingshot icon; folder opacity default 67%; dock bottom factor 0.8; drawer fast scrollbar off by default; popup rows 52 dp to 48 dp; settings headings, row text and insets tightened. See docs/NOVA_FEEL.md.

## Done in Slingshot 1.4.0
- **Per-folder colour**: each folder has its own background colour. The folder database has a new `folderColor` column and schema version 33 has a working migration. The colour applies to the folder icon (from the folder colour setting when it is 0) and to the opened folder. The folder Edit sheet has a "Folder colour" row with Default and six colours. Nova `folder_colors` and `folder_sort` keys are imported when present.
- **Folder sorting**: each folder can be sorted by Manual, Name A–Z or Name Z–A. The folder database has a new `folderSort` column. The folder Edit sheet has a "Sort apps" row. The sort is applied when the folder contents are read, so the folder preview and the open folder show the sorted order. Nova `folder_sort` is imported when present.
- **Two-finger rotate**: new gesture row "Rotate with two fingers" in Gestures and inputs. A separate angle detector measures the turn; 30 degrees runs the chosen action. The touch is only taken after the turn passes the threshold, so pinch and other two-finger gestures still work.
- **Page indicator style**: Dock settings → Page indicator style, Dots or Line. The Line style draws a track with a moving thumb. Imported from Nova `desktop_scroll_indicator` DOT or LINE; other Nova styles stay in the "not decoded" report.
- **Dock side margins**: Dock settings → Dock side margins, None, Small, Medium, Large or Extra large. Imported from Nova `dock_width_margin` (NONE, SMALL, MEDIUM, LARGE, XLARGE).
- **App drawer rows**: App drawer settings → App drawer rows, 3 to 8. 5 rows = 100 % cell height; the row count maps to the cell height factor. Imported from Nova `drawer_grid` rows or `drawer_app_grid_rows`.
- **Drawer folder order**: App drawer settings → Folders before apps, on by default. When off, drawer folders are placed after the apps. Imported from Nova `drawer_folders_before_apps`.
- **Nova import report**: the keys above are no longer listed as not decoded; they are checked by unit tests.

## Done in Slingshot 1.3.0
- **Assignable pinch gestures**: two-finger pinch in and pinch out on the home screen each run a chosen action. New rows in Gestures and inputs: "Pinch in with two fingers" (default: Show page overview) and "Pinch out with two fingers" (default: no action). New action "Show page overview". Pinch in the app drawer still changes grid columns. Imported from Nova `gesture_pinch` and `gesture_pinch_out`.
- **Nova "Show previews" action** now opens the page overview instead of the recent apps screen.
- **Nova night mode** (`night_mode`): AUTO/SYSTEM follows the system, ALWAYS/ON/DARK sets dark, NEVER/OFF/LIGHT sets light. Unknown values stay in the "not decoded" report.
- **Nova screen orientation** (`screen_orientation`): AUTO turns screen rotation on; PORTRAIT turns it off (portrait only). LANDSCAPE is reported as not applied because Slingshot has no landscape lock.
- **Multi-row dock**: already in the base. Dock → Dock rows sets 1 or 2 rows, and Dock → Dock pages adds more pages.

## Done in Slingshot 1.2.1
- **One Slingshot settings list**: the settings screen opens straight into the Slingshot list. The separate "Slingshot settings" row, the two announcements, the red debug-build banner, the default-launcher hint and the old Lawnchair category rows are removed from the settings screen.
- **Old categories folded in**: General, Home screen, At a Glance, Dock, App drawer and Search bar settings now live inside the matching Slingshot screens, each setting once. Home screen holds General's screen rotation and fonts plus At a Glance; Icon style holds General's Theme (theme, accent colour, colour style), Notification badges and the two-line drawer labels; Dock and App drawer each hold their own search bar screen; App drawer keeps the rest of its settings.
- **Leftovers removed**: the hidden "Live information" switch and the Lawnchair About screen content (team, link hub, nightly updater). About is now Slingshot's own screen with a Lawnchair Apache 2.0 credit.
- **Slingshot name**: visible "Lawnchair" text in settings and hints now says Slingshot. The sponsorship line in search provider settings no longer mentions Lawnchair.
- **Old screens redirect**: General opens the Slingshot settings list; At a Glance links open Home screen; notification-dot setup links open Icon style.

## Done in Slingshot 1.2.0
- **Nova-style settings list**, **Icon style screen**, **Page effects pickers**, **Backup screen**, **Nova home screen menu**, **Nova app shortcut menu order**, **long-press on empty app drawer space**, **pinch on the home screen** (page overview), **pinch in the app drawer** (grid columns), **folder long-press menu** (Edit and Folder style), **Use icon pack for all apps** (Lawnchair PR #7697), **Edge swipe gestures and Side drawer** (Lawnchair PR #7698).

## Done in Slingshot 1.1.0
- **Vertical app drawer scroll effects** (Simple, Zoom, Cube, Card stack, Stack) from Nova `drawer_scroll_effect`.
- **Home screen transition effects** (Simple, Zoom, Stack, Cube, Card stack) from Nova `scroll_effect`.
- **Nova hidden apps** (`appgroups` rows with `groupId = -1`).
- **Nova icon and label sizes**, **home screen side margins**, **app drawer grid and background colour**, **drawer search bar on/off**, **Nova action tokens** (`SCREEN_OFF`, `GLOBAL_SEARCH`, `GOOGLE_SEARCH`, `ASSIST`).

## Done in Slingshot 1.0.0
- **Nova folder styles for the data that maps**: `folder_window_config` (Window or Immersive token, rows, columns, background colour, opacity) and `folder_icon_config` (preview layout token).
- **Nova-only shortcuts and gestures**: Nova Settings and Nova Actions are remapped to Slingshot.
- **Drawer tabs and drawer folders** from a Nova backup. Smart folders that Nova made itself (`flags` bit 128) are skipped.

## Already covered by Lawnchair (not rebuilt)
- **Home screens**: grid size, icon size, label size, screen margins, infinite scroll, search bar providers and styles, dock as pages, dock background, scrolling wallpaper, status bar toggle.
- **Icons**: icon packs, icon shape (including custom shape), themed icons, legacy and adaptive icon handling, icon normalisation options, widget overlap, resize any widget.
- **App drawer**: vertical list or paged grid, work profile tabs, hidden apps, folders in the drawer, alphabet fast scroll, swipe up to open, search in the drawer.
- **Folders**: shape, grid rows, background colour and opacity, icon previews, cover mode with swipe up, cover mode gestures on a folder (from Lawnchair 16).
- **Gestures**: swipe up and down, two-finger swipe up and down, double tap (default: sleep), home and back button actions, per-app icon gestures, left and right edge swipes, side drawer.
- **Dock**: 1 or 2 rows, dock pages, dock columns, dock background.
- **Apps**: notification dots and counts where Android exposes them, long-press shortcuts, app info, uninstall, shortcut editing (Edit), pause app, open in store.
- **Widgets**: widget picker, resize, restore of the launcher database, widget state inside backups.
- **Backup**: own `.lawnchairbackup` format with staged, all-or-nothing restore.

## Added by Slingshot
- Single Slingshot settings list with Nova's order and wording.
- Icon style and Page effects screens, Backup screen, What's new screen, Updates screen.
- Page effects engine (home screen and vertical app drawer).
- Stronger `.novabackup` import with an honest per-file report of what maps and what does not, plus a Copy / Save / Share import log (1.7.0).
- Settings search across all Slingshot settings screens (1.7.0).
- Own `.slingshotbackup` format with manifest, layout, settings and optional wallpaper.
- In-app GitHub Releases updater and in-app What's new screen.
- Nova-style home, shortcut, drawer and folder menus.
- Per-folder colour and sorting; assignable pinch in, pinch out and rotate actions; page indicator style; dock side margins; app drawer row count; drawer folder order.

## Blocked by Android (cannot be done by any normal launcher)
- **Nova widget state**: Android ties widget ids and bound widget state to the host launcher. No launcher can move bound widget state from Nova. Slingshot restores widgets at the right place and size, unbound; open each widget once to bind it.
- **Hiding the status bar on Android 17**: Android does not let an ordinary launcher hide the system status bar on phones. Lawnchair has a status bar preference for what the OS allows. The OS limit is not faked.
- **Kill-app on back / edge gesture** (Nova, Smart Launcher): Android 17 does not let a launcher kill another app's process through a back gesture. A launcher can only force-stop itself or open system app info.
- **Restoring a backup picked from Samsung My Files**: the file picker must expose the file as a readable stream. If My Files does not, copy the file to Downloads or use the system Files picker. This is a file provider limit, not a limit in Slingshot.

## Still open in 1.5.0 (not blocked by Android)
- **Search bar style keys** (`desktop_searchbar_style`, `qsb_style`, `searchbar_placement`): the position is now a Slingshot setting; the Nova style keys are not decoded into it. The bar look comes from the dock search bar settings.
- **Landscape lock** (`screen_orientation = LANDSCAPE`): not built. Auto rotation and portrait only are mapped; locking to landscape is not offered and is reported as not applied.
- **Drawer transparency** (`drawer_transparency`): stays unlisted. The Nova value format is not verified from the existing fixtures or public docs, so Slingshot does not guess it. The app drawer background colour is imported; the opacity is not.


## Done in Slingshot 2.0.11
- **Explainable predictions**: App drawer → Prediction data shows launch counts, last launch time, usual hours and days, learned places, signal state (usage only, usage plus time, usage plus place), location permission, Android Usage Access state, and delete / reset buttons with confirmations. A Prediction data link sits on the Predicted row in the drawer, and reasons show under each Predicted icon.
- **User rules**: App drawer → App rules adds Always show, Never suggest, pin to home or work, and pin to a day/time window. Never suggest beats Always show; conflicts show a warning. Rules live in the `prediction_rules` database table (schema 37) and in `.slingshotbackup` as `prediction_rules.json`. Learned data is not in the backup.
- **Docs**: signals, rules and priority order are in `docs/PREDICTIONS.md`.
