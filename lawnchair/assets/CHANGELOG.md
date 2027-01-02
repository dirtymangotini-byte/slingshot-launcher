## [2.0.46] - 2027-01-02

Slingshot 2.0.46 fixes app placement selection and removes the duplicate pencil icon from the app menu. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Placement selection (#99)**: the Placement screen now lets you pick any tab, including Default, category tabs and custom tabs, and the chosen tab and folder show as selected. Tapping a category tab moves the app to that category tab, tapping Default takes it out of custom tabs and folders, and folders inside the chosen tab are listed and selectable. The Work profile tab is left out because a normal app cannot be moved there.
- **One pencil in the app menu (#98)**: the app long-press menu showed two pencil icons because Placement used the same Edit icon. Placement now has its own layout icon, and Edit keeps the only pencil.

versionCode: 61
build: 61

## [2.0.45] - 2027-01-01

Slingshot 2.0.45 makes the launcher faster and combines the All apps and Personal tabs into one first tab called Default. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Changed
- **One Default tab**: the separate Personal tab is gone. The first tab is now called Default and shows personal apps and folders, then the Work tab (when a work profile exists), the category tabs and custom tabs. Fresh installs do not create a Personal tab.
- **Clean migration**: on first run after the update, apps and folders that were in Personal move into Default, Default takes the Personal tab's place in the saved tab order, and the other tabs keep their order. A saved selected tab on Personal opens Default. Old backups with Personal still restore and migrate.
- **Placement stays the same**: choose a folder or a tab for an app, an app can still be marked to show in Default, apps with no other tab show in Default, and custom tabs work as before.
- **Language and screen reader labels**: the tab name comes from the Default string resource, and the tab order descriptions and selected-tab label use it.

### Performance
- **Cold start**: reading prediction rules and widgets now runs on a background thread instead of blocking startup (about 1.6 s of main-thread setup measured on the emulator before the fix), and the database checkpoint also runs on a background thread. Cold start dropped from about 10.4 s to about 3.9 s in the emulator timing check.
- **Tab switches**: the hidden separate Work list no longer rebuilds on every tab switch or usage change. The drawer list skips per-app category work when nothing is hidden, computes each app key and category once per rebuild, and reads group settings once per rebuild. Tab switch work dropped from about 223 ms to about 20 ms and the list rebuild from about 142 ms to about 10 ms on the emulator.
- **Timing check**: the emulator smoke test now runs `scripts/ci-perf-check.py` and prints cold start, return home, drawer open, tab switch, folder open and app launch timings.

versionCode: 60
build: 60

## [2.0.44] - 2027-01-01

Slingshot 2.0.44 adds pull down to close at the top of the app drawer. A normal swipe still scrolls the apps; a continued pull down at the top of the list closes the drawer. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Pull down to close the app drawer**: when a drawer list is already at the very top, keep pulling down to close the drawer. A small pull does not close it, and the drawer closes before the finger lifts once the pull is clear. This works on every tab, in a folder's app list and with the Most used and Predicted rows. The top-edge pull-down close and the selected tab stay the same. Screen readers also get a Close app drawer action.

versionCode: 59
build: 59

## [2.0.43] - 2027-01-01

Slingshot 2.0.43 brings app categories, app groups, tabs and folders together under one clear idea: Groups. Settings > App drawer is short again, and one Organise drawer screen controls every group, its order, its apps and the drawer tab order. Tabs are the top level: a tab can hold apps and folders, a folder sits in one tab, and each app has one placement. Auto-place puts new apps into the tab or folder you choose for their category, even apps that arrived while the launcher was stopped. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Added
- **Tabs at the top level**: Organise drawer has a clear Add tab action. A new tab has a name field, can be renamed or deleted (default tabs stay locked), and shows a Tab badge, app count, drag handle and Move to top / Move to bottom buttons. Tabs drag and reorder in the same order as the drawer tab row.
- **Folders inside one tab**: a folder now has a parent tab. Open a tab to see Folders in this tab with drag reorder and Move to top / Move to bottom, tap Add folder to this tab, or open a folder and choose Which tab to move it into another tab. Folders nest one level only.
- **App placement**: tap an app in a tab, folder or group edit list to open its Placement screen. Pick the tab, then a folder inside that tab or No folder. The app leaves every other custom tab and folder, so each app has one placement. The drawer app long-press menu also has Placement….
- **Also show in default tab**: a per-app switch keeps one app in the default tab while the rest of its tab or folder stays out. It is off by default and follows the existing group-level Keep apps in main list setting until turned on.
- **Drawer tabs hold apps and folders**: a tab with apps directly shows them as a grid. Folders show as tiles inside their parent tab. The default tab shows all normal apps plus any app that has the per-app default flag on.
- **Folder migration**: a folder with no parent moves into the first tab, or into a new Other tab when there is no tab. Deleting a tab moves its folders to the first remaining tab, or to Other. No app assignment is lost.
- **Reordering everywhere**: tabs, folders inside a tab, apps inside a tab, apps inside a folder and the drawer tab row all have drag handles plus Move to top and Move to bottom.
- **Organise drawer tools**: search tabs and folders, Show empty tabs, Undo and Redo for layout changes, Select apps to move or remove several apps at once, delete tabs with a confirmation, drag apps onto another tab or folder, and Restore hidden default tabs.
- **Apps and placement**: a Placement health screen lists apps only in the default tab, empty tabs and folders, apps hidden from the default tab, apps kept in the default tab, and apps in groups that are not installed. Search all apps to see where an app sits and open its Placement screen.
- **Auto-place new apps**: choose a custom tab or folder for each app category. A new app goes there at once and a notification says where it went; tap the notification to open its Placement screen. If no rule matches, a notification offers to set a place. Auto-place also catches up on apps installed while the launcher process was stopped.
- **Drawer backup and Nova import**: Slingshot backups include a readable drawer_groups.json with tabs, folders, placement, per-app default flag, sort, auto-place rules and hidden default tabs. The backup preview shows the tab and folder count. Nova drawer tabs and folders import into Groups.

### Changed
- **One concept: Groups**: a group is a named set of apps shown as a Tab or as a Folder. Default groups (Personal, Work profile, All apps and categories like Communication or Shopping) use the same model as groups you add. The separate category and app-group settings are gone from the UI.
- **Organise drawer**: Settings > App drawer now shows App drawer layout, Organise drawer and Flower grid. Organise drawer lists every group in drawer display order with a drag handle, name, Tab or Folder badge, app count, Move to top and Move to bottom buttons. Tap a group to rename it, choose Tab or Folder, keep or hide its apps in the main list, delete it (default groups are locked), and edit or reorder its apps.
- **Reordering everywhere**: drag groups, apps inside a group and tabs in the drawer with the drag handle, or use Move to top and Move to bottom. The drawer tab row and Organise drawer share one saved order.
- **Sort and Custom order**: A to Z, Most used, Recently installed and Recently used stay available in Organise drawer. Manual order is called Custom order. Dragging or moving an app while another sort is selected switches to Custom order and says so.
- **Clean migration**: old categories, overlays, user categories, app-group tabs and folders, tab order and selected tab move into one saved Groups model without losing app assignments or tab setup. Old backups still restore and migrate.
- **Edit mode page strip**: the Tabs and folders action shows first, so Organise drawer is one tap away.
- **Edit pages in popup**: the Edit pages action is on by default again, and older builds that turned it off are restored once.
- **Tab scroll memory**: the drawer remembers the scroll position of each tab and fades items in after a tab switch.
- **Accessibility and translations**: drag handles and top/bottom buttons have screen reader labels, touch targets are at least 48dp, and new strings use the phone language where translated and English otherwise.

### Fixed
- **Folder tiles**: unchanged folder previews are not redrawn when the drawer list refreshes.

versionCode: 58
build: 58

## [2.0.42] - 2026-12-31

Slingshot 2.0.42 stops the app drawer from showing the same app twice when Most used and Predicted are both on, fixes the drawer tab swipe and puts the Work tab in the normal drawer. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Added
- **Named places for predictions**: every learned place now has its own place id and name, not just Home, Work and a shared "other" place. Home and Work keep their automatic names. Other places get their own names ("Place 1", "Place 2", ...), and you can rename them, for example Gym or Tesco. A prediction rule can target one specific place, so an app rule for Gym fires at the gym and not at the Tesco down the road.
- **Places screen**: Predictions > Places lists the places learned on this phone with name, launch count, last seen, a distance hint and a small map. Rename or forget a place there. Home and Work can be renamed too and stay tied to their learned place. Locations stay on the phone. When location permission is off, the screen says places need location and has a button to allow it.
- **Old place rules still work**: saved rules that say Other still match the same generic other-place signal (any learned place that is not Home or Work). Rules that say Home or Work keep matching those places. New rules save the specific place id and name.
- **Event-driven**: place updates still run on launch and signal events. The Places screen has no polling.

### Fixed
- **Work tab in the normal drawer**: the Work tab now opens the same drawer view as every other tab, filtered to work apps, with the Most used and Predicted rows above the apps when they are on in settings. The separate Work profile page is no longer used, so the drawer never lands on a view outside the tab row. Tap, long press and folders keep working in each tab.
- **Swipe through every drawer tab**: a sideways swipe moves to the next or previous tab in tab-row order, in both directions, through All apps, Work, Shopping and every other configured tab. A swipe at the end of the row stays on the last tab, and the other direction comes back. The swipe direction follows the layout for right-to-left languages, and the tab row scrolls to show the selected tab.
- **No repeated app in Most used and Predicted**: when both rows show at the same time, an app in Most used is left out of Predicted. Predicted fills the free slot with the next app in its ranked list, so the row keeps the same number of apps. If there are not enough other apps, Predicted shows fewer apps and never repeats one. Stored usage and prediction data do not change, so turning one row off shows its full list again.
- **Row icons keep the visible app**: tap, long press and drag on an icon in either row use the app shown at that slot. Folders in the drawer are unchanged.

versionCode: 56
build: 56

## [2.0.41] - 2026-12-31

Slingshot 2.0.41 fixes the drawer tab swipe order (#81) and keeps the bug capture note when more screenshots are added. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Drawer tab swipe order (#81)**: a sideways swipe on the app drawer moves to the next or previous tab in the same order as the tab row: Personal, Work, All apps, the categories and app group tabs. A swipe from a category tab no longer jumps to the Work page. The tab row scrolls to show the selected tab.
- **Bug capture note**: the note typed in the debug bug capture sheet stays when more screenshots are added, and it shows in the GitHub issue body.

versionCode: 55
build: 55

## [2.0.40] - 2026-12-31

Slingshot 2.0.40 fixes issues #62, #63 and #64 and adds sideways tab swipes in the app drawer (#76). Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Sort feeds lists only feeds that are on (#62)**: feeds that are off no longer show on the Sort feeds page. Each feed has Move to top and Move to bottom buttons. Drag the handle to move a feed where you want it, and the new order is saved.
- **Smaller News header with pinned pills (#63)**: the News header is smaller and the privacy line is gone. Refresh and Settings are icons. The feed pills stay at the top while the story list scrolls.
- **News settings page (#64)**: the Settings icon sits next to Refresh. It opens a News settings page with Sort feeds and Add news source.

### Added
- **Swipe between drawer tabs (#76)**: swipe left or right on the app drawer page to move to the next or previous drawer tab, like Nova. The normal vertical scroll, long press, pinch and tab drag reorder still work.

### Improved
- **Cleanup**: removed the one-off patch workflows `apply-news-patch.yml`, `fix-test-assert.yml` and `patch-open-panel.yml` after the 2.0.40 changes merged.
- **Arabic layout**: the Sort feeds back arrow now mirrors in right-to-left languages.

versionCode: 54
build: 54

## [2.0.39] - 2026-12-29

Slingshot 2.0.39 puts the app drawer tabs in one scrollable row and keeps the folders inside their tab. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Changed
- **One tab row**: Personal, Work, All apps, the categories and your app group tabs now share one row. Scroll the row sideways when the tabs do not fit. The second category bar is gone.
- **Most used and Predicted stay on top**: the Most used and Predicted rows sit above the tab row. Folders no longer move above it.
- **Folders stay in their tab**: a folder belongs to the Personal tab or the Work tab. It only shows when its tab is selected.
- **Tab order**: long-press a tab and drag it onto another tab in the drawer to move it. App drawer > Tab order has Up, Down and Reset tab order. Personal, Work and categories share one order.
- **Selected tab is remembered**: the drawer opens on the tab you used last, also after a restart.

versionCode: 53
build: 53

## [2.0.38] - 2026-12-29

Slingshot 2.0.38 (versionCode 52) brings back all news stories, including text-only cards, and adds the news follow-ups. Sort feeds stays. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Changed
- **All stories are back**: the news feeds show every story again, with or without an image. Text-only stories use clean text cards. The same headline from more than one feed is grouped so it shows once.
- **Sort feeds**: still in the chip row. It now lists every feed, including feeds that are off. Drag the handle or use the arrows to move a feed, turn a feed on or off, rename or remove your own feeds, and see when each feed last updated. Reset order restores the default order.

### Added
- **Read and unread**: opening a story marks it read. Hide read hides read stories, and Mark all read marks every story in the open feed.
- **Search news**: searches the open feed and Saved stories by word in the title, summary or source.
- **Story actions**: each story has a menu to share it, copy its link, or mute its source.
- **Saved folders**: make folders such as Read later or Tech, move saved stories into them, and filter Saved by folder.
- **Muted words**: hide stories with words you choose in News settings. Muted sources can be cleared there too.
- **Feed status**: one page shows the last update time and last error for each feed, with one button to retry failed feeds.
- **News widget**: the news card shows the first two headlines and lets you pick the feed in the widget setup.

### Fixed
- **Feed update time**: Sort feeds and Feed status now say "Updated just now" or "Updated 5 minutes ago" instead of "Updated 0 minutes". A feed that is not loaded yet says "Not loaded yet".

versionCode: 52
build: 52

## [2.0.37] - 2026-12-29

Slingshot 2.0.37 (versionCode 51) cleans up the news feeds and lets you sort them. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Changed
- **Stories without images**: the news feeds now hide stories that have no image. The cache still keeps them, and Saved still shows every saved story. If a feed has no stories with images, the panel says so.
- **Sort feeds**: a new Sort feeds chip opens a page where you can move each feed up or down. The order is saved on the phone, and Reset order brings back the default order.

versionCode: 51
build: 51

## [2.0.36] - 2026-12-29

Slingshot 2.0.36 (versionCode 50) fixes the news Saved view and gives it a new design. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **News Saved view exit**: Saved is now its own screen with a fixed Back to news button at the top, a system Back action, and a Browse news button in the empty state. It no longer shares the loading or chip-row layout of the news feed, so the Saved view can always be closed, even when it is empty or the feed is still loading.
- **Saved view design**: A clear Saved stories header shows how many stories are kept on the phone. Source chips and refresh controls are hidden in Saved, and the empty state has a bookmark icon and a short guide.

### Changed
- **Emulator screenshots**: the emulator feature journey now saves screenshots of the news feed and the Saved view, and CI uploads them as the slingshot-emulator-screenshots artifact.

versionCode: 50
build: 50

## [2.0.35] - 2026-12-29

Slingshot 2.0.35 (versionCode 49) adds a broad emulator feature journey that uses the real settings UI, and fixes the bugs it found plus four reports (#34 to #37). Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Home page taps did not update the screen**: the Compose home pages (Messages, News, Now) took the window recomposer. When the launcher Activity was relaunched during startup, that recomposer stopped, so taps on those pages changed state but the screen did not update (for example Archive, filters and Quick reply). Each page now runs its own recomposer while attached, so every home page updates again.
- **Messages home page refresh and reload loop**: the Messages home page is composed inside the launcher and has no Activity resume event. After notification access was granted in Android settings, the page could stay on "Notification access is off". It now checks access again when the message listener changes the message store and when the launcher resumes after Android settings, so granting or revoking access updates the page without a launcher restart or polling. The store listener also bumped the page resume counter on every change, so the page reloaded the store after every reload in a loop while messages were on. The listener now only updates the list state; a new check in the unit test fails if the listener bumps the resume counter.
- **Duplicate custom category fixed**: adding your own category saved its id twice in the category order. The extra copy showed the category twice in the category list and app category picker, and selecting it once could leave it in the list. The order now keeps each category id once, and old saved duplicates are ignored.
- **Move the home search bar to the bottom (#34)**: Home screen → Home search bar now follows Nova. Off hides both bars, Top shows the workspace bar and hides the dock bar, and Above the dock shows the dock search bar at the bottom of the home screen and hides the top bar. The default stays the bottom dock bar, as in 2.0.22. Changing the position reloads the home screen at once.
- **App categories now filter the app drawer (#35)**: with categories on, the drawer now defaults to category pages with an All apps tab bar, so the category setting changes the drawer instead of leaving a flat A to Z list. Custom app groups no longer replace category grouping: categories still filter the main list, and group tabs sit next to the category tabs.
- **Folders and tabs are one App groups setting (#36)**: App drawer → App groups replaces the separate folder and drawer tab rows. Each group has a name and assigned apps, can show as a Folder or a Tab, and has a Show apps in main list choice. Apps in a group with that choice off leave the main list but stay in the folder or tab. Old saved tabs keep working as tabs that show apps in the main list.
- **Saved news view has a clear way out (#37)**: the News Saved chip now toggles back to the news feed when tapped again, and a Back to news button shows beside the Saved heading so the view is never a trap. A new emulator journey check uses that button.
- **Stable smartspace deep-link check**: the settings deep link stage now expects the Home screen screen that `lawnchair://settings/smartspace` opens, instead of the transient Notification access needed dialog that only appears in some states.
- **Centre page back to Home closes the drawer**: after choosing Search or App drawer as the centre page and then choosing Home, the launcher now leaves the drawer state and shows the home pages. The emulator journey also closes the drawer before it swipes the home pages.

### New emulator feature journey (CI)
- **Every optional page, settings screen, panel and dialog once**: `scripts/ci-feature-journey.py` runs in `scripts/ci-launch-test.sh` after the settings deep-link checks and before the old folder/news debug-command stage. It fails CI on a dead process, any `FATAL EXCEPTION` or crash-buffer entry for the app, an empty or wrong screen, a switch that did not change, a picker or dialog that did not open, or missing test reply delivery. A missing `ActivityResultRegistryOwner` or similar crash fails the run.
- **Off-by-default switches use the real settings switches**: Message centre, News panel, Local Now page, Remember searches on this phone, Search shortcut chips, Home screen image stickers, separate cover/inner/landscape layouts, Smart home, Live cards and the Message centre unread badge are all turned on through the real UI rows. Default-on switches are also toggled off and on where safe.
- **Home pages**: swipes through the Messages, Now and News pages; opens the standalone Message centre screen and its archive; sends the test notification; opens Snooze, Mute, the app filter and the Quick reply sheet; sends a quick reply; opens the archive retention dialog and clears the archive.
- **Panels and dialogs**: News source picker (language menu, topic, search), add source by URL validation, opening gesture, reader font size, refresh interval; Extras centre page dialog options, theme export, import preview, share theme and sticker/image share pickers; Message centre permission page (notification access settings, contacts denial, settings), add app, edit reply, add reply, default snooze, archive; Integrations smart home, live cards, calendar permission and notification access; dock search Contacts and Files permissions, web provider dialog and search action switches; categories add, app category picker, drawer filter check and remove; app groups add, Folder/Tab style, Show apps in main list, assign app, rename and remove; prediction data dialogs and rule builder create, test, edit and delete; page effects; icon style dark theme schedule and time picker; simple mode; backup, restore and Nova import pickers and reset layout dialog; feedback checkboxes; bug capture export, clear and accessibility settings; update screen.
- **More settings deep links**: the deep-link stage now closes the previous settings screen before opening the next one (Android can deliver a new deep link to the existing top settings activity), and covers the missing Slingshot screens (`slingshot-extras`, `slingshot-drawer-tabs`, `slingshot-bug-captures`, `experimental-features`, `predictions`) plus extra Lawnchair screens (`general`, `search`, `quickstep`, `backup-restore`, `smartspace`, `home-screen-popup-editor`, `dock-search-provider`, `app-drawer-hidden-apps`, `app-drawer-folder`, `general-themedicons`, `general-advanced-icons`, `general-icon-shape-creator`, `about-licenses`).

versionCode: 49
build: 49

## [2.0.34] - 2026-12-28

Slingshot 2.0.34 (versionCode 48) fixes the startup crash in 2.0.33 on the home screen. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **Startup crash fixed**: the Message centre's Send test notification button uses an activity result launcher. The Messages page is composed inside the launcher window, which had no activity result owner, so 2.0.33 crashed on start. Every Compose home page now gets an activity result owner from the launcher, and the launcher sends permission and activity results back to it. The Message centre still works on its own Activity.
- **Regression test**: a new unit test composes the home page provider path and registers the notification permission launcher, so a missing result owner fails CI before a release.

versionCode: 48
build: 48

## [2.0.33] - 2026-12-27

Slingshot 2.0.33 is one bundled release built on 2.0.32 with 13 optional local features. No account, no cloud, no wake lock, no ads and no tracking. Launcher database schema is still 39. The slingshot backup format is still 1. No new runtime permission: Private Space uses the normal ACCESS_HIDDEN_PROFILES permission that the Android 15 base already merges, and notification previews reuse the existing notification access.

### Private Space (item 1)
- **Private Space in the drawer**: the Lawnchair 16 base already had the Private Space drawer section, lock/unlock state and ACCESS_HIDDEN_PROFILES; 2.0.33 adds a clear state line in Slingshot extras and hides locked Private Space apps from local search. No launcher PIN lock is added.

### Cards and notifications (items 2 and 4)
- **When condition on Combo and Live cards**: every card in the Combo and Live setup screens can pick a rule from the existing local rule builder. A card with no condition works as before; a deleted or disabled rule shows the card.
- **Notification preview on icon long-press**: active notification titles and short text appear in a Notifications block at the top of the icon long-press sheet. It uses the existing notification access, keeps text only in memory and has a switch in Slingshot extras.

### Backup and restore (item 3)
- **Restore in place**: the backup restore dialog has a Restore in place checkbox. Widgets that stayed in the same cell, span and provider keep their current widget host id; everything else uses the existing staged restore. Widget host and tap paths are unchanged.

### Search (items 5 and 11)
- **Shortcuts, folders and local history**: app shortcuts use ShortcutManager, home screen folder names appear as search results that open the folder, and an optional on-phone search history row is off by default.
- **Search shortcut chips**: optional chips under the search bar show battery, the next calendar event and unread messages from Slingshot's own data. Off by default.

### App drawer (items 6 and 7)
- **Archived and paused apps**: archived apps show a cloud mark in the drawer and usage rows, paused apps are greyed, and tapping an archived app keeps the normal system restore flow.
- **Custom drawer order**: a Custom sort option stores the manual order in a small table in launcher.db. Long-press enters edit mode, then long-press and drag moves an app.

### Themes, pages and stickers (items 8, 9, 12 and 13)
- **Theme packs**: Export theme, Import theme with a preview, and Share exported theme use a .slingshottheme ZIP in the same manifest family as the backup. It holds look settings only, never apps.
- **Local Now page**: an optional page shows predicted apps, Combo card data, saved stories and unread messages from data already on the phone. Off by default.
- **Centre page**: the centre page can be Home, Now, Messages, News, the app drawer or search. The app drawer and search choices open on launcher start; real page-list behaviour should be checked on a phone.
- **Home screen stickers and picture share**: image stickers are copied into private app storage, drawn over home pages without taking touches, and included in .slingshotbackup. Share home screen picture opens Android's share sheet.

### Tablet and foldable layouts (item 10)
- **Layout model and defaults**: a layout model and defaults exist for cover, inner and landscape screens with a switch in Slingshot extras. Real foldable window switching still needs a foldable device to verify.

### Android 17 widget safety
- **Widget taps and updates**: restore in place only rewrites backup widget ids before the existing staged restore, the long-press change only adds a non-clickable top block, and a regression test now checks that widget host and tap paths stay unchanged and that restore mapping never reuses an id.

### Tests
- Added unit tests for restore-in-place mapping, adaptive layout defaults, card condition lookup, private space state helpers, drawer ordering, now page helpers and widget host regression checks.

versionCode: 47
build: 47

## [2.0.32] - 2026-12-27

Slingshot 2.0.32 is one bundled release built on 2.0.31. It makes folders work like Nova (fixes issue #27) and adds a Send test notification button to the Message centre. Launcher database schema is still 39. The slingshot backup format is still 1. One normal permission is added: notifications, so the Message centre can post the test notification.

### Folders
- **Window shrinks to its icons**: the folder grid now sizes to the number of icons it holds. It is about square and never wider than the configured folder columns. There are no empty rows of padding below the icons and no extra empty columns beside them.
- **All icons, one page, no paging**: every icon in a folder shows at once. A folder with more icons than the configured folder rows allow grows taller instead of making a second page. Folder page dots, page arrows and folder scrolling are gone; the folder stays on one page.
- **Opens next to its icon**: a dock folder opens just above the dock icon that opened it, with its bottom edge 8dp from the icon top, and grows upward. A home screen folder opens just below its icon, with its top edge 8dp from the icon bottom, and grows downward. Both stay inside the folder area and keep the edge nearest the icon close to it.
- **Folder icon size is kept**: a folder icon stays the same visible size as an app icon, as in 2.0.30.

### Message centre
- **Send test notification**: the Message centre has a Send test notification button. It posts a test message notification from Slingshot, and the normal message listener reads it and shows it as a row. If Android notifications are not allowed for Slingshot, the button asks for that permission first. A test notification is not saved to the on-phone archive.
- **Clear notice when access is off**: when notification access is off, the screen says Notification access is off and that Slingshot cannot read messages until it is turned on. Its button opens the notification access setting.

### Tests
- Added tests for the folder grid sizing, one-page layout and folder anchoring next to the icon, and for the Message centre test notification and access notice. Replaced the 2.0.30 fixed-grid paging checks.

versionCode: 46
build: 46

## [2.0.31] - 2026-12-27

Slingshot 2.0.31 is one bundled release built on 2.0.30. It fixes the missing images on the News page. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### News images
- **Cause fixed (Google News)**: story page requests sent a made-up consent cookie to Google. Google kept those requests on its consent page ("Before you continue to Google"), which has no article parameters. Every Google News story (Top stories, the topic pages and the "via Google News" sources) failed to resolve to the publisher page, so those cards had no image. Slingshot now does not send that cookie to Google hosts, and a consent page is logged as such instead of being read as an article page.
- **Blocked story pages**: some publishers (for example Sky News) answer the browser user agent with HTTP 403. A blocked story page is now tried once more with the Slingshot user agent.
- **Images for more stories**: the first 8 stories without a feed image are looked up from their story page (Open Graph image, Twitter image, itemprop image, JSON-LD image, then the best large image tag). Lookups run on 3 worker threads so cards get images sooner, and story order stays the same. Feeds that carry images (BBC, The Guardian, Sky News and others) keep using them at once.
- **Background refresh stays light**: the background job now refreshes the feeds only. Story page lookups run when the News page shows that source, so Google News pages are not fetched for every source in the background. Older image caches (version 2 and below) are fetched again with the new resolver (version 3), so 2.0.30 caches without images refill on the next refresh.
- **Debug failure reasons**: debug builds log a short reason under the `SlingshotNews` tag with `Image missing: reason=...`, for example `google-consent-wall`, `blocked (HTTP 403)`, `rate-limited (HTTP 429)`, `timeout`, `offline`, `no-image-tag` or `decode-failed`. This tells a missing image apart from a blocked one. Release builds do not write these lines.

### Tests
- Added tests for the Google cookie rule, consent page detection, app user agent retry, failure reason text, parallel story image lookup, and background/panel image cache flow.

versionCode: 45
build: 45

## [2.0.30] - 2026-12-27

Slingshot 2.0.30 is one bundled release built on 2.0.29. It fixes the three issues Mango filed from his Samsung SM-S918B phone test (issues #23, #24 and #25 in the bug report repo). Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Message centre
- **Listener stays connected**: a low-power watchdog alarm checks the message notification listener every 15 minutes while the Message centre is on and notification access is granted. If the listener is not connected, Slingshot asks Android to bind it again, then re-reads the active notifications and the on-phone archive. The watchdog also runs when the launcher starts, when the Message centre switch is turned on, after a reboot, after an app update and whenever the Message centre page opens. It uses no wake lock.
- **Rows show after a restart**: the Message centre, the unread badge and the message widgets now load recent messages from the on-phone archive as soon as they start, even before the listener connects. The recent list shows archived messages from the last 7 days (the archive retention setting still controls the archive page).
- **Access handling**: turning the switch on with notification access already granted requests a rebind at once and opens the Message centre page when access is missing. The listener also reloads from active notifications and the archive when it connects or when the system unbinds and rebinds it.

### Folders
- **Fixed folder icon size**: a folder icon on the home screen uses the same visible size as an app icon. Its size is capped so it never grows larger than an app icon.
- **Fixed folder window**: an open folder keeps one fixed grid (the chosen folder columns and rows) and pages when it holds more apps, like a separate folder window. It no longer grows or shrinks as apps are added or removed, so folders stay one consistent size.

### News panel
- **Background loading**: the enabled News feeds are loaded and refreshed in the background with a JobScheduler job on the chosen refresh interval, saved in the normal on-phone cache. A one-shot background refresh runs when the launcher starts, when News is turned on, when a feed address or refresh interval changes, when the News page opens and after a reboot. The job uses no wake lock.
- **No waiting**: the News page shows cached stories at once and updates in the background when the fetch ends. The loading spinner only shows when no cached copy exists yet. Only feed addresses leave the phone, the same as before.

### Tests
- Added tests for the listener watchdog, archive seeding and the manifest receivers; the background News refresh policy and cache-first panel order; and the fixed folder window and folder icon size.

versionCode: 44
build: 44

## [2.0.29] - 2026-12-26

Slingshot 2.0.29 is one bundled release built on 2.0.28. It fixes the nine issues Mango filed from his Samsung SM-S918B phone test (issues #12, #14, #15, #16, #17, #18, #19, #20 and #21 in the bug report repo). Launcher database schema is still 39. The slingshot backup format is still 1.

### Labels
- **Full app and folder names**: labels on the home screen, in folders, in the app drawer and in search no longer cut off with "...". A label wraps at a word boundary onto a second line when there is room, and the text shrinks in small steps (down to half size) until the whole name fits. The view bounds and icon grid do not change, so icons stay aligned. Two-line app drawer labels are on by default.

### News panel
- **No image placeholder**: a story without an image is a clean text card; the grey "No image" box is gone. If an image fails to load, the empty box is removed.
- **Better image coverage**: the story image resolver now handles redirects, relative and protocol-relative addresses, `srcset`, `data-src`/`data-lazy-src`, `data-srcset`, `og:image` variants, `twitter:image`, `itemprop="image"`, JSON-LD image objects and arrays, and falls back to the best image tag on the page. Feed excerpts with lazy or responsive images are read too. Failures are logged under the `SlingshotNews` tag. Feeds cached by older builds are checked again once, so missing Guardian-style images are filled in.
- **No search**: the "Search news" box and Search button are removed from the News page, along with the keyword search feed. Source chips, Saved, Refresh, feed loading and the reading view stay.
- **Chip row scrolling**: the chip row is now the first item of the story list. A horizontal drag that starts on the chips scrolls the chips on their own and never pages the home screen; a horizontal drag outside the chip row still pages as before, and a vertical drag that starts on the chips scrolls the story list.

### News and Messages pages
- **No vertical launcher gestures**: swipe up for the app drawer, swipe down for notifications, long press and double tap are off on the News and Messages pages only. They still work on normal home pages. Horizontal page swipes and list scrolling still work.

### Message centre
- **One switch**: "Show Messages on the home screen" and "Message centre" are merged into one Message centre switch that reads messages and shows the Messages page. The "Side of the home screen" row stays. The Messages page is hidden while the switch is off.
- **Existing messages**: the message list now loads the on-phone archive (recent 48 hours) and the active notifications when the listener connects or the page opens, and the listener is asked to rebind when the switch is turned on with access granted. Messages that arrived before are picked up where the platform allows it.
- **Clear off state**: when the Message centre is off or notification access is missing, the page says exactly what is off and offers buttons to turn it on and open the permission page.
- **No duplicate apps**: "Which apps to include" merges rows with the same visible app name (Samsung and Google "Messages" are one row); the switch applies to both packages.
- **Tests**: added tests for the notification parse path and the merged app rows.

### Integrations and settings icons
- **Proper icons**: Integrations and App rules have their own icons (`ic_integrations`, `ic_app_rules`); Simple mode, Advanced, Adaptive icons and the free resize action no longer use the grey square placeholder. Switch, slider, list and integration rows now always show an icon, and the Integrations rows show their own (Messages, Smart home, Live cards).

### Updates
- **Automatic update checks**: the Check for updates page has a new setting: Off, Every day, Every week or Every month (default Off). One inexact repeating alarm asks the existing GitHub Releases check on that period, with no wake lock and no polling. A newer build is only saved to the existing update cache and announced with a notification that opens the update page when tapped. It never downloads or installs by itself. The settings update card picks up the background result because it reads the same cache.

### Tests
- Added and updated tests for label auto-fit, News image resolution (Guardian-style page, srcset, data-src, relative URLs), removed News search, chip row touch handling, the Notification parse path, merged included-app rows and the single Message centre switch, auto update intervals and settings, and the settings icon audit.

versionCode: 43
build: 43

## [2.0.28] - 2026-12-26

Slingshot 2.0.28 is one bundled release built on 2.0.27. It fixes the two issues Mango filed from his Samsung SM-S918B phone test (issues #9 and #10 in the bug report repo). Launcher database schema is still 39. The slingshot backup format is still 1.

### News panel
- **Smooth scrolling**: the News and Messages pages now lock the drag direction on touch. A vertical drag belongs to the story list and scrolls from the first card to the last. A horizontal drag changes the page. The home page pager no longer starts a page drag on a vertical move, so the list stops cleanly at the top and bottom.
- **Back swipe**: a horizontal swipe anywhere on the News page, including over a story card, returns to the home page. A swipe from the left or right screen edge changes the page like the home screen instead of opening the news panel or the side drawer again. The home screen long press, double tap and options popup no longer run on the News or Messages pages. A tap on a story card still opens the story.
- **Tighter look**: one clear header (News, the privacy line and Refresh), a rounded search box with a leading search icon and an evenly spaced filter chip row, and matching 20 dp side margins on the header, search box, chips and cards. Story cards have even padding, rounded corners and consistent type sizes. The duplicate big "News" heading in the list is gone; the list shows only the active source name. The list ends above the dock and search bar on the home page, so the last card is never cut off behind them.
- News still loads feed text without JavaScript, and only feed addresses leave the phone.

### Main settings
- **Update banner**: when the shared update check finds a newer release than the installed build, the main Slingshot settings page shows an update card under the search box and above Appearance and home screen. It names the new version and build, has a button that uses the existing download and install flow (with progress and install permission handling), and opens the update page when the card is tapped. When this build is current, nothing is shown.
- **Shared check result**: the update check now saves its last result for the installed build for 6 hours. The settings banner reuses that result and only asks GitHub when it is missing, old or saved for another build. The update page still refreshes on open and saves the result for the banner. A release with no build number, or an installed build the check cannot name, never shows the banner.

### Tests
- Added tests for the drag direction lock, the edge and news swipe controllers skipping the News and Messages pages, the home touch listener skipping those pages, the one-header News layout and dock clearance, the update banner policy, the shared cached update check and banner placement.

versionCode: 42
build: 42

## [2.0.27] - 2026-12-26

Slingshot 2.0.27 is one bundled release built on 2.0.26. It fixes the three issues Mango filed from his Samsung SM-S918B phone test (issues #6, #7 and #8 in the bug report repo). Launcher database schema is still 39. The slingshot backup format is still 1.

### Home screen settings
- **Show feed removed**: the Feed section, the Show feed switch and the feed provider row are gone from Home screen settings. Nothing reads the old `enable_feed` setting any more. The old feed overlay is off, and the Open feed gesture action does nothing.
- **Feed search entry removed**: Slingshot settings search no longer offers the old Show feed entry.

### Integrations and predictions
- **News moved**: the News row is no longer its own row on the main Slingshot settings list. It now sits at the top of Integrations and predictions, with the same "News panel is on/off · News panel, sources, opening gesture and reader" line. The main Integrations and predictions description now lists News first: "News, Messages, Smart home, Live cards, predictions and app rules".
- **Same side options for News and Messages**: both settings pages have the same "Show News on the home screen" / "Show Messages on the home screen" switch and the same "Side of the home screen" row with Left and Right choices. News and Messages can sit on opposite sides (the default: Messages left, News right) or both on the left or both on the right. The default home page stays on the same page when a panel moves, and the current page moves to the new panel position. The opening gesture setting still works and the gesture rows stay.

### News panel
- **Scroll fix**: vertical swipes on the News and Messages home pages no longer open the app drawer or trigger a home swipe. The launcher's vertical swipe controllers skip touches on those pages, so the news list scrolls to the last story with the dock in place. Horizontal page swipes and the news opening gesture on normal home pages stay the same.
- **Images fix**: Google News RSS items have no image field, and their links go to a Google News page whose og:image is only the Google News logo, so every Top stories card showed "No image". The news panel now resolves each Google News link to the publisher article first (the public article parameters on the Google News page plus the public batchexecute endpoint, no JavaScript and no account), then reads og:image, twitter:image and JSON-LD from the publisher page. Other feeds still use the feed image field and fall back to the article og:image when the field has no usable URL.
- **Image URL and download fixes**: protocol-relative (`//`) and relative feed image addresses are made absolute. Image downloads use a browser user agent and follow redirects by hand up to 4 hops. Old cache files are refreshed once to fill their missing images. If a source still has no image after this (for example a story whose page has no og:image, blocks page fetches, or a login wall), the card keeps "No image".

### Tests
- Updated unit tests for the moved News row, the removed feed setting, the shared side options and wording, and the overlay page touch check.
- Added tests for Google News link detection, article parameter parsing, the batchexecute request and response, image enrichment through the resolver, protocol-relative and relative feed image URLs, and the one-time refresh of old cache files without checked images.

versionCode: 41
build: 41

## [2.0.26] - 2026-12-26

Slingshot 2.0.26 is one bundled release built on 2.0.25. The bug-capture token is no longer built into the APK. The debug settings now have a token field. Paste the token there once on the phone. The debug APK holds no token, and the CI upload check still uses the repository secret in CI only. Launcher database schema is still 39. The slingshot backup format is still 1.

### Security
- **No token in the APK**: `build.gradle` no longer reads `SLINGSHOT_BUG_REPORT_TOKEN` or `SLINGSHOT_BUG_REPORT_REPO` and no longer puts either value in BuildConfig. No bug-report secret is read at build time. A CI step checks the generated debug BuildConfig for the token field and scans every entry of the built debug APK. The build fails if the token string appears in the APK or the field is in BuildConfig. The git history check stays.
- **Token typed by hand in debug settings**: on a debug build only, Slingshot settings → Advanced → Debug → Floating bug button has a "Bug upload token" field. Paste the token and tap Save token. The token is kept in private SharedPreferences on this phone only. It is not in Slingshot backups, not in Android backups and not in logs. After saving, the field shows a masked value (••••••••) with a Clear token button. The real value is never shown again.
- **No token still works**: with no saved token the BUG button still saves the capture. The app writes the capture to `Downloads/slingshot-bug-report.txt`, shows a plain message in the debug settings and in the note sheet that no token is set yet, and does not crash.
- **Same upload path**: when a token is saved, upload still sends the screenshot to the GitHub attachment store, creates the issue in dirtymangotini-byte/slingshot-bug-reports with the screenshot inline, and falls back to the repo file link and then to Downloads. The CI bug-upload check still uses the repository secret values in CI; they never reach the APK. Feedback is unchanged.

### Tests
- Updated unit tests for the manual token store, the masked value, backup exclusion, the build with no token fields, the APK token scan step and the no-token fallback messages.

versionCode: 40
build: 40

## [2.0.25] - 2026-12-26

Slingshot 2.0.25 is one bundled release built on 2.0.24. It fixes a security problem. The debug APK holds the bug-report token, and the 2.0.24 APK was committed to the `android-latest` branch. GitHub secret scanning found the token in that commit and revoked it. Version 2.0.25 removes all Slingshot APK files from git history, stops the release workflow from committing APKs, and builds with a new fine-grained bug-report token from the repository secrets. Launcher database schema is still 39. The slingshot backup format is still 1. Nothing changes in release builds: the BUG button, the accessibility service, the note sheet and the upload stay debug-only.

### Security
- **APKs removed from git history**: the old `android-latest` commit held `slingshot-2.0.24-debug.apk` and `slingshot-latest-debug.apk`, which contained the revoked token. The branch now points to a text-only commit. A CI step checks all git history and fails if any `slingshot-*.apk` file is present.
- **android-latest holds text only**: the release workflow writes only `version.txt` to the `android-latest` branch. `version.txt` gives the version, build number, APK name and the GitHub Release asset URL: `https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v<version>/slingshot-<version>-debug.apk`. Release APKs stay only as GitHub Release assets.
- **Update check**: the in-app update checker reads GitHub Releases (`/releases/latest`) and downloads the release asset. It does not use the `android-latest` branch. The README and CI docs now say this too.
- **New token**: the workflow reads the new `SLINGSHOT_BUG_REPORT_TOKEN` secret. The old 2.0.24 token is dead. The BUG upload code, the screenshot upload, the Downloads fallback and the CI bug-upload check stay the same.

### Tests
- Added a workflow check that fails if a Slingshot APK is in git history, and a unit test that checks the `android-latest` step writes text only and gives the release asset URL.

versionCode: 39
build: 39

## [2.0.24] - 2026-12-26

Slingshot 2.0.24 is one bundled release built on 2.0.23. It bakes the debug bug-capture upload into the debug APK. Version 2.0.23 was built before the bug-report secrets existed, so its included BUG button saved captures to Downloads only. Launcher database schema is still 39. The slingshot backup format is still 1. Nothing changes in release builds: the BUG button, the accessibility service, the note sheet and the upload are debug-only and use `BuildConfig.DEBUG` guards.

### Fixed
- **Bug capture upload is now in the shipped debug APK**: the debug build reads `SLINGSHOT_BUG_REPORT_TOKEN` and `SLINGSHOT_BUG_REPORT_REPO` from the repository secrets through the build workflow. The Gradle build fails loudly in CI when either secret is missing, for example at the start of `.github/workflows/slingshot-build-release.yml` or when Gradle configures the build. The release build type sets both fields to empty strings, so no token goes into a release APK. A new unit test runs in CI and checks that the generated debug BuildConfig values match the secrets and that `DebugBugUploader.canUpload()` is on. A workflow step also reads the generated debug `BuildConfig.java` and checks both fields without printing values.
- **Screenshot in the issue**: when a capture saves, the app uploads the screenshot with the GitHub user-attachments endpoint (the same endpoint as `gh --attach`) and creates the issue in `dirtymangotini-byte/slingshot-bug-reports` through the GitHub REST API. The issue body shows the screenshot inline with `![Screenshot](...)` and keeps the note, time, phone, app version and on-phone file path. If the attachment upload fails, the app tries the repository contents upload and links the file. If the issue still cannot be created, the capture stays on the phone.
- **No crash and local fallback**: with no network, no token or a failed upload, the BUG button does not crash. The capture stays in the saved list and the list is written to `Downloads/slingshot-bug-report.txt` (or the app files when Downloads is not available). Feedback Send is unchanged.

### Tests
- Added and updated unit tests for the upload config checks, repo format checks, attachment query, screenshot markdown in the issue body, the Downloads fallback file name, debug-only guards, the CI secret checks in Gradle, workflow and script, and the CI BuildConfig test. Added `scripts/ci-bug-upload-check.sh`: the workflow runs it with the real secrets to upload a small PNG, create an issue in the bug report repo with the screenshot link, check the body, close the issue and print only the issue URL, never the token.

## [2.0.23] - 2026-12-26

Slingshot 2.0.23 is one bundled release built on 2.0.22. It fixes typing in feedback, makes app drawer rows and columns separate and live, replaces the old Lawnchair suggestion path with one usage source, removes prediction explanation text, adds custom app drawer tabs, adds an on-phone Message Centre archive, and adds a debug-only floating bug button. Launcher database schema is still 39. The slingshot backup format is still 1. Drawer tabs are in `slingshot_drawer_tabs.xml` and go into launcher backups. The message archive (`slingshot_message_stash.xml`) and bug captures (`slingshot_bug_captures.xml`) stay only on the phone and are not in backups. Archive retention is in `slingshot_integrations.xml` and is backed up.

### Fixed
- **Feedback typing freeze**: the note field froze because each keystroke recomputed the full issue preview, including a very large crash log, on the main thread in the compose state. The preview copy is now capped at 1,200 characters with a clear marker, and the preview is remembered so it is not rebuilt on every recomposition. The full crash log still goes into the issue text. Typing uses the new `FeedbackInput` helpers. A new test types into the note field one key at a time and checks the capped preview.
- **App drawer rows and columns**: the drawer grid setting did not apply because columns were clamped by the home grid sizing helper and rows only changed a cell height multiplier that was clamped again. The new `DrawerGridPolicy` gives the drawer its own columns (3 to 10) and rows (3 to 8), separate from the home grid. Row count now sets the real cell height from the available drawer height. Columns are saved in `slingshot_prefs` (`drawer_columns`) and rows in launcher preferences (`pref_drawerGridRows`); both are in launcher backups. Changes reload the grid live, and pinch in the drawer uses the same policy.
- **Main CI failure**: runs 51967995769 and 51971519658 failed in 2.0.22 and were already fixed on main by merged PR #30 and PR #31. Main run 51974125182 passed and shipped 2.0.22. This release keeps that fix.

### New
- **Single usage source for suggestions**: the old Lawnchair / Android prediction path (predictor, prediction engine, prediction store, manager, modes, ranker and persisted predicted containers) is deleted. `UsageStore` is the only source for Most used and Predicted rows. Old preference keys and the old suggestion row are gone. The count in Most used and in Predictions now comes from the same stored launches.
- **No explanation text under predictions**: predicted apps no longer show "You open this at ..." or "Based on your recent use" under the icon. Learned predictions return an empty reason; rule pins keep their own short rule label.
- **Custom app drawer tabs**: in App Drawer settings you can add, rename, move up or down, and delete tabs. You can assign apps to one or more tabs and pick the default tab (All or a custom tab). Tabs appear in a bar at the top of the app drawer and filter the app list. They are saved in `slingshot_drawer_tabs.xml` and included in launcher backups.
- **Message Centre on-phone archive (stash)**: every message the centre sees is kept in a local archive on the phone, even after the notification is cleared. The archive screen has search, retention choice (7 days, 30 days, 90 days, keep all; default 30 days), clear, and export to `Downloads/slingshot-message-archive.txt`. It has no network code and never leaves the phone on its own. It is excluded from launcher backups.
- **Debug-only floating bug button**: debug builds have a small floating BUG button above other apps through an accessibility overlay service. Tap it to take a screenshot and open a short note sheet; the item saves the note, screenshot, device info, app version and time. If a GitHub token is built in, items upload as issues to the bug report repo. With no token, items stay in a list screen and the list is also written to `Downloads/slingshot-bug-report.txt`. The button, service, activity, list and upload use `BuildConfig.DEBUG` guards and do nothing in release builds. Token and repo come from `SLINGSHOT_BUG_REPORT_TOKEN` and `SLINGSHOT_BUG_REPORT_REPO` GitHub Actions secrets, passed to BuildConfig fields. The floating service must be turned on once in Android accessibility settings.

### Tests
- Added and updated unit tests for feedback typing and capped preview, drawer grid policy and live/backup prefs, custom drawer tabs, message archive retention/search/export/privacy, debug-only bug capture policy/list/upload guards, one usage source, and removal of the old prediction path and explanation text.

## [2.0.22] - 2026-12-26

Slingshot 2.0.22 is one bundled release with four parts: news images are fixed at the source, the dock search bar is back as a universal search bar, News and the Message Centre are normal home pages, and News, Messages and Settings have a new UI. Launcher database schema is still 39. The slingshot backup format is still 1. The dock search bar show switch and width are kept in the launcher preferences, so they survive backup and restore. News and Message Centre page show switches are kept in `slingshot_home_pages.xml`, and both pages default to shown.

### Fixed
- **News images**: the real cause was the default Google News feed. It has no feed image fields, so every story had no image. Feed parsing now uses this exact order: `media:content`, `media:thumbnail`, `enclosure`, then the item `image` field. A missing image is then read from the story page: `og:image`, then `twitter:image`, then a JSON-LD image. BBC (`media:thumbnail` and `og:image`) and The Guardian (`media:content` and `og:image`) now give images for their stories. A story with no image keeps a real placeholder tile.
- **Dock search bar**: it was hidden because the old code tied it to the workspace search bar position, which is off by default. The dock bar now has its own switch, on by default, and its own width setting (60% to 100%). It keeps the dock layout and works in light and dark themes. Tap opens universal search for apps, contacts, settings, web suggestions and the message centre.

### New
- **Extra home pages**: News and the Message Centre are full pages in the normal home pager. Swipe left past the last home page for News; swipe right before the first home page for messages. Page dots include them, edit mode can move them with the other pages, and each can be hidden or shown in its settings. Gestures and shortcuts jump straight to the page. Each page keeps its own scroll position and state.
- **News UI**: header with topic and source, a large lead card with a wide image, then cards with a fixed-aspect image, a two-line headline, source and age. One type scale and rounded corners.
- **Message centre UI**: rows grouped by app with a small app header, avatar or initial, sender, one-line preview, time on the right, unread dot and a light divider. The app filter strip has icons. Quick reply opens in a rounded sheet with clear buttons and canned replies.
- **Settings UI**: every row now gets an icon from the shared vector set, with a title, a helpful subtitle and its current value. Order, search and Simple mode stay the same.

### Tests
- Added unit tests for real BBC and saved BBC/Guardian samples, the feed image field order, page Open Graph, Twitter and JSON-LD images, page image enrichment failures, the extra home pages, dock search bar settings and settings icons.

## [2.0.21] - 2026-12-26

Slingshot 2.0.21 is one bundled release with an in-app feedback screen, built like the error logging system. It uses the same on-device crash file and the same debug-only direct upload path as crash reports. Launcher database schema is still 39 (no change). The slingshot backup format is still 1; feedback history and the debug switch are on-phone data in `slingshot_feedback.xml`, which is not part of launcher backups. There is no account and no server. Nothing is sent until you press Send, and the only network use is the send action.

### New
- **Feedback entry**: a Feedback row in Settings → About, and a Feedback result in settings search. It opens a short screen that starts with: "Tell me what is wrong or what you want. Nothing is sent until you press Send."
- **Feedback form**: a message box, a Bug / Idea / Other category picker, an optional reply note for GitHub, and two checkboxes that are on by default and can be turned off: include app version and phone model, and include the last crash log if there is one. A preview block shows exactly what goes into the issue, including the crash text when included. The screen states that the app list, messages, Wi-Fi or Bluetooth names, and location are never included.
- **Sending**: Send opens a GitHub issue on `dirtymangotini-byte/slingshot-launcher` with a short title (`[Feedback] ` plus category and the first few words) and the message and details pre-filled in the URL. You see the issue and press Submit. If a browser cannot open, the feedback text is saved to `Downloads/slingshot-feedback.txt` (or the app files when Downloads is not available) and the screen shows where it is. Debug builds also have a switch for the direct upload path used by crash reports; release builds do not show it.
- **History**: the last 10 feedback items stay on the phone with date, category, message and whether they were sent, plus a Clear button. No network use except the send action.
- **Tests and compatibility**: new unit tests cover the issue title, body and URL, the include checkboxes, no personal data in the payload, the empty message case, history storage and the debug-only guard.

## [2.0.20] - 2026-12-26

Slingshot 2.0.20 is one bundled release with the message centre: WhatsApp, Telegram, Signal, SMS and other included apps in one place, with quick reply, snooze, mute, a permission page, a home screen gesture, a shortcut and an optional unread badge. Launcher database schema is still 39 (no change). The slingshot backup format is still 1; snooze, mute, included apps, canned replies and badge settings are kept in `slingshot_integrations.xml`, which goes into launcher backups, and older backups load with defaults. Message text stays in memory only and is never saved or backed up. There is no account, no server, and nothing leaves the phone.

### New
- **Permission page**: a plain-language page explains notification access (to read messages) and optional contacts (only to show a name and picture for a phone number), what is off and what it means, and what stays on the phone. A large button opens the Android notification access screen; the page checks again when you come back. Contacts is asked only when you tap its button.
- **Message centre**: one list for WhatsApp, WhatsApp Business, Telegram, Telegram X, Signal, Messenger, SMS and MMS, Google Messages, Viber, Discord, Slack and any app you add. Each row shows the app icon, sender name or number, picture when there is one, message text, time and an unread mark. Conversations are grouped and newest first, with an All filter, a filter per app and search by sender or text on the phone. Empty states use plain words.
- **Quick reply**: reply from inside the launcher through the app's own notification reply action. It shows a small text box, Send and editable canned replies. After a reply it marks the message read through the app's mark-as-read action, or cancels the notification when the app allows that. If an app does not allow reply, the row says so and offers Open in app.
- **Snooze and mute**: snooze a conversation or a whole app for 15 minutes, 1 hour, tonight, tomorrow morning or a chosen time. Snoozed items leave the list, come back when the time ends, and the snooze count shows. Mute a conversation or an app with Undo. Default snooze time is a setting.
- **Entry points**: Gestures → any slot now offers **Open message centre**, with plain help text and all older choices kept. Long-press the home screen → **Message centre shortcut** places a normal shortcut. The optional **Unread badge on the home screen** shows a small count at the top right and opens the message centre on tap.
- **Settings area**: Message centre has its own short settings page: on/off and status, permission page link, which apps to include with Add an app, canned replies, default snooze time, home badge switch, mute list, and a plain privacy note.
- **Low power**: the message centre works only from the notification listener and one AlarmManager alarm at the next snooze end (`setAndAllowWhileIdle`, so Android sleep mode can move it). There is no polling, no wake lock, and no extra broadcast listener for predictions. When the feature is off, the list is cleared and nothing is kept in memory.
- **Tests and compatibility**: new unit tests cover notification parsing and app detection, grouping, app filters and search, snooze times and codec, snooze and mute leaving and returning, canned replies, permission states, mark-as-read action choice, low-power source rules, gesture and shortcut entry points, settings content, and backup inclusion.

## [2.0.19] - 2026-12-26

Slingshot 2.0.19 is one bundled release with custom prediction rules, a low-power event-driven prediction runtime, and Most used / Predicted apps widgets. Launcher database schema is still 39 (no change): custom rules use a new on-demand table created with `CREATE TABLE IF NOT EXISTS`. The slingshot backup format is still 1; `prediction_rules.json` keeps version 1 and adds an `automationRules` array that older builds ignore, while older backups load with no custom rules. Nothing leaves the phone and no network is used by rules or widgets.

### New
- **Custom prediction rules with real conditions**: App rules now use a builder. Each rule has an optional name, one or more conditions that must all match, and an action: put a list of apps at the top of predictions, or hide an app or app set from predictions. Conditions cover time ranges (one or more, including across midnight), days with Weekdays / Weekends / Every day quick picks, Wi-Fi (a named network with current and seen-before picker, any Wi-Fi, or mobile data instead of Wi-Fi), Bluetooth (a named device with current and paired picker, any Bluetooth audio, or nothing connected), charging and battery (charging, not charging, below or above a percentage, battery saver), audio (headphones or earbuds, media playing), ringer and Do Not Disturb, activity (walking, running, driving, still; permission asked in plain words, off by default), screen (just unlocked, on), after an app, calendar event in progress (permission asked in plain words, off by default), place, and rotation. Each rule shows as one plain sentence with an on/off switch, Edit, Test now, Delete and Up/Down priority order; the first matching rule wins. Test now says if the rule matches and why. Prediction data shows the rule that is matching now. Back up and restore carries the rules with the other launcher backups.
- **Most used apps and Predicted apps widgets**: both appear in the widget picker. They read the on-phone usage data and prediction rules, respect hide rules, custom rules and manual overrides, and follow the light and dark theme. Widget options choose 2 apps (2 × 1), 4 apps (2 × 2) or 8 apps (4 × 2). Grid settings are stored in `slingshot_app_widgets.xml`, which is backed up with the other Slingshot settings. The widgets have no timed update period; they refresh on the same events as predictions.

### Low power
- Rules and widgets use event-driven updates only: Wi-Fi and Bluetooth connect/disconnect, screen on/off, unlock, charging and battery, headset, power save, configuration changes and app launches. Time window edges use one one-shot AlarmManager alarm at the next edge. There are no wake locks, no continuous location tracking and no polling. Updates are debounced (1.2 s, 5 s in battery saver). When no rule is on and no prediction widget exists, the runtime removes its receivers, alarm and sensors. Activity recognition uses motion sensor events only while an activity condition is on and permitted.
- **Tests and compatibility**: new unit tests cover every condition type, all-match rules, Wi-Fi plus Bluetooth together, first-match priority and reordering, suggest and hide actions, test explanations, plain sentences, cross-midnight time edges, backup round trip and old-backup compatibility, the low-power listen/debounce policy, signal needs, widget grid sizes, and widget settings backup inclusion.

## [2.0.18] - 2026-12-26

Slingshot 2.0.18 is one bundled release with five changes from Mango's phone testing and requests: an icon group long-press crash fix, a swipe-right-from-first-page news gesture, better BBC News and Guardian story fetching with a feed summary fallback, shorter settings areas with sub-screens, and debug-only automatic crash uploads. Launcher database schema is 39 (no change). The slingshot backup format is still 1; older backups load with defaults for the new setting, and older builds ignore the new key. No new data is collected in release builds.

### Fixed
- **Icon group long-press crash**: long-pressing an app tile, missing app tile or "more" tile inside an icon group called the long-click method on the tile itself and recursed until a StackOverflowError. Tiles now ask the group view to run its workspace long-click action once, so the group editor or drag flow opens without recursion. A unit test fails on the old self-invoking pattern.
- **BBC News and Guardian stories**: article pages now load with a normal phone browser user agent, HTML accept headers, language and consent headers, and redirects with cookies. The reader also reads the article body, JSON-LD text and Open Graph description stand-in. When the body still cannot be read, the story view shows the feed summary instead of an empty page, keeps **Open in browser**, and uses plain wording. Verified with a live BBC News saved sample and a saved Guardian sample.
- **Debug-only crash upload**: debug builds have Advanced → Debug → **Upload crash reports automatically** (on by default). On the next app start with a network, the existing crash report text is sent once as plain text; the crash file stays on the phone and nothing is sent when the switch is off. Every part is guarded by `BuildConfig.DEBUG`; release builds have no switch, no upload and no change to Your data.

### New
- **Swipe right on the first home page for news**: **Opening gesture** now offers **Swipe right on the first home page** as the mirror of the last-page left swipe. It triggers on the first page only, claims the touch at the touch slop, and uses the same 44 dp forgiving travel. All older gesture choices stay and last-page swipe remains the default.
- **Shorter settings page**: the main Slingshot settings page now has ten short area rows with an icon, one plain description and a key value where useful: Appearance and home screen, Dock and drawer, Folders, Widgets, Gestures and inputs, News, Integrations and predictions, Backup and your data, Advanced and About. Each opens its own small sub-screen; search still finds every setting across all sub-screens, Simple mode still works and no setting behaviour or default changed.
- **Tests and compatibility**: new tests cover the icon group recursion guard, the first-page news gesture, browser fetch headers, BBC and Guardian saved samples, Open Graph stand-in text, the feed summary fallback, the settings area order and search, and the debug crash upload guards and switch. `docs/slingshot-extra-settings.schema.json` adds `first_page_swipe` to `news_open_gesture` and lists `debug_crash_upload` / `debug_crash_uploaded_hash` under `slingshot_perf` (debug builds only).

## [2.0.17] - 2026-12-26

Slingshot 2.0.17 is one bundled release with two news changes from Mango: a much wider list of working news sources, and a first-use Add news source page like Smart Launcher's. Local only: no account, no ads, no trackers, no analytics, no new permissions. Launcher database schema is 39 (no change). The slingshot backup format is still 1; older backups load with defaults for the new settings, and older builds ignore the new fields.

### New
- **More news sources**: 160 public RSS and Atom sources, grouped into **News, Technology, Games, Entertainment, Sports, Science, Business, Health**. The list covers UK news (BBC News topics and BBC Sport, The Guardian topics and Culture, Sky News and Sky Sports, The Independent, Financial Times, The Telegraph, The Times, Daily Mail, iNews, Metro, Evening Standard, The Economist), world news (Reuters, Associated Press, Al Jazeera, CNN, The New York Times, The Washington Post, NPR, Deutsche Welle, France 24, Euronews, ABC News Australia), tech (The Verge, Ars Technica, Wired, TechCrunch, Engadget, Hacker News, 9to5Google, Android Authority, Android Police, XDA Developers, Tom's Hardware, The Register, MIT Technology Review), gaming (Eurogamer, Rock Paper Shotgun, PC Gamer, IGN, Polygon, Kotaku, GamesRadar+, VGC, Nintendo Life, Push Square), sport (BBC Sport, ESPN, Sky Sports football, cricket and F1, The Athletic, Autosport, Motorsport.com, Formula 1, ESPNcricinfo), business (Bloomberg, CNBC, MarketWatch, Bank of England, This is Money, MoneySavingExpert), science and health (Nature, New Scientist, ScienceDaily, BBC Science Focus, NHS England, Medical Xpress, Space.com, NASA), entertainment (Variety, The Hollywood Reporter, Deadline, Rolling Stone, Pitchfork, Empire, NME), and local UK news (Londonist, MyLondon, BBC regional feeds, Liverpool FC, Arsenal, Manchester United, Chelsea, Tottenham Hotspur). Every bundled address was checked on 2026-12-26 with the app user agent: it returned HTTP 200 and at least one item. Blocked or closed sites (for example The Times, AP, CNN, ESPN, Nature, Nintendo Life and the football clubs) use their Google News site feed and the name says **via Google News**.
- **Add news source page**: The first news panel open shows **Add news source**, and News panel settings has **Add news source** to open it again. It has a language selector (EN-GB / EN-US), a search box across all sources, a sideways **Most popular** row of source cards with a coloured monogram, name, topic and + button, and collapsible topic groups. The whole list is bundled, so the page works offline in light and dark themes.
- **Choose and remove sources**: A **+** adds a source; a **tick** shows it is already on. Tap the tick (or the source) to remove it. Google News top stories and topics plus BBC News, The Guardian, Sky News and Reuters stay on by default, as before; the other built-in sources start off. News panel settings keeps a plain list of the sources that are on, grouped by topic, with switches and **Remove** for your own feed URLs. **+ Add source** is also in the news panel chip row.
- **Gzip feeds**: Feed loading now decompresses gzip and deflate responses. The Independent feeds always send gzip, so they load too.
- **Tests and compatibility**: New unit tests cover the source list (unique ids and URLs, every topic filled, requested outlets, marks and contrast, Most popular, search, language edition), gzip decoding, the Add news source page and settings links, old and new source data, and the new schema keys. `docs/slingshot-extra-settings.schema.json` lists `news_added_sources`, `news_source_picker_seen` and `news_language`. No new permissions and no change to download limits or refresh timing.

## [2.0.16] - 2026-12-26

Slingshot 2.0.16 is one bundled release with five changes from Mango's Galaxy S23 Ultra test: a reordered settings page, a folder background colour setting, a choice of news panel opening gestures, story images with an offline cache, and native story text for sites that need JavaScript. Local only: no account, no ads, no trackers, no analytics, no new permissions. Launcher database schema is 39 (no change). The slingshot backup format version is still 1; older backups load with defaults for new settings, and older builds ignore the new fields.

### New
- **Settings page order**: rows now follow a stable order: Icon style, Home screen, Page effects, Dock, App drawer, Folders, Gestures, News, Integrations, Backup and your data, Help, Simple mode / Performance, then What's new, Check updates and About. The Simple mode group and its filtering still work, and every row stays searchable. No setting was removed or renamed.
- **Folder background colour**: Folders → **Folder background colour** follows the app theme by default, with a dark neutral (never white) in the dark theme including the dark schedule. Pick a custom colour and set the background opacity and preview opacity. Long press a folder → Customize to override the colour for one folder; **Use folder setting** keeps the global default. The label colour is chosen from the background so text stays readable on light, dark and coloured folders.
- **News panel opening gesture**: News panel → **Opening gesture** offers swipe left on the last home page (default), swipe in from the left edge (wider 40 dp start zone, shorter 36 dp trigger), swipe up or swipe down on an empty home area, double tap on an empty home area, or long press on an empty home area. The left swipe now claims the touch at the touch slop, so it opens on the first try, and it also works when the swipe starts part-way in from the edge.
- **Story images with offline cache**: Every news row and the story view show the story image, with a plain **No image** placeholder when there is none or it cannot load. Images are saved in the app's `news_images` folder and read from that file offline. Clear cache also clears saved images.
- **Story text without JavaScript**: The story view now opens on extracted article text by default. It reads the page's readable content, uses JSON-LD `articleBody` data when the page body is built by scripts, and falls back to the feed's full story content (`content:encoded` / Atom `content`) when the feed provides it. JavaScript stays off and no site scripts run. **Open in browser** stays in the top bar, and when the full text cannot be fetched the view says so plainly and offers Try again and Open in browser.
- **Tests and backup compatibility**: new unit tests cover the settings order, folder colour default/opacity/contrast, gesture choices and controller changes, feed full content, JSON-LD and feed fallbacks, image cache names and placeholder, and loading 2.0.15 saved stories and cache files that have no new field. `docs/slingshot-extra-settings.schema.json` lists the new news gesture key. No new permissions.

### Fixed
- **Left swipe on the last home page**: the news swipe used to lose the gesture to workspace paging unless one fast move passed a 72 dp threshold, and it ignored touches that started within 24 dp of the edge. It now claims a left swipe at the touch slop on the last page, uses a 44 dp trigger, and accepts starts anywhere, including near the edge.
- **Folder background no longer white in dark theme**: the folder colour check now follows the same dark state as the app theme (manual, system and dark schedule) and replaces a light fallback with a dark neutral when dark is active.

## [2.0.15] - 2026-12-26

Slingshot 2.0.15 is a bundled release with free placement, search actions, security fixes, faster return-home, backup preview, Simple mode and plain help pages. Local only: no account, no ads, no trackers, no analytics, no new permissions. Launcher database schema is 39 (no change in this release).

### New
- **Free placement (optional, off by default)**: Home screen → Widgets → **Free placement** and **Alignment guides**. Icons, folders, groups, widgets and stacks can sit at page-relative positions and sizes. Guides snap to edges, centres and equal gaps. Long-press **Resize icon** and **Free size** in the icon group editor resize an item when the mode is on. Limits: home pages only, widgets move but do not free-resize, overlaps are not resolved, and the mode was not checked on a phone by the maker. Details: `docs/FREE_PLACEMENT.md`.
- **Drawer search actions**: type `message <contact>` to open the SMS composer, `play <query>` to play through your music app, or `call <contact>` to call or open the dialer. Dock search bar settings has switches for each action and plain limits. Limits: contacts use already-granted permission and never prompt; call uses the dialer unless call permission is already held; music depends on the installed app. No new permissions.
- **Security fixes**: Nova backup import rejects XML external entities and caps input; app updates must come from this app's GitHub releases over HTTPS, use a fixed name and match the published SHA-256; backup ZIPs have entry, size, path and symlink limits; update progress is delivered on the main thread. Full status: `docs/CODE_REVIEW.md`.
- **Faster return-home**: a new timing log line (`SlingshotPerf: launch_to_usable_ms=…`) records cold start and warm resume to the first usable frame. A debug-build row in Slingshot settings shows the last resume time and fixture state. The drawer pre-inflates only when it first opens, resume work is deferred to the first drawn frame and a duplicate theme loop was removed. **Performance mode** (in Slingshot settings) turns off launcher state animations and forces Simple page and drawer effects. Honest limit: resume timings were not measured on a real phone before/after; only the emulator CI logs and the debug row are available.
- **Backup preview and round-trip fixes**: before a restore, Slingshot now lists what the backup contains (pages, items, folders, icon groups, widget stacks and pages, shortcuts, free-placed items, prediction rules, settings, wallpaper) and what it will replace. Unknown or unreadable counts say so. Backups now also include the 2.0.15 settings files and the other Slingshot settings files that were missing before. Still not round-tripping, on purpose: learned usage data, saved article text and the crash notification flag stay on the phone; widget host data and live-wallpaper source are not backed up; widgets may need re-opening after restore. The new JVM test checks codecs and an in-memory layout fixture field by field, not Android's staged file-swap restore on a device.
- **Simple mode**: a switch at the top of Slingshot settings. When on, advanced rows (free placement, prediction rules and data, integration details, drawer effects) are hidden and settings search drops those results. Core rows stay, and saved choices return when it is turned off.
- **Help and privacy pages**: **Switching from Nova** explains in plain words what imports from a `.novabackup`, what does not, and what to set by hand. **Your data** lists permissions and features, what each touches, what stays on the phone, and states plainly: no account, no ads, no trackers, no analytics. **Gesture help for Samsung, OnePlus and Xiaomi** explains Home, Back and Recent apps limits and which parts a launcher cannot fix.
- **Smoke test**: the emulator CI test now opens every Slingshot settings screen, settings search, the news panel, an open folder, the icon group dialog and the icon group app picker, and fails on a crash or an empty screen. It first turns on a 320-app synthetic drawer fixture. Checklist: `docs/CI_LAUNCH_TEST.md`.
- **Tests and docs**: the local unit suite has 336 tests with 0 failures. `docs/NOVA_GAP_LIST.md`, `docs/LAUNCHER_RESEARCH.md`, `docs/CODE_REVIEW.md`, `docs/CI_LAUNCH_TEST.md` and the new extra settings schema document this release. Honest limit: the emulator smoke test runs on API 35; Android 17-specific behaviour and gesture limits still need Mango's Galaxy S23 Ultra check.

### Fixed
- **Icon group dialog and picker crashes**: the icon group editor added its scroll view twice and crashed with `The specified child already has a parent`; the duplicate add is removed. The view-based Slingshot dialogs now use the platform `AlertDialog.Builder` with the launcher's platform Material theme. The earlier AppCompat theme wrapper still resolved zero dialog attributes on the API 35 emulator and crashed the icon group picker. The smoke script also now runs every settings screen (the loop had stopped after the first one) and types a search query that returns a result only from search.

## [2.0.14] - 2026-12-26

Slingshot 2.0.14 adds three widget and stack actions: **popup widgets**, **drag widgets into and out of a stack**, and **drag an icon group into a stack**. Local only: no account, no ads, no analytics, no new permissions.

### New
- **Popup widgets**: long-press an app icon on the home screen or dock and choose **Popup widget**. If the app has no widget, the row stays in the menu, disabled, and says **No widget for this app**. A live widget shows in a popup at its real size, with scrolling and taps going to the widget. The host view and widget id are released when the popup closes, and a widget already on a page is not touched. Search word: "popup widget". Limits: home and dock only; with several widgets the first one listed is shown; a widget that needs a setup screen is refused with a plain message and must be added from the widget picker.
- **Drag a widget into and out of a widget stack**: long-press a widget on a page and drag it onto a stack. The same cell drop outline used for icon drags shows over the stack, and the widget becomes a new stack page. In the stack editor choose **Drag out current page**, then long-press the stack and drag the page to an empty home cell to make it a normal widget again. A drop on an occupied cell or a cancelled drag leaves the stack unchanged. Limits: a one-page stack keeps its last page, and pages that need setup or are icon groups cannot be dragged out. Search words: "widget", "stack".
- **Drag an icon group into a widget stack**: in edit mode, drag an icon group onto a stack. It becomes a group page and reuses its group row, like the existing icon group pages. A normal long press on a group still opens the group editor. Search words: "icon group", "stack".
- **Backup and schema**: a stack with a dragged widget or icon group page round-trips through `.slingshotbackup` (`launcher.db` plus readable `widget_stacks.json`, now version 2, which still reads version 1). Launcher database schema is 38 with a compatible `downgrade_to_37` entry; stack tables did not change.
- **Docs and tests**: `docs/LAUNCHER_RESEARCH.md` and `docs/NOVA_GAP_LIST.md` mark all three built with their limits. Unit tests cover stack page insert, remove and move (widget in, widget out, group in), backup round trip, popup lifecycle (host view released and widget id deleted on close) and the menu and settings search strings.

## [2.0.13] - 2026-12-26

Slingshot 2.0.13 is the "small wins" patch: six small, independent settings that other launchers already have. Local only: no account, no ads, no analytics, no new permissions. All six start off; turn on only what you want. Each is in settings search and in the backup.

### New
- **Pure black dark theme (AMOLED)**: Icon style -> Theme -> **Pure black dark theme**. In dark theme, settings, sheets, panels, the app drawer, the drawer header, the bottom sheet and folders use true #000000 instead of dark grey, and the status bar and navigation bar areas stay black. Light theme does not change. A custom folder colour still wins. Search word: "pure black".
- **Ultra immersive**: Gestures and inputs -> **Ultra immersive**. Hides the status bar and navigation bar while on the home screen, with transient swipe reveal. Both bars return as soon as an app or a panel opens. The summary line says gestures can be harder to use with it on: the first swipe may only show the bars again. Search word: "immersive".
- **Dark theme schedule**: Icon style -> Theme -> **Dark theme schedule**. Pick **Follow system** (uses the Android 12+ system dark theme switch) or a **Time window** with start and end time pickers, default **20:00 to 07:00**. A window that starts later than it ends wraps past midnight (20:00 to 07:00 is dark from 20:00 to 06:59). Manual Light or Dark still wins. Stored in `slingshot_small_wins.xml`, in `.slingshotbackup` as the readable `small_wins.json`, and listed in `docs/slingshot-settings.schema.json`. Search word: "dark theme schedule".
- **Swipe up on a folder**: Folders -> **Swipe up on a folder**. Swipe up on a folder icon opens the folder as a full-screen grid; swipe down on that open folder closes it. A normal tap still opens the small popup, so the popup stays the default. A folder in cover mode keeps its own swipe-up action. Search word: "swipe up on a folder".
- **Face-down screen off**: Gestures and inputs -> **Face-down screen off**. The proximity sensor turns the screen off when the phone is face down on a flat surface while Slingshot is the visible app on the home screen. No permission is added. If the phone has no proximity sensor, the row is disabled and says "Unavailable: no proximity sensor on this phone". Limits: the screen-off call uses the existing Sleep action method (root, accessibility or device admin), so without one of those set up the Sleep helper is shown or the screen stays on; it does not act in other apps or on the lock screen. Search word: "face down".
- **Drawer letter index**: App drawer -> Advanced -> **Drawer letter index**. An A to Z plus # index runs down the right edge of the vertical app drawer. Tap or drag a letter to jump to the first app in that letter. It shows only when the drawer is a flat vertical list sorted by name with at least 20 items, and is hidden in sections/pages grouping, paged drawer mode and the flower grid. Search word: "letter index".
- **Docs**: `docs/NOVA_GAP_LIST.md` and `docs/RIVAL_FEATURES.md` mark all six as built, with the limits written honestly, plus the new settings schema file `docs/slingshot-settings.schema.json`.
- **Tests**: unit tests for the schedule window (normal window, past midnight, equal times), effective theme choice, letter index section mapping and show rules, face-down helpers, settings JSON round trip, backup and schema coverage, and settings search rows.

## [2.0.12] - 2026-12-26

Slingshot 2.0.12 adds an in-panel article view and **reading mode** to the news panel. Stories no longer have to leave Slingshot. Local only: no account, no ads, no analytics, and no new permission.

### New
- **In-panel article view**: tapping a story opens it inside the news panel (full-height view in the panel) instead of the browser. The top shows the story title and source, a back button returns to the same scroll position in the feed, and a loading progress bar shows while the page loads. The normal view uses a WebView with JavaScript off, third-party cookies off, file access off and mixed content blocked, so no ad or tracker script runs. If a page needs JavaScript to show any text, the panel does not show a blank page; it offers **Open in browser**.
- **Reading mode**: a **Reader mode** toggle in the article view strips navigation, sidebars and scripts and keeps the headline, byline, date, body text and images in one column. It follows the app theme (light and dark) and a **Reader font size** setting (Small, Normal, Large) that is saved on the phone and also available in News panel settings. If extraction finds too little text, the panel says **Reader mode is not available for this page** and keeps the normal view.
- **Honest states and offline saved stories**: a failed page shows the reason, **Try again** and **Open in browser**. A saved story keeps its last good reader text on the phone only, so it opens without a connection (with a saved-copy note, Try again and Open in browser). Unsaved stories never store article text. Saving a story from the panel saves its reader text if it was already read; unsaving removes the stored text.
- **Control and cleanup**: new **Open stories in Slingshot** switch in News panel settings, on by default. Turn it off and tapping a story opens the browser as before. New **Clear saved article text** button next to the saved stories controls removes every stored reader text. Settings search now finds **Reading mode**, **Open stories in Slingshot**, **Clear saved article text** and **Reader font size**.
- **Docs**: `docs/LAUNCHER_RESEARCH.md` news reading item now notes Smart Launcher 6.6 reading mode, what Slingshot 2.0.12 does, and the limits: no JavaScript, and reader extraction can fail on script-only pages.
- **Tests**: unit tests for reader extraction on a normal article fixture, a script-only page and a page with no article; reader font size preference; the Open stories in Slingshot setting path; failure and retry states; saved extract round trip; and settings search rows.

## [2.0.11] - 2026-12-26

Slingshot 2.0.11 makes the app drawer's **Most used** and **Predicted** rows explainable and controllable. Nothing leaves the phone, there are no accounts or analytics, and no new Android permission is added.

### New
- **Prediction data screen** (Slingshot settings → App drawer → Prediction data, also linked from the **Prediction data** link on the Predicted row): shows, in plain words, launch counts per app biggest first with the last launch time; usual hours, days of week and learned places for each app; learned places (home, work, other); and what signal is on right now — **Usage only**, **Usage plus time**, **Usage plus place** — with location permission, Android location setting and Android Usage Access state. When a signal is off it says why instead of showing empty data as learned.
- **Delete and reset**: **Delete history** for one app, **Delete all learned data** (rules stay), and **Reset predictions to empty** (removes learned data and all app rules). Each shows a confirmation that says what it removes. The screen states: never collected — no accounts, no contacts, no content; nothing leaves the phone.
- **App rules screen** (Slingshot settings → App drawer → App rules): **Always show app**, **Never suggest app**, **Pin app to a place** (home or work), and **Pin app to a time window** with a simple day picker and 30-minute start/end buttons (default weekday mornings 07:00 to 09:00). Rules can be switched off and deleted. Enabled rules apply in addition to the learned model and take priority when they disagree: **Never suggest always wins over Always show**, and conflicting rules show a short warning instead of being hidden.
- **Reason on every Predicted item**: one short line under the icon (never over it), for example `Pinned: weekday mornings`, `Pinned: always`, `Pinned: at home`, `You open this at 08:00` or `Based on your recent use`.
- **Storage and backup**: rules live in the launcher database in the new `prediction_rules` table (app, rule type, place, days, start/end minute, enabled), schema 37 with a non-destructive upgrade. `.slingshotbackup` gains a readable `prediction_rules.json` entry that restore validates; older backups without it restore as before and have no rules. Learned prediction data (launch counts, launch times, learned places) stays on the phone and is **not** in the backup — the backup screen says so.
- **Settings search**: "Prediction data", "Predictions", "App rules", "Never suggest app" and "Always show app" with plain descriptions.
- **Docs**: `docs/PREDICTIONS.md` explains signals, rules and the priority order; `docs/LAUNCHER_RESEARCH.md` records what Nova, Smart Launcher and Pixel Launcher publicly show users about prediction data, with sources and limits.
- **Tests**: unit tests for rule priority (Never suggest beats Always show, place and time windows, disabled rules), learned summary, delete and reset paths, rules backup and restore including older backups without rules, and new settings search rows.

# Changelog

All notable changes to Slingshot are listed here, newest first.
This file is also the single source for the in-app **Settings → Slingshot settings → What's new** screen.

## [2.0.10] - 2026-12-25

Slingshot 2.0.10 adds **Integrations** in Slingshot settings: Messages, Smart home and Live cards. All three start off and use no cloud, no account and no branded widget. No new Android permission is added and none of these three uses the internet.

### New
- **Integrations settings and search**: a new **Integrations** group in Slingshot settings opens a screen with Messages, Smart home and Live cards. Each row has an on/off switch, whether its Android permission is granted, one sentence on why it is needed, and a button to the matching system screen. The group carries a **Your data** note. Messages, Smart home and Live cards are also searchable in settings search under the Integrations group. All three are off by default.
- **Messages card and panel**: turn Messages on and grant notification access. Slingshot reads notifications from messaging apps (known chat and SMS packages plus the Android message category) and groups them into unread conversations per app. A home screen **Messages card** (4 × 2, resizable) shows one row per conversation: sender initial, conversation name, app name, time, a snippet and the unread count when the app gives one. Tap a row to open the app or the exact conversation through the notification's content intent. **Open** opens an in-app Messages panel with inline quick reply where the notification provides a RemoteInput reply action; replies go through `RemoteInput.addResultsToIntent` and the notification's own action, never by typing into another app. Grouped summary notifications do not add a row or double count. A cancelled or dismissed notification removes its row. Each messaging app can be muted inside Slingshot (`Muted message apps`); a muted app's row is removed. If notification access is revoked while in use, the card and panel show a **Turn on message access** row that opens Android notification access settings. The conversation list is kept in memory only and is cleared by a launcher restart; no notification text is written to disk or backups. **Limit:** WhatsApp, Telegram, Signal and other chat apps have no public local chat API, so Slingshot reads notifications only, not chat history. Quick reply appears only when the notification itself offers a reply action, and some apps hide message text when notification previews are off.
- **Live cards panel**: a new home screen **Live cards** widget (4 × 2, resizable) flips between **Now playing**, **Next calendar event**, **Battery**, **Next alarm**, and optionally the **Messages** and **Smart home** pages. Each card can be turned on or off in the widget setup screen. Now playing reads the active `MediaSession` and offers play/pause and skip only when the session allows those actions. Calendar uses `READ_CALENDAR` only when you grant it (off by default; if not granted the card says calendar is off and does not query events). Battery and the next alarm need no permission. It reuses the existing Combo widget card layouts and calendar helpers. **Limit:** now playing needs notification access; the Live cards integration switch must be on or the pages show an off hint.
- **Smart home card (limited)**: on Android 11 and newer, with the Smart home integration on, the Smart home page lists installed apps that publish Android Home controls (`ControlsProviderService`) and has an **Open home controls** button that opens Android's own Home controls panel (with fallbacks to a provider app or Settings). On Android 10 and older the card shows **Not available on this Android version** instead of a broken card. **Limit:** the card cannot show or toggle devices itself. Android has no public API for a third-party launcher to read other apps' home controls; `ControlsProviderManager` is system-only and not in the public SDK. The actual toggles stay in Android's system panel, unlike Samsung One UI and Pixel Launcher which use that system panel as part of the OS.

### Rivals and limits (plain)
- **Messages:** Niagara Launcher has integrated notifications with reply from the home screen (Niagara Launcher site / Google Play). Smart Launcher 6 shows which apps have notifications but does not have a conversation card like this. Slingshot's card is app-agnostic and reads notifications only; it has no chat history and no local WhatsApp or Telegram API.
- **Live cards:** Smart Launcher 6 has built-in weather, photos, calendar, battery, music and notes widgets with widget stacks (Smart Launcher 6 Google Play listing). Niagara has a built-in calendar and weather widget and notification reply (Niagara Launcher site). Slingshot's Live cards panel covers media, calendar, battery, alarm, Messages and Smart home in one flip card; it needs notification access for media and calendar permission for the calendar card.
- **Smart home:** Samsung One UI and Pixel Launcher use Android's system Home controls panel. Slingshot opens that same panel and lists control apps, but does not copy the device toggles into its own card because Android does not allow it for a third-party launcher without system privileges.

### Tests
- New unit tests cover conversation grouping (summary notifications not double counted, summary-only ignored, duplicate notification id counted once, cancellation, mute, unread count only when the app gives one, app and category detection), RemoteInput reply construction and action selection plus a source check that replies use `RemoteInput.addResultsToIntent`, Smart home controls card mapping and the Android 10 and lower fallback, Live cards defaults and order, the calendar-permission-off path, alarm text, integration defaults off, and the Integrations settings rows in settings search, switch calls, system buttons and Your data note. They also check that the Messages prefs store contains no notification text and that the in-memory store writes no files.
- Full local unit test run: 237 tests, 0 failures. The API 35 emulator launch test now also opens Slingshot settings and checks that **Integrations** is present. These are JVM and emulator checks; the cards, notification access and quick reply were not tested on Mango's phone in this pass.

## [2.0.9] - 2026-12-25

Slingshot 2.0.9 fixes the icon group picker crash, fixes the news panel open path and failure messages, adds **Reset layout to default** and a **settings shortcut** on the home screen.

### Fixed
- **Icon group picker crash (`Resources$NotFoundException: Resource ID #0x0`)**: the picker and the other view-based Slingshot dialogs built `androidx.appcompat.app.AlertDialog.Builder(launcher)`. The launcher activity theme descends from the platform Material theme, not from an AppCompat theme, so the AppCompat `alertDialogTheme` and `alertDialogStyle` attributes resolved to `0`. `AlertController` then tried to inflate layout resource `0x0`. Every view-based Slingshot dialog now goes through `SlingshotDialogs.builder(context)`, which wraps the launcher context in `SlingshotDialogTheme` (a `Theme.AppCompat.Dialog.Alert` theme with both attributes set) and fails fast with a clear error if either attribute is missing. This covers the icon group picker, **Add to group**, the group **more apps** list, the icon group editor, the widget stack picker and editor, and the app Pause dialog. The folder edit screen is a Compose preferences screen, and folder rename is the inline name field in the folder, so neither uses `AlertDialog.Builder`. No new permissions.
- **News panel**: the settings screen now has an **Open news panel** row. It opens the panel directly and turns the panel on first if it was off (the panel is still off by default). Feed requests use the `Slingshot/2.0.9` user agent and follow redirects by hand up to four hops, including 307, 308 and cross-scheme redirects that `HttpURLConnection` can skip. A failed fetch now shows the failure detail beside the plain reason (for example "This feed could not be read (HTTP 403)" or "No internet connection (Unable to resolve host)") and still keeps saved headlines with **Try again**. Each failed or loaded fetch writes a line to logcat under the tag `SlingshotNews` with the source id, error kind, detail and URL. Feed failures are never swallowed without a message.
- **Live feed fixtures**: the unit tests now parse a real BBC News feed saved on 2026-12-25 and the broken fixture, through both the parser and the fetch-outcome path.

### New
- **Reset layout to default** (Slingshot settings → Backup and restore → **Reset layout to default**): the confirm dialog says exactly what is removed (all home screen pages and icons, dock icons, folders, icon groups and widget stacks on the home screen) and what is kept (backups and backup files, installed apps, import and export, and unrelated settings such as theme, gestures, news, search and icon style). Confirming clears the home screen and dock, page list, icon group rows and widget stack rows in every launcher database file, and returns the home grid, dock, icon and label sizes, folder grid and appearance and related layout preferences to their defaults. The launcher restarts after the reset.
- **Settings shortcut**: long press the home screen and pick **Settings shortcut** to place a normal 1x1 home item titled **Slingshot settings**. Tapping it opens Slingshot settings directly, not Android app info. It is a legacy shortcut row in `favorites` with an explicit `PreferenceActivity` deep-link intent and an icon blob, so it is saved in backups and restored with the other home screen items.

### Tests
- New unit tests cover the dialog theme guard (missing `alertDialogTheme` or `alertDialogStyle` fails), the `SlingshotDialogTheme` attributes, and a source check that no Slingshot dialog calls `AlertDialog.Builder(...)` directly. The icon group picker uses the themed helper. These are JVM tests; the dialog was not inflated on a device in this pass.
- News tests cover the live BBC fixture, the broken fixture with its detail, HTTP 403 detail, the user agent and the `SlingshotNews` log tag.
- Reset layout tests cover the reset key sets, the database tables, the kept preferences and the confirm dialog wording.
- Settings shortcut tests cover the legacy shortcut item type, the deep link and the home menu entry.
- Full local unit test run: 205 tests, 0 failures.

### Docs
- `docs/CRASH_LOG.md` records the icon group crash, cause, fix and tests.
- `docs/LAUNCHER_RESEARCH.md` adds the reset-layout and settings-shortcut rival check.

## [2.0.8] - 2026-12-25

Slingshot 2.0.8 fixes the dark theme folder popup, cracked folder and drawer labels, and adds Play Store search to the drawer search and provider setting.

### Fixed
- **White folder popup in dark theme**: importing a Nova backup stored Nova's default folder colour `-1` as a custom white colour. The folder card was then white while the title, app labels and **Edit name** hint used the dark theme light text colour, so they were unreadable. The Nova default is now treated as "no custom colour" and the folder card follows the dark or light Slingshot theme. The folder title, app labels, app pair labels, page dots and **Edit name** hint now use the folder background's contrasting text colour, and a custom folder background colour from the folder settings is still used. An explicit `#ffffffff` colour is kept, and the +N tile has a dark background under its white count.
- **Squished folder and drawer labels**: the drawer and folder grids now keep a minimum readable column width based on the icon and label size: 72 dp minimum in the drawer, and folder columns include icon, label and cell padding. A requested column count that is too high for the screen is reduced to the number that fits (drawer at least 3 columns, folder at least 2), so 7 columns on a phone become readable columns with full labels and ellipsis instead of 2-3 letters. Folder labels can use two lines, folder cell height has room for two lines plus a row gap, drawer cells reserve label height, box padding and row spacing, and the two-line label measurement uses the real icon size and padding. The pinch gesture uses the same column limit.
- **Play Store search**: the drawer search actions now always include a **Search on Play Store** row. It opens `market://search?c=apps&q=<query>` in `com.android.vending`, with a fallback to `https://play.google.com/store/search?c=apps&q=<query>` when the Play Store is not installed. **Play Store** is also a web/search provider choice in the drawer search and Slingshot dock search settings, so the default search action can be Play Store as well as Google. When Play Store is the selected provider, the separate Play Store row is not shown twice. Web search, files, apps, contacts and settings keep working as before.

### Tests
- New unit tests cover the drawer and folder column width rules, column clamping, row height rounding, two-line label height and the Play Store provider choice and URL. Nova import tests now expect the default folder colour to be unset and an explicit white colour to be kept.

## [2.0.7] - 2026-12-25

Slingshot 2.0.7 adds **home screen icon groups**, like Smart Launcher's Icon Groups, and icon groups as pages in a widget stack (Smart Launcher 6.6 build 032). It is ranked item 2 in `docs/LAUNCHER_RESEARCH.md`.

### New
- **Home screen icon groups**: a group is one home screen item (new favorites itemType `13`) that shows two or more apps as a small grid of icons inside the space of a normal cell. Each small icon launches its app on one tap; there is no folder to open first. A 1x1 group shows a 2x2 grid of four icons. A larger group shows more icons, up to a 3x3 grid of nine. Icons scale to the cell size. Edit mode still treats the group as one item. When there are more apps than slots, the last slot is a small **+N** tile that opens the remaining apps as a folder-like list.
- **Create**: long press an empty part of the home screen and pick **Icon group** (new item in the home screen menu). The app picker opens in multi-select; pick two or more apps and tap **Create**, and one group is placed in a free spot. Dragging an app icon onto another app icon on the home screen also makes a group of the two, with the same drag-and-drop flow as making a folder. Folders are unchanged: an app dropped on a folder still joins the folder, and a folder dropped on an app still makes a folder as before.
- **Edit**: long press a group to open its editor. Reorder apps with the up and down arrows, remove an app (removing below two apps turns the remaining app back into a single icon), add more apps, choose the grid size (Auto, 2x2 or 3x3 when the group is at least 2x2 cells), resize the group width and height, and delete the group. **Ungroup** puts each app back on its own free spot on the home screen. Long press an app and pick **Add to group** to add it to a group on the home screen.
- **Icon groups as widget stack pages**: a widget stack can hold an icon group as a page. The stack editor has **Add icon group**, and the **Widget stack** tab in the widget picker has an **Icon group** button. The stack's swipe paging and touch rules apply: a clear vertical swipe pages the stack and taps launch the small icons. The editor shows the group page like any other page.
- **Data and restore**: group apps are stored in the new `icon_group_apps` table (groupId, rank, component, label, state) and group rows in `icon_groups`; the grid size preference is stored in `favorites.options`. `widget_stack_pages` gains `kind` and `groupId` so a stack page can be an icon group. Database schema is now 36, with a non-destructive 35 to 36 upgrade; `res/raw/downgrade_schema.json` is now version 36 and drops the icon group tables when downgraded to 35. On restore, an app that is no longer installed stays in the group with its saved name and shows as a **labelled placeholder**; it never crashes. Older backups without icon group data still restore.
- **Backup**: `.slingshotbackup` carries the icon group rows in `backup.zip` (`launcher.db`), writes a readable `icon_groups.json` entry with group ids, title, grid size and ordered apps, and keeps icon group stack pages in `widget_stacks.json` with their kind and group id. Restore validates both entries when present.
- **Not in this patch**: the flower, honeycomb and arch container looks of Smart Launcher icon groups; apps and folders as pages (only icon groups are stack pages). Drag and drop inside an icon group is not added; the editor handles order, add and remove.

### Tests
- New unit tests cover the group model, grid sizes from 1x1 to 3x3, the more tile split, app order, add and remove, ungroup, persistence, backup codec round trip (including older/sparse/malformed files), missing app placeholder on restore, a stack with an icon group page, older stack backups without the new page fields, and the icon group table schema statements.
- The emulator launch test still runs on API 35 before publishing; it now also checks that the debug launcher database contains the `icon_group_apps` and `icon_groups` tables. Creating a group is not scripted in the launch test.

### Notes
- No other CODE_REVIEW finding is changed in this patch. Other ranked features are left for later patches.

## [2.0.6] - 2026-12-25

Slingshot 2.0.6 adds **widget stacks**: one home screen block that holds two or more real app widgets, like Smart Launcher's Widget Stacks. It is ranked item 1 in `docs/LAUNCHER_RESEARCH.md`.

### New
- **Widget stacks**: a stack is a home screen item (new favorites itemType `12`) sized like a normal widget block. Each page holds a real app widget bound through the launcher's own widget host. Swipe up or down on the stack to change pages (wrap-around), with dots at the bottom, a short settle animation, and a haptic tick on each page change if **Home screen → Widget stack haptics** is on (new setting, on by default, also in settings search). Pausing on a page keeps that widget on screen.
- **Picker with tabs**: the existing widget picker now has **Widgets** and **Widget stack** tabs. Picking **Widget stack** opens the same list in multi-select: tap two or more widgets and tap **Create stack (N)**, then one stack drops on the home screen. Picking a single widget in the **Widgets** tab still adds a single widget exactly as before.
- **Stack editor**: long press a stack to open its editor. Reorder pages, remove a page (a stack keeps at least one page; Delete stack removes it and its widgets), tap a page to show it and open its setup if needed, add another widget into the stack, and resize width and height (all pages follow). In edit mode a long press drags the stack like any widget. Resizing or a device profile change updates every page's widget size.
- **Add to stack from a single widget**: long press a single widget while a stack exists on the home screen to get **Add to stack** and **Move or resize**. Add to stack lists the stacks on the home screen and moves the widget into the chosen stack, reusing its widget id when possible so its state stays.
- **Touch rule** (documented in the code and the README): a mostly horizontal gesture always goes to the widget; a gesture that starts on a vertically scrollable widget child (list, scroll view) always goes to the widget; otherwise a clearly vertical swipe pages the stack. Taps and short moves always reach the widget, so buttons and sliders still work.
- **Data and restore**: stack pages are stored in the new `widget_stack_pages` table (stackId, rank, appWidgetId, provider, label, state) and the current page is stored in `favorites.options`. Database schema is now 35, with an upgrade step from 34 that keeps existing data; `res/raw/downgrade_schema.json` is now version 35 and drops the stack table when downgraded to 34 (this also fixes the code review flag that the schema file stopped at 32). Ghost-widget cleanup keeps widget ids owned by stack pages. `RestoreDbTask` resets restored stack pages so each page re-binds its widget when the provider is installed; a missing provider shows a labelled **Widget not available** placeholder while the rest of the stack keeps working.
- **Backup**: `.slingshotbackup` carries the stack rows in `backup.zip` (`launcher.db`), and now also writes a readable `widget_stacks.json` entry with stack ids, current page, page order, widget ids, providers, labels and state. Restore validates that entry when present; older backups without it restore as before.
- **Not in this patch**: apps and folders as stack pages (Smart Launcher icon groups). Widget stacks hold app widgets only in 2.0.6.

### Tests
- New unit tests cover the stack model, page order and wrap-around, move/add/remove, repository persistence, backup codec round trip (including older/sparse/malformed files), missing widget provider placeholders, restored pages that need binding, the touch/gesture rule and swipe release decisions, plus the stack table schema statements.
- The emulator launch test still runs on API 35 before publishing; it now also checks that the debug launcher database contains the `widget_stack_pages` table. A stack drop is not scripted in the launch test.

### Notes
- No other CODE_REVIEW finding is changed in this patch beyond the `downgrade_schema.json` version fix that the stack table needs.

## [2.0.5] - 2026-12-25

Slingshot 2.0.5 fixes two crashes from the Galaxy S23 Ultra (Android 17) report on 2.0.3: the settings search crash and the news panel crash on duplicate stories. It also adds clear news empty and error states with a retry, and fixes the Combo widget showing the wrong card when some cards are off.

### Fixed
- **Settings search crash (`Resources$NotFoundException: String resource ID #0x0`)**: the search registry kept its 10 group names in `const val` fields. The Android Gradle Plugin 9 compile-time R class has value 0, so the compiler inlined 0 for every group name. Every search result asked for string resource 0 and the first one crashed. The group names are now plain values that load the real R id at runtime. Search results also skip a row whose title or group id is 0 or cannot be resolved, and a bad description becomes empty. The crash hit every search query, not one row: the first row (`slingshot_search_bar_position`) was the first to call `getString(0)`. All other `getString` calls added since 1.9.0 were checked; none has a 0 or an unchecked dynamic id.
- **News panel crash on duplicate stories**: a feed can repeat a story (the built-in BBC feed did on 2026-12-25). The panel used `link + title` as the list key, so Compose crashed with a duplicate-key error. Feed items and saved stories now keep one story per link, and the list key is the unique link. One bad item is skipped without losing the others. A feed with no usable items reports a broken feed instead of an empty panel.
- **News error and empty states**: when a source fails and there is no saved copy, the panel now shows the reason and a Try again button. An empty feed also shows a message and Try again. Saved headlines stay on screen when a later refresh fails. A non-2xx feed response is reported as a feed that could not be read, not as no internet.
- **Combo widget shows the wrong card when a card is off**: the card position was applied to a ViewFlipper that always holds all six cards, so after a card was turned off every flip showed the wrong child. The position is now mapped to the fixed child of the selected enabled card. This fixes the card-mapping part of M8 in `docs/CODE_REVIEW.md`; the resize-options part is still open.

### Tests
- Settings search tests reflect over the runtime `R.string` ids and check every registry title, description and group, plus every `R.string` reference in the settings screens, is non-zero and resolvable. A row with id 0 or an unknown id is skipped without calling `getString` with 0.
- News tests cover duplicate links and keys, one bad item among good items, a feed with no usable items, a successful fetch, a fresh cache, a forced fetch, a failed feed response with and without saved headlines, a timeout and a broken body.
- Combo stack tests cover the child mapping when cards are off.

### Notes
- No other CODE_REVIEW finding is fixed in this patch. H1, H2, M1, M2, M5, M6, M7, M9 and the rest are for later patches.

## [2.0.4] - 2026-12-25

Slingshot 2.0.4 adds a launch test on a real Android emulator before each release. A build that crashes on start no longer publishes. It also adds the app review and code review reports. No app feature changed.

### New
- **Launch test before publishing**: the release workflow starts an Android 15 (API 35) emulator on the CI runner, installs the debug APK, starts the launcher, waits, sends HOME, opens the app drawer with the launcher's normal ALL_APPS intent, and checks the process is alive, the launcher is in the foreground and there is no crash in logcat. The GitHub release and android-latest steps run only after this test passes. The 2.0.3 flower-grid startup crash would fail this test. Details in `docs/CI_LAUNCH_TEST.md`.
- **App review**: `docs/APP_REVIEW.md` walks every screen and flow with file and line references: what works, what looks unfinished, where Nova still differs, and crash or edge risks. It is a code review only; nothing was viewed on a device.
- **Code review**: `docs/CODE_REVIEW.md` lists defects by severity with file, line, why it is wrong and the smallest fix. Top findings: XML external entities in Nova import, update APK has no integrity check, update progress written from a background thread, unbounded ZIP/copy paths, newly added widgets lose the subgrid offset, stale downgrade schema, Combo widget shows the wrong card when a card is off, and news list duplicate keys.
- **Docs**: README links the new CI test and review docs.

### Notes
- The emulator test uses API 35 `google_apis` x86_64, the image the emulator action tests on free Ubuntu runners. The app still targets Android 17 (SDK 37.2). The test checks the startup path on API 35; it does not test Android 17-only behavior.
- No review finding is fixed in this patch. They are listed for the next patches.

## [2.0.3] - 2026-12-25

Slingshot 2.0.3 is a small patch that fixes the startup crash on the Galaxy S23 Ultra (Android 17). The launcher crashed while opening because the app drawer adapter used the flower grid layout manager before it was created. The normal grid was not changed.

### Fixed
- **Startup crash (app drawer adapter)**: `SlingshotAllAppsAdapter` set the flower grid columns in an overridden method that the parent constructor calls before the adapter's own fields exist. That threw a NullPointerException and the launcher could not start. The flower layout manager is now null-checked in that early call, created after the parent constructor, and given the drawer column count there. Later grid changes still update the flower columns. This was present from 1.9.0 on.
- **Other late-bound references checked**: the 1.9.0 to 2.0.2 additions were searched for constructor-time view or field use. No other case was found in that diff.
- **Tests**: new tests for the flower column count from the drawer columns (one extra icon per even row, at least 3 columns, normal grid count unchanged).

## [2.0.2] - 2026-12-25

Slingshot 2.0.2 is a small patch that fixes crash capture. On the Galaxy S23 Ultra (Android 17) the crash report of 2.0.0 and 2.0.1 never appeared because the handler was installed too late. Nothing else changed.

### Fixed
- **Crash capture starts before the app starts**: the crash handler is now installed in the Application's attachBaseContext, before Application.onCreate and every other part of the app, in every process. A crash in Application.onCreate or in startup code is caught now. The report handler from 2.0.1 is installed at the same point and kept.
- **Crash text in Downloads**: on a crash Slingshot writes slingshot-crash.txt to the public Downloads folder (MediaStore Downloads on Android 10 and newer) and to the app's own files. The text has the time, device model, Android version, app version and versionCode, process name, thread name and the full stack trace. Open it from the phone's Files app, no root needed.
- **Crash notification**: Slingshot posts "Slingshot crashed, tap to view the error". A tap opens a plain screen with the crash text, a Copy button and a Close button. On Android 13 and newer Slingshot asks once for the notification permission when the launcher starts, so the notification can show.
- **Static check of 1.9.0 to 2.0.1**: the new subgrid columns (schema 33 to 34), the new launch code and the new resources and classes were checked. No clear startup crash was found in that diff. Details are in `docs/CRASH_LOG.md`.
- **Tests**: new tests for the crash report text (file name, Downloads path, time, device, version, process, thread and full stack trace).

## [2.0.1] - 2026-12-25

Slingshot 2.0.1 is the first small patch after 2.0.0. Small improvements ship as patch versions in 0.0.1 steps from here on. It adds drag-to-category in the drawer, subgrid placement on the home screen and a universal dock search bar. Free, local, no account.

### New
- **Drag an app onto a category page tab or section header**: with App drawer -> Drawer grouping set to Sections by category or Category pages, long-press a category header or tab to turn on drag mode. Then long-press an app and drag it onto a tab or header. On drop the app moves to that category and the drawer refreshes. The choice is stored the same way as Edit categories, so it survives an app update. Long-press a header or tab again to leave drag mode. Edit categories keeps working as before.
- **Subgrid placement on the home screen**: Home screen -> Widgets -> Subgrid placement (off by default). When on, an icon or widget dropped in the second half of a cell sits one half-cell right or down. Nova's exact snap rule is not published, so Slingshot uses this rule: snap in the second half of the cell; the launcher still reserves the whole cell for overlap checks; at the right or bottom edge of the grid there is no room, so the offset stays 0. The offset is stored with the item (new favorites columns subgridX and subgridY, database schema 34 with a migration) and is kept in backups.
- **Universal dock search bar**: the dock search bar now opens Slingshot's own search instead of jumping to the Google app. Results: installed apps, contacts, files on the device (photos, videos and audio), Android settings shortcuts (Wi-Fi, Bluetooth, display and so on), calculator and unit answers, Play Store suggestions and web suggestions. A web suggestion opens the browser with the chosen provider, a Play Store suggestion opens the Play Store search page, a file opens the file and an app opens the app.
- **Dock search bar settings**: Slingshot settings -> Dock -> Search bar settings -> Dock search bar, and in settings search. Sources on or off: Apps, Contacts, Files, Settings shortcuts, Play Store suggestions, Web suggestions, Calculator and unit answers. Web search provider: Google, DuckDuckGo or Bing. A toggle keeps the old direct Google search.
- **Permissions**: Contacts and file permissions are asked only when you turn that source on. Nothing leaves the phone except the typed words sent to the web or Play Store suggestion service.
- **Defaults**: calculator and unit answers, settings shortcuts and Play Store suggestions are on by default. Contacts and files stay off until you turn them on and grant the permission.
- **Backup**: Slingshot backups also hold slingshot_subgrid.xml and slingshot_dock_search.xml.
- **Tests**: new tests for the category drop targets, subgrid snapping, the web provider choice and the Play Store suggestion parser.

### Ranked next (not in 2.0.1, plans in `docs/NOVA_GAP_LIST.md`)
1. Home screen Icon Groups (flower / honeycomb / arch containers).
2. Widget stacks that hold other apps' widgets.
3. Gestures inside other apps (optional accessibility service, off by default).
4. Reading mode in the news panel.
5. Search shortcuts beside the search bar.
6. Local card page like Nova Now.
7. More dock rows and columns.

## [2.0.0] - 2026-12-25

Slingshot 2.0.0 comes from the December 2026 launcher research across Nova 9, Smart Launcher 6.6, Lawnchair 16, Pixel Launcher, Niagara, Action Launcher and the open source launchers. It adds offline unit answers in search, saved stories in the news panel, and a backup that also holds Slingshot's own settings. All of it stays on the phone: no account, no server, no analytics.

### New
- **Unit conversion in search**: type a conversion in the app search bar and the answer appears in the calculator row, like "5 km to miles", "10 kg in lb", "100 f to c" or "1 gb = mb". It covers length, mass, volume, time, speed, data (binary multiples: 1 KB = 1024 B) and temperature. It runs fully offline and uses the same calculator setting; if the calculator answer is off, conversions are off too.
- **Saved stories in the news panel**: every story has a bookmark button. A new Saved chip at the start of the chip row shows your saved stories, newest first, up to 300. Saved stories stay in the news settings file on the phone, are not opened online, and Clear cache does not remove them.
- **Backup and restore now includes Slingshot's own settings**: app categories and the sort choice, news panel settings (sources and saved stories) and Combo widget stacks are added to the backup files and restored with the layout. Older backups without these files leave the current files in place.
- **Research docs**: new `docs/LAUNCHER_RESEARCH.md` with a source link for every claim, the date each source was read and a ranked build list; updated `docs/RIVAL_FEATURES.md` and `docs/NOVA_GAP_LIST.md`.

### Ranked next (not in 2.0.0, plans in `docs/NOVA_GAP_LIST.md`)
1. Drag an app to a category page or header.
2. Subgrid placement on the home screen (Nova style half-cell positions).
3. Home screen Icon Groups (flower / honeycomb containers).
4. Widget stacks that hold other apps' widgets.
5. Gestures inside other apps (optional accessibility service, off by default).
6. Reading mode in the news panel.
7. Search shortcuts beside the search bar.

### Notes
- Nothing new leaves the phone. A conversion and saved stories need no network. A backup file holds only the data named above.
- Unit tests added: 11 for unit conversion and 7 for saved stories.

## [1.9.0] - 2026-12-25

Slingshot 1.9.0 adds Smart Launcher style app categories and automatic sorting, and a flower grid for the app drawer. All of it runs on the phone: no account, no server and no app list shared.

### New
- **App categories**: every app gets one of 12 built-in categories (Communication, Media, Games, Tools, Shopping, News, Travel, Health, Finance, Food, Work, Other) or a category you add. The suggestion uses the Android app category and a built-in list of common packages; a category you pick by hand always wins and is kept when the app updates. Settings: Slingshot settings → App drawer → App categories and Edit categories.
- **Drawer grouping**: flat list (default, the same as before), sections by category (a header above each category), or category pages (a category bar at the top: All apps plus each category that has apps). Works with search, hidden apps, the most used and predicted rows, drawer folders and the drawer row count.
- **One sort order everywhere**: A to Z, most used, recently installed, recently used. The setting applies to the flat drawer, inside each category section and on a category page, and to the apps inside drawer folders.
- **Edit categories**: change any app's category by hand, set the category order with Up and Down, add your own category and remove it. Apps in a removed category go back to the suggested category.
- **Flower grid**: a packed honeycomb drawer layout next to the normal grid. Even rows hold one more icon than the drawer columns, odd rows shift by half a cell and hold one fewer, and rows overlap slightly. It has its own row count (3 to 10). Settings: App drawer → Flower grid and Flower grid rows.
- **Settings search**: App categories, Drawer grouping, Sort apps, Edit categories, Flower grid and Flower grid rows are all in settings search.
- **Docs**: `docs/RIVAL_FEATURES.md` and `docs/NOVA_GAP_LIST.md` cover categories, sorting and the flower grid, with Smart Launcher's own sources.

### Notes
- All category data is in one private SharedPreferences file on the phone. Nothing is sent to a server.
- Unit tests added: category suggestions (package list, Android category, package words, Other, hand choice), grouping order, overrides, user categories, removed categories, and the four sort orders with ties.

## [1.8.0] - 2026-12-25

Slingshot 1.8.0 adds the news panel, the Combo widget stack, and a full comparison with Nova Launcher and Smart Launcher 6.6.

### New
- **News panel (off by default)**: a page to the right of the home screen. Swipe the last home page left to open it, swipe in from the left screen edge as a second way in, or set the new "Open news panel" action on a gesture (or make it a shortcut icon from Gestures and inputs). It shows Google News RSS, UK edition (`hl=en-GB&gl=GB&ceid=GB:en`), for top stories, eight topics (World, UK, Business, Technology, Entertainment, Sport, Science, Health) and a keyword search. A short built-in list adds BBC News, The Guardian, Sky News and Reuters (via Google News), and any RSS or Atom feed can be added by URL. Each row shows the headline, its source and time, and a thumbnail when the feed has one; a tap opens the item in the browser.
- **News cache and offline handling**: headlines are saved in one small file per feed in the app's own files folder. Fetches run only while the panel is open (at the chosen interval: 5, 15, 30 or 60 minutes) or when Refresh is tapped. A missing network, a slow feed or a broken feed never crashes: the panel shows the last saved headlines with the time they were saved and a plain reason, plus Try again. The panel says that only the feed request leaves the phone.
- **News settings in one group** (Slingshot settings → News panel): show the news panel on or off, each source on or off, add a source by URL (name optional), refresh interval, clear cache with the saved feed count and size, and a privacy note. Settings search covers the new rows.
- **Combo widget (Smart Widget style stack)**: one resizable widget in the normal widget picker that stacks six cards in one home screen slot: clock (time and date), local weather (Open-Meteo free forecast from the last known coarse location, no account), news headline (the newest saved top story), next calendar event (next 7 days), battery level with charging state, and now playing (title and artist from media notifications). Flip by tapping the card, swiping it left or right, or with the small arrows; it wraps around the cards that are on. Several combo widgets can be added, each with its own cards and shown card.
- **Combo widget setup**: the add screen picks the cards in the stack and the card size (Small 2×2, Medium 4×2, Large 4×3). Calendar permission (`READ_CALENDAR`) is asked only when the calendar card is picked; notification access is only offered when the now playing card is picked; weather asks for location only through the launcher's existing location option and shows a hint when it is off. The widget refreshes on its 30-minute update period and redraws when new news or music arrives.
- **Comparison and gap list**: `docs/RIVAL_FEATURES.md` is now a full table (feature, Nova 8/9, Smart Launcher 6.6, Slingshot 1.8.0, decision, reason) for app categories and auto sorting, flower grid, adaptive and icon pack support, search, weather clock, notification badges, gesture anywhere, hide and blur apps, feed panel, widget stacks, quick lock, backup and restore, and more, with sources. `docs/NOVA_GAP_LIST.md` has the 1.8.0 section and what stays out with reasons.

### Notes
- The news panel is off until it is turned on in Slingshot settings → News panel. No account, no analytics, no tracking. Feed addresses and settings stay on the phone.
- Unit tests added: feed parsing from saved RSS (Google News UK style) and Atom samples, broken and empty feeds, HTML cleanup and entities, date formats; cache round trip, staleness, and the fallback that keeps saved headlines when a fetch fails; combo stack order, next/prev wrap, single-card and empty-card fallbacks, keys and sizes.

## [1.7.0] - 2026-12-25

Slingshot 1.7.0 fixes Nova import, adds an import log that Mango can copy, save or share, and adds a search box to the Slingshot settings list.

### New
- **Nova import log**: every import writes a log that shows the file opened (name, size, first bytes), the archive read with each entry name, size and compression, the SQLite version, schema version, every table and column with row counts, each setting key with its raw value marked decoded, unmapped or skipped, and any exception with its message and stack. The log never contains app names, icons, titles or other personal layout content. The app version, launcher database schema version and Android version are at the top.
- **Log on the import screen**: a "View import log" row on the import screen opens the log. After a failed import or restore the reason and the log show at once. Three buttons: Copy, Save .txt (file picker) and Share (Android share sheet, so the log can be pasted into a chat).
- **Settings search**: a search box at the top of the Slingshot settings list. Typing filters every setting by title and description across all Slingshot settings screens (Home screen, App drawer, Folders, Dock, Icon style, Gestures and inputs, Page effects, Backup and restore, About and updates). Each result shows the group it belongs to, and a tap opens that setting's screen. An empty query shows the normal single list.

### Fixed
- **Nova import file reading**: the backup is copied through `ContentResolver.openInputStream` first, with `openFileDescriptor` as a fallback, so a picker that cannot give a readable file descriptor no longer breaks the import. Streams are copied to a local temporary file before ZIP and database reading.
- **Nova backup layout and entry names**: `nova.xml` is preferred over the consent-only `com.teslacoilsw.launcher_preferences.xml`, in any archive order (Nova 8.9 backups contain both). `launcher.db` and other `.db` / `.xml` entry names are accepted, a raw SQLite database picked directly is accepted, and the `favorites` table is found by its columns if its name differs from `favorites`. Encrypted or unusually compressed entries, an XML file picked instead of the backup, and wrong or unknown files now fail with a clear reason and the log.
- **Nova import restore safety**: the result of `RestoreDbTask.performRestore` is checked and the restored database is verified before settings are applied. The previous launcher database file and grid settings are saved first and put back on failure, so a failed import leaves the current setup untouched. A failed import or restore shows the reason and the log instead of closing the screen.
- **Nova setting report**: unknown or unmapped Nova keys are listed in the log with their raw key and value.

### Notes
- The import log covers what Mango needs to debug a backup that cannot be uploaded: file and archive structure, database schema, setting keys and raw values, counts and exceptions. It does not include the layout content.
- Settings search reads the same titles, descriptions and screens as the settings list. No new top-level heading was added.

## [1.6.0] - 2026-12-25

Slingshot 1.6.0 adds two rows at the top of the app drawer: Most used and Predicted.

### New
- **Most used row**: sits at the top of the app drawer above the apps. It ranks apps by how often they are opened from the launcher on this phone, shows the top N apps in order, and uses the same icons and tap/long-press actions as the drawer. Hidden apps never appear.
- **Predicted row**: a separate row that puts the app you are most likely to want next first. It uses only local signals: recent launches with a time decay (score halves every 72 hours), the time of day, the day of the week, and the current learned place when location is on.
- **Learned places and optional location**: with location on, Slingshot groups app launches into places on the phone (for example home and work) and uses the current place as a signal. Location is off by default. The setting asks for the location permission itself. Turning location off removes saved coordinates. Nothing leaves the phone.
- **App drawer settings**: in the App drawer screen there is now a "Most used and predicted" group with one row per setting: Show most used apps, Apps in the most used row (1 to 8), Show predicted apps, Apps in the predicted row (1 to 8), Use location for predictions, and Reset usage data.
- **App drawer rules**: both rows sit above the apps, scroll with the drawer grid, are hidden while search results are shown, use the main drawer tab only, and skip hidden apps.
- **Unit tests**: ranking, count ties, the row limit, the time decay, time of day, day of week, learned Home and Work places, the current place signal, and hidden apps.

### Notes
- Launch counts come from apps opened through the launcher (home screen, dock, folders, app drawer). Apps opened from other places, such as Recents, are not counted.
- Usage data is stored in one private file on the phone: counts, recent launches (up to 400) and, only when location is on, where the launch happened.

## [1.5.0] - 2026-12-25

Slingshot 1.5.0 is a look-and-behaviour pass toward Nova, and it builds the last two open Nova look items.

### New
- **Immersive folder** (full screen): Folders settings → Folder style, Window or Immersive. Immersive opens the folder full screen with no rounded card and no folder name. The open and close animation still starts from the folder icon and reveals to the full screen. Nova `folder_window_config` style IMMERSIVE now sets it on import.
- **Home search bar position**: Home screen settings → Home search bar, Off, Top or Above the dock. Off is the new default, like Nova. Off removes the top search bar row and frees the first row for icons. The search bar style still comes from the dock search bar settings.
- **Splash screen**: deep navy Slingshot background with the Slingshot icon.

### Changed
- **Folder look**: default folder background opacity goes from 100% to 67%, close to Nova's Window folder (about 33% transparent).
- **Dock spacing**: default dock bottom space goes from 1.0 to 0.8, so the dock sits closer to the bottom edge.
- **App drawer**: fast scrollbar is off by default, like Nova. It can still be turned on in App drawer settings.
- **Long-press menu**: option rows and shortcut header go from 52 dp to 48 dp for tighter rows.
- **Settings list**: section headings from 48 dp to 36 dp, heading and description inset from 32 dp to 20 dp, group inset from 16 dp to 12 dp, row title from titleMedium to bodyLarge and description from bodyMedium to bodySmall. Same single list, same groups.
- **Nova feel notes**: new docs/NOVA_FEEL.md compares Nova 8/9 with Slingshot.

### Not built in this version
- Landscape lock, and drawer transparency (the Nova value format is still not verified from a backup sample).
- The Android-blocked items stay blocked: widget state, status bar hiding, kill-app on back, My Files picker.

## [1.4.0] - 2026-12-25

Slingshot 1.4.0 builds most of the open gap list: per-folder colour, folder sorting, a rotate gesture, and more layout settings.

### New
- **Per-folder colour**: each folder can have its own background colour. It applies to the folder icon and the opened folder. New "Folder colour" row in the folder Edit sheet. The choice is saved in a new `folderColor` folder database field. The database moves to schema version 33 with a working migration that keeps old folders.
- **Folder sorting**: sort each folder by Manual, Name A–Z or Name Z–A. New "Sort apps" row in the folder Edit sheet. Saved in a new `folderSort` folder database field. The sort is applied when the folder contents are read, so the folder icons and the open folder show the sorted order.
- **Two-finger rotate**: new gesture row "Rotate with two fingers" in Gestures and inputs. Turning two fingers 30 degrees runs the chosen action. A separate angle detector handles it; the touch is only taken after the turn passes the threshold.
- **Page indicator style**: choose Dots or Line in Dock settings. The new Line style draws a track with a moving thumb.
- **Dock side margins**: choose None, Small, Medium, Large or Extra large in Dock settings. The dock icons move in from the sides.
- **App drawer rows**: choose 3 to 8 rows in App drawer settings. The row count sets the cell height (5 rows = 100 %). It replaces the old "Row height" slider.
- **Drawer folder order**: new "Folders before apps" switch in App drawer settings. When off, drawers folders are placed after the apps.
- **Nova import**: `folder_colors`, `folder_sort`, `drawer_app_grid_rows`, `dock_width_margin`, `desktop_scroll_indicator` and `drawer_folders_before_apps` are now read from a Nova backup.

### Not built in this version
- Immersive folder skin: needs a new full-screen folder renderer and open/close animation; not built.
- Home search bar style and position: needs new search bar views and a new workspace layout; not built.
- Landscape lock, and drawer transparency (the Nova value format is still not verified from a backup sample).
- The Android-blocked items stay blocked: widget state, status bar hiding, kill-app on back, My Files picker.

## [1.3.0] - 2026-12-25

Slingshot 1.3.0 adds assignable pinch gestures and imports more Nova settings. It also records the result of the 1.3.0 gap-list and rival review.

### New
- **Pinch gestures on the home screen**: two-finger pinch in and pinch out each run a chosen action. New "Pinch in with two fingers" and "Pinch out with two fingers" rows in Gestures and inputs. Pinch in shows the page overview by default; pinch out does nothing by default. New action "Show page overview".
- **Nova pinch gestures**: `gesture_pinch` and `gesture_pinch_out` are imported. Nova "Show previews" (page previews) now opens the page overview instead of the recent apps screen.
- **Nova night mode**: `night_mode` (AUTO, ALWAYS, NEVER) sets the Slingshot theme to follow the system, dark or light.
- **Nova screen orientation**: `screen_orientation` AUTO turns screen rotation on; PORTRAIT turns it off (portrait only). LANDSCAPE is reported as not applied because Slingshot has no landscape lock.
- **Multi-row dock** is confirmed as already in the base: Dock → Dock rows sets 1 or 2 rows, on top of dock pages.

### Not built in this version
- Per-folder colour, folder sorting, two-finger rotate, Immersive folder skin, page indicator style, home search bar style and position, dock side margins, app drawer grid rows, drawer transparency, drawer folder order. The reasons are in docs/NOVA_GAP_LIST.md.

### Changed
- Gestures and inputs now lists pinch in and pinch out after the two-finger swipes.

## [1.2.1] - 2026-12-24

Slingshot 1.2.1 cleans up the settings screen. Settings now opens straight into the one Slingshot settings list.

### Changed
- **One Slingshot settings list**: the settings screen opens on the Slingshot list (Home screen, App drawer, Folders, Dock, Icon style, Gestures and inputs, Page effects, Backup and restore, What's new, Check for updates, About). The separate "Slingshot settings" row and the old Lawnchair categories (General, Home screen, At a Glance, Dock, App drawer, Search bar) are gone.
- **Old settings folded in**: Home screen now holds At a Glance, screen rotation and fonts. Icon style holds Theme (theme, accent colour, colour style), Notification badges and the two-line drawer labels. Dock and App drawer hold their own search bar settings. App drawer keeps hidden apps, suggestions, background, grid and advanced settings. Each setting appears once.
- **Removed from settings**: the Lawnchair announcements and the red development-build banner. A debug build now shows one small plain line in About only.
- **Slingshot name everywhere**: the "set Lawnchair as your default launcher" hint and other visible "Lawnchair" text now say Slingshot. The About screen is Slingshot's own (version, build, What's new, Check for updates, licence) with a "Based on Lawnchair, Apache License 2.0" credit.
- **Removed leftovers**: the hidden "Live information" switch, the old Lawnchair About links, team and nightly update section.
- Old Lawnchair settings screens that are still linked from elsewhere in the app now open the matching Slingshot screen: General opens the Slingshot settings list, At a Glance opens Home screen, and the search settings open from Dock or App drawer.

### Still open
- Same items as 1.2.0: see docs/NOVA_GAP_LIST.md.

## [1.2.0] - 2026-12-24

Slingshot 1.2.0 makes the app feel like Nova Launcher to use. The settings list follows Nova's order and wording, the home screen and app menus follow Nova's layout, and the biggest open rival features are added.

### New
- **Nova-style settings list**: Home screen, App drawer, Folders, Dock, Icon style, Gestures and inputs, Page effects, About, plus a Backup and restore group with Backup and Import from Nova.
- **Icon style screen**: Icon theme (icon pack), Icon shape, Themed icons, Adaptive icon settings, and Home screen and App drawer groups with icon size and label size sliders and a label switch.
- **Page effects pickers**: choose the home screen transition and the app drawer scroll effect from a list instead of tapping to cycle.
- **Backup screen**: Back up to .slingshotbackup and Restore .slingshotbackup are on their own screen under Backup and restore.
- **Nova home screen menu**: long-press the desktop for Wallpaper, Widgets, Slingshot settings, Add page and Edit pages. Add page adds a new empty page and shows it. The old default menu order is moved to the new one once.
- **Nova app shortcut menu order**: App info, Edit, Uninstall, Remove, then the app's shortcuts and Widgets. "Customize" is now called "Edit".
- **Long-press on empty app drawer space**: opens a menu with Slingshot settings, Widgets and Wallpaper.
- **Pinch on the home screen**: pinch in with two fingers to show the page overview.
- **Pinch in the app drawer**: pinch in or out to change the drawer grid columns by one (3 to 10), with a toast.
- **Folder long-press menu**: Edit (rename and cover mode) and a new Folder style row that opens the Folders settings.
- **Use icon pack for all apps** (Lawnchair PR #7697): apps that an icon pack does not cover use the pack's icon for another activity of the same app, or the pack's iconback, iconmask and iconupon artwork. Toggle: Icon style → Adaptive icon settings.
- **Edge swipe gestures** (Lawnchair PR #7698): swipe in from the left or right edge to run a chosen action. New gesture rows in Gestures and inputs, plus a Side drawer action and side drawer width and letter strip settings.

### Changed
- **Gestures and inputs** now lists the left and right edge swipes and Side drawer settings.
- **App drawer touch**: pinch and empty-space long press work in the A-Z list.
- All data stays on the phone. Still no account, no cloud, no analytics and no ad SDK.

### Still open
- Multi-row dock, per-folder colour, two-finger rotate, assignable pinch actions, folder sorting in the folder menu, and the remaining Nova import items listed in docs/NOVA_GAP_LIST.md.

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
