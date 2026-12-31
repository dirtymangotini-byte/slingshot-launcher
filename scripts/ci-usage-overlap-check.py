#!/usr/bin/env python3
"""Slingshot 2.0.42: on-device check of the Most used and Predicted overlap rule.

Seeds Most used (Chrome, Gmail, YouTube, Photos, Messages) and a ranked Predicted list whose
top app is also Chrome. With both rows on, Most used keeps Chrome and Predicted must show the
next ranked apps, with no app repeated and the same number of slots.

It also checks:
- the stored usage data is unchanged after the drawer shows the filtered rows;
- with Most used turned off, Predicted shows its full ranked list again (Chrome first);
- a tap on the first Predicted icon opens that app (Maps);
- a long press on it keeps the launcher alive;
- a drawer folder still opens and shows its apps.

Screenshots go to the folder given as the first argument.
"""

import base64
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
LAUNCHER = f"{PKG}/app.lawnchair.LawnchairLauncher"
SHOTS = sys.argv[1] if len(sys.argv) > 1 else "out/screenshots"
os.makedirs(SHOTS, exist_ok=True)

PACKAGES = [
    ("Chrome", "com.android.chrome"),
    ("Gmail", "com.google.android.gm"),
    ("YouTube", "com.google.android.youtube"),
    ("Photos", "com.google.android.apps.photos"),
    ("Messages", "com.google.android.apps.messaging"),
    ("Maps", "com.google.android.apps.maps"),
    ("Camera", "com.android.camera2"),
    ("Calendar", "com.google.android.calendar"),
    ("Clock", "com.android.deskclock"),
    ("Contacts", "com.android.contacts"),
    ("Files", "com.google.android.documentsui"),
    ("YT Music", "com.google.android.apps.youtube.music"),
    ("Drive", "com.google.android.apps.docs"),
]


def sh(*args, timeout=40):
    return j.adb("shell", *args, timeout=timeout)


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


def fail(message):
    raise RuntimeError(message)


def b64url(text):
    return base64.urlsafe_b64encode(text.encode("utf-8")).decode("ascii").rstrip("=")


def write_pref(filename, body):
    local = os.path.join("/tmp", filename)
    with open(local, "w", encoding="utf-8") as handle:
        handle.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
        handle.write("<map>\n" + body + "\n</map>\n")
    j.adb("push", local, f"/data/local/tmp/{filename}")
    sh("run-as", PKG, "sh", "-c",
       f"'mkdir -p shared_prefs && cp /data/local/tmp/{filename} shared_prefs/{filename} && chmod 600 shared_prefs/{filename}'")


def xml_string(name, value):
    escaped = html.escape(value, quote=False)
    escaped = escaped.replace("\t", "&#9;").replace("\n", "&#10;")
    return f'    <string name="{name}">{escaped}</string>'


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
            return f"{left}/{act}#0", left
    return None, None


def usage_raw():
    return sh("run-as", PKG, "cat", "shared_prefs/slingshot_usage.xml").strip()


def seed_data():
    keys = {}
    packages = {}
    for label, pkg in PACKAGES:
        key, package = resolve(pkg)
        if key:
            keys[label] = key
            packages[label] = package
            j.log(f"APP {label} {key}")
    if len(keys) < 11:
        fail(f"too few apps resolved: {list(keys)}")

    most_used = [label for label, _ in PACKAGES if label in keys][:5]
    others = [label for label, _ in PACKAGES if label in keys and label not in most_used][:7]
    if len(most_used) < 5 or len(others) < 6:
        fail(f"not enough apps: most_used={most_used} others={others}")
    # The first Predicted app is the first Most used app, so the same app would appear twice.
    predicted = [most_used[0]] + others
    j.log("SEED_MOST_USED " + ", ".join(most_used))
    j.log("SEED_PREDICTED " + ", ".join(predicted))

    social = [most_used[0], most_used[1], most_used[4]]
    encoded = ",".join(b64url(keys[label]) for label in social)
    tabs_data = "default\tall\n" + "tab:folder0\t" + b64url("Social") + "\t" + encoded + "\tfolder\t1"
    write_pref("slingshot_drawer_tabs.xml", xml_string("tabs_data", tabs_data))

    now = int(time.time() * 1000)
    hour = 3600 * 1000
    day = 24 * hour
    apps_json = {}
    for index, label in enumerate(most_used):
        apps_json[keys[label]] = {"count": 24 - index * 3, "last": now - (index + 1) * 20 * 60 * 1000}
    events = []
    base = now - 25 * 60 * 1000
    for index, label in enumerate(predicted):
        key = keys[label]
        if key not in apps_json:
            apps_json[key] = {"count": 1, "last": base - index * hour}
        for days_ago in range(4):
            events.append({"key": key, "ts": base - days_ago * day - index * hour})
    usage = json.dumps({"apps": apps_json, "events": events})
    write_pref("slingshot_usage.xml", xml_string("data", usage))

    expected_other = [label for label in predicted if label not in most_used]
    return {
        "most_used": most_used,
        "predicted": predicted,
        "expected_predicted_filtered": expected_other[:5],
        "packages": packages,
    }


def row_nodes(root):
    """Return {row title: [(app label, node), ...]} in row order from the UI dump."""
    parents = {child: parent for parent in root.iter() for child in parent}
    rows = {}
    for node in root.iter("node"):
        rid = node.get("resource-id") or ""
        if not rid.endswith("/slingshot_row_apps"):
            continue
        outer = parents.get(node)
        if outer is None:
            continue
        title = ""
        for item in outer.iter("node"):
            if (item.get("resource-id") or "").endswith("/slingshot_row_title"):
                title = (item.get("text") or "").strip()
                break
        icons = []
        for cell in list(node):
            picked = None
            for item in cell.iter("node"):
                text = (item.get("text") or "").strip()
                if text:
                    picked = (text, item)
                    break
            if picked:
                icons.append(picked)
        if not icons:
            for item in node.iter("node"):
                text = (item.get("text") or "").strip()
                if text:
                    icons.append((text, item))
        rows[title] = icons
    return rows


def row_labels(rows, title):
    return [label for label, _ in rows.get(title, [])]


def open_drawer(expected_title):
    deadline = time.time() + 30
    while time.time() < deadline:
        j.adb("shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS", "-n", LAUNCHER, timeout=35)
        time.sleep(1.5)
        root = j.dump_ui()
        if expected_title in row_nodes(root):
            time.sleep(1.2)
            return j.dump_ui()
        time.sleep(1.0)
    raise RuntimeError("drawer rows not found: " + " | ".join(j.visible_texts(j.dump_ui(), limit=45)))


def main():
    seed = seed_data()
    sh("am", "force-stop", PKG)
    time.sleep(1.2)
    j.adb("shell", "am", "start", "-W", "-n", LAUNCHER, timeout=35)
    time.sleep(8)
    usage_before = usage_raw()

    root = open_drawer("Predicted")
    rows = row_nodes(root)
    if "Most used" not in rows or "Predicted" not in rows:
        fail("both rows must show: " + str(list(rows.keys())))
    most_used = row_labels(rows, "Most used")
    predicted = row_labels(rows, "Predicted")
    j.log("ROW most_used=" + ", ".join(most_used))
    j.log("ROW predicted=" + ", ".join(predicted))

    expected_most = seed["most_used"]
    overlap_app = expected_most[0]
    if most_used != expected_most:
        fail(f"Most used changed: expected {expected_most}, got {most_used}")
    if overlap_app not in most_used:
        fail(f"overlap app {overlap_app} is not in Most used: {most_used}")
    repeated = sorted(set(most_used) & set(predicted))
    if repeated:
        fail(f"same app shown in both rows: {repeated}; most_used={most_used} predicted={predicted}")
    if predicted != seed["expected_predicted_filtered"]:
        fail(
            "Predicted did not fill with the next ranked apps: expected "
            + str(seed["expected_predicted_filtered"]) + ", got " + str(predicted)
        )
    if len(predicted) != 5:
        fail(f"Predicted must keep 5 slots, got {len(predicted)}: {predicted}")
    usage_after = usage_raw()
    if usage_after != usage_before:
        fail("stored usage data changed after showing the rows")
    j.log("CHECK overlap: Most used keeps " + overlap_app + " and Predicted shows " + ", ".join(predicted))
    shot("usage-overlap-predicted.png")

    # Turn Most used off through the real settings switch. Predicted must show its full list.
    j.open_settings("app-drawer", "Show most used apps")
    j.set_switch("Show most used apps", False, "usage overlap most used off")
    root = open_drawer("Predicted")
    rows = row_nodes(root)
    if "Most used" in rows:
        fail("Most used row still shows after turning it off")
    full_predicted = row_labels(rows, "Predicted")
    j.log("ROW predicted_without_most_used=" + ", ".join(full_predicted))
    expected_full = seed["predicted"][:5]
    if full_predicted != expected_full:
        fail(f"Predicted with Most used off should be {expected_full}, got {full_predicted}")
    if full_predicted[0] != overlap_app:
        fail(f"overlap app {overlap_app} should be first when Most used is off: {full_predicted}")
    shot("usage-overlap-most-used-off.png")
    j.open_settings("app-drawer", "Show most used apps")
    j.set_switch("Show most used apps", True, "usage overlap most used back on")

    # Tap the first Predicted icon: it must open Maps, the app shown at that slot.
    root = open_drawer("Predicted")
    rows = row_nodes(root)
    first_label, first_node = rows["Predicted"][0]
    tap_package = seed["packages"][first_label]
    j.log(f"TAP {first_label} -> {tap_package}")
    j.tap_node(first_node)
    line = ""
    deadline = time.time() + 15
    while time.time() < deadline:
        line = j.resumed()
        if tap_package in line:
            break
        time.sleep(0.7)
    if tap_package not in line:
        fail(f"tap on Predicted slot {first_label} did not open {tap_package}: {j.short(line)}")
    j.log("CHECK tap: " + first_label + " opened " + tap_package)
    sh("am", "force-stop", tap_package)
    time.sleep(1.2)

    # Long press the first Predicted icon: the launcher must stay alive and the drawer usable.
    root = open_drawer("Predicted")
    rows = row_nodes(root)
    _, first_node = rows["Predicted"][0]
    x, y = j.center(first_node)
    sh("input", "swipe", str(x), str(y), str(x), str(y), "900")
    time.sleep(1.5)
    if not sh("pidof", PKG).strip():
        fail("launcher process died after a long press on the Predicted row")
    j.press_back()
    time.sleep(1.2)
    if PKG not in j.resumed():
        j.adb("shell", "am", "start", "-W", "-n", LAUNCHER, timeout=35)
        time.sleep(2)
    root = open_drawer("Predicted")
    if "Predicted" not in row_nodes(root):
        fail("Predicted row is gone after the long press")
    j.log("CHECK long press: launcher alive and drawer still shows the rows")

    # Drawer folder: still opens and shows its apps.
    root = j.dump_ui()
    folder = None
    for _ in range(6):
        nodes = j.find_nodes(root, "Social", exact=True)
        if nodes:
            folder = nodes[0]
            break
        sh("input", "swipe", "540", "1700", "540", "900", "300")
        time.sleep(1.2)
        root = j.dump_ui()
    if folder is None:
        fail("Social folder not found: " + " | ".join(j.visible_texts(root, limit=45)))
    j.tap_node(folder)
    time.sleep(1.8)
    root = j.dump_ui()
    texts = j.visible_texts(root, limit=60)
    for wanted in ("Social", seed["most_used"][0], seed["most_used"][1], seed["most_used"][4]):
        if not any(wanted.lower() in str(value).lower() for value in texts):
            fail(f"folder is missing {wanted}: {texts}")
    j.log("CHECK folder: Social folder opens with its apps")
    shot("usage-overlap-folder.png")
    j.press_back()
    time.sleep(1.2)
    j.log("USAGE_OVERLAP_CHECK PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        j.log(f"USAGE_OVERLAP_CHECK_FAILED: {exc}")
        raise
