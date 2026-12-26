# Slingshot code review (2.0.3, versionCode 17)

This review covers the Kotlin and Java that Slingshot added or changed against upstream Lawnchair,
plus the backup, import, update, crash and test code on main after 2.0.3. It was done by reading
the source only. Nothing was run on a device or emulator. Line numbers are for the 2.0.3 tree.

Findings are ranked by severity. Each finding now starts with its status as of the bundled 2.0.15 release (2026-12-26). M4 and M8 (card-mapping part) were fixed in 2.0.5. Part 1 (now shipped in 2.0.15) fixed H1, H2, M1, M2, M3 and M6; part 2 added the backup preview, expanded backed-up settings files and round-trip tests without changing the status of the remaining findings. The other items are still open unless the line says otherwise.

## High

### H1. XML external entities in Nova preferences import

**Status: FIXED (part 1).** DOCTYPE and entity declarations are rejected, DTDs/external entities/entity expansion/XInclude are disabled, only the Nova `<map>` subset is accepted, UTF-16/NUL input is rejected, and input is capped at 4 MB. Tests: `SecurityFixesTest.kt` (`NovaPrefsSecurityTest`).
- **Where:** `lawnchair/src/app/lawnchair/slingshot/nova/NovaPrefs.kt:45-46`
- **Why it is wrong:** `DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input)` uses
  default settings: DTDs and external entities are allowed. A crafted `.novabackup` `nova.xml` can
  read local files or make network requests. Parsed values are printed by the import log
  (`slingshot/nova/NovaBackupConverter.kt:451`), which the user can copy and share, so file content
  can leak into the log.
- **Smallest fix:** disable DOCTYPE and external entities before parsing, as the feed parser tries
  at `slingshot/news/FeedParser.kt:43-56` (`disallow-doctype-decl`, external general/parameter
  entities false, `expandEntityReferences=false`, `isXIncludeAware(false)`), reject DOCTYPE, and
  add a JVM test with an XXE payload.

### H2. Update APK has no integrity check and uses a remote file name

**Status: FIXED (part 1).** https and own-GitHub-release download path are required, redirects are host-checked, the local file name is fixed, the download is capped, SHA-256 is verified against the release asset `digest`, a mismatch is refused with a plain message, partial files are deleted, and `CancellationException` is rethrown. Tests: `SecurityFixesTest.kt` (`UpdateSecurityTest`).
- **Where:** `lawnchair/src/app/lawnchair/slingshot/update/SlingshotUpdater.kt:68-95,110-116`
- **Why it is wrong:** `release.apkName` from GitHub release JSON is used directly as the local
  file name (`:70`); the download URL is opened without requiring https or an expected host; there
  is no SHA-256 check, no size cap and no check that the APK signer matches the installed app
  before the install intent (`:110-116`). Android still blocks a different-signature APK on
  install, so this is not arbitrary code execution, but it is an avoidable supply-chain gap and a
  path-traversal-shaped file name risk.
- **Smallest fix:** use a fixed name like `ReleaseParser.apkAssetName(release.version)`, require
  https and the release asset host, cap the byte count, and verify a SHA-256 value published in
  the release body before calling `install()`. Delete the partial file on failure. Also rethrow
  `CancellationException` instead of swallowing it in `runCatching`.

## Medium

### M1. Compose state is written from an IO thread during update download

**Status: FIXED (part 1).** Update progress is delivered on the main dispatcher through `UpdateProgress.deliver`; the update screen shows the exact refusal message. Tests: `SecurityFixesTest.kt` (`UpdateSecurityTest`).
- **Where:** `slingshot/update/SlingshotUpdater.kt:89` and `slingshot/ui/SlingshotSettings.kt:811`
- **Why it is wrong:** `onProgress` is invoked inside `withContext(Dispatchers.IO)`, and the UI
  callback assigns Compose snapshot state directly (`progress = it`). Snapshot state writes from
  a background thread can race recomposition or be missed.
- **Smallest fix:** deliver progress on the main dispatcher
  (`withContext(Dispatchers.Main) { onProgress(pct) }`) or expose progress through a
  `MutableStateFlow` collected on the main thread.

### M2. Unbounded ZIP entry extraction and copy paths in backup/import

**Status: FIXED (part 1).** Shared `ZipSafety` caps entry count, entry size and total uncompressed size; Slingshot backup restore/reader, Nova extraction and the `openFileDescriptor` fallback all use bounded copies. Absolute paths, `..`, drive paths, NUL bytes, encrypted entries and symlinks are rejected. Tests: `SecurityFixesTest.kt` (`ZipSafetyTest`).
- **Where:**
  - `slingshot/backup/SlingshotBackup.kt:143-146` (`manifest.json` with `readBytes()`,
    `backup.zip` with `copyTo`)
  - `slingshot/nova/NovaBackupArchive.kt:198-208` (entry `copyTo` with no size cap)
  - `slingshot/nova/NovaBackupConverter.kt:540-549` (`openFileDescriptor` fallback uses
    `copyTo` without the `MAX_BACKUP_BYTES` check used at `:521-536`)
- **Why it is wrong:** a malicious or corrupt file can expand to gigabytes (zip bomb) or make the
  app read a huge manifest into memory, filling cache or crashing with OOM. The primary
  `openInputStream` path in `NovaBackupConverter` has the cap, but the fallback does not.
- **Smallest fix:** one bounded copy helper (per-entry and total limit, e.g. the existing 256 MB
  backup limit and 1 MB for the manifest) used in all four places, and check the entry's declared
  size before extracting.

### M3. Newly added widgets lose the subgrid offset

**Status: FIXED (part 1).** `Launcher.completeAddAppWidget` now copies `subgridX/subgridY` and the new free placement fields to `LauncherAppWidgetInfo`. Free placement also carries them through `ItemInfo`, `LoaderCursor`, `ModelWriter` and backup. No separate shortcut-result widget path was found; pending shortcut results become normal workspace items.
- **Where:** `src/com/android/launcher3/Launcher.java:1490-1498`
- **Why it is wrong:** the drop path stores `subgridX/subgridY` on the pending widget info
  (`Workspace.java:3139-3155,3223-3228`), but the new `LauncherAppWidgetInfo` created at bind
  time copies only spans and min spans. The database row and layout therefore get 0 offsets, so
  widgets never keep a half-cell position although the changelog and `SubgridPlacement.kt` say
  icons and widgets.
- **Smallest fix:** copy `launcherInfo.subgridX = itemInfo.subgridX; launcherInfo.subgridY =
  itemInfo.subgridY;` there, and check the shortcut result path too.

### M4. Duplicate LazyColumn keys can crash the news list

**Status: FIXED in 2.0.5.** Feed items are de-duplicated by link and the list key uses the link.
**Fixed in 2.0.5:** feed items and saved stories keep one story per link, and the list key is the
link (see `CHANGELOG.md`).
- **Where:** `slingshot/news/NewsPanel.kt:273` with `slingshot/news/FeedParser.kt:83`
- **Why it is wrong:** `key = { it.link + it.title }` and the parser does not de-duplicate items.
  Feeds can repeat the same item, which makes Compose throw `IllegalArgumentException: Key ...
  was already used` and crash the news screen.
- **Smallest fix:** de-duplicate by link when parsing or building the list
  (`.distinctBy { it.link }`), or use a stable index-qualified key.

### M5. Backup omits the page-effect preferences file

**Status: STILL OPEN.** `slingshot_prefs.xml` (page effects) and usage prefs are not yet in the backup list.
- **Where:** `lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:186-192`
- **Why it is wrong:** `SLINGSHOT_PREFS_FILES` lists categories, news, combo, subgrid and dock
  search, but not `slingshot_prefs.xml` (`slingshot/effects/SlingshotEffectPrefs.kt:27`), which
  holds the home and drawer page effects that Nova import writes. Restore silently resets effects
  to Simple. Usage prefs (`slingshot_usage.xml`) are also excluded without a note.
- **Smallest fix:** add `"slingshot_prefs.xml"` to the list and document whether usage is backed
  up.

### M6. Stale downgrade schema wipes data on any downgrade and rewrites the file every open

**Status: FIXED (2.0.14 and part 1).** The downgrade schema is current at version 39 with empty `downgrade_to_38`, `downgrade_to_37` and older entries; schema 39 adds only optional columns that older versions ignore. Tests check the schema file and stack backup.
- **Where:** `res/raw/downgrade_schema.json:5` (`"version": 32`),
  `src/com/android/launcher3/model/DatabaseHelper.java:311-319`
- **Why it is wrong:** the database is at schema 34. On every open, `updateSchemaFile` sees 32 <
  34 and rewrites the app copy. On a downgrade from 34 there is no `downgrade_to_33` /
  `downgrade_to_32` path, so `onDowngrade` catches the error and calls `createEmptyDB`, wiping the
  layout. The extra columns are harmless to older loaders.
- **Smallest fix:** set `"version": 34` and add empty `downgrade_to_33` and `downgrade_to_32`
  entries in the schema JSON.

### M7. "Keep the old direct Google search" does not always open Google

**Status: STILL OPEN.** The legacy direct Google switch still falls through to the Slingshot or configured-provider path.
- **Where:** `lawnchair/src/app/lawnchair/qsb/LawnQsbLayout.kt:113-122`
- **Why it is wrong:** with the legacy toggle on, the code still opens Slingshot search when
  `matchHotseatQsbStyle` is true, and otherwise launches `searchProvider`, which is the configured
  dock provider (AppSearch/PixelSearch/etc.), not necessarily Google. The setting description
  promises the old direct Google action.
- **Smallest fix:** when `legacyGoogle(context)` is true, skip the Slingshot branch and launch the
  Google search intent explicitly; only use `searchProvider.launch` when that is what the old
  action did.

### M8. Combo widget maps enabled-card index onto fixed children

**Status: PARTLY FIXED — card mapping FIXED in 2.0.5; resize options STILL OPEN.** `onAppWidgetOptionsChanged` still ignores new resize options.
**Fixed in 2.0.5 (card mapping):** the enabled-card position now maps to the fixed child of the
selected card. The resize-options part below is still open.
- **Where:** `slingshot/combo/ComboWidgetRenderer.kt:48-52`,
  `res/layout/slingshot_combo_widget_small.xml:12-23` (same for medium/large)
- **Why it is wrong:** the index is computed over the list of enabled cards, but the
  `ViewFlipper` always contains all six cards in fixed order. With clock off, enabled index 0 is
  weather, but child 0 is clock. Every flip shows the wrong card. Also `onAppWidgetOptionsChanged`
  ignores new resize options (`slingshot/combo/SlingshotComboWidgetProvider.kt:36-38`).
- **Smallest fix:** set the displayed child to the fixed child index of the selected enabled
  card (or hide disabled children and build the enabled index list in that order).

### M9. Nova import rollback leaves new side effects behind on partial failure

**Status: STILL OPEN.** Post-layout Nova import steps are still not individually guarded.
- **Where:** `slingshot/nova/NovaBackupConverter.kt:235-258`
- **Why it is wrong:** after `RestoreDbTask`, settings, swipe actions, drawer folders, hidden apps,
  effects and pinned shortcuts are applied. If any later step throws, the outer catch restores
  only grid prefs and the database. The old layout returns while new hidden apps, folders or
  settings stay. Only effects are wrapped in `runCatching` (`:240-242`).
- **Smallest fix:** wrap each post-layout step in its own `runCatching` so the outer catch only
  rolls back the layout, or record and revert applied side effects.

## Low

### L1. No integrity check path for the crash file on Android 8/9

**Status: STILL OPEN.** Downloads crash file is still Android 10+ only while the doc says otherwise.
- **Where:** `slingshot/crash/SlingshotCrashCapture.kt:154-159`,
  `lawnchair/AndroidManifest.xml:24`, `docs/CRASH_LOG.md`
- **Why it is wrong:** the public Downloads write on API 26-28 needs `WRITE_EXTERNAL_STORAGE`,
  declared with `maxSdkVersion="28"` but never requested. The write throws, is caught, and only
  the app-files copy and notification work, while the doc says the Downloads file is written.
- **Smallest fix:** either request the permission before relying on it or change the doc to say
  Downloads is Android 10+ only.

### L2. Two notifications per crash and stale crash screen text

**Status: STILL OPEN.** Two crash notifications and stale singleTop crash screen text are unchanged.
- **Where:** `LawnchairApp.kt:78-95`, `bugreport/LawnchairBugReporter.kt:40-48`,
  `slingshot/crash/SlingshotCrashCapture.kt:221-258`,
  `slingshot/crash/SlingshotCrashActivity.kt:33-44`, `lawnchair/AndroidManifest.xml:225`
- **Why it is wrong:** the old handler posts its own bug-report notification in addition to
  "Slingshot crashed". The crash activity is `singleTop` and only reads its intent in `onCreate`,
  so a second crash notification while it is open keeps showing the old text.
- **Smallest fix:** share one notification or state that both are expected; override
  `onNewIntent`/call `setIntent(intent)` and refresh the text, or drop `singleTop`.

### L3. Staged restore can be deleted on an early return

**Status: STILL OPEN.** Staged restore can still be deleted on the early-return path.
- **Where:** `lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:233-235,302-306`
- **Why it is wrong:** the code returns when `clearFinishRecords` fails with a message that the
  restore will be retried, but the `finally` block still deletes `stagingDir`.
- **Smallest fix:** skip the staging delete on that early return and only delete it after apply
  or reject.

### L4. All news sources off still fetches Top stories

**Status: STILL OPEN.** All news sources off still falls back to Top stories.
- **Where:** `slingshot/news/NewsStore.kt:138-142`, `slingshot/news/NewsPanel.kt:100`
- **Why it is wrong:** `defaultSource` falls back to top stories even when the user disabled every
  source, so the "all off" state still fetches and shows Top stories.
- **Smallest fix:** return no source and show the empty/no-source state when `enabledSources` is
  empty.

### L5. Saved story links are opened without a scheme check

**Status: STILL OPEN.** Saved story links are still opened without a scheme check.
- **Where:** `slingshot/news/NewsPanel.kt:405-412`
- **Why it is wrong:** new feed items are validated as http/https, but `slingshot_news.xml` can
  be restored from a backup with other schemes and is opened with `ACTION_VIEW` directly.
- **Smallest fix:** reject links that are not `http` or `https` before `ACTION_VIEW`.

### L6. Drawer long-press runnable can fire on a detached view

**Status: STILL OPEN.** Drawer long-press runnable is still not removed on detach.
- **Where:** `slingshot/interactions/SlingshotDrawerTouch.kt:53-79,119-155`
- **Why it is wrong:** the delayed `Runnable` holding the view/context is removed on UP/CANCEL/MOVE
  but not on view detach; it can open the drawer popup on a stale launcher.
- **Smallest fix:** remove callbacks on detach (for example a `View.OnAttachStateChangeListener`) or
  check the view/activity is still attached before showing the popup.

### L7. What's new drops numbered list items

**Status: STILL OPEN.** What's new still skips numbered list items.
- **Where:** `slingshot/whatsnew/WhatsNew.kt:44-47`
- **Why it is wrong:** only `- `, `* ` and `### ` lines are kept. The `### Ranked next` numbered
  items in `CHANGELOG.md:40-41,59-60` disappear and leave a bare heading as an entry.
- **Smallest fix:** also accept numbered lines (`1. `, `2. `, ...), or drop the bare heading lines
  when their items are not parsed.

### L8. Nova import summary double-counts shortcuts

**Status: STILL OPEN.** Nova import summary still double-counts shortcuts.
- **Where:** `slingshot/nova/NovaLayoutMapper.kt:144-149`,
  `tests/unit/app/lawnchair/slingshot/NovaImportTest.kt:350-353`
- **Why it is wrong:** `ITEM_TYPE_SHORTCUT` rows are added to `appCount` and counted again in
  `shortcutCount`. The test asserts the wrong totals (9 apps for 7 apps and 2 shortcuts).
- **Smallest fix:** count only `ITEM_TYPE_APPLICATION` in `appCount` and update the test.

### L9. Dead duplicate Nova importer and duplicated view-type constants

**Status: STILL OPEN.** Dead duplicate Nova importer and duplicated view-type constants remain.
- **Where:** `lawnchair/src/app/lawnchair/backup/NovaBackupConverter.kt` (unused; the UI uses
  `slingshot/nova/NovaBackupConverter.kt`), and
  `slingshot/categories/SlingshotFlowerLayoutManager.kt:276-278` versus
  `allapps/SlingshotAllAppsAdapter.kt:249-255`
- **Why it is wrong:** two 500+ line converters are maintained for one flow; game view types
  repeated in two places can silently drift.
- **Smallest fix:** delete or redirect the old converter; expose the adapter `VIEW_TYPE_*`
  constants and use them from the layout manager.

### L10. Files permission switch state can diverge from actual search

**Status: STILL OPEN.** Files permission switch state can still diverge from actual search.
- **Where:** `slingshot/ui/SlingshotDockSearchSettings.kt:96-98,117-121,163-171`,
  `FileSearchProvider.kt:44-53`
- **Why it is wrong:** `filesGranted` is true if any media permission is granted, and any grant
  turns on visual, audio and files toggles. The switch shows on while `FileSearchProvider` needs
  the files toggle plus at least one media category enabled, so file results may never appear.
- **Smallest fix:** derive each toggle from its own permission and keep the files switch tied to
  the same flag the provider reads.

### L11. Dead preference: Flower grid rows

**Status: STILL OPEN.** Flower grid rows preference is still unread.
- **Where:** `preferences/PreferenceManager.kt:129`,
  `ui/preferences/destinations/AppDrawerPreferences.kt:162`
- **Why it is wrong:** the setting exists and the UI lets the user change it, but no layout code
  reads it, so the drawer ignores it.
- **Smallest fix:** remove the setting from the UI or apply it in `SlingshotFlowerLayoutManager`
  row height/row count logic.

### L12. Tests that do not support their claims

**Status: PARTLY FIXED — XML parser, update download/verification, zip limits, free-placement schema and backup codec now have JVM tests; the tautological column assertion, construction-order test and full long-trace test are STILL OPEN.**
- **Where:** `tests/unit/app/lawnchair/slingshot/categories/FlowerColumnsTest.kt:37-44`,
  `tests/unit/app/lawnchair/slingshot/crash/CrashReportTest.kt:66-70`
- **Why it is wrong:** `drawerColumnsDoNotAffectTheNormalGridCount` asserts `5 == 5` on a local
  constant, and no test exercises the adapter construction order that caused the 2.0.3
  `flowerManager` crash. The crash "without cutting it short" test only checks two substrings of a
  tiny trace, so it cannot detect truncation. There is no JVM test for DB downgrade, XML parser
  hardening or update download checks.
- **Smallest fix:** remove the tautological assertion, add a construction-order test (or extract a
  testable early-call helper), assert a long stack trace is kept whole, and add tests for the
  downgrade schema JSON and update response parsing/verification.

## Checked and found sound

- Schema 33 to 34 migration adds both subgrid columns with fall-through and defaults
  (`DatabaseHelper.java:289-301`); `ItemInfo.readFromValues/writeToValues`, `ModelWriter` and
  `LoaderCursor` handle subgrid offsets.
- The 2.0.3 fix is sound: the adapter's early `setAppsPerRow` call is null-safe and the init block
  applies the drawer columns after construction (`allapps/SlingshotAllAppsAdapter.kt:64-74,139-156`).
- Crash capture is installed in `attachBaseContext` in every process (`LawnchairApp.kt:78-99`);
  the crash activity and FileProvider are not exported; update FileProvider cache path matches the
  updater.
- Nova DB inserts are parameterized and ZIP entry names are flattened with a canonical-path check
  (`slingshot/nova/NovaBackupArchive.kt:198-212`).
- `applySubgridOnDrop` uses drag-layer mapped coordinates, but multi-cell widgets measure against
  the top-left cell rect, so a drop right of the first cell counts as the second half.

## Suggested next patches

1. **Done in 2.0.5:** settings search crash (`const val` R ids), M4 duplicate news keys, M8
   card mapping. The M8 resize-options part is still open.
2. **Next (security and data integrity):** H1 XXE hardening, H2 update verification, M1 main-thread
   progress, M2 bounded copies, M5 effects in backup, M6 downgrade schema.
3. **Next (visible behavior):** M3 widget subgrid offset, M7 legacy Google search, L7 What's new
   numbered lists.
4. **Next (cleanup and tests):** M9 import rollback, L1-L6, L8-L12, plus real tests for the
   construction-order and downgrade paths.
