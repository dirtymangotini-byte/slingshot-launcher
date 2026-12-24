# Rival features: Lawnchair 16, Smart Launcher 6 and Nova Launcher (2026-12-24)

Slingshot is based on Lawnchair 16.0.0-beta1.0 (Apache License 2.0). This page lists what the latest builds of Lawnchair 16, Smart Launcher 6 and Nova Launcher add, what each feature does, and what Slingshot does about it in 1.2.0.

Sources are release notes, changelogs and public docs only. No feature is listed as built unless it is in the Slingshot source.

Status values:
- **Has it now** - built in Slingshot 1.2.0.
- **Already in base** - comes from Lawnchair 16-beta and works in Slingshot without new code.
- **Not built** - fits a free, local, no-account launcher, but is not in 1.2.0.
- **Skipped** - does not fit Slingshot's rules (needs a cloud account, a paid tier, ads or telemetry) or needs root or an online service.

| Feature | Who has it | What it does | Slingshot 1.2.0 |
|---|---|---|---|
| Home screen transition effects | Nova (Simple, Zoom, Stack, Cube, Card stack and more) | Pages scale, lift or turn while you swipe | **Has it now.** Simple, Zoom, Stack, Cube, Card stack. Slingshot Page effects picker, and imported from Nova `scroll_effect` |
| Vertical app drawer scroll effects | Nova (Simple, Zoom, Cube, Card stack, Stack) | Drawer rows scale, fade, lift or turn while you scroll | **Has it now.** Simple, Zoom, Cube, Card stack, Stack. Slingshot setting, and imported from Nova `drawer_scroll_effect` |
| Hidden apps from a Nova backup | Nova | Apps hidden from the drawer | **Has it now.** Nova `appgroups` rows with `groupId = -1` are imported into Slingshot hidden apps |
| Drawer tabs and custom categories | Nova, Smart Launcher 6 (6 default categories, custom categories need Pro) | Tabs and folders in the app drawer | **Already in base + import.** Slingshot imports Nova drawer tabs and folders as drawer folders. Auto-sorting into categories is **not built** |
| Icon size, label size, margins, drawer grid, drawer colour, search bar on/off | Nova, Smart Launcher 6 | Layout sizing and drawer look | **Has it now (import).** Imported from Nova `desktop_cellspecs`, `drawer_cellspecs`, `folder_cellspecs`, `desktop_width_margin`, `drawer_grid`, `drawer_background_color`, `drawer_searchbar_position`; the settings exist in Lawnchair screens |
| Cover-mode folders with per-direction swipe gestures | Lawnchair 16 Beta 1 (PR #7696), Smart Launcher 6 (swipe up on folder), Nova | Closed folder shows its cover; swipe on it runs a gesture | **Already in base.** Lawnchair `FolderCoverMode` with swipe up |
| App suggestions at the top of the drawer without root | Lawnchair 16 Beta 1, Nova | Shows suggested apps at the top of the drawer | **Already in base.** `show_suggested_apps_at_drawer_top` |
| Material 3 Expressive look, Google Sans Flex, adaptive tablet and foldable layouts | Lawnchair 16 Beta 1 | New Android 16/17 look and layouts that adapt to screen size | **Already in base** |
| Background blur | Lawnchair 16 Beta 1 | Blur behind some launcher surfaces | **Already in base** |
| 20+ icon shapes, separate folder icon shape, themed icon controls apart from icon packs | Lawnchair 16 Beta 1 | Icon and folder shape choice | **Already in base.** Icon shape, folder shape and themed icons screens |
| "Use icon pack for all apps" via Android 13 `iconback`/`iconmask`/`iconupon` | Lawnchair 16 Beta 1 (PR #7697) | Lets an icon pack draw icons for apps it has no icon for | **Has it now.** Took PR #7697 into Slingshot (Apache 2.0). Toggle: Icon style → Adaptive icon settings |
| Edge swipe gestures and a side drawer | Lawnchair 16 Beta 1 (PR #7698) | Swipe in from the screen edge to open a drawer or run a gesture | **Has it now.** Took PR #7698 into Slingshot (Apache 2.0). Gestures and inputs → Swipe in from left/right edge, Side drawer |
| Multi-row and multi-column dock with widgets and pages | Smart Launcher 6.6 | A larger dock with pages, extra rows and widgets | **Not built.** Lawnchair has dock pages; a multi-row dock needs a new hotseat layout and drag model |
| Pinch and rotate two-finger gestures | Smart Launcher 6.6, Nova | Pinch in or out to run an action (for example open the drawer) | **Has it in part.** Pinch in on the home screen shows the page overview; pinch in/out in the drawer changes the grid columns. Two-finger rotate and assignable pinch actions are **not built** |
| Liquid Glass / blur themes | Smart Launcher 6.6 | Glass-like themes for widgets and panels | **Not built.** Needs a new theme renderer |
| Per-folder custom colour | Smart Launcher 6.6 (build 011) | Each folder can have its own colour | **Not built.** Slingshot has one folder colour setting; a colour per folder needs a new folder field and edit control |
| Custom default home page, unified pages, landscape layouts | Smart Launcher 6.6 | Pick the page that Home returns to; tablet and landscape layouts | **Not built.** Slingshot opens on its main page and keeps the Lawnchair grid options |
| Search with unit conversion, shipment tracking and custom providers | Smart Launcher 6.6 | Extra answers in the search bar | **Skipped.** Shipment tracking and web answers need an online service. Lawnchair search bar providers stay |
| Weather and clock widgets, Your Feed (RSS) | Smart Launcher 6.6 | Built-in widgets and a news feed | **Skipped.** The feed needs an online service; the Android clock and widget picker cover widgets |
| KWGT backup import | Smart Launcher 6.6 (paid tier) | Restores KWGT widget setups | **Skipped.** Paid tier, and KWGT is a separate app |
| Auto-sorting apps into Smart categories | Smart Launcher 6.6 (custom categories need Pro) | Puts new apps into categories by type | **Not built.** Nova drawer tabs can be imported; local auto-sorting is not in 1.2.0 |
| Nova Now feed and Cards (Media, Weather, Calendar, Shortcut) | Nova Launcher 8.1 | A swipe-right feed with cards | **Skipped.** Needs an online feed and account services; breaks the local-only rule |
| Smart Folders that Nova fills itself | Nova Launcher 8.1 | Folders such as Games or Social that Nova fills by app type | **Skipped on import; not built.** Nova's own smart folders (`drawer_groups.flags` bit 128) are skipped so they are not copied. Home screen smart folders and their layout still import |
| Search history for web search suggestions | Nova Launcher 8.1 | Keeps past searches to suggest web results | **Skipped.** Tied to web search suggestions; Slingshot keeps no search history and no analytics |
| Nova Prime subscription and lifetime tier | Nova Launcher 8.1 | Unlocks extra features for paying users | **Skipped.** Slingshot has no paid tier |
| Ads, analytics and telemetry in Nova 8.1 | Nova Launcher 8.1 | Ads and usage data in the launcher | **Skipped.** Against Slingshot rules: no ads, no analytics, no account |
| Gemini / Assistant | Nova Launcher 8.1 | Voice assistant on a gesture | **Already in base.** Assistant gesture and QSB |
| QuickSwitch recents integration | Lawnchair 16 Beta 1 | Uses the launcher's recents on other launchers | **Skipped.** Needs root on Android 17 |
| Discover feed | Lawnchair 16 Beta 1 | Swipe-right news feed | **Skipped.** Online feed; listed as broken in the beta |

## What 1.1.0 took from this review

1. Nova's home page transitions and app drawer scroll effects, built as Slingshot's own effect engine (the largest visible gap for a Nova switcher).
2. Nova hidden apps, icon and label sizes, side margins, drawer grid, drawer background and drawer search bar toggles from the backup.
3. Nova action tokens for screen off, global search and assistant.

The next features from this table that fit the rules are "use icon pack for all apps" (Lawnchair PR #7697) and edge swipe gestures (Lawnchair PR #7698). They are not in 1.2.0.

## What 1.2.0 took from this review

1. "Use icon pack for all apps" from Lawnchair 16 PR #7697, with a toggle on the new Icon style → Adaptive icon settings screen.
2. Edge swipe gestures and the Side drawer from Lawnchair 16 PR #7698, in Gestures and inputs.
3. Pinch on the home screen to show the page overview, and pinch in the app drawer to change the grid columns.

The next features from this table that fit the rules are a multi-row dock and per-folder colour (both Smart Launcher 6.6). They are not in 1.2.0.

## Sources
- Lawnchair 16.0.0-beta1.0 release notes: https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0
- Lawnchair pull requests #7696 (cover-mode folder gestures), #7697 (use icon pack for all apps), #7698 (edge swipe), all Dec 2026
- Lawnchair docs: https://docs.lawnchair.app
- Smart Launcher 6.6 changelog: https://docs.smartlauncher.net/faq/changelog/6.6 and the Smart Launcher blog for 6.6 build 011
- Nova Launcher beta changelog: https://novalauncher.com/beta and Nova 8.1.3 release coverage (Droid-Life, Oct 2025); Nova "Nova is here to stay" note: https://novalauncher.com/nova-is-here-to-stay
- Nova backup format details from public docs of the Vulcan launcher importer (facts only; no code copied)
