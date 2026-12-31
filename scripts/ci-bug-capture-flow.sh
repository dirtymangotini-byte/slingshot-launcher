#!/usr/bin/env bash
# Slingshot multi-screenshot bug capture check on the Android emulator.
# Installs the debug APK, writes the bug upload token into the app's private debug prefs with
# run-as (the token never enters the APK or a log), turns on the floating bug service, then
# runs the UI flow: capture 3 screens, remove 1, add a note, send, and check the GitHub issue.
# Usage: bash scripts/ci-bug-capture-flow.sh [path-to-apk]
set -u

PKG="com.mangotini.slingshot.debug"
LAUNCHER_COMPONENT="${PKG}/app.lawnchair.LawnchairLauncher"
BUG_SERVICE="${PKG}/app.lawnchair.slingshot.bugcapture.DebugBugAccessibilityService"
APK="${1:-out/slingshot-2.0.42-debug.apk}"
export PKG LAUNCHER_COMPONENT BUG_SERVICE

echo "== Install $APK"
if ! adb install -r -t "$APK"; then
    echo "BUG CAPTURE FLOW FAIL: adb install failed"
    exit 1
fi
if [ -z "${SLINGSHOT_BUG_REPORT_TOKEN:-}" ] || [ -z "${SLINGSHOT_BUG_REPORT_REPO:-}" ]; then
    echo "BUG CAPTURE FLOW FAIL: bug report secrets are missing"
    exit 1
fi

adb wait-for-device
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell cmd role add-role-holder android.app.role.HOME "$PKG" >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell svc power stayon true >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1 || true
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true

echo "== First launch to create app data, then stop the app"
adb shell am start -W -n "$LAUNCHER_COMPONENT" | tail -n 3
sleep 6
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
sleep 2
adb shell am force-stop "$PKG"
sleep 1

echo "== Write the debug bug upload token into private app prefs (value hidden)"
B64="$(python3 - <<'PY'
import base64
import os
import xml.sax.saxutils as sx

token = os.environ.get("SLINGSHOT_BUG_REPORT_TOKEN", "")
doc = (
    "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
    "<map>\n"
    "    <string name=\"bug_report_token\">" + sx.escape(token) + "</string>\n"
    "</map>\n"
)
print(base64.b64encode(doc.encode("utf-8")).decode("ascii"))
PY
)"
if [ -z "$B64" ]; then
    echo "BUG CAPTURE FLOW FAIL: could not build token prefs"
    exit 1
fi
printf '%s' "$B64" | adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && base64 -d > shared_prefs/slingshot_bug_token.xml'" || {
    echo "BUG CAPTURE FLOW FAIL: run-as prefs write failed"
    exit 1
}
adb shell "run-as $PKG sh -c 'chmod 600 shared_prefs/slingshot_bug_token.xml'" >/dev/null 2>&1 || true

echo "== Start the launcher, then enable the floating bug accessibility service"
adb shell am start -W -n "$LAUNCHER_COMPONENT" | tail -n 3
sleep 6
adb logcat -c >/dev/null 2>&1 || true
adb shell settings put secure accessibility_enabled 1
adb shell settings put secure enabled_accessibility_services "$BUG_SERVICE"
sleep 4
echo "enabled_accessibility_services=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
echo "accessibility_enabled=$(adb shell settings get secure accessibility_enabled | tr -d '\r')"
adb shell dumpsys accessibility 2>/dev/null | grep -i "slingshot" | head -n 6 || true
echo "--- windows for the bug button ---"
adb shell dumpsys window windows 2>/dev/null | grep -iB 2 -A 6 "bug button" | head -n 30 || true
echo "--- bug capture logcat after enable ---"
adb logcat -d 2>/dev/null | grep -iE "SlingshotBugCapture|SlingshotBugUpload" | tail -n 20 || true

echo "== Run the multi-screenshot bug capture flow"
if python3 scripts/ci-bug-capture-flow.py; then
    echo "BUG CAPTURE FLOW RESULT: PASSED"
else
    echo "BUG CAPTURE FLOW RESULT: FAILED"
    echo "----- visible UI texts -----"
    adb shell uiautomator dump /sdcard/bugflow-ui.xml >/dev/null 2>&1 || true
    adb exec-out cat /sdcard/bugflow-ui.xml 2>/dev/null | head -c 4000 || true
    echo
    echo "----- app logcat (bug capture) -----"
    adb logcat -d 2>/dev/null | grep -iE "SlingshotBugCapture|SlingshotBugUpload" | tail -n 40 || true
    adb logcat -d 2>/dev/null | grep -A 8 "FATAL EXCEPTION" | tail -n 60 || true
    exit 1
fi
