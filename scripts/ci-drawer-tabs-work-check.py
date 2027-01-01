#!/usr/bin/env python3
"""Slingshot 2.0.42: on-device check of drawer tab swipes and the Work tab.

Sets up a managed work profile with work apps, seeds the drawer tabs as
All apps -> Work -> Shopping -> Personal, and checks:
- All apps, Work and Shopping are reached by sideways swipes in tab-row order;
- the Work tab is the normal drawer list filtered to work apps and shows the Most used and
  Predicted rows above the tab row;
- swiping back returns through Shopping and Work to All apps;
- swipes at either end of the tab row stay on the end tab;
- the tab row shows the selected tab.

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

    # Keep one app personal-only so the Work tab filter can be checked.
    personal_only_pkg = PACKAGES[-1][1]
    for label, pkg in PACKAGES:
        if pkg == personal_only_pkg:
            log(f"WORK_SKIP_PERSONAL_ONLY {label} {pkg}")
            continue
        out = sh("pm", "install-existing", "--user", str(uid), pkg)
        log(f"WORK_INSTALL_EXISTING {label} {j.short(out, 120)}")

    removed = sh("pm", "uninstall", "--user", str(uid), personal_only_pkg)
    log(f"WORK_UNINSTALL_PERSONAL_ONLY {personal_only_pkg} {j.short(removed, 160)}")

    installed = sh("pm", "list", "packages", "--user", str(uid))
    installed_pkgs = set()
    for line in installed.splitlines():
        line = line.strip()
        if line.startswith("package:"):
            installed_pkgs.add(line.split(":", 1)[1])

    work_apps = []
    for label, pkg in PACKAGES:
        if pkg not in installed_pkgs:
            continue
        base = resolve(pkg)
        if base:
            work_apps.append((label, pkg, f"{base}#{uid}"))
            log(f"WORK_APP {label} {pkg} {base}#{uid}")
    if len(work_apps) < 2:
        # Fall back to installing the debug APK into the work profile. It gives one more
        # launcher activity under the work user.
        result = subprocess.run(
            [j.ADB, "install", "-r", "-t", "--user", str(uid), APK],
            capture_output=True, text=True, timeout=120,
        )
        log("WORK_INSTALL_APK " + j.short((result.stdout or "") + (result.stderr or ""), 180))
        installed = sh("pm", "list", "packages", "--user", str(uid))
        if PKG in installed:
            work_apps.append(("Slingshot", PKG, f"{PKG}/app.lawnchair.LawnchairLauncher#{uid}"))
            log(f"WORK_APP Slingshot {PKG} {PKG}/app.lawnchair.LawnchairLauncher#{uid}")
    if len(work_apps) < 2:
        fail(f"fewer than 2 work apps available for the check: {[w[0] for w in work_apps]}")
    return uid, work_apps


def seed_data(work_apps):
    keys = {}
    for label, pkg in PACKAGES:
        base = resolve(pkg)
        if base:
            keys[label] = f"{base}#0"
            log(f"APP {label} {keys[label]}")
    # The launcher APK is installed only for the main user, so it is always a good
    # personal-only fallback if a system package stays available to the work profile.
    keys.setdefault("Slingshot", f"{PKG}/app.lawnchair.LawnchairLauncher#0")
    if len(keys) < 6:
        fail(f"too few personal apps resolved: {list(keys)}")

    work_keys = [(label, key) for label, _, key in work_apps]
    work_pkgs = {pkg for _, pkg, _ in work_apps}
    personal_candidates = list(PACKAGES) + [("Slingshot", PKG)]
    personal_only = next(
        ((label, keys[label]) for label, pkg in personal_candidates if pkg not in work_pkgs and label in keys),
        None,
    )
    if personal_only is None:
        fail("could not find a personal-only app to check the Work tab filter")
    log(f"PERSONAL_ONLY {personal_only[0]} {personal_only[1]}")

    # Tabs: All apps -> Work -> Shopping -> Personal. Categories are off so the row is
    # short and the tab order is exactly the configured set.
    shopping_keys = [keys[label] for label, _ in PACKAGES[:2] if label in keys]
    shopping_encoded = ",".join(b64url(key) for key in shopping_keys)
    tabs_data = (
        "default\tall\n"
        f"tab:shopping\t{b64url('Shopping')}\t{shopping_encoded}\ttab\t1"
    )
    write_pref("slingshot_drawer_tabs.xml", xml_string("tabs_data", tabs_data))
    write_pref(
        "slingshot_app_categories.xml",
        "\n".join(
            [
                '    <boolean name="categories_enabled" value="false" />',
                xml_string("tab_order", "all,profile:work,tab:shopping,profile:personal"),
                xml_string("selected_tab", "all"),
            ]
        ),
    )

    now = int(time.time() * 1000)
    hour = 3600 * 1000
    day = 24 * hour
    apps_json = {}
    events = []

    personal_most = [label for label, _ in PACKAGES[:4] if label in keys]
    for index, label in enumerate(personal_most):
        apps_json[keys[label]] = {"count": 20 - index * 2, "last": now - (index + 1) * hour}

    most_count = min(2, len(work_keys) - 1)
    work_most = [label for label, _ in work_keys[:most_count]]
    work_predicted = [label for label, _ in work_keys[most_count:]]
    for index, label in enumerate(work_most):
        key = dict(work_keys)[label]
        apps_json[key] = {"count": 18 - index * 3, "last": now - (index + 1) * 30 * 60 * 1000}
    base = now - 25 * 60 * 1000
    for index, label in enumerate(work_predicted):
        key = dict(work_keys)[label]
        apps_json[key] = {"count": 2, "last": base - index * hour}
        for days_ago in range(4):
            events.append({"key": key, "ts": base - days_ago * day - index * hour})
    # The first work app also gets prediction history, but overlap removes it from Predicted
    # because it is already in Most used when both rows are on.
    for index in range(4):
        events.append({"key": dict(work_keys)[work_most[0]], "ts": base - index * day})

    usage = json.dumps({"apps": apps_json, "events": events})
    write_pref("slingshot_usage.xml", xml_string("data", usage))

    expected_work_most = work_most
    expected_work_predicted = work_predicted
    return {
        "keys": keys,
        "work_keys": work_keys,
        "personal_only": personal_only,
        "expected_work_most": expected_work_most,
        "expected_work_predicted": expected_work_predicted,
    }


def row_nodes(root):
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


def screen_size():
    match = re.findall(r"(\d+)x(\d+)", sh("wm", "size"))
    if not match:
        return 1080, 2400
    width, height = match[-1]
    return int(width), int(height)


def node_on_screen(node):
    width, height = screen_size()
    box = j.bounds(node)
    if not box:
        return False
    x = (box[0] + box[2]) // 2
    y = (box[1] + box[3]) // 2
    return 0 <= x <= width and 0 <= y <= height and box[2] > box[0] and box[3] > box[1]


def tab_node(root, label):
    return [node for node in j.find_nodes(root, f"{label}, selected", exact=True) if node_on_screen(node)]


def tab_visible(root, label):
    nodes = j.find_nodes(root, label, exact=True)
    for node in nodes:
        if node_on_screen(node):
            return node
    return None


def wake_screen():
    sh("svc", "power", "stayon", "true")
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("wm", "dismiss-keyguard")


def disable_stock_launcher():
    stock = "com.google.android.apps.nexuslauncher"
    out = sh("pm", "disable-user", "--user", "0", stock)
    log("DISABLE_STOCK_LAUNCHER " + j.short(out, 160))
    sh("am", "force-stop", stock)


def dismiss_anr_dialog():
    window = sh("dumpsys", "window", timeout=40)
    if "Application Not Responding" not in window:
        return
    stock = "com.google.android.apps.nexuslauncher"
    log("DISMISS_ANR " + j.short(window, 120))
    sh("am", "force-stop", stock)
    sh("input", "keyevent", "KEYCODE_BACK")


def wait_selected(label, timeout=8):
    deadline = time.time() + timeout
    root = None
    while time.time() < deadline:
        root = j.dump_ui()
        if tab_node(root, label):
            return root
        time.sleep(0.6)
    visible = " | ".join(j.visible_texts(root, limit=60)) if root is not None else ""
    fail(f"tab {label!r} was not selected; visible={visible}")
    return root


def swipe_tab(direction):
    root = j.dump_ui()
    selected = None
    for label in ("All apps", "Work", "Shopping", "Personal"):
        nodes = tab_node(root, label)
        if nodes:
            selected = nodes[0]
            break
    width, height = screen_size()
    y = int(height * 0.72)
    if selected is not None:
        box = j.bounds(selected)
        if box:
            # Start below the tab row so the swipe goes to the app drawer list, not the row.
            y = min(max(box[3] + 350, int(height * 0.5)), int(height * 0.8))
    width, height = screen_size()
    left_x = int(width * 0.83)
    right_x = int(width * 0.17)
    if direction == "left":
        start_x, end_x = left_x, right_x
    else:
        start_x, end_x = right_x, left_x
    log(f"SWIPE {direction} y={y}")
    sh("input", "swipe", str(start_x), str(y), str(end_x), str(y), "300")
    time.sleep(1.5)


def open_drawer():
    deadline = time.time() + 40
    attempt = 0
    wake_screen()
    while time.time() < deadline:
        attempt += 1
        out = j.adb(
            "shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS",
            "-n", LAUNCHER, timeout=35,
        )
        time.sleep(1.5)
        wake_screen()
        dismiss_anr_dialog()
        try:
            root = j.dump_ui()
        except Exception as exc:
            log(f"OPEN_DRAWER attempt={attempt} dump failed: {j.short(str(exc), 160)}")
            continue
        if tab_node(root, "All apps") and tab_visible(root, "All apps") is not None:
            log(f"OPEN_DRAWER attempt={attempt} found selected All apps tab; start={j.short(out, 100)}")
            time.sleep(1.0)
            return j.dump_ui()
        if attempt == 1:
            log(f"OPEN_DRAWER attempt={attempt} start={j.short(out, 160)}")
        time.sleep(1.0)
    try:
        root = j.dump_ui()
        visible = " | ".join(j.visible_texts(root, limit=50))
        with open(os.path.join(SHOTS, "drawer-failure-ui.xml"), "w", encoding="utf-8") as handle:
            handle.write(j.ET.tostring(root, encoding="unicode"))
    except Exception as exc:
        visible = f"dump failed: {exc}"
    window = sh("dumpsys", "window", timeout=40)
    focus = " ; ".join(
        line.strip() for line in window.splitlines()
        if "mCurrentFocus" in line or "mFocusedApp" in line
    )[:500]
    size_out = sh("wm", "size").strip()
    pid = sh("pidof", PKG).strip()
    fail(f"drawer tab row not found: size={size_out} pid={pid!r} focus={focus} texts={visible}")


def check_work_tab(root, seed):
    if not tab_node(root, "Work"):
        fail("Work tab is not selected")
    rows = row_nodes(root)
    if "Most used" not in rows or "Predicted" not in rows:
        fail("Work tab must show Most used and Predicted rows: " + str(list(rows.keys())))
    most = [label for label, _ in rows["Most used"]]
    predicted = [label for label, _ in rows["Predicted"]]
    log("WORK_ROW most_used=" + ", ".join(most))
    log("WORK_ROW predicted=" + ", ".join(predicted))
    if not most:
        fail("Work tab Most used row is empty")
    if not predicted:
        fail("Work tab Predicted row is empty")
    expected = set(seed["expected_work_most"]) | set(seed["expected_work_predicted"])
    if not set(expected).issubset(set(most) | set(predicted)):
        fail(
            "Work tab rows do not show the seeded work apps: expected "
            + str(sorted(expected)) + f", got most={most} predicted={predicted}"
        )
    personal_label = seed["personal_only"][0]
    texts = j.visible_texts(root, limit=140)
    joined = " | ".join(texts)
    if any(personal_label == text.split(" ")[0] for text in texts):
        fail(f"personal app {personal_label!r} shows on the Work tab: {joined}")
    log("CHECK work tab: normal drawer rows and only work apps show")


def main():
    uid, work_apps = set_up_work_profile()
    disable_stock_launcher()
    sh("am", "force-stop", PKG)
    time.sleep(1.2)
    seed = seed_data(work_apps)
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    wake_screen()
    out = j.adb("shell", "am", "start", "-W", "-n", LAUNCHER, timeout=35)
    log("START_LAUNCHER " + j.short(out, 200))
    time.sleep(7)

    root = open_drawer()
    if not tab_node(root, "All apps"):
        fail("All apps is not the selected start tab")
    log("CHECK all apps tab selected")
    shot("drawer-tabs-all-apps.png")

    swipe_tab("left")
    root = wait_selected("Work")
    check_work_tab(root, seed)
    shot("drawer-tabs-work.png")

    swipe_tab("left")
    root = wait_selected("Shopping")
    if tab_visible(root, "Shopping") is None:
        fail("Shopping tab is not shown in the tab row")
    log("CHECK shopping tab selected after swipe from Work")
    shot("drawer-tabs-shopping.png")

    swipe_tab("right")
    root = wait_selected("Work")
    check_work_tab(root, seed)
    log("CHECK swipe back: Shopping -> Work")
    shot("drawer-tabs-back-work.png")

    swipe_tab("right")
    root = wait_selected("All apps")
    log("CHECK swipe back: Work -> All apps")
    shot("drawer-tabs-back-all-apps.png")

    # Swipe the other way at the first tab: it must stay on All apps.
    swipe_tab("right")
    root = wait_selected("All apps")
    log("CHECK end of row: swipe right at All apps stays on All apps")

    # Move to the last configured tab (Personal) and swipe left: it must stay there.
    for expected in ("Work", "Shopping", "Personal"):
        swipe_tab("left")
        root = wait_selected(expected)
    swipe_tab("left")
    root = wait_selected("Personal")
    log("CHECK end of row: swipe left at Personal stays on Personal")

    if not sh("pidof", PKG).strip():
        fail("launcher process is not alive at the end")
    log("DRAWER_TABS_WORK_CHECK PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        log(f"DRAWER_TABS_WORK_CHECK_FAILED: {exc}")
        raise
