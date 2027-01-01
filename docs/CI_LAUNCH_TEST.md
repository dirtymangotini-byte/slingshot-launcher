# CI launch and UI smoke test (2.0.38)

Slingshot 2.0.4 added a launch test that runs on an Android emulator in GitHub Actions **before**
the GitHub release is published and the `android-latest` branch is updated with text files only
(no APK). 2.0.15 expanded it into a UI smoke test: it opens every Slingshot settings screen, the
settings search, the news panel, an open folder, the icon group dialog and the icon group app
picker, and fails on a crash or an empty screen. 2.0.35 adds a feature journey that turns on every
optional home page and every feature switch through the real settings UI, then opens each page,
panel and dialog once. This is meant to catch the class of crash/blank screen Mango hit on his
phone (a screen that is reachable but crashes or renders nothing), not only a startup crash.

## How it runs

The workflow `.github/workflows/slingshot-build-release.yml` has these steps in order in the
`build-test-release` job:

1. Unit tests and debug APK build.
2. `Enable KVM for the Android emulator` — writes the standard udev rule so GitHub's hosted Linux
   runner exposes `/dev/kvm` to the emulator.
3. `Launch test on Android emulator (before publish)` — uses
   `reactivecircus/android-emulator-runner@v2` with:
   - `api-level: 35`
   - `target: google_apis`
   - `arch: x86_64`
   - `profile: pixel_6`
   - `ramsize: 2048M`, 2 cores
   - `-no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot`
   - the script `scripts/ci-launch-test.sh out/slingshot-2.0.38-debug.apk`
4. Upload emulator screenshots (`out/screenshots`) as the `slingshot-emulator-screenshots` artifact.
5. Publish GitHub release and update `android-latest` (text files only: `version.txt`, no APK). These steps have the default
   `if: success()`, so they only run when the emulator test step passes.

## Why API 35 and not 37.2

The app compiles and targets Android 17 (SDK 37.2), and a Google APIs x86_64 image for API 37.2
exists in Google's SDK repository (`system-images;android-37.2;google_apis;x86_64`). The emulator
runner and its own CI use API 35 google_apis x86_64 on `ubuntu-latest` as the stable image.
The 2.0.3 crash was in app code that runs on every API level (the parent constructor called an
overridden method before fields existed), so API 35 catches it. The test runs on API 35; it does
**not** test Android 17-only behavior. Moving the test to API 37.2 can be tried later if that
image boots reliably on the runner.

## What the script checks

`scripts/ci-launch-test.sh` uses the package `com.mangotini.slingshot.debug`. A screen passes
only when:

- the `Slingshot` process is still alive (`pidof`);
- logcat has no `FATAL EXCEPTION` with `Process: com.mangotini.slingshot.debug` and the crash
  buffer has no entry for the package;
- the foreground activity is the expected Slingshot component/package;
- a fresh `uiautomator dump` has at least one text or content-description node from the Slingshot
  package (**non-empty screen**), and where a screen has a stable plain label, that label is
  visible (with polling and scrolling);
- UI dumps are retried for up to about 15–20 seconds instead of a single short sleep.

Stages, in order:

1. **Install and setup**
   - Prints emulator Android version, SDK, model and CPU ABI.
   - Installs the debug APK.
   - Pre-grants `POST_NOTIFICATIONS` so the Android 13+ dialog does not cover the launcher.
   - Adds Slingshot as a HOME role holder, wakes the emulator and dismisses the keyguard.
   - Clears logcat so checks only look at this run.
2. **Cold start**
   - Starts `app.lawnchair.LawnchairLauncher`, waits, checks process, foreground, non-empty UI,
     no crash.
3. **HOME**
   - Sends `KEYCODE_HOME`, checks process/foreground/non-empty UI/no crash.
   - Checks the launcher database (main file plus WAL) contains `widget_stack_pages`,
     `icon_group_apps` and `icon_groups`.
4. **300+ app perf fixture and app drawer**
   - Sends the debug `perf_fixture` command (see contract below), requires the log marker
     `SlingshotSmoke: perf_fixture enabled count=320`.
   - Opens the standard `android.intent.action.ALL_APPS` intent, checks process/foreground/
     non-empty drawer/no crash and a `StateManager` `toState: AllApps` log line.
   - Looks for the text `Perf App` in the drawer (warning only if the fixture uses another label).
   - Runs `scripts/ci-perf-check.py` for cold start, return home, drawer open, tab switch, folder
     open and app launch timings, and prints them as `PERF` lines. Missing timing lines fail the
     check, so the timing check covers the emulator build.
   - Prints all `SlingshotPerf` `launch_to_usable_ms=` resume timing lines from logcat. Missing
     timing lines are a warning, not a hard failure, so the smoke test still covers older builds;
     the UI debug row and logcat hold the timings for the 300+ app fixture.
4. **Every Slingshot settings screen (deep links)**
   - Closes the previous settings activity first, then opens each route via
     `lawnchair://settings/<slug>` in
     `com.mangotini.slingshot.debug/app.lawnchair.ui.preferences.PreferenceActivity` and checks
     non-empty UI, an expected plain label where stable, process, foreground and no crash.
     Closing first is needed because Android can deliver a new deep link to the existing top
     `PreferenceActivity` instance and keep the old screen.

   | Slug | Expected visible text |
   | --- | --- |
   | `slingshot` | Integrations |
   | `slingshot-appearance` | Appearance |
   | `slingshot-dock-drawer` | Dock and drawer |
   | `slingshot-widgets` | Widgets |
   | `slingshot-integrations-predictions` | Predictions |
   | `slingshot-backup-data` | Backup and your data |
   | `slingshot-advanced` | Advanced |
   | `slingshot-about-area` | About |
   | `slingshot-simple-mode` | Simple mode |
   | `home-screen` | Home screen |
   | `app-drawer` | App drawer |
   | `folders` | Folder |
   | `dock` | Dock |
   | `gestures` | Gesture |
   | `about` | About |
   | `slingshot-icon-style` | Icon |
   | `slingshot-page-effects` | Page effects |
   | `slingshot-news` | News |
   | `slingshot-integrations` | Integrations |
   | `slingshot-message-centre` | Message centre |
   | `slingshot-feedback` | Feedback |
   | `slingshot-categories` | Categor |
   | `slingshot-dock-search` | Search |
   | `slingshot-backup` | Backup |
   | `slingshot-predictions` | Prediction |
   | `slingshot-rules` | First matching rule |
   | `slingshot-whats-new` | What |
   | `slingshot-update` | Update |
   | `slingshot-nova-help` | Switching from Nova |
   | `slingshot-your-data` | Your data |
   | `slingshot-oem-gestures` | Samsung |
   | `slingshot-extras` | Local Now page |
   | `slingshot-drawer-tabs` | App groups |
   | `slingshot-bug-captures` | Bug upload token |
   | `experimental-features` | Workspace |
   | `predictions` | Predictions |
   | `general` | Search settings |
   | `search` | Dock |
   | `quickstep` | Recents |
   | `backup-restore` | Create backup |
   | `smartspace` | Home screen |
   | `home-screen-popup-editor` | Preview |
   | `dock-search-provider` | App search |
   | `app-drawer-hidden-apps` | Calendar |
   | `app-drawer-folder` | Hide folder apps |
   | `general-themedicons` | Home screen |
   | `general-advanced-icons` | Always reload icons |
   | `general-icon-shape-creator` | Sliders |
   | `about-licenses` | Accompanist |

5. **Settings search**
   - Opens `slingshot`, finds the `EditText` search field with `uiautomator`, taps its centre,
     types `nova`, and requires the `Switching from Nova` result to render. Process, foreground
     and crash checks run again.
6. **Feature journey (`scripts/ci-feature-journey.py`)**
   - Runs after the deep-link/search stages and before the old debug-command stage, so the
     default-off switches are still off and can be turned on through the real settings UI.
   - Uses `uiautomator` XML bounds and taps (with waiting, scrolling, dialog detection and
     process/crash checks) to:
     - turn on **Message centre**, **News panel**, **Local Now page**, **Remember searches on
       this phone**, **Search shortcut chips**, **Home screen image stickers**, **Separate cover,
       inner and landscape layouts**, **Smart home**, **Live cards** and the **Message centre
       unread badge** through their real switches; default-on switches are toggled off and back
       on where safe;
     - open every optional home page by real swipes: Messages, Now and News;
     - open the standalone Message centre screen, its archive, its retention dialog, the test
       notification row, Snooze, Mute, the app filter and the Quick reply sheet; send a quick
       reply and require the debug reply action to receive it;
     - open the News source picker (language menu, topic, search), add source by URL validation,
       opening gesture, reader font size and refresh interval;
     - open the Extras centre page dialog options, export theme through DocumentsUI, import it and
       see the preview dialog, open the share theme, image sticker and share home picture pickers;
     - open the Message centre permission page from the real switch, open notification access
       settings, deny the optional contacts dialog and open the message centre settings;
     - open Message centre settings dialogs (side, add app, edit reply, add reply, default
       snooze, archive), Integrations switches and permission dialogs, dock search Contacts/Files
       permission dialogs, search action switches, web provider dialog,
       categories add/app picker/remove, drawer tabs add/assign/rename/remove, prediction data
       delete/reset dialogs and the rule builder create/test/edit/delete flow, page effects,
       dark theme schedule and time picker, simple mode, backup/restore/Nova pickers and reset
       layout dialog, feedback checkboxes, bug capture actions and accessibility settings, and
       the update screen;
     - check `pidof`, `FATAL EXCEPTION` for the package and the crash buffer after each small
       step; any crash, dead process, missing label, switch that did not change, picker or dialog
       that did not open, or missing test reply delivery fails the script and CI.
   - `MessageTestNotification.post()` adds a debug-only Reply action so the real Quick reply
     sheet can be opened and sent; release builds do not add it.
7. **Interactive UI surfaces**
   - Sends the debug commands `open_folder`, `open_icon_group_dialog`,
     `open_icon_group_picker` and `open_news`.
   - Requires each matching log marker, a non-empty UI dump from the Slingshot package, process
     alive, foreground in the package and no crash. After each it presses BACK/HOME.
8. **Final result**
   - Prints `SMOKE TEST RESULT: PASSED`, or `SMOKE TEST RESULT: FAILED` with the crash buffer and
     fatals and exits 1. Any failure stops the publish steps.

## Debug-only test contract

The smoke test uses a debug-only receiver and helper hooks. Release builds do not expose these
commands (the receiver checks `BuildConfig.DEBUG` and does nothing in release). They add no
permissions.

Receiver:

```
com.mangotini.slingshot.debug/app.lawnchair.slingshot.perf.SlingshotDebugReceiver
```

Broadcast form:

```bash
adb shell am broadcast -a app.lawnchair.slingshot.DEBUG --es command <command> \
  -n com.mangotini.slingshot.debug/app.lawnchair.slingshot.perf.SlingshotDebugReceiver
```

Commands and required log markers:

| Command | Effect | Marker required by the test |
| --- | --- | --- |
| `perf_fixture` | Adds 320 synthetic apps to the drawer fixture and logs the count | `SlingshotSmoke: perf_fixture enabled count=320` |
| `open_folder` | Opens a folder on the home screen | `SlingshotSmoke: open_folder shown` |
| `open_icon_group_dialog` | Opens the icon group dialog | `SlingshotSmoke: open_icon_group_dialog shown` |
| `open_icon_group_picker` | Opens the icon group app picker | `SlingshotSmoke: open_icon_group_picker shown` |
| `open_news` | Opens the news panel | `SlingshotSmoke: open_news shown` |
| `test_reply` | Logs a reply delivered from the debug test notification | `SlingshotSmoke: test_reply handled` |

Performance log lines use tag `SlingshotPerf` with the text
`launch_to_usable_ms=<number> cold=<true|false>`. The test prints them; it does not fail if they
are absent.

Settings deep links are `lawnchair://settings/<slug>` for the slugs in the table above, plus `slingshot-simple-mode`.
They are normal app deep links, not test-only shortcuts.

## Running the same script locally

With an Android emulator running and `adb` on PATH:

```bash
./gradlew assembleLawnWithQuickstepGithubDebug
bash scripts/ci-launch-test.sh build/outputs/apk/lawnWithQuickstepGithub/debug/Lawnchair.2.0.15.github.debug.apk
```

The APK is `com.mangotini.slingshot.debug`. The script uses that package name. It needs
`python3` on the host for XML UI checks and a device/emulator with `adb` and `uiautomator`.

## What this test does NOT cover

- A real phone or Android 17-only behavior (it runs on API 35 google_apis x86_64).
- Live news network content. The emulator may have no network; the news panel may show an error
  or empty-state message, but it must render UI text without crashing.
- Visual appearance, layout quality, touch gestures, drag-and-drop placement or animation smoothness.
- Backup/restore round-trip, OEM gesture behavior, free placement drag/resize and other feature
  behavior covered by unit tests and Mango's device checks.
- The perf fixture is synthetic in the launcher UI; it does not install 320 real APKs.
