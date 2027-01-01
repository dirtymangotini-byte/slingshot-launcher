#!/usr/bin/env python3
"""Slingshot emulator timing check.

Measures six user-visible timings on the emulator and prints one PERF line for each:
cold start, returning home, opening the app drawer, switching tabs, opening a folder and
launching an app. Debug builds log the timings from SlingshotPerf; this script reads them
from logcat. It prints PASSED when all six timings were measured.

Usage: python3 scripts/ci-perf-check.py [output-directory]
Set SLINGSHOT_PERF_REPEATS to change the number of runs for each timing (default 3).
"""

import json
import os
import re
import statistics
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = __import__("importlib.util").util.spec_from_file_location(
    "journey", os.path.join(HERE, "ci-feature-journey.py")
)
j = __import__("importlib.util").util.module_from_spec(SPEC)
SPEC.loader.exec_module(j)

PKG = j.PKG
LAUNCHER = f"{PKG}/app.lawnchair.LawnchairLauncher"
RECEIVER = f"{PKG}/app.lawnchair.slingshot.perf.SlingshotDebugReceiver"
REPEATS = int(os.environ.get("SLINGSHOT_PERF_REPEATS", "3"))
OUT_DIR = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("SLINGSHOT_PERF_DIR", "")
DOCK_LABELS = ("Phone", "Messages", "Contacts", "Chrome")
FIRST_TAB_LABELS = ("Default", "All apps")
PHASE_NAMES = (
    "app_super_oncreate",
    "app_main_setup",
    "app_oncreate",
    "app_ready",
    "launcher_super_oncreate",
    "launcher_reload_icons",
    "launcher_db_checkpoint",
    "launcher_db_checkpoint_async",
    "launcher_oncreate",
    "resume_super",
    "resume_badge",
    "resume_messages",
    "resume_setup",
    "resume_since_pause",
    "resume_to_draw",
    "resume_start",
    "resume_end",
    "first_draw",
    "launcher_oncreate_start",
    "launcher_oncreate_end",
    "app_setup_backup",
    "app_setup_crash_upload",
    "app_setup_predictions",
    "app_setup_snooze_alarm",
    "app_setup_message_watchdog",
    "app_setup_news_schedule",
    "app_setup_news_refresh",
    "app_setup_autoplace_register",
    "app_setup_autoplace_catchup",
    "state_end_predictions",
    "state_end_badge",
    "resume_post_draw",
)


class PerfFailure(Exception):
    pass


def sh(*args, timeout=40):
    return j.adb("shell", *args, timeout=timeout)


def clear_log():
    j.adb("logcat", "-c", timeout=20)


def perf_log():
    return j.adb("logcat", "-d", "-s", "SlingshotPerf:I", "SlingshotSmoke:I", timeout=25)


def wait_log(needle, timeout=20):
    deadline = time.time() + timeout
    while time.time() < deadline:
        if needle in perf_log():
            return
        time.sleep(0.25)
    raise PerfFailure(f"marker not found in logcat within {timeout}s: {needle}")


def wait_perf(name, timeout=30, detail_contains=""):
    deadline = time.time() + timeout
    pattern = re.compile(rf"(?<![a-z_]){re.escape(name)}_ms=(\d+)([^\r\n]*)")
    while time.time() < deadline:
        for line in reversed(perf_log().splitlines()):
            match = pattern.search(line)
            if not match:
                continue
            detail = match.group(2).strip()
            if detail_contains and detail_contains not in detail:
                continue
            return int(match.group(1)), detail
        time.sleep(0.15)
    raise PerfFailure(f"no {name}_ms timing line in logcat within {timeout}s")


def timing_lines(name):
    pattern = re.compile(rf"(?<![a-z_]){re.escape(name)}_ms=(\d+)([^\r\n]*)")
    out = []
    for line in perf_log().splitlines():
        match = pattern.search(line)
        if match:
            out.append((int(match.group(1)), match.group(2).strip()))
    return out


def detail_fields(detail):
    return dict(re.findall(r"([a-z_]+)=([^\s]+)", detail))


def phase_snapshot():
    snapshot = {}
    for name in PHASE_NAMES:
        lines = timing_lines(name)
        if lines:
            snapshot[name] = lines[-1][0]
    return snapshot


def wake():
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("wm", "dismiss-keyguard")


def ensure_home(timeout=15):
    wake()
    deadline = time.time() + timeout
    while time.time() < deadline:
        sh("input", "keyevent", "KEYCODE_HOME")
        time.sleep(0.7)
        top = j.resumed()
        if PKG in top:
            return
    raise PerfFailure(f"launcher did not come to the foreground; top is: {j.short(j.resumed())}")


def enable_fixture():
    # The app list loads on a worker after the first frame; retry until it is ready.
    deadline = time.time() + 40
    while time.time() < deadline:
        clear_log()
        sh(
            "am", "broadcast", "-a", "app.lawnchair.slingshot.DEBUG",
            "--es", "command", "perf_fixture", "-n", RECEIVER,
        )
        time.sleep(2.0)
        out = perf_log()
        if "SlingshotSmoke: perf_fixture enabled count=320" in out:
            time.sleep(0.6)
            return
        time.sleep(1.0)
    raise PerfFailure("perf_fixture did not report 320 synthetic apps in 40s")


def start_home_cold():
    j.adb("shell", "am", "force-stop", PKG, timeout=20)
    time.sleep(0.4)
    wake()
    clear_log()
    sh(
        "am", "start", "-W", "-a", "android.intent.action.MAIN",
        "-c", "android.intent.category.HOME", "-n", LAUNCHER, timeout=45,
    )


def measure_cold_start():
    values = []
    phases = []
    for _ in range(REPEATS):
        start_home_cold()
        ms, detail = wait_perf("launch_to_usable", timeout=45)
        if "cold=true" not in detail:
            raise PerfFailure(f"expected cold=true after force-stop, got: {detail}")
        time.sleep(0.3)
        values.append(ms)
        phases.append(phase_snapshot())
        time.sleep(0.8)
    return values, phases


def measure_return_home():
    values = []
    phases = []
    for _ in range(REPEATS):
        ensure_home()
        time.sleep(0.3)
        clear_log()
        j.adb("shell", "am", "start", "-W", "-a", "android.settings.SETTINGS", timeout=30)
        time.sleep(1.2)
        sh("input", "keyevent", "KEYCODE_HOME")
        ms, detail = wait_perf("launch_to_usable", timeout=30)
        if "cold=false" not in detail:
            raise PerfFailure(f"expected cold=false on warm return home, got: {detail}")
        time.sleep(0.3)
        values.append(ms)
        phases.append(phase_snapshot())
        time.sleep(0.6)
    return values, phases


def open_drawer():
    clear_log()
    sh("am", "start", "-W", "-a", "android.intent.action.ALL_APPS", "-n", LAUNCHER, timeout=30)
    ms, detail = wait_perf("drawer_open", timeout=25)
    time.sleep(0.15)
    builds = []
    for build_ms, build_detail in timing_lines("list_build"):
        fields = detail_fields(build_detail)
        if fields.get("main") == "true":
            builds.append({"ms": build_ms, "detail": build_detail})
    updates = [
        {"ms": update_ms, "detail": update_detail}
        for update_ms, update_detail in timing_lines("list_update")
        if "main=true" in update_detail
    ]
    return ms, builds, updates


def measure_drawer_open():
    ensure_home()
    time.sleep(0.4)
    first_ms, first_builds, first_updates = open_drawer()
    preinflate = timing_lines("drawer_preinflate")
    sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(1.2)
    values = []
    last_builds = first_builds
    last_updates = first_updates
    for _ in range(REPEATS):
        ensure_home()
        time.sleep(0.4)
        ms, builds, updates = open_drawer()
        values.append(ms)
        last_builds = builds
        last_updates = updates
        sh("input", "keyevent", "KEYCODE_HOME")
        time.sleep(1.2)
    return {
        "first_ms": first_ms,
        "preinflate_ms": preinflate[0][0] if preinflate else None,
        "values": values,
        "first_builds": first_builds,
        "first_updates": first_updates,
        "warm_builds": last_builds,
        "warm_updates": last_updates,
    }


def tab_chips(root):
    selected_y = None
    nodes = []
    for node in root.iter("node"):
        if node.get("package") != PKG:
            continue
        box = j.bounds(node)
        if not box:
            continue
        desc = (node.get("content-desc") or "").strip()
        text = (node.get("text") or "").strip()
        if desc.endswith(", selected"):
            label = desc[: -len(", selected")]
            if label and text == label:
                selected_y = (box[1] + box[3]) // 2
    if selected_y is None:
        return []
    for node in root.iter("node"):
        if node.get("package") != PKG:
            continue
        box = j.bounds(node)
        if not box:
            continue
        text = (node.get("text") or "").strip()
        desc = (node.get("content-desc") or "").strip()
        if not text or text == "⋯":
            continue
        if desc not in (text, text + ", selected"):
            continue
        center_y = (box[1] + box[3]) // 2
        if abs(center_y - selected_y) > 40:
            continue
        if box[0] < 0 or box[2] > 1080:
            continue
        nodes.append(
            {
                "label": text,
                "selected": desc.endswith(", selected"),
                "x1": box[0],
                "y1": box[1],
                "x2": box[2],
                "y2": box[3],
            }
        )
    nodes.sort(key=lambda item: item["x1"])
    unique = []
    seen = set()
    for node in nodes:
        key = (node["label"], node["x1"], node["x2"])
        if key in seen:
            continue
        seen.add(key)
        unique.append(node)
    return unique


def tap_chip(chip):
    x = (chip["x1"] + chip["x2"]) // 2
    y = (chip["y1"] + chip["y2"]) // 2
    sh("input", "tap", str(x), str(y))


def first_chip(chips):
    for chip in chips:
        if chip["label"] in FIRST_TAB_LABELS:
            return chip
    return chips[0]


def measure_tab_switch():
    ensure_home()
    time.sleep(0.4)
    open_drawer()
    time.sleep(0.8)
    root = j.dump_ui()
    chips = tab_chips(root)
    if len(chips) < 2:
        raise PerfFailure(f"need two tab chips for a tab switch, found: {[c['label'] for c in chips]}")
    first = first_chip(chips)
    target = next(chip for chip in chips if chip["label"] != first["label"])
    if not first["selected"]:
        tap_chip(first)
        time.sleep(1.0)
    values = []
    work_values = []
    builds = []
    updates = []
    for _ in range(REPEATS):
        root = j.dump_ui()
        chips = tab_chips(root)
        first = first_chip(chips)
        target = next(chip for chip in chips if chip["label"] != first["label"])
        if target["selected"]:
            tap_chip(first)
            time.sleep(0.9)
            root = j.dump_ui()
            chips = tab_chips(root)
            first = first_chip(chips)
            target = next(chip for chip in chips if chip["label"] != first["label"])
        clear_log()
        tap_chip(target)
        ms, _ = wait_perf("tab_switch", timeout=20)
        work_lines = timing_lines("tab_switch_work")
        time.sleep(0.15)
        values.append(ms)
        if work_lines:
            work_values.append(work_lines[-1][0])
        builds = [
            {"ms": build_ms, "detail": build_detail}
            for build_ms, build_detail in timing_lines("list_build")
            if "main=true" in build_detail
        ]
        updates = [
            {"ms": update_ms, "detail": update_detail}
            for update_ms, update_detail in timing_lines("list_update")
            if "main=true" in update_detail
        ]
        tap_chip(first)
        time.sleep(0.9)
    return {
        "values": values,
        "work_values": work_values,
        "target": target["label"],
        "first": first["label"],
        "builds": builds,
        "updates": updates,
    }


def close_folder():
    sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.0)


def close_drawer_if_open():
    # HOME can leave the app drawer on screen or still closing. The debug open_folder
    # action opens a workspace folder, so close the drawer first and let home settle.
    try:
        root = j.dump_ui()
    except Exception:
        return
    if tab_chips(root):
        sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.9)


def measure_folder_open():
    ensure_home()
    time.sleep(0.8)
    close_drawer_if_open()
    time.sleep(0.5)
    values = []
    for index in range(REPEATS + 1):
        clear_log()
        sh(
            "am", "broadcast", "-a", "app.lawnchair.slingshot.DEBUG",
            "--es", "command", "open_folder", "-n", RECEIVER,
        )
        ms, _ = wait_perf("folder_open", timeout=25)
        if index > 0:
            values.append(ms)
        time.sleep(1.0)
        close_folder()
        time.sleep(0.4)
    return values


def dock_node():
    root = j.dump_ui()
    for label in DOCK_LABELS:
        nodes = j.find_nodes(root, label, exact=True, package=PKG)
        for node in nodes:
            box = j.bounds(node)
            if box and box[1] >= 1600:
                return node
    return None


def measure_app_launch():
    ensure_home()
    time.sleep(0.4)
    values = []
    for _ in range(REPEATS):
        node = dock_node()
        if node is None:
            raise PerfFailure(f"no dock app icon found on home ({DOCK_LABELS})")
        x, y = j.center(node)
        clear_log()
        sh("input", "tap", str(x), str(y))
        ms, _ = wait_perf("app_launch", timeout=20)
        values.append(ms)
        time.sleep(0.9)
        ensure_home()
        time.sleep(0.4)
    return values


def median(values):
    return int(round(statistics.median(values))) if values else None


def emit_phases(label, index, launch_ms, phases):
    parts = " ".join(f"{name}={value}" for name, value in phases.items())
    print(f"PERF breakdown {label}[{index}] launch_to_usable_ms={launch_ms} {parts}", flush=True)


def emit(summary):
    print(f"PERF cold_start_ms={summary['cold_start_ms']} runs={summary['cold_start_runs']}", flush=True)
    for index, (launch_ms, phases) in enumerate(
        zip(summary["cold_start_runs"], summary["cold_start_phases"])
    ):
        emit_phases("cold_start", index, launch_ms, phases)
    print(
        f"PERF return_home_ms={summary['return_home_ms']} runs={summary['return_home_runs']} "
        f"resume_only_ms={summary['return_home_work_ms']}",
        flush=True,
    )
    for index, (launch_ms, phases) in enumerate(
        zip(summary["return_home_runs"], summary["return_home_phases"])
    ):
        emit_phases("return_home", index, launch_ms, phases)
    drawer = summary["drawer"]
    print(
        f"PERF drawer_open_first_ms={drawer['first_ms']} "
        f"preinflate_ms={drawer['preinflate_ms']}",
        flush=True,
    )
    print(
        f"PERF drawer_open_ms={median(drawer['values'])} runs={drawer['values']}",
        flush=True,
    )
    tab = summary["tab_switch"]
    print(
        f"PERF tab_switch_ms={median(tab['values'])} runs={tab['values']} "
        f"work_ms={median(tab['work_values'])} work_runs={tab['work_values']} "
        f"first_tab={tab['first']!r} target_tab={tab['target']!r}",
        flush=True,
    )
    print(
        f"PERF folder_open_ms={summary['folder_open_ms']} runs={summary['folder_open_runs']}",
        flush=True,
    )
    print(
        f"PERF app_launch_ms={summary['app_launch_ms']} runs={summary['app_launch_runs']}",
        flush=True,
    )
    for label, builds, updates in (
        ("drawer_first", drawer["first_builds"], drawer["first_updates"]),
        ("drawer_warm", drawer["warm_builds"], drawer["warm_updates"]),
        ("tab_switch", tab["builds"], tab["updates"]),
    ):
        for index, build in enumerate(builds):
            print(f"PERF breakdown {label} list_build[{index}] ms={build['ms']} {build['detail']}", flush=True)
        for index, update in enumerate(updates):
            print(
                f"PERF breakdown {label} list_update[{index}] ms={update['ms']} {update['detail']}",
                flush=True,
            )
    if OUT_DIR:
        os.makedirs(OUT_DIR, exist_ok=True)
        path = os.path.join(OUT_DIR, "perf-summary.json")
        with open(path, "w", encoding="utf-8") as handle:
            json.dump(summary, handle, indent=2)
        print(f"PERF summary saved: {path}", flush=True)
    print("PERF CHECK RESULT: PASSED", flush=True)


def main():
    print(f"PERF check: repeats={REPEATS}", flush=True)
    sh("svc", "power", "stayon", "true", timeout=15)
    settings = sh("settings", "get", "global", "window_animation_scale", timeout=15).strip()
    print(f"PERF environment: window_animation_scale={settings}", flush=True)

    cold_runs, cold_phases = measure_cold_start()
    enable_fixture()
    return_runs, return_phases = measure_return_home()
    drawer = measure_drawer_open()
    tab = measure_tab_switch()
    folder_runs = measure_folder_open()
    ensure_home()
    launch_runs = measure_app_launch()
    ensure_home()

    summary = {
        "repeats": REPEATS,
        "cold_start_runs": cold_runs,
        "cold_start_phases": cold_phases,
        "cold_start_ms": median(cold_runs),
        "return_home_runs": return_runs,
        "return_home_phases": return_phases,
        "return_home_ms": median(return_runs),
        "return_home_work_ms": median(
            [phases["resume_to_draw"] for phases in return_phases if "resume_to_draw" in phases]
        ),
        "drawer": drawer,
        "tab_switch": tab,
        "folder_open_runs": folder_runs,
        "folder_open_ms": median(folder_runs),
        "app_launch_runs": launch_runs,
        "app_launch_ms": median(launch_runs),
    }
    emit(summary)


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:  # noqa: BLE001 - report any check failure with a clear marker
        print(f"PERF check failed: {exc}", flush=True)
        try:
            tail = perf_log().splitlines()[-15:]
            print("PERF logcat tail:\n" + "\n".join(tail), flush=True)
        except Exception:
            pass
        print("PERF CHECK RESULT: FAILED", flush=True)
        sys.exit(1)
