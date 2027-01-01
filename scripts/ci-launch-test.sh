#!/usr/bin/env bash
# Slingshot 2.0.38: emulator UI smoke test for the Android emulator in CI.
# Runs before the release and android-latest steps. Exits 1 on any failure.
#
# Usage: bash scripts/ci-launch-test.sh [path-to-apk]
set -u

PKG="com.mangotini.slingshot.debug"
LAUNCHER_COMPONENT="${PKG}/app.lawnchair.LawnchairLauncher"
SETTINGS_COMPONENT="${PKG}/app.lawnchair.ui.preferences.PreferenceActivity"
DEBUG_RECEIVER="${PKG}/app.lawnchair.slingshot.perf.SlingshotDebugReceiver"
APK="${1:-out/slingshot-2.0.38-debug.apk}"
FAIL=0
UI_XML="/sdcard/slingshot-smoke-ui.xml"
UI_DUMP="$(mktemp)"

cleanup() {
    rm -f "$UI_DUMP"
    adb shell rm -f "$UI_XML" >/dev/null 2>&1 || true
}
trap cleanup EXIT

fail() {
    echo "SMOKE TEST FAIL: $*"
    FAIL=1
}

pass() {
    echo "SMOKE TEST PASS: $*"
}

warn() {
    echo "SMOKE TEST WARN: $*"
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

resumed_activity() {
    adb shell dumpsys activity activities 2>/dev/null \
        | grep -E 'topResumedActivity|mResumedActivity' \
        | grep -v 'mFocusedApp' \
        | head -n 1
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

check_foreground() {
    local stage="$1"
    local needle="$2"
    local resumed
    resumed="$(resumed_activity)"
    echo "resumed activity ($stage): ${resumed:-<none>}"
    if echo "$resumed" | grep -qF "$needle"; then
        pass "$stage: foreground is $needle"
    else
        fail "$stage: foreground is not $needle"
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

# A UI hierarchy counts as non-empty when at least one node that belongs to the
# Slingshot package has visible text or a content description.
ui_nonempty() {
    python3 - "$1" "$PKG" <<'PY'
import sys
import xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
pkg = sys.argv[2]
for node in root.iter("node"):
    if node.get("package") != pkg:
        continue
    if (node.get("text") or "").strip() or (node.get("content-desc") or "").strip():
        sys.exit(0)
sys.exit(1)
PY
}

# Dump UI until the package has real text, up to the given number of attempts.
# Optional expected text can be checked; optional scroll swipes once per attempt.
wait_for_ui() {
    local stage="$1"
    local expected="${2:-}"
    local attempts="${3:-12}"
    local scroll="${4:-0}"
    local i
    : > "$UI_DUMP"
    for i in $(seq 1 "$attempts"); do
        adb shell uiautomator dump "$UI_XML" >/dev/null 2>&1 || true
        adb exec-out cat "$UI_XML" > "$UI_DUMP" 2>/dev/null || true
        if ui_nonempty "$UI_DUMP"; then
            if [ -z "$expected" ] || grep -qiF -- "$expected" "$UI_DUMP"; then
                return 0
            fi
        fi
        if [ "$scroll" = "1" ]; then
            adb shell input swipe 540 1900 540 700 300 >/dev/null 2>&1 || true
        fi
        sleep 1
    done
    return 1
}

show_ui_head() {
    echo "----- UI dump (start) -----"
    head -c 4000 "$UI_DUMP" 2>/dev/null || true
    echo
    echo "--------------------------"
}

# The emulator's own Pixel Launcher can show an ANR dialog on first boot or after a role
# change. Dismiss it so it does not cover the launcher under test.
dismiss_anr_dialog() {
    adb shell uiautomator dump "$UI_XML" >/dev/null 2>&1 || true
    adb exec-out cat "$UI_XML" > "$UI_DUMP" 2>/dev/null || true
    local tap_xy
    tap_xy="$(python3 - "$UI_DUMP" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
text_all = " ".join((n.get("text") or "") + " " + (n.get("content-desc") or "") for n in root.iter("node"))
if "isn't responding" not in text_all:
    sys.exit(0)
for wanted in ("Wait", "Close app"):
    for node in root.iter("node"):
        label = ((node.get("text") or "") + " " + (node.get("content-desc") or "")).strip()
        if label != wanted:
            continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
            sys.exit(0)
PY
)" || true
    if [ -n "$tap_xy" ]; then
        # shellcheck disable=SC2086
        adb shell input tap $tap_xy
        sleep 1
    fi
}

# Wait for a package screen, then check process, crash state and foreground.
verify_launcher_screen() {
    local stage="$1"
    local expected="${2:-}"
    local scroll="${3:-0}"
    local attempts="${4:-12}"
    if wait_for_ui "$stage" "$expected" "$attempts" "$scroll"; then
        pass "$stage: UI is non-empty${expected:+ and shows '$expected'}"
    else
        fail "$stage: UI is empty or does not show '$expected'"
        show_ui_head
    fi
    check_process_alive "$stage"
    check_no_fatal "$stage"
    check_foreground "$stage" "$LAUNCHER_COMPONENT"
}

wake_device() {
    adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
}

close_settings() {
    local i
    for i in 1 2 3 4 5; do
        if ! resumed_activity | grep -qF "PreferenceActivity"; then
            return
        fi
        adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
        sleep 1
    done
}

open_settings_slug() {
    local slug="$1"
    wake_device
    # Close the previous settings screen first. Otherwise Android can deliver the new
    # deep link to the top-most PreferenceActivity instance and keep the old screen.
    close_settings
    adb shell am start -W -n "$SETTINGS_COMPONENT" \
        -a android.intent.action.VIEW -d "lawnchair://settings/$slug" | tail -n 3
}

verify_settings_screen() {
    local stage="$1"
    local expected="$2"
    local scroll="${3:-1}"
    if wait_for_ui "$stage" "$expected" 15 "$scroll"; then
        pass "$stage: UI is non-empty and shows '$expected'"
    else
        fail "$stage: UI is empty or does not show '$expected'"
        show_ui_head
    fi
    check_process_alive "$stage"
    check_no_fatal "$stage"
    check_foreground "$stage" "$SETTINGS_COMPONENT"
}

send_debug_command() {
    local command="$1"
    local marker="$2"
    local stage="debug $command"
    echo "== $stage"
    # Wake the emulator and bring the launcher back to the front before each broadcast, so
    # the receiver is not frozen in a cached process after a screen timeout or another screen.
    wake_device
    adb shell am start -W -n "$LAUNCHER_COMPONENT" >/dev/null 2>&1 || true
    sleep 1
    adb shell am broadcast -a app.lawnchair.slingshot.DEBUG --es command "$command" \
        -n "$DEBUG_RECEIVER" >/dev/null 2>&1 || true
    local i
    for i in $(seq 1 30); do
        if adb logcat -d 2>/dev/null | grep -qF "SlingshotSmoke: $marker"; then
            pass "$stage: marker 'SlingshotSmoke: $marker' logged"
            sleep 2
            if wait_for_ui "$stage" "" 10 0; then
                pass "$stage: UI is non-empty"
            else
                fail "$stage: UI is empty after marker"
                show_ui_head
            fi
            check_process_alive "$stage"
            check_no_fatal "$stage"
            check_foreground "$stage" "$PKG"
            adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
            sleep 1
            adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
            sleep 1
            return 0
        fi
        sleep 1
    done
    fail "$stage: marker 'SlingshotSmoke: $marker' was not logged"
    adb logcat -d -s SlingshotSmoke:* SlingshotDebugReceiver:* 2>/dev/null | tail -n 40 || true
    adb logcat -d 2>/dev/null | tail -n 80 || true
    return 1
}

print_resume_timings() {
    local timings
    timings="$(adb logcat -d -s SlingshotPerf:D 2>/dev/null | grep -F 'launch_to_usable_ms=' || true)"
    if [ -n "$timings" ]; then
        echo "----- resume timings (SlingshotPerf) -----"
        echo "$timings" | tail -n 20
        echo "------------------------------------------"
    else
        warn "no SlingshotPerf launch_to_usable_ms line in logcat"
    fi
}

echo "== Emulator information"
adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release 2>/dev/null | tr -d '\r') (SDK $(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')), $(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r'), $(adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r')"

echo "== Install $APK"
if ! adb install -r -t "$APK"; then
    echo "SMOKE TEST FAIL: adb install failed"
    exit 1
fi
echo "Installed $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m 1 versionName | tr -d '\r')"

# Grant POST_NOTIFICATIONS before launch so the permission dialog does not cover the launcher.
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# Let HOME go to Slingshot on the emulator and dismiss the keyguard.
adb shell cmd role add-role-holder android.app.role.HOME "$PKG" >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
# Keep the emulator screen on for the whole test so the launcher process is never frozen.
adb shell svc power stayon true >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1 || true
# Hide system crash/ANR dialogs so another launcher cannot cover the test.
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1 || true

# Clear logs so the checks below only look at this run.
adb logcat -c >/dev/null 2>&1 || true

echo "== 1. Cold start the launcher"
wake_device
adb shell am start -W -n "$LAUNCHER_COMPONENT" | tail -n 5
sleep 8
dismiss_anr_dialog
verify_launcher_screen "cold start" "" 0 15

echo "== 2. Send HOME and check the launcher stays alive"
adb shell input keyevent KEYCODE_HOME
sleep 4
check_process_alive "after HOME"
check_no_fatal "after HOME"
check_foreground "after HOME" "$LAUNCHER_COMPONENT"
if wait_for_ui "after HOME" "" 10 0; then
    pass "after HOME: UI is non-empty"
else
    fail "after HOME: UI is empty"
    show_ui_head
fi

echo "== 2b. Check launcher database tables"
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

if adb shell dumpsys package "$PKG" 2>/dev/null | grep -q "MostUsedAppsWidgetProvider" && \
    adb shell dumpsys package "$PKG" 2>/dev/null | grep -q "PredictedAppsWidgetProvider"; then
    pass "prediction widgets are registered in the package"
else
    fail "prediction widget providers are not registered in the package"
fi

if adb shell dumpsys package "$PKG" 2>/dev/null | grep -q "SlingshotMessagesListenerService" && \
    adb shell dumpsys package "$PKG" 2>/dev/null | grep -q "android.permission.READ_CONTACTS"; then
    pass "message centre listener service and optional contacts permission are registered in the package"
else
    fail "message centre listener service or contacts permission is not registered in the package"
fi

echo "== 3. Enable the 300+ app perf fixture and open the app drawer"
adb shell am broadcast -a app.lawnchair.slingshot.DEBUG --es command perf_fixture \
    -n "$DEBUG_RECEIVER" >/dev/null 2>&1 || true
FIXTURE_OK=0
for i in $(seq 1 20); do
    if adb logcat -d 2>/dev/null | grep -qF 'SlingshotSmoke: perf_fixture enabled count=320'; then
        FIXTURE_OK=1
        break
    fi
    sleep 1
done
if [ "$FIXTURE_OK" -eq 1 ]; then
    pass "perf_fixture: marker logged 320 synthetic apps"
else
    fail "perf_fixture: marker 'SlingshotSmoke: perf_fixture enabled count=320' was not logged"
fi
sleep 2
wake_device
adb shell am start -W -a android.intent.action.ALL_APPS -n "$LAUNCHER_COMPONENT" | tail -n 5
sleep 5
verify_launcher_screen "app drawer with perf fixture" "" 0 15
if wait_for_ui "perf drawer fixture text" "Perf App" 6 1; then
    pass "app drawer shows a perf fixture app ('Perf App')"
else
    warn "app drawer did not show text 'Perf App' (fixture labels may use another name); drawer was non-empty"
fi

DRAWER_LOG="$(adb logcat -d -s StateManager:D 2>/dev/null | grep -E 'toState: (AllApps|ALL_APPS)' | tail -n 1 || true)"
if [ -n "$DRAWER_LOG" ]; then
    pass "app drawer state entered: $DRAWER_LOG"
else
    fail "app drawer state AllApps was not logged by StateManager"
    adb logcat -d -s StateManager:D 2>/dev/null | tail -n 20 || true
fi
check_process_alive "app drawer"
check_no_fatal "app drawer"
print_resume_timings

echo "== 3b. Timing check on the emulator"
if SLINGSHOT_PERF_REPEATS="${SLINGSHOT_PERF_REPEATS:-3}" python3 scripts/ci-perf-check.py; then
    pass "timing check: cold start, return home, drawer open, tab switch, folder open and app launch measured"
else
    fail "timing check failed"
fi

echo "== 4. Open every Slingshot settings screen by deep link"
# slug|text that must be visible (case-insensitive substring; the helper may scroll)
SETTINGS_SCREENS="
slingshot|Integrations
slingshot-appearance|Appearance
slingshot-dock-drawer|Dock and drawer
slingshot-widgets|Widgets
slingshot-integrations-predictions|Predictions
slingshot-backup-data|Backup and your data
slingshot-advanced|Advanced
slingshot-about-area|About
slingshot-simple-mode|Simple mode
home-screen|Home screen
app-drawer|App drawer
folders|Folder
dock|Dock
gestures|Gesture
about|About
slingshot-icon-style|Icon
slingshot-page-effects|Page effects
slingshot-news|News
slingshot-integrations|Integrations
slingshot-message-centre|Message centre
slingshot-feedback|Feedback
slingshot-categories|Organise drawer
slingshot-dock-search|Search
slingshot-backup|Backup
slingshot-predictions|Prediction
slingshot-rules|First matching rule
slingshot-whats-new|What
slingshot-update|Update
slingshot-nova-help|Switching from Nova
slingshot-your-data|Your data
slingshot-oem-gestures|Samsung
slingshot-extras|Local Now page
slingshot-drawer-tabs|Organise drawer
slingshot-bug-captures|Bug upload token
experimental-features|Workspace
predictions|Predictions
general|Search settings
search|Dock
quickstep|Recents
backup-restore|Create backup
smartspace|Home screen
home-screen-popup-editor|Preview
dock-search-provider|App search
app-drawer-hidden-apps|Calendar
app-drawer-folder|Hide folder apps
general-themedicons|Home screen
general-advanced-icons|Always reload icons
general-icon-shape-creator|Sliders
about-licenses|Accompanist
"
run_settings_search_test() {
    echo "== 4b. Test the Slingshot settings search (on the main Slingshot settings screen)"
    wake_device
    # The settings list was scrolled to find its last row. Scroll back to the top so the
    # search field is fully visible and not clipped under the status bar.
    adb shell input swipe 540 500 540 1900 200 >/dev/null 2>&1 || true
    sleep 1
    adb shell input swipe 540 500 540 1900 200 >/dev/null 2>&1 || true
    sleep 1
    if wait_for_ui "settings search entry" "Search settings" 15 0; then
        pass "settings search: main screen is non-empty and shows the search field"
    else
        fail "settings search: main screen does not show the search field"
        show_ui_head
    fi
    SEARCH_BOUNDS="$(python3 - "$UI_DUMP" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)

def center(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return x1, y1, x2, y2

# 1. Prefer a field that exposes its class or label.
for node in root.iter("node"):
    cls = node.get("class") or ""
    label = ((node.get("content-desc") or "") + " " + (node.get("text") or "")).lower()
    if "EditText" in cls or "search settings" in label:
        b = center(node)
        if b:
            x1, y1, x2, y2 = b
            print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
            sys.exit(0)

# 2. Compose can merge the field semantics into a plain View node. Pick the wide field
#    near the top of the list (below the toolbar, above the list rows).
for node in root.iter("node"):
    b = center(node)
    if not b:
        continue
    x1, y1, x2, y2 = b
    w, h = x2 - x1, y2 - y1
    if w >= 700 and 100 <= h <= 260 and 120 <= y1 <= 520:
        print(f"{(x1 + x2) // 2} {(y1 + y2) // 2}")
        sys.exit(0)
print("540 300")
PY
)" || true
    [ -z "$SEARCH_BOUNDS" ] && SEARCH_BOUNDS="540 300"
    pass "settings search: tapping the search field at $SEARCH_BOUNDS"
    # shellcheck disable=SC2086
    adb shell input tap $SEARCH_BOUNDS
    sleep 1
    adb shell input text nova
    sleep 2
    if wait_for_ui "settings search results" "Switching from Nova" 12 0; then
        pass "settings search: query 'nova' shows the Switching from Nova result"
    else
        fail "settings search: query 'nova' did not show the Switching from Nova result"
        show_ui_head
    fi
    check_process_alive "settings search"
    check_no_fatal "settings search"
    check_foreground "settings search" "$SETTINGS_COMPONENT"
}

# Run each screen with stdin from /dev/null. Otherwise adb (a child process) reads the rest of
# the here-string and the loop stops after the first screen.
open_and_verify_settings() {
    local slug="$1"
    local expected="$2"
    echo "-- settings/$slug (expect '$expected')"
    open_settings_slug "$slug"
    sleep 2
    verify_settings_screen "settings/$slug" "$expected" 1
    if [ "$slug" = "slingshot" ]; then
        run_settings_search_test
    fi
}
while IFS='|' read -r slug expected; do
    [ -z "$slug" ] && continue
    open_and_verify_settings "$slug" "$expected" </dev/null
done <<< "$SETTINGS_SCREENS"

echo "== 4c. Feature journey: optional home pages, settings panels, dialogs and pickers"
if python3 scripts/ci-feature-journey.py; then
    pass "feature journey: all optional pages, settings screens, panels, dialogs and pickers passed"
else
    fail "feature journey failed (see FEATURE JOURNEY RESULT above)"
fi

echo "== 5. Open folder, icon group dialog, icon group picker and news panel"
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
sleep 2
send_debug_command "open_folder" "open_folder shown"
send_debug_command "open_icon_group_dialog" "open_icon_group_dialog shown"
send_debug_command "open_icon_group_picker" "open_icon_group_picker shown"
send_debug_command "open_news" "open_news shown"

print_resume_timings

if [ "$FAIL" -ne 0 ]; then
    echo "SMOKE TEST RESULT: FAILED"
    dump_crash_logs
    exit 1
fi
echo "SMOKE TEST RESULT: PASSED"
