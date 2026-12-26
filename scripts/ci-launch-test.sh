#!/usr/bin/env bash
# Slingshot 2.0.12: launch test for the Android emulator in CI.
# Runs before the release and android-latest steps. Exits 1 on any failure.
#
# Usage: bash scripts/ci-launch-test.sh [path-to-apk]
set -u

PKG="com.mangotini.slingshot.debug"
COMPONENT="${PKG}/app.lawnchair.LawnchairLauncher"
APK="${1:-out/slingshot-2.0.12-debug.apk}"
FAIL=0

fail() {
    echo "LAUNCH TEST FAIL: $*"
    FAIL=1
}

pass() {
    echo "LAUNCH TEST PASS: $*"
}

dump_crash_logs() {
    echo "----- crash buffer (tail) -----"
    adb logcat -d -b crash 2>/dev/null | tail -n 60 || true
    echo "----- main log FATAL lines -----"
    adb logcat -d 2>/dev/null | grep -A 12 "FATAL EXCEPTION" | tail -n 80 || true
    echo "-------------------------------"
}

pid_of_app() {
    adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}'
}

check_process_alive() {
    local stage="$1"
    local pid
    pid="$(pid_of_app)"
    if [ -z "$pid" ]; then
        fail "$stage: process $PKG is not alive"
        dump_crash_logs
    else
        pass "$stage: process alive (pid $pid)"
    fi
}

check_launcher_foreground() {
    local stage="$1"
    local resumed
    resumed="$(adb shell dumpsys activity activities 2>/dev/null \
        | grep -E 'topResumedActivity|mResumedActivity' \
        | grep -v 'mFocusedApp' \
        | head -n 1)"
    echo "resumed activity ($stage): ${resumed:-<none>}"
    if echo "$resumed" | grep -q "$COMPONENT"; then
        pass "$stage: launcher is the resumed activity"
    else
        fail "$stage: launcher $COMPONENT is not the resumed activity"
        adb shell dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity' | head -n 5 || true
    fi
}

check_no_fatal() {
    local stage="$1"
    local crash
    crash="$(adb logcat -d 2>/dev/null | grep -A 6 'FATAL EXCEPTION' || true)"
    if echo "$crash" | grep -q "Process: $PKG"; then
        fail "$stage: FATAL EXCEPTION in $PKG"
        dump_crash_logs
    else
        pass "$stage: no FATAL EXCEPTION in $PKG"
    fi
    if adb logcat -d -b crash 2>/dev/null | grep -q "$PKG"; then
        fail "$stage: crash buffer has an entry for $PKG"
        dump_crash_logs
    fi
}

echo "== Emulator information"
adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release 2>/dev/null | tr -d '\r') (SDK $(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')), $(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r'), $(adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r')"

echo "== Install $APK"
if ! adb install -r -t "$APK"; then
    echo "LAUNCH TEST FAIL: adb install failed"
    exit 1
fi
echo "Installed $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m 1 versionName | tr -d '\r')"

# Slingshot asks for POST_NOTIFICATIONS on first start. Grant it before the launch so the
# Android permission dialog does not cover the launcher during the cold start check.
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# Let HOME go to Slingshot on the emulator. Not required for the test, but then HOME is tested too.
adb shell cmd role add-role-holder android.app.role.HOME "$PKG" >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

# Clear logs so the checks below only look at this run.
adb logcat -c >/dev/null 2>&1 || true

echo "== 1. Cold start the launcher"
adb shell am start -W -n "$COMPONENT" | tail -n 5
sleep 12
check_process_alive "cold start"
check_launcher_foreground "cold start"
check_no_fatal "cold start"

echo "== 2. Send HOME and check the launcher stays alive"
adb shell input keyevent KEYCODE_HOME
sleep 4
check_process_alive "after HOME"

echo "== 2b. Check the widget stack table exists in the launcher database"
# The launcher database can be in WAL mode, so the new table may be only in launcher.db-wal
# while the process is alive. Read the main file and the WAL file, and check on the host.
STACK_DB_DUMP="$(mktemp)"
if adb exec-out "run-as $PKG sh -c 'cat databases/launcher*.db databases/launcher*.db-wal 2>/dev/null'" > "$STACK_DB_DUMP" 2>/dev/null && grep -aq widget_stack_pages "$STACK_DB_DUMP"; then
    pass "launcher database has the widget_stack_pages table"
else
    fail "launcher database does not have the widget_stack_pages table"
    adb shell run-as "$PKG" ls -la databases 2>&1 || true
fi
if [ -f "$STACK_DB_DUMP" ] && grep -aq icon_group_apps "$STACK_DB_DUMP" && grep -aq icon_groups "$STACK_DB_DUMP"; then
    pass "launcher database has the icon_group_apps and icon_groups tables"
else
    fail "launcher database does not have the icon group tables"
fi
rm -f "$STACK_DB_DUMP"

echo "== 3. Open the app drawer with the launcher's ALL_APPS intent"
adb shell am start -W -a android.intent.action.ALL_APPS -n "$COMPONENT" | tail -n 5
sleep 8
check_process_alive "app drawer"
check_launcher_foreground "app drawer"
check_no_fatal "app drawer"

DRAWER_LOG="$(adb logcat -d -s StateManager:D 2>/dev/null | grep -E 'toState: (AllApps|ALL_APPS)' | tail -n 1 || true)"
if [ -n "$DRAWER_LOG" ]; then
    pass "app drawer state entered: $DRAWER_LOG"
else
    fail "app drawer state AllApps was not logged by StateManager"
    adb logcat -d -s StateManager:D 2>/dev/null | tail -n 20 || true
fi

echo "== 4. Open Slingshot settings and check Integrations is present"
adb shell am start -W -n "$PKG/app.lawnchair.ui.preferences.PreferenceActivity" \
    -a android.intent.action.VIEW -d "lawnchair://settings/slingshot" | tail -n 5
sleep 6
check_process_alive "slingshot settings"
check_no_fatal "slingshot settings"
UI_DUMP="$(mktemp)"
UI_OK=0
for attempt in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/slingshot-settings-ui.xml >/dev/null 2>&1 || true
    adb exec-out cat /sdcard/slingshot-settings-ui.xml > "$UI_DUMP" 2>/dev/null || true
    if grep -q "Integrations" "$UI_DUMP" 2>/dev/null; then
        UI_OK=1
        break
    fi
    adb shell input swipe 540 1900 540 700 300 >/dev/null 2>&1 || true
    sleep 2
done
if [ "$UI_OK" -eq 1 ]; then
    pass "Slingshot settings screen shows Integrations"
else
    fail "Slingshot settings screen does not show Integrations"
    head -c 4000 "$UI_DUMP" 2>/dev/null || true
fi
rm -f "$UI_DUMP"
adb shell rm -f /sdcard/slingshot-settings-ui.xml >/dev/null 2>&1 || true

if [ "$FAIL" -ne 0 ]; then
    echo "LAUNCH TEST RESULT: FAILED"
    dump_crash_logs
    exit 1
fi
echo "LAUNCH TEST RESULT: PASSED"
