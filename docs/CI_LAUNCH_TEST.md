# CI launch test (2.0.7)

Slingshot 2.0.4 added a launch test that runs on an Android emulator in GitHub Actions **before**
the GitHub release and the `android-latest` branch are updated. If the app crashes on launch, the
release does not publish. This catches startup crashes like the 2.0.3 `flowerManager` crash in CI.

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
   - the script `scripts/ci-launch-test.sh out/slingshot-2.0.7-debug.apk`
4. Publish GitHub release and update `android-latest`. These steps have the default
   `if: success()`, so they only run when the emulator test step passes.

## Why API 35 and not 37.2

The app compiles and targets Android 17 (SDK 37.2), and a Google APIs x86_64 image for API 37.2
exists in Google's SDK repository (`system-images;android-37.2;google_apis;x86_64`). The emulator
runner and its own CI use API 35 google_apis x86_64 on `ubuntu-latest` as the stable image.
The 2.0.3 crash was in app code that runs on every API level (the parent constructor called an
overridden method before fields existed), so API 35 catches it. The test runs on API 35; it does
not test Android 17-only behavior. Moving the test to API 37.2 can be tried later if that image
boots reliably on the runner.

## What the script checks

`scripts/ci-launch-test.sh`:

1. Prints emulator Android version, SDK, model and CPU ABI.
2. Installs the debug APK (`com.mangotini.slingshot.debug`).
   It pre-grants `POST_NOTIFICATIONS` with `pm grant` so the Android 13+ notification permission
   dialog does not cover the launcher during the cold start check.
3. Adds Slingshot as a HOME role holder when the shell allows it, wakes the emulator and dismisses
   the keyguard.
4. Clears logcat.
5. **Cold start:** starts `app.lawnchair.LawnchairLauncher`, waits 12 seconds, then checks:
   - `adb shell pidof` still finds the process;
   - `dumpsys activity activities` shows `topResumedActivity`/`mResumedActivity` as
     `com.mangotini.slingshot.debug/app.lawnchair.LawnchairLauncher`;
   - no `FATAL EXCEPTION` with `Process: com.mangotini.slingshot.debug`, and the crash buffer has
     no entry for the package.
6. Sends HOME and checks the process is still alive. On the debug build it also checks that the launcher database contains the `widget_stack_pages` table added in 2.0.6 and the `icon_group_apps` and `icon_groups` tables added in 2.0.7.
7. **Open the app drawer:** starts the launcher with the standard `android.intent.action.ALL_APPS`
   intent (the launcher handles it in `Launcher.java`, showing the app drawer on the main tab).
   This is not a new test hook; it uses the launcher's normal intent action. It waits 8 seconds,
   repeats the process, foreground and crash checks, and requires a `StateManager` log line
   `toState: AllApps`.
8. Prints `LAUNCH TEST RESULT: PASSED` or exits 1 with the crash logs. Any failure fails the job
   and stops the publish steps.

## Running the same script locally

With an Android emulator running and `adb` on PATH:

```bash
./gradlew assembleLawnWithQuickstepGithubDebug
bash scripts/ci-launch-test.sh build/outputs/apk/lawnWithQuickstepGithub/debug/Lawnchair.2.0.7.github.debug.apk
```

The APK is `com.mangotini.slingshot.debug`. The script uses that package name.
