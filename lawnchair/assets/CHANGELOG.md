# Changelog

All notable changes to Slingshot (formerly Slingshot) are listed here, newest first.
This file is also the single source for the in-app **Settings → Slingshot settings → What's new** screen.

## [0.2.0] - 2026-12-24

The app is now called **Slingshot**.

### Changed
- New app name: **Slingshot** (was Slingshot). The app label, the settings screen title ("Slingshot settings"), What's new, the updater text and the docs use the new name.
- New app icon: an amber star with an orbit line on a plain dark blue background. It is an adaptive icon with a themed monochrome layer.
- Release APK files are named `slingshot-<version>-debug.apk` from this version on.
- README rewritten for Slingshot with a Download section, install steps, default home steps and Nova restore steps.
- Package id (`com.mangotini.slingshot`), repository name and signing key stay the same. Version 0.2.0 (build 2) updates over version 0.1.0 (build 1) and keeps layout, settings and backups.

### Nova backup import
- **Drawer tabs and drawer folders**: Nova `drawer_groups`, `appgroups` and drawer group items are read and imported as Slingshot drawer folders.
- **Nova folder styles**: `folder_window_config` (Window or Immersive token, grid rows and columns, background colour and opacity) and `folder_icon_config` (preview layout token) are decoded and applied to Slingshot's folder settings.
- **Per-icon swipe actions**: Nova `flingUpIntent` and `flingDownIntent` are decoded and set as the app's swipe up and swipe down icon gestures.
- **Nova-only shortcuts**: Nova Settings shortcuts and gestures now open Slingshot settings. Nova Actions shortcuts and gestures (App drawer, App search, Search, Recent apps, Notifications, Quick settings, Sleep, Assistant) run as Slingshot actions.
- **Import report** shows counts for mapped Nova shortcuts, icon swipe actions, and drawer tabs and folders.

### Nova gaps closed
- Vertical app drawer scroll effects, home page transition effects, Nova hidden apps and Nova widget state are not built; see `docs/NOVA_GAP_LIST.md` for the status of each item.

## [0.1.0] - 2026-12-24

First release, published as Slingshot. Fork of Lawnchair 16-beta (Apache License 2.0), rebuilt for Android 17.

### Added
- Slingshot settings menu with Nova's sub-menu layout: Home screen, App drawer, Folders, Icon layout, Gestures and inputs, Dock, Search, General, Backup and import, What's new, Check for updates, About.
- Own backup format `.slingshotbackup`: layout, settings and optional wallpaper. Restore works on its own and is all or nothing (staged, applied on the next launcher start).
- In-app update check from this app's GitHub Releases, compared by build number.
- In-app What's new screen, offline, read from this file.
- GitHub Actions workflow: runs unit tests, builds the debug APK, publishes release `v<version>` and updates the `android-latest` branch.
- Committed debug signing key so every debug build upgrades over the last one.

### Nova backup import (`.novabackup`)
Imports from `nova.db` (Launcher3-style `favorites` table) and `nova.xml`:
- Home screen layout: apps, shortcuts, folders, folder contents, deep shortcuts, widgets (position, span, provider), pages and dock slots.
- Grid: home columns and rows (`desktop_grid`, fallback `desktop_grid_cols`/`desktop_grid_rows`), dock columns (`dock_grid_cols`), dock pages (`dock_pages_count`).
- Icon pack (`theme_icon_pack`).
- Scrolling or static wallpaper (`wallpaper_scrolling`).
- App drawer as vertical list or paged grid (`drawer_style`), fast scroll (`drawer_fastscroll`).
- Gestures where the action has a match: swipe up, swipe down, two finger swipe up/down, double tap, home button, back button (app drawer, app search, recents, notifications, quick settings, assistant, search, sleep, no action).

Not decoded yet (the app also lists these for each file before restore):
- Folder style, grid, background, preview layout (`folder_window_config`, `folder_cellspecs`, `folder_icon_config`).
- Home/drawer icon size and label size (`desktop_cellspecs`, `drawer_cellspecs`).
- Search bar style and position (`desktop_searchbar_style`, `qsb_style`, `searchbar_placement`).
- Margins (`desktop_width_margin`, `dock_width_margin`), page indicator style.
- Home page transition and drawer scroll effect (`scroll_effect`, `drawer_scroll_effect`).
- App drawer grid size, tabs, background color and transparency, hidden apps, drawer groups.
- Pinch gestures, double tap on icons, icon swipe actions.
- Nova-only shortcuts (Nova Settings, Nova Actions) are skipped. They point at Nova, which is not installed.
- Widget state does not move between launchers. Widgets are placed unbound; Android widget ids are local to each launcher host. Open the widget once to bind it again.

### Based on Lawnchair
Lawnchair 16-beta already covers most Nova features: grids, dock, icon packs and icon shapes, themed icons, widget overlap and resize, app drawer list/grid, hidden apps, drawer folders, search bar providers, folders, gestures, notification dots, shortcuts, app info, uninstall and backups. See `docs/NOVA_GAP_LIST.md` for the full comparison.
