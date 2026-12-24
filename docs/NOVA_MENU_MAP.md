# Nova menu and interaction map (Slingshot 1.2.0)

What Nova Launcher does, what Slingshot 1.2.0 does, and where it is. Facts about Nova come from
public Nova help pages, the Nova FAQ, Nova 8.x/9.x changelog notes and release coverage (links at
the end). Where Nova's own order could not be checked in a primary source, that is marked
"inferred".

## 1. Settings list

Nova 8.x Settings tab order (verified section names): Home screen, App drawer, Folders, Search,
Cards, Look & feel (contains Icon style), Gestures & inputs, Integrations, Notification badges,
Backup & restore, About. Nova AI, Cards and Integrations need online or paid services and are not
copied. Slingshot uses this order for its own list:

| # | Slingshot settings row | Nova wording / section | Screen |
|---|---|---|---|
| 1 | Home screen | Home screen | Lawnchair Home screen screen (grid, margins, icons, icons on home screen) |
| 2 | App drawer | App drawer | Lawnchair App drawer screen (list/grid, tabs, hidden apps, search bar) |
| 3 | Folders | Folders | Lawnchair Folders screen (shape, grid, colour, opacity, cover mode) |
| 4 | Dock | Dock (Home screen → Dock in Nova) | Lawnchair Dock screen (pages, background, search) |
| 5 | Icon style | Look & feel → Icon style | New Slingshot Icon style screen |
| 6 | Gestures and inputs | Gestures & inputs | Lawnchair Gestures screen (incl. edge swipes, side drawer, double tap sleep) |
| 7 | Page effects | Nova page transition and drawer scroll effect | New Slingshot Page effects screen with list pickers |
| 8 | Backup and restore (group heading) | Backup & restore | Group |
| 8a | Backup | Backup | New Slingshot Backup screen (.slingshotbackup create/restore) |
| 8b | Import from Nova | Import | Existing Nova `.novabackup` import flow |
| 9 | What's new / Check for updates / About | About | Existing Slingshot screens; About is Lawnchair's About and licence (Apache 2.0) |

Nova rows that map to a Slingshot screen but are not repeated in the list:
Search (Lawnchair dashboard → Search), Notification badges (Android/Lawnchair), General (theme and
system settings, Lawnchair dashboard → General).

### Icon style screen

| Row | Type | Data |
|---|---|---|
| Icon theme | Picker screen (icon packs) | Lawnchair icon pack selection (`pref_iconPackPackage`) |
| Icon shape | Picker screen (System, Circle, Squircle, Rounded square, Flower and more) | `icon_shape` |
| Themed icons | Picker screen (Off / Home / Home and drawer, enforce) | themed icons prefs |
| Adaptive icon settings | Screen with switches and sliders | Use icon pack for all apps (`iconPackFallback`, PR #7697), Reshape unthemed icons, Always reload icons, Shadow background icons |
| Home screen → Icon size | Slider 50–150 % | `home_icon_size_factor` |
| Home screen → Label | Switch | `show_icon_labels_on_home_screen` |
| Home screen → Label size | Slider 50–150 % (disabled when Label is off) | `home_icon_label_size_factor` |
| App drawer → Icon size | Slider 50–150 % | `drawer_icon_size_factor` |
| App drawer → Label | Switch | `show_icon_labels_in_drawer` |
| App drawer → Label size | Slider 50–150 % (disabled when Label is off) | `drawer_icon_label_size_factor` |

Nova puts icon size and label controls under Home screen / App drawer → Icon layout; Slingshot puts
them on the Icon style screen as the request asked, with the same names.

### Page effects screen

Two rows open a radio list dialog: Home screen transition (Simple, Zoom, Stack, Cube, Card stack)
and App drawer scroll effect (Simple, Zoom, Cube, Card stack, Stack). Stored in
`slingshot_prefs` (`home_effect`, `drawer_effect`).

## 2. Interactions

| Nova interaction | Nova behaviour | Slingshot 1.2.0 | Where |
|---|---|---|---|
| Long-press empty desktop | Wallpaper, Widgets, Settings; page editor for pages | Menu: Wallpaper, Widgets, Slingshot settings, Add page, Edit pages | `LauncherOptionsPopup` + `OptionsPopupView` |
| Add page | Adds a page to the desktop | Adds one empty page at the end and shows it | `LauncherOptionsPopup.addPage` |
| Edit pages | Page overview / edit mode | Enters Lawnchair edit mode | `OptionsPopupView.enterHomeGardening` |
| Long-press app icon | Shortcuts, App info, Edit, Uninstall, Remove, Widgets | Deep shortcuts row, then App info, Edit, Uninstall, Remove; Widgets in its own row below | `LawnchairLauncher.getSupportedShortcuts` + `PopupContainerWithArrow` |
| Rename / change icon | Edit dialog | Edit opens the app edit sheet (name and icon) | `LawnchairShortcut.CUSTOMIZE` (`action_customize` now "Edit") |
| Long-press empty app drawer | Launcher menu | Slingshot settings, Widgets, Wallpaper | `SlingshotDrawerTouch` + `OptionsPopupView.getDrawerOptions` |
| Swipe up on desktop | Action (default drawer) | Opens the app drawer by default; can be set to app search or anything else | `VerticalSwipeTouchController`, `Gestures` |
| Swipe down on desktop | Action (default notifications) | Opens notifications by default; can be set to search | `VerticalSwipeTouchController`, `Gestures` |
| Swipe on the dock | Runs the swipe gesture | Vertical swipe on the dock runs the swipe gesture (paged dock stays horizontal for paging) | `VerticalSwipeTouchController` |
| Double tap | Action (sleep) | Double tap to sleep is the default | `double_tap_gesture_handler` default `Sleep` |
| Pinch on home screen | Action (Nova: pinch in / pinch out gestures) | Pinch in with two fingers shows the page overview | `SlingshotPinchTouchController` |
| Pinch in the drawer | Not a Nova feature (Smart Launcher has category gestures) | Pinch in/out changes drawer grid columns by one, 3–10, with a toast | `SlingshotDrawerTouch` |
| Edge swipe | Nova: swipe left/right (two-finger in some docs); Lawnchair 16 adds edge swipes | Swipe in from left/right edge runs a chosen action; Side drawer action | `EdgeSwipeTouchController` (PR #7698), `Gestures` |
| Drag icons and widgets | Lift, move, resize handles | AOSP Launcher3 drag, resize, widget resize handles | Lawnchair / Launcher3 |
| Folder long-press | Edit folder: rename, icon, sort, style, colour | Edit (rename, cover mode) and Folder style (opens Folders settings) | `FolderLongPress` |
| Folder open | Window or Immersive folder | Lawnchair window folder with cover mode option | Lawnchair folder |
| App drawer scroll effects | Simple, Zoom, Cube, Card stack, Stack | Same five effects | `SlingshotEffects`, `AllAppsRecyclerView` |
| Home transitions | Simple, Zoom, Stack, Cube, Card stack | Same five effects | `SlingshotEffects`, `PagedView` |

## 3. Notes

- `action_customize` now shows "Edit" instead of "Customize", to match Nova's app menu word.
- The stored menu order of 1.0.0/1.1.0 is replaced once by the new Nova-style default order. A
  user who changed the order keeps their order and gets the new "Add page" row added.
- Drawer pinch reads and writes `drawer_columns` through the normal Lawnchair preference, so it
  triggers the same grid reload as the App drawer screen.

## Sources
- Nova Launcher FAQ: https://novalauncher.com/faq/
- Nova Launcher beta changelog: https://novalauncher.com/beta and https://novalauncher.com/beta/long
- Nova 8.1 features (Smart folders, Cards): https://novalauncher.com/nova-8-1
- Nova 8 settings walkthrough and section list (Goodroid, Android 17): https://goodroid.mediadoma.com/nova-launcher-safe-installation-and-setup
- Gestures & inputs row list (legacy and 8.x-era guides): https://androidcommunity.com/nova-launcher-feature-rich-and-fully-customizable-android-experience-20171102 , https://tadasore2024.livedoor.blog/archives/7487228.html
- App shortcut menu items (App info, Edit, Uninstall, Remove): https://www.digitaltrends.com/phones/how-to-use-nova-launcher , https://mashtips.com/guide-nova-launcher
- Icon style rows: https://www.digitaltrends.com/phones/how-to-use-nova-launcher , https://thorium-blog.com/novalauncher
- Lawnchair 16 PRs #7696, #7697, #7698: https://github.com/LawnchairLauncher/lawnchair/pull/7697 , https://github.com/LawnchairLauncher/lawnchair/pull/7698
