#!/usr/bin/env python3
"""Slingshot 2.0.42: on-device check of named places and place-bound rules.

Seeds launch events at five places (Home, Work, and three other places) plus location
permission. Checks:
- the Places screen lists the learned places with launch count, last seen and distance;
- the three other places can be renamed through the UI (Gym, Tesco, Park);
- a rule can be bound to one named place (At Gym) and saved with the place id and name;
- the list row has a spoken label and the rename/forget controls;
- with location permission off, the screen says places need location and offers the button.

Screenshots go to the folder given as the first argument.
"""

import html
import tempfile
import importlib.util
import json
import os
import sqlite3
import subprocess
import sys
import time
from datetime import datetime, timedelta, timezone

HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = importlib.util.spec_from_file_location(
    "journey", os.path.join(HERE, "ci-feature-journey.py")
)
j = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(j)

PKG = j.PKG
SHOTS = sys.argv[1] if len(sys.argv) > 1 else "out/screenshots"
os.makedirs(SHOTS, exist_ok=True)

PACKAGES = [
    ("Chrome", "com.android.chrome"),
    ("Gmail", "com.google.android.gm"),
    ("YouTube", "com.google.android.youtube"),
    ("Maps", "com.google.android.apps.maps"),
    ("Photos", "com.google.android.apps.photos"),
    ("Messages", "com.google.android.apps.messaging"),
    ("Camera", "com.android.camera2"),
    ("Calendar", "com.google.android.calendar"),
    ("Clock", "com.android.deskclock"),
    ("Contacts", "com.android.contacts"),
    ("Files", "com.google.android.documentsui"),
]

PLACES = [
    ("Home", 51.5000, -0.1200, 23, False, 3),
    ("Work", 51.5200, -0.1000, 10, True, 3),
    ("Gym", 51.5100, -0.1300, 19, False, 3),
    ("Tesco", 51.4900, -0.1500, 19, False, 2),
    ("Park", 51.5300, -0.1400, 19, False, 2),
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


def past_millis(hour, need_weekday, count, used):
    now = datetime.now(timezone.utc)
    found = []
    for ago in range(1, 21):
        day = now - timedelta(days=ago)
        if need_weekday and day.weekday() >= 5:
            continue
        moment = day.replace(hour=hour, minute=0, second=0, microsecond=0)
        stamp = int(moment.timestamp() * 1000)
        if stamp > int(time.time() * 1000) - 120_000:
            continue
        if stamp in used:
            continue
        used.add(stamp)
        found.append(stamp)
        if len(found) >= count:
            break
    if len(found) < count:
        fail(f"could not build {count} past timestamps for hour {hour}")
    return found


def seed_data():
    keys = {}
    for label, pkg in PACKAGES:
        key, package = resolve(pkg)
        if key:
            keys[label] = key
            j.log(f"APP {label} {key}")
    if len(keys) < 9:
        fail(f"too few apps resolved: {list(keys)}")
    app_keys = [keys[label] for label, _ in PACKAGES if label in keys]

    used = set()
    events = []
    apps = {}
    index = 0
    for name, lat, lon, hour, weekday, count in PLACES:
        stamps = past_millis(hour, weekday, count, used)
        for offset, stamp in enumerate(stamps):
            key = app_keys[index % len(app_keys)]
            index += 1
            events.append({"key": key, "ts": stamp, "lat": lat, "lon": lon})
            entry = apps.setdefault(key, {"count": 0, "last": 0})
            entry["count"] += 1
            entry["last"] = max(entry["last"], stamp)
    for key in app_keys:
        if key not in apps:
            apps[key] = {"count": 1, "last": events[0]["ts"]}

    usage = json.dumps({"apps": apps, "events": events})
    write_pref("slingshot_usage.xml", xml_string("data", usage))
    write_pref(
        "com.android.launcher3.prefs.xml",
        '    <boolean name="pref_usageLocationEnabled" value="true" />',
    )
    j.log(f"SEED {len(events)} events at {len(PLACES)} places")


def tap_text(label, exact=True, contains=False, scroll=False, stage=""):
    if scroll:
        root, nodes = j.scroll_find(label, exact=exact, contains=contains, timeout=8)
    else:
        root, nodes = j.wait_text(label, exact=exact, contains=contains, timeout=12)
        visible = [n for n in nodes if j.tap_visible([n]) is not None]
        nodes = visible or nodes
    if not nodes:
        fail(f"{stage}: text {label!r} not found; visible={j.visible_texts(root, limit=40)}")
    j.tap_node(nodes[0])
    time.sleep(0.6)


def find_edit(root):
    for node in root.iter("node"):
        cls = node.get("class") or ""
        if "EditText" in cls:
            return node
    return None


def rename_place(auto_name, new_name):
    j.log(f"RENAME {auto_name} -> {new_name}")
    root, _ = j.scroll_find(f"Rename {auto_name}", timeout=8)
    nodes = j.find_nodes(root, f"Rename {auto_name}")
    if not nodes:
        fail(f"Rename {auto_name} button not found")
    j.tap_node(nodes[0])
    time.sleep(0.8)
    root, _ = j.wait_text("Place name", timeout=10)
    edit = find_edit(root)
    if edit is None:
        fail("rename text field not found: " + " | ".join(j.visible_texts(root, limit=30)))
    j.tap_node(edit)
    sh("input", "text", new_name)
    time.sleep(0.6)
    ime = sh("dumpsys", "input_method")
    if "mInputShown=true" in ime:
        sh("input", "keyevent", "4")
        time.sleep(0.6)
    root = j.dump_ui()
    save = j.find_nodes(root, "Save")
    if not save:
        fail("rename Save button not found: " + " | ".join(j.visible_texts(root, limit=30)))
    j.tap_node(save[0])
    time.sleep(1.0)
    j.wait_text(f"Rename {new_name}", timeout=12, scroll=True)


def dialog_find(label, exact=True, contains=False):
    """Find a row inside a scrollable dialog."""
    for _ in range(6):
        root = j.dump_ui()
        nodes = j.find_nodes(root, label, exact=exact, contains=contains)
        visible = [n for n in nodes if j.tap_visible([n]) is not None]
        if visible:
            return root, visible
        sh("input", "swipe", "540", "1600", "540", "1000", "350")
        time.sleep(0.5)
    return root, []


def main():
    seed_data()
    sh("pm", "grant", PKG, "android.permission.ACCESS_COARSE_LOCATION")
    sh("am", "force-stop", PKG)
    time.sleep(1.2)

    # Places screen: five places, three other places renamed through the UI.
    j.open_settings("slingshot-places", "Places learned on this phone")
    time.sleep(1.0)
    rename_place("Place 1", "Gym")
    rename_place("Place 2", "Tesco")
    rename_place("Place 3", "Park")
    j.scroll_to_top()
    time.sleep(1.0)
    root = j.dump_ui()
    texts = j.visible_texts(root, limit=120)
    joined = " | ".join(texts)
    for wanted in ("Home", "Work", "Gym", "Tesco", "Park"):
        if wanted not in joined:
            fail(f"place {wanted} missing from places list: {joined}")
    for wanted in ("Rename Gym", "Forget Gym", "Rename Tesco", "Forget Tesco", "Rename Park", "Forget Park"):
        if not any(wanted in text for text in texts):
            fail(f"places row control missing {wanted}: {joined}")
    if not any("launches" in text for text in texts):
        fail(f"launch counts missing from places list: {joined}")
    if not any("Last seen" in text for text in texts):
        fail(f"last seen missing from places list: {joined}")
    if not any(" from Home" in text or " from here" in text or "not known" in text for text in texts):
        fail(f"distance hint missing from places list: {joined}")
    described = 0
    for node in root.iter("node"):
        desc = node.get("content-desc") or ""
        if any("," in desc and name in desc for name in ("Home", "Work", "Gym", "Tesco", "Park")):
            described += 1
    if described < 5:
        fail(f"expected spoken row labels for all 5 places, got {described}")
    j.log("CHECK places: Home, Work, Gym, Tesco and Park listed with counts, last seen, distance and row labels")
    shot("places-named.png")

    # Rule bound to one named place: At Gym, suggest Chrome.
    j.open_settings("slingshot-rules", "App rules")
    tap_text("Add rule", stage="rules")
    j.wait_text("New rule", timeout=10)
    tap_text("Add condition", stage="new rule")
    j.wait_text("Add a condition", timeout=10)
    root, nodes = dialog_find("Place (home, work, or a named place)")
    if not nodes:
        fail("place condition type not found: " + " | ".join(j.visible_texts(root, limit=40)))
    j.tap_node(nodes[0])
    time.sleep(0.8)
    root, nodes = dialog_find("At Gym")
    if not nodes:
        fail("At Gym option not found: " + " | ".join(j.visible_texts(root, limit=40)))
    j.tap_node(nodes[0])
    time.sleep(0.5)
    tap_text("Save rule", stage="place condition")
    time.sleep(0.8)
    root = j.dump_ui()
    if not any("at Gym" in text for text in j.visible_texts(root, limit=60)):
        fail("place condition did not show at Gym: " + " | ".join(j.visible_texts(root, limit=60)))
    tap_text("Pick apps", stage="new rule")
    j.wait_text("Pick apps", timeout=10)
    tap_text("Chrome", stage="app picker")
    tap_text("Done", stage="app picker")
    time.sleep(0.6)
    j.wait_text("Apps: Chrome", timeout=8)
    tap_text("Save rule", stage="new rule")
    time.sleep(1.0)
    root, nodes = j.scroll_find("suggest Chrome", contains=True, timeout=8)
    texts = j.visible_texts(j.dump_ui(), limit=120)
    joined = " | ".join(texts)
    if "At Gym" not in joined or "Chrome" not in joined:
        fail("saved rule not shown with At Gym and Chrome: " + joined)
    j.log("CHECK rule: saved rule shows At Gym and Chrome")
    shot("rule-bound-gym.png")

    # Stored rule has the specific place id and name. Copy the database and its WAL files
    # so recent writes are visible, then read the rule JSON.
    db_dir = tempfile.mkdtemp(prefix="places_db_")
    for name in ("launcher.db", "launcher.db-wal", "launcher.db-shm"):
        part = subprocess.run(
            [j.ADB, "exec-out", "run-as", PKG, "cat", "databases/" + name],
            capture_output=True, timeout=40,
        )
        if part.returncode == 0 and part.stdout:
            with open(os.path.join(db_dir, name), "wb") as handle:
                handle.write(part.stdout)
    conn = sqlite3.connect(os.path.join(db_dir, "launcher.db"))
    try:
        rows = conn.execute("select rule_json from prediction_automation_rules").fetchall()
    finally:
        conn.close()
    stored = "\n".join(row[0] for row in rows)
    j.log("STORED_RULES " + stored[:600])
    if any(r[0].strip().startswith("p_") for r in rows) is False and '"placeId":"p_' not in stored:
        fail("stored rule does not contain a place id p_...: " + stored[:400])
    if '"placeName":"Gym"' not in stored:
        fail("stored rule does not contain placeName Gym: " + stored[:400])
    j.log("CHECK rule storage: placeId p_... and placeName Gym saved in the rule")

    # Location permission off: clear line and shortcut to permission.
    sh("pm", "revoke", PKG, "android.permission.ACCESS_COARSE_LOCATION")
    sh("am", "force-stop", PKG)
    time.sleep(1.2)
    j.open_settings("slingshot-places", "Places need location")
    root = j.dump_ui()
    texts = j.visible_texts(root, limit=80)
    joined = " | ".join(texts)
    if "Places need location" not in joined:
        fail("no-permission line missing: " + joined)
    if not any("Allow location" in text for text in texts):
        fail("Allow location shortcut missing: " + joined)
    j.log("CHECK no permission: places need location line and Allow location button show")
    shot("places-needs-location.png")
    sh("pm", "grant", PKG, "android.permission.ACCESS_COARSE_LOCATION")
    j.log("PLACES_CHECK PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        j.log(f"PLACES_CHECK_FAILED: {exc}")
        raise
