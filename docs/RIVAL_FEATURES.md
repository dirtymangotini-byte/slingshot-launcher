# Rival features: Lawnchair 16, Smart Launcher 6.6 and Nova Launcher 9 (2026-12-25, Slingshot 1.3.0)

Slingshot is based on Lawnchair 16.0.0-beta1.0 (Apache License 2.0). This page lists what the latest builds of Lawnchair 16, Smart Launcher 6.6 and Nova Launcher 9 add, what each feature does, and what Slingshot does about it in 1.3.0.

Sources are release notes, changelogs and public docs only. No feature is listed as built unless it is in the Slingshot source.

Status values:
- **Has it now** - built in Slingshot 1.3.0.
- **Already in base** - comes from Lawnchair 16-beta and works in Slingshot without new code.
- **Not built** - fits a free, local, no-account launcher, but is not in 1.3.0.
- **Skipped** - does not fit Slingshot's rules (needs a cloud account, a paid tier, ads or telemetry) or needs root or an online service.

| Feature | Who has it | What it does | Slingshot 1.3.0 |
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
| Multi-row and extra-column dock with pages | Smart Launcher 6.6, Lawnchair 16 Beta 1 | A larger dock with pages and extra rows | **Already in base.** Dock → Dock rows sets 1 or 2 rows, Dock → Dock pages adds pages. Widgets inside the dock are **not built** |
| Pinch and rotate two-finger gestures | Smart Launcher 6.6, Nova 9, Nova older | Pinch in or out to run an action (for example open the drawer) | **Has it now for pinch.** Pinch in and pinch out on the home screen run chosen actions (pinch in: page overview by default); pinch in/out in the drawer changes the grid columns. Imported from Nova `gesture_pinch` / `gesture_pinch_out`. Two-finger rotate is **not built** |
| Edge swipe gestures to open any app or action | Nova 9.0.9, Lawnchair 16 Beta 1 | Swipe in from the left or right screen edge to jump to an app or action | **Has it now.** Gestures and inputs → Swipe in from left/right edge (Lawnchair 16 PR #7698) |
| AI themes, AI widgets and Nova Agents | Nova 9 | Type a prompt and an online AI builds a theme, widgets or a folder layout | **Skipped.** Needs an online AI service and an account; breaks the local-only, no-account rule |
| Search finds shortcuts inside apps | Nova 9.0.8 | App search also returns deep shortcuts (for example a contact) | **Not built.** Slingshot search covers apps, contacts and web providers from the base; deep shortcuts in search are not added |
| Import Nova folders as cover-mode folders | Lawnchair 16 (PR #7783, on 16-dev) | A toggle on the Nova restore screen that opens imported folders in cover mode | **Not built.** Nova folder data and style import, but each folder's cover mode is still set by hand in the folder Edit sheet |
| Custom default home page and infinite scroll | Smart Launcher 6.6 | Choose the page Home returns to; infinite home pages | **Already in base.** Long-press a page to set it as the default page, Infinite scroll on the home screen, and the "Always use default home page" option under experimental features. Landscape and foldable layouts also come from the base |
| Liquid Glass / blur themes | Smart Launcher 6.6 | Glass-like themes for widgets and panels | **Not built.** Needs a new theme renderer; the base keeps its Material 3 Expressive look and background blur |
| Widget stacks and the two-tab widget picker | Smart Launcher 6.6 | Stack several widgets in one cell and flip through them | **Not built.** Needs a new widget container, drag model and database field; the base widget picker is kept |
| Per-folder background drawn by the icon pack | Smart Launcher 6.6 | The icon pack draws the folder background | **Not built.** The folder background colour and opacity come from Slingshot settings |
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

The next features from this table that fit the rules were a multi-row dock and per-folder colour (both Smart Launcher 6.6). Multi-row dock turned out to be already in the base; per-folder colour is still open.

## What 1.3.0 took from this review

1. Assignable pinch in and pinch out actions on the home screen (Smart Launcher 6.6, Nova `gesture_pinch` / `gesture_pinch_out`), plus a new "Show page overview" action so Nova "Show previews" opens the page overview.
2. Nova 9's latest edge swipe gesture was already covered by the edge swipe gestures taken in 1.2.0.
3. Multi-row dock (Smart Launcher 6.6) was confirmed as already in the base: Dock → Dock rows sets 1 or 2 rows, next to dock pages.
4. Night mode and screen orientation from Nova backups are now mapped; landscape lock stays open.

Rejected in 1.3.0:
- **Nova 9 AI themes, AI widgets and Nova Agents**: an online AI service that builds themes and layouts. Against the rules (no account, no online service); not built.
- **Nova Now feed, Cards, Smart Launcher Your Feed and online search answers**: online feeds and services; not built.
- **Nova Prime / Smart Launcher Pro and Smart Launcher KWGT import**: paid tiers; not built.
- **Lawnchair QuickSwitch recents and Discover feed**: need root or an online feed; not built.
- **Nova analytics and ads**: against the rules.

The features that fit the rules and stay open after 1.3.0 are per-folder colour, folder sorting, two-finger rotate, Widget stacks, the Immersive folder skin, page indicator styles, home search bar style and position, and drawer transparency. They are listed with reasons in docs/NOVA_GAP_LIST.md.

## Sources
- Lawnchair 16.0.0-beta1.0 release notes: https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0
- Lawnchair pull requests #7696 (cover-mode folder gestures), #7697 (use icon pack for all apps), #7698 (edge swipe), all Dec 2026
- Lawnchair docs: https://docs.lawnchair.app
- Smart Launcher 6.6 changelog: https://docs.smartlauncher.net/faq/changelog/6.6 and the Smart Launcher blog for 6.6 build 011
- Nova Launcher beta changelog: https://novalauncher.com/beta and Nova 8.1.3 release coverage (Droid-Life, Oct 2025); Nova "Nova is here to stay" note: https://novalauncher.com/nova-is-here-to-stay
- Lawnchair 16 Report: https://9to5google.com/2026/12/23/lawnchair-16-launcher-update
- Lawnchair pull request #7783 (import Nova folders as covers, 16-dev): https://github.com/LawnchairLauncher/lawnchair/pull/7783
- Smart Launcher 6.6 changelog: https://docs.smartlauncher.net/products/faq/changelog/6.6
- Smart Launcher on Google Play (current release notes, Dec 2026): https://play.google.com/store/apps/details?id=ginlemon.flowerfree
- Smart Launcher 6.6 build 011 blog: https://www.smartlauncher.net/blog/smart-launcher-6-6-build-011-clearer-weather-more-personal-folders
- Nova Launcher 9.0.9 and 9.0.8 notes (mirrors of the Play Store "What's new"): https://apkpure.com/nova-launcher-home-screen/com.teslacoilsw.launcher/download/90900%20(9.0.9) and https://www.apkmirror.com/apk/instabridge-sweden-ab/nova-launcher/nova-launcher-home-screen-90800-9-0-8-release
- Nova Launcher home page and Nova Agents: https://novalauncher.com/
- Nova backup format details from public docs of the Vulcan launcher importer (facts only; no code copied) and from the Slingshot test fixture `sample.novabackup` (`night_mode` = `ALWAYS`, `screen_orientation` = `PORTRAIT` in that file; token lists accepted by Slingshot are broader and documented in `NovaSettingsMapper`)
