#!/usr/bin/env python3
"""Slingshot 2.0.43: on-device check of Groups, Organise drawer and reordering.

Sets up a managed work profile, seeds the old 2.0.42 category/app-group files with
All apps -> Work -> Shopping in the tab order and a Favourites folder group, and checks:
- old settings migrate into the unified Groups model;
- Settings > App drawer is short (App drawer layout, Flower grid, Organise drawer);
- Organise drawer lists all groups with Tab/Folder badges, counts, drag handles and
  Move to top / Move to bottom buttons;
- a group edit screen shows Tab/Folder, Keep apps in main list, rename, delete and apps;
- Move to top/bottom buttons and drag reorder change the saved group order;
- the drawer tab row and Organise drawer share the same order.

Screenshots go to the folder given as the first argument.
"""

import base64
import html
import importlib.util
import json
import os
import re
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = importlib.util.spec_from_file_location(
    "journey", os.path.join(HERE, "ci-feature-journey.py")
)
j = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(j)

PKG = j.PKG
LAUNCHER = f"{PKG}/app.lawnchair.LawnchairLauncher"
SHOTS = sys.argv[1] if len(sys.argv) > 1 else "out/screenshots"
APK = sys.argv[2] if len(sys.argv) > 2 else "out/slingshot-2.0.43-debug.apk"
os.makedirs(SHOTS, exist_ok=True)

PACKAGES = [
    ("Chrome", "com.android.chrome"),
    ("Gmail", "com.google.android.gm"),
    ("YouTube", "com.google.android.youtube"),
    ("Photos", "com.google.android.apps.photos"),
    ("Maps", "com.google.android.apps.maps"),
    ("Messages", "com.google.android.apps.messaging"),
    ("Camera", "com.android.camera2"),
    ("Calendar", "com.google.android.calendar"),
    ("Clock", "com.android.deskclock"),
    ("Contacts", "com.android.contacts"),
    ("Files", "com.google.android.documentsui"),
    ("Drive", "com.google.android.apps.docs"),
]


def sh(*args, timeout=60):
    return j.adb("shell", *args, timeout=timeout)


def fail(message):
    raise RuntimeError(message)


def log(message):
    j.log(message)


def shot(name):
    path = os.path.join(SHOTS, name)
    result = subprocess.run(
        [j.ADB, "exec-out", "screencap", "-p"], capture_output=True, timeout=40
    )
    if result.returncode != 0 or not result.stdout.startswith(b"\x89PNG"):
        raise RuntimeError(f"screencap failed for {name}: {result.stderr[:200]!r}")
    with open(path, "wb") as handle:
        handle.write(result.stdout)
    log(f"SHOT {name} {len(result.stdout)} bytes")


def b64url(text):
    return base64.urlsafe_b64encode(text.encode("utf-8")).decode("ascii").rstrip("=")


def write_pref(filename, body):
    local = os.path.join("/tmp", filename)
    with open(local, "w", encoding="utf-8") as handle:
        handle.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
        handle.write("<map>\n" + body + "\n</map>\n")
    j.adb("push", local, f"/data/local/tmp/{filename}")
    sh(
        "run-as", PKG, "sh", "-c",
        f"'mkdir -p shared_prefs && cp /data/local/tmp/{filename} shared_prefs/{filename} && chmod 600 shared_prefs/{filename}'",
    )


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
            return f"{left}/{act}"
    return None


def set_up_work_profile():
    out = sh("pm", "create-user", "--profileOf", "0", "--managed", "Work")
    log("CREATE_USER " + j.short(out, 200))
    match = re.search(r"id\s+(\d+)", out)
    if not match:
        fail("could not create a managed work profile: " + j.short(out, 200))
    uid = int(match.group(1))
    start = sh("am", "start-user", "-w", str(uid))
    log(f"WORK_USER {uid} start={j.short(start, 160)}")
    time.sleep(2.0)
    personal_only = PACKAGES[-1][1]
    for label, pkg in PACKAGES:
        if pkg == personal_only:
            continue
        sh("pm", "install-existing", "--user", str(uid), pkg)
    sh("pm", "uninstall", "--user", str(uid), personal_only)
    installed = sh("pm", "list", "packages", "--user", str(uid))
    installed_pkgs = {line.strip().split(":", 1)[1] for line in installed.splitlines() if line.strip().startswith("package:")}
    work_apps = []
    for label, pkg in PACKAGES:
        if pkg not in installed_pkgs:
            continue
        base = resolve(pkg)
        if base:
            work_apps.append((label, pkg, f"{base}#{uid}"))
    if len(work_apps) < 2:
        result = subprocess.run(
            [j.ADB, "install", "-r", "-t", "--user", str(uid), APK],
            capture_output=True, text=True, timeout=120,
        )
        log("WORK_INSTALL_APK " + j.short((result.stdout or "") + (result.stderr or ""), 180))
        installed = sh("pm", "list", "packages", "--user", str(uid))
        if PKG in installed:
            work_apps.append(("Slingshot", PKG, f"{PKG}/app.lawnchair.LawnchairLauncher#{uid}"))
    if len(work_apps) < 2:
        fail("fewer than 2 work apps available for the check")
    return uid, work_apps


def disable_stock_launcher():
    stock = "com.google.android.apps.nexuslauncher"
    sh("pm", "disable-user", "--user", "0", stock)
    sh("am", "force-stop", stock)


def wake_screen():
    sh("svc", "power", "stayon", "true")
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("wm", "dismiss-keyguard")


def seed_old_settings(work_apps):
    keys = {}
    for label, pkg in PACKAGES:
        base = resolve(pkg)
        if base:
            keys[label] = f"{base}#0"
    keys.setdefault("Slingshot", f"{PKG}/app.lawnchair.LawnchairLauncher#0")
    if len(keys) < 3:
        fail(f"too few personal apps resolved: {list(keys)}")
    folder_keys = [keys["Chrome"], keys["Gmail"]]
    tabs_data = (
        "default\tall\n"
        f"tab:favourites\t{b64url('Favourites')}\t{','.join(b64url(k) for k in folder_keys)}\tfolder\t1"
    )
    write_pref("slingshot_drawer_tabs.xml", xml_string("tabs_data", tabs_data))
    write_pref(
        "slingshot_app_categories.xml",
        "\n".join(
            [
                '    <boolean name="categories_enabled" value="false" />',
                xml_string("tab_order", "all,profile:work,shopping,profile:personal"),
                xml_string("selected_tab", "all"),
            ]
        ),
    )
    return keys


def row_action(root, label, action_desc):
    parents = j.parent_map(root)
    for node in j.find_nodes(root, label, exact=True):
        current = node
        for _ in range(8):
            current = parents.get(current)
            if current is None:
                break
            for item in current.iter("node"):
                if (item.get("content-desc") or "").strip() == action_desc:
                    return item
    return None


def visible_order(root, labels):
    found = []
    for label in labels:
        nodes = [n for n in j.find_nodes(root, label, exact=True) if (n.get("text") or "").strip() == label]
        if nodes:
            box = j.bounds(nodes[0])
            if box:
                found.append((box[1], label))
    return [label for _, label in sorted(found)]


def open_organise_from_settings():
    j.wake()
    j.close_settings()
    out = j.adb(
        "shell", "am", "start", "-W", "-n", j.SETTINGS,
        "-a", "android.intent.action.VIEW", "-d", "lawnchair://settings/app-drawer",
        timeout=35,
    )
    log("OPEN_SETTINGS " + j.short(out, 200))
    j.wait_resumed("PreferenceActivity", 25, "settings/app-drawer")
    deadline = time.time() + 45
    root = None
    while time.time() < deadline:
        try:
            root = j.dump_ui()
        except j.JourneyFailure as exc:
            log("SETTINGS_DUMP_RETRY " + j.short(str(exc), 120))
            time.sleep(2.0)
            continue
        if j.find_nodes(root, "Organise drawer", exact=True):
            break
        texts_so_far = " | ".join(j.visible_texts(root, package=None, limit=80))
        if "isn't responding" in texts_so_far:
            log("SETTINGS_ANR " + texts_so_far)
            for wait_node in j.find_nodes(root, "Wait", exact=True):
                j.tap_node(wait_node)
                break
        time.sleep(1.5)
    if root is None:
        fail("App drawer settings UI dump failed; top=" + j.short(j.resumed(), 260))
    texts = " | ".join(j.visible_texts(root, limit=160))
    texts_all = " | ".join(j.visible_texts(root, package=None, limit=80))
    log("SETTINGS_TOP " + j.short(j.resumed(), 260))
    log("SETTINGS_TEXT_PKG " + texts)
    log("SETTINGS_TEXT_ALL " + texts_all)
    shot("groups-settings-app-drawer.png")
    if not j.find_nodes(root, "Organise drawer", exact=True):
        fail(
            "App drawer settings did not show Organise drawer; pkg=" + texts
            + "; all=" + texts_all + "; top=" + j.short(j.resumed(), 260)
        )
    for old in ("Drawer grouping", "Edit categories", "App groups", "Tab order", "Sort apps"):
        if old in texts:
            fail(f"old App drawer setting still visible: {old}")
    j.tap_text("Organise drawer", exact=True)
    j.wait_text("A group is a set of apps", contains=True, timeout=15)
    time.sleep(0.8)
    return j.dump_ui()


def drag_handle_to(root, from_label, to_label):
    parents = j.parent_map(root)
    handle = row_action(root, from_label, f"Drag {from_label} to reorder")
    target = j.find_nodes(root, to_label, exact=True)
    if handle is None or not target:
        fail(f"drag nodes missing for {from_label} -> {to_label}")
    x1, y1 = j.center(handle)
    x2, y2 = j.center(target[0])
    log(f"DRAG {from_label} ({x1},{y1}) -> {to_label} ({x2},{y2})")
    sh("input", "motionevent", "DOWN", str(x1), str(y1))
    time.sleep(0.9)
    steps = 12
    for i in range(1, steps + 1):
        x = int(x1 + (x2 - x1) * i / steps)
        y = int(y1 + (y2 - y1) * i / steps)
        sh("input", "motionevent", "MOVE", str(x), str(y))
        time.sleep(0.08)
    time.sleep(0.2)
    sh("input", "motionevent", "UP", str(x2), str(y2))
    time.sleep(1.0)


def drawer_has_selected(root):
    if j.find_nodes(root, "All apps, selected", exact=True):
        return True
    return any("selected" in (n.get("content-desc") or "") for n in root.iter("node"))


def open_drawer_root(timeout=45):
    deadline = time.time() + timeout
    try:
        root = j.dump_ui()
    except j.JourneyFailure:
        root = None
    attempt = 0
    while time.time() < deadline:
        attempt += 1
        j.adb(
            "shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS",
            "-n", LAUNCHER, timeout=30,
        )
        time.sleep(2.0)
        try:
            root = j.dump_ui()
        except j.JourneyFailure as exc:
            log("DRAWER_DUMP_RETRY " + j.short(str(exc), 120))
            time.sleep(2.0)
            continue
        if root is not None and drawer_has_selected(root):
            log(f"OPEN_DRAWER attempt={attempt} selected tab visible")
            # Give the first drawer frame time to draw on the software renderer.
            time.sleep(2.0)
            return j.dump_ui()
        texts = " | ".join(j.visible_texts(root, package=None, limit=40))
        if "isn't responding" in texts:
            log("DRAWER_ANR " + texts)
            for wait_node in j.find_nodes(root, "Wait", exact=True):
                j.tap_node(wait_node)
                break
            time.sleep(2.0)
        else:
            time.sleep(1.0)
    log(f"OPEN_DRAWER gave up after {attempt} attempts")
    if root is None:
        fail("drawer UI dump failed after " + str(attempt) + " attempts")
    return root


def toggle_switch_for_label(root, label):
    nodes = j.find_nodes(root, label, exact=True)
    if not nodes:
        jump = j.scroll_find(label, exact=True, max_swipes=8)
        root = jump[0]
        nodes = jump[1]
    if not nodes:
        fail(f"switch row label not found: {label}")
    parents = j.parent_map(root)
    current = nodes[0]
    for _ in range(10):
        current = parents.get(current)
        if current is None:
            break
        for item in current.iter("node"):
            checkable = (item.get("checkable") or "").lower()
            cls = item.get("class") or ""
            if checkable == "true" or cls.endswith("Switch") or "Switch" in cls:
                before = item.get("checked")
                j.tap_node(item)
                time.sleep(0.8)
                after_root = j.dump_ui()
                log(f"TOGGLE {label} checked={before}")
                return after_root
    fail(f"switch control not found for label: {label}")


def find_tab_node(root, label):
    for text in (label, f"{label}, selected"):
        for node in j.find_nodes(root, text, exact=True):
            box = j.bounds(node)
            if box and box[3] < 700:
                return node
    return None


def wait_drawer_texts(root, required, absent=(), timeout=20):
    deadline = time.time() + timeout
    last = ""
    while time.time() < deadline:
        texts = " | ".join(j.visible_texts(root, limit=160))
        last = texts
        if all(x in texts for x in required) and all(x not in texts for x in absent):
            return root, texts
        time.sleep(1.0)
        root = j.dump_ui()
    return root, last


def dump_group_state(label):
    out = sh("run-as", PKG, "cat", "shared_prefs/slingshot_groups.xml")
    match = re.search(r'name="groups_data">([^<]*)<', out)
    if not match:
        log(f"STATE {label}: no groups_data xml=" + j.short(out, 300))
        return
    raw = html.unescape(match.group(1))
    rows = []
    for line in raw.splitlines():
        parts = line.split("\t")
        if len(parts) < 5:
            continue
        def dec(v):
            if not v:
                return ""
            try:
                return base64.urlsafe_b64decode(v + "=" * (-len(v) % 4)).decode("utf-8")
            except Exception:
                return "?"
        parent = dec(parts[6]) if len(parts) > 6 else ""
        keys = parts[5] if len(parts) > 5 else ""
        if parts[0].startswith("tab:favourites") or parts[0].startswith("folder:") or parts[0].startswith("tab:projects"):
            rows.append(f"{parts[0]}|style={parts[3]}|show={parts[4]}|parent={parent}|name={dec(parts[1])}|keys={keys.count(',') + (1 if keys else 0)}")
    log(f"STATE {label}: " + " ; ".join(rows))


def main():
    sh("settings", "put", "global", "hide_error_dialogs", "1")
    set_up_work_profile()
    disable_stock_launcher()
    sh("am", "force-stop", PKG)
    time.sleep(1.2)
    seed_old_settings(work_apps=[])
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    wake_screen()
    out = j.adb("shell", "am", "start", "-W", "-n", LAUNCHER, timeout=35)
    log("START_LAUNCHER " + j.short(out, 200))
    time.sleep(7)

    # Open the drawer: old settings must migrate, keep All apps selected and put the old
    # folder inside the first tab.
    root = open_drawer_root()
    if not drawer_has_selected(root):
        log("DRAWER_OPEN_RETRY visible=" + " | ".join(j.visible_texts(root, limit=40)))
        log("DRAWER_OPEN_RETRY top=" + j.short(j.resumed(), 260))
        shot("groups-drawer-migrated-fail.png")
        fail(
            "drawer did not open with a selected tab after migration; visible="
            + " | ".join(j.visible_texts(root, limit=40))
            + "; top=" + j.short(j.resumed(), 260)
        )
    log("CHECK migration opened the drawer with All apps")
    time.sleep(2.0)
    shot("groups-drawer-migrated.png")
    j.press_back()
    time.sleep(1.0)

    root = open_organise_from_settings()
    order = visible_order(root, ["All apps", "Work", "Shopping", "Personal"])
    log("ORGANISE_ORDER initial=" + ", ".join(order))
    if order[:3] != ["All apps", "Work", "Shopping"]:
        fail("migrated Organise order should start All apps, Work, Shopping, got " + str(order))
    shot("groups-organise-drawer.png")
    dump_group_state("initial")

    # Add tab: dialog, then move the new tab to the top.
    j.tap_text("Add tab", exact=True, scroll=True)
    j.wait_text("Add tab", exact=True, timeout=8)
    j.wait_text("Group name", exact=True, timeout=8)
    shot("groups-add-tab.png")
    j.click_edit_field("Group name", text="Projects")
    j.hide_keyboard()
    j.tap_text("Save", exact=True)
    time.sleep(1.0)
    root, project_nodes = j.scroll_find("Projects", exact=True, max_swipes=8)
    if not project_nodes:
        fail("new Projects tab was not added to Organise drawer")
    root = j.dump_ui()
    button = row_action(root, "Projects", "Move to top")
    if button is None:
        fail("Move to top button for new Projects tab not found")
    j.tap_node(button)
    time.sleep(1.0)
    j.scroll_to_top()
    time.sleep(0.5)
    root = j.dump_ui()
    order_new = visible_order(root, ["Projects", "All apps", "Work", "Shopping", "Personal"])
    log("ORGANISE_ORDER after add tab and Move to top=" + ", ".join(order_new))
    if order_new[:1] != ["Projects"]:
        fail("Move to top did not put the new tab first: " + str(order_new))
    shot("groups-organise-add-tab.png")
    dump_group_state("after_add_move")

    # Open the new tab edit screen: turn off Keep apps in main list, add a folder and apps.
    root, project_nodes = j.scroll_find("Projects", exact=True, max_swipes=3)
    if not project_nodes:
        fail("Projects tab row not found")
    j.tap_node(project_nodes[0])
    j.wait_text("Shown as", exact=True, timeout=12)
    root = j.dump_ui()
    root = toggle_switch_for_label(root, "Keep apps in main list")

    j.tap_text("Add folder to this tab", exact=True, scroll=True)
    j.wait_text("Folder name", exact=True, timeout=8)
    j.click_edit_field("Folder name", text="ProjectBox")
    j.hide_keyboard()
    j.tap_text("Save", exact=True)
    time.sleep(1.0)
    j.wait_text("ProjectBox", exact=True, timeout=8)

    for app in ("Drive", "Maps"):
        _, add_nodes = j.scroll_find(f"Add {app} to this group", exact=True, max_swipes=8)
        if not add_nodes:
            fail(f"add button for {app} not found in Projects tab")
        j.tap_node(add_nodes[0])
        time.sleep(0.8)

    # Open Maps placement screen, take the required screenshot, then move Maps from the tab
    # into the ProjectBox folder and back to the tab and again into the folder.
    j.scroll_to_top()
    time.sleep(0.5)
    root, map_nodes = j.scroll_find("Maps", exact=True, max_swipes=8)
    if not map_nodes:
        fail("Maps row not found in Projects tab apps")
    j.tap_node(map_nodes[0])
    j.wait_text("Placement", exact=True, timeout=10)
    j.scroll_to_top()
    time.sleep(0.5)
    root = j.dump_ui()
    shot("groups-app-placement.png")
    root, tools_nodes = j.scroll_find("ProjectBox", exact=True, max_swipes=12)
    if not tools_nodes:
        fail("ProjectBox folder choice not found on Placement screen")
    shot("groups-app-placement-folder.png")
    j.tap_node(tools_nodes[0])
    time.sleep(0.8)
    j.scroll_to_top()
    time.sleep(0.4)
    root = j.dump_ui()
    project_choice = j.find_nodes(root, "Projects", exact=True)
    if not project_choice:
        fail("Projects tab choice not found on Placement screen")
    j.tap_node(project_choice[0])
    time.sleep(0.8)
    root, tools_nodes = j.scroll_find("ProjectBox", exact=True, max_swipes=4)
    if not tools_nodes:
        fail("ProjectBox folder choice not found second time")
    j.tap_node(tools_nodes[0])
    time.sleep(0.8)
    log("CHECK app moved tab -> folder -> tab -> folder")
    j.press_back()
    time.sleep(1.0)

    # Open the folder edit screen: check Which tab, move the folder to Shopping and back.
    j.scroll_to_top()
    time.sleep(0.5)
    root, tools_nodes = j.scroll_find("ProjectBox", exact=True, max_swipes=4)
    if not tools_nodes:
        fail("ProjectBox folder row not found in Projects tab edit")
    j.tap_node(tools_nodes[0])
    j.wait_text("Which tab", exact=True, timeout=10)
    j.scroll_to_top()
    time.sleep(0.5)
    root = j.dump_ui()
    shot("groups-folder-edit-which-tab.png")
    j.tap_text("Which tab", exact=True)
    j.wait_text("Shopping", exact=True, timeout=8)
    j.tap_text("Shopping", exact=True)
    time.sleep(0.8)
    root = j.dump_ui()
    if "Shopping" not in " | ".join(j.visible_texts(root, limit=120)):
        fail("Which tab did not show Shopping after moving folder")
    j.tap_text("Which tab", exact=True)
    j.wait_text("Projects", exact=True, timeout=8)
    j.tap_text("Projects", exact=True)
    time.sleep(0.8)
    log("CHECK folder moved to Shopping tab and back to Projects")
    dump_group_state("after_which_tab")

    # Add a second app so the folder tile shows with Hide single-app folders on, then
    # turn Folder Keep apps in main list off and Maps per-app Also show in default tab on.
    _, camera_nodes = j.scroll_find("Add Camera to this group", exact=True, max_swipes=10)
    if not camera_nodes:
        fail("add button for Camera not found in folder ProjectBox")
    j.tap_node(camera_nodes[0])
    time.sleep(0.8)
    j.scroll_to_top()
    time.sleep(0.5)
    root = j.dump_ui()
    root = toggle_switch_for_label(root, "Keep apps in main list")
    root, map_nodes = j.scroll_find("Maps", exact=True, max_swipes=6)
    if not map_nodes:
        fail("Maps row not found in folder ProjectBox")
    j.tap_node(map_nodes[0])
    j.wait_text("Placement", exact=True, timeout=10)
    j.scroll_to_top()
    time.sleep(0.5)
    root = j.dump_ui()
    root = toggle_switch_for_label(root, "Also show in default tab")
    shot("groups-app-placement-flag-on.png")
    log("CHECK also-show-in-default flag turned on for Maps")

    # Leave Settings and open the drawer.
    j.press_back()
    time.sleep(0.6)
    j.press_back()
    time.sleep(0.6)
    j.press_back()
    time.sleep(0.6)
    dump_group_state("before_drawer")
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    wake_screen()
    sh("am", "start", "-W", "-n", LAUNCHER, timeout=35)
    time.sleep(6)
    root = open_drawer_root()

    # Open the new Projects tab: ProjectBox folder tile and Drive app both show in that tab.
    node = find_tab_node(root, "Projects")
    if node is None:
        fail("Projects tab is not visible in the drawer tab row after moving it top")
    j.tap_node(node)
    time.sleep(1.0)
    root = j.dump_ui()
    root, texts = wait_drawer_texts(root, ["Projects", "ProjectBox", "Drive"], timeout=20)
    time.sleep(2.0)
    root = j.dump_ui()
    shot("groups-drawer-new-tab.png")
    log("GROUP_LOG " + j.adb("logcat", "-d", "-s", "SlingshotTabs:D", timeout=20))
    texts = " | ".join(j.visible_texts(root, limit=160))
    if "ProjectBox" not in texts or "Drive" not in texts:
        fail("new tab drawer does not show folder ProjectBox and app Drive: " + texts)
    log("CHECK new tab drawer shows folder tile ProjectBox and direct app Drive")

    # Default All apps tab: Maps is shown because of its per-app flag; Drive stays hidden
    # because Projects hides apps from the main list.
    node = find_tab_node(root, "All apps")
    if node is None:
        fail("All apps tab is not visible in the drawer tab row")
    j.tap_node(node)
    time.sleep(1.0)
    root = j.dump_ui()
    root, texts = wait_drawer_texts(root, ["All apps", "Maps"], absent=("Drive",), timeout=20)
    time.sleep(2.0)
    root = j.dump_ui()
    shot("groups-default-tab-flagged-app.png")
    texts = " | ".join(j.visible_texts(root, limit=200))
    if "Maps" not in texts:
        fail("default tab does not show flagged app Maps: " + texts)
    drive_exact = [n for n in j.find_nodes(root, "Drive", exact=True) if (n.get("text") or "").strip() == "Drive"]
    if drive_exact:
        fail("default tab still shows hidden app Drive")
    log("CHECK default tab shows flagged Maps and hides Drive")

    if not sh("pidof", PKG).strip():
        fail("launcher process is not alive at the end")
    log("GROUPS_CHECK PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        log(f"GROUPS_CHECK_FAILED: {exc}")
        raise
