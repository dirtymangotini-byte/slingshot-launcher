# Nova Launcher feature gap list (updated 2026-12-24, Slingshot 0.2.0)

Base: Lawnchair `16-beta` (Lawnchair 16.0.0-beta1.0), which carries AOSP Launcher3 from Android 17 and targets SDK 37.
This list says what Lawnchair already does, what Slingshot adds, what is done in 0.2.0, and what is not possible on Android.

## Done in Slingshot 0.2.0
- **Nova-only shortcuts** (Nova Settings, Nova Actions): **done**. Both shortcut rows in `nova.db` and gesture values in `nova.xml` are remapped. Nova Settings opens Slingshot settings. Nova Actions (App drawer, App search, Search, Recent apps, Notifications, Quick settings, Sleep, Assistant) run as Slingshot actions.
- **Icon swipe actions from a Nova backup**: **done**. `favorites.flingUpIntent` and `favorites.flingDownIntent` are decoded and set as the per-icon swipe up and swipe down gestures in Slingshot.
- **Nova app drawer tabs and drawer folders**: **done**. `drawer_groups`, `appgroups` and drawer group items (`container = -200 - groupId`) are read and imported as Slingshot drawer folders. Tab "hide apps from this tab" flags are not used.
- **Nova folder styles**: **done for the data that maps**: `folder_window_config` (Window or Immersive token, rows, columns, background colour, opacity) and `folder_icon_config` (preview layout token) are decoded and applied to Slingshot folder settings (rows, columns, background colour and opacity) and shown in the import report. Slingshot keeps Lawnchair's folder window look; a separate full-screen Immersive skin and Nova's exact preview shapes are not drawn.

## Already covered by Lawnchair (not rebuilt)
- **Home screens**: grid size (rows and columns), icon size, label size, screen margins, infinite scroll,
  search bar providers and styles, dock as pages, dock background, scrolling wallpaper, status bar toggle.
- **Icons**: icon packs through the Launcher3 icon pack protocol, icon shape (including custom shape),
  themed icons, legacy and adaptive icon handling, icon normalisation options, widget overlap, resize any widget.
- **App drawer**: vertical list or paged grid, work profile tabs, hidden apps, folders in the drawer,
  alphabet fast scroll (scrollbar), swipe up to open, search in the drawer.
- **Folders**: shape, grid rows, background colour and opacity, icon previews.
- **Gestures**: swipe up and down, two-finger swipe up and down, double tap, home and back button actions,
  per-app icon gestures (swipe left, right, up, down).
- **Apps**: notification dots and counts where Android exposes them (needs notification access),
  long-press shortcuts, app info, uninstall, shortcut editing.
- **Widgets**: widget picker, resize, restore of the launcher database, widget state inside backups.
- **Backup**: own `.lawnchairbackup` format with staged, all-or-nothing restore.

## Added by Slingshot (0.1.0, renamed in 0.2.0)
- Slingshot settings screen with Nova's sub-menu layout that links to the Lawnchair screens.
- Stronger `.novabackup` import with an honest per-file report of what maps and what does not.
- Own `.slingshotbackup` format with a manifest, layout, settings and optional wallpaper.
- In-app GitHub Releases updater that compares the build number.
- In-app What's new screen read from `CHANGELOG.md`.
- New adaptive app icon (amber star with orbit line) and themed monochrome layer.

## Blocked by Android (cannot be done by any normal launcher)
- **Nova widget state**: Android ties widget ids and bound widget state to the host launcher. No launcher can move bound widget state from Nova. Slingshot restores widgets at the right place and size, unbound; open each widget once to bind it.
- **Hiding the status bar on Android 17**: Android does not let an ordinary launcher hide the system status bar on phones. Lawnchair has a status bar preference for what the OS allows. The OS limit is not faked.

## Not built in 0.2.0
- **Vertical app drawer scroll effects** (Nova: Simple, Zoom, Cube, Card stack, Stack): not built. Lawnchair's drawer is a list; a scroll effect engine needs new animation code inside Launcher3's app drawer view, and it cannot be checked here without an Android 17 device or emulator.
- **Home page transition effects** (Nova: Simple, Zoom, Stack, etc.): not built for the same reason. Lawnchair scrolls pages without page transforms; adding them needs changes to Launcher3's page view.
- **Nova hidden apps from a backup**: not decoded. Public sources do not document where Nova stores the list of hidden apps (the `drawer_groups.hideApps` flag is per tab, and `allapps.flags` is not documented). Guessing could hide the wrong apps, so Slingshot does not guess. Hidden apps can still be set in Slingshot settings.
- **Nova folder Immersive full-screen look and exact preview shapes**: the style token, grid, colour and opacity are imported, but the folder is drawn with Lawnchair's own folder look. A separate Immersive skin is not built.
- **Other Nova settings not decoded yet** (the import report lists these for each file): icon and label sizes (`desktop_cellspecs`, `drawer_cellspecs`), search bar style and position, margins, page indicator style, app drawer grid size and background colour/transparency, drawer folder order, pinch gestures, screen orientation and night mode.
- **Restoring a backup picked from Samsung My Files**: the file picker must expose the file as a readable stream. If My Files does not, copy the file to Downloads or use the system Files picker. This is a file provider limit, not a limit in Slingshot.
