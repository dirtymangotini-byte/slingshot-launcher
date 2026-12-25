# Nova Launcher feature gap list (updated 2026-12-25, Slingshot 1.3.0)

Base: Lawnchair `16-beta` (Lawnchair 16.0.0-beta1.0), which carries AOSP Launcher3 from Android 17 and targets SDK 37.
This list says what Lawnchair already does, what Slingshot adds, what is done in 1.3.0, 1.2.1, 1.2.0 and 1.1.0, what is still open, and what is not possible on Android.
See [NOVA_MENU_MAP.md](NOVA_MENU_MAP.md) for the Nova settings and interaction map.

## Done in Slingshot 1.3.0
- **Assignable pinch gestures** (Nova, Smart Launcher 6.6): two-finger pinch in and pinch out on the home screen each run a chosen action. New rows in Gestures and inputs: "Pinch in with two fingers" (default: Show page overview) and "Pinch out with two fingers" (default: no action). New action "Show page overview". Pinch in the app drawer still changes grid columns. Imported from Nova `gesture_pinch` and `gesture_pinch_out`.
- **Nova "Show previews" action** now opens the page overview (new Show page overview action) instead of the recent apps screen. "Recent apps" still opens recent apps.
- **Nova night mode** (`night_mode`): AUTO (also SYSTEM) follows the system theme, ALWAYS (also ON/DARK) sets dark, NEVER (also OFF/LIGHT) sets light. Unknown values stay in the "not decoded" report.
- **Nova screen orientation** (`screen_orientation`): AUTO turns screen rotation on; PORTRAIT turns it off (portrait only). LANDSCAPE is reported as not applied because Slingshot has no landscape lock.
- **Multi-row dock** (Smart Launcher 6.6): already in the base. Dock → Dock rows sets 1 or 2 rows, and Dock → Dock pages adds more pages. No new code was needed; it was listed as open in 1.2.1 by mistake.
- **Nova import report**: the pinch, night mode and orientation keys are no longer listed as not decoded; they are checked by unit tests.

## Done in Slingshot 1.2.1
- **One Slingshot settings list**: the settings screen opens straight into the Slingshot list. The separate "Slingshot settings" row, the two announcements, the red debug-build banner, the default-launcher hint and the old Lawnchair category rows are removed from the settings screen.
- **Old categories folded in**: General, Home screen, At a Glance, Dock, App drawer and Search bar settings now live inside the matching Slingshot screens, each setting once. Home screen holds General's screen rotation and fonts plus At a Glance; Icon style holds General's Theme (theme, accent colour, colour style), Notification badges and the two-line drawer labels; Dock and App drawer each hold their own search bar screen; App drawer keeps the rest of its settings. The search bar, drawer grid, hidden apps, suggestions, background and advanced rows are unchanged.
- **Leftovers removed**: the hidden "Live information" switch and the Lawnchair About screen content (team, link hub, nightly updater). About is now Slingshot's own screen with a Lawnchair Apache 2.0 credit.
- **Slingshot name**: visible "Lawnchair" text in settings and hints now says Slingshot (default launcher hint, restart launcher, At a Glance mode name, accessibility prompts, on boarding, hotseat mode, Recents warning, bug report title). The sponsorship line in search provider settings no longer mentions Lawnchair.
- **Old screens redirect**: General opens the Slingshot settings list; At a Glance links open Home screen; notification-dot setup links open Icon style.

## Done in Slingshot 1.2.0
- **Nova-style settings list**: Home screen, App drawer, Folders, Dock, Icon style, Gestures and inputs, Page effects, About, and a Backup and restore group with Backup and Import from Nova. Each row opens the matching Slingshot or Lawnchair screen.
- **Icon style screen**: Icon theme (icon pack), Icon shape, Themed icons, Adaptive icon settings, plus Home screen and App drawer groups with icon size slider, label switch and label size slider.
- **Page effects pickers**: choose the home screen transition and the app drawer scroll effect from a dialog list.
- **Backup screen**: Back up to .slingshotbackup and Restore .slingshotbackup are on their own screen.
- **Nova home screen menu**: long-press the desktop for Wallpaper, Widgets, Slingshot settings, Add page and Edit pages. "Add page" adds one empty page at the end and shows it. The old default menu order is moved to the new one once.
- **Nova app shortcut menu order**: App info, Edit (was Customize), Uninstall, Remove, then the app's shortcuts and the Widgets row.
- **Long-press on empty app drawer space**: opens Slingshot settings, Widgets and Wallpaper.
- **Pinch on the home screen**: pinch in with two fingers to show the page overview.
- **Pinch in the app drawer**: pinch in or out changes the drawer grid columns by one (3 to 10) and shows a toast.
- **Folder long-press menu**: Edit (rename and cover mode) and a new Folder style row that opens the Folders settings.
- **Use icon pack for all apps**: from Lawnchair PR #7697 (Apache 2.0). Apps an icon pack does not cover use the pack icon for another activity of the same app, or the pack's `iconback`, `iconmask` and `iconupon` fallback. Toggle: Icon style → Adaptive icon settings.
- **Edge swipe gestures and Side drawer**: from Lawnchair PR #7698 (Apache 2.0). Gestures and inputs → Swipe in from left edge and Swipe in from right edge, each with a chosen action; a Side drawer action; Side drawer width and letter strip settings.

## Done in Slingshot 1.1.0
- **Vertical app drawer scroll effects**: Simple, Zoom, Cube, Card stack and Stack. Imported from Nova `drawer_scroll_effect` (SIMPLE, ZOOM, CUBE, CARDSTACK, STACK).
- **Home screen transition effects**: Simple, Zoom, Stack, Cube and Card stack. Imported from Nova `scroll_effect` (SIMPLE, ZOOM, STACK, CUBE, CARDSTACK).
- **Nova hidden apps from a backup**: `appgroups` rows with `groupId = -1` are added to Slingshot hidden apps.
- **Nova icon and label sizes**, **home screen side margins**, **app drawer grid and background colour**, **drawer search bar on/off**, **Nova action tokens** (`SCREEN_OFF`, `GLOBAL_SEARCH`, `GOOGLE_SEARCH`, `ASSIST`).

## Done in Slingshot 1.0.0
- **Nova folder styles for the data that maps**: `folder_window_config` (Window or Immersive token, rows, columns, background colour, opacity) and `folder_icon_config` (preview layout token).
- **Nova-only shortcuts and gestures**: Nova Settings and Nova Actions are remapped to Slingshot.
- **Drawer tabs and drawer folders** from a Nova backup. Smart folders that Nova made itself (`flags` bit 128) are skipped.

## Already covered by Lawnchair (not rebuilt)
- **Home screens**: grid size (rows and columns), icon size, label size, screen margins, infinite scroll, search bar providers and styles, dock as pages, dock background, scrolling wallpaper, status bar toggle.
- **Icons**: icon packs through the Launcher3 icon pack protocol, icon shape (including custom shape), themed icons, legacy and adaptive icon handling, icon normalisation options, widget overlap, resize any widget.
- **App drawer**: vertical list or paged grid, work profile tabs, hidden apps, folders in the drawer, alphabet fast scroll, swipe up to open, search in the drawer.
- **Folders**: shape, grid rows, background colour and opacity, icon previews, cover mode with swipe up, cover mode gestures on a folder (from Lawnchair 16).
- **Gestures**: swipe up and down, two-finger swipe up and down, double tap (default: sleep), home and back button actions, per-app icon gestures (swipe left, right, up, down), left and right edge swipes, side drawer.
- **Dock**: 1 or 2 rows, dock pages, dock columns, dock background.
- **Apps**: notification dots and counts where Android exposes them, long-press shortcuts, app info, uninstall, shortcut editing (Edit), pause app, open in store.
- **Widgets**: widget picker, resize, restore of the launcher database, widget state inside backups.
- **Backup**: own `.lawnchairbackup` format with staged, all-or-nothing restore.

## Added by Slingshot
- Slingshot settings screen with Nova's list order and wording (single list since 1.2.1).
- Icon style and Page effects screens, Backup screen, What's new screen, Updates screen.
- Page effects engine (home screen and vertical app drawer).
- Stronger `.novabackup` import with an honest per-file report of what maps and what does not.
- Own `.slingshotbackup` format with a manifest, layout, settings and optional wallpaper.
- In-app GitHub Releases updater that compares the build number.
- In-app What's new screen read from `CHANGELOG.md`.
- Nova-style home, shortcut, drawer and folder menus, home pinch to overview and drawer pinch for grid columns.
- Assignable pinch in and pinch out actions on the home screen.
- Adaptive app icon (amber star with orbit line) and themed monochrome layer.

## Blocked by Android (cannot be done by any normal launcher)
- **Nova widget state**: Android ties widget ids and bound widget state to the host launcher. No launcher can move bound widget state from Nova. Slingshot restores widgets at the right place and size, unbound; open each widget once to bind it.
- **Hiding the status bar on Android 17**: Android does not let an ordinary launcher hide the system status bar on phones. Lawnchair has a status bar preference for what the OS allows. The OS limit is not faked.
- **Kill-app on back / edge gesture** (Nova, Smart Launcher): Android 17 does not let a launcher kill another app's process through a back gesture. A launcher can only force-stop itself or open system app info.
- **Restoring a backup picked from Samsung My Files**: the file picker must expose the file as a readable stream. If My Files does not, copy the file to Downloads or use the system Files picker. This is a file provider limit, not a limit in Slingshot.

## Still open in 1.3.0 (not blocked by Android)
Each of these is reported by the import report when the key is in the backup, or is a known missing setting. None of these is built in 1.3.0.
- **Per-folder colour** (`folder_colors`): not built. Slingshot has one folder background colour and opacity for all folders, plus the folder shape. A colour per folder needs a new field on folder items in the launcher database and a new colour control in the folder edit sheet.
- **Folder sorting** (Nova folder edit sort; Smart Launcher): not built. The folder database has no sort setting and the folder Edit sheet only holds name and cover mode. Sorting needs a new folder database field and a sort control.
- **Two-finger rotate gestures** (Smart Launcher 6.6): not built. Assignable pinch in and pinch out now exist; rotate needs its own angle detector and a rotate action slot.
- **Nova Immersive folder look and exact preview shapes**: not built. The Immersive token, grid, colour and opacity are imported, but the folder is drawn with Lawnchair's window-style folder look. A separate full-screen Immersive skin needs a new folder renderer.
- **Page indicator style** (`desktop_scroll_indicator`): not built. Slingshot has one page indicator style and only its height setting. Nova's DOT, LINE and other styles need new indicator drawing.
- **Home search bar style and position** (`desktop_searchbar_style`, `qsb_style`, `searchbar_placement`): not built. Slingshot has one search bar look and position; the drawer search bar on/off is mapped.
- **Dock side margins** (`dock_width_margin`): not built. Slingshot has no separate dock margin setting; the dock follows the workspace margins.
- **App drawer grid rows** (`drawer_app_grid_rows`): not built. Slingshot sets a cell height factor instead of a fixed row count; `drawer_grid` is used for the column count.
- **App drawer transparency** (`drawer_transparency`): not built. The drawer background colour is imported; the opacity slider is not mapped because the Nova value format is not verified.
- **Drawer folder order** (`drawer_folders_before_apps`): not built. Slingshot keeps folders in its own order and has no separate folder order setting.
- **Landscape lock** (`screen_orientation = LANDSCAPE`): not built. Screen rotation on (auto) and off (portrait) are mapped; locking to landscape is not offered.
