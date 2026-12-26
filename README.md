# Slingshot

Slingshot is a free, open source Android home app (launcher) that recreates the Nova Launcher
way of working. It is a fork of [Lawnchair](https://github.com/LawnchairLauncher/lawnchair)
16-beta (Apache License 2.0), which is built on AOSP Launcher3 from Android 17.
Version 2.0.15, versionCode 29, Android 17 (SDK 37).

No account. No cloud. No analytics. All data stays on the phone, with export.

## Download

- **Latest release APK:** https://github.com/dirtymangotini-byte/slingshot-launcher/releases/latest
  (file `slingshot-<version>-debug.apk`, also on the [Releases page](https://github.com/dirtymangotini-byte/slingshot-launcher/releases))
- **Release asset link:** the APK is always a GitHub Release asset:
  `https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v<version>/slingshot-<version>-debug.apk`.
  The `android-latest` branch holds text only: `version.txt` with the version, build number and
  release asset URL. It holds no APK files.
- **This version:** [v2.0.15](https://github.com/dirtymangotini-byte/slingshot-launcher/releases/tag/v2.0.15),
  file `slingshot-2.0.15-debug.apk`
- The app can also check for updates itself: **Slingshot settings → Check for updates**.

## What the app does

- **Home screen and app drawer** with grids, dock pages, icon packs, icon shapes, themed icons,
  widget overlap and resize, hidden apps, drawer folders, search bar providers, gestures and
  notification dots. Most of this comes from Lawnchair.
- **News panel** (Slingshot settings → News panel, off by default): Google News RSS UK
  edition top stories, topics and keyword search, built-in BBC News, The Guardian, Sky News
  and Reuters feeds, and any RSS or Atom URL. Open it by swiping the last home page left,
  swiping in from the left edge, or the "Open news panel" gesture or shortcut. One cache file
  per feed on the phone; saved headlines and a plain reason when the network or feed fails.
  Every story has a bookmark button and a Saved chip shows your saved stories (new in 2.0.0).
  **In-panel reading** (new in 2.0.12): a tap opens the story inside the panel instead of the
  browser. **Reader mode** removes menus, sidebars and scripts and shows the headline, byline,
  date, body and images in one column, with Small / Normal / Large text. JavaScript is off and
  third-party cookies are off, so no ad or tracker script runs. If a page needs JavaScript to
  show text, or reader mode cannot read it, the panel says so and offers **Open in browser**.
  Saved stories keep their last good reader text on the phone, so they open without a
  connection; unsaved stories do not. Settings → News panel has **Open stories in Slingshot**
  (on by default, turn off for the browser), **Reader font size** and **Clear saved article
  text**.
- **Search answers** (new in 2.0.0): apps, contacts, files, web providers, calculator, launcher
  settings, and offline unit conversion ("5 km to miles", "10 kg in lb", "100 f to c", "1 gb = mb").
- **Universal dock search bar** (new in 2.0.1): the dock search bar opens Slingshot search with
  apps, contacts, files, Android settings shortcuts, calculator and unit answers, Play Store
  suggestions and web suggestions. Dock search bar settings pick the sources, the web provider
  (Google, DuckDuckGo, Bing) and the old direct-Google action (Slingshot settings → Dock →
  Search bar settings → Dock search bar).
- **Drag to a category** (new in 2.0.1): long-press a category header or tab in the drawer to
  turn on drag mode, then drag an app onto a category. **Subgrid placement** (new in 2.0.1):
  Home screen → Widgets → Subgrid placement puts icons and widgets at half-cell positions.
- **Startup crash** (fixed in 2.0.3): the app drawer adapter asked the flower grid layout
  manager for its columns before it existed, which crashed the launcher on start from 1.9.0 on.
  The adapter now waits for the layout manager and still passes the drawer column count to the
  flower grid. The normal grid is unchanged.
- **Settings search crash** (fixed in 2.0.5): the search group names were inlined as 0 by the
  compile-time R class, so any settings search crashed. They now load the real ids at runtime,
  and a bad row is skipped. **News panel** (fixed in 2.0.5): duplicate stories no longer crash
  the list, a failed or empty feed shows a reason and Try again, and the Combo widget shows the
  selected enabled card when some cards are off.
- **Crash text** (fixed in 2.0.2): on a crash Slingshot writes `slingshot-crash.txt` to the
  public Downloads folder and to the app's own files, and posts the notification "Slingshot
  crashed, tap to view the error" that opens the text with a Copy button. The handler starts in
  attachBaseContext, so a crash in Application.onCreate is caught too. Where to find the file
  and what to send: [docs/CRASH_LOG.md](docs/CRASH_LOG.md).
- **Combo widget** (in the normal widget picker): one card that stacks clock, local weather,
  news headline, next calendar event, battery and now playing. Tap, swipe or use the small
  arrows to flip; setup picks the cards and the size; several can be added.
- **Explainable predictions and your own rules** (new in 2.0.11, Slingshot settings → App drawer):
  **Prediction data** shows launch counts biggest first with last launch time, usual hours,
  days and learned places, and which signal is on (Usage only, Usage plus time, Usage plus
  place), with location permission and Android Usage Access state in plain words. Delete one
  app's history, delete all learned data, or reset predictions to empty; each asks first.
  **App rules** adds Always show, Never suggest, pin to home or work, and pin to a day/time
  window. Never suggest beats Always show, and conflicting rules show a warning. Reasons show
  under each Predicted icon (`Pinned: weekday mornings`, `You open this at 08:00`). Rules live
  in the `prediction_rules` database table and in `.slingshotbackup` as `prediction_rules.json`;
  learned data stays on the phone and is not in backups. Slingshot does not use Android Usage
  Access. Details: [docs/PREDICTIONS.md](docs/PREDICTIONS.md).
- **Integrations** (new in 2.0.10, Slingshot settings → Integrations; all off by default, no
  cloud, no account, no branded widget, no new Android permission):
  - **Messages**: optional notification access. A **Messages card** and the Messages page in the
    Live cards panel group unread conversations from WhatsApp, Telegram, Signal, SMS and other
    messaging notifications. Each row shows the sender initial, conversation name, app name,
    time and unread count when the app gives one. Tap opens the conversation through the
    notification's content intent; **Open** shows the in-app panel with inline quick reply via
    the notification's own `RemoteInput` action. Group summaries do not double count, cancelled
    notifications remove their row, apps can be muted inside Slingshot, and a revoked access row
    says **Turn on message access**. The list is in memory only (cleared on restart); no
    notification text goes to disk or backups. **Limit:** WhatsApp and Telegram have no public
    local chat API, so Slingshot reads notifications only, not chat history; quick reply only
    appears when the notification offers a reply action. Rival: Niagara Launcher has integrated
    notifications with reply from the home screen
    ([niagaralauncher.com](https://niagaralauncher.com/),
    [Google Play](https://play.google.com/store/apps/details?id=bitpit.launcher)). Slingshot's
    version is app-agnostic and has no chat history.
  - **Smart home** (Android 11+): lists installed apps that publish Android Home controls
    (`ControlsProviderService`) and opens the system Home controls panel. Android 10 and older
    shows **Not available on this Android version**. **Limit:** the card does not show or toggle
    devices itself. Android has no public API for a third-party launcher to read other apps'
    home controls (`ControlsProviderManager` is system-only). The toggles stay in Android's own
    panel, which Samsung One UI and Pixel Launcher use as part of the OS
    ([Android device controls docs](https://developer.android.com/develop/ui/views/device-control)).
  - **Live cards**: a home screen **Live cards** widget that flips between now playing (from
    `MediaSession`, with play/pause and skip only when the session allows), next calendar event
    (optional `READ_CALENDAR`, off until granted), battery, next alarm, and optionally the
    Messages and Smart home pages. Each card can be turned off in the widget setup. **Limit:**
    now playing needs notification access. Rival: Smart Launcher 6 has built-in weather, photos,
    calendar, battery, music and notes widgets with widget stacks
    ([Google Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)); Niagara
    has a built-in calendar and weather widget. Slingshot puts media, calendar, battery, alarm,
    Messages and Smart home in one flip card and does not need separate brand widgets.
- **Widget stacks** (new in 2.0.6): one home screen block that holds two or more app widgets.
  In the widget picker, choose the **Widget stack** tab, pick two or more widgets and tap
  **Create stack**. Swipe up or down on the stack to change widgets; dots at the bottom show the
  page, and the page change ticks when **Slingshot settings → Home screen → Widget stack haptics**
  is on. Touch rule: a horizontal gesture always goes to the widget, a gesture that starts on a
  vertically scrollable widget goes to the widget, and a clear vertical swipe anywhere else pages
  the stack. Long press a stack to open its editor (reorder, remove, tap a page to open or set it
  up, add a widget, resize width and height, delete). Long press a single widget to get **Add to
  stack** when a stack is on the home screen. Stack layout, page order, widget ids and per-page
  state are stored in `favorites` + `widget_stack_pages` (schema 35) and included in
  `.slingshotbackup`; a page whose widget provider is missing becomes a labelled placeholder
  while the rest of the stack stays. Since 2.0.7 a stack page can also hold an icon group.
- **Icon groups** (new in 2.0.7): one home screen item that shows two or more apps as a small
  grid of icons; each small icon launches its app on one tap. A 1x1 group shows a 2x2 grid of
  four icons and a larger group shows up to nine in a 3x3 grid; extra apps sit behind a small
  **+N** tile that opens them as a list. Long press an empty home screen area and pick **Icon
  group** to pick apps in multi-select, or drag an app icon onto another app icon to make a
  group of the two. Long press a group to reorder, remove, add apps, choose Auto/2x2/3x3, resize,
  **Ungroup** back to single icons, or delete. Long press an app and pick **Add to group** to add
  it to a group. A widget stack can hold an icon group as a page (stack editor **Add icon group**
  or the **Widget stack** tab **Icon group** button); swipe paging and taps work as on the home
  screen. Groups are stored in `icon_groups` + `icon_group_apps` (favorites itemType 13, schema
  36), included in `.slingshotbackup` with a readable `icon_groups.json`, and a missing app
  shows as a labelled placeholder after a restore.
- **Page effects** (Slingshot settings → Page effects): home screen transition effect (Simple,
  Zoom, Stack, Cube, Card stack) and vertical app drawer scroll effect (Simple, Zoom, Cube,
  Card stack, Stack).
- **Nova-style settings menu**: Home screen, App drawer, Folders, Dock, Icon style, Gestures
  and inputs, Page effects, Backup and restore (Backup, Import from Nova), What's new, Check
  for updates, About. Icon style has icon theme, icon shape, themed icons, adaptive icon settings,
  and icon size, label switch and label size sliders for the home screen and the app drawer.
- **Nova-style interactions**: long-press the desktop for Wallpaper, Widgets, Slingshot settings,
  Icon group, Add page and Edit pages; long-press an app for App info, Edit, Add to group,
  Uninstall, Remove, shortcuts
  and Widgets; long-press empty app drawer space for Slingshot settings, Widgets and Wallpaper;
  pinch in on the home screen for the page overview; pinch in or out in the app drawer to change
  the grid columns; pinch in, pinch out and two-finger rotate on the home screen run the actions
  set in Gestures and inputs (pinch in shows the page overview by default); double tap to sleep;
  swipe up for the drawer and swipe down for notifications.
- **Folders**: shape, grid, colour and opacity, plus a colour per folder and sorting per folder
  (Manual, Name A–Z, Name Z–A) in the folder Edit sheet (schema version 33 migration).
- **Layout settings**: page indicator style (Dots or Line), dock side margins, app drawer rows
  (3 to 8, mapped to the cell height) and drawer folder order (folders before or after apps).
- **Edge swipe gestures** (from Lawnchair 16): swipe in from the left or right screen edge to run
  a chosen action, and an optional Side drawer.
- **Use icon pack for all apps** (from Lawnchair 16): with an icon pack on, restyle apps the pack
  does not cover with that pack's fallback background, mask and foreground.
- **Nova Launcher backup import (`.novabackup`)** with an honest report per file: what is
  imported and what is not decoded yet.
  - Home layout: apps, shortcuts, folders, smart folders, deep shortcuts, widgets (right place
    and size, unbound), pages and dock slots.
  - Grid, dock columns and dock pages, icon pack, scroll or static wallpaper.
  - App drawer as vertical list or paged grid, alphabet fast scroll.
  - Drawer tabs and drawer folders (from Nova `drawer_groups`, `appgroups` and drawer group items).
  - Nova folder style data: Window or Immersive token, folder grid, background colour and opacity,
    preview layout token.
  - Per-icon swipe actions (swipe up / swipe down) from Nova `flingUpIntent` / `flingDownIntent`.
  - Gestures: swipe up/down, two finger swipe up/down, pinch in/out, rotate, double tap, home and back button.
  - Drawer grid rows (`drawer_grid` rows or `drawer_app_grid_rows`), dock side margins
    (`dock_width_margin`), page indicator style (`desktop_scroll_indicator` DOT or LINE), and
    drawer folder order (`drawer_folders_before_apps`).
  - Night mode (`night_mode`: AUTO, ALWAYS, NEVER) sets the theme to follow the system, dark or light.
  - Screen orientation (`screen_orientation`): AUTO turns rotation on, PORTRAIT turns it off.
  - Nova hidden apps (`appgroups` with `groupId = -1`) added to Slingshot hidden apps.
  - Icon and label sizes (`desktop_cellspecs`, `drawer_cellspecs`, `folder_cellspecs`), home screen
    side margins (`desktop_width_margin`), app drawer columns (`drawer_grid`), app drawer background
    colour (`drawer_background_color`) and app drawer search bar on/off (`drawer_searchbar_position`).
  - Home screen transition (`scroll_effect`) and app drawer scroll effect (`drawer_scroll_effect`)
    for SIMPLE, ZOOM, STACK, CUBE and CARDSTACK.
  - Nova Settings and Nova Actions shortcuts and gestures, remapped to Slingshot: Nova Settings
    opens Slingshot settings; App drawer, App search, Search, Recent apps, Notifications, Quick
    settings, Sleep, Assistant and screen off actions run in Slingshot.
  - Not decoded yet (the app lists these before restore, with the reason): widget bound state,
    Nova's Immersive folder skin, landscape lock, home search bar style and position, and
    drawer transparency. See the gap list below.
- **Own backup format (`.slingshotbackup`)**: a ZIP with `manifest.json` plus layout, settings and
  optional wallpaper. Create and restore from Slingshot settings → Backup and import. Restore is
  staged and all or nothing. Since 2.0.0 it also holds the app categories and sort, the news
  panel sources and saved stories, and the Combo widget stacks.
- **Crash log and phone steps**: [docs/CRASH_LOG.md](docs/CRASH_LOG.md) says how crash capture
  works, what the 1.9.0 to 2.0.1 static check found, and how to send the crash text.
- **CI launch test (new in 2.0.4)**: [docs/CI_LAUNCH_TEST.md](docs/CI_LAUNCH_TEST.md) explains the
  Android emulator launch test that runs before the release and android-latest steps. A crash on
  start stops the publish.
- **Reviews (new in 2.0.4)**: [docs/APP_REVIEW.md](docs/APP_REVIEW.md) walks every screen and flow;
  [docs/CODE_REVIEW.md](docs/CODE_REVIEW.md) ranks code defects by severity with the smallest fix.
  Both are code inspection only, with no device run.
- **Launcher research** (updated 2026-12-25): [docs/LAUNCHER_RESEARCH.md](docs/LAUNCHER_RESEARCH.md)
  compares 16 launchers with a source link for every claim, includes the dated section
  "Rivals as of 2026-12-25" and where Slingshot can win, and gives the revised ranked build list.
  [docs/RIVAL_FEATURES.md](docs/RIVAL_FEATURES.md) and
  [docs/NOVA_GAP_LIST.md](docs/NOVA_GAP_LIST.md) are kept in step with it.
- **In-app What's new screen**, offline, read from [CHANGELOG.md](CHANGELOG.md).
- **In-app GitHub Releases updater** that compares the build number (`versionCode`).
- **App icon**: an amber star with an orbit line on a dark blue background. Adaptive icon with a
  themed monochrome layer.

## How to install

1. Open the [latest release](https://github.com/dirtymangotini-byte/slingshot-launcher/releases/latest)
   on the phone and download `slingshot-<version>-debug.apk`.
2. Open the file. If Android asks, allow **Install unknown apps** for the browser or file manager.
3. Tap **Install**. The package id is `com.mangotini.slingshot` (debug build: `.debug`). Debug
   builds are signed with the key in this repo, so a new version installs over the old one and
   keeps layout, settings and backups.

Slingshot has a new package id, so it installs as a new app next to older builds. Import your
Nova backup again, or restore a Slingshot backup.

## Set Slingshot as the default home app

On Samsung phones (One UI, Android 17):

1. Open **Settings → Apps → Choose default apps → Home app**.
2. Pick **Slingshot**.
3. Press the Home button or gesture.

You can also long-press an empty part of the home screen → **Settings** → **Home app**.

## Restore a Nova backup

1. In Nova Launcher, make a backup: **Nova Settings → Backup & Restore → Backup**. It creates a
   `.novabackup` file.
2. Copy the file to the phone's **Downloads** folder (the system file picker reads it best from there).
3. In Slingshot: long-press the home screen → **Home settings** → **Slingshot settings** →
   **Restore Nova backup** (also under **Backup and import**).
4. Pick the file. Slingshot reads it and shows a report: **Imports**, **Not decoded yet** and
   skipped items. Check the report, then restore.
5. Widgets are placed at the right place and size, but they must be opened once to bind them
   again. Android does not let one launcher copy widget state from another.

## Gap list, changelog and licence

- Feature gap list (what is done, what is already in Lawnchair, what is still open and why):
  [docs/NOVA_GAP_LIST.md](docs/NOVA_GAP_LIST.md)
- Rival feature review (Lawnchair 16, Smart Launcher 6.6, Nova Launcher 9): what Slingshot has,
  should have or skips, and why: [docs/RIVAL_FEATURES.md](docs/RIVAL_FEATURES.md)
- Changelog and what the Nova import maps: [CHANGELOG.md](CHANGELOG.md)
- Licence: Apache License 2.0 ([LICENSE.txt](LICENSE.txt)). Slingshot is based on Lawnchair
  (Copyright Lawnchair contributors) and AOSP Launcher3 (Copyright The Android Open Source
  Project). Lawnchair's original README is kept below the line.
- The debug signing key is in this repo (`keystore/slingshot-debug.jks`, `keystore.properties`).
  Do not use it for a Play Store upload.

## Build and test

You need JDK 21 and the Android SDK with platform `android-37.2` and build-tools `37.0.0`.

```shell
./gradlew testLawnWithQuickstepGithubDebugUnitTest
./gradlew assembleLawnWithQuickstepGithubDebug
```

The debug APK is written to
`build/outputs/apk/lawnWithQuickstepGithub/debug/Lawnchair.<version>.github.debug.apk`.
The GitHub Actions workflow `.github/workflows/slingshot-build-release.yml` runs the unit tests,
builds the APK, publishes release `v<version>` with `slingshot-<version>-debug.apk`, and updates
the `android-latest` branch with text files only (no APK).

---

## Upstream: Lawnchair 16

[![Build debug APK](https://github.com/LawnchairLauncher/lawnchair/actions/workflows/ci.yml/badge.svg)](https://github.com/LawnchairLauncher/lawnchair/actions/workflows/ci.yml)
[![Build release APK](https://github.com/LawnchairLauncher/lawnchair/actions/workflows/release_update.yml/badge.svg)](https://github.com/LawnchairLauncher/lawnchair/actions/workflows/release_update.yml)
[![Crowdin](https://badges.crowdin.net/e/188ba69d884418987f0b7f1dd55e3a4e/localized.svg)](https://lawnchair.crowdin.com/lawnchair)
[![OpenCollective](https://img.shields.io/opencollective/all/lawnchair?label=financial%20contributors&logo=open-collective)](https://opencollective.com/lawnchair)
[![Telegram](https://img.shields.io/endpoint?url=https%3A%2F%2Ftg.sumanjay.workers.dev%2Flccommunity)](https://t.me/lccommunity)
[![Discord](https://img.shields.io/discord/803299970169700402?label=server&logo=discord)](https://discord.gg/3x8qNWxgGZ)

Lawnchair is a free, open-source home app for Android. Taking Launcher3—Android’s default home app—as a starting point, it ports Pixel Launcher features and introduces rich customization options.

This branch houses the codebase of Lawnchair 16, which is currently in beta and is based on Launcher3 from Android 16. For Lawnchair 9 to 15, see the branches with the `9-` to `15-` prefixes, respectively.

### Lawnchair features

- Material 3 Expressive theming that follows your wallpaper and system colors.
- At a Glance widget support, with integration for [Smartspacer](https://github.com/KieronQuinn/Smartspacer).
- QuickSwitch support for Android Recents integration on Android 15-16 (root required).
- Global search for apps, contacts, and web results from the home screen.
- Customization options for icon packs, fonts, and color settings.

### Lawnchair links

- [Website](https://lawnchair.app)
- [Documentation](https://docs.lawnchair.app/)
- [News on Telegram](https://t.me/lawnchairci)
- [Discord](https://discord.com/invite/3x8qNWxgGZ)
- [X (formerly Twitter)](https://x.com/lawnchairapp)
- [Contributing guidelines](CONTRIBUTING.md)
