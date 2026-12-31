#!/usr/bin/env bash
# Slingshot 2.0.42: check named places and a place-bound rule on the emulator.
set -u

PKG="com.mangotini.slingshot.debug"
APK="${1:-out/slingshot-2.0.42-debug.apk}"
SHOTS="${2:-out/screenshots}"

mkdir -p "$SHOTS"

adb wait-for-device
adb shell getprop sys.boot_completed | tr -d '\r' | grep -q 1
echo "Installing $APK"
adb install -r -t "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell cmd role add-role-holder android.app.role.HOME "$PKG" >/dev/null 2>&1 || true
adb shell settings put secure location_mode 3 >/dev/null 2>&1 || true
adb shell cmd location set-location-enabled true >/dev/null 2>&1 || true
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$setting" 0 >/dev/null 2>&1 || true
done
adb logcat -c >/dev/null 2>&1 || true

python3 scripts/ci-places-check.py "$SHOTS" 2>&1 | tee "$SHOTS/check.log"
STATUS=${PIPESTATUS[0]}
echo "PLACES_CHECK_EXIT=$STATUS"
ls -l "$SHOTS"
if [ "$STATUS" -ne 0 ]; then
    adb logcat -d -t 400 > "$SHOTS/logcat.txt" 2>/dev/null || true
fi
exit "$STATUS"
