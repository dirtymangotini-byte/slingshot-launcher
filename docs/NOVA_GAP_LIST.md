# Nova Launcher feature gap list (updated 2026-12-24, Slingshot 1.1.0)

Base: Lawnchair `16-beta` (Lawnchair 16.0.0-beta1.0), which carries AOSP Launcher3 from Android 17 and targets SDK 37.
This list says what Lawnchair already does, what Slingshot adds, what is done in 1.1.0, what is still open, and what is not possible on Android.

## Done in Slingshot 1.1.0
- **Vertical app drawer scroll effects**: **done**. Simple, Zoom, Cube, Card stack and Stack. Rows scale, fade, lift or turn as the drawer scrolls. Set in Slingshot settings → Page effects. Imported from Nova `drawer_scroll_effect` (SIMPLE, ZOOM, CUBE, CARDSTACK, STACK).
- **Home screen transition effects**: **done**. Simple, Zoom, Stack, Cube and Card stack. Set in Slingshot settings → Page effects. Imported from Nova `scroll_effect` (SIMPLE, ZOOM, STACK, CUBE, CARDSTACK).
- **Nova hidden apps from a backup**: **done**. `appgroups` rows with `groupId = -1` are decoded and added to Slingshot hidden apps. Existing hidden apps are kept.
- **Nova icon and label sizes**: **done**. `desktop_cellspecs`, `drawer_cellspecs` and `folder_cellspecs` are decoded into icon size, label size and label on/off for the home screen, app drawer and folder labels (Nova scale 1.25 = 100 %, label 13 sp = 100 %).
- **Nova home screen side margins**: **done**. `desktop_width_margin` (NONE, SMALL, MEDIUM, LARGE) maps to the home screen side margin factor.
- **Nova app drawer grid and background**: **done for columns and colour**. `drawer_grid` or `drawer_app_grid_cols` sets the drawer column count (3 to 10); `drawer_background_color` sets the drawer background colour.
- **Nova drawer search bar on/off**: **done**. `drawer_searchbar_position` = NONE turns the app drawer search bar off; TOP or BOTTOM turns it on.
- **Nova action tokens**: **done** for `SCREEN_OFF`, `GLOBAL_SEARCH`, `GOOGLE_SEARCH` and `ASSIST` in addition to the tokens added in 1.0.0.
- **Drawer tabs and drawer folders**: **done**. `drawer_groups`, `appgroups` and drawer group items (`container = -200 - groupId`) are imported as Slingshot drawer folders. Smart folders that Nova made itself (`flags` bit 128) are skipped. Tab "hide apps from this tab" flags are still not used.
- **Nova-only shortcuts**: **done**. Nova Settings opens Slingshot settings. Nova Actions run as Slingshot actions.
- **Icon swipe actions from a Nova backup**: **done**. `favorites.flingUpIntent` and `favorites.flingDownIntent` are set as the per-icon swipe up and swipe down gestures.

## Done in Slingshot 1.0.0
- **Nova folder styles for the data that maps**: `folder_window_config` (Window or Immersive token, rows, columns, background colour, opacity) and `folder_icon_config` (preview layout token) are decoded and applied to Slingshot folder settings (rows, columns, background colour, opacity) and shown in the import report.
- **Nova-only shortcuts and gestures**: Nova Settings and Nova Actions are remapped to Slingshot.

## Already covered by Lawnchair (not rebuilt)
- **Home screens**: grid size (rows and columns), icon size, label size, screen margins, infinite scroll,
  search bar providers and styles, dock as pages, dock background, scrolling wallpaper, status bar toggle.
- **Icons**: icon packs through the Launcher3 icon pack protocol, icon shape (including custom shape),
  themed icons, legacy and adaptive icon handling, icon normalisation options, widget overlap, resize any widget.
- **App drawer**: vertical list or paged grid, work profile tabs, hidden apps, folders in the drawer,
  alphabet fast scroll (scrollbar), swipe up to open, search in the drawer.
- **Folders**: shape, grid rows, background colour and opacity, icon previews, cover mode with swipe up.
- **Gestures**: swipe up and down, two-finger swipe up and down, double tap, home and back button actions,
  per-app icon gestures (swipe left, right, up, down).
- **Apps**: notification dots and counts where Android exposes them (needs notification access),
  long-press shortcuts, app info, uninstall, shortcut editing.
- **Widgets**: widget picker, resize, restore of the launcher database, widget state inside backups.
- **Backup**: own `.lawnchairbackup` format with staged, all-or-nothing restore.

## Added by Slingshot
- Slingshot settings screen with Nova's sub-menu layout that links to the Lawnchair screens.
- Page effects section: home screen transition and app drawer scroll effect.
- Stronger `.novabackup` import with an honest per-file report of what maps and what does not.
- Own `.slingshotbackup` format with a manifest, layout, settings and optional wallpaper.
- In-app GitHub Releases updater that compares the build number.
- In-app What's new screen read from `CHANGELOG.md`.
- Adaptive app icon (amber star with orbit line) and themed monochrome layer.

## Blocked by Android (cannot be done by any normal launcher)
- **Nova widget state**: Android ties widget ids and bound widget state to the host launcher. No launcher can move bound widget state from Nova. Slingshot restores widgets at the right place and size, unbound; open each widget once to bind it.
- **Hiding the status bar on Android 17**: Android does not let an ordinary launcher hide the system status bar on phones. Lawnchair has a status bar preference for what the OS allows. The OS limit is not faked.

## Still open in 1.1.0 (not blocked by Android)
Each of these is reported by the import report when the key is in the backup.
- **Nova Immersive folder look and exact preview shapes**: not built. The Immersive token, grid, colour and opacity are imported, but the folder is drawn with Lawnchair's window-style folder look. A separate full-screen Immersive skin needs a new folder renderer.
- **Pinch gestures** (`gesture_pinch`, `gesture_pinch_out`): not built. Slingshot's gesture system has no pinch gesture slot; adding one needs a new touch detector on the workspace.
- **Screen orientation** (`screen_orientation`): not built. Slingshot keeps the system rotation setting; the Nova value is not applied.
- **Night mode** (`night_mode`): not built. Slingshot follows the system theme; there is no separate Nova-style night mode setting to map to.
- **Page indicator style** (`desktop_scroll_indicator`): not built. Slingshot has one page indicator style and only its height setting.
- **Home search bar style and position** (`desktop_searchbar_style`, `qsb_style`, `searchbar_placement`): not built. Slingshot has one search bar look and position; the drawer search bar on/off is mapped.
- **Dock side margins** (`dock_width_margin`): not built. Slingshot has no separate dock margin setting.
- **App drawer grid rows** (`drawer_app_grid_rows`): not built. Slingshot sets row height instead of rows; `drawer_grid` is used for the column count.
- **App drawer transparency** (`drawer_transparency`): not built. Slingshot derives drawer colour from its theme; the colour itself is imported.
- **Drawer folder order** (`drawer_folders_before_apps`): not built. Slingshot keeps folders in its own order.
- **Restoring a backup picked from Samsung My Files**: the file picker must expose the file as a readable stream. If My Files does not, copy the file to Downloads or use the system Files picker. This is a file provider limit, not a limit in Slingshot.
