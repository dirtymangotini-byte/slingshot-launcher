# How Slingshot compares with Nova Launcher and Smart Launcher

Updated 2026-12-25 for **Slingshot 1.9.0**.

This file compares the features Mango asked about, side by side, and says what Slingshot does
about each one. The rule for every row: free, local, no account, no analytics, no tracking.
Anything that stays out is listed with its reason here and in
[NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).

## Sources (checked December 2026)

- **Smart Launcher 6.6** (current release): Smart Launcher site and blog
  (https://www.smartlauncher.net/), changelog 6.6 and 6.6 build 011
  (https://docs.smartlauncher.net/products/faq/changelog/6.6), release notes on Google Play
  (https://play.google.com/store/apps/details?id=ginlemon.flowerfree). Smart Widgets arrived in
  6.1, the Widget Stack in 6.2, gestures on every home screen in 6.5 build 009, the RSS reader
  "Your Feed" in 6.5, and a new widget picker with Smart and Apps tabs in 6.6.
- **Nova Launcher 8/9**: Nova site (https://novalauncher.com/), Nova 8.1 and Nova 9.0.x release
  notes (https://novalauncher.com/beta and store mirrors), and Nova's "Nova is here to stay" note.
- **Slingshot**: this repository at 1.8.0 (Lawnchair 16.0.0-beta1.0 base).

## Comparison table

| Feature | Nova 8/9 | Smart Launcher 6.6 | Slingshot 1.9.0 | Decision | Reason |
|---|---|---|---|---|---|
| App categories and automatic sorting | Drawer tabs and folders, set by hand. No automatic category sorting | Smart categories from 6.5: apps sorted into 6 built-in categories plus user ones, drawn as a category bar in the App page (left, right or bottom). Automatic sorting used to share the app list with Smart Launcher's server; since 6.5 sharing is opt-in and automatic sorting is optional. Categories can be moved by dragging an app. Custom sorting needs Pro | **Yes, new in 1.9.0.** Every app gets one of 12 built-in categories (Communication, Media, Games, Tools, Shopping, News, Travel, Health, Finance, Food, Work, Other) or a category Mango adds. The suggestion comes from the Android category and a built-in local package list; a hand choice wins and is kept on app update. Drawer grouping: flat list (default), sections by category, or category pages (a category bar at the top). One sort order everywhere: A to Z, most used, recently installed, recently used. Works with search, hidden apps, the most used and predicted rows, drawer folders and the drawer row count. Nothing is sent to a server | **Built, local and free** | Smart Launcher's own docs say the app list only leaves the phone when automatic sorting on its server is turned on. Slingshot gets the same result with rules that run on the phone, so no list is shared and no account or Pro tier is needed. The drag-to-move gesture is replaced by Edit categories → tap an app → pick a category |
| Flower grid (icon groups) | No. Folders only | Smart Launcher's Flower layout (from SL3, later an "Icon Group" together with Honeycomb and Arch): icons packed in a hexagon-like pattern that fits more per row than a square grid | **Partly, new in 1.9.0: flower grid in the app drawer.** A packed honeycomb drawer layout next to the normal grid: even rows hold one more icon than the drawer columns, odd rows shift by half a cell and hold one fewer, and rows overlap slightly. It has its own row count (3 to 10). Icon Groups on the home screen stay out | **Built for the drawer; home icon groups stay out** | The flower layout is a drawer layout option, so it needs no database layout field or drag editor. Smart Launcher's home-screen Icon Groups (placing several flower, honeycomb or arch containers as widgets on the home screen) are a separate widget-like container and stay in the gap list |
| Adaptive icons and icon packs | Yes. Icon packs and adaptive icon shaping (some options in Prime) | Yes. Icon packs and adaptive shapes (more shapes in Pro); Icon Pack Studio | **Yes.** Icon packs, adaptive shapes, themed icons, "use icon pack for all apps" (taken from Lawnchair PR #7697 in 1.2.0) | **Equal** | Already in the base plus the 1.2.0 addition |
| Search across apps and the web | Yes. Apps, contacts, web search providers | Smart Search: apps, contacts, web, calculations, units, shipment tracking and search shortcuts; custom providers need Pro | **Yes for apps, contacts and web providers.** Web answers, unit conversion and shipment tracking are not built | **Equal on the core; extra answers stay out** | Apps, contacts and web providers come from the base. Shipment tracking and "instant answers" need an online service; custom providers are a Pro feature in Smart Launcher. Listed in the gap list |
| Weather clock | No built-in weather clock; uses widgets | Smart Widgets since 6.1: clock, clock with weather, weather, music, calendar, battery and more, drawn by the launcher | **Yes, as cards of the Combo widget (new in 1.8.0).** Clock card (time and date) and local weather card (Open-Meteo, last known coarse location, no account) | **Built** | Fits free, local, no account. Weather uses a public forecast feed, not an account service |
| Notification badges | Yes. Notification dots with badge styles (some in Prime) | Badges on app icons; some badge settings need Pro | **Yes.** Notification dots from the base, with count, colour and contrast options in Slingshot settings | **Equal** | Already in the base and extended in Slingshot settings |
| Gesture anywhere | Home screen gestures (double tap, swipe up/down, pinch and more, set by the user) | Gestures on every home screen since 6.5 build 009; two-finger gestures need Pro | **Partly.** Home screen gestures: double tap, swipe, pinch in/out, two-finger rotate, left/right edge swipe and new "Open news panel". Drawer pinch changes grid columns. Gestures do not run inside other apps | **Equal on the home screen; stays out elsewhere** | Slingshot follows Nova's home-screen model. Gestures inside other apps would need an always-on accessibility service; only the optional sleep action uses one. Two-finger gestures are free in Slingshot |
| Hide and blur apps | Hide apps with PIN or fingerprint; no blur of hidden apps | Hide apps free (PIN or fingerprint); blur of the home screen needs Pro | **Hide apps: yes** (base). **Blur: no** | **Hide: equal. Blur stays out** | Hiding is local and free in the base. App blur needs a separate rendering path for app icons and screens; Smart Launcher puts it behind Pro. Listed in the gap list |
| Feed panel | Nova Now feed with cards (online service) | "Your Feed": RSS reader since 6.5, on by default, swipe from the home screen, page position configurable, add any RSS site | **Yes, new in 1.8.0.** Off by default. Google News RSS UK edition (top stories, topics, keyword search), built-in feeds (BBC, Guardian, Sky, Reuters via Google News) and any RSS or Atom URL. Opens as a page to the right of the home screen: swipe the last page left, swipe in from the left edge, or use the "Open news panel" gesture or shortcut. One small cache file per feed on the phone. No network, slow feed and broken feed show the saved headlines and a plain reason | **Built** | It is a public feed request with no key and no account. Fetches only run while the panel is open or on its interval. The UI says that nothing leaves the phone except the feed request |
| Widget stacks | No | Widget Stack since 6.2: one resizable container holds several widgets and scrolls between them; drop a widget on the stack to add it; popup widgets need Pro | **Yes, new in 1.8.0.** "Combo widget" in the normal widget picker: one resizable card holds clock, weather, news headline, next calendar event, battery and now playing. Tap or swipe the card, or use the small arrows, to flip. The setup screen picks the cards and the size (Small 2×2, Medium 4×2, Large 4×3). Several stacks can be added | **Built** | Built inside Slingshot, so no extra app is needed. Calendar permission is asked only when the calendar card is picked; notification access is only offered for the now playing card. Dragging other apps' widgets into the stack stays out (listed in the gap list) |
| Quick lock | Double tap to sleep (screen off) | "Smart Display Off" through accessibility, Pro only | **Yes, free.** Sleep gesture action (double tap or another gesture) turns the screen off through an accessibility helper or device admin | **Built, and free** | Slingshot has no paid tier; the sleep action is already in the base |
| Backup and restore | Local backup file | Local backup file; Nova backup import added in 6.6 | **Yes.** Slingshot's own `.slingshotbackup` file (layout, settings, optional wallpaper), restore, and Nova backup import with an import log (1.7.0) | **Equal** | Local file only; no cloud |
| Multi-row dock with pages | Yes | Yes | **Yes** (base): dock rows 1 or 2, dock pages | **Equal** | Already in the base |
| App drawer side drawer and edge swipes | Edge swipes (Nova 9) | Not a separate feature | **Yes** (1.2.0): left/right edge swipe action, side drawer | **Equal** | Taken from Lawnchair PR #7698 in 1.2.0 |
| AI themes and AI widgets | Nova 9 "Nova Agents" and AI themes/widgets | No | Not built | **Stays out** | Needs an online AI service and an account; breaks the rules |
| Liquid Glass and blur themes | No | Yes (6.6) | Not built | **Stays out** | Needs a new theme renderer; the base keeps the Material 3 Expressive look |
| Nova Prime and Smart Launcher Pro tiers | Nova Prime subscription | Pro tier for several features | No paid tier | **Stays out** | Slingshot is free with no paid tier |
| Ads, analytics and tracking | Nova 8.1 had ads and usage data; Nova Prime removes some | Smart Launcher has a Pro tier and store services | None | **Equal to the rules** | Against Slingshot rules: no ads, no analytics, no account |
| KWGT backup import | No | Smart Launcher Pro | Not built | **Stays out** | Paid tier and a separate app |

## What 1.8.0 built from this review

1. **News panel** (Smart Launcher's Your Feed, Nova Now feed): off by default, Google News RSS UK
   edition for top stories, topics and keyword search, built-in BBC / Guardian / Sky / Reuters
   feeds, add any RSS or Atom URL, headline list with source, time and thumbnail, tap opens the
   browser, one on-phone cache per feed, plain reasons when the network or feed fails. Settings
   in one group: on/off, sources on/off, add a source by URL, refresh interval, clear cache, and
   a privacy note.
2. **Combo widget** (Smart Launcher's Smart Widgets and Widget Stack): one home screen card that
   stacks clock, local weather, news headline, next calendar event, battery and now playing.
   Flip by tap, swipe or the small arrows. Setup screen for the cards and the card size; several
   stacks can be added; it sits in the normal widget picker. Calendar permission is asked only
   when the calendar card is picked.
3. **Comparison and gap list**: this table and the 1.8.0 section of
   [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md), with the remaining items and reasons.

## What stays out and why

- **App categories and automatic sorting**: needs a new drawer section model; not part of this
  release.
- **Flower grid (icon groups)**: new container, drag-and-drop, database field and editor.
- **Blur of hidden apps and home screen blur themes**: separate rendering path; Smart Launcher
  puts blur behind Pro.
- **Dragging other apps' widgets into the combo stack**: the combo widget is a Slingshot widget
  with its own six cards; an open widget container would need a new host view and drag model.
- **Smart Search extra answers** (unit conversion, shipment tracking, custom providers):
  online answers or Pro features.
- **Gestures inside other apps**: would need an always-on accessibility service.
- **AI themes, AI widgets, Nova Agents**: online AI service and account.
- **Liquid Glass themes**: new theme renderer.
- **Paid tiers and KWGT import**: Slingshot has no paid tier; KWGT is a separate app.

## Earlier rounds (what 1.1.0 to 1.7.0 took from this review)

- **1.1.0**: home and drawer scroll effects engine; Nova hidden apps, icon and label sizes,
  margins, drawer grid, drawer background and search bar toggles from the backup; Nova action
  tokens.
- **1.2.0**: "use icon pack for all apps" (Lawnchair PR #7697), edge swipe gestures and side
  drawer (PR #7698), pinch on the home screen for the page overview, pinch in the drawer for
  grid columns, multi-row dock with pages.
- **1.3.0**: assignable pinch in/out actions and "Show page overview" for Nova "Show previews";
  lip rework.
- **1.4.0**: per-folder colour (new folder column and schema migration 33), folder sorting.
- **1.5.0**: Immersive folder skin, home search bar position, page indicator styles, two-finger
  rotate gesture.
- **1.6.0**: most used and predicted rows at the top of the app drawer, local-only usage counts
  and optional learned places.
- **1.7.0**: Nova import fixes (stream reading, entry choice, SQLite checks, rollback) and the
  import log with copy, save and share; settings search across Slingshot settings.
