#!/usr/bin/env python3
"""Slingshot 2.0.40: visual check of the single drawer tab row, folders and saved order.

Captures four screenshots on the emulator:
1. drawer-default-order.png: Most used and Predicted rows above the default tab row.
2. drawer-folder-in-personal.png: a folder opened inside the Personal tab.
3. drawer-custom-order.png: a real drag of the Media tab onto All apps, with the saved order.
4. drawer-selected-tab-restart.png: after picking Media and restarting, the drawer opens on Media.
"""

import base64
import datetime
import html
import json
import os
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = __import__("importlib.util").util.spec_from_file_location(
    "journey", os.path.join(HERE, "ci-feature-journey.py")
)
j = __import__("importlib.util").util.module_from_spec(SPEC)
SPEC.loader.exec_module(j)

PKG = j.PKG
LAUNCHER_COMPONENT = f"{PKG}/app.lawnchair.LawnchairLauncher"
SHOTS = sys.argv[1] if len(sys.argv) > 1 else "out/screenshots"
os.makedirs(SHOTS, exist_ok=True)


def sh(*args):
    return j.adb("shell", *args)


def shot(name):
    path = os.path.join(SHOTS, name)
    result = subprocess.run(
        [j.ADB, "exec-out", "screencap", "-p"], capture_output=True, timeout=40
    )
    if result.returncode != 0 or not result.stdout.startswith(b"\x89PNG"):
        raise RuntimeError(f"screencap failed for {name}: {result.stderr[:200]!r}")
    with open(path, "wb") as handle:
        handle.write(result.stdout)
    j.log(f"SHOT {name} {len(result.stdout)} bytes")


def b64url(text):
    return base64.urlsafe_b64encode(text.encode("utf-8")).decode("ascii").rstrip("=")


def write_pref(filename, body):
    local = os.path.join("/tmp", filename)
    with open(local, "w", encoding="utf-8") as handle:
        handle.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
        handle.write("<map>\n" + body + "\n</map>\n")
    j.adb("push", local, f"/data/local/tmp/{filename}")
    sh("run-as", PKG, "sh", "-c", f"'mkdir -p shared_prefs && cp /data/local/tmp/{filename} shared_prefs/{filename} && chmod 600 shared_prefs/{filename}'")


def xml_string(name, value):
    escaped = html.escape(value, quote=False)
    escaped = escaped.replace("\t", "&#9;").replace("\n", "&#10;")
    return f'    <string name="{name}">{escaped}</string>'


def pref_text(name):
    out = sh("run-as", PKG, "cat", f"shared_prefs/{name}")
    return out.strip()


def resolve(pkg):
    out = sh(
        "cmd", "package", "resolve-activity", "--brief",
        "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", pkg,
    )
    for line in out.splitlines():
        line = line.strip()
        if "/" in line and " " not in line:
            left, act = line.split("/", 1)
            if act.startswith("."):
                act = left + act
            elif "." not in act:
                act = left + "." + act
            return f"{left}/{act}#0"
    return None


def seed_data():
    packages = {
        "chrome": "com.android.chrome",
        "gmail": "com.google.android.gm",
        "maps": "com.google.android.apps.maps",
        "youtube": "com.google.android.youtube",
        "photos": "com.google.android.apps.photos",
        "calendar": "com.google.android.calendar",
        "camera": "com.android.camera2",
        "clock": "com.android.deskclock",
        "contacts": "com.android.contacts",
        "messages": "com.google.android.apps.messaging",
        "files": "com.google.android.documentsui",
        "music": "com.google.android.apps.youtube.music",
    }
    keys = {}
    for name, pkg in packages.items():
        key = resolve(pkg)
        if key:
            keys[name] = key
            j.log(f"APP {name} {key}")
    if len(keys) < 8:
        raise RuntimeError(f"too few apps resolved: {list(keys)}")

    def pick(*names):
        return [keys[name] for name in names if name in keys]

    folders = [
        ("Social", pick("chrome", "gmail", "messages")),
        ("Travel", pick("maps", "calendar", "youtube")),
        ("Fun", pick("photos", "camera", "music")),
        ("Banking", pick("clock", "files", "contacts")),
    ]
    lines = ["default\tall"]
    for index, (name, members) in enumerate(folders):
        if len(members) >= 2:
            encoded = ",".join(b64url(key) for key in members)
            lines.append(f"tab:folder{index}\t{b64url(name)}\t{encoded}\tfolder\t1")
    tab_apps = pick("youtube", "photos", "camera")
    if len(tab_apps) >= 2:
        lines.append(
            "tab:pinned\t" + b64url("Favorites") + "\t"
            + ",".join(b64url(key) for key in tab_apps) + "\ttab\t1"
        )
    tabs_data = "\n".join(lines)
    j.log("TABS_DATA " + tabs_data.replace("\n", " | ").replace("\t", " / "))
    write_pref("slingshot_drawer_tabs.xml", xml_string("tabs_data", tabs_data))

    now = int(time.time() * 1000)
    hour = 3600 * 1000
    day = 24 * hour
    most_used = [("chrome", 24), ("gmail", 18), ("youtube", 15), ("photos", 12), ("messages", 9)]
    apps_json = {}
    for name, count in most_used:
        if name in keys:
            apps_json[keys[name]] = {"count": count, "last": now - 2 * hour}
    predicted_names = ["maps", "camera", "calendar", "clock"]
    events = []
    for name in predicted_names:
        if name in keys:
            key = keys[name]
            if key not in apps_json:
                apps_json[key] = {"count": 1, "last": now - 20 * 60 * 1000}
            for days_ago in (0, 1, 2, 3):
                ts = now - days_ago * day - (25 * 60 * 1000 if days_ago == 0 else 0)
                events.append({"key": key, "ts": ts})
    usage = json.dumps({"apps": apps_json, "events": events})
    write_pref("slingshot_usage.xml", xml_string("data", usage))
    j.log(f"SEED {len(keys)} apps, {len(events)} events, now={datetime.datetime.utcnow().isoformat()}")


def open_drawer():
    j.adb("shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS", "-n", LAUNCHER_COMPONENT)
    deadline = time.time() + 25
    while time.time() < deadline:
        root = j.dump_ui()
        if j.find_nodes(root, "Personal", exact=True) and j.find_nodes(root, "All apps", exact=True):
            time.sleep(1.0)
            return j.dump_ui()
        time.sleep(1.0)
    j.adb("shell", "input", "swipe", "540", "1900", "540", "700", "300")
    time.sleep(1.5)
    return j.dump_ui()


def tab_labels(root):
    """Labels in the tab row, logged with bounds for debugging."""
    found = []
    for label in ("Personal", "Personal, selected", "All apps", "Communication", "Media", "Games", "Tools", "Other", "Favorites"):
        for node in j.find_nodes(root, label, exact=True):
            box = j.bounds(node)
            if box and 0 <= (box[0] + box[2]) // 2 <= 1080 and 0 <= (box[1] + box[3]) // 2 <= 2200:
                found.append((box[1], box[0], label, box))
    found.sort()
    return [f"{label}@{box}" for _, _, label, box in found]


def tab_anchor_box(root):
    for label in ("Personal", "Personal, selected", "All apps", "Media", "Tools", "Travel", "Other", "Favorites"):
        for node in j.find_nodes(root, label, exact=True):
            box = j.bounds(node)
            if box and 100 <= (box[1] + box[3]) // 2 <= 2200:
                return box
    return None


def scroll_tab_row(direction):
    """Swipe the tab row sideways: 'left' shows later tabs, 'right' shows earlier tabs."""
    root = j.dump_ui()
    box = tab_anchor_box(root)
    if not box:
        return False
    y = (box[1] + box[3]) // 2
    if direction == "left":
        start_x, end_x = 950, 180
    else:
        start_x, end_x = 180, 950
    j.adb("shell", "input", "swipe", str(start_x), str(y), str(end_x), str(y), "350")
    time.sleep(1.0)
    return True


def bring_tab(label, attempts=10):
    """Find a tab chip on screen; swipe the row sideways when it is off screen."""
    for index in range(attempts):
        root = j.dump_ui()
        best = None
        for node in j.find_nodes(root, label, exact=True):
            box = j.bounds(node)
            if not box:
                continue
            cx = (box[0] + box[2]) // 2
            cy = (box[1] + box[3]) // 2
            if 30 <= cx <= 1050 and 100 <= cy <= 2200:
                area = (box[2] - box[0]) * (box[3] - box[1])
                if best is None or area > best[0]:
                    best = (area, node)
        if best is not None:
            return best[1]
        scroll_tab_row("left" if index < attempts // 2 else "right")
    return None


def drag_log(tag):
    """Log drag events written by the app, to check the gesture reached the tab chip."""
    result = subprocess.run(
        [j.ADB, "logcat", "-d", "-s", "SlingshotTabDrag:D", "*:S"],
        capture_output=True, text=True, timeout=30,
    )
    lines = [line.split("SlingshotTabDrag: ", 1)[-1] for line in result.stdout.splitlines() if "SlingshotTabDrag" in line]
    j.log(f"DRAGLOG {tag} " + " || ".join(lines[-40:]))


def drag_points(from_label, to_label):
    src = bring_tab(from_label)
    if src is None:
        raise RuntimeError(f"tab {from_label} not visible")
    dst = bring_tab(to_label)
    if dst is None:
        raise RuntimeError(f"tab {to_label} not visible")
    x1, y1 = j.center(src)
    x2, y2 = j.center(dst)
    j.log(f"DRAG {from_label} ({x1},{y1}) -> {to_label} ({x2},{y2})")
    return x1, y1, x2, y2


def drag_tab(from_label, to_label):
    """Drag a tab chip with the input draganddrop gesture (holds down, then moves)."""
    x1, y1, x2, y2 = drag_points(from_label, to_label)
    sh("logcat", "-c")
    out = j.adb("shell", "input", "draganddrop", str(x1), str(y1), str(x2), str(y2), "2500", timeout=30)
    j.log("DRAG_OUT " + j.short(out))
    time.sleep(1.5)
    drag_log("draganddrop")


def drag_tab_motion(from_label, to_label):
    """Drag a tab chip with a held DOWN, then MOVE steps and UP."""
    x1, y1, x2, y2 = drag_points(from_label, to_label)
    sh("logcat", "-c")
    steps = 12
    cmds = [f"input motionevent DOWN {x1} {y1}", "sleep 1.0"]
    for k in range(1, steps + 1):
        x = x1 + (x2 - x1) * k // steps
        y = y1 + (y2 - y1) * k // steps
        cmds.append(f"input motionevent MOVE {x} {y}")
        cmds.append("sleep 0.08")
    cmds += ["sleep 0.4", f"input motionevent UP {x2} {y2}"]
    out = j.adb("shell", "; ".join(cmds), timeout=40)
    j.log("DRAG_OUT " + j.short(out))
    time.sleep(1.5)
    drag_log("motionevent")


def main():
    seed_data()
    sh("am", "force-stop", PKG)
    time.sleep(1)
    j.adb("shell", "am", "start", "-W", "-n", LAUNCHER_COMPONENT)
    time.sleep(8)

    root = open_drawer()
    j.log("DEFAULT_TABS " + " | ".join(tab_labels(root)))
    j.log("DEFAULT_TEXTS " + " | ".join(j.visible_texts(root, limit=45)))
    shot("drawer-default-order.png")

    folder_node = None
    for node in j.find_nodes(root, "Social", exact=False):
        box = j.bounds(node)
        if box and box[1] > 600:
            folder_node = node
            break
    if folder_node is None:
        for node in j.find_nodes(root, "Social", exact=True):
            folder_node = node
            break
    if folder_node is None:
        raise RuntimeError("Social folder not found: " + " | ".join(j.visible_texts(root, limit=45)))
    j.tap_node(folder_node)
    time.sleep(2.0)
    root = j.dump_ui()
    j.log("FOLDER_TEXTS " + " | ".join(j.visible_texts(root, limit=45)))
    shot("drawer-folder-in-personal.png")
    j.press_back()
    time.sleep(1.2)
    root = j.dump_ui()
    if not j.find_nodes(root, "Personal", exact=True) and not j.find_nodes(root, "Personal, selected", exact=True):
        root = open_drawer()

    before = pref_text("slingshot_app_categories.xml")
    drag_tab("Media", "All apps")
    root = j.dump_ui()
    after = pref_text("slingshot_app_categories.xml")
    j.log("ORDER_BEFORE " + j.short(before.replace("\n", " "), 500))
    j.log("ORDER_AFTER " + j.short(after.replace("\n", " "), 500))
    j.log("CUSTOM_TABS " + " | ".join(tab_labels(root)))
    if "media" not in after:
        j.log("DRAG_RETRY with motionevent")
        drag_tab_motion("Media", "All apps")
        time.sleep(1.5)
        root = j.dump_ui()
        after = pref_text("slingshot_app_categories.xml")
        j.log("ORDER_AFTER_RETRY " + j.short(after.replace("\n", " "), 500))
        j.log("CUSTOM_TABS_RETRY " + " | ".join(tab_labels(root)))
    shot("drawer-custom-order.png")

    for _ in range(4):
        scroll_tab_row("left")
    root = j.dump_ui()
    j.log("END_TABS " + " | ".join(tab_labels(root)))
    shot("drawer-tabs-end.png")

    media = bring_tab("Media")
    if media is None:
        raise RuntimeError("Media tab not found after drag")
    j.tap_node(media)
    time.sleep(2.0)
    root = j.dump_ui()
    selected = [n.get("content-desc") for n in j.find_nodes(root, "Media", exact=False)]
    j.log("SELECTED_DESC " + " | ".join(str(value) for value in selected))
    j.log("SELECTED_PREFS " + j.short(pref_text("slingshot_app_categories.xml").replace("\n", " "), 500))
    time.sleep(1.5)

    sh("am", "force-stop", PKG)
    time.sleep(1.5)
    j.adb("shell", "am", "start", "-W", "-n", LAUNCHER_COMPONENT)
    time.sleep(8)
    root = open_drawer()
    j.log("AFTER_RESTART_TABS " + " | ".join(tab_labels(root)))
    j.log("AFTER_RESTART_TEXTS " + " | ".join(j.visible_texts(root, limit=45)))
    selected_nodes = j.find_nodes(root, "Media, selected", exact=True)
    j.log(f"AFTER_RESTART_SELECTED_NODES {len(selected_nodes)}")
    shot("drawer-selected-tab-restart.png")
    j.log("DONE")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        j.log(f"SCREENSHOT_FAILED: {exc}")
        raise
