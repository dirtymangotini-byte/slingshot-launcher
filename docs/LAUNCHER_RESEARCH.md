# Android launcher research — December 2026

All sources on this page were read on **2026-12-25**. Every claim has a link to the source
that says it. Where a source does not say something, the cell says **Not found** (looked, no
mention in the sources read) or **Not verified** (a source hints at it, but no primary source
confirmed it). Nothing on this page comes from memory.

Launchers covered: Nova Launcher, Smart Launcher, Lawnchair 16, Pixel Launcher, Niagara Launcher,
Action Launcher, Octopi, Microsoft Launcher, Total Launcher, and the open source launchers worth
knowing: Kvaesitso, Olauncher, KISS Launcher, Trebuchet (LineageOS), Fugueti, Neo-Launcher and
LaunchTime.

## Slingshot 2.0.15 check — part 2 (2026-12-26, shipped)

- **Smoke test**: emulator CI now walks all Slingshot settings screens, settings search, news panel, folder, icon group dialog and icon group app picker, with a 320-app synthetic drawer fixture and empty-screen/crash failure. Checklist: [CI_LAUNCH_TEST.md](CI_LAUNCH_TEST.md). Limit: API 35 emulator, not a phone.
- **Fast return-home**: resume timing log, debug row, lazy drawer pre-inflation, deferred resume work and Performance mode. No before/after phone numbers were measured.
- **Backup preview**: restore shows contents and what will be replaced; missing Slingshot settings files were added to backups. Learned usage data, saved article text, crash flag, widget host data and live wallpaper source stay out.
- **Simple mode, Switching from Nova, Your data, OEM gesture help**: built with plain wording and the honest limits recorded in [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).
- **Release state**: 2.0.15 (versionCode 29), tag `v2.0.15`, APK in the GitHub release and `android-latest`; database schema remains 39.

## Slingshot 2.0.15 check — part 1 (2026-12-26, shipped in 2.0.15)

This is a build check, not a new rival survey. No rival claim is added here; the December 2026
research above still stands.

- **Free placement**: built as an optional home screen mode, off by default, with page-relative
  positions and sizes, edge/centre/equal-gap guides, per-icon resize and schema 39. It is a
  Slingshot feature, not a new claim about a rival. See [FREE_PLACEMENT.md](FREE_PLACEMENT.md).
- **Search actions**: drawer search now also accepts `message <contact>`, `play <query>` and
  `call <contact>`, with a plain provider switch list and no new permissions. Limits and
  disabled reasons are listed in [NOVA_GAP_LIST.md](NOVA_GAP_LIST.md).
- **Security and data-safety fixes**: the three high findings and M1-M3, M6 from
  [CODE_REVIEW.md](CODE_REVIEW.md) are fixed in part 1; every other finding is marked still open
  or partly fixed in that file.
- **Release state**: part 1 shipped as part of 2.0.15 (versionCode 29); see the part 2 note above.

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

## Rivals as of 2026-12-25

This section holds the rival check made on 2026-12-25 that drives the revised ranked list in
section 4. The feature tables in section 2 keep the earlier read from the same day. Where a
date or number differs from the brief or from section 1, the difference is marked. No claim is
added without a source link beside it.

### Nova Launcher (com.teslacoilsw.launcher)

- **Owner:** Instabridge Sweden AB. Nova's post "Nova is here to stay" is dated 2026-01-20 and
  says Instabridge has acquired Nova Launcher; Prime stays ad-free and existing Prime purchases
  are honoured ([post](https://novalauncher.com/nova-is-here-to-stay)). Third-party coverage
  dates the ads to January 2026
  ([Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)).
- **Version and rating:** AppDashboard, checked 2026-12-25, records Google Play at **9.0.8**
  (90800) updated **Dec 18, 2026**, after **9.0.7** on **Dec 11, 2026**
  ([AppDashboard](https://appdashboard.app/app/com.teslacoilsw.launcher)); APKMirror uploads
  9.0.8 on Dec 19 and 9.0.7 on Dec 11
  ([APKMirror](https://www.apkmirror.com/apk/instabridge-sweden-ab/nova-launcher/)). A
  "9.0.7 on 17 Dec" date was **not confirmed**: the sources read put 9.0.7 on Dec 11 and 9.0.8
  on Dec 17-19. AppDashboard gives **3.32** from 1.4M ratings; the Play search card showed
  **3.7** with 1.39M reviews. "About 3.4" is a third-party range, not one Play figure.
- **Price:** The free version includes ads; Prime is a yearly subscription or a lifetime
  purchase and is ad-free; existing Prime licences stay ad-free
  ([FAQ](https://novalauncher.com/faq/), [post](https://novalauncher.com/nova-is-here-to-stay)).
  The **$4.99/year US** figure comes from secondary sources, not Nova's own pages read: Axo
  reports it as the February 2026 US price and puts Lifetime Prime at $29.99
  ([Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)); SoftForja also reports
  $4.99/year ([SoftForja](https://www.softforja.com/blog/best-launcher-apps-for-android)).
  Exact current Play prices were **not verified** on Nova's own pages in this pass.
- **New this month:** AppDashboard's 9.0.8 Play notes say "New, rolling out gradually: Themes,
  AI widgets and Nova Agents"
  ([AppDashboard](https://appdashboard.app/app/com.teslacoilsw.launcher)). **Nova AI Themes:**
  the Play event says a prompt makes a theme with matching wallpaper, colours and icons
  ([Play event](https://play.google.com/store/apps/eventdetails/4829340180510284160)).
  **Nova Agents:** Nova's site says it is an AI assistant that builds themes, folder groups and
  gestures, usable on the web, in Nova Desktop and in the app
  ([novalauncher.com](https://novalauncher.com/)). Details on novaagents.com, price and limits
  were **not verified** in this pass.
- **Core strengths unchanged:** subgrid icon and widget placement, icon reshaping, search with
  quick answers (sums, unit conversions, package tracking), drawer groups and gestures
  ([Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher),
  [site](https://novalauncher.com/)); 9.0.8 also says "Search finds shortcuts inside your apps"
  ([AppDashboard](https://appdashboard.app/app/com.teslacoilsw.launcher)). **Scheduled light
  and dark theme:** Nova's Night Mode offers light, dark and automatic, with Follow System,
  Auto, Custom schedule and Always
  ([AndroidAyuda guide](https://en.androidayuda.com/applications/Tutorials/download-nova-launcher-7-android),
  [PCMobiTech](https://www.pcmobitech.com/enable-disable-use-nova-launcher-night-mode)).
  Nova's current FAQ does not mention the schedule, and 9.0.8 was not tested in this pass.

### Smart Launcher 6.6

- **Builds:** build **031** on Google Play Dec 19, 2026
  ([AppDashboard](https://appdashboard.app/app/ginlemon.flowerfree)); Aptoide lists build 031
  on Dec 15 ([Aptoide](https://smart-launcher.en.aptoide.com/app)). Build **032** on Google
  Play Dec 16; build **033** on Aptoide Dec 22
  ([Aptoide](https://smart-launcher.en.aptoide.com/app)) and in the official Telegram channel
  ([Telegram](https://t.me/s/smartlauncher)). Build **034** is in beta: the official
  r/smartlauncher post is titled "[BETA] Smart Launcher 6.6 build 034"
  ([Reddit](https://www.reddit.com/r/smartlauncher/comments/1ys1vwu/beta_smart_launcher_66_build_034_direct_link_and/))
  and Telegram says "recommend this one to the brave"
  ([Telegram](https://t.me/s/smartlauncher/352)); AppDashboard's Play history also records 6.6
  build 034 on Dec 22, so a stable Play rollout is **unconfirmed**.
- **Recent additions:**
  - Liquid Glass theme and separate foldable and landscape layouts
    ([changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6)).
  - New wallpaper-coloured edge light for Liquid Glass, an alphabetical index on the App page
    scroll bar when sorted by name, dragging widgets in and out of Widget Stacks, redesigned
    Share your home screen, and a live preview of category transitions
    ([Telegram build 031](https://t.me/s/smartlauncher/346),
    [AppDashboard notes](https://appdashboard.app/app/ginlemon.flowerfree)).
  - Widget Stacks can hold icon groups; the widget picker has two tabs, Smart and Apps
    ([Telegram build 032](https://t.me/smartlauncher/348)).
  - Live preview of home animations, and shortcuts plus small widgets (weather, date, battery,
    notification count) in Smart Search
    ([Telegram build 027](https://t.me/smartlauncher/333)).
  - Build 033 is a stability release before the holidays
    ([Telegram](https://t.me/smartlauncher/350)); build 034 adds file search for documents,
    archives and other files
    ([Reddit](https://www.reddit.com/r/smartlauncher/comments/1ys1vwu/beta_smart_launcher_66_build_034_direct_link_and/)).
- **Core unchanged:** automatic app categories, adaptive icons (5 free / 30 with Pro), Smart
  Search, Nova backup import, and Pro limits
  ([changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6),
  [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions));
  section 2.2 has the full table.

### Lawnchair 16 Beta 1 (v16.0.0-beta1.0, Dec 23, 2026)

- **Release:** GitHub tag `v16.0.0-beta1.0` published Dec 23, 2026, based on Android 16
  Launcher3 ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0)).
- **In the release:** Material 3 Expressive, Google Sans Flex as the default font, adaptive
  layouts for phone, tablet and foldable, background blur (Android 12+), a dock with grid and
  colour options, multiple dock pages and an extra dock row, settings previews, experimental
  QuickSwitch on Android 15-16, folder cover mode and per-icon swipe gestures in four
  directions ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0),
  [blog](https://lawnchair.app/blog/lawnchair-16)).
- **Icon shapes:** the release notes say "10+ icon shapes"; the Lawnchair blog says "20+ icon
  shapes" ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0),
  [blog](https://lawnchair.app/blog/lawnchair-16)).
- **Nova backup import:** Lawnchair's docs say a `.novabackup` import works on Lawnchair 15
  Beta 3 and later and restores the home grid, icon positions, widget placement, folders and
  icon pack; it does not restore subgrid positions, app drawer layout/settings or Nova
  gestures ([docs](https://docs.lawnchair.app/core-features/backup-restore-and-reset)). The 16
  Beta 1 release notes do not mention it.
- **Google Discover:** broken in third-party launchers by recent Google app changes; the
  release names downgrading the Google app as the only known workaround
  ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0)).

### Other rivals checked on 2026-12-25

| Launcher | Findings | Source |
|---|---|---|
| Octopi | Free with a one-time Pro option and no ads; individual icon resize, free icon placement, auto-scrolling widget stacks, and a separate layout per screen/orientation for foldables; no Nova backup import found; its Play listing declares no data collected or shared | [Axo comparison, Oct 29, 2026](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair), [Play](https://play.google.com/store/apps/details?id=com.otp.octopilauncher) |
| Niagara | One-hand list and wave alphabet; Integrated Notifications; Notification Summary chooses which apps wait for a batch (filtering); ad-free free version; Pro by subscription or lifetime (prices in section 2.5) | [Play](https://play.google.com/store/apps/details?id=bitpit.launcher), [Notification Summary](https://help.niagaralauncher.app/article/122-notification-summary), [site](https://niagaralauncher.com/), [Pro price help](https://help.niagaralauncher.app/article/104-price-of-niagara-pro) |
| Action Launcher | Still updated; Play has 53.0 updated Oct 11, 2026; recent releases are compatibility and maintenance builds and the site's release notes stop at 52.0; has Widget Stacks, Covers/Shutters, Quickdrawer and Action Search | [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore), [release notes](https://actionlauncher.com/release-notes) |
| Microsoft Launcher | Microsoft Corporation; free, no ads; AppDashboard checked Dec 22, 2026: version 6.261102.0.1181450, updated Dec 22, 4.69 from 1.7M ratings, 70.6M+ downloads; rebuilt codebase; dark theme, personalized feed, icon packs, adaptive icons, Bing wallpaper; can import the current home layout during setup. Play declares 9 collected data types, none shared (AppDashboard). Not open source | [Play](https://play.google.com/store/apps/details?id=com.microsoft.launcher), [support](https://support.microsoft.com/en-us/office/using-microsoft-launcher-on-android), [AppDashboard](https://appdashboard.app/app/com.microsoft.launcher) |
| KISS Launcher | Open source (GPLv3+), about 250 KB, "never connects to the Internet", updated Nov 30, 2026; search-first home screen: type letters for apps, contacts and settings, and frequently used results rise. Free with no ads | [Play](https://play.google.com/store/apps/details?id=fr.neamar.kiss), [GitHub](https://github.com/Neamar/KISS), [Axo review](https://www.axolauncher.com/blog/kiss-launcher) |
| Kvaesitso | Active; v1.42.2 on GitHub Dec 20, 2026 (F-Droid 1.42.1); search-first with tags instead of folders; GPL-3.0; section 2.7 has the feature table | [Release](https://github.com/MM2-0/Kvaesitso/releases/tag/v1.42.2), [F-Droid](https://f-droid.org/packages/de.mm20.launcher2.release) |
| Total Launcher | Active; Play updated Dec 16, 2026; developer history v4.2.6 (Dec 14, 2026); v4.2.0 added a "Wallpaper effect" shape fill with blur, glass thickness and liquid glass, App group pager and Contacts pager widgets, and a Smart suggestions tag. Paid key/prices **not verified** in this pass | [Play](https://play.google.com/store/apps/details?id=com.ss.launcher2), [update history](https://total-launcher.blogspot.com/p/update-history.html) |

### More Smart Launcher features checked on 2026-12-25

Each item below names the rival that has it, the Slingshot state from the 2.0.7 tree (code read,
not tested on a device), and a rough size. The small table at the end of this section lists only
the missing parts.

- **Built-in widgets of its own.** Smart Launcher ships responsive widgets for weather, calendar,
  battery, music, notes and photos, and they fit the space they are given
  ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree),
  [6.1 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.1)). Rival: Smart
  Launcher. Slingshot has its own **Combo** widget since **1.8.0** (`SlingshotComboWidgetProvider`,
  `ComboCard`): clock, local weather, news headline, next calendar event, battery and now
  playing. It has no notes or photo card and no separate widget for each type
  (`lawnchair/src/app/lawnchair/slingshot/combo/`, [CHANGELOG](../CHANGELOG.md)). Missing: notes,
  photos and standalone responsive widgets. Size: **medium**.
- **Popup widgets.** A long-press on a home screen icon can show a chosen widget in a popup window
  instead of placing it on the home screen ([Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary),
  [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions)).
  Rivals: Smart Launcher (Pro), Niagara (pop-up widgets, Pro:
  [Play](https://play.google.com/store/apps/details?id=bitpit.launcher)). Slingshot **built
  popup widgets in 2.0.14**: long-press a home screen app icon and choose **Popup widget**.
  The popup uses the real widget size and the launcher's own widget host. Limits are in the
  2.0.14 section below. Size: **done in 2.0.14**.
- **Search for contacts, common actions, shortcuts and custom providers.** Smart Search finds
  apps and contacts, runs calculations and starts common actions from the search bar
  ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)); 6.6 lets you add
  your own web sites and services as search providers
  ([2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66)); build 027 adds app
  shortcuts beside the search text ([Telegram](https://t.me/smartlauncher/333)); Nova 9.0.8 says
  search finds shortcuts inside apps ([AppDashboard](https://appdashboard.app/app/com.teslacoilsw.launcher)).
  Rivals: Smart Launcher, Nova. Slingshot search already finds contacts, files, Android settings
  shortcuts, calculator and unit answers, Play Store suggestions and web suggestions (2.0.0 and
  2.0.1, [README](../README.md); `lawnchair/src/app/lawnchair/slingshot/search/`). It has only
  three fixed web engines, Google, DuckDuckGo and Bing (`SlingshotWebEngine`). Missing: app
  shortcuts and more common actions, and user-defined search providers. Size: **medium**.
- **Two-finger gestures and gestures for screen off or notifications.** Smart Launcher 6.6 has
  two-finger pinch and rotate gestures, and gestures can turn off the screen or open
  notifications ([6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
  [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)). Rival: Smart
  Launcher. Slingshot already has these in **2.0.6** (from the Lawnchair base): pinch in, pinch
  out, rotate, two-finger swipe up and down and per-icon swipes (`GesturePreferences.kt`,
  `PreferenceManager2.kt`); double tap defaults to Sleep and swipe down opens notifications
  (`GestureHandlerConfig.Sleep`, `.OpenNotifications`). Nothing missing.
- **Custom fonts (Google Fonts), blur, AMOLED black and Liquid Glass.** Smart Launcher has custom
  fonts including Google Fonts, blur effects, an AMOLED Black mode and the 6.6 Liquid Glass
  style ([Introduction](https://docs.smartlauncher.net/faq/start-here/introduction),
  [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions),
  [6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)). Rival: Smart
  Launcher (Total Launcher 4.2.0 also adds a liquid glass fill:
  [update history](https://total-launcher.blogspot.com/p/update-history.html)). Slingshot has
  Google Fonts and custom font files in **2.0.6**, behind Experimental features → Enable font
  selection (`FontSelectionPreference.kt`, `GoogleFontsListing.kt`, `FontCache.kt`). Blur exists
  in the Lawnchair base on Android 12+ (`BlurUtils` in search and bottom sheets) and as an
  experimental wallpaper blur. `ThemePreference.kt` has only Light, Dark and System; there is no
  AMOLED black mode and no Liquid Glass style in the code. Missing: AMOLED black (**small**) and
  Liquid Glass (**large**); blur is partial.
- **Free-form placement of icons and widgets.** Smart Launcher's Fluid Grid lets you put any item
  anywhere and line up widgets of different sizes ([Site](https://www.smartlauncher.net/features),
  [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions));
  Nova has subgrid placement ([Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher))
  and Octopi resizes and places icons freely
  ([Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)). Rivals: Smart Launcher,
  Nova, Octopi. Slingshot has half-cell subgrid placement for icons and widgets since **2.0.1**,
  plus widget overlap and resize from the base ([README](../README.md)). It has no free
  placement, no alignment guide and no per-icon resize. Size: **medium**.
- **Infinite scroll, first page and centre page.** Smart Launcher 6.6 loops home pages and lets
  you choose which page opens first, including the app drawer or search as the centre page
  ([6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
  [2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66)). Rival: Smart Launcher.
  Slingshot already has infinite scrolling in Home screen settings (`pref_infiniteScrolling`, off
  by default) and a default page through long-press on the home screen → Set default page
  (`LauncherOptionsPopup.kt`, `Workspace.setDefaultPage`) and the edit-mode page strip. It has no
  drawer or search centre page. Missing: centre page. Size: **medium**.
- **Swipe up on a folder.** A tap launches the first app in the folder, while a swipe up opens
  the folder ([6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
  [2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66)). Rival: Smart Launcher.
  Slingshot folders open on tap and have cover mode, but no folder swipe action was found in the
  folder code (`FolderCoverModeGestureListener.kt` only handles cover-mode drag). Size:
  **small**.
- **Home screen stickers.** Copy an image or text from another app and paste it on the home
  screen as a sticker ([Sticky update](http://www.smartlauncher.net/blog/the-sticky-update)).
  Rival: Smart Launcher. Slingshot has no sticker code or setting. Size: **medium**.
- **News reading mode, topic browsing, provider filtering and bookmarks.** Smart Launcher 6.6
  adds a reading mode, topic browsing, provider filtering and bookmarks to Your Feed
  ([6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)). Rival: Smart
  Launcher. Slingshot's news panel already has topic and source chips, keyword search, per-source
  on/off, add-a-feed and bookmarks with a Saved chip since **2.0.0** (`NewsPanel.kt`,
  `SavedStories.kt`, [README](../README.md)). Since **2.0.12** a story opens inside the panel in
  a WebView with JavaScript and third-party cookies off; a **Reader mode** toggle strips
  navigation, sidebars and scripts and shows the headline, byline, date, body text and images
  in one column with Small, Normal and Large text. Saved stories keep their last good reader
  extract on the phone so they open offline. **Limits:** Slingshot does not run JavaScript, so
  a script-only page gets no blank screen and offers **Open in browser** instead; reader
  extraction can fail on pages that do not put the article in paragraphs or an `<article>`
  element, and then it says "Reader mode is not available for this page" and keeps the normal
  view. Smart Launcher's reading mode is closed source, so its exact extraction rules are not
  known. Size: **done in 2.0.12**.
- **Hide status bar, ultra immersive mode and a layout per screen rotation.** Smart Launcher can
  hide the system bars and has separate layouts for foldable screens and landscape
  ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree),
  [Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary),
  [6.6 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)). Rivals: Smart
  Launcher, Octopi (separate layout per screen and orientation:
  [Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)). Slingshot has a Hide
  status bar switch in Home screen settings (`showStatusBar`, [HomeScreenPreferences.kt](../lawnchair/src/app/lawnchair/ui/preferences/destinations/HomeScreenPreferences.kt)),
  and the shared base has a fixed-landscape grid and foldable display profiles. It has no option
  to hide the navigation bar and no separate user layout for each rotation. Missing: ultra
  immersive mode (**small**) and per-rotation layout (**medium**).
- **Notification badges in the app list and a view of active notifications.** Smart Launcher Pro
  shows notification badges in the app page, and Smart Launcher can show which apps have active
  notifications without an extra plugin ([Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions),
  [Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)); Niagara has
  Integrated Notifications ([Play](https://play.google.com/store/apps/details?id=bitpit.launcher)).
  Rivals: Smart Launcher, Niagara. Slingshot has notification dots and counts on icons, including
  the app list (`BubbleTextView` is used by both home and drawer adapters; Slingshot settings →
  Notification badges). The only use of `activeNotifications` in the launcher code is in the bug
  reporter, so there is no view of apps with active notifications. Missing: active-notifications
  view. Size: **small**.
- **Share your home screen as a picture.** Smart Launcher exports the home screen as an image,
  and build 031 redesigned it with formats, a wallpaper background and setup info
  ([Telegram build 031](https://t.me/s/smartlauncher/346),
  [how-to](https://www.smartlauncher.net/blog/how-to-create-the-perfect-setup-with-smart-launcher)).
  Rival: Smart Launcher. Slingshot has no share-home-screen action; `screenshot.png` exists only
  as a backup preview (`LawnchairBackup.kt`). Size: **medium**.
- **Smart screen off by double tap.** Smart Launcher lets a gesture turn off the screen, and its
  Smart Display Off turns the screen off after the phone lies face down for 3 seconds
  ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree),
  [Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary)). Rival:
  Smart Launcher. Slingshot already turns the screen off on double tap by default
  (`doubleTapGestureHandler` defaults to `Sleep`, with root, accessibility and device-admin
  methods in `SleepGestureHandler.kt`). The lay-down automatic off is missing. Size: **small**.

### Slingshot 2.0.14 check (2026-12-26)

Three widget and stack items from the list below were built in 2.0.14. Code was read and unit
tested; nothing here was tested on a physical phone.

- **Popup widgets (built).** Long-press an app icon on the home screen or dock and choose
  **Popup widget**. If the app has no widget the same row stays in the menu, disabled, and says
  **No widget for this app**. A live widget is bound with the launcher's existing
  `LauncherWidgetHolder` and `AppWidgetHostView`, shown at the widget's real size, and the host
  view and widget id are released when the popup closes. A widget that is already on a page
  is not touched. Limits: home screen and dock only, not the app drawer; when an app has more
  than one widget, the first one in the widget picker is shown; a widget that needs a setup
  screen is refused with a plain message and must be added from the widget picker; providers
  that refuse to draw in a popup window or throw while binding show the launcher's normal
  cannot-show message instead of a blank popup. The widget host is the launcher's host, so a
  badly written provider can still crash its own view; the launcher releases the view and id
  on every close path it controls.
- **Drag a widget into or out of a widget stack (built).** Long-press a widget on a page and
  drag it onto a stack: the existing cell drop outline is shown over the stack, and on drop the
  widget id moves into a new stack page. A stack page can be taken out from the stack editor
  with **Drag out current page**, then long-press the stack and drag the page to an empty home
  cell; it becomes a normal widget again. A drop on an occupied cell, or a cancelled drag,
  leaves the stack unchanged. Limits: a one-page stack cannot lose its last page; a page that
  still needs setup cannot be dragged out until it is set up; only widget pages can be dragged
  out, not icon group pages. Existing drag of stacks, icon groups and icons is unchanged.
- **Drag an icon group into a widget stack (built).** In edit mode, drag an icon group onto a
  stack: it is added as a group page and reuses its `icon_groups` row, like the existing icon
  group pages. A normal long press on a group still opens the group editor. Limits: the drop
  is offered on the home screen, not in folders or the dock.

### Where Slingshot can win

- **Open source, free, no ads.** Slingshot is Apache 2.0, free, with no ads, no paid tier and
  no account ([README](../README.md), [LICENSE](../LICENSE.txt)). Nova's free version has ads
  and Prime is a yearly or lifetime purchase ([Nova FAQ](https://novalauncher.com/faq/));
  Smart Launcher has Pro limits and subscription/lifetime Pro
  ([Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions));
  Octopi, Niagara and Total Launcher have paid Pro options. KISS, Lawnchair and Kvaesitso are
  also free and open source, so this is not unique; Slingshot's edge is combining it with
  Nova-style depth and Nova backup import.
- **Backup import from Nova and Smart Launcher.** Slingshot already imports Nova `.novabackup`
  with a per-file report, including gestures, subgrid, drawer tabs/folders, night mode and
  category overrides ([README](../README.md)). Lawnchair's Nova import is narrower: no subgrid,
  drawer layout or Nova gestures
  ([Lawnchair docs](https://docs.lawnchair.app/core-features/backup-restore-and-reset)). Smart
  Launcher also imports Nova backups
  ([changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6)), so Nova import
  alone is no longer a differentiator. No Smart Launcher backup import exists in Slingshot: a
  search for `smartlauncher`, `.slbackup` and `ginlemon` found no importer. Smart Launcher's own
  backup file format is **not documented** in the sources read, so feasibility is
  **unconfirmed**. Adding it would be a clear win.
- **On-device prediction.** The shared Lawnchair base has local app prediction
  (`LawnchairAppPredictor.kt`, `LawnchairPredictionEngine.kt`, `UsageStatsRanker.kt`) that
  learns from launch events on the phone; the default prediction mode is `lawnchair`
  (`config.xml`). The optional system mode needs Usage Access through ADB
  (`PredictionMode.kt`). No server is used in these files. This was read in code, **not tested
  on a device**, and README does not call it out. It is a trust advantage over Nova's online
  AI Themes/Agents and Smart Launcher's optional server-side category sorting (only package
  names, with consent: [Smart Launcher privacy](https://www.smartlauncher.net/privacy)).
- **No data collection.** README: "No account. No cloud. No analytics. All data stays on the
  phone, with export." ([README](../README.md)). No analytics or ads SDK was found in the
  Gradle files checked; the news panel is off by default, web/Play suggestions only get typed
  words, and the updater reads GitHub ([README](../README.md)). This is not unique (KISS,
  Lawnchair and Octopi also declare no data collection), but it is rare among launchers that
  try to match Nova's depth. Nova collects crash reports and analytics
  ([Nova FAQ](https://novalauncher.com/faq/)); Smart Launcher collects its own usage analytics
  ([privacy](https://www.smartlauncher.net/privacy)); Microsoft Launcher collects 9 data types
  per Play's declaration ([AppDashboard](https://appdashboard.app/app/com.microsoft.launcher)).
- **Where Slingshot is behind.** Widget stacks that hold app widgets are done in 2.0.6, and
  home-screen icon groups plus Widget Stacks that hold them are done in 2.0.7. Slingshot
  is still behind on the flower/honeycomb/arch container looks of icon groups, free-form
  placement with alignment, built-in notes/photo widgets and standalone responsive widgets,
  app shortcuts and custom search providers, stickers, share home screen, an
  active-notifications view, Liquid Glass and the flower/honeycomb/arch group looks. Popup
  widgets, widget and icon group drag into stacks and reading mode are built (2.0.14 and
  2.0.12). It also lacks an alphabetical index on
  the drawer scroll bar (AOSP letter-list code exists but `letter_fast_scroller` is off:
  `FeatureFlagsImpl.letterFastScroller()` returns `false`, with no override found), a scheduled
  light/dark theme (`ThemePreference.kt` has only Light, Dark and System), tablet/foldable/
  rotation layouts (the shared base has folded/unfolded dock counts in `DockPreferences.kt` and
  foldable display handling in `LawnchairWindowManagerProxy.kt`, but README does not claim them
  and they were not tested), folder swipe up, ultra immersive mode, AMOLED black, gestures
  inside other apps and Smart Search shortcut chips. Nova still has deeper search (shortcuts
  inside apps, package tracking) plus AI themes/widgets/Agents, which Slingshot leaves out on
  purpose.

### Reset layout and settings shortcut check (2.0.9, checked 2026-12-25)

A short check for the two 2.0.9 additions. "Reset layout" means a user-facing way to clear the
home screen layout without wiping installed apps and backups. "Settings shortcut" means a home
screen item that opens the launcher's own settings.

| Launcher | Reset layout to default | Settings shortcut on the home screen | Source |
|---|---|---|---|
| Lawnchair 16 Beta 1 | **Yes, full reset only.** Official docs: Home settings → More → App info → Storage and cache → Clear storage resets Lawnchair to its default state and loses all custom settings, including the home screen layout. No in-app selective layout reset is documented. | **Not found** in the docs page read. | [Lawnchair docs, backup-restore-and-reset](https://docs.lawnchair.app/core-features/backup-restore-and-reset), [raw page](https://raw.githubusercontent.com/LawnchairLauncher/docs/main/help/core-features/backup-restore-and-reset.md) |
| Nova Launcher | **Yes, reported.** Older third-party guides describe Backup & import settings → **Reset to defaults**, with a confirmation, resetting Nova to a fresh install (Gadget Hacks, 2017; Digital Trends, 2021). Nova's current FAQ and site pages read today do not list that path; current-version behaviour was not tested. | **Not found** as a home shortcut in the sources read. Guides say Nova Settings can be opened by long-pressing the home screen or from a separate Nova Settings app icon. | [Gadget Hacks](https://android.gadgethacks.com/how-to/nova-launcher-101-back-up-restore-your-home-screen-settings-0179912), [Digital Trends](https://www.digitaltrends.com/phones/how-to-use-nova-launcher), [Android Authority](https://www.androidauthority.com/nova-launcher-885296) |
| Smart Launcher 6.6 | **Not found** in the official docs pages read today; backup and restore is documented, not a layout reset. | **Not found** in the sources read. | [Move to a new phone](https://docs.smartlauncher.net/products/faq/start-here/move-smart-launcher-to-a-new-phone), [changelog 6.6](https://docs.smartlauncher.net/products/faq/changelog/6.6) |
| Smart Launcher, Octopi, Action Launcher, Niagara, Total Launcher, Microsoft Launcher | **Not found** in the sources read in this pass. The general Android guides (Sekin, PCnMobile) only say to look for a Reset layout or Restore defaults entry in the launcher's settings, or to clear the launcher's app storage. | **Not found** in the sources read. | [Sekin](https://sekin.in/how-to-reset-android-home-screen-layout-to-default), [PCnMobile](https://pcnmobile.com/how-to-reset-your-android-home-screen-back-to-the-default) |

Plain result: Lawnchair has a full reset (Clear storage), and older Nova guides report a Reset
to defaults entry; no launcher checked here was found to have a home screen settings-shortcut
item, and only Lawnchair's reset is backed by its current official docs. Slingshot 2.0.9 adds a
selective reset (keeps backups, installed apps, import/export and unrelated settings) and a 1x1
home screen settings shortcut plus a long-press menu entry.

### Missing items and rough size (after 2.0.7)

Only the missing parts are listed. Already present in 2.0.7 and not listed: widget stacks
(2.0.6), home-screen icon groups and icon groups in widget stacks (2.0.7), two-finger
pinch/rotate, screen-off and notification gestures, Google Fonts and custom fonts, base blur,
infinite scroll, default page, hide status bar, notification dots and counts in the app list,
and news topics, sources and bookmarks.

| Missing item | Rival | Size |
|---|---|---|
| Built-in widgets: notes and photo cards, standalone responsive widgets | Smart Launcher | Medium |
| Popup widgets | Smart Launcher, Niagara | Done in 2.0.14 (home only, first widget, setup widgets refused) |
| Search: app shortcuts/common actions and custom search providers | Smart Launcher, Nova | Medium |
| AMOLED black mode | Smart Launcher | Small |
| Liquid Glass theme | Smart Launcher, Total Launcher | Large |
| Free-form placement, alignment and per-icon resize | Smart Launcher, Nova, Octopi | Medium |
| App drawer or search as centre page | Smart Launcher | Medium |
| Swipe up on a folder (tap launches first app) | Smart Launcher | Small |
| Home screen stickers | Smart Launcher | Medium |
| News reading mode and in-panel article view | Smart Launcher | Medium |
| Ultra immersive mode (hide navigation bar) | Smart Launcher | Small |
| Separate home layout per screen rotation | Smart Launcher, Octopi | Medium |
| Active notifications view | Smart Launcher, Niagara | Small |
| Share home screen as picture | Smart Launcher | Medium |
| Lay-down auto screen off (Smart Display Off) | Smart Launcher | Small |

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
Slingshot 2.0.7 (revised 2026-12-25). Every item here fits free, local, no account unless it is
marked "stay out". Items already in Slingshot from 1.9.0 to 2.0.4 are collected once above the
ranked list and are not repeated as new work.

### Already in Slingshot (1.9.0 to 2.0.4; do not list again)

Rival holders are noted so no item is counted twice. Slingshot state is from the 2.0.7 tree and
[README](../README.md), read on 2026-12-25.

- App categories, automatic local sorting, sort orders, sections/pages/flat drawer, flower grid
  (Smart Launcher App page categories; added in Slingshot 1.9.0).
- Icon packs, adaptive icons, **icon shapes**, themed icons, icon size. Slingshot has the System
  shape, **27 built-in presets** and a custom app/folder shape editor (`IconShape.kt`,
  `IconShapePreference.kt`), present in the 2.0.7 tree. Rivals: Lawnchair 16 Beta 1 (release
  says "10+ icon shapes", blog says "20+"), Smart Launcher 6.6 (30 icon shapes with Pro), Nova
  (reshape all icons). Already in Slingshot; not ranked.
- Folders with colour, sorting, **cover mode**, immersive folder skin. Cover mode is in the
  base (`FolderCoverMode.kt`; folder long-press → Edit, [CHANGELOG](../CHANGELOG.md)), the same
  idea as Lawnchair 16's cover mode. Rival: Lawnchair 16 Beta 1. Already in Slingshot; not
  ranked.
- Home-screen gestures, two-finger pinch and rotate, per-icon swipe gestures, edge swipes.
- **Dock rows 1-2 and dock pages 1-5**, plus dock icons 3-10 and separate folded/unfolded dock
  icon counts on foldables (`DockPreferences.kt`), page indicator style and dock margins.
  Rivals: Lawnchair 16 Beta 1 (extra dock row, multiple dock pages) and Smart Launcher 6.6
  (multiple rows, columns, widgets, pages). The extra dock row and multiple dock pages are
  already in Slingshot; only a third dock row is new (low priority, ranked item 19).
- Widgets (including widgets in the dock), Combo widget stack (clock, weather, headline,
  calendar, battery, now playing), news panel (RSS topics, sources, search), notification dots
  and counts. The Combo stack holds only Slingshot's own cards; real widget stacks are done in
  2.0.6 (see above).
- Hide apps, sleep gesture, backup/restore, Nova backup import with a log, settings search,
  weather clock card, search across apps/contacts/files/web/settings/calculator.
- **New in 2.0.0:** offline unit conversion in search (Nova Micro Results, Smart Search),
  saved stories with a Saved chip in the news panel (Smart Launcher 6.6 bookmarks), and
  backup/restore now includes Slingshot's own settings (categories, news sources and saved
  stories, Combo widget stacks).

### What 2.0.1 built (small patch after 2.0.0)

- **Drag an app to a category page tab or section header** (Smart Launcher also drags apps
  to a category; old ranked item 1; done in 2.0.1): drag mode on a long-press of a category
  header or tab, drop writes the Edit categories override.
- **Subgrid placement on the home screen** (Nova also has subgrid; old ranked item 2; done in
  2.0.1): Home screen -> Widgets -> Subgrid placement, half-cell offsets stored in favorites
  (`subgridX`, `subgridY`, schema 34). Nova's exact snap rule is not published; Slingshot snaps
  in the second half of the cell, keeps whole-cell overlap checks and sets no offset at the
  grid edge.
- **Universal dock search bar**: the dock search bar opens Slingshot search with apps, contacts,
  files, Android settings shortcuts, calculator and units, Play Store suggestions and web
  suggestions; Dock search bar settings adds the source switches, Google/DuckDuckGo/Bing choice
  and the old direct-Google toggle. Only typed words go to the web or Play Store suggestion
  service; contacts and file permissions are asked only when the source is turned on.

**2.0.2 to 2.0.4 added no launcher features:** crash capture (2.0.2), the 2.0.3 startup crash
fix, the CI emulator launch test and the app/code reviews (2.0.4). See
[CHANGELOG](../CHANGELOG.md).

### What 2.0.6 built (ranked item 1)

- **Widget stacks that hold other apps' widgets** (done in 2.0.6): one home screen block with two
  or more real app widgets as pages, picked from the new **Widget stack** tab in the widget
  picker, swiped up or down with wrap-around, dots, a settle animation and an optional haptic
  tick. Long press opens an editor (reorder, remove, open/set up, add a widget, resize, delete);
  long press a single widget gives **Add to stack** when a stack exists. Stored in favorites
  (`itemType = 12`, current page in `options`) and the `widget_stack_pages` table (schema 35,
  downgrade schema 35), restored with re-bind or a labelled placeholder for a missing provider,
  and included in `.slingshotbackup` (`launcher.db` and `widget_stacks.json`). Touch rule:
  horizontal gestures and gestures that start on vertically scrollable widgets stay with the
  widget; clear vertical swipes elsewhere page the stack.
- **Not built in 2.0.6:** apps and folders as stack pages (ranked item 2, Smart Launcher icon
  groups and build 032 icon groups in stacks). Widget stacks held app widgets only in 2.0.6;
  icon group pages were added in 2.0.7.

### What 2.0.7 built (ranked item 2)

- **Home screen icon groups** (done in 2.0.7): one home screen item (favorites itemType `13`)
  shows two or more apps as small icon tiles in a normal cell, each one tap from launch. A 1x1
  group shows a 2x2 grid; larger groups show up to 9 icons in a 3x3 grid; extra apps sit behind
  a **+N** tile that opens them as a list. Create from the long-press **Icon group** option or by
  dragging one app onto another (a folder dropped on an app keeps the folder behaviour). Long
  press a group to reorder, remove, add, pick Auto/2x2/3x3, resize, **Ungroup** or delete; an
  app's long-press menu has **Add to group**. Stored in `icon_groups` + `icon_group_apps`
  (schema 36, non-destructive upgrade from 35, downgrade schema 36); `.slingshotbackup` writes
  `icon_groups.json`; a missing app shows as a labelled placeholder after restore.
- **Icon groups as widget stack pages** (Smart Launcher 6.6 build 032): stack editor **Add icon
  group** and widget picker **Icon group** button; stack paging and taps apply. Stack pages
  store `kind` and `groupId`.
- **Not built in 2.0.7:** the flower/honeycomb/arch icon group container looks; apps and
  folders as stack pages other than icon groups.

### Ranked next work (new items, biggest switching pain first; revised 2026-12-25)

Only items not already in Slingshot appear here. Each item names the rival that has it; Slingshot
status is from the 2.0.7 tree and [README](../README.md), read on 2026-12-25. "Was item N" keeps
the old numbering from the previous revision. Done items stay for history.

1. **Widget stacks that hold other apps' widgets (DONE in Slingshot 2.0.6; kept for history).** Rivals: Smart Launcher 6.6 ("Widget stacks
   let you place multiple widgets in the same space and scroll between them"; build 031 adds
   dragging widgets in and out: [changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
   [Telegram build 031](https://t.me/smartlauncher/346)), Action Launcher ("Widget Stacks:
   Swipe through multiple widgets": [Play](https://play.google.com/store/apps/details?id=com.actionlauncher.playstore)),
   Niagara (Widget Stack of up to four widgets, Pro: section 2.5 and
   [site](https://niagaralauncher.com/)), Octopi (auto-scrolling widget stacks:
   [Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)). Nova has Cards, not a
   widget stack (section 2.1). Slingshot built widget stacks in 2.0.6 (Android widgets only).
2. **Home-screen icon groups, and Widget Stacks that can hold them (DONE in Slingshot 2.0.7; kept for history).** Rival: Smart Launcher
   Icon Groups, and build 032 adds "Widget Stacks can hold icon groups" with drag in or
   long-press → Add icon ([Telegram build 032](https://t.me/smartlauncher/348)). Slingshot
   built home-screen icon groups and icon group pages in widget stacks in 2.0.7 as tidy icon
   grids with an editor, **Add to group**, **Ungroup**, backup and restore. The flower,
   honeycomb and arch container looks stay open as a visual extra. (Existing ranked item 2.)
3. **Free-form placement of icons and widgets, with alignment and per-icon resize (new; absorbs part of old item 11).** Rivals: Smart Launcher Fluid Grid lets you place any item
   freely and line up different widget sizes ([Site](https://www.smartlauncher.net/features),
   [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions));
   Nova has subgrid ([Play](https://play.google.com/store/apps/details?id=com.teslacoilsw.launcher));
   Octopi resizes icons and places them freely
   ([Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)). Slingshot:
   half-cell subgrid since 2.0.1 ([README](../README.md)) and widget overlap/resize from the
   base, but no arbitrary placement, alignment guides or per-icon resize. Medium; touches the
   database.
4. **Search: app shortcuts, common actions and custom search providers (new).** Rivals: Smart
   Launcher Smart Search finds contacts and starts common actions
   ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)), build 027 adds
   shortcuts beside the text ([Telegram](https://t.me/smartlauncher/333)) and 6.6 lets users add
   their own web sites and services ([2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66));
   Nova 9.0.8 finds shortcuts inside apps
   ([AppDashboard](https://appdashboard.app/app/com.teslacoilsw.launcher)). Slingshot already
   has contacts, files, Android settings shortcuts, calculator/units and Play/web suggestions
   (2.0.0, 2.0.1) but only Google, DuckDuckGo and Bing as web engines (`SlingshotWebEngine`).
   Plan: read `ShortcutManager` shortcuts and add a user-defined URL search template, local
   only. Medium.
5. **Built-in responsive widgets: notes and photo, plus standalone widgets (new).** Rival:
   Smart Launcher's own weather, calendar, battery, music, notes and photo widgets
   ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree),
   [6.1 changelog](https://docs.smartlauncher.net/products/faq/changelog/6.1)). Slingshot has
   the Combo widget since 1.8.0 (clock, weather, news, calendar, battery, now playing) but no
   notes or photo card and no separate widget for each type
   (`lawnchair/src/app/lawnchair/slingshot/combo/`). Plan: add notes and photo cards first,
   then split the cards into standalone responsive widgets where they earn their place. Medium.
6. **Popup widgets (done in 2.0.14).** Rival: Smart Launcher Pro shows a chosen widget in a
   popup window on a double tap of an icon
   ([Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary),
   [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions));
   Niagara Pro has pop-up widgets ([Play](https://play.google.com/store/apps/details?id=bitpit.launcher)).
   Slingshot 2.0.14 adds **Popup widget** to the home icon long-press menu, binds a live widget
   in a popup at its real size and releases the host view and widget id on close. Limits are in
   the 2.0.14 section above.
7. **Reading mode and in-panel article view for the news panel (was item 7).** Rival: Smart Launcher 6.6
   "reading mode" in Your Feed
   ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)). Plan: open the
   story link in an in-app WebView with a reader mode that strips scripts and keeps text and
   images; no extra service. Medium. Slingshot already has topics, sources, search, per-source
   on/off and bookmarks (Saved chip, 2.0.0).
8. **Tablet, foldable and per-rotation layouts (verify and finish; was item 3).** Rivals:
   Lawnchair 16 Beta 1 "adapts its layout to your device... tablet, a foldable"
   ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0)),
   Smart Launcher 6.6 "Foldable and landscape layouts" with a separate layout per rotation
   ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)), Octopi separate
   layouts per screen and orientation
   ([Axo](https://www.axolauncher.com/blog/octopi-vs-nova-vs-lawnchair)). Slingshot: the shared
   base has foldable display handling, a fixed-landscape grid and separate folded/unfolded dock
   icon counts (`LawnchairWindowManagerProxy.kt`, `DockPreferences.kt`, `InvariantDeviceProfile.java`),
   but README does not claim tablet or foldable layouts and no device test was done in this
   pass. **Status on real hardware is unconfirmed.** Start with a device/emulator test, then add
   a per-rotation layout. Medium.
9. **Swipe up on a folder (new).** Rival: Smart Launcher 6.6 makes a tap launch the first app
   in a folder and a swipe up open the folder
   ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
   [2025 wrap-up](http://www.smartlauncher.net/blog/2025wrapupsl66)). Slingshot: none; folders
   open on tap and `FolderCoverModeGestureListener.kt` only handles cover-mode drag. Small:
   handle swipe up in the folder icon touch listener as an option, default off.
10. **Search shortcuts beside the search bar (was item 8).** Rival: Smart Launcher 6.6 build 027 adds app
    shortcuts and small widgets (weather, date, battery, notification count) beside the search
    text ([Telegram build 027](https://t.me/smartlauncher/333)). Slingshot has the universal
    dock search bar since 2.0.1 ([README](../README.md)) but no local shortcut chips. Plan:
    small Compose chips from local data sources next to the search field. Small to medium.
11. **Local card page like Nova Now (was item 9).** Rival: Nova Now
    ([Nova 8.1](https://novalauncher.com/nova-8-1)). Slingshot's news panel is off by default.
    Plan: only a local page with shortcuts, saved stories and Combo cards; no online feed.
    Medium.
12. **Home screen stickers (new).** Rival: Smart Launcher 6.6 build 010 pastes an image or text
    from another app onto the home screen as a sticker
    ([Sticky update](http://www.smartlauncher.net/blog/the-sticky-update)). Slingshot: none.
    Plan: image files in app storage, a new favorites row type, drag and resize, and include
    stickers in `.slingshotbackup`. Medium.
13. **Share the home screen as a picture (new).** Rival: Smart Launcher exports a picture of the
    home screen, redesigned in build 031 with formats, wallpaper background and setup info
    ([Telegram build 031](https://t.me/s/smartlauncher/346),
    [how-to](https://www.smartlauncher.net/blog/how-to-create-the-perfect-setup-with-smart-launcher)).
    Slingshot: none; `screenshot.png` is only a backup preview. Plan: draw the workspace views
    to a bitmap and share it with a `FileProvider`, with a local-only option. Medium.
14. **Active notifications view (new).** Rivals: Smart Launcher can show which apps have active
    notifications without an extra plugin
    ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)); Niagara has
    Integrated Notifications ([Play](https://play.google.com/store/apps/details?id=bitpit.launcher)).
    Slingshot: dots and counts are present, including the app list; `activeNotifications` is
    read only by the bug reporter, so there is no list of apps with active notifications. Small:
    a settings or search screen that lists apps with active notifications from the existing
    notification listener.
15. **App drawer or search as the centre page (new).** Rival: Smart Launcher 6.6 lets the app
    drawer or search be the central page, with a chosen default page
    ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)). Slingshot:
    infinite scroll and the default home page are already present (`pref_infiniteScrolling`,
    long-press home → Set default page), but the default page must be a home page. Medium:
    allow the drawer or search page in the page list and make it the default.
16. **Alphabetical index on the app list scroll bar (was item 4).** Rival: Smart Launcher 6.6 build 031 adds
    an alphabetical index when the App page is sorted by name
    ([Telegram build 031](https://t.me/smartlauncher/346),
    [AppDashboard notes](https://appdashboard.app/app/ginlemon.flowerfree)). Slingshot: the AOSP
    letter-list code is present (`AllAppsRecyclerView`, `RecyclerViewFastScroller`) but gated by
    `Flags.letterFastScroller()`; `FeatureFlagsImpl.letterFastScroller()` returns `false` and no
    override was found, so users do not see it today. Small: enable and test it with the
    alphabet fast scroll setting, or add a Slingshot letter strip for the drawer when sorted by
    name.
17. **Scheduled light and dark theme (was item 5).** Rival: Nova Night Mode, with Follow System, Auto, Custom
    schedule and Always
    ([AndroidAyuda guide](https://en.androidayuda.com/applications/Tutorials/download-nova-launcher-7-android),
    [PCMobiTech](https://www.pcmobitech.com/enable-disable-use-nova-launcher-night-mode); Nova's
    current FAQ does not mention the schedule). Slingshot: `ThemePreference.kt` offers only
    Light, Dark and System; there is no time schedule. Small to medium: add a local schedule
    with start and end times, default off.
18. **Ultra immersive mode (new).** Rival: Smart Launcher hides the Android navigation bar while
    it is the active launcher ([Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary),
    [Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions)).
    Slingshot: the Hide status bar switch exists (`showStatusBar`), but there is no option to
    hide the navigation bar. Small: sticky immersive flags while the launcher is resumed, with a
    clear warning about gesture navigation.
19. **A third dock row (was item 10).** Rivals: Smart Launcher 6.6 dock with multiple rows, columns,
    widgets and pages ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6)),
    Lawnchair 16 Beta 1 extra dock row
    ([release](https://github.com/LawnchairLauncher/lawnchair/releases/tag/v16.0.0-beta1.0)).
    Slingshot already has Dock rows 1-2, Dock pages 1-5, dock icons 3-10 and folded/unfolded
    dock icon counts (`DockPreferences.kt`); only more than 2 rows remains. Merge of the old
    "more dock rows and columns" item (the column part is already done). Small to medium.
20. **AMOLED black mode (new).** Rival: Smart Launcher Pro has an AMOLED Black mode
    ([Free vs Pro](https://docs.smartlauncher.net/faq/start-here/differences-between-versions)).
    Slingshot: `ThemePreference.kt` has only Light, Dark and System; no pure-black theme was
    found. Small: a true-black palette for dark theme surfaces and drawers.
21. **Liquid Glass theme (new).** Rivals: Smart Launcher 6.6 Liquid Glass, with adjustable
    intensity and a wallpaper-coloured edge light in build 031
    ([changelog](https://docs.smartlauncher.net/products/faq/changelog/6.6),
    [Telegram build 031](https://t.me/s/smartlauncher/346)); Total Launcher 4.2.0 adds a liquid
    glass wallpaper fill ([update history](https://total-launcher.blogspot.com/p/update-history.html)).
    Slingshot: none; the base blur stays as it is. Large: needs a separate renderer for frosted
    widgets and surfaces, with a battery and performance warning.
22. **Smart Display Off (lay-down auto screen off) (new).** Rival: Smart Launcher Pro turns the
    screen off after the phone lies face down for 3 seconds
    ([Glossary](https://docs.smartlauncher.net/products/faq/personalization/glossary),
    [how-to](https://www.smartlauncher.net/blog/how-to-enable-smart-display-off-on-your-smart-launcher)).
    Slingshot: double-tap sleep is already the default gesture (`SleepGestureHandler.kt`); the
    lay-down automatic off is missing. Small: listen to the proximity sensor while the launcher
    is resumed, off by default.
23. **Gestures inside other apps ("gesture anywhere") (was item 6).** Rivals: no rival was
    confirmed to have gestures inside other apps; Nova's edge swipes and Smart Launcher's
    two-finger/full-screen gestures run on the home screen (sections 2.1, 2.2). Plan: an
    optional accessibility service that only listens for edge swipes and edge double taps, off
    by default, no data collected. Medium; privacy-sensitive.
24. **Stay out: per-app lock with PIN (was item 12).** Rival: Smart Launcher hides private apps and protects
    them with a PIN
    ([Play](https://play.google.com/store/apps/details?id=ginlemon.flowerfree)). Lawnchair
    rejected a launcher lock because it is not a security boundary
    ([rejected features](https://docs.lawnchair.app/community/about/rejected-features)). Keep
    out, and say why.

### Do not build, and why
- **AI themes, AI widgets, Nova Agents** (Nova 9): need an online AI service and account.
- **Online smart category sorting** (Smart Launcher server sorting): would send the app list
  to a server; Slingshot's local rules stay.
- **Nova Prime / Smart Launcher Pro tiers**: no paid tier in Slingshot.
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


## Prediction data shown to users (2.0.11 notes)

At a glance, from public sources on 2026-12-26. Rivals change their UI often; this is what their public pages said, not a full audit.

- **Nova Launcher**: shows Most used and Predicted apps in the drawer and learns from app usage ([Nova guide, Android Authority](https://www.androidauthority.com/nova-launcher-885296)). Its public FAQ and privacy policy do not describe a screen that lists stored prediction data or lets a user edit per-app rules; the FAQ says Nova collects crash reporting and analytics ([Nova FAQ](https://www.novalauncher.com/faq), [privacy policy](https://www.novalauncher.com/privacy)). Limit: Nova's exact drawer settings and on-device storage are not documented in public detail.
- **Smart Launcher**: markets adaptive/suggested apps and built-in widgets; its public docs and privacy policy describe usage data collection and optional permissions, not a user-facing log of prediction history ([Smart Launcher docs](https://docs.smartlauncher.net/llms-full.txt)). Limit: public docs do not list its prediction signals or rule options.
- **Pixel Launcher**: the Home settings toggle says app suggestions are based on "recently used apps, most-used apps, and routines" ([Android Authority](https://www.androidauthority.com/pixel-launcher-app-suggestions-3719732)). Google's Device Personalization Services help says suggestion info is encrypted on the phone, and that app-suggestion info may be backed up to the Google account ([Google Pixel Help](https://support.google.com/pixelphone/answer/9565916)). Limit: Google does not publish a per-app history screen or user rules for suggestions.

Slingshot's difference: a local data screen with counts, patterns and places, delete and reset buttons, user rules that beat the learned model, and no analytics. Slingshot keeps learned data out of backups and does not use Android Usage Access.
