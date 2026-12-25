# Crash log and how to send it

Slingshot 2.0.2 (versionCode 16) makes crash capture work for startup crashes.
Slingshot 2.0.3 (versionCode 17) fixes the startup crash that 2.0.2 captured on the phone.

## What happens on a crash

1. `SlingshotCrashCapture.install` runs in `LawnchairApp.attachBaseContext`, before
   `Application.onCreate` and before every other part of the app, in every process.
2. The existing report handler from 2.0.1 (`LawnchairBugReporter`, the crash share screen) is
   installed at the same point first, and is kept. The 2.0.2 handler runs first, then hands the
   crash to that report handler, then to the Android default handler, so the process still ends
   as Android expects.
3. The 2.0.2 handler writes the crash text to two places:
   - The app's own files: `files/crash/slingshot-crash.txt` (Android data folder, not public).
   - The public Downloads folder: `Download/slingshot-crash.txt` (MediaStore Downloads on
     Android 10 and newer, no permission needed). On Android 9 and older it writes the public
     folder directly with `WRITE_EXTERNAL_STORAGE` (declared for SDK 28 and below only).
4. It posts a notification: **"Slingshot crashed, tap to view the error"**. A tap opens
   `SlingshotCrashActivity`, a plain Android screen with the crash text, a **Copy crash text**
   button and a **Close** button. It uses no Compose, no preferences and no app theme, so it
   opens even when the launcher cannot start.
5. On Android 13 and newer the notification needs the notification permission. The launcher
   asks for it once when it starts (`POST_NOTIFICATIONS`, already declared in
   `AndroidManifest-common.xml`).

The text of `slingshot-crash.txt`:

```
Slingshot crash report
time: 2026-12-25 12:47:05.123 +0000
device: samsung SM-S918B
android: 17 (SDK 37)
app: Slingshot 2.0.2 (versionCode 16)
process: com.android.launcher3
thread: main

stack trace:
java.lang.RuntimeException: ...
	at ...
Caused by: ...
	at ...
```

## Static check of the diff from v1.9.0 to v2.0.1

Checked for a clear startup crash; no guesswork.

- **Room / database schema 33 to 34** (`DatabaseHelper.java`, `LauncherSettings.java`):
  `SCHEMA_VERSION` is 34. On upgrade from 33, `SUBGRID_X` and `SUBGRID_Y` are added with
  `addIntegerColumn(db, ..., 0)`; a new database gets both columns from `getColumnsToTypes`.
  `LoaderCursor` reads both columns and `ItemInfo` falls back to 0 when they are null. The
  migration is correct. Note: `res/raw/downgrade_schema.json` still says version 32, which only
  matters for a downgrade, not for startup. Schema 34 arrived in 2.0.1, so it cannot explain a
  crash that also happens on 2.0.0.
- **New launch code in 2.0.0 and 2.0.1**:
  - `LawnchairBackup.getFiles` now lists Slingshot's own settings files. It is only used for a
    backup or a pending restore, not on a normal start.
  - `NewsPanel` / `NewsStore` / `SavedStories`: only run when the news panel is open or a story
    is saved.
  - `UnitConverter` / `CalculatorSearchProvider`: only run on a search query.
  - `SlingshotSearchSettings`, `SubgridPrefs`, `CategoryDrop`, `SlingshotDockSearchSettings`:
    pure prefs/UI helpers; no init block runs at launch.
  - `ShortcutAndWidgetContainer.layoutChild`: the cast `(Context) mActivity` is safe because
    `ActivityContext` is implemented by the launcher activity. `SubgridPrefs.isEnabled` only
    reads one boolean preference.
  - `Preferences` defaults changed (calculator, settings shortcuts, Play Store suggestions on):
    no startup code.
- **Conclusion**: no clear startup crash exists in the 1.9.0 to 2.0.1 diff. The earlier report
  handler was installed in `MainProcessInitializer.initialize` (called from
  `LauncherApplication.onCreate`), which is after `LawnchairApp.onCreate` starts
  `applyPendingRestore` and after the first steps of `MainProcessInitializer`, so a crash there
  or before it could not be caught. 2.0.2 installs capture first.

## Startup crash fixed in 2.0.3

Mango's crash text from 2.0.1 (Galaxy S23 Ultra, Android 17) shows this path:

```
Unable to start activity app.lawnchair.LawnchairLauncher
  InflateException: layout/launcher -> layout/all_apps -> SearchContainerView
  NullPointerException: void SlingshotFlowerLayoutManager.setColumns(int) on a null object
    at SlingshotAllAppsAdapter.setAppsPerRow(SlingshotAllAppsAdapter.kt:140)
    at AllAppsGridAdapter.<init>(AllAppsGridAdapter.java:89)
    at SlingshotAllAppsAdapter.<init>(SlingshotAllAppsAdapter.kt:53)
```

Cause: `AllAppsGridAdapter`'s constructor calls `setAppsPerRow()`, which is overridden in
`SlingshotAllAppsAdapter`. The subclass fields, including `flowerManager`, are initialized
only after the parent constructor returns, so `flowerManager` was null in that call. The
flower grid code arrived in 1.9.0, so every build from 1.9.0 to 2.0.2 crashed on start.

Fix in 2.0.3:
- `flowerManager` is nullable in the adapter. `setAppsPerRow` only sets its columns when it
exists, so the early call from the parent constructor is safe.
- The `init` block creates the flower layout manager after the parent constructor and sets
its columns to the drawer column count with the shared helper
`SlingshotFlowerLayoutManager.columnsForAppsPerRow` (drawer columns + 1, at least 3).
- `resolveLayoutManager` and later `setAppsPerRow` calls (grid changes) use the same helper.
The normal grid still uses `AllAppsGridAdapter.setAppsPerRow` unchanged.
- Checked the rest of the 1.9.0 to 2.0.2 diff for constructor-time view or field use in
`init` blocks or overridden methods called from constructors. No other case was found.

## Icon group picker crash fixed in 2.0.9

Mango's log from 2.0.9 testing on the Galaxy S23 Ultra (Android 17) shows:

```
android.content.res.Resources$NotFoundException: Resource ID #0x0
  at android.content.res.ResourcesImpl.getValue(ResourcesImpl.java)
  at android.content.res.Resources.getLayout(Resources.java)
  at android.view.LayoutInflater.inflate(LayoutInflater.java)
  at android.app.AlertController$AlertParams.createListView(AlertController.java)
  at android.app.AlertController.installContent(AlertController.java)
  at android.app.AlertDialog.onCreate(AlertDialog.java)
  at android.app.Dialog.show(Dialog.java)
  at androidx.appcompat.app.AlertDialog$Builder.show(AlertDialog.java)
  at app.lawnchair.slingshot.home.IconGroupPicker.pickApps(IconGroupPicker.kt:83)
  at app.lawnchair.slingshot.home.IconGroupActions.pickAndCreate(IconGroupActions.kt:88)
  at app.lawnchair.ui.popup.LauncherOptionsPopup.startIconGroupPicker(LauncherOptionsPopup.kt:191)
```

Cause: `IconGroupPicker.kt` built `androidx.appcompat.app.AlertDialog.Builder(launcher)`.
The launcher activity theme is `LauncherTheme` (root `res/values/styles.xml`), which descends from
the platform Material theme, not from an AppCompat theme. On that theme the AppCompat attributes
`alertDialogTheme` and `alertDialogStyle` resolve to `0`. `AlertController` uses the alert dialog
style to find the list layout, so `getLayout(0)` threw `Resources$NotFoundException` before the
picker could show. The sibling view-based dialogs had the same pattern.

Fix in 2.0.9:
- `app.lawnchair.slingshot.SlingshotDialogs` wraps the context in `ContextThemeWrapper(context,
  R.style.SlingshotDialogTheme)` before calling `AlertDialog.Builder`. `SlingshotDialogTheme` is a
  `Theme.AppCompat.Dialog.Alert` theme that sets `alertDialogTheme`, `alertDialogStyle` and
  `android:alertDialogTheme`.
- Before returning a builder, `SlingshotDialogs` reads `alertDialogTheme` and `alertDialogStyle`
  from the wrapped theme and calls `requireDialogAttributes`. If either is `0` it throws
  `IllegalStateException("Dialog context has no alertDialogTheme/alertDialogStyle...")` instead of
  letting the phone crash inside `AlertController`.
- Every view-based Slingshot dialog now uses `SlingshotDialogs.builder`: the icon group picker,
  `IconGroupActions.chooseGroupForApp` (Add to group), `IconGroupView.showMoreList`,
  `IconGroupEditor`, `WidgetStackActions.chooseStackForWidget`, `WidgetStackEditor` and the app
  Pause dialog in `LawnchairShortcut`. `SlingshotNewsSettings`, `SlingshotSettings`,
  `SlingshotCategoriesSettings` and `SlingshotDockSearchSettings` use Compose `AlertDialog`, which
  does not go through `AlertDialog.Builder`.
- Folder edit opens `AppDrawerAppListToFolder` (Compose preferences) and folder rename is the
  inline `FolderNameEditText` in `Folder.java`; neither builds an `AlertDialog.Builder`. Both were
  checked for theme resource `0x0` use and need no change.

Tests in 2.0.9 (`SlingshotDialogsTest`):
- A zero `alertDialogTheme` fails the guard; a zero `alertDialogStyle` fails the guard.
- A complete pair of ids passes.
- `lawnchair/res/values/styles.xml` defines `SlingshotDialogTheme` with the AppCompat parent and
  both dialog attributes.
- A source scan finds no direct `AlertDialog.Builder(...)` call in `lawnchair/src/app/lawnchair/
  slingshot` or `LawnchairShortcut.kt`, and the icon group picker uses `SlingshotDialogs.builder`.
- These are plain JVM unit tests. They did not inflate the dialog on the phone or an emulator;
  Mango's phone check is the real-device confirmation.

## Steps for Mango to send the crash text

1. Install `slingshot-2.0.3-debug.apk` from the v2.0.3 release.
2. Use the phone for a minute. If Slingshot crashes, open the **Files** app (Samsung: My Files),
   then **Downloads** (or **Internal storage → Download**).
3. Open **slingshot-crash.txt**. Long-press the text, choose **Select all**, then **Copy**.
4. Paste the text into a chat message to me (or into an email or note) and send it. Only that
   text is needed.
5. If the notification **"Slingshot crashed, tap to view the error"** shows: tap it, tap
   **Copy crash text**, then paste it into a chat message. If Android asks to allow Slingshot
   notifications, tap **Allow**.
6. If neither the file nor the notification appears: tell me the exact time of the crash, and
   check **Settings → Apps → Slingshot → Storage** only to confirm the app is installed. A crash
   that happens before any app code runs (for example a broken install or a system WebView/ART
   problem) cannot be caught in the app.
