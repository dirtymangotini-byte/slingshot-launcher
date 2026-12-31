#!/usr/bin/env python3
"""Slingshot multi-screenshot bug capture flow for the Android emulator.

Opens the floating bug button, captures the first screen, types a note, adds 2 more screens,
removes 1 thumbnail, checks that the note is still there, sends all kept screens in one GitHub
issue, then reads the issue back from GitHub and checks both images and the note in the body.
Saves emulator and issue screenshots to out/screenshots.
"""

import json
import os
import re
import shutil
import struct
import subprocess
import sys
import time
import zlib
import xml.etree.ElementTree as ET

PKG = os.environ.get("PKG", "com.mangotini.slingshot.debug")
LAUNCHER = os.environ.get("LAUNCHER_COMPONENT", f"{PKG}/app.lawnchair.LawnchairLauncher")
SETTINGS = f"{PKG}/app.lawnchair.ui.preferences.PreferenceActivity"
REPO = os.environ.get("SLINGSHOT_BUG_REPORT_REPO", "dirtymangotini-byte/slingshot-bug-reports")
TOKEN = os.environ.get("SLINGSHOT_BUG_REPORT_TOKEN", "")
RUN = os.environ.get("GITHUB_RUN_NUMBER", "local")
SHOTS = os.environ.get("SLINGSHOT_SHOTS_DIR") or "out/screenshots"
ADB = os.environ.get("ADB") or shutil.which("adb") or "adb"
UI_XML = "/sdcard/slingshot-bugflow-ui.xml"
IMAGE_RE = re.compile(r"!\[Screenshot(?: \d+)?\]\((https://[^)]+)\)")


class FlowFailure(Exception):
    pass


def log(message):
    print(message, flush=True)


def adb(*args, timeout=40, binary=False):
    result = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    if binary:
        return result.stdout or b""
    return (result.stdout or b"").decode("utf-8", "replace") + (result.stderr or b"").decode("utf-8", "replace")


def screenshot(name):
    try:
        os.makedirs(SHOTS, exist_ok=True)
        data = adb("exec-out", "screencap", "-p", timeout=30, binary=True)
        if data.startswith(b"\x89PNG"):
            path = os.path.join(SHOTS, name)
            with open(path, "wb") as handle:
                handle.write(data)
            log(f"screenshot saved: {path}")
        else:
            log(f"screenshot skipped (no PNG data): {name}")
    except Exception as exc:
        log(f"screenshot failed: {name}: {exc}")


def dump_ui(attempts=5):
    last = ""
    for _ in range(attempts):
        try:
            adb("shell", "uiautomator", "dump", UI_XML, timeout=25)
            xml = adb("exec-out", "cat", UI_XML, timeout=25)
            start = xml.find("<?xml")
            if start > 0:
                xml = xml[start:]
            if "<hierarchy" in xml:
                root = ET.fromstring(xml)
                dismiss_anr(root)
                return root
            last = " ".join(xml.split())[:200]
        except Exception as exc:
            last = str(exc)
        time.sleep(0.8)
    raise FlowFailure(f"uiautomator dump failed: {last}")


def bounds(node):
    match = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds") or "")
    if not match:
        return None
    return tuple(map(int, match.groups()))


def center(node):
    x1, y1, x2, y2 = bounds(node)
    return (x1 + x2) // 2, (y1 + y2) // 2


def tap_node(node, wait=0.8):
    x, y = center(node)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def find_nodes(root, label, exact=True, contains=False, package=PKG):
    out = []
    for node in root.iter("node"):
        if package is not None and node.get("package") != package:
            continue
        values = [(node.get("text") or "").strip(), (node.get("content-desc") or "").strip()]
        for value in values:
            if not value:
                continue
            if contains and label in value:
                out.append(node)
                break
            if exact and value == label:
                out.append(node)
                break
    return out


def visible_texts(root, limit=40):
    texts = []
    for node in root.iter("node"):
        for value in ((node.get("text") or "").strip(), (node.get("content-desc") or "").strip()):
            if value:
                texts.append(value[:70])
                if len(texts) >= limit:
                    return texts
    return texts


def dismiss_anr(root):
    texts = " ".join((n.get("text") or "") for n in root.iter("node"))
    if "isn't responding" not in texts:
        return
    for node in root.iter("node"):
        if (node.get("text") or "").strip() == "Wait":
            tap_node(node)
            time.sleep(1.0)
            return


def wait_text(label, exact=True, contains=False, timeout=20, package=PKG):
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump_ui()
        nodes = find_nodes(root, label, exact=exact, contains=contains, package=package)
        if nodes:
            return root, nodes
        time.sleep(0.7)
    raise FlowFailure(f"text {label!r} not found; visible={visible_texts(dump_ui())}")


def tap_text(label, exact=True, contains=False, timeout=20, index=0):
    _, nodes = wait_text(label, exact=exact, contains=contains, timeout=timeout)
    tap_node(nodes[index])
    time.sleep(0.6)


def wait_gone(label, timeout=15):
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            nodes = find_nodes(dump_ui(), label)
        except FlowFailure:
            nodes = []
        if not nodes:
            return
        time.sleep(0.6)
    raise FlowFailure(f"sheet still shows {label!r}")


def bug_button_point():
    """Centre of the floating BUG button: 56dp circle, 8dp from the end, 280dp from the top."""
    size = adb("shell", "wm", "size")
    match = re.search(r"(\d+)x(\d+)", size)
    width = int(match.group(1)) if match else 1080
    density_text = adb("shell", "wm", "density")
    density_match = re.search(r"(\d+)", density_text)
    density = int(density_match.group(1)) / 160.0 if density_match else 2.625
    return int(width - (8 + 28) * density), int((280 + 28) * density)


def decode_png(data):
    """Decode an 8-bit RGB/RGBA non-interlaced PNG (screencap -p output)."""
    pos = 8
    idat = b""
    w = h = 0
    color_type = 6
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        kind = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            w, h, _, color_type, _, _, _ = struct.unpack(">IIBBBBB", chunk)
        elif kind == b"IDAT":
            idat += chunk
    channels = 4 if color_type == 6 else 3
    raw = zlib.decompress(idat)
    stride = w * channels
    rows = []
    prev = bytearray(stride)
    i = 0
    for _ in range(h):
        kind = raw[i]
        i += 1
        line = bytearray(raw[i:i + stride])
        i += stride
        if kind == 1:
            for x in range(channels, stride):
                line[x] = (line[x] + line[x - channels]) & 255
        elif kind == 2:
            for x in range(stride):
                line[x] = (line[x] + prev[x]) & 255
        elif kind == 3:
            for x in range(stride):
                a = line[x - channels] if x >= channels else 0
                line[x] = (line[x] + ((a + prev[x]) >> 1)) & 255
        elif kind == 4:
            for x in range(stride):
                a = line[x - channels] if x >= channels else 0
                b = prev[x]
                c = prev[x - channels] if x >= channels else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[x] = (line[x] + pr) & 255
        rows.append(line)
        prev = line
    return w, h, channels, rows


def bug_button_point_from_screen():
    """Finds the orange floating BUG button on the screenshot (it is not in UI dumps)."""
    data = adb("exec-out", "screencap", "-p", timeout=30, binary=True)
    if not data.startswith(b"\x89PNG"):
        return None
    try:
        w, h, channels, rows = decode_png(data)
    except Exception as exc:
        log(f"could not read the screenshot: {exc}")
        return None
    points = []
    for y in range(0, int(h * 0.6), 2):
        row = rows[y]
        for x in range(w // 2, w, 2):
            r, g, b = row[x * channels], row[x * channels + 1], row[x * channels + 2]
            if r > 200 and 60 < g < 120 and b < 40:
                points.append((x, y))
    if not points:
        return None
    return sum(p[0] for p in points) // len(points), sum(p[1] for p in points) // len(points)


def tap_bug_button():
    point = bug_button_point_from_screen()
    if point:
        log(f"floating bug button at {point[0]},{point[1]} (from the screen)")
        adb("shell", "input", "tap", str(point[0]), str(point[1]))
        time.sleep(0.4)
    else:
        deadline = time.time() + 10
        nodes = []
        while time.time() < deadline and not nodes:
            nodes = find_nodes(dump_ui(), "Slingshot bug button")
            if not nodes:
                time.sleep(1.0)
        if nodes:
            log("floating bug button found in the UI dump")
            tap_node(nodes[0], wait=0.4)
        else:
            x, y = bug_button_point()
            log(f"floating bug button not on screen; tapping its expected position {x},{y}")
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(0.4)
    wait_text("New bug capture", timeout=25)


def type_note(text):
    root = dump_ui()
    fields = [
        n for n in root.iter("node")
        if n.get("package") == PKG and "EditText" in (n.get("class") or "")
    ]
    if not fields:
        raise FlowFailure(f"note field not found; visible={visible_texts(root)}")
    tap_node(fields[-1], wait=1.5)
    # The software emulator can drop fast key events. Type small chunks with a short pause.
    for start in range(0, len(text), 6):
        chunk = text[start:start + 6].replace(" ", "%s")
        adb("shell", "input", "text", chunk)
        time.sleep(0.6)
    time.sleep(1.0)
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.8)


def open_settings_bug_screen():
    adb(
        "shell", "am", "start", "-W", "-n", SETTINGS,
        "-a", "android.intent.action.VIEW", "-d", "lawnchair://settings/slingshot-bug-captures",
        timeout=35,
    )
    wait_text("Bug upload token", timeout=18)
    time.sleep(1.0)


def github_get(url, out_file, accept="application/vnd.github+json"):
    """GET a GitHub URL with the token from env, through a temp curl config."""
    cfg = "/tmp/bugflow-curl.cfg"
    umask = os.umask(0o077)
    try:
        with open(cfg, "w") as handle:
            handle.write('header = "Authorization: Bearer ' + TOKEN + '"\n')
            handle.write('header = "Accept: ' + accept + '"\n')
            handle.write('header = "X-GitHub-Api-Version: 2022-11-28"\n')
            handle.write('header = "User-Agent: Slingshot-Bug-Capture-Flow"\n')
        result = subprocess.run(
            ["curl", "-sS", "--config", cfg, "-L", "-o", out_file, "-w", "%{http_code}", url],
            capture_output=True, text=True, timeout=60,
        )
        return (result.stdout or "").strip()
    finally:
        os.umask(umask)
        try:
            os.remove(cfg)
        except OSError:
            pass


def is_png_file(path):
    if not os.path.exists(path):
        return False
    with open(path, "rb") as handle:
        return handle.read(8) == b"\x89PNG\r\n\x1a\n"


def download_attachment(image_url, path):
    """Downloads a GitHub user-attachment. Tries the token web headers, then no auth."""
    code = github_get(image_url, path, accept="text/html,application/xhtml+xml,image/*,*/*;q=0.8")
    if is_png_file(path):
        return code
    result = subprocess.run(
        ["curl", "-sS", "-L", "-o", path, "-w", "%{http_code}", image_url],
        capture_output=True, text=True, timeout=60,
    )
    return (result.stdout or "").strip()


def dns_ip(host="api.github.com"):
    """Resolves a host on the emulator with ping; returns the IPv4 address or None."""
    out = adb("shell", "ping", "-c", "1", "-W", "2", host, timeout=20)
    match = re.search(r"PING " + re.escape(host) + r" \(([\d.]+)\)", out)
    return match.group(1) if match else None


def wait_device_network(label, timeout=100):
    """The emulator DNS can be slow or stuck after boot. Wait until api.github.com resolves."""
    deadline = time.time() + timeout
    last = "no DNS answer"
    kicks = 0
    while time.time() < deadline:
        ip = dns_ip()
        if ip and not ip.startswith("127."):
            log(f"device network ready {label}: api.github.com is {ip}")
            return
        last = ip or "no DNS answer"
        if kicks < 3:
            log(f"device network not ready {label}: api.github.com is {last}; cycle Wi-Fi")
            adb("shell", "cmd", "connectivity", "airplane-mode", "disable", timeout=10)
            adb("shell", "svc", "wifi", "disable", timeout=10)
            time.sleep(1.5)
            adb("shell", "svc", "wifi", "enable", timeout=10)
            kicks += 1
        time.sleep(5)
    raise FlowFailure(f"device network is not ready {label}: api.github.com is {last}")


def check_issue(note):
    url = f"https://api.github.com/repos/{REPO}/issues?state=all&per_page=30&sort=created&direction=desc"
    out = os.path.join(SHOTS, "bugflow-issues.json")
    os.makedirs(SHOTS, exist_ok=True)
    deadline = time.time() + 180
    found = None
    while time.time() < deadline:
        code = github_get(url, out)
        if code == "200":
            try:
                issues = json.load(open(out))
            except Exception:
                issues = []
            for issue in issues:
                body = issue.get("body") or ""
                if note in body and "![Screenshot" in body:
                    found = issue
                    break
        if found:
            break
        time.sleep(4)
    if not found:
        raise FlowFailure(f"issue with note {note!r} and screenshot links not found in {REPO}")
    issue_url = found.get("html_url", "")
    body = found.get("body") or ""
    log(f"GitHub issue created: {issue_url}")
    log("----- issue body -----")
    log(body)
    log("----------------------")
    images = IMAGE_RE.findall(body)
    log(f"image links in issue body: {len(images)}")
    if len(images) != 2:
        raise FlowFailure(f"expected 2 images in issue body, found {len(images)}")
    if "![Screenshot 1](" not in body or "![Screenshot 2](" not in body:
        raise FlowFailure("issue body does not label both screenshots in order")
    if "Screenshots: 2" not in body:
        raise FlowFailure("issue body does not show the screenshot count")
    if f"Note: {note}" not in body:
        raise FlowFailure("issue body lost the note typed before adding more screenshots")
    if "(no note)" in body:
        raise FlowFailure("issue body shows (no note)")
    with open(os.path.join(SHOTS, "bugflow-issue-body.md"), "w") as handle:
        handle.write(body + "\n")
    with open(os.path.join(SHOTS, "bugflow-issue.json"), "w") as handle:
        json.dump(
            {
                "html_url": issue_url,
                "number": found.get("number"),
                "title": found.get("title"),
                "body": body,
                "images": images,
            },
            handle,
            indent=2,
        )
    for index, image_url in enumerate(images, start=1):
        path = os.path.join(SHOTS, f"bugflow-issue-image-{index}.png")
        code = download_attachment(image_url, path)
        size = os.path.getsize(path) if os.path.exists(path) else 0
        is_png = is_png_file(path)
        log(f"issue image {index}: HTTP {code}, {size} bytes, png={is_png}")
        if not is_png:
            log(f"WARN: browser-only attachment link; image URL is in the issue body: {image_url}")
    return found


def main():
    wait_device_network("after launch", timeout=90)
    note = f"Bug note run {RUN} two screens"
    log("== Step 1: capture the home screen and type the note first")
    screenshot("bugflow-01-home.png")
    tap_bug_button()
    wait_text("1 screenshot added", contains=True, timeout=10)
    type_note(note)
    text = " ".join(visible_texts(dump_ui(), 60))
    log(f"sheet texts after note: {text[:400]}")
    if note not in text:
        raise FlowFailure("note text is not visible in the note field")
    screenshot("bugflow-02-sheet-one-screen-note.png")
    tap_text("Add another screen", exact=True)
    wait_gone("New bug capture", timeout=15)

    log("== Step 2: open the app drawer and capture it; the note must stay")
    adb("shell", "am", "start", "-W", "-a", "android.intent.action.ALL_APPS", "-n", LAUNCHER)
    time.sleep(3.0)
    drawer_texts = " ".join(visible_texts(dump_ui(), 40))
    log(f"app drawer texts: {drawer_texts[:220]}")
    screenshot("bugflow-03-app-drawer.png")
    tap_bug_button()
    wait_text("2 screenshots added", contains=True, timeout=10)
    text = " ".join(visible_texts(dump_ui(), 60))
    log(f"sheet texts after second screen: {text[:400]}")
    if note not in text:
        raise FlowFailure("note was lost when the second screenshot was added")
    screenshot("bugflow-04-sheet-two-screens-note.png")
    tap_text("Add another screen", exact=True)
    wait_gone("New bug capture", timeout=15)

    log("== Step 3: open a settings screen and capture it; the note must stay")
    open_settings_bug_screen()
    screenshot("bugflow-05-settings-screen.png")
    tap_bug_button()
    wait_text("3 screenshots added", contains=True, timeout=10)
    wait_text("Screenshot 3", exact=True, timeout=10)
    text = " ".join(visible_texts(dump_ui(), 60))
    if note not in text:
        raise FlowFailure("note was lost when the third screenshot was added")
    screenshot("bugflow-06-sheet-three-screens-note.png")

    log("== Step 4: remove the first thumbnail, keep two; the note must stay")
    tap_text("Remove", exact=True, index=0)
    wait_text("2 screenshots added", contains=True, timeout=10)
    wait_gone("Screenshot 3", timeout=8)
    text = " ".join(visible_texts(dump_ui(), 60))
    if note not in text:
        raise FlowFailure("note was lost when a screenshot was removed")
    screenshot("bugflow-07-sheet-two-kept-note.png")

    log("== Step 5: send the capture")
    wait_device_network("before send", timeout=100)
    tap_text("Send", exact=True)
    wait_gone("New bug capture", timeout=20)
    time.sleep(2)
    screenshot("bugflow-09-after-send.png")

    log("== Step 6: check the GitHub issue with both images and the note")
    issue = check_issue(note)
    log(f"BUG CAPTURE FLOW: issue {issue.get('html_url')} has 2 screenshots")
    log(f"BUG CAPTURE FLOW: title {issue.get('title')}")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except FlowFailure as exc:
        log(f"BUG CAPTURE FLOW FAILED: {exc}")
        try:
            screenshot("bugflow-failure.png")
        except Exception:
            pass
        sys.exit(1)
    except Exception as exc:
        log(f"BUG CAPTURE FLOW ERROR: {exc!r}")
        try:
            screenshot("bugflow-error.png")
        except Exception:
            pass
        sys.exit(1)
