#!/usr/bin/env python3
"""Slingshot 2.0.36 feature journey for the Android emulator.

This runs after the settings deep-link stage and before the old debug-command stage.
It uses the real settings UI to turn on every optional home page and every feature switch
that adds UI, opens each page, panel and dialog once, and fails on any crash or dead process.
Default-off switches are turned on by tapping their real switches, never by writing prefs.
"""

import os
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.mangotini.slingshot.debug"
LAUNCHER = f"{PKG}/app.lawnchair.LawnchairLauncher"
SETTINGS = f"{PKG}/app.lawnchair.ui.preferences.PreferenceActivity"
MESSAGES_ACTIVITY = f"{PKG}/app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity"
NEWS_ACTIVITY = f"{PKG}/app.lawnchair.slingshot.news.SlingshotNewsActivity"
PERMISSION_ACTIVITY = f"{PKG}/app.lawnchair.slingshot.integrations.messages.MessageCentrePermissionActivity"
LISTENER_COMPONENT = f"{PKG}/app.lawnchair.slingshot.integrations.messages.SlingshotMessagesListenerService"
UI_XML = "/sdcard/slingshot-feature-ui.xml"
SHOTS_DIR = os.environ.get("SLINGSHOT_SHOTS_DIR") or "out/screenshots"

ADB = os.environ.get("ADB") or shutil.which("adb") or "adb"


class JourneyFailure(Exception):
    pass


def screenshot(name):
    """Save a PNG of the emulator screen. CI uploads these as an artifact."""
    try:
        os.makedirs(SHOTS_DIR, exist_ok=True)
        result = subprocess.run([ADB, "exec-out", "screencap", "-p"], capture_output=True, timeout=30)
        if result.returncode == 0 and result.stdout.startswith(b"\x89PNG"):
            path = os.path.join(SHOTS_DIR, name)
            with open(path, "wb") as handle:
                handle.write(result.stdout)
            log(f"screenshot saved: {path}")
        else:
            log(f"screenshot skipped (no PNG data): {name}")
    except Exception as exc:
        log(f"screenshot failed: {name}: {exc}")


def log(message):
    print(message, flush=True)


def adb(*args, timeout=40):
    result = subprocess.run([ADB, *args], capture_output=True, text=True, timeout=timeout)
    return (result.stdout or "") + (result.stderr or "")


def short(line, limit=180):
    return " ".join((line or "").split())[:limit]


def resumed():
    out = adb("shell", "dumpsys", "activity", "activities", timeout=35)
    for line in out.splitlines():
        if "topResumedActivity" in line or "mResumedActivity" in line:
            if "mFocusedApp" not in line:
                return line.strip()
    return ""


def wait_resumed(needle, timeout=15, stage=""):
    deadline = time.time() + timeout
    line = ""
    while time.time() < deadline:
        line = resumed()
        if needle in line:
            return line
        time.sleep(0.7)
    raise JourneyFailure(f"{stage}: foreground does not contain {needle!r}; top is: {short(line)}")


def wait_not_resumed(needle, timeout=15, stage=""):
    deadline = time.time() + timeout
    line = ""
    while time.time() < deadline:
        line = resumed()
        if needle not in line:
            return line
        time.sleep(0.7)
    raise JourneyFailure(f"{stage}: foreground still contains {needle!r}; top is: {short(line)}")


def dump_ui(attempts=4):
    last = ""
    for _ in range(attempts):
        try:
            adb("shell", "uiautomator", "dump", UI_XML, timeout=25)
            xml = adb("exec-out", "cat", UI_XML, timeout=25)
            start = xml.find("<?xml")
            if start > 0:
                xml = xml[start:]
            if "<hierarchy" in xml:
                return ET.fromstring(xml)
            last = short(xml)
        except Exception as exc:  # uiautomator can fail while an animation runs
            last = str(exc)
        time.sleep(0.8)
    raise JourneyFailure(f"uiautomator dump failed: {last}")


def parent_map(root):
    return {child: parent for parent in root.iter() for child in parent}


def raw_labels(node):
    values = []
    for key in ("text", "content-desc"):
        value = (node.get(key) or "").strip()
        if value:
            values.append(value)
    return values


def matches(node, label, exact=True, contains=False, casefold=False):
    wanted = label.casefold() if casefold else label
    for value in raw_labels(node):
        test = value.casefold() if casefold else value
        if contains:
            if wanted in test:
                return True
        elif exact:
            if test == wanted:
                return True
        else:
            if wanted in test:
                return True
    return False


def find_nodes(root, label, exact=True, contains=False, package=PKG, casefold=False):
    out = []
    for node in root.iter("node"):
        if package is not None and node.get("package") != package:
            continue
        if matches(node, label, exact=exact, contains=contains, casefold=casefold):
            out.append(node)
    return out


def bounds(node):
    match = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds") or "")
    if not match:
        return None
    x1, y1, x2, y2 = map(int, match.groups())
    return x1, y1, x2, y2


def center(node):
    box = bounds(node)
    if not box:
        raise JourneyFailure("node has no bounds")
    x1, y1, x2, y2 = box
    return (x1 + x2) // 2, (y1 + y2) // 2


def tap_node(node):
    x, y = center(node)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(0.7)


def visible_texts(root, package=PKG, limit=30):
    texts = []
    for node in root.iter("node"):
        if package is not None and node.get("package") != package:
            continue
        for value in raw_labels(node):
            texts.append(value[:60])
            if len(texts) >= limit:
                return texts
    return texts


def swipe_up():
    adb("shell", "input", "swipe", "540", "2000", "540", "1100", "350")
    time.sleep(0.12)


def swipe_down():
    adb("shell", "input", "swipe", "540", "1100", "540", "2000", "350")
    time.sleep(0.12)


def scroll_to_top():
    for _ in range(8):
        swipe_down()


def tap_visible(nodes):
    # A row clipped under the top toolbar or below the screen cannot be tapped reliably.
    for node in nodes:
        box = bounds(node)
        if box and box[1] >= 250 and box[3] <= 2340 and box[3] - box[1] >= 20:
            return node
    return None


def scroll_find(label, exact=True, contains=False, package=PKG, max_swipes=4, casefold=False, timeout=6):
    # Search from the current position first, so consecutive rows near each other are quick.
    for _ in range(max_swipes + 1):
        root = dump_ui()
        nodes = find_nodes(root, label, exact=exact, contains=contains, package=package, casefold=casefold)
        visible = tap_visible(nodes)
        if visible is not None:
            return root, [visible] + [n for n in nodes if n is not visible]
        swipe_up()
    # The row was above us: go back to the top and search down once.
    scroll_to_top()
    for _ in range(28):
        root = dump_ui()
        nodes = find_nodes(root, label, exact=exact, contains=contains, package=package, casefold=casefold)
        visible = tap_visible(nodes)
        if visible is not None:
            return root, [visible] + [n for n in nodes if n is not visible]
        swipe_up()
    raise JourneyFailure(
        f"text {label!r} not found on screen; visible Slingshot text: {visible_texts(dump_ui())}"
    )


def wait_text(label, exact=True, contains=False, package=PKG, timeout=15, scroll=False, casefold=False):
    if scroll:
        return scroll_find(
            label, exact=exact, contains=contains, package=package, casefold=casefold, timeout=timeout
        )
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump_ui()
        nodes = find_nodes(root, label, exact=exact, contains=contains, package=package, casefold=casefold)
        if nodes:
            return root, nodes
        time.sleep(0.7)
    raise JourneyFailure(
        f"text {label!r} not found; top={short(resumed())}; visible text={visible_texts(dump_ui())}"
    )


def tap_text(label, exact=True, contains=False, package=PKG, timeout=15, scroll=False, index=-1, casefold=False):
    if scroll:
        root, nodes = scroll_find(
            label, exact=exact, contains=contains, package=package, casefold=casefold, timeout=timeout
        )
    else:
        root, nodes = wait_text(
            label, exact=exact, contains=contains, package=package, timeout=timeout, casefold=casefold
        )
    if index < 0:
        index = len(nodes) + index
    index = max(0, min(index, len(nodes) - 1))
    tap_node(nodes[index])


def hide_keyboard():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.5)


def input_text(text):
    adb("shell", "input", "text", text)
    time.sleep(0.4)


def press_back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.8)


def press_home():
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(1.5)


def wake():
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    time.sleep(0.3)


def swipe_left(y=1740):
    # Swipe in the empty band above the dock, not across the app icon rows: a swipe that
    # starts on a folder or icon can be consumed as a drag and leave the pager on its page.
    # Drag slowly over more than half the screen width so the pager always snaps to exactly
    # one neighbouring page. A short fast swipe depends on fling speed: it can stay on the
    # same page or skip a page, which made the Messages page check flaky.
    adb("shell", "input", "swipe", "900", str(y), "180", str(y), "700")
    time.sleep(1.5)


def swipe_right(y=1740):
    adb("shell", "input", "swipe", "180", str(y), "900", str(y), "700")
    time.sleep(1.5)


def swipe_to_page(direction, label, exact=True, contains=False, max_swipes=8):
    """Swipe the home pager one page at a time until the wanted page shows its text. Each
    swipe moves exactly one page, so no side page is skipped. If one direction misses (for
    example a side setting moved the page), return to the home page and try the other."""
    directions = [direction, "left" if direction == "right" else "right"]
    for dir_index, dir in enumerate(directions):
        swiper = swipe_right if dir == "right" else swipe_left
        for attempt in range(max_swipes):
            # A launcher relaunch or a just-closed settings screen can drop the first swipe.
            # Return to the home page halfway through and try again from a known state.
            if attempt == max_swipes // 2:
                press_home()
                wait_resumed("LawnchairLauncher", 15, "home while looking for " + label)
                wait_launcher_ui(15)
                time.sleep(1.0)
            swiper(1740)
            found = None
            for _ in range(3):
                root = dump_ui()
                nodes = find_nodes(root, label, exact=exact, contains=contains)
                if nodes:
                    found = nodes
                    break
                log(f"swipe {dir} {attempt + 1} looking for {label}: {visible_texts(root, limit=4)}")
                time.sleep(0.7)
            if found:
                return root, found
        if dir_index == 0:
            # Try the other side from the home page.
            press_home()
            wait_resumed("LawnchairLauncher", 15, "home before retrying " + label)
            wait_launcher_ui(15)
            time.sleep(0.8)
    raise JourneyFailure(
        f"page {label!r} not found after {max_swipes} swipes each way from {direction}; visible={visible_texts(dump_ui())}"
    )


def crash_logs():
    logs = []
    try:
        crash = adb("logcat", "-d", "-b", "crash", timeout=20)
        if PKG in crash:
            logs.append("crash buffer:\n" + crash[-2500:])
        main = adb("logcat", "-d", timeout=25)
        if re.search(r"FATAL EXCEPTION[\s\S]{0,1600}?Process: " + re.escape(PKG), main):
            index = main.find("FATAL EXCEPTION")
            logs.append("main log around FATAL EXCEPTION:\n" + main[max(0, index - 200): index + 2200])
    except Exception as exc:
        logs.append(f"could not read logcat: {exc}")
    return "\n".join(logs)


def dump_launcher_state():
    """Log the saved Slingshot switches and a screen picture after a journey failure."""
    try:
        screenshot("journey-failure.png")
    except Exception as exc:
        log("failure screenshot skipped: " + str(exc))
    try:
        names = adb("shell", "run-as", PKG, "ls", "shared_prefs", timeout=20)
        log("shared prefs: " + short(names, 300))
        for name in names.split():
            if not name.endswith(".xml"):
                continue
            out = adb("shell", "run-as", PKG, "cat", "shared_prefs/" + name, timeout=20)
            keep = [
                line.strip()[:160] for line in out.splitlines()
                if any(token in line.lower() for token in
                       ("message", "centre", "now", "page", "workspace", "news"))
            ]
            if keep:
                log(f"prefs {name}: " + " | ".join(keep[:40]))
    except Exception as exc:
        log("prefs dump failed: " + str(exc))


def check_health(stage):
    pid = adb("shell", "pidof", PKG).strip()
    if not pid:
        raise JourneyFailure(f"{stage}: process {PKG} is not alive\n{crash_logs()}")
    try:
        crash = adb("logcat", "-d", "-b", "crash", timeout=20)
        if PKG in crash:
            raise JourneyFailure(f"{stage}: crash buffer has an entry for {PKG}\n{crash[-2500:]}")
        main = adb("logcat", "-d", timeout=25)
        if re.search(r"FATAL EXCEPTION[\s\S]{0,1600}?Process: " + re.escape(PKG), main):
            index = main.find("FATAL EXCEPTION")
            raise JourneyFailure(
                f"{stage}: FATAL EXCEPTION in {PKG}\n{main[max(0, index - 200): index + 2200]}"
            )
    except JourneyFailure:
        raise
    except Exception as exc:
        raise JourneyFailure(f"{stage}: could not check crash logs: {exc}")
    log(f"health OK: {stage} (pid {pid})")


def close_settings():
    for _ in range(5):
        if "PreferenceActivity" not in resumed():
            return
        press_back()
    if "PreferenceActivity" in resumed():
        raise JourneyFailure("could not close settings before the next deep link")


def open_settings(slug, expected=None):
    wake()
    close_settings()
    adb(
        "shell", "am", "start", "-W", "-n", SETTINGS,
        "-a", "android.intent.action.VIEW", "-d", f"lawnchair://settings/{slug}",
        timeout=35,
    )
    wait_resumed("PreferenceActivity", 18, f"settings/{slug}")
    time.sleep(1.0)
    if expected:
        wait_text(expected, timeout=15, scroll=True)
    log(f"opened settings/{slug}")


def find_switch_for_label(root, label):
    parents = parent_map(root)
    label_nodes = find_nodes(root, label)
    for label_node in label_nodes:
        node = label_node
        for _ in range(12):
            checks = [n for n in node.iter("node") if n.get("checkable") == "true"]
            if checks:
                # Prefer a real switch (right side, smallest width) over a whole checkable row.
                checks.sort(key=lambda n: ((bounds(n)[2] if bounds(n) else 0), -(bounds(n)[2] - bounds(n)[0] if bounds(n) else 0)), reverse=True)
                switch = checks[0]
                box = bounds(switch)
                if box and box[2] - box[0] < 800:
                    return switch
                for candidate in checks:
                    cbox = bounds(candidate)
                    if cbox and cbox[0] > 700 and (cbox[2] - cbox[0]) < 300:
                        return candidate
                return switch
            node = parents.get(node)
            if node is None:
                break
    return None


def switch_checked(root, label):
    switch = find_switch_for_label(root, label)
    if switch is None:
        return None
    return switch.get("checked") == "true", switch


def set_switch(label, desired, stage, scroll=True):
    deadline = time.time() + 12
    last = None
    while time.time() < deadline:
        try:
            if scroll:
                root, _ = scroll_find(label, timeout=8)
            else:
                root, _ = wait_text(label, timeout=8)
        except JourneyFailure:
            last = "label not found"
            time.sleep(0.6)
            continue
        state = switch_checked(root, label)
        if state is None:
            last = "no switch on this row"
            time.sleep(0.6)
            continue
        checked, switch = state
        if checked == desired:
            log(f"switch {label!r}: {'on' if desired else 'off'}")
            check_health(stage)
            return
        box = bounds(switch)
        if box and box[3] > 2300:
            # A switch at the very bottom can sit under the navigation bar; tap a little higher
            # inside the same clickable row.
            x = (box[0] + box[2]) // 2
            y = max(box[1] + 20, min((box[1] + box[3]) // 2, 2280))
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(0.7)
        else:
            tap_node(switch)
        for _ in range(10):
            time.sleep(0.5)
            try:
                root = dump_ui()
            except JourneyFailure:
                continue
            state = switch_checked(root, label)
            if state is not None and state[0] == desired:
                log(f"switch {label!r}: {'on' if desired else 'off'} (toggled through UI)")
                check_health(stage)
                return
        last = "switch did not change"
    raise JourneyFailure(f"{stage}: could not set switch {label!r} to {desired} ({last})")


def exercise_switch(label, final, stage):
    """Click a default-on switch off and on so the real toggle path is exercised."""
    root, _ = scroll_find(label, timeout=10)
    state = switch_checked(root, label)
    if state is None:
        raise JourneyFailure(f"{stage}: no switch for {label!r}")
    current = state[0]
    if current:
        set_switch(label, False, stage)
    set_switch(label, final, stage)


def deny_permission_dialogs(stage, rounds=5):
    denied = 0
    for _ in range(rounds):
        root = dump_ui()
        button = None
        for node in root.iter("node"):
            pkg = node.get("package") or ""
            if "permissioncontroller" not in pkg:
                continue
            if any(v in ("Don’t allow", "Don't allow", "Deny") for v in raw_labels(node)):
                button = node
                break
        if button is None:
            if denied:
                return
            time.sleep(0.8)
            root = dump_ui()
            for node in root.iter("node"):
                pkg = node.get("package") or ""
                if "permissioncontroller" in pkg and any(
                    v in ("Don’t allow", "Don't allow", "Deny") for v in raw_labels(node)
                ):
                    button = node
                    break
            if button is None:
                raise JourneyFailure(f"{stage}: permission dialog did not appear; top={short(resumed())}")
        tap_node(button)
        denied += 1
        time.sleep(1.0)
    log(f"denied {denied} permission dialog(s): {stage}")
    check_health(stage)


def wait_system_picker(package_part, stage, timeout=15):
    deadline = time.time() + timeout
    line = ""
    while time.time() < deadline:
        line = resumed()
        if package_part in line:
            log(f"{stage}: picker foreground {short(line)}")
            time.sleep(0.5)
            return line
        time.sleep(0.7)
    raise JourneyFailure(f"{stage}: expected picker {package_part!r}; top={short(line)}")


def close_picker_to_settings(stage):
    press_back()
    wait_resumed("PreferenceActivity", 15, stage)
    time.sleep(1.0)


def stage_news():
    log("== Feature journey: News settings, dialogs and source picker")
    open_settings("slingshot-news", "Show the news panel")
    set_switch("Show the news panel", True, "news show panel")

    tap_text("Opening gesture", scroll=True)
    wait_text("Swipe left on the last home page")
    tap_text("Swipe left on the last home page")
    check_health("news opening gesture dialog")

    tap_text("Add news source", scroll=True)
    wait_resumed("SlingshotNewsActivity", 15, "news source picker")
    wait_text("Done")
    wait_text("Most popular")
    tap_text("EN-GB", exact=True)
    wait_text("English (UK) (EN-GB)", exact=True)
    tap_text("English (UK) (EN-GB)", exact=True)
    time.sleep(0.6)
    tap_text("Technology", exact=True)
    time.sleep(0.8)
    tap_text("Search sources", exact=True)
    input_text("bbc")
    hide_keyboard()
    time.sleep(0.8)
    wait_text("BBC", contains=True)
    tap_text("Done", exact=True)
    wait_resumed("PreferenceActivity", 15, "news settings after picker")
    check_health("news source picker")

    tap_text("Add a source by URL", scroll=True)
    wait_text("Feed URL (https://…)")
    tap_text("Feed URL (https://…)")
    input_text("bad")
    hide_keyboard()
    tap_text("Add", exact=True)
    wait_text("Enter a valid http or https feed address.")
    tap_text("Cancel", exact=True)
    check_health("news add source by URL dialog")

    tap_text("Reader font size", scroll=True)
    wait_text("Large")
    tap_text("Large", exact=True)
    check_health("news reader font size dialog")

    tap_text("Refresh interval", scroll=True)
    wait_text("Cancel")
    tap_text("Cancel", exact=True)
    check_health("news refresh interval dialog")

    tap_text("Clear cache", scroll=True)
    time.sleep(0.7)
    tap_text("Clear saved article text", scroll=True)
    time.sleep(0.7)
    check_health("news clear actions")


def stage_extras():
    log("== Feature journey: Extras switches, centre page dialog and pickers")
    open_settings("slingshot-extras", "Local Now page")

    set_switch("Local Now page", True, "extras now page")
    for option in ("Now page", "Messages page", "News page", "App drawer", "Search", "Home"):
        tap_text("Centre page", scroll=True)
        wait_text(option, exact=True)
        tap_text(option, exact=True)
        time.sleep(0.6)
        check_health(f"extras centre page {option}")

    exercise_switch("Folder names in search", True, "extras folder names")
    set_switch("Remember searches on this phone", True, "extras search history")
    set_switch("Search shortcut chips", True, "extras search chips")
    exercise_switch("Notification preview in long-press", True, "extras notification preview")
    set_switch("Home screen image stickers", True, "extras stickers")
    set_switch("Separate cover, inner and landscape layouts", True, "extras adaptive layouts")

    # Export a theme through DocumentsUI, then import it and see the preview dialog.
    tap_text("Export theme", scroll=True)
    wait_system_picker("documentsui", "theme export picker")
    wait_text("SAVE", exact=False, package="com.google.android.documentsui", casefold=True, timeout=12)
    for node in dump_ui().iter("node"):
        if "documentsui" in (node.get("package") or "") and any(
            value.casefold() == "save" for value in raw_labels(node)
        ):
            tap_node(node)
            break
    else:
        raise JourneyFailure("theme export picker: Save button not found")
    wait_resumed("PreferenceActivity", 15, "after theme export")
    time.sleep(1.2)
    check_health("extras theme export")

    tap_text("Import theme", scroll=True)
    wait_system_picker("documentsui", "theme import picker")
    found_file = False
    for node in dump_ui().iter("node"):
        if "documentsui" not in (node.get("package") or ""):
            continue
        for value in raw_labels(node):
            if "Slingshot_Theme" in value and not value.startswith("Preview"):
                tap_node(node)
                found_file = True
                break
        if found_file:
            break
    if not found_file:
        raise JourneyFailure("theme import picker: exported theme file not found: " + str(visible_texts(dump_ui(), package=None)))
    wait_text("Import this theme?", timeout=12)
    tap_text("Close", exact=True)
    check_health("extras theme import preview")

    for row, picker in (
        ("Share exported theme", "intentresolver"),
        ("Add image sticker", None),
        ("Share home screen picture", "intentresolver"),
    ):
        tap_text(row, scroll=True)
        wait_not_resumed("PreferenceActivity", 15, f"{row} picker")
        time.sleep(1.0)
        log(f"{row}: foreground {short(resumed())}")
        press_back()
        wait_resumed("PreferenceActivity", 15, f"{row} back to settings")
        time.sleep(1.0)
        check_health(f"extras {row} picker")


def stage_message_centre_settings():
    log("== Feature journey: Message centre switch, permission page, settings and archive")
    open_settings("slingshot-message-centre", "Message centre")
    root, _ = scroll_find("Message centre", timeout=10)
    state = switch_checked(root, "Message centre")
    if state is None:
        raise JourneyFailure("message centre switch not found")
    if state[0]:
        set_switch("Message centre", False, "message centre reset off")
    root, _ = scroll_find("Message centre", timeout=10)
    state = switch_checked(root, "Message centre")
    tap_node(state[1])
    wait_resumed("MessageCentrePermissionActivity", 18, "message centre permission page after switch")
    wait_text("Message centre permissions", timeout=15)
    log("Message centre enabled by its real switch; permission page opened")
    check_health("message centre switch opens permission page")

    tap_text("Open notification access settings", exact=True)
    wait_not_resumed("PreferenceActivity", 15, "notification access settings")
    time.sleep(1.5)
    if PKG in resumed():
        raise JourneyFailure("notification access button did not leave Slingshot")
    log(f"notification access settings foreground: {short(resumed())}")
    press_back()
    wait_resumed("MessageCentrePermissionActivity", 15, "back from notification access settings")
    wait_text("Message centre permissions")

    tap_text("Allow contacts (optional)", exact=True)
    deny_permission_dialogs("message centre contacts permission")
    wait_text("Message centre permissions")

    tap_text("Open message centre settings", exact=True)
    wait_resumed("PreferenceActivity", 15, "message centre settings after permission page")
    root, _ = scroll_find("Message centre", timeout=10)
    state = switch_checked(root, "Message centre")
    if state is None or not state[0]:
        raise JourneyFailure("message centre switch did not stay on after the permission page")
    log("message centre settings returned with the switch on")
    check_health("message centre settings after permission page")

    tap_text("Side of the home screen", scroll=True)
    wait_text("Right", exact=True)
    tap_text("Left", exact=True)
    check_health("message centre side dialog")

    tap_text("Add an app", scroll=True)
    wait_text("Add an app to the message centre")
    tap_text("Cancel", exact=True)
    check_health("message centre add app dialog")

    tap_text("Edit reply", scroll=True)
    wait_text("Save", exact=True)
    tap_text("Cancel", exact=True)
    check_health("message centre edit reply dialog")

    tap_text("Add reply", scroll=True)
    wait_text("Save", exact=True)
    tap_text("Cancel", exact=True)
    check_health("message centre add reply dialog")

    tap_text("1 hour", scroll=True)
    time.sleep(0.5)
    exercise_switch("Unread badge on the home screen", True, "message centre badge")

    tap_text("Open message archive", scroll=True)
    wait_resumed("SlingshotMessagesActivity", 15, "message archive screen")
    wait_text("Export", scroll=False)
    tap_text("Keep:", contains=True)
    wait_text("Archive retention")
    tap_text("90 days", exact=True)
    time.sleep(0.5)
    tap_text("Export", exact=True)
    time.sleep(0.7)
    tap_text("Clear", exact=True)
    time.sleep(0.7)
    tap_text("Close", exact=True)
    wait_resumed("PreferenceActivity", 15, "message settings after archive")
    wait_text("Open message archive", scroll=True)
    check_health("message centre archive screen")

    # Turn the real switch off, then on again; with access still off it reopens the permission page.
    set_switch("Message centre", False, "message centre switch off")
    root, _ = scroll_find("Message centre", timeout=10)
    state = switch_checked(root, "Message centre")
    tap_node(state[1])
    wait_resumed("MessageCentrePermissionActivity", 18, "message centre switch on again")
    press_back()
    wait_resumed("PreferenceActivity", 15, "message settings after closing permission page")
    root, _ = scroll_find("Message centre", timeout=10)
    state = switch_checked(root, "Message centre")
    if state is None or not state[0]:
        raise JourneyFailure("message centre switch is not on after closing the permission page")
    check_health("message centre switch off and on")

    # Grant notification listener access the same way a user uses Android settings.
    adb("shell", "cmd", "notification", "allow_listener", LISTENER_COMPONENT)
    granted = False
    for _ in range(20):
        out = adb("shell", "settings", "get", "secure", "enabled_notification_listeners")
        if "SlingshotMessagesListenerService" in out and PKG in out:
            granted = True
            break
        time.sleep(0.7)
    if not granted:
        raise JourneyFailure(
            "notification listener access was not granted: "
            + short(adb("shell", "settings", "get", "secure", "enabled_notification_listeners"))
        )
    log("notification listener access granted")
    check_health("notification access grant")


def wait_launcher_ui(timeout=15):
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump_ui()
        if visible_texts(root):
            return root
        time.sleep(0.7)
    raise JourneyFailure("launcher has no visible UI text")


def stage_home_pages():
    log("== Feature journey: Home pages (Messages, Now, News) and message panels")
    # Rebuild the home pages from the saved switches: restart the launcher so it adds the
    # Messages, Now and News pages from the settings again.
    adb("shell", "am", "force-stop", PKG)
    time.sleep(1.0)
    press_home()
    wait_resumed("LawnchairLauncher", 20, "home after enabling pages")
    wait_launcher_ui(20)
    # The Centre page test just visited App drawer and Search. Make sure we are not still in
    # the drawer before swiping the home pages.
    root = dump_ui()
    if find_nodes(root, "All apps", exact=True) or find_nodes(root, "Search settings", exact=True):
        press_back()
        wait_resumed("LawnchairLauncher", 15, "home after closing the drawer")
        wait_launcher_ui(15)
        time.sleep(0.8)
    log("home frontmost")
    check_health("home with optional pages enabled")

    swipe_to_page("right", "Message centre")
    wait_text("Send test notification", timeout=15)
    log("Messages home page shown")
    check_health("Messages home page")

    tap_text("Send test notification")
    wait_text("Test message", timeout=12)
    wait_text("Unread", timeout=12)
    wait_text("Snooze", timeout=10)
    wait_text("Mute", timeout=10)
    wait_text("Quick reply", timeout=10)
    check_health("test notification row")

    tap_text("Snooze")
    wait_text("15 minutes")
    tap_text("Cancel", exact=True)
    check_health("snooze dialog from Messages page")

    tap_text("Mute")
    wait_text("Mute this conversation")
    tap_text("Cancel", exact=True)
    check_health("mute dialog from Messages page")

    # Quick reply: the debug test notification has a reply action so the real sheet opens.
    tap_text("Quick reply")
    wait_text("Send", exact=True)
    if find_nodes(dump_ui(), "On my way", exact=True):
        tap_text("On my way", exact=True)
    else:
        edit = None
        for node in dump_ui().iter("node"):
            if "EditText" in (node.get("class") or ""):
                edit = node
                break
        if edit is None:
            raise JourneyFailure("quick reply field not found")
        tap_node(edit)
        input_text("Thanks")
        hide_keyboard()
    wait_text("Send", exact=True)
    tap_text("Send", exact=True)
    replied = False
    for _ in range(15):
        if "SlingshotSmoke: test_reply handled" in adb("logcat", "-d", "-s", "SlingshotSmoke:*", timeout=15):
            replied = True
            break
        time.sleep(0.7)
    if not replied:
        raise JourneyFailure("quick reply Send did not reach the test notification reply action")
    time.sleep(1.0)
    log("quick reply sheet opened and sent")
    check_health("quick reply sheet")

    if find_nodes(dump_ui(), "Slingshot", exact=True):
        tap_text("Slingshot", exact=True, index=0)
        time.sleep(0.5)
    if find_nodes(dump_ui(), "All", exact=True):
        tap_text("All", exact=True, index=0)
        time.sleep(0.5)
    check_health("message app filter")

    swipe_to_page("right", "Predicted apps")
    wait_text("Now", exact=True, timeout=10)
    log("Now home page shown")
    check_health("Now home page")

    swipe_to_page("left", "Message centre")
    swipe_to_page("left", "News", exact=True, max_swipes=6)
    time.sleep(1.0)
    root = dump_ui()
    if find_nodes(root, "Done", exact=True):
        tap_text("Done", exact=True)
        time.sleep(1.5)
        root = dump_ui()
    if not find_nodes(root, "Refresh") and find_nodes(root, "Add news source", contains=True):
        root = dump_ui()
    log("News home page shown")
    check_health("News home page")

    if find_nodes(dump_ui(), "Refresh", exact=True):
        tap_text("Refresh", exact=True)
        time.sleep(1.0)
    screenshot("news-feed.png")
    # 2.0.36: Saved is its own screen. Check the empty Saved screen with no saved stories,
    # leave it with the Back to news button, save a story, then leave Saved with system Back.
    if find_nodes(dump_ui(), "Saved", exact=True):
        tap_text("Saved", exact=True)
        wait_text("Saved stories", exact=True)
        wait_text("Back to news", exact=True)
        time.sleep(0.6)
        screenshot("news-saved-empty.png")
        tap_text("Back to news", exact=True)
        wait_text("Refresh", exact=True)
        log("News Saved empty view closed with Back to news")
        if find_nodes(dump_ui(), "Save story", exact=True):
            tap_text("Save story", exact=True)
            time.sleep(1.0)
            tap_text("Saved", exact=True)
            wait_text("Saved stories", exact=True)
            wait_text("Back to news", exact=True)
            time.sleep(0.6)
            screenshot("news-saved.png")
            # System Back leaves Saved and returns to the news feed.
            press_back()
            wait_text("Refresh", exact=True)
            log("News Saved list closed with system Back")
            # Open Saved once more and leave with the visible Back to news button.
            tap_text("Saved", exact=True)
            wait_text("Saved stories", exact=True)
            tap_text("Back to news", exact=True)
            wait_text("Refresh", exact=True)
            log("News Saved list closed with Back to news")
        else:
            log("News feed had no Save story control; skipped the populated Saved screenshot")
    # 2.0.40: Sort feeds and Add news source moved off the chip row into the News settings page,
    # opened by the Settings icon next to the Refresh icon on the News page.
    wait_text("News settings", exact=True)
    tap_text("News settings", exact=True)
    wait_text("Sort feeds", exact=True)
    wait_text("Add news source", exact=True)
    tap_text("Sort feeds", exact=True)
    wait_text("Sort feeds", exact=True)
    wait_text("Reset order", exact=True)
    if find_nodes(dump_ui(), "Move to bottom", exact=True):
        tap_text("Move to bottom", exact=True)
        time.sleep(0.5)
        log("Sort feeds moved a feed to the bottom")
    tap_text("Reset order", exact=True)
    time.sleep(0.5)
    press_back()
    wait_text("Refresh", exact=True)
    log("Sort feeds page closed with system Back")
    tap_text("News settings", exact=True)
    wait_text("Add news source", exact=True)
    tap_text("Add news source", exact=True)
    wait_text("Most popular", exact=True)
    press_back()
    wait_text("Refresh", exact=True)
    log("Add news source opened from News settings and closed with system Back")
    # 2.0.38: Search news and Feed status open and close with system Back when their
    # chips are on screen (the chip row scrolls sideways).
    for chip, title, marker in (
        ("Search news", "Search news", "Search this feed and Saved"),
        ("Feed status", "Feed status", "Retry failed feeds"),
    ):
        node = None
        for candidate in find_nodes(dump_ui(), chip, exact=True):
            box = bounds(candidate)
            if box:
                cx, cy = (box[0] + box[2]) // 2, (box[1] + box[3]) // 2
                if 40 <= cx <= 1040 and 250 <= cy <= 2250:
                    node = candidate
                    break
        if node is not None:
            tap_node(node)
            wait_text(title, exact=True)
            wait_text(marker, exact=True)
            press_back()
            wait_text("Refresh", exact=True)
            log(f"{title} page closed with system Back")
    check_health("News page refresh, saved views, sort feeds, search and status")

    # Open the standalone Message centre activity through its real launcher component.
    press_home()
    wait_resumed("LawnchairLauncher", 15, "home before standalone message centre")
    adb("shell", "am", "start", "-W", "-n", MESSAGES_ACTIVITY, timeout=25)
    wait_resumed("SlingshotMessagesActivity", 15, "standalone message centre")
    wait_text("Message centre")
    wait_text("Archive", exact=True)
    tap_text("Archive", exact=True)
    wait_text("Export", exact=True)
    tap_text("Export", exact=True)
    time.sleep(0.6)
    tap_text("Clear", exact=True)
    time.sleep(0.6)
    tap_text("Messages", exact=True)
    time.sleep(0.8)
    tap_text("Close", exact=True)
    time.sleep(0.8)
    # The standalone screen can return to the message centre settings screen that launched
    # the home page flow, so go home explicitly instead of expecting Close to land on home.
    press_home()
    wait_resumed("LawnchairLauncher", 15, "home after standalone message centre")
    check_health("standalone Message centre activity")


def staged_launcher_texts():
    try:
        return visible_texts(dump_ui())
    except Exception:
        return []


def stage_integrations():
    log("== Feature journey: Integrations switches and permission dialogs")
    open_settings("slingshot-integrations", "Integrations")
    set_switch("Smart home", True, "integrations smart home")
    set_switch("Live cards", True, "integrations live cards")
    tap_text("Calendar access", scroll=True)
    deny_permission_dialogs("integrations calendar permission")
    check_health("integrations keys")
    if find_nodes(dump_ui(), "Notification access", exact=True):
        tap_text("Notification access", exact=True)
        wait_not_resumed("PreferenceActivity", 15, "integrations notification access")
        time.sleep(1.0)
        press_back()
        wait_resumed("PreferenceActivity", 15, "integrations back from notification access")
    check_health("integrations notification access button")


def stage_dock_search():
    log("== Feature journey: Dock search settings, dialogs and permission requests")
    open_settings("slingshot-dock-search", "Dock search bar")
    # Make permission prompts repeatable on an emulator that already ran this journey once.
    for perm in (
        "android.permission.READ_CONTACTS",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_EXTERNAL_STORAGE",
    ):
        adb("shell", "pm", "clear-permission-flags", PKG, perm, "user-set", "user-fixed")
        adb("shell", "pm", "revoke", PKG, perm)
    exercise_switch("Show in dock", True, "dock search show in dock")
    # Contacts and Files ask for permission when turned on; deny both through the system dialog.
    root, _ = scroll_find("Contacts", timeout=10)
    state = switch_checked(root, "Contacts")
    if state is None:
        raise JourneyFailure("dock search Contacts switch not found")
    if not state[0]:
        tap_node(state[1])
        deny_permission_dialogs("dock search contacts permission")
        time.sleep(1.0)
        check_health("dock search contacts denied")
    root, _ = scroll_find("Files", timeout=10)
    state = switch_checked(root, "Files")
    if state is None:
        raise JourneyFailure("dock search Files switch not found")
    if not state[0]:
        tap_node(state[1])
        deny_permission_dialogs("dock search files permissions")
        time.sleep(1.0)
        check_health("dock search files denied")

    for label in ("Settings shortcuts", "Play Store suggestions", "Web suggestions", "Calculator and unit answers"):
        # Toggling a normal search source must work without any dialog.
        exercise_switch(label, True, f"dock search {label}")

    tap_text("Web search provider", scroll=True)
    wait_text("DuckDuckGo", exact=True)
    tap_text("DuckDuckGo", exact=True)
    time.sleep(0.5)
    tap_text("Web search provider", scroll=True)
    wait_text("Google", exact=True)
    tap_text("Google", exact=True)
    check_health("dock search provider dialog")
    exercise_switch("Keep the old direct Google search", False, "dock search legacy google")


def click_edit_field(label_hint=None, clear_first=False, text="Journey"):
    root = dump_ui()
    field = None
    for node in root.iter("node"):
        if node.get("package") != PKG:
            continue
        cls = node.get("class") or ""
        if "EditText" in cls:
            field = node
            break
    if field is None and label_hint:
        nodes = find_nodes(root, label_hint, exact=True)
        if nodes:
            field = nodes[-1]
        else:
            nodes = find_nodes(root, label_hint, contains=True)
            if nodes:
                field = nodes[-1]
    if field is None:
        raise JourneyFailure(f"edit field not found (hint {label_hint!r}); text={visible_texts(root)}")
    tap_node(field)
    if clear_first:
        # Move to the end and delete the old text. Do not tap the right edge of the field:
        # on the Rename dialog that tap hits the dialog button row and closes the dialog.
        adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
        for _ in range(24):
            adb("shell", "input", "keyevent", "KEYCODE_DEL")
        time.sleep(0.3)
    input_text(text)
    time.sleep(0.3)


def stage_categories():
    log("== Feature journey: Categories add, picker, drawer filter and remove (duplicate fix check)")
    open_settings("slingshot-categories", "Add category")
    tap_text("Add category", scroll=True)
    wait_text("Category name")
    click_edit_field("Category name", text="Journey")
    hide_keyboard()
    tap_text("OK", exact=True)
    time.sleep(1.0)
    root = dump_ui()
    # The new category must appear exactly once in the order list after the duplicate fix.
    journey_nodes = find_nodes(root, "Journey", exact=True)
    if len(journey_nodes) != 1:
        raise JourneyFailure(f"expected 1 'Journey' category row after add, found {len(journey_nodes)}")
    log("custom category appears once")
    check_health("categories add")

    scroll_to_top()
    # Category order is above the app list. Open a real app's category picker, pick Journey, then
    # open it again and clear the override.
    root = dump_ui()
    current_nodes = [n for n in root.iter("node") if matches(n, "Category:", contains=True)]
    if not current_nodes:
        _, current_nodes = scroll_find("Category:", contains=True)
    tap_node(current_nodes[0])
    wait_text("Category for", contains=True)
    wait_text("Journey", exact=True)
    tap_text("Journey", exact=True)
    time.sleep(0.7)
    check_health("categories app picker")

    # Remove the user category (it sits above the Add category row).
    root, nodes = scroll_find("Journey", exact=True)
    parents = parent_map(root)
    remove_button = None
    for node in nodes:
        row = parents.get(node)
        if row is not None:
            buttons = [n for n in row.iter("node") if matches(n, "Remove", exact=True)]
            if buttons:
                remove_button = buttons[0]
                break
    if remove_button is None:
        raise JourneyFailure("Remove button for Journey category not found")
    tap_node(remove_button)
    time.sleep(0.7)
    if find_nodes(dump_ui(), "Journey", exact=True):
        raise JourneyFailure("Journey category still present after Remove")
    log("custom category removed")
    check_health("categories remove")

    # 2.0.35: categories must filter the real app drawer. Default grouping is Pages, so the
    # category bar with All apps appears instead of a flat list.
    adb("shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS", "-n", LAUNCHER, timeout=25)
    wait_resumed("LawnchairLauncher", 15, "app drawer for categories")
    wait_text("All apps", exact=True, timeout=12)
    check_health("categories filter app drawer")
    press_back()
    wait_resumed("LawnchairLauncher", 15, "home after category drawer check")


def stage_drawer_tabs():
    log("== Feature journey: App groups folder, tab, show in main list, assign, rename and remove")
    open_settings("slingshot-drawer-tabs", "App groups")
    tap_text("Add group", scroll=True)
    wait_text("Group name")
    click_edit_field("Group name", text="JourneyTab")
    hide_keyboard()
    tap_text("OK", exact=True)
    time.sleep(0.8)
    wait_text("JourneyTab", exact=True)
    check_health("app groups add")

    # 2.0.35: choose Folder, then Tab, and toggle show-in-main-list twice.
    tap_text("Folder", exact=True, scroll=True)
    time.sleep(0.5)
    tap_text("Tab", exact=True, scroll=True)
    time.sleep(0.5)
    tap_text("Show apps in main list", exact=True, scroll=True)
    time.sleep(0.5)
    tap_text("Show apps in main list", exact=True, scroll=True)
    time.sleep(0.5)
    check_health("app groups style and main list")

    # Assign an app to the new group through the real app row.
    scroll_to_top()
    root, app_nodes = wait_text("Chrome", exact=True, scroll=True)
    tap_node(app_nodes[0])
    wait_text("Choose groups for Chrome", contains=True)
    tap_text("JourneyTab", exact=True)
    time.sleep(0.6)
    # The picker can close on its own when the only group is picked; older builds show OK.
    if find_nodes(dump_ui(), "OK", exact=True):
        tap_text("OK", exact=True)
        time.sleep(0.8)
    check_health("app groups app picker")

    # Rename the group.
    tap_text("Rename", exact=True, scroll=True)
    wait_text("Group name")
    click_edit_field("Group name", clear_first=True, text="JourneyTab2")
    hide_keyboard()
    tap_text("Save", exact=True)
    time.sleep(0.8)
    wait_text("JourneyTab2", exact=True)
    check_health("app groups rename")

    # Remove the group using the button on its own row.
    root, nodes = scroll_find("JourneyTab2", exact=True)
    parents = parent_map(root)
    remove_button = None
    for node in nodes:
        row = parents.get(node)
        if row is not None:
            buttons = [n for n in row.iter("node") if matches(n, "Remove", exact=True)]
            if buttons:
                remove_button = buttons[0]
                break
    if remove_button is None:
        raise JourneyFailure("Remove button for JourneyTab2 not found")
    tap_node(remove_button)
    time.sleep(0.7)
    if find_nodes(dump_ui(), "JourneyTab2", exact=True):
        raise JourneyFailure("JourneyTab2 still present after Remove")
    log("app group removed")
    check_health("app groups remove")


def stage_predictions():
    log("== Feature journey: Prediction data dialogs and rule builder flow")
    open_settings("slingshot-predictions", "Prediction data")
    tap_text("Prediction data", exact=True, scroll=False)
    wait_text("Signals right now", timeout=12)
    check_health("prediction data screen")

    tap_text("Delete all learned data", scroll=True)
    wait_text("Delete all learned data?")
    tap_text("Cancel", exact=True)
    check_health("prediction delete all dialog")

    tap_text("Reset predictions to empty", scroll=True)
    wait_text("Reset predictions to empty?")
    tap_text("Cancel", exact=True)
    check_health("prediction reset dialog")

    # Open the Predictions screen, then its App rules page.
    open_settings("predictions", "App rules")
    tap_text("App rules", exact=True, scroll=True)
    wait_text("Add rule", scroll=True)
    tap_text("Add rule", exact=True, scroll=True)
    wait_text("New rule")
    click_edit_field("Rule name (optional)", text="JourneyRule")
    hide_keyboard()
    tap_text("Add condition", exact=True)
    wait_text("Time range", exact=True)
    tap_text("Time range", exact=True)
    time.sleep(0.8)
    wait_text("Save rule", exact=True, timeout=10)
    tap_text("Save rule", exact=True)
    time.sleep(0.8)
    wait_text("Pick apps", exact=True, timeout=10)
    tap_text("Pick apps", exact=True)
    wait_text("Pick apps", exact=True)
    # Choose Chrome in the app list, then Done.
    root, nodes = wait_text("Chrome", contains=True, timeout=10)
    tap_node(nodes[0])
    tap_text("Done", exact=True)
    time.sleep(0.8)
    tap_text("Save rule", exact=True)
    time.sleep(1.0)
    wait_text("JourneyRule", contains=True, scroll=False)
    log("rule saved")
    check_health("rules builder create")

    tap_text("Test now", exact=True)
    wait_text("Test rule now")
    tap_text("Close", exact=True)
    check_health("rules test now dialog")

    tap_text("Edit", exact=True)
    wait_text("Edit rule")
    tap_text("Cancel", exact=True)
    check_health("rules edit dialog")

    tap_text("Delete", exact=True)
    time.sleep(0.8)
    if find_nodes(dump_ui(), "JourneyRule", contains=True):
        raise JourneyFailure("JourneyRule still present after Delete")
    log("rule deleted")
    check_health("rules delete")


def stage_page_effects_and_look():
    log("== Feature journey: Page effects, icon style and simple mode")
    open_settings("slingshot-page-effects", "Page effects")
    for row in ("Home screen transition", "App drawer scroll effect"):
        tap_text(row, exact=True, scroll=True)
        wait_text("Cancel", exact=True)
        tap_text("Cancel", exact=True)
        check_health(f"page effects {row} dialog")

    open_settings("slingshot-icon-style", "Icon style")
    tap_text("Dark theme schedule", exact=True, scroll=True)
    wait_text("Done", exact=True, timeout=10)
    tap_text("Start time", exact=True)
    wait_text("Cancel", exact=True, timeout=10, casefold=True)
    tap_text("Cancel", exact=True, casefold=True)
    time.sleep(0.5)
    wait_text("Done", exact=True, timeout=8)
    tap_text("Done", exact=True)
    check_health("icon style dark theme schedule dialog and time picker")
    exercise_switch("Pure black dark theme", True, "icon style pure black")
    check_health("icon style screen")

    open_settings("slingshot-simple-mode", "Simple mode")
    try:
        exercise_switch("Simple mode", False, "simple mode switch")
    except JourneyFailure as exc:
        log(f"simple mode switch not found as a normal switch: {exc}")
    check_health("simple mode screen")


def stage_backup_feedback_bug_update():
    log("== Feature journey: Backup, feedback, bug captures and update screens")
    open_settings("slingshot-backup", "Backup")
    for row in ("Back up to .slingshotbackup", "Restore .slingshotbackup"):
        tap_text(row, contains=True, scroll=True)
        wait_not_resumed("PreferenceActivity", 15, f"{row} picker")
        time.sleep(0.8)
        log(f"{row}: picker foreground {short(resumed())}")
        press_back()
        wait_resumed("PreferenceActivity", 15, f"{row} back")
        check_health(f"backup {row} picker")
    # Nova import and reset layout sit on the Backup and your data area screen.
    open_settings("slingshot-backup-data", "Import from Nova")
    tap_text("Import from Nova", exact=True, scroll=True)
    wait_not_resumed("PreferenceActivity", 15, "Nova import picker")
    time.sleep(0.8)
    log(f"Import from Nova: picker foreground {short(resumed())}")
    press_back()
    wait_resumed("PreferenceActivity", 15, "Nova import back")
    check_health("Nova import picker")

    tap_text("Reset layout to default", exact=True, scroll=True)
    wait_text("Reset layout to default?")
    tap_text("Cancel", exact=True)
    check_health("reset layout dialog")

    tap_text("Your data", exact=True, scroll=True)
    wait_text("Your data", exact=True, scroll=False)
    time.sleep(0.5)
    check_health("your data screen from backup area")
    press_back()
    wait_resumed("PreferenceActivity", 15, "back to backup area")

    open_settings("slingshot-feedback", "Feedback")
    for label in (
        "Bug",
        "Include app version and phone model",
        "Include my last crash log if there is one",
    ):
        tap_text(label, exact=True, scroll=True)
        time.sleep(0.4)
    tap_text("Idea", exact=True, scroll=True)
    tap_text("Other", exact=True, scroll=True)
    tap_text("Bug", exact=True, scroll=True)
    check_health("feedback screen checkboxes")

    open_settings("slingshot-bug-captures", "Bug upload token")
    tap_text("Save list to Downloads", contains=True, scroll=True)
    time.sleep(0.7)
    try:
        tap_text("Clear", exact=True, scroll=True, timeout=8)
        time.sleep(0.6)
        if find_nodes(dump_ui(), "Cancel", exact=True):
            tap_text("Cancel", exact=True)
    except JourneyFailure:
        pass
    check_health("bug captures actions")
    try:
        tap_text("Turn on the floating bug button", contains=True, scroll=True, timeout=8)
        wait_not_resumed("PreferenceActivity", 15, "bug button accessibility settings")
        time.sleep(1.0)
        log(f"bug button accessibility foreground: {short(resumed())}")
        press_back()
        wait_resumed("PreferenceActivity", 15, "bug captures after accessibility")
    except JourneyFailure as exc:
        log(f"floating bug button row not found: {exc}")
    check_health("bug captures floating button")

    open_settings("slingshot-update", "Check for updates")
    time.sleep(2.5)
    check_health("update screen")


def main():
    start = time.time()
    try:
        adb("wait-for-device", timeout=30)
        wake()
        stage_news()
        stage_extras()
        stage_message_centre_settings()
        stage_home_pages()
        stage_integrations()
        stage_dock_search()
        stage_categories()
        stage_drawer_tabs()
        stage_predictions()
        stage_page_effects_and_look()
        stage_backup_feedback_bug_update()
        check_health("feature journey final")
        log(f"FEATURE JOURNEY RESULT: PASSED in {int(time.time() - start)}s")
        return 0
    except JourneyFailure as exc:
        log(f"FEATURE JOURNEY RESULT: FAILED: {exc}")
        try:
            log("current foreground: " + short(resumed()))
            log("visible texts: " + str(staged_launcher_texts()))
        except Exception:
            pass
        dump_launcher_state()
        logs = crash_logs()
        if logs:
            log(logs)
        try:
            adb("logcat", "-d", "-s", "SlingshotSmoke:*", timeout=15)
        except Exception:
            pass
        return 1
    except Exception as exc:
        log(f"FEATURE JOURNEY RESULT: FAILED with {type(exc).__name__}: {exc}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
