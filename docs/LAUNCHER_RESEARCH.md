# Android launcher research — December 2026

All sources on this page were read on **2026-12-25**. Every claim has a link to the source
that says it. Where a source does not say something, the cell says **Not found** (looked, no
mention in the sources read) or **Not verified** (a source hints at it, but no primary source
confirmed it). Nothing on this page comes from memory.

Launchers covered: Nova Launcher, Smart Launcher, Lawnchair 16, Pixel Launcher, Niagara Launcher,
Action Launcher, and the open source launchers worth knowing: Kvaesitso, Olauncher, Trebuchet
(LineageOS), Fugueti, Neo-Launcher and LaunchTime.

## 1. Current versions on 2026-12-25

| Launcher | Current version | Date | Other channel | Source | Read |
|---|---|---|---|---|---|
| Nova Launcher | **9.0.8** (90800) on Google Play; **9.0.9** (90900) rolling out | Play listing "Updated on Dec 22, 2026"; 9.0.9 mirrors Dec 23, 2026 | Beta channel build **not verified**: official beta changelog ends at 8.1.1 BETA, Jun 13, 2024 | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [APKMirror history](https://www.apkmirror.com/apk/instabridge-sweden-ab/nova-launcher/), [APKPure 9.0.9](https://apkpure.com/nova-launcher-home-screen/com.teslacoilsw.launcher/download/90900%20(9.0.9)), [Beta page](https://novalauncher.com/beta) | 2026-12-25 |
| Smart Launcher | **6.6**, newest announced build **034** (beta/Telegram channel); Play listing updated Dec 1, 2026. The Play version string itself is not shown on Play: **not verified** | Build 010 announced Apr 27, 2026; docs list 6.6 as "January 2026" (dates disagree) | Beta builds on the official Telegram channel | [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Blog: The sticky update](https://www.smartlauncher.net/blog/the-sticky-update), [Telegram](https://t.me/s/smartlauncher) | 2026-12-25 |
| Lawnchair 16 | **16 Beta 1**, tag `v16.0.0-beta1.0` | Dec 23, 2026 | Nightly `16-dev` builds (Dec 24, 2026) | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16), [Choose a version](https://docs.lawnchair.app/getting-started/choose-a-version) | 2026-12-25 |
| Pixel Launcher | **17 (907)** per third-party trackers. Google publishes no version number: **not verified** from a first-party source | APKMirror upload Oct 23, 2026 | Ships with Pixel system updates | [APKMirror](https://www.apkmirror.com/apk/google-inc/pixel-launcher/pixel-launcher-17-release/), [PixelLauncherEvolved releases](https://github.com/MrxSiN/PixelLauncherEvolved/releases) | 2026-12-25 |
| Niagara Launcher | **1.16.43** on the GitHub release channel; Play "Updated on Dec 15, 2026" (matches 1.16.42). Exact Play version string: **not verified** | 1.16.43 Dec 24, 2026 | Community APK builds; no betas on Play | [GitHub releases](https://github.com/NiagaraLauncher/Niagara-Issues/releases), [newreleases v1.16.43](https://newreleases.io/project/github/NiagaraLauncher/Niagara-Issues/release/v1.16.43), [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) | 2026-12-25 |
| Action Launcher | **53.0** on Google Play | Updated Oct 11, 2026 | Beta group at actionlauncher.com/beta; site release notes stop at v52.0 | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) | 2026-12-25 |
| Kvaesitso | **v1.42.2** (GitHub); F-Droid shows 1.42.1-fdroid | GitHub v1.42.2 Dec 20, 2026 | F-Droid, IzzyOnDroid, MM20 repo | [Release v1.42.2](https://github.com/MM2-0/Kvaesitso/releases/tag/v1.42.2), [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) | 2026-12-25 |
| Olauncher | **v6.9.17** | GitHub Sep 17, 2026; F-Droid build 113 added Sep 19, 2026 | F-Droid | [Releases](https://github.com/tanujnotes/Olauncher/releases), [F-Droid](https://f-droid.org/packages/app.olauncher) | 2026-12-25 |
| Trebuchet (LineageOS) | No standalone version found. Default branch `lineage-22.2`, commits to Dec 1, 2026 | — | Ships inside LineageOS builds | [Repo](https://github.com/LineageOS/android_packages_apps_Trebuchet), [Commits](https://github.com/LineageOS/android_packages_apps_Trebuchet/commits) | 2026-12-25 |
| Fugueti (Lawnchair 16 fork) | Release tag and licence **not verified** | — | GitHub | [Repo](https://github.com/fugueti/launcher), [XDA thread](https://xdaforums.com/t/app-android-16-fugueti-lawnchair-based-launcher.4809803) | 2026-12-25 |
| Neo-Launcher | **0.9.3**, last release Dec 18, 2023 (dormant) | — | GitHub | [Releases](https://github.com/NeoApplications/Neo-Launcher/releases), [Repo](https://github.com/NeoApplications/Neo-Launcher) | 2026-12-25 |
| LaunchTime | No current release found; repo created 2017. Current activity **not verified** | — | GitHub | [Repo](https://github.com/quaap/LaunchTime) | 2026-12-25 |

## 2. Feature tables

Each table uses the feature list from the request. "Source" links the exact page read on
2026-12-25.

### 2.1 Nova Launcher (9.0.x, owned by Instabridge Sweden AB)

Source for ownership: [Nova is here to stay](https://novalauncher.com/nova-is-here-to-stay).

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "Control your desktop, app drawer, dock and folders"; "Icon size, label colors, vertical or horizontal scroll and search bar positioning"; "Subgrid positioning — snap icons and widgets in between grid cells"; 8.0.18 dock placement improvements on large screens. Exact grid size list: **Not found** | [Site](https://novalauncher.com/), [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [Beta notes](https://novalauncher.com/beta) |
| Icon packs and adaptive icons | "Nova supports thousands of icon themes available in the Play Store"; themed icon pack shown on Play. "Adaptive icons" as a named feature: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher) |
| Icon shapes and sizes | "reshape all icons to a shape of your choice"; "Icon size". Number of shapes: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher) |
| Folders (styles, colours, sorting, cover) | Home folders by dragging one icon on another; drawer folders at "Nova Settings -> App drawer -> Drawer groups -> Folders". Folder cover mode, styles and colours: **Not found** | [FAQ](https://novalauncher.com/faq/) |
| App drawer styles | "vertical or horizontal scroll and search bar positioning"; "custom tabs or folders in the app drawer"; "Drawer groups"; Cards. Named "sections" or "pages" styles: **Not verified** | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [Site](https://novalauncher.com/) |
| App categories and automatic sorting | From 8.1: "Smart folders — Nova can automatically organize your apps into Smart Folders. Go to Nova Settings > App Drawer > Smart Folders". No newer category list found in 9.0.x notes. FAQ: drawer apps and folders sort alphabetically, no manual sort | [Nova 8.1](https://novalauncher.com/nova-8-1), [FAQ](https://novalauncher.com/faq/) |
| Search | Apps, contacts and "other services"; "instant Micro Results for calculations, unit conversions, package tracking"; 9.0.8 "Search finds shortcuts inside your apps"; 8.0.15 Google web suggestions. Searching the launcher's own settings from search: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [Beta notes](https://novalauncher.com/beta) |
| Gestures anywhere | Prime: "pinching, swiping or two-finger swiping", double tap, double-tap notification bar; 9.0.9 "Swipe in from the left or right screen edge to jump to any app or action you choose (Nova Prime)". Gestures inside other apps: **Not found** | [Site](https://novalauncher.com/), [APKPure 9.0.9](https://apkpure.com/nova-launcher-home-screen/com.teslacoilsw.launcher/download/90900%20(9.0.9)) |
| Dock and page indicators | Dock is customizable ("Control your desktop, app drawer, dock and folders"); 8.0.18 "Dock placement improvements on large screens", "Restore the vertical dock background". Page indicator options: **Not found** | [Site](https://novalauncher.com/), [Beta notes](https://novalauncher.com/beta) |
| Widgets and widget stacks | Widgets: "snap icons and widgets in between grid cells"; 9.0.8 "Widgets fit their space better"; "Restoring a backup on the same phone keeps widgets". Widget stacks: **Not found**; 8.1 has "new customizable app cards, widget cards" (Cards) | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [Beta notes](https://novalauncher.com/beta) |
| News or feed panel | Nova Now: "a new surface to find your apps and content… accessed to the left of your home screen"; "You can still access the Google/Smartspacer feed with an additional swipe"; "Move the Weather and Maps cards from the drawer to Nova Now"; separate sideloaded Google Discover via Nova Google Companion | [Nova 8.1](https://novalauncher.com/nova-8-1), [Beta notes](https://novalauncher.com/beta), [Now Companion](https://novalauncher.com/nowcompanion/) |
| Weather clock | A "Weather card" exists (moved to Nova Now in 8.1). A weather clock widget: **Not found** | [Beta notes](https://novalauncher.com/beta) |
| Notification badges and dots | Prime only: "Dynamic Badges, Notification Dots or Numeric Dots"; "you can't mix two badge types"; "Nova Settings -> Notification Badges" | [FAQ](https://novalauncher.com/faq/) |
| Themes and blur | AI Themes (Nova AI): "type a prompt describing the look you want… Nova AI creates a theme with coordinated wallpaper, colors and icons"; Material You colours from the system or own colours; dark mode sync. Blur: "It is not currently an option or planned at this time" | [Play event](https://play.google.com/store/apps/eventdetails/4829340180510284160), [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [FAQ](https://novalauncher.com/faq/) |
| Hide and lock apps | Hide apps (Prime): "Nova Settings -> App drawer -> Hide apps"; caveat: "Any hidden apps will still show up on the home screen and in search." Lock apps: **Not found** | [FAQ](https://novalauncher.com/faq/), [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher) |
| Backup, restore and Nova import | "Backups can be stored locally or saved to the cloud"; 9.0.8 keeps widgets when restoring a backup on the same phone | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher) |
| Privacy (what leaves the phone) | FAQ: "Nova collects crash reporting and analytics." Play data safety: may collect app activity, app info and performance, device IDs; may share location, app info and performance. Privacy policy (2026-04-20, Instabridge-wide): collects IP address, device and advertising identifiers, uses Google Analytics, ads from Google, Meta, Unity; "sold and/or shared" personal information for cross-context behavioural advertising (opt-out by email). Accessibility service for desktop gestures: "No data is collected"; notification listener for badges and media controls | [FAQ](https://novalauncher.com/faq/), [Data safety](https://play.google.com/store/apps/datasafety?id=com.teslacoilsw.launcher), [Privacy](https://novalauncher.com/privacy/) |
| Price and paid tiers | Free with ads; "Nova Prime is available as a yearly subscription or lifetime purchase". Play: Nova Launcher Lifetime Prime **$29.99**; legacy Prime unlocker **$4.99** still listed. "Nova Plus" tier and AI widgets: the changelog names "(Nova Plus)"; the $15/month or $100/year figure comes from a secondary review only: **Not verified** | [Site](https://novalauncher.com/), [FAQ](https://novalauncher.com/faq/), [Lifetime Prime](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher.prime), [SoftForja review](https://www.softforja.com/blog/best-launcher-apps-for-android) |
| Update system | Google Play stable; 9.0.9 "rolling out gradually" through Play; "Nova Settings > Beta features" turns new features off; beta channel opt-in via Play testing or tesladirect APK; in-app check at "Nova Settings > Nova Launcher Version > Beta" | [Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher), [APKPure 9.0.9](https://apkpure.com/nova-launcher-home-screen/com.teslacoilsw.launcher/download/90900%20(9.0.9)), [Beta page](https://novalauncher.com/beta) |

### 2.2 Smart Launcher (6.6)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "Organize your icons and widgets using the innovative Fluid Grid System"; "position any item on your screen with great precision". 6.6: "Foldable and landscape layouts", "Flexible page system" (home pages and extra pages unified), infinite scroll, customizable default page. Modular pages: Home, App, Search, News | [Site](https://www.smartlauncher.net/), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6) |
| Icon packs and adaptive icons | "use your favorite icon packs"; "Use adaptive icons for a more consistent visual style"; 6.6 "better icon pack color support" | [Site](https://www.smartlauncher.net/), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Icon packs docs](https://docs.smartlauncher.net/work-with-smart-launcher/icon-packs) |
| Icon shapes and sizes | Free vs Pro table: "Adaptive icon shapes: 5 (Free) / 30* (Pro)"; 6.6 "Added many new icon shapes" | [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6) |
| Folders (styles, colours, sorting, cover) | "create additional categories and folders"; "Folders in the app page: No (Free) / Yes* (Pro)"; 6.6 "Swipe up to open folders" (tap opens first app, swipe opens folder); build 032 folder background drawn by launcher, icon pack or none. Folder styles, colours, sorting, cover mode: **Not found** | [Site](https://www.smartlauncher.net/), [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [Telegram](https://t.me/s/smartlauncher) |
| App drawer styles | Category bar; "App Page: All your apps automatically grouped by categories"; "Icon Groups" named on the docs introduction. Explicit "list", "pages" or "flower grid" drawer style names: **Not verified** | [Site](https://www.smartlauncher.net/), [Introduction](https://docs.smartlauncher.net/products/faq/start-here/introduction) |
| App categories and automatic sorting | "Smart Launcher can automatically sort your apps into categories. And if that's not enough, you can create additional categories and folders"; "Custom app sorting: No (Free) / Yes* (Pro)"; build 031 alphabetical index on the App page; build 010 remembers last App page position | [Site](https://www.smartlauncher.net/), [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Telegram](https://t.me/s/smartlauncher), [Blog](https://www.smartlauncher.net/blog/the-sticky-update) |
| Search | Smart Search: "Find apps and contacts instantly, search the web, run calculations, or start common actions"; 6.6 abbreviations, unit conversions, shipment tracking; "add your own websites and services as search providers"; build 027 search shortcuts (weather, date, battery, notification count; 1 free, up to 6 with Pro); build 034 finds documents, archives and other files; Pro: custom search provider | [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66), [Telegram](https://t.me/s/smartlauncher) |
| Gestures anywhere | "Configure gestures and hotkeys for actions such as turning off the screen or opening notifications"; 6.6 "Advanced gestures: New two-finger gestures like pinch and rotate, plus improved gesture consistency across all home pages"; 2025: four full screen gestures (pinch in, pinch out, rotate right, rotate left) and per-icon swipe actions; "Double finger gestures: No (Free) / Yes (Pro)". An explicit "gestures anywhere" name: **Not verified**; gestures inside other apps: **Not found** | [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66), [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions) |
| Dock and page indicators | 6.6: "A brand new dock system that supports multiple rows and columns, widgets, and multiple dock pages"; "more dock pages". Page indicator options: **Not found** | [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6) |
| Widgets and widget stacks | "responsive widgets for weather, photos, calendar, battery, music, notes"; "Widget stacks let you place multiple widgets in the same space and scroll between them"; build 032 widget stacks hold icon groups and remember their cover; widget picker Smart and Apps tabs; "Extra widget pages: 1 (Free) / Up to 9 (Pro)"; "Popup widgets: No / Yes (Pro)" | [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Telegram](https://t.me/s/smartlauncher), [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions) |
| News or feed panel | "Your Feed" news page: "RSS support", "Follow your favorite sources using the customizable built-in news reader"; 6.6 reading mode, topic browsing, provider filtering, bookmarks, better RSS handling | [Site](https://www.smartlauncher.net/), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6) |
| Weather clock | Built-in weather widget; build 010: AccuWeather provider, "the Smart Launcher weather widget is now available for free to all users"; rain effect. A widget specifically named "Weather Clock": **Not found** | [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Blog](https://www.smartlauncher.net/blog/the-sticky-update), [Telegram](https://t.me/s/smartlauncher) |
| Notification badges and dots | "Notification badges in the app page: No (Free) / Yes (Pro)"; "Show notification count" option; "See which apps have active notifications without installing an additional plugin" | [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Tutorials](https://docs.smartlauncher.net/products/faq/personalization/tutorials), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree) |
| Themes and blur | Ambient Theme colours from wallpaper; theme editor; Google Fonts; 6.6 "Liquid Glass" style with adjustable blur and vibrancy; "Blur effect: No / Yes* (Pro)"; AMOLED black and Ultra immersive mode are Pro | [Site](https://www.smartlauncher.net/), [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary) |
| Hide and lock apps | "Hide private apps and protect them with a PIN"; long press an app, press the eye icon; build 010 Private Space button can open Samsung Secure Folder | [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree), [Introduction](https://docs.smartlauncher.net/products/faq/start-here/introduction), [Tutorials](https://docs.smartlauncher.net/products/faq/personalization/tutorials), [Blog](https://www.smartlauncher.net/blog/the-sticky-update) |
| Backup, restore and Nova import | 6.6 "Nova Launcher backup import: You can import backups from Nova Launcher to quickly migrate your home screen layout, icons, and basic setup"; third-party widget configs can be backed up through an API; builds 028/031: missing items keep their place, a backup from a newer version is refused | [Changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6), [Telegram](https://t.me/s/smartlauncher) |
| Privacy (what leaves the phone) | App list shared only with explicit consent for server-side sorting: "We transmit only app package names, without attaching an account, device or installation identifier"; own usage analytics; approximate location shared with the weather provider; "Our apps do not display personalized advertising"; no selling of personal data; data in Italy/EU; analytics kept 14 months, crash data 90 days. Play data safety: collects app activity, app info and performance, device IDs; no data shared with third parties | [Privacy policy](https://www.smartlauncher.net/privacy), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree) |
| Price and paid tiers | Free with in-app purchases; Pro with subscriptions since 2018 or a lifetime licence; Features marked * need the Feature Pack (in Pro since 2018). Exact current Pro price: **Not verified** (not on pages read; Play price range did not render). Lifetime licence price "at least 20x" its 2012 $1 price | [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions), [Price page](https://docs.smartlauncher.net/products/faq/purchases-and-plans/price-of-smart-launcher), [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree) |
| Update system | Google Play updates; official APK direct download; "Telegram Channel for APK Updates"; beta tester program; builds ship through the beta channel first | [APK page](https://www.smartlauncher.net/apk), [Contribute](https://www.smartlauncher.net/contribute), [Telegram](https://t.me/s/smartlauncher), [Blog](https://www.smartlauncher.net/blog/the-sticky-update) |

### 2.3 Lawnchair 16 (Beta 1)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "Lawnchair now adapts its layout to your device… normal phone, a small phone, a large phone, a tablet, a foldable"; dock grid rows and columns setting; extra dock row; multiple dock pages | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| Icon packs and adaptive icons | Icon packs and themed icons now separate settings; "Themed icon source" (home screen / home screen and app drawer); per-icon customize; Lawnicons companion | [Blog](https://lawnchair.app/blog/lawnchair-16), [Theming docs](https://docs.lawnchair.app/core-features/theming-and-icons), [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0) |
| Icon shapes and sizes | Release notes: "10+ icon shapes" (blog says "20+ icon shapes"); separate folder shape masks | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| Folders | Faster folder editing; long-press folder actions in the drawer; "Cover mode in folders" — "replaces the default folder icon with the icon of the first app inside the folder"; folder shape masks | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| App drawer styles | Redesigned Material 3 Expressive drawer; app predictions at the top ("Suggested applications"); work-profile tabs; search in the drawer. Categories in the drawer: **Not verified** for 16 (the 16 notes do not mention Caddy) | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| App categories and automatic sorting | **Not verified**: 16 release notes do not mention automatic categorization or a sort-order setting | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0) |
| Search | Reworked search; dock search bar and app-drawer search; third-party web providers (Cromite, Vivaldi, Waterfox); result types documented | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Search docs](https://docs.lawnchair.app/core-features/search) |
| Gestures anywhere | Actions system ported back (gestures map to launcher and system actions, Quick Settings, Recents); per-icon swipe gestures in four directions; two-finger swipe. Inside other apps: **Not found** | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| Dock and page indicators | Dock padding, background colour, corner radius, live preview, multiple dock pages, extra dock row, widgets in the dock, dock icon labels. Page indicator customization: **Not verified** | [Blog](https://lawnchair.app/blog/lawnchair-16), [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0) |
| Widgets and widget stacks | Widgets supported, including in the dock; widget data is not part of the backup. Widget stacks: **Not found** | [Backup docs](https://docs.lawnchair.app/core-features/backup-restore-and-reset), [Widget troubleshooting](https://docs.lawnchair.app/troubleshooting/widget-issues) |
| News or feed panel | Google Discover integration is **broken**: "Recent changes to the Google app have broken Google Discover integration in third-party launchers, which includes Lawnchair. Currently, downgrading the Google app is the only known workaround" | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| Weather clock | Own At a Glance adds flashlight status and tips; "last release… in which we add additional features to At a Glance", pointing to Smartspacer | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Smartspacer docs](https://docs.lawnchair.app/integrations/smartspacer) |
| Notification badges and dots | Work-profile and private-space badge overlays restored ("the badges that differentiate these icons are back again"). General dot settings for 16: **Not verified** | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0) |
| Themes and blur | Material 3 Expressive throughout; Google Sans Flex font; background blur (Android 12+) in drawer, folders, dragging, search overlay and context menus | [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0), [Blog](https://lawnchair.app/blog/lawnchair-16) |
| Hide and lock apps | Hiding apps is in the base. App locking is a **rejected feature**: a launcher-level lock "only blocks access through the launcher's app icons" and "would give users a false sense of security"; the docs point to Android Private Space | [Rejected features](https://docs.lawnchair.app/community/about/rejected-features) |
| Backup, restore and Nova import | Settings > Backup and restore > Create backup: home layout and folders, app drawer and search settings, most settings including gestures and theme; excludes widget data, work-profile apps, missing apps and icon packs | [Backup docs](https://docs.lawnchair.app/core-features/backup-restore-and-reset), [Release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0) |
| Privacy (what leaves the phone) | "We do not operate any server that collects, tracks, or stores personal data or usage metrics"; crash reports only when sent by the user; website analytics are public Simple Analytics | [Privacy policy](https://lawnchair.app/privacy_policy.html) |
| Price and paid tiers | Free and open source, Apache License 2.0; no paid tier found (donations on Open Collective); Play build is a different package and "features may be restricted to comply with Google Play's publishing rules" | [Docs](https://docs.lawnchair.app/), [Repo](https://github.com/LawnchairLauncher/lawnchair), [Privacy policy](https://lawnchair.app/privacy_policy.html) |
| Update system | GitHub releases, Nightly (own built-in updater, separate app), Play Store (delayed 1 to 2 weeks, automatic updates) | [Choose a version](https://docs.lawnchair.app/getting-started/choose-a-version) |

### 2.4 Pixel Launcher (17)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "Change Home screen grid… Wallpaper & style… Layout… Choose a grid size"; "Select an icon size" | [Grid help](https://support.google.com/pixelphone/answer/7289143), [Layout help](https://support.google.com/pixelphone/answer/2781850) |
| Icon packs and adaptive icons | "Choose icon shapes and colors"; icon styles Default, Minimal, "Create your own" AI-generated icons; themed icons. Third-party icon packs: **Not found** | [Grid help](https://support.google.com/pixelphone/answer/7289143), [Icon style help](https://support.google.com/pixelphone/answer/7430008) |
| Icon shapes and sizes | "Wallpaper & style > Icons > Shape"; third-party reports count five shapes. Number per Google: **Not found** | [Grid help](https://support.google.com/pixelphone/answer/7289143), [9to5Google](https://9to5google.com/2026/12/23/lawnchair-16-launcher-update) |
| Folders | Drag an app on top of another app to create a folder; icon styling "also works for folders". Folder cover mode, colours, sorting: **Not found** | [Apps, folders, widgets help](https://support.google.com/pixelphone/answer/14852556), [Grid help](https://support.google.com/pixelphone/answer/7289143) |
| App drawer styles | "swipe up… all your apps listed in alphabetical order". Drawer styles/sections: **Not found** | [Apps, folders, widgets help](https://support.google.com/pixelphone/answer/14852556) |
| App categories and automatic sorting | **Not found** in Google help pages | [Grid help](https://support.google.com/pixelphone/answer/7289143) |
| Search | Android app search from the search bar; app search results documented in Android help. Contacts/web/settings search inside Pixel Launcher: **Not found** in the Pixel help pages read | [Apps help](https://support.google.com/pixelphone/answer/14852556) |
| Gestures anywhere | Swipe up for apps, swipe up and hold for Recents; System > Gestures options. Launcher gestures anywhere: **Not found** | [Navigation help](https://support.google.com/pixelphone/answer/14852392), [System gestures](https://support.google.com/pixelphone/answer/7443425) |
| Dock and page indicators | No Google help page on dock or page indicator options read: **Not found** | [Grid help](https://support.google.com/pixelphone/answer/7289143) |
| Widgets and widget stacks | Widgets via touch-and-hold > Widgets; home-screen backup/restore. Widget stacks: **Not found** | [Apps, folders, widgets help](https://support.google.com/pixelphone/answer/14852556) |
| News or feed panel | Discover is historically the swipe-right feed; a first-party Pixel help page that documents Discover for the launcher was **not found** | [Pixel help](https://support.google.com/pixelphone/answer/6111294) |
| Weather clock | At a Glance: weather info and severe weather warnings, upcoming events and tasks, tickets, commute info; can be turned on or off per feature | [At a Glance help](https://support.google.com/pixelphone/answer/14884067) |
| Notification badges and dots | "turn notification dots on or off" in notification settings | [Notifications help](https://support.google.com/pixelphone/answer/6111294) |
| Themes and blur | Theme packs, colour palettes, AI icon styles. A user-facing blur toggle: **Not found** in Google help | [Grid help](https://support.google.com/pixelphone/answer/7289143), [Icon style help](https://support.google.com/pixelphone/answer/7430008) |
| Hide and lock apps | **Not found** in the Google help pages read | [Apps help](https://support.google.com/pixelphone/answer/14852556) |
| Backup, restore and Nova import | Home-screen layout backup and restore documented (device backup). Nova import: **Not found** | [Apps, folders, widgets help](https://support.google.com/pixelphone/answer/14852556) |
| Privacy (what leaves the phone) | No separate Pixel Launcher privacy policy found; Google's general Pixel and account terms apply. **Not verified** | [Pixel help](https://support.google.com/pixelphone/answer/6111557) |
| Price and paid tiers | Free, preinstalled; no paid tier found | [Pixel help](https://support.google.com/pixelphone/answer/6111557) |
| Update system | Ships with the phone and updates with Pixel system updates; no Play listing (the Play URL does not exist) | [APKMirror](https://www.apkmirror.com/apk/google-inc/pixel-launcher/pixel-launcher-17-release/) |

### 2.5 Niagara Launcher (1.16.x)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | Not a grid: "A Minimal, List-Based Interface Built for Clarity and Elegance"; one list-based home screen with favourites and a wave alphabet | [Site](https://niagaralauncher.com/), [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Icon packs and adaptive icons | Built-in Anycons icon family (Pro): "Each pack supports all apps"; Icon Assistant (auto-restore, quick-edit, auto-replace); Niagara Dots; third-party icon pack support | [Pro features](https://niagaralauncher.com/niagara-pro-features), [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Help 40](https://help.niagaralauncher.app/article/40-niagara-pro-features) |
| Icon shapes and sizes | Per-Anycon colour, shape and line thickness in one dialog (v1.16.34). A global icon shape or size setting: **Not found** | [Releases](https://github.com/NiagaraLauncher/Niagara-Issues/releases) |
| Folders | "Pop-Up Folders"; Pro adds pop-up widgets, app list pop-ups and app pop-ups. Styles, colours, sorting, cover mode: **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Pro features](https://niagaralauncher.com/niagara-pro-features) |
| App drawer styles | The app list is the drawer: scroll all apps with the wave alphabet. No separate grid drawer style found | [Site](https://niagaralauncher.com/), [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| App categories and automatic sorting | User-facing categories or sorting: **Not found**. Categorization exists inside Anycons ("machine-learning categorization algorithm") | [Pro features](https://niagaralauncher.com/niagara-pro-features) |
| Search | "Advanced Search – Find contacts, search the web, and calculate instantly" | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Gestures anywhere | "Customizable Gestures… double-tap to turn off the screen"; Pro double-tap on the alphabet to sleep. Inside other apps: **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Help 40](https://help.niagaralauncher.app/article/40-niagara-pro-features) |
| Dock and page indicators | **Not found** (the list design has no dock) | [Site](https://niagaralauncher.com/) |
| Widgets and widget stacks | One widget free; "Widget Stack · Space-saving arrangement of up to four widgets" (Pro); integrated calendar and weather widget (Pro) | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Site](https://niagaralauncher.com/), [Help 40](https://help.niagaralauncher.app/article/40-niagara-pro-features) |
| News or feed panel | **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Weather clock | Clock Style setting; integrated calendar and weather widget (Pro). A combined "weather clock": **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Help 40](https://help.niagaralauncher.app/article/40-niagara-pro-features) |
| Notification badges and dots | Numeric badges: **Not verified**. Official features are "Integrated Notifications" (read and reply on the home screen) and "Notification Summary" | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Themes and blur | Themes collection, Material You dynamic colour, light and dark, built-in wallpapers, custom fonts; "Niagara Next" dark mode (v1.16.42). Blur setting: **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Releases](https://github.com/NiagaraLauncher/Niagara-Issues/releases) |
| Hide and lock apps | "Hide Apps · Keep your app drawer clean by hiding apps you don't need". App lock: **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Backup, restore and Nova import | "Backup & Restore · Effortlessly transfer your home screen setup when switching phones"; Pro licence restore through a Niagara ID on up to three devices. Nova import: **Not found** | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Help 143](https://help.niagaralauncher.app/article/143-download-niagara-launcher) |
| Privacy (what leaves the phone) | Play data safety: may share location, app info and performance, device IDs; may collect personal info, app activity and two others. Accessibility service is optional, off by default, only for screen-off, "neither collects nor shares any data". Policy page: **Not verified** (not fetched) | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher) |
| Price and paid tiers | Niagara Free $0 (ad-free); Niagara Pro **$24.99/year or $69.99 lifetime** on the live site; price varies by country; earlier 2026 prices differed | [Site](https://niagaralauncher.com/), [Help 104](https://help.niagaralauncher.app/article/104-price-of-niagara-pro) |
| Update system | Google Play continuous updates; community APK builds are updated by the user (e.g. APKUpdater); "we don't publish beta versions on Google Play"; roughly weekly minor builds | [Help 143](https://help.niagaralauncher.app/article/143-download-niagara-launcher), [Help 104](https://help.niagaralauncher.app/article/104-price-of-niagara-pro), [Releases](https://github.com/NiagaraLauncher/Niagara-Issues/releases) |

### 2.6 Action Launcher (Pixel Edition 53.0)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | Conventional Pixel-style pages, dock, search bar and page indicator; "Full phone, phablet and tablet support"; v52.0 added a default layout for larger phones | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Icon packs and adaptive icons | "Use icon packs, adaptive icons, scale icons"; Quickedit icon suggestions; AdaptiveZoom; adaptive folders | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Icon shapes and sizes | "scale icons", "Smartsize Icons"; older notes: "Due to Android changes… the 'Icon style' setting is no longer available on Android 8.0 or later". Current global shape options: **Not verified** | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Folders | "Covers: Folders, reimagined! Tap to load an app, swipe to reveal the folder contents"; "Shutters: Swipe to reveal a widget"; "All Apps Folders"; adaptive folders | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| App drawer styles | Quickdrawer "A to Z list of all your apps"; Pixel-style All Apps by swiping up from the dock; option to hide labels in All Apps | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| App categories and automatic sorting | **Not found** (alphabetical Quickdrawer plus All Apps folders) | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore) |
| Search | "Action Search: Search the web and your device"; "Fully customizable search box"; Action Search finds settings and has history and a Search Target bar; search engine choice includes Google, Bing, DuckDuckGo, Brave and Action Web Search | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Gestures anywhere | "Customizable Gestures"; double tap empties for settings; swipe up for All Apps; cover and shutter swipes; accessibility API used optionally for screen off or notification panel, off by default | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore) |
| Dock and page indicators | Yes: dock with optional tint, switch to disable the dock (v38.0), page indicator colours matched to Pixel Launcher (v31.0) | [Release notes](https://actionlauncher.com/release-notes) |
| Widgets and widget stacks | "Widget Stacks: Swipe through multiple widgets, without clutter"; Shutters swipe to a widget; At a Glance widget; v50.5 displays a widget stack on the home screen for new installs | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| News or feed panel | "Google Discover integration!" through the optional Action Launcher Plugin APK (not on Play); v49.0 auto-reconnect; v50.7 removed suggested apps | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Weather clock | At a Glance widget shows date and next calendar appointment; animating clock widget (v25.0). Dedicated weather widget: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Notification badges and dots | "Notification Dots & Unread Count" | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore) |
| Themes and blur | Quicktheme: Material You-style colours from the wallpaper or picked by hand; dock tint toggle; bundled wallpapers. Blur setting: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes) |
| Hide and lock apps | "hide and rename apps"; hidden apps are reachable through settings; Dec 2026 user reviews report a November regression in Hidden Apps. App lock: **Not found** | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore) |
| Backup, restore and Nova import | Manual layout backup under "Settings -> Import & backup"; imports layouts from Nova, Apex, One UI, stock Android and others; FAQ: "make sure you perform a manual layout backup… first" | [FAQ](https://actionlauncher.com/faq), [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore) |
| Privacy (what leaves the phone) | Play data safety: may share personal info, app activity and two others; may collect app activity; data can't be deleted. Accessibility service optional and collects nothing. Business model includes Bing affiliate search revenue (FAQ). Privacy policy text: **Not verified** (not fetched) | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [FAQ](https://actionlauncher.com/faq) |
| Price and paid tiers | Free with ads and in-app purchases; Plus is a one-time purchase; after 12 months, custom search engines in Action Search need a Supporter Badge purchase in Bing-affiliate countries. Exact price: **Not verified** (third parties quote $4.99 to $7) | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [FAQ](https://actionlauncher.com/faq), [Android Authority](https://www.androidauthority.com/popular-android-launcher-ranking-3727681) |
| Update system | Google Play updates, beta group, separate Action Launcher Plugin APK for Discover. Recent releases are compatibility and maintenance builds (50.x, 51.0, 52.0, 53.0); v53.0 is on Play but not on the site's release-notes page | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [Release notes](https://actionlauncher.com/release-notes), [Beta](https://actionlauncher.com/beta) |

### 2.7 Kvaesitso (v1.42.2)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "A search-focused, free and open source launcher for Android"; "built from scratch, meaning it is not based on the AOSP launcher"; single page with clock widget and favourites, then a widget panel; no folders, tags instead | [Repo](https://github.com/MM2-0/Kvaesitso), [Hands-on](https://www.androidauthority.com/kvaesitso-launcher-hands-on-3709677), [Tags docs](https://kvaesitso.mm20.de/docs/user-guide/concepts/tags.html) |
| Icon packs and adaptive icons | "built-in support for the ADW launcher icon pack format" | [Icon pack docs](https://kvaesitso.mm20.de/docs/developer-guide/integrations/icon-packs) |
| Icon shapes and sizes | **Not found** | [Repo](https://github.com/MM2-0/Kvaesitso) |
| Folders | "There are no folders, but you can assign tags to your apps" | [Hands-on](https://www.androidauthority.com/kvaesitso-launcher-hands-on-3709677) |
| App drawer styles | Vertical app list; tags and favourites as the organizing model | [Hands-on](https://www.androidauthority.com/kvaesitso-launcher-hands-on-3709677), [Favorites docs](https://kvaesitso.mm20.de/docs/user-guide/concepts/favorites.html) |
| App categories and automatic sorting | **Not found** (tags are assigned by the user) | [Tags docs](https://kvaesitso.mm20.de/docs/user-guide/concepts/tags.html) |
| Search | Global search across apps, contacts, calendar, local files, cloud files, web services (Wikipedia, Nextcloud), plus calculator and unit converter | [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Gestures anywhere | **Not found** | [Repo](https://github.com/MM2-0/Kvaesitso) |
| Dock and page indicators | Widget panel and favourites on one page; v1.42.2 fixes "incorrect dock padding", so a dock exists. Page indicators: **Not found** | [Release v1.42.2](https://github.com/MM2-0/Kvaesitso/releases/tag/v1.42.2) |
| Widgets and widget stacks | Bundled widgets: weather, music, calendar, clock, notes, favourites; clock widget with "six different clock styles" and dynamic components; weather widget with compact mode. Widget stacks: **Not found** | [Clock docs](https://kvaesitso.mm20.de/docs/user-guide/widgets/clock.html), [Weather docs](https://kvaesitso.mm20.de/docs/user-guide/widgets/weather-widget.html), [Axo summary](https://www.axolauncher.com/blog/kvaesitso) |
| News or feed panel | **Not found** | [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Weather clock | Clock widget and separate weather widget; a combined weather clock: **Not found** | [Clock docs](https://kvaesitso.mm20.de/docs/user-guide/widgets/clock.html), [Weather docs](https://kvaesitso.mm20.de/docs/user-guide/widgets/weather-widget.html) |
| Notification badges and dots | **Not found** | [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Themes and blur | **Not found** in sources read | [Repo](https://github.com/MM2-0/Kvaesitso) |
| Hide and lock apps | **Not found** in sources read | [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Backup, restore and Nova import | Backup and restore docs: **Not verified** (not fetched). Nova import: **Not found** | [Repo](https://github.com/MM2-0/Kvaesitso) |
| Privacy (what leaves the phone) | "all data is stored locally on your device and is inaccessible to other apps or users"; location used "only if you enable automatic location"; F-Droid build removes features that depend on non-free external APIs; F-Droid warns the app uses a third-party service for currency exchange rates | [Privacy policy](https://kvaesitso.mm20.de/privacy-policy), [Repo](https://github.com/MM2-0/Kvaesitso), [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Price and paid tiers | Free, GPL-3.0; no paid tier found | [Repo](https://github.com/MM2-0/Kvaesitso), [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Update system | GitHub releases, F-Droid (behind GitHub: 1.42.1-fdroid while GitHub has 1.42.2), MM20 repo, IzzyOnDroid; not on Google Play | [Releases](https://github.com/MM2-0/Kvaesitso/releases), [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release), [Repo](https://github.com/MM2-0/Kvaesitso) |

### 2.8 Olauncher (v6.9.17)

| Feature | Finding | Source |
|---|---|---|
| Home grid and layout | "Minimalist homescreen: A clean homescreen experience with no icons, ads or any distraction"; "Resize text… show or hide the status bar, app text alignments" | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Icon packs and adaptive icons | **Not found** (no icons on the home screen; fourth-party review says no icon packs) | [ReClaim review](https://www.tryreclaim.io/blog/before-launcher-vs-olauncher) |
| Icon shapes and sizes | **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Folders | **Not found** | [ReClaim review](https://www.tryreclaim.io/blog/before-launcher-vs-olauncher) |
| App drawer styles | "Swipe up to see all the apps and quick search"; a text list | [F-Droid](https://f-droid.org/packages/app.olauncher) |
| App categories and automatic sorting | **Not found** | [F-Droid](https://f-droid.org/packages/app.olauncher) |
| Search | "quick search" in the app list; advanced search features: **Not found** | [F-Droid](https://f-droid.org/packages/app.olauncher) |
| Gestures anywhere | "Double tap to lock screen. Swipe left or right to open apps. Swipe down for notifications"; auto app launch | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Dock and page indicators | **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Widgets and widget stacks | Widgets are not supported: "The app itself states plainly that widgets are not supported"; the same team sells Pro Launcher with widgets, weather, fonts and folders | [ReClaim review](https://www.tryreclaim.io/blog/before-launcher-vs-olauncher) |
| News or feed panel | **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Weather clock | **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Notification badges and dots | **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Themes and blur | "Dark & light themes"; "Daily new wallpaper". Blur: **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher), [F-Droid](https://f-droid.org/packages/app.olauncher) |
| Hide and lock apps | "hide unused apps"; double tap to lock the screen. App lock: **Not found** | [Play](https://play.google.com/store/apps/details?id=app.olauncher) |
| Backup, restore and Nova import | **Not verified**: no mention in the listings and changelogs read | [Releases](https://github.com/tanujnotes/Olauncher/releases) |
| Privacy (what leaves the phone) | "No data collection. FOSS Android launcher"; daily wallpaper downloads come from the network | [Play](https://play.google.com/store/apps/details?id=app.olauncher), [F-Droid](https://f-droid.org/packages/app.olauncher) |
| Price and paid tiers | Free, GPL-3.0, "no ads… no in-app purchases"; a separate Pro Launcher app by the same team is paid | [F-Droid](https://f-droid.org/packages/app.olauncher), [ReClaim review](https://www.tryreclaim.io/blog/before-launcher-vs-olauncher) |
| Update system | GitHub releases and F-Droid (build 113, Sep 19, 2026) | [Releases](https://github.com/tanujnotes/Olauncher/releases), [F-Droid](https://f-droid.org/packages/app.olauncher) |

### 2.9 Trebuchet (LineageOS)

| Feature | Finding | Source |
|---|---|---|
| Current release | No standalone release version found; repo active on `lineage-22.2`, last commit Dec 1, 2026, ships inside LineageOS builds | [Repo](https://github.com/LineageOS/android_packages_apps_Trebuchet), [Commits](https://github.com/LineageOS/android_packages_apps_Trebuchet/commits) |
| Feature list, licence, privacy, price | **Not verified**: no standalone feature list, licence file or release notes read for this report; third-party ports exist (e.g. an unofficial GPL-3.0 port) | [Unofficial port](https://github.com/ShabdVasudeva/LineageOS-Trebuchet-Port) |

### 2.10 Fugueti (Lawnchair 16 fork)

| Feature | Finding | Source |
|---|---|---|
| Current release and licence | **Not verified** (release tag and licence not confirmed) | [Repo](https://github.com/fugueti/launcher) |
| Feature list | "an Android home app (launcher) based on Lawnchair 16, itself built on AOSP Launcher3. It keeps everything Lawnchair does and adds 13 configurable home screen gestures, the Google feed without third party bridges, and more reliable backups"; adds Nova backup import; package `app.fugueti.launcher` | [Repo](https://github.com/fugueti/launcher), [XDA](https://xdaforums.com/t/app-android-16-fugueti-lawnchair-based-launcher.4809803) |

### 2.11 Neo-Launcher (dormant) and LaunchTime

| Launcher | Finding | Source |
|---|---|---|
| Neo-Launcher | Last release 0.9.3 on Dec 18, 2023; features listed: rich themes, custom search engines, gestures, categories or folders in the app drawer, icon shapes and packs, backup and restore of preferences. AOSP-based, not a Lawnchair fork | [Repo](https://github.com/NeoApplications/Neo-Launcher), [Releases](https://github.com/NeoApplications/Neo-Launcher/releases) |
| LaunchTime | AOSP-style alternative launcher; side menu with app categories, widgets, text search, QuickBar, shortcuts, icon packs, unread counts, recent apps list, app hiding, colours, themes, backup and restore. Repo created 2017; current activity **not verified** | [Repo](https://github.com/quaap/LaunchTime) |

## 3. The biggest findings

1. **Nova 9 is a different product now.** It is owned by Instabridge, free with ads, has AI
   themes, AI widgets, "Nova Agents" and a paid "Nova Plus" layer next to Nova Prime. Blur is
   officially not supported. Nova's privacy policy now covers advertising identifiers, Google
   Analytics and ad networks. A person leaving Nova mainly loses: deep gesture and icon-swipe
   setup, Nova Now, subgrid placement, drawer folders and Prime notification badges.
2. **Smart Launcher 6.6 is the closest rival to Slingshot's 1.9.0 work.** Its App Page
   automatically sorts apps into categories, and 6.6 added a new dock (multiple rows, columns,
   widgets, pages), "Your Feed" reading mode with bookmarks, search shortcuts and file search,
   and Nova backup import. Its privacy policy says the app list leaves the phone only with
   explicit consent. Several conveniences need Pro.
3. **Lawnchair 16 Beta 1 shipped Dec 23, 2026.** It has 20+ icon shapes, folder cover mode,
   multi-page dock with widgets, per-icon swipe gestures in four directions and backup/restore.
   Google Discover in third-party launchers is broken. App locking is a rejected feature.
   Slingshot is a Lawnchair 16 fork, so it shares these strengths and limits.
4. **Widget stacks are no longer only Smart Launcher.** Niagara (up to four, Pro), Action
   Launcher and Smart Launcher have stacks. Nova does not (it has Cards).
5. **Pixel Launcher has the thinnest public feature list.** Google publishes no version number
   and little help text; most Pixel "features" in third-party lists are not in Google docs.
6. **Open source options are active but narrow.** Kvaesitso is search-first with tags and no
   folders; Olauncher is minimal and has no widgets; Trebuchet ships only inside LineageOS;
   Neo-Launcher is dormant; Fugueti is the only active Lawnchair 16 fork found.

## 4. Ranked build list for Slingshot

Ranked by what a person switching from Nova or Smart Launcher would miss first, after
Slingshot 1.9.0. Every item here fits free, local, no account unless it is marked "stay out".

### Already match (after 1.9.0, plus the two small 2.0.0 items)
- App categories, automatic local sorting, sort orders, sections/pages/flat drawer, flower grid.
- Icon packs, adaptive icons, icon shapes, themed icons, icon size.
- Folders with colour, sorting, cover mode, immersive folder skin.
- Home-screen gestures, two-finger pinch and rotate, per-icon swipe gestures, edge swipes.
- Multi-row and multi-page dock, page indicator style, dock margins.
- Widgets, Combo widget stack (clock, weather, headline, calendar, battery, now playing),
  news panel (RSS topics, sources, search), notification dots and counts.
- Hide apps, sleep gesture, backup/restore, Nova backup import with a log, settings search,
  weather clock card, search across apps/contacts/files/web/settings/calculator.
- **New in 2.0.0:** offline unit conversion in search (Nova Micro Results, Smart Search),
  saved stories with a Saved chip in the news panel (Smart Launcher 6.6 bookmarks), and
  backup/restore now includes Slingshot's own settings (categories, news sources and saved
  stories, Combo widget stacks).

### What 2.0.1 built (small patch after 2.0.0)

- **Drag an app to a category page tab or section header** (ranked item 1): drag mode on a
  long-press of a category header or tab, drop writes the Edit categories override.
- **Subgrid placement on the home screen** (ranked item 2): Home screen -> Widgets -> Subgrid
  placement, half-cell offsets stored in favorites (`subgridX`, `subgridY`, schema 34).
  Nova's exact snap rule is not published; Slingshot snaps in the second half of the cell,
  keeps whole-cell overlap checks and sets no offset at the grid edge.
- **Universal dock search bar**: the dock search bar opens Slingshot search with apps, contacts,
  files, Android settings shortcuts, calculator and units, Play Store suggestions and web
  suggestions; Dock search bar settings adds the source switches, Google/DuckDuckGo/Bing choice
  and the old direct-Google toggle. Only typed words go to the web or Play Store suggestion
  service; contacts and file permissions are asked only when the source is turned on.

### Ranked next (biggest switching pain first; items 1 and 2 are now done in 2.0.1)
1. **Drag an app to a category page or header** (done in 2.0.1) (Smart Launcher does this in its App page).
   Today Slingshot moves apps through Edit categories only. Plan: on a long-press drag in page
   or section mode, show the category targets from `AppCategoryStore`; on drop write an
   override and refresh the drawer. Needs a drag listener on the category page pager and
   section headers. Medium size, no new data.
2. **Subgrid placement on the home screen** (Nova: "snap icons and widgets in between grid
   cells") (done in 2.0.1: half-cell X/Y columns, schema 34, second-half snap rule). Plan: add half-cell offsets to the item database (two new columns, schema bump
   with migration) and allow them in `CellLayout` drop targets and resize handles. Large,
   touches the launcher database.
3. **Home screen icon groups (flower/honeycomb/arch containers)** (Smart Launcher Icon
   Groups). Plan: a new widget-like host view backed by an AppWidget entry that draws apps
   from a list; add or remove apps from the Edit sheet. Large, new container and editor.
4. **Widget stacks that hold other apps' widgets** (Smart Launcher, Action, Niagara).
   Slingshot's Combo stack only holds its own six cards. Plan: a host `AppWidgetHostView`
   pager with its own widget ids in the database and a drag target. Large, risk to widget
   restore and backup.
5. **Gestures inside other apps ("gesture anywhere")** (Smart Launcher, Nova edge swipes on
   home). Plan: an optional accessibility service that only listens for edge swipes and
   double taps on the edge, off by default, no data collected. Medium, privacy-sensitive;
   keep off by default and explain it.
6. **Reading mode and in-panel article view for the news panel** (Smart Launcher Your Feed).
   Plan: open the story link in an in-app WebView with a reader mode that strips scripts and
   keeps text and images; no extra service. Medium.
7. **Search shortcuts beside the search bar** (Smart Launcher 6.6: weather, date, battery,
   notification count). Plan: small Compose chips from local data sources next to the search
   field. Small to medium.
8. **Nova Now-like local card page** (Nova Now uses an online service). Plan: only a local
   page with shortcuts, saved stories and combo cards; no online feed. Medium.
9. **Subgrid-style free placement / more dock rows and columns** (Smart Launcher dock: rows,
   columns, widgets, pages). Plan: allow 3 dock rows and columns count; widgets in dock already
   exist in the base. Small to medium.
10. **Per-app lock with PIN** (Smart Launcher). Lawnchair rejected a launcher lock because it
    is not a security boundary. Keep out, and say why.

### Do not build, and why
- **AI themes, AI widgets, Nova Agents** (Nova 9): need an online AI service and account.
- **Online smart category sorting** (Smart Launcher server sorting): would send the app list
  to a server; Slingshot's local rules stay.
- **Nova Prime / Smart Launcher Pro tiers**: no paid tier in Slingshot.
- **Blur of hidden apps and Liquid Glass theme** (Smart Launcher Pro): separate renderer;
  the base blur and Material 3 Expressive look stay.
- **Google Discover integration**: broken in third-party launchers since late 2026, and the
  news panel already covers the need locally.
- **Action Launcher's Shutters and Quickedit**: bind to specific apps (inbox, social) and
  icon packs; low switching demand.
- **Kvaesitso-style tag-only model, Olauncher minimal mode**: different products, not a gap.

## 5. What 2.0.0 built from this research

1. **Offline unit conversion in search**: `UnitConverter` handles length, mass, volume, time,
   speed, data (binary multiples) and temperature in queries like "5 km to miles", "10 kg in
   lb", "100 f to c" or "1 gb = mb". It runs inside the existing search answer row, gated by
   the same calculator setting, and sends nothing.
2. **Saved stories in the news panel**: a bookmark button on each story and a Saved chip at
   the start of the chip row. Saved stories are kept on the phone in the news settings file,
   newest first, up to 300, and "Clear cache" does not remove them.
3. **Backup and restore includes Slingshot's own data**: the app categories and sort choice,
   the news panel settings (sources, saved stories) and the Combo widget stacks are added to
   the backup files and restored with the layout. Older backups without these files leave the
   current ones in place.

Unit tests added: 11 for unit conversion and 7 for saved stories.
