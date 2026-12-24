# Changelog

All notable changes to Slingshot are listed here, newest first.
This file is also the single source for the in-app **Settings → Slingshot settings → What's new** screen.

## [1.1.0] - 2026-12-24

Slingshot 1.1.0 closes most of the Nova Launcher gap list. It adds page and drawer scroll effects, imports Nova hidden apps, and imports more Nova settings. A new `docs/RIVAL_FEATURES.md` compares Lawnchair 16, Smart Launcher 6 and Nova Launcher with Slingshot.

### New
- **Home screen transition effects**: Simple, Zoom, Stack, Cube and Card stack. Set them in **Slingshot settings → Page effects**. Pages scale, lift or turn as you swipe.
- **Vertical app drawer scroll effects**: Simple, Zoom, Cube, Card stack and Stack. Set them in **Slingshot settings → Page effects**. Rows scale, fade, lift or turn as you scroll the vertical app drawer.
- **Nova scroll effects import**: Nova `scroll_effect` (home pages) and `drawer_scroll_effect` (app drawer) are decoded from the backup and set as Slingshot effects when they match: SIMPLE, ZOOM, STACK, CUBE, CARDSTACK.
- **Nova hidden apps import**: Nova stores hidden apps in `appgroups` with `groupId = -1`. Slingshot now decodes them and adds them to Slingshot's hidden apps. Existing hidden apps are kept.
- **Nova icon and label sizes**: `desktop_cellspecs`, `drawer_cellspecs` and `folder_cellspecs` are decoded. Icon size, label size and label on/off are applied to the home screen, app drawer and folder labels. Nova 1.25 scale = 100 %, 13 sp = 100 %.
- **Nova home screen side margins**: `desktop_width_margin` (NONE, SMALL, MEDIUM, LARGE) maps to the home screen side margin setting.
- **Nova app drawer grid, background and search bar**: `drawer_grid` / `drawer_app_grid_cols` sets the drawer column count. `drawer_background_color` sets the drawer background colour. `drawer_searchbar_position` = NONE turns the drawer search bar off.
- **Nova action tokens**: `SCREEN_OFF`, `GLOBAL_SEARCH`, `GOOGLE_SEARCH` and `ASSIST` now map to Slingshot actions.
- **Drawer smart folders**: Nova smart folders that Nova made itself (`drawer_groups.flags` bit 128) are skipped on import, so the drawer is not filled with copies.
- **Rival feature review**: `docs/RIVAL_FEATURES.md` lists what Lawnchair 16, Smart Launcher 6 and Nova Launcher 8.1 add and what Slingshot has, should have, or skips.

### Not built in 1.1.0 (each is listed with its reason in `docs/NOVA_GAP_LIST.md`)
- Nova Immersive folder skin (Slingshot keeps the Lawnchair folder window look; grid, colour and opacity are imported).
- Pinch gestures, screen orientation and night mode (Slingshot has no matching setting for these; the import report says so).
- Page indicator style, home search bar style and position, dock side margins, drawer transparency and drawer folder order (Slingshot has no matching setting; the import report says so).

## [1.0.0] - 2026-12-24

First release of **Slingshot** in its new repository `slingshot-launcher`. Slingshot is the new name of the open source launcher that recreates the Nova Launcher way of working. It is a fork of Lawnchair 16-beta (Apache License 2.0), built for Android 17 (SDK 37).

### Changed
- New app name: **Slingshot**. The app label, settings screen title ("Slingshot settings"), What's new, updater text and docs use the new name.
- New repository: `github.com/dirtymangotini-byte/slingshot-launcher`. New package id `com.mangotini.slingshot` (debug build: `.debug`). New debug signing key. Version 1.0.0, build 3.
- Release APK files are named `slingshot-<version>-debug.apk`. In-app update check reads GitHub Releases of the new repository. The `android-latest` branch holds the new files.
- App icon: an amber four-point star with an orbit line on a dark blue background. Adaptive icon with a themed monochrome layer.
- Own backup format is now `.slingshotbackup` (format name `slingshot-backup`). The deep link for the settings screen is `lawnchair://settings/slingshot`.
- Fresh repository with a short clean history. Nova Launcher is still the name of the launcher whose backups Slingshot imports.

### Nova backup import (`.novabackup`)
- **Home screen layout**: apps, shortcuts, folders, smart folders, deep shortcuts, widgets (right place and size, unbound), pages and dock slots.
- **Grid, dock columns and dock pages**, icon pack, scroll or static wallpaper.
- **App drawer**: vertical list or paged grid, alphabet fast scroll.
- **Drawer tabs and drawer folders**: Nova `drawer_groups`, `appgroups` and drawer group items are imported as Slingshot drawer folders.
- **Nova folder styles**: `folder_window_config` (Window or Immersive token, grid rows and columns, background colour and opacity) and `folder_icon_config` (preview layout token) are decoded and applied to folder settings.
- **Per-icon swipe actions**: Nova `flingUpIntent` and `flingDownIntent` are decoded and set as the app's swipe up and swipe down icon gestures.
- **Gestures**: swipe up/down, two finger swipe up/down, double tap, home and back button.
- **Nova-only shortcuts**: Nova Settings shortcuts and gestures now open Slingshot settings. Nova Actions shortcuts and gestures (App drawer, App search, Search, Recent apps, Notifications, Quick settings, Sleep, Assistant) run as Slingshot actions.
- **Import report**: honest per-file report with counts for mapped Nova shortcuts, icon swipe actions, and drawer tabs and folders, plus what is not decoded yet.

### Not built yet
- Vertical app drawer scroll effects, home page transition effects, Nova hidden apps from a backup, Nova folder Immersive skin and other Nova-only settings are not built. Nova widget state and hiding the status bar on Android 17 are blocked by Android. See `docs/NOVA_GAP_LIST.md` for the status of each item.
