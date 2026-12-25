# Slingshot app review (2.0.3, versionCode 17)

This review covers the app as shipped in 2.0.3 from `github.com/dirtymangotini-byte/slingshot-launcher`.
It was written from the source code and the repository docs. **Nothing in this review was run or
viewed on an Android device or emulator.** UI behaviour, gestures, animations and device-specific
results are therefore code inspection only unless a CI launch test is named. Line numbers are for
the 2.0.3 tree.

The 2.0.4 patch adds only the CI launch test, docs and version text. It does not change the app
behaviour described here.

## Summary of the strongest gaps

1. **Combo widget shows the wrong card when a card is off.** The flipper index is over the enabled
   card list, but the layout always has all six cards in fixed order
   (`slingshot/combo/ComboWidgetRenderer.kt:48-52`, `res/layout/slingshot_combo_widget_small.xml:12-23`).
2. **Flower grid rows setting does nothing.** `flowerGridRows` is defined and shown in settings but
   never read (`preferences/PreferenceManager.kt:129`, `ui/preferences/destinations/AppDrawerPreferences.kt:162`).
3. **Backups drop page effects.** `slingshot_prefs.xml` is missing from the backup file list
   (`backup/LawnchairBackup.kt:186-192`, `slingshot/effects/SlingshotEffectPrefs.kt:27`).
4. **Update APK has no integrity check** and uses the asset file name from GitHub JSON directly
   (`slingshot/update/SlingshotUpdater.kt:68-95,110-116`).
5. **Nova import path has an XML external-entity risk** in `slingshot/nova/NovaPrefs.kt:45-46`.
6. **Most used and Predicted rows show global apps on category pages**
   (`allapps/LawnchairAlphabeticalAppsList.kt:184-186,340-345,352-398`).
7. **Several unfinished or mismatched pieces**: legacy Google dock search toggle, files permission
   switch state, What's new drops numbered lists, duplicate Nova importer, dead code.

Details for each screen and flow follow.

## Home screen

**What works (code):** workspace layout comes from Lawnchair/AOSP Launcher3. Slingshot adds page
effects (`slingshot/effects/SlingshotEffectHooks.kt:28-48`, hooks in `PagedView.java:507-523,
1956-1969`), subgrid offsets, Nova-style desktop menu, pinch gestures and settings search entries.

**Unfinished or inconsistent:**
- Page effect reset is lazy. Choosing Simple does not reset transformed pages until the next
  scroll/idle callback (`slingshot/effects/SlingshotEffectHooks.kt:72-86`).
- Subgrid setting changes do not request a workspace relayout; existing items move only when
  something else triggers layout (`ui/preferences/destinations/HomeScreenPreferences.kt:290-298`,
  `src/com/android/launcher3/ShortcutAndWidgetContainer.java:254-267`).

**Where Nova still differs:** Nova has landscape lock and drawer transparency; both stay
unimplemented (documented in `docs/NOVA_GAP_LIST.md`). Immersive folder skin, widget bound state
and home search bar style/position are still not imported.

**Crash/edge risks:**
- Subgrid offsets are not clamped at layout time. Resizing an item or changing grid columns/density
  can leave a half-cell offset past the right or bottom edge, where it is clipped
  (`ShortcutAndWidgetContainer.java:260-265`; only the drop path checks edges in
  `slingshot/home/SubgridPlacement.kt:33-36`).

## Dock and dock search bar

**What works:** dock rows/pages come from Lawnchair. The dock search bar shows only when Home search
bar position is Bottom (`src/com/android/launcher3/Hotseat.java:186-189,455-458`); the workspace
bar shows only for Top (`Workspace.java:699-714`). Default position is Off
(`preferences/PreferenceManager.kt:125`). With the legacy toggle off, a dock bar tap opens Slingshot
search with focus (`qsb/LawnQsbLayout.kt:105-123`).

**Unfinished or inconsistent:**
- The "Keep the old direct Google search" toggle still opens Slingshot search when
  `matchHotseatQsbStyle` is on, and otherwise opens the selected dock provider, which is not
  necessarily Google (`qsb/LawnQsbLayout.kt:113-122`).
- The home search bar position preference has no live reload handler, so changing Top/Off/Bottom
  may need a launcher reload or insets change (`preferences/PreferenceManager.kt:125`,
  `Hotseat.java:187,456`, `Workspace.java:702`).

**Crash/edge risks:** low. Provider launch is wrapped in `runCatching` in the QSB actions.

## Dock search and search providers

**What works:** sources have switches (apps, contacts, files, settings shortcuts, Play Store
suggestions, web suggestions, calculator/units); contacts and file permissions are requested from
the settings screen (`slingshot/ui/SlingshotDockSearchSettings.kt:83-131`). Files search checks
permission state (`search/.../FileSearchProvider.kt:44-64`), web suggestions have a timeout, and
Play suggestions run on IO with a fallback.

**Unfinished or inconsistent:**
- File permission state is coupled to "any" grant, while `FileSearchProvider` needs the files
  switch plus at least one media category. The switch can show on while no file results can
  appear (`slingshot/ui/SlingshotDockSearchSettings.kt:96-98,117-121,163-171`,
  `FileSearchProvider.kt:44-53`).
- The web provider dialog shows Google as current for older provider ids that the new list no
  longer contains (`slingshot/search/SlingshotSearchSettings.kt:64-66`,
  `slingshot/ui/SlingshotDockSearchSettings.kt:133-135,220-231`).

**Where Nova differs:** Nova has no equivalent built-in universal search; this is a Slingshot
addition.

**Crash/edge risks:** low. Search results build targets only after checking handlers
(`search/adapter/SearchTargetFactory.kt:81-98,237-250`).

## App drawer

**What works:** base vertical drawer from Lawnchair, with Slingshot rows on top: Most used,
Predicted, category headers, category bar, category pages and Flower grid. Hidden apps are filtered
before rows (`allapps/LawnchairAlphabeticalAppsList.kt:182-191`). Pinch in/out changes columns 3 to
10 with a toast (`slingshot/interactions/SlingshotDrawerTouch.kt:42`, implementation in the same
file).

**Unfinished or inconsistent:**
- Drawer long-press delayed runnable can fire after the view/launcher is gone; it is removed on
  UP/CANCEL/MOVE but not on detach (`slingshot/interactions/SlingshotDrawerTouch.kt:53-79,119-155`).
- Fast-scroll helper assumes normal grid rows; the fast scrollbar is off by default.

**Crash/edge risks:** the 2.0.3 construction-order crash is fixed in
`allapps/SlingshotAllAppsAdapter.kt:64-74,139-156`.

## Categories, category pages and drag-to-category

**What works:** 12 built-in categories, user categories, manual overrides that win over suggestions,
sorting in four orders, flat/sections/pages grouping
(`slingshot/categories/AppCategories.kt:352-378`,
`allapps/LawnchairAlphabeticalAppsList.kt:173-237,284-349`). Category bar chips and headers can be
long-pressed to turn on drag mode (`allapps/SlingshotAllAppsAdapter.kt:76-132,258-320`); drops call
`CategoryDrop.applyDrop` and save the same override as Edit categories
(`slingshot/categories/CategoryDrop.kt:48-57`, `AppCategoryStore.kt:80-95`).

**Unfinished or inconsistent:**
- Most used and Predicted rows are always built from the full app list, while category pages filter
  the grid. They show global rows above the category bar
  (`allapps/LawnchairAlphabeticalAppsList.kt:184-186,340-345,352-398`).
- Drag mode is adapter state and is not reset when grouping changes. Switching to Flat while drag
  mode is on leaves icon long presses starting drags with no header/chip to toggle it off
  (`allapps/SlingshotAllAppsAdapter.kt:76-89,176-199`).
- The category bar is an adapter row at the top of the list, so it scrolls away with the apps
  instead of staying fixed like Smart Launcher tabs
  (`allapps/LawnchairAlphabeticalAppsList.kt:338-345`).
- Some package lists duplicate packages so later blocks win: for example `com.google.android.apps.fitness`
  is in Media and Health, `com.ubercab.eats` in Travel and Food, and `com.rovio.baba` in Health
  beats the `com.rovio.` games prefix (`slingshot/categories/AppCategories.kt:124,178,189,192,212,330-334`).
- Changing category pages keeps the old scroll offset instead of returning to the top
  (`allapps/LawnchairAlphabeticalAppsList.kt:103-107`,
  `slingshot/categories/SlingshotFlowerLayoutManager.kt:151-170`).

**Where Nova differs:** Nova has no per-app category system in this form; this is close to Smart
Launcher. Drag mode is Slingshot's own design.

**Crash/edge risks:** low. Drop handlers accept any drag start and consume drops even when
`applyDrop` returns false (`allapps/SlingshotAllAppsAdapter.kt:99,108-124`), which can swallow
unrelated drags without crashing.

## Flower grid

**What works:** alternating rows with columns / columns-1 and half-cell shift, full-width rows,
measured heights for non-icon rows and scroll support
(`slingshot/categories/SlingshotFlowerLayoutManager.kt:121-249`). Grid switching goes through
`resolveLayoutManager` and `onDeviceProfileChanged`
(`allapps/SlingshotAllAppsAdapter.kt:139-148`, `ActivityAllAppsContainerView.java:1212-1226`).
The 2.0.3 fix gives the manager the drawer columns after construction
(`SlingshotAllAppsAdapter.kt:64-74`).

**Unfinished or inconsistent:**
- **Flower grid rows** setting is dead. It is defined and shown, but the layout manager never reads
  it (`preferences/PreferenceManager.kt:129`,
  `ui/preferences/destinations/AppDrawerPreferences.kt:160-166`).
- Cached measured row heights are never cleared after density/orientation changes
  (`SlingshotFlowerLayoutManager.kt:61,100-107,214-223`).
- View type constants are duplicated in the adapter and the layout manager
  (`allapps/SlingshotAllAppsAdapter.kt:249-255`,
  `slingshot/categories/SlingshotFlowerLayoutManager.kt:276-278`).

**Crash/edge risks:** low after 2.0.3.

## Subgrid placement

**What works:** a toggle in Home screen → Widgets; the half-cell offset is stored in the favorites
table (schema 34 with migration), written on add/modify and read on load
(`src/com/android/launcher3/model/DatabaseHelper.java:289-301`,
`src/com/android/launcher3/model/data/ItemInfo.java:270-293`,
`LoaderCursor.java:197-198,558-559`, `ShortcutAndWidgetContainer.java:254-267`). The drop rule
sets X/Y only on the desktop and clears them in the dock (`Workspace.java:2434-2441,3139-3155,
3296-3302`).

**Unfinished or inconsistent:**
- Widgets added by tap (not drag) never get a subgrid offset because the rule runs only on drag
  paths (`Workspace.java:2436-2437,3297-3298`).
- No edge clamp at layout time (see Home screen).
- Drop hit-testing uses unshifted cells while the icon is drawn shifted; the visible half-cell may
  map to a neighbouring cell (`ShortcutAndWidgetContainer.java:260-265`).

**Crash/edge risks:**
- **Newly added widgets lose the offset.** `Launcher.java:1490-1498` builds a fresh
  `LauncherAppWidgetInfo` from the pending info and copies spans only, not `subgridX/subgridY`.
  Icons keep the offset; widgets do not, although the docs say widgets too.

## Widgets

**What works:** the standard Lawnchair widget picker, resize and bind flow. The Combo widget is a
separate provider (`lawnchair/AndroidManifest.xml:229-259`).

**Unfinished or inconsistent:** widget bound state from Nova backups is still not imported
(documented). Resize option handling for the Combo widget ignores new options
(`slingshot/combo/SlingshotComboWidgetProvider.kt:36-38`).

**Crash/edge risks:** low in the standard widget path. The new-widget subgrid loss above is the
main defect.

## Combo widget

**What works:** six card types (clock, weather, news headline, next calendar event, battery, now
playing), a config screen with card and size choice, calendar permission asked when the calendar
card is picked (`slingshot/combo/ComboWidgetConfigureActivity.kt:153-166`), notification access
link for the music card (`:195-212`), weather fetched off the main thread (`combo/ComboWeather.kt:66-98`,
`combo/SlingshotComboWidgetProvider.kt:41-62`) and media read from notifications
(`combo/SlingshotMediaListenerService.kt:31-52`).

**Unfinished or inconsistent:**
- **Wrong card shows when a card is disabled.** `ComboWidgetRenderer.kt:48-52` computes the flipper
  index over enabled cards, but `slingshot_combo_widget_small.xml:12-23` always contains all six
  cards in fixed order. If clock is off, index 0 shows the clock card anyway.
- **Tap and arrows only; no swipe.** `ComboWidgetRenderer.kt:61-72` sets click intents; there is no
  swipe handler, although `SlingshotComboWidgetProvider.kt:26` and `ComboStack.kt:53-54` describe
  swiping.
- **Clock is stale.** Time/date text is set only when the widget is built
  (`ComboWidgetRenderer.kt:85-89`); normal updates are every 30 minutes
  (`res/xml/slingshot_combo_widget_info.xml:14`).
- **Sizes differ only by padding.** Small/medium/large layouts only change padding; resizing
  ignores new options (`combo/SlingshotComboWidgetProvider.kt:36-38`, `ComboWidgetRenderer.kt:49`).
- **No location shortcut.** Weather needs location, but the config screen only shows a note
  (`ComboWidgetConfigureActivity.kt:214-221`); the permission is requested only from the app
  drawer prediction setting.
- Notification-access state is read before the user returns from system settings
  (`ComboWidgetConfigureActivity.kt:203-209`).

**Where Nova differs:** Nova has no stack of this exact kind; Smart Launcher's Smart Widget is the
closer model. Swipe and resize are advertised but not built.

**Crash/edge risks:** low; weather failures are caught. The wrong-card mapping is a clear
functional defect.

## News panel

**What works:** off by default; Google News UK top stories and topics, built-in BBC/Guardian/Sky/
Reuters, user RSS/Atom feeds, keyword search, timeouts, one cache file per source, per-source
switches, refresh interval, clear cache with saved stories kept (up to 300)
(`slingshot/news/NewsStore.kt:207-237`, `NewsCache.kt`, `SavedStories.kt`,
`news/SlingshotNewsSettings.kt`, `news/NewsPanel.kt:165-215`).

**Unfinished or inconsistent:**
- It is a separate activity opened by a swipe controller, not an inline page in the home pager as
  `README.md:26` says (`news/SlingshotNewsActivity.kt:25-56`,
  `news/SlingshotNewsSwipeTouchController.kt:49-63`). There is no swipe-back.
- Refresh while Saved mode is active does nothing; the effect is keyed on `savedMode`
  (`news/NewsPanel.kt:102,151`).
- The source list is captured once at composition, and a changed refresh interval does not affect
  a loop already running (`news/NewsPanel.kt:88,110-118`).
- Search does not force a fetch, so a repeated search inside the interval can show stale results
  (`news/NewsPanel.kt:126-133`).
- Dead code: `NewsStore.defaultSource` is still the fallback when all sources are off
  (`news/NewsStore.kt:138-142`); `NewsCache.touched` is unused.

**Where Nova differs:** Nova's feed is an inline page with swipe-back and widget-like feel;
Slingshot's offline cache is simpler. Reading mode is not built (`docs/NOVA_GAP_LIST.md`).

**Crash/edge risks:**
- **Duplicate feed items can crash the list.** `news/NewsPanel.kt:273` uses `key = { it.link + it.title }`;
  `news/FeedParser.kt:83` does not de-duplicate items. A repeated entry causes a Compose duplicate-key
  `IllegalArgumentException`.
- Whole feed body is read with `readText()` (`news/NewsStore.kt:251`), which can run out of memory
  on a huge user feed.
- XML parser features are set in a best-effort `try/catch` (`news/FeedParser.kt:43-56`).
- Saved story URLs are opened without re-checking the scheme (`news/NewsPanel.kt:405-412`); a
  restored `slingshot_news.xml` could hold another scheme.
- `http://` feed URLs are accepted (`news/NewsSources.kt:90-96`) but the app has no cleartext
  network config, so they fail at fetch time.

## Most used and predicted rows

**What works:** counts and recent launches in one private prefs file, max 400 events
(`usage/UsageStore.kt:60-67,187`), visible/hidden filtering, deterministic ranking, 72-hour
half-life, time-of-day/day-of-week weights, place learning, strip locations on toggle off, reset
(`ui/preferences/destinations/AppDrawerPreferences.kt:207-209,253`,
`allapps/LawnchairAlphabeticalAppsList.kt:352-389`). Ranking maths has unit tests
(`tests/unit/app/lawnchair/slingshot/usage/SlingshotUsageTest.kt`).

**Unfinished or inconsistent:**
- Rows appear on category pages with global apps (see App drawer).
- Location is read synchronously on the main thread during every drawer rebuild
  (`allapps/LawnchairAlphabeticalAppsList.kt:376-378` → `usage/UsageStore.kt:205-228`).
- `load()` does not trim to `MAX_EVENTS` for a large/corrupt prefs blob
  (`usage/UsageStore.kt:134-160`).
- Rows stay empty until the first launch is recorded; no hint.
- Usage data is not part of backups and that is not documented.

**Where Nova differs:** Nova's frequent/suggested apps are organised differently; Slingshot adds
two full-width rows and its own prediction ranking, not Pixel/Lawnchair prediction.

**Crash/edge risks:** low; main-thread binder work is the main concern.

## Settings and settings search

**What works:** one Nova-style settings list (`slingshot/ui/SlingshotSettings.kt:145-276`); the
search box filters a hand-written registry by title and description and opens the owning screen
(`slingshot/ui/SettingsSearch.kt:80-226`). A test checks registry coverage of destinations
(`tests/unit/app/lawnchair/slingshot/ui/SettingsSearchTest.kt:98-113`).

**Unfinished or inconsistent:**
- The registry drifts: some rows are missing (for example the drawer haptic feedback switch at
  `ui/preferences/destinations/AppDrawerPreferences.kt:181` and individual dock-search source
  switches in `slingshot/ui/SlingshotDockSearchSettings.kt:143+`).
- Search opens only the screen; it does not scroll to or highlight the row.
- The cached string list uses `remember` and will not refresh on a locale change
  (`slingshot/ui/SlingshotSettings.kt:289-297`).

**Where Nova differs:** Nova settings search locates the setting itself; Slingshot navigates to the
screen.

**Crash/edge risks:** none seen.

## Backup and restore

**What works:** `.slingshotbackup` ZIP with `manifest.json` and `backup.zip`, format/version check
(`slingshot/backup/SlingshotBackup.kt:68-97`); staged, all-or-nothing restore reused from Lawnchair
with rollback (`backup/LawnchairBackup.kt:208-390`). Slingshot files backed up: app categories,
news, Combo, subgrid, dock search (`backup/LawnchairBackup.kt:186-192`).

**Unfinished or inconsistent:**
- **Page effects are not backed up.** `slingshot_prefs.xml` is missing from the list
  (`backup/LawnchairBackup.kt:186-192`, `slingshot/effects/SlingshotEffectPrefs.kt:27`), so
  restore resets home/drawer effects to Simple.
- Usage data is not included and not documented.
- Slingshot's backup writes a 1×1 pixel screenshot, so the backup has no useful preview
  (`slingshot/ui/SlingshotSettings.kt:632`).
- Restore failure shows only a generic "invalid backup" message
  (`slingshot/ui/SlingshotSettings.kt:616-622`) and has no confirmation before replacing the
  layout.
- Staged restore data is deleted on an early return after `clearFinishRecords` fails, although the
  log says it will be retried (`backup/LawnchairBackup.kt:233-235,302-306`).

**Where Nova differs:** the format is Slingshot's own; Nova cannot read it and Slingshot backups
are not Nova backups.

**Crash/edge risks:**
- `manifest.json` is read with unbounded `readBytes()` and `backup.zip` is copied without a size
  cap (`slingshot/backup/SlingshotBackup.kt:143-146`).
- A failed create can leave a partial file at the picked URI (`SlingshotBackup.kt:105-127`).

## Nova import

**What works:** ZIP/SQLite/XML detection, encrypted/compressed rejection, entry selection
independent of archive order, database column inspection, honest import log with mapped/unmapped
settings, copy/save/share log, pre-import summary, rollback of grid prefs and DB on failure,
gestures, folders/tabs, hidden apps and many settings (`slingshot/nova/NovaBackupArchive.kt`,
`slingshot/nova/NovaBackupConverter.kt:197-299`).

**Unfinished or inconsistent:**
- Widget state and Immersive folder skin are not imported (documented).
- All applied components use the personal user handle, not the backup's profile id, so work-profile
  items land on the personal profile (`slingshot/nova/NovaBackupConverter.kt:916,943,974`).
- Hidden-app import only adds; there is no undo after a successful import except a backup.
- The summary double-counts shortcuts as apps (`slingshot/nova/NovaLayoutMapper.kt:144-149`,
  asserted as 9 apps + 3 shortcuts in `tests/unit/app/lawnchair/slingshot/NovaImportTest.kt:350-353`).
- An older duplicate converter remains unused (`lawnchair/src/app/lawnchair/backup/NovaBackupConverter.kt`).

**Where Nova differs:** one-way and partial, with an honest report.

**Crash/edge risks:**
- **XML external entities** in `slingshot/nova/NovaPrefs.kt:45-46`: default
  `DocumentBuilderFactory` parses `nova.xml`, and parsed values go into the copyable import log
  (`slingshot/nova/NovaBackupConverter.kt:451`).
- **Size limits bypassed or missing**: `slingshot/nova/NovaBackupConverter.kt:540-549` copies via
  `openFileDescriptor` with `copyTo` and no `MAX_BACKUP_BYTES` check, unlike lines 521-536.
  `slingshot/nova/NovaBackupArchive.kt:198-208` extracts entries with no size cap.
- Post-layout steps are outside the rollback: if one throws, the old layout returns while the new
  hidden apps/folders/settings stay (`slingshot/nova/NovaBackupConverter.kt:235-258`).

## Update check

**What works:** GitHub `/releases/latest` parse, build-number comparison first and version-name
fallback (`slingshot/update/UpdateParser.kt:36-90`), APK download to cache, install-permission
flow and install intent (`slingshot/update/SlingshotUpdater.kt:43-62,99-116`,
`slingshot/ui/SlingshotSettings.kt:725-830`).

**Unfinished or inconsistent:**
- No retry button after a failed check; only a failure text (`slingshot/ui/SlingshotSettings.kt:752`).
- No download cancel and no size display.
- Unauthenticated GitHub API is limited to 60 requests per hour per IP.
- Install exceptions are not caught at the call site.

**Where Nova differs:** Nova updates through Play; Slingshot sideloads from its own GitHub
Releases.

**Crash/edge risks:**
- **No APK integrity check.** The asset name from GitHub JSON is used directly as the local file
  name (`SlingshotUpdater.kt:70`), and there is no SHA-256 check, size cap or https enforcement
  before `install()` (`:110-116`). Android's signer check still blocks a different-signature APK,
  so the practical risk is limited, but this is the largest security gap in the review.
- **Compose state from a background thread.** `onProgress` is called inside
  `withContext(Dispatchers.IO)` (`SlingshotUpdater.kt:89`) and the UI writes Compose state directly
  (`SlingshotSettings.kt:811`).
- `runCatching` in `check`/`download` also catches `CancellationException`.

## What's new

**What works:** `CHANGELOG.md` is copied at preBuild (`build.gradle:514-523`), parsed into releases
and entries, shown newest first with loading/empty states (`slingshot/ui/SlingshotSettings.kt:676-723`,
`slingshot/whatsnew/WhatsNew.kt:27-52`), with parser tests
(`tests/unit/app/lawnchair/slingshot/UpdateAndWhatsNewTest.kt:88-103`).

**Unfinished or inconsistent:**
- Numbered lists are dropped. `WhatsNew.kt:44-47` keeps only `- `, `* ` and `### ` lines, so the
  `### Ranked next` numbered items in `CHANGELOG.md:40-41,59-60` vanish and leave a bare heading.
- Nested bullets are flattened to one level and lose grouping.
- Unlike Nova, What's new is never shown automatically after an update; it is only a settings row.

**Crash/edge risks:** none.

## Crash capture and startup (2.0.2 and 2.0.3)

**What works:** handlers are installed in `LawnchairApp.attachBaseContext` before `onCreate`
(`LawnchairApp.kt:78-99`); 2.0.2 writes the app file, Downloads copy on Android 10+ and a
notification, then delegates to the old handler (`slingshot/crash/SlingshotCrashCapture.kt:67-97`);
the crash screen is a plain activity independent of Compose/prefs.

**Unfinished or inconsistent:**
- Two notifications per crash: the old bug-reporter handler and the 2.0.2 crash notification
  (`LawnchairApp.kt:78-95`, `bugreport/LawnchairBugReporter.kt:40-48`,
  `slingshot/crash/SlingshotCrashCapture.kt:221-258`).
- The crash notification can be missing on the first start before notification permission is
  granted (`LawnchairLauncher.kt:169-191`).
- `docs/CRASH_LOG.md` says the public Downloads file is written on Android 8/9 too, but
  `WRITE_EXTERNAL_STORAGE` is never requested in code (`SlingshotCrashCapture.kt:154-159`,
  `lawnchair/AndroidManifest.xml:24`).

**Crash/edge risks:** file/MediaStore/notification work runs on the crashing thread before
delegating (`SlingshotCrashCapture.kt:67-96`); a crash on a thread holding locks can delay the
report. The crash activity is `singleTop` and only reads its intent in `onCreate`, so a second
notification while it is open keeps the first text (`SlingshotCrashActivity.kt:33-44`).

## What needs device testing

This review could not confirm any visual or gesture behaviour. The next steps for a device pass
are: launch and drawer open, category pages and drag mode, flower grid with settings changed,
subgrid add/resize/rotate, Combo widget with each card subset and a resize, news panel with a feed
that has duplicate items, backup/restore of page effects, Nova import of a real backup, and the
update install flow. The CI emulator launch test added in 2.0.4 covers cold start, HOME and opening
the app drawer only.
