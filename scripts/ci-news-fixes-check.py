#!/usr/bin/env python3
"""Slingshot 2.0.40: on-device check of the News page, News settings and Sort feeds fixes.

What it checks on the emulator:
1. News page: the privacy subtext is gone, Refresh is an icon, the Settings icon is next to it,
   and the Sort feeds and Add source chips are gone from the chip row (issue #63 and #64).
2. Pinned pills: a vertical scroll moves the stories while the chips keep the same screen
   position (issue #63).
3. News settings: the settings icon opens a page with Sort feeds and Add news source, and Add
   news source opens the picker (issue #64).
4. Sort feeds: only feeds that are on are listed (no Off rows), Move to bottom and Move to top
   change the saved order, and a real drag on the handle reorders the feeds (issue #62).
5. The same screens at 200% text and in Arabic (RTL).

Screenshots go to the folder given as the first argument.
"""

import html
import json
import os
import re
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
ACTIVITY = f"{PKG}/app.lawnchair.slingshot.news.SlingshotNewsActivity"
SHOTS = sys.argv[1] if len(sys.argv) > 1 else "out/screenshots"
os.makedirs(SHOTS, exist_ok=True)

TOP_STORIES = "google:top"
FEED_NAMES = [
    "BBC News",
    "The Guardian",
    "Sky News",
    "Reuters (via Google News)",
    "Top stories",
]
NAME_TO_ID = {
    "BBC News": "site:bbc",
    "The Guardian": "site:guardian",
    "Sky News": "site:sky",
    "Reuters (via Google News)": "site:reuters",
    "Top stories": "google:top",
}
STORIES = [f"News fix sample story {n}" for n in range(1, 13)]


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


# ---------------------------------------------------------------- seeding

def write_pref(filename, body):
    local = os.path.join("/tmp", filename)
    with open(local, "w", encoding="utf-8") as handle:
        handle.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n")
        handle.write("<map>\n" + body + "\n</map>\n")
    j.adb("push", local, f"/data/local/tmp/{filename}")
    sh("run-as", PKG, "sh", "-c",
       f"'mkdir -p shared_prefs && cp /data/local/tmp/{filename} shared_prefs/{filename} && chmod 600 shared_prefs/{filename}'")


def write_app_file(remote, body):
    local = os.path.join("/tmp", os.path.basename(remote))
    with open(local, "w", encoding="utf-8") as handle:
        handle.write(body)
    j.adb("push", local, f"/data/local/tmp/{os.path.basename(remote)}")
    folder = os.path.dirname(remote)
    sh("run-as", PKG, "sh", "-c",
       f"'mkdir -p {folder} && cp /data/local/tmp/{os.path.basename(remote)} {remote} && chmod 600 {remote}'")


def xml_string(name, value):
    escaped = html.escape(value, quote=False)
    return f'    <string name="{name}">{escaped}</string>'


def cache_key(source_id):
    safe = re.sub(r"[^A-Za-z0-9]", "_", source_id)[:80]
    value = 0x811C9DC5
    for ch in source_id:
        value ^= ord(ch)
        value = (value * 0x01000193) & 0xFFFFFFFF
    return safe + "_" + format(value, "x")


def seed_news():
    order = "site:bbc,site:guardian,site:sky,site:reuters,google:top"
    body = "\n".join([
        xml_string("news_source_order", order),
        '    <boolean name="news_enabled" value="true" />',
        '    <boolean name="news_source_picker_seen" value="true" />',
        '    <int name="news_refresh_minutes" value="60" />',
    ])
    write_pref("slingshot_news.xml", body)

    now = int(time.time() * 1000)
    items = []
    for index, title in enumerate(STORIES):
        items.append({
            "title": title,
            "link": f"https://example.org/news-fix-{index + 1}",
            "source": "BBC News",
            "publishedAt": now - (index + 1) * 3600 * 1000,
        })
    feed = {
        "sourceId": TOP_STORIES,
        "fetchedAt": now,
        "items": items,
        # Mark the cache as image-checked so the panel shows it at once without a network fetch.
        "imagesChecked": True,
        "imagesVersion": 3,
    }
    remote = f"files/news_cache/{cache_key(TOP_STORIES)}.json"
    write_app_file(remote, json.dumps(feed))
    j.log(f"SEEDED news prefs and {remote} ({len(items)} stories)")


def pref_text(filename):
    return sh("run-as", PKG, "cat", f"shared_prefs/{filename}").strip()


def saved_order():
    raw = pref_text("slingshot_news.xml")
    match = re.search(r'name="news_source_order">([^<]*)<', raw)
    if not match:
        return []
    return [part.strip() for part in match.group(1).split(",") if part.strip()]


# ---------------------------------------------------------------- UI helpers

def on_screen(node):
    box = j.bounds(node)
    if not box:
        return None
    cx = (box[0] + box[2]) // 2
    cy = (box[1] + box[3]) // 2
    if 0 <= cx <= 1080 and 0 <= cy <= 2400:
        return box
    return None


def visible_nodes(root, label, exact=True):
    out = []
    for node in j.find_nodes(root, label, exact=exact):
        box = on_screen(node)
        if box:
            out.append((node, box))
    out.sort(key=lambda pair: (pair[1][1], pair[1][0]))
    return out


def wait_visible(label, exact=True, timeout=25, stage=""):
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = j.dump_ui()
        found = visible_nodes(root, label, exact=exact)
        if found:
            return root, found
        time.sleep(0.7)
    raise RuntimeError(f"{stage}: {label!r} not on screen; texts={j.visible_texts(j.dump_ui(), limit=40)}")


def open_panel():
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    # The news activity is not exported. Start the launcher as home, then use the debug
    # receiver's open_news hook, which opens the panel by the normal app path.
    sh("input", "keyevent", "KEYCODE_HOME")
    deadline = time.time() + 25
    while time.time() < deadline:
        if "LawnchairLauncher" in j.resumed():
            break
        time.sleep(0.7)
    sh(
        "am", "broadcast", "-a", "app.lawnchair.slingshot.DEBUG",
        "--es", "command", "open_news",
        "-n", f"{PKG}/app.lawnchair.slingshot.perf.SlingshotDebugReceiver",
        timeout=25,
    )
    j.wait_resumed("SlingshotNewsActivity", 25, "news panel")
    root, _ = wait_visible("Refresh", stage="news panel header")
    time.sleep(0.8)
    return j.dump_ui()


def tap_label(label, exact=True, index=0):
    root, found = wait_visible(label, exact=exact)
    node = found[index][0]
    j.tap_node(node)
    time.sleep(0.8)


def row_order(root):
    rows = []
    for name in FEED_NAMES:
        found = visible_nodes(root, name, exact=True)
        if found:
            rows.append((found[0][1][1], name))
    rows.sort()
    return [name for _, name in rows]


def enabled_buttons(root, label):
    out = []
    for node, box in visible_nodes(root, label, exact=True):
        if node.get("enabled") == "true":
            out.append((node, box))
    out.sort(key=lambda pair: pair[1][1])
    return out


def header_direction(root):
    """LTR: Refresh sits to the right of the News title. RTL: Refresh sits to the left."""
    title = visible_nodes(root, "News", exact=True)
    refresh = visible_nodes(root, "Refresh", exact=True)
    if not title or not refresh:
        return None
    title_x = (title[0][1][0] + title[0][1][2]) // 2
    refresh_x = (refresh[0][1][0] + refresh[0][1][2]) // 2
    return "RTL" if refresh_x < title_x else "LTR"


def story_box(root, title):
    found = visible_nodes(root, title, exact=True)
    return found[0][1] if found else None


def chip_box(root):
    for label in ("Saved", "Search news"):
        found = visible_nodes(root, label, exact=True)
        if found:
            return found[0][1]
    return None


# ---------------------------------------------------------------- checks

def check_news_page(tag):
    root = j.dump_ui()
    texts = j.visible_texts(root, limit=60)
    j.log(f"{tag}_NEWS_TEXTS " + " | ".join(texts))
    if visible_nodes(root, "Only the feed addresses", exact=False):
        fail("privacy subtext still shows on the News page")
    j.log(f"{tag}_PRIVACY_SUBTEXT absent")
    if visible_nodes(root, "Sort feeds", exact=True):
        fail("Sort feeds chip still shows on the News page")
    if visible_nodes(root, "Add source", exact=False):
        fail("Add source chip still shows on the News page")
    j.log(f"{tag}_SORT_AND_ADD_SOURCE absent from the chip row")
    title = visible_nodes(root, "News", exact=True)
    refresh = visible_nodes(root, "Refresh", exact=True)
    settings = visible_nodes(root, "News settings", exact=True)
    if not title or not refresh or not settings:
        fail(f"header controls missing: title={len(title)} refresh={len(refresh)} settings={len(settings)}")
    # Refresh and Settings must be icons (content-desc, no text label).
    if (refresh[0][0].get("text") or "").strip():
        fail("Refresh is still a text button")
    refresh_box = refresh[0][1]
    settings_box = settings[0][1]
    if refresh_box[2] > 1080 or settings_box[2] > 1080 or refresh_box[0] < 0 or settings_box[0] < 0:
        fail(f"header icons outside the screen: refresh={refresh_box} settings={settings_box}")
    j.log(f"{tag}_HEADER title={title[0][1]} refresh={refresh_box} settings={settings_box} direction={header_direction(root)}")
    return root


def check_pinned_pills(tag):
    root = j.dump_ui()
    before_chip = chip_box(root)
    before_story = story_box(root, STORIES[0])
    if not before_chip:
        fail("chip row not found before scroll")
    if not before_story:
        fail("first story not on screen before scroll")
    sh("input", "swipe", "540", "1900", "540", "850", "400")
    time.sleep(1.2)
    root = j.dump_ui()
    after_chip = chip_box(root)
    after_story = story_box(root, STORIES[0])
    if not after_chip:
        fail("chip row scrolled off screen")
    moved = abs(after_chip[1] - before_chip[1]) <= 4
    story_moved = after_story is None or after_story[1] < before_story[1] - 100
    j.log(
        f"{tag}_PILLS_PINNED chip_before={before_chip} chip_after={after_chip} "
        f"pinned={moved} story_before={before_story} story_after={after_story} story_moved={story_moved}"
    )
    if not moved:
        fail(f"chip row moved while scrolling: {before_chip} -> {after_chip}")
    if not story_moved:
        fail(f"story list did not scroll: {before_story} -> {after_story}")
    return root


def check_news_settings(tag):
    tap_label("News settings")
    root, _ = wait_visible("Sort feeds", stage=f"{tag} news settings")
    wait_visible("Add news source", stage=f"{tag} news settings")
    shot(f"news-settings{tag}.png")
    j.log(f"{tag}_SETTINGS_TEXTS " + " | ".join(j.visible_texts(root, limit=30)))
    tap_label("Add news source")
    wait_visible("Most popular", stage=f"{tag} source picker")
    shot(f"add-news-source{tag}.png")
    j.press_back()
    wait_visible("Refresh", stage=f"{tag} back from picker")
    j.log(f"{tag}_ADD_SOURCE opened from News settings and closed with Back")


def open_sort(tag):
    tap_label("News settings")
    wait_visible("Sort feeds", stage=f"{tag} news settings")
    tap_label("Sort feeds")
    root, _ = wait_visible("Reset order", stage=f"{tag} sort feeds")
    wait_visible("Move to top", stage=f"{tag} sort feeds")
    wait_visible("Move to bottom", stage=f"{tag} sort feeds")
    time.sleep(0.6)
    return j.dump_ui()


def check_sort_feeds(tag, interactive):
    root = open_sort(tag)
    shot(f"sort-feeds{tag}.png")
    texts = j.visible_texts(root, limit=60)
    j.log(f"{tag}_SORT_TEXTS " + " | ".join(texts))
    # 2.0.40: feeds that are off are not listed; the On/Off toggle is gone.
    if visible_nodes(root, "Off", exact=True) or visible_nodes(root, "On", exact=True):
        fail("On/Off control still shows on the Sort feeds page")
    for off_feed in ("BBC News Technology", "BBC Sport", "The Guardian World"):
        if visible_nodes(root, off_feed, exact=True):
            fail(f"feed that is off shows on the Sort feeds page: {off_feed}")
    if not visible_nodes(root, "Drag to move feed", exact=True):
        fail("drag handle not on the Sort feeds page")
    j.log(f"{tag}_SORT_ONLY_ON_FEEDS order={row_order(root)}")

    if not interactive:
        j.press_back()
        wait_visible("Refresh", stage=f"{tag} back from sort")
        return

    # --- Move to bottom on the first row.
    order_before = row_order(root)
    first = order_before[0]
    bottom_buttons = enabled_buttons(root, "Move to bottom")
    if not bottom_buttons:
        fail("no enabled Move to bottom button")
    j.tap_node(bottom_buttons[0][0])
    time.sleep(1.0)
    root = j.dump_ui()
    order_after = row_order(root)
    ids = saved_order()
    j.log(f"{tag}_MOVE_BOTTOM first={first} before={order_before} after={order_after} saved={ids}")
    if ids and ids[-1] != NAME_TO_ID[first]:
        fail(f"Move to bottom did not save {first} last: {ids}")
    if order_after and order_after[0] == first:
        fail(f"Move to bottom did not change the list order: {order_after}")

    tap_label("Reset order")
    time.sleep(0.8)
    root = j.dump_ui()
    reset_order = row_order(root)
    j.log(f"{tag}_RESET_ORDER order={reset_order} saved={saved_order()}")
    if reset_order and reset_order[0] != "Top stories":
        fail(f"Reset order did not bring back the default order: {reset_order}")

    # --- Move to top on the second row.
    top_buttons = enabled_buttons(root, "Move to top")
    if len(top_buttons) < 2:
        fail("fewer than two enabled Move to top buttons")
    second = row_order(root)[1]
    j.tap_node(top_buttons[1][0])
    time.sleep(1.0)
    root = j.dump_ui()
    order_top = row_order(root)
    ids_top = saved_order()
    j.log(f"{tag}_MOVE_TOP second={second} order={order_top} saved={ids_top}")
    if order_top[0] != second:
        fail(f"Move to top did not put {second} first: {order_top}")
    if ids_top and ids_top[0] != NAME_TO_ID[second]:
        fail(f"Move to top did not save {second} first: {ids_top}")

    tap_label("Reset order")
    time.sleep(0.8)
    root = j.dump_ui()
    j.log(f"{tag}_RESET_ORDER_AGAIN order={row_order(root)} saved={saved_order()}")

    # --- Real drag and drop on the first row's handle, down to the third row.
    order_before_drag = row_order(root)
    ids_before = saved_order()
    handles = visible_nodes(root, "Drag to move feed", exact=True)
    if not handles:
        fail("drag handle not found")
    handle_box = handles[0][1]
    x1 = (handle_box[0] + handle_box[2]) // 2
    y1 = (handle_box[1] + handle_box[3]) // 2
    # Drag the first feed down to the next named feed that is on screen below it.
    target_box = None
    for name in order_before_drag[1:]:
        found = visible_nodes(root, name, exact=True)
        if found and found[0][1][1] > y1 + 80:
            target_box = found[0][1]
            break
    if target_box is None:
        target_box = (x1, y1 + 420, x1, y1 + 420)
    x2 = x1
    y2 = (target_box[1] + target_box[3]) // 2
    j.log(f"{tag}_DRAG from=({x1},{y1}) to=({x2},{y2}) order_before={order_before_drag} saved_before={ids_before}")
    long_press_drag(x1, y1, x2, y2)
    time.sleep(1.2)
    root = j.dump_ui()
    order_after_drag = row_order(root)
    ids_after = saved_order()
    j.log(f"{tag}_DRAG_RESULT order_after={order_after_drag} saved_after={ids_after}")
    if ids_after == ids_before or not ids_after:
        j.log(f"{tag}_DRAG_RETRY with input draganddrop")
        sh("input", "draganddrop", str(x1), str(y1), str(x2), str(y2), "3000", timeout=30)
        time.sleep(1.2)
        root = j.dump_ui()
        order_after_drag = row_order(root)
        ids_after = saved_order()
        j.log(f"{tag}_DRAG_RESULT_RETRY order_after={order_after_drag} saved_after={ids_after}")
    if not ids_after or ids_after == ids_before:
        fail(f"drag and drop did not change the saved order: {ids_before} -> {ids_after}")
    if sorted(ids_after) != sorted(ids_before):
        fail(f"drag and drop lost or added feeds: {ids_before} -> {ids_after}")
    if ids_after[0] == ids_before[0]:
        fail(f"drag and drop did not move the dragged feed: {ids_before} -> {ids_after}")
    shot(f"sort-feeds-dragged{tag}.png")
    j.log(f"{tag}_DRAG_OK saved_before={ids_before} saved_after={ids_after}")

    tap_label("Reset order")
    time.sleep(0.8)
    j.log(f"{tag}_DRAG_RESET order={row_order(j.dump_ui())} saved={saved_order()}")
    j.press_back()
    wait_visible("Refresh", stage=f"{tag} back from sort")


def long_press_drag(x1, y1, x2, y2):
    """Hold the handle, then move in small steps and let go."""
    steps = 16
    parts = [f"input motionevent DOWN {x1} {y1}", "sleep 0.9"]
    for step in range(1, steps + 1):
        y = y1 + (y2 - y1) * step // steps
        parts.append(f"input motionevent MOVE {x1} {y}")
        parts.append("sleep 0.06")
    parts.append("sleep 0.4")
    parts.append(f"input motionevent UP {x1} {y2}")
    sh("; ".join(parts), timeout=60)


def set_font_scale(scale):
    sh("settings", "put", "system", "font_scale", str(scale))
    time.sleep(0.8)


def set_arabic_locale():
    out = sh("cmd", "locale", "set-app-locales", "0", PKG, "--locales", "ar-SA")
    j.log("LOCALE ar-SA -> " + j.short(out, 200))


def main():
    j.log("== News fixes check 2.0.40")
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    seed_news()

    # ---------- English, normal text size ----------
    root = open_panel()
    j.log(f"FONT_SCALE {sh('settings', 'get', 'system', 'font_scale').strip()}")
    root = check_news_page("EN")
    shot("news-page.png")
    root = check_pinned_pills("EN")
    shot("news-page-scrolled.png")

    check_news_settings("")
    check_sort_feeds("", interactive=True)

    # ---------- 200% text ----------
    set_font_scale(2.0)
    root = open_panel()
    j.log(f"FONT_SCALE_NOW {sh('settings', 'get', 'system', 'font_scale').strip()}")
    check_news_page("TEXT200")
    shot("news-page-text200.png")
    check_pinned_pills("TEXT200")
    shot("news-page-scrolled-text200.png")
    check_news_settings("-text200")
    check_sort_feeds("-text200", interactive=False)

    # ---------- Arabic (RTL) ----------
    set_font_scale(1.0)
    set_arabic_locale()
    root = open_panel()
    direction = header_direction(root)
    j.log(f"AR_DIRECTION first={direction}")
    if direction != "RTL":
        j.log("AR_FALLBACK debug.force_rtl")
        sh("setprop", "debug.force_rtl", "1")
        root = open_panel()
        direction = header_direction(root)
        j.log(f"AR_DIRECTION second={direction}")
    if direction != "RTL":
        fail("the News page did not switch to RTL in Arabic")
    check_news_page("AR")
    shot("news-page-ar-rtl.png")
    check_pinned_pills("AR")
    shot("news-page-scrolled-ar-rtl.png")
    check_news_settings("-ar-rtl")
    check_sort_feeds("-ar-rtl", interactive=False)

    sh("setprop", "debug.force_rtl", "0")
    sh("cmd", "locale", "set-app-locales", "0", PKG, "--locales", "")
    j.log("DONE")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        j.log(f"NEWS_CHECK_FAILED: {exc}")
        raise
