#!/usr/bin/env python3
"""Slingshot 2.0.41: on-device check of the News fixes and drawer tab swipes.

What it checks on the emulator:
1. News page: the privacy subtext is gone, Refresh is an icon, the Settings icon is next to it,
   and the Sort feeds and Add source chips are gone from the chip row (issue #63 and #64).
2. Pinned pills: a vertical scroll moves the stories while the chips keep the same screen
   position (issue #63).
3. News settings: the settings icon opens a page with Sort feeds and Add news source, and Add
   news source opens the picker (issue #64).
4. Sort feeds: only feeds that are on are listed (no Off rows), Move to bottom and Move to top
   change the saved order, and a real drag on the handle reorders the feeds (issue #62).
5. App drawer tabs: a sideways swipe moves to the next drawer tab in the tab row order
   (issue #81). From Communication it goes to the next category and the previous tab, never
   to the Work page, and the tab row scrolls to show the selected tab.
6. The same screens at 200% text and in Arabic (RTL).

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
LAUNCHER = f"{PKG}/app.lawnchair.LawnchairLauncher"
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


def seed_drawer(selected="profile:personal"):
    body = "\n".join([
        xml_string("selected_tab", selected),
    ])
    write_pref("slingshot_app_categories.xml", body)


def selected_tab():
    raw = pref_text("slingshot_app_categories.xml")
    match = re.search(r'name="selected_tab">([^<]*)<', raw)
    return match.group(1) if match else ""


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


def selected_tab_node(root):
    """The selected drawer tab chip: selected state plus visible text."""
    out = []
    for node in root.iter("node"):
        if node.get("selected") != "true":
            continue
        label = (node.get("text") or "").strip()
        box = on_screen(node)
        if label and box:
            out.append((node, box, label))
    out.sort(key=lambda item: item[1][1])
    return out[0] if out else None


def open_drawer(selected="profile:personal"):
    sh("am", "force-stop", PKG)
    time.sleep(1.0)
    seed_drawer(selected)
    sh(
        "am", "start", "-W", "-a", "android.intent.action.ALL_APPS",
        "-n", LAUNCHER,
        timeout=25,
    )
    j.wait_resumed("LawnchairLauncher", 25, "app drawer")
    deadline = time.time() + 35
    reopened = False
    while time.time() < deadline:
        root = j.dump_ui()
        if selected_tab_node(root) and selected_tab() == selected:
            time.sleep(1.0)
            again = j.dump_ui()
            if selected_tab_node(again) and selected_tab() == selected:
                return again
            # On a slow cold start at 200% text the drawer can close while the home loader
            # finishes. Open it again through the normal ALL_APPS intent once.
            if not reopened:
                sh(
                    "am", "start", "-a", "android.intent.action.ALL_APPS",
                    "-n", LAUNCHER,
                    timeout=25,
                )
                reopened = True
                time.sleep(1.5)
        time.sleep(0.7)
    raise RuntimeError(
        f"app drawer did not show the selected tab {selected!r}; selected={selected_tab()!r} "
        f"texts={j.visible_texts(j.dump_ui(), limit=40)}"
    )


def swipe_drawer_tab(rtl, forward):
    """Swipe on the app list below the tab row. RTL next is a swipe to the right."""
    y = 1500
    if forward:
        start_x, end_x = (200, 900) if rtl else (900, 200)
    else:
        start_x, end_x = (900, 200) if rtl else (200, 900)
    j.log(f"DRAWER_SWIPE input swipe {start_x} {y} {end_x} {y} 300 rtl={rtl} forward={forward}")
    sh("input", "swipe", str(start_x), str(y), str(end_x), str(y), "300")
    time.sleep(1.2)
    return j.dump_ui()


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


def button_near_row(root, label, row_box):
    """Find the icon button with [label] on the same row as [row_box]."""
    if not row_box:
        return None
    row_cy = (row_box[1] + row_box[3]) // 2
    found = visible_nodes(root, label, exact=True)
    if not found:
        return None
    found.sort(key=lambda pair: abs(((pair[1][1] + pair[1][3]) // 2) - row_cy))
    node, box = found[0]
    if abs(((box[1] + box[3]) // 2) - row_cy) > max(140, (row_box[3] - row_box[1]) * 2):
        return None
    return node, box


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
    row_order_before = row_order(root)
    j.log(f"{tag}_SORT_ONLY_ON_FEEDS order={row_order_before} saved={saved_order()}")

    if not interactive:
        j.press_back()
        wait_visible("Refresh", stage=f"{tag} back from sort")
        return

    # --- Move to bottom on the first row.
    order_before = saved_order()
    if not order_before:
        fail("seeded saved order is missing on the Sort feeds page")
    first_id = order_before[0]
    first_name = next((name for name, id in NAME_TO_ID.items() if id == first_id), first_id)
    first_box = story_box(root, first_name)
    bottom_button = button_near_row(root, "Move to bottom", first_box)
    if not bottom_button:
        bottom_buttons = enabled_buttons(root, "Move to bottom")
        if not bottom_buttons:
            fail("no enabled Move to bottom button")
        bottom_button = bottom_buttons[0]
    j.tap_node(bottom_button[0])
    time.sleep(1.0)
    root = j.dump_ui()
    visible_after = row_order(root)
    ids_after_bottom = saved_order()
    all_enabled_ids = list(ids_after_bottom)
    j.log(
        f"{tag}_MOVE_BOTTOM first={first_id} visible_before={row_order_before} "
        f"visible_after={visible_after} saved={ids_after_bottom}"
    )
    if not ids_after_bottom:
        fail("Move to bottom did not save any feed order")
    if ids_after_bottom == order_before:
        fail(f"Move to bottom did not change the saved order: {ids_after_bottom}")
    if ids_after_bottom[-1] != first_id:
        fail(f"Move to bottom did not save {first_id} last: {ids_after_bottom}")
    if visible_after and visible_after[0] == first_name:
        fail(f"Move to bottom did not change the list order: {visible_after}")

    tap_label("Reset order")
    time.sleep(0.8)
    root = j.dump_ui()
    if saved_order():
        fail(f"Reset order did not clear the saved order: {saved_order()}")
    top_box = story_box(root, "Top stories")
    world_box = story_box(root, "World")
    j.log(f"{tag}_RESET_ORDER top={top_box} world={world_box} saved={saved_order()}")
    if not top_box:
        fail("Top stories is not on screen after Reset order")
    if world_box and world_box[1] <= top_box[1]:
        fail(f"Reset order did not bring back the default order: top={top_box} world={world_box}")

    # --- Move to top on the second row. After Reset order the first row is Top stories
    # and the second row is World. Tap the Move to top button on World's row.
    top_button = button_near_row(root, "Move to top", world_box)
    if not top_button:
        fail("no enabled Move to top button on the second row")
    j.tap_node(top_button[0])
    time.sleep(1.0)
    root = j.dump_ui()
    ids_top = saved_order()
    top_after = story_box(root, "Top stories")
    world_after = story_box(root, "World")
    j.log(f"{tag}_MOVE_TOP saved={ids_top} top={top_after} world={world_after}")
    if not ids_top:
        fail("Move to top did not save any feed order")
    if ids_top[0] == TOP_STORIES:
        fail(f"Move to top did not move the second feed first: {ids_top}")
    if world_after and top_after and world_after[1] >= top_after[1]:
        fail(f"Move to top did not put World above Top stories: world={world_after} top={top_after}")

    tap_label("Reset order")
    time.sleep(0.8)
    root = j.dump_ui()
    if saved_order():
        fail(f"Reset order did not clear the saved order: {saved_order()}")
    j.log(f"{tag}_RESET_ORDER_AGAIN top={story_box(root, 'Top stories')} saved={saved_order()}")

    # --- Real drag and drop on the first row's handle, down to the third row.
    handles = visible_nodes(root, "Drag to move feed", exact=True)
    if len(handles) < 3:
        fail(f"fewer than three drag handles on screen: {len(handles)}")
    before_drag_top = story_box(root, "Top stories")
    handle_box = handles[0][1]
    target_box = handles[2][1]
    x1 = (handle_box[0] + handle_box[2]) // 2
    y1 = (handle_box[1] + handle_box[3]) // 2
    x2 = x1
    y2 = (target_box[1] + target_box[3]) // 2
    j.log(f"{tag}_DRAG from=({x1},{y1}) to=({x2},{y2}) top_before={before_drag_top}")
    sh("input", "draganddrop", str(x1), str(y1), str(x2), str(y2), "3000", timeout=30)
    time.sleep(1.5)
    root = j.dump_ui()
    ids_after_drag = saved_order()
    j.log(f"{tag}_DRAG_RESULT saved_after={ids_after_drag} top_after={story_box(root, 'Top stories')}")
    if not ids_after_drag or ids_after_drag[0] == TOP_STORIES:
        j.log(f"{tag}_DRAG_RETRY with input motionevent")
        long_press_drag(x1, y1, x2, y2)
        time.sleep(1.5)
        root = j.dump_ui()
        ids_after_drag = saved_order()
        j.log(f"{tag}_DRAG_RESULT_RETRY saved_after={ids_after_drag} top_after={story_box(root, 'Top stories')}")
    if not ids_after_drag:
        fail("drag and drop did not save a feed order")
    if sorted(ids_after_drag) != sorted(all_enabled_ids):
        fail(f"drag and drop lost or added feeds: {all_enabled_ids} -> {ids_after_drag}")
    if ids_after_drag[0] == TOP_STORIES:
        fail(f"drag and drop did not move the dragged feed: {ids_after_drag}")
    if TOP_STORIES not in ids_after_drag:
        fail(f"drag and drop dropped the dragged feed: {ids_after_drag}")
    after_drag_top = story_box(root, "Top stories")
    if before_drag_top and after_drag_top and after_drag_top[1] <= before_drag_top[1] + 40:
        fail(f"drag and drop did not move Top stories down: {before_drag_top} -> {after_drag_top}")
    shot(f"sort-feeds-dragged{tag}.png")
    j.log(f"{tag}_DRAG_OK saved_after={ids_after_drag}")

    tap_label("Reset order")
    time.sleep(0.8)
    j.log(f"{tag}_DRAG_RESET top={story_box(j.dump_ui(), 'Top stories')} saved={saved_order()}")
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


def check_drawer_swipe(tag, rtl):
    root = open_drawer()
    before_tab = selected_tab()
    before_node = selected_tab_node(root)
    before_label = before_node[2] if before_node else None
    j.log(f"{tag}_DRAWER_BEFORE saved={before_tab} label={before_label} rtl={rtl}")
    if before_tab != "profile:personal":
        fail(f"{tag}: drawer did not start on the Personal tab: {before_tab!r}")
    if not before_node:
        fail(f"{tag}: selected drawer tab chip not found: {j.visible_texts(root, limit=40)}")
    shot(f"drawer-swipe-before{tag}.png")

    root = swipe_drawer_tab(rtl, True)
    after_tab = selected_tab()
    after_node = selected_tab_node(root)
    after_label = after_node[2] if after_node else None
    j.log(
        f"{tag}_DRAWER_NEXT saved={after_tab} label={after_label} "
        f"texts={' | '.join(j.visible_texts(root, limit=40))}"
    )
    if after_tab != "all":
        fail(f"{tag}: sideways swipe did not move Personal -> All apps: {after_tab!r}")
    if not after_node or after_label == before_label:
        fail(f"{tag}: selected tab chip did not change: {before_label!r} -> {after_label!r}")
    shot(f"drawer-swipe-next{tag}.png")

    root = swipe_drawer_tab(rtl, False)
    back_tab = selected_tab()
    back_node = selected_tab_node(root)
    back_label = back_node[2] if back_node else None
    j.log(f"{tag}_DRAWER_PREV saved={back_tab} label={back_label}")
    if back_tab != before_tab:
        fail(f"{tag}: swipe back did not return to Personal: {back_tab!r}")
    if not back_node or back_label != before_label:
        fail(f"{tag}: selected tab chip did not return: {back_label!r} != {before_label!r}")
    shot(f"drawer-swipe-back{tag}.png")
    j.log(f"{tag}_DRAWER_SWIPE_OK next={after_tab}({after_label}) back={back_tab}({back_label})")


CATEGORY_AFTER_COMMUNICATION = {
    "media", "games", "tools", "shopping", "news", "travel", "health",
    "finance", "food", "work", "other",
}


def check_category_drawer_swipe(tag, rtl):
    """Communication -> next category, then Communication -> previous tab (All apps)."""
    root = open_drawer("communication")
    before_tab = selected_tab()
    before_node = selected_tab_node(root)
    before_label = before_node[2] if before_node else None
    j.log(f"{tag}_COMMUNICATION_BEFORE saved={before_tab} label={before_label} rtl={rtl}")
    if before_tab != "communication":
        fail(f"{tag}: drawer did not open on Communication: {before_tab!r}")
    if not before_node:
        fail(f"{tag}: Communication tab chip not on screen: {j.visible_texts(root, limit=40)}")
    shot(f"drawer-communication-before{tag}.png")

    root = swipe_drawer_tab(rtl, True)
    next_tab = selected_tab()
    next_node = selected_tab_node(root)
    next_label = next_node[2] if next_node else None
    j.log(f"{tag}_COMMUNICATION_NEXT saved={next_tab} label={next_label}")
    if next_tab not in CATEGORY_AFTER_COMMUNICATION:
        fail(f"{tag}: swipe next from Communication went to {next_tab!r}, not the next category")
    if not next_node or next_label == before_label:
        fail(f"{tag}: next tab chip is not shown or did not change: {before_label!r} -> {next_label!r}")
    shot(f"drawer-communication-next{tag}.png")

    root = swipe_drawer_tab(rtl, False)
    back_tab = selected_tab()
    j.log(f"{tag}_COMMUNICATION_BACK saved={back_tab}")
    if back_tab != "communication":
        fail(f"{tag}: swipe back did not return to Communication: {back_tab!r}")

    root = swipe_drawer_tab(rtl, False)
    prev_tab = selected_tab()
    prev_node = selected_tab_node(root)
    prev_label = prev_node[2] if prev_node else None
    j.log(f"{tag}_COMMUNICATION_PREV saved={prev_tab} label={prev_label}")
    if prev_tab != "all":
        fail(f"{tag}: swipe previous from Communication went to {prev_tab!r}, expected All apps")
    if not prev_node:
        fail(f"{tag}: previous tab chip is not shown: {j.visible_texts(root, limit=40)}")
    shot(f"drawer-communication-previous{tag}.png")
    j.log(
        f"{tag}_CATEGORY_DRAWER_SWIPE_OK next={next_tab}({next_label}) "
        f"previous={prev_tab}({prev_label})"
    )


def set_font_scale(scale):
    sh("settings", "put", "system", "font_scale", str(scale))
    time.sleep(0.8)


def set_arabic_locale():
    out = sh("cmd", "locale", "set-app-locales", PKG, "--user", "0", "--locales", "ar-SA")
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
    check_drawer_swipe("", rtl=False)
    check_category_drawer_swipe("", rtl=False)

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
    check_drawer_swipe("-text200", rtl=False)
    check_category_drawer_swipe("-text200", rtl=False)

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
    check_drawer_swipe("-ar-rtl", rtl=(direction == "RTL"))
    check_category_drawer_swipe("-ar-rtl", rtl=(direction == "RTL"))

    sh("setprop", "debug.force_rtl", "0")
    sh("cmd", "locale", "set-app-locales", PKG, "--user", "0", "--locales", "")
    j.log("DONE")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        j.log(f"NEWS_CHECK_FAILED: {exc}")
        raise
