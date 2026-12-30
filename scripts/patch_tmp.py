import pathlib
import sys


def replace(path, old, new):
    p = pathlib.Path(path)
    s = p.read_text()
    if old in s:
        p.write_text(s.replace(old, new, 1))
        return
    if new in s:
        return
    raise SystemExit(f"old block not found in {path}")


replace(
    "lawnchair/src/app/lawnchair/slingshot/news/NewsSourceSort.kt",
    "import androidx.compose.material.icons.filled.ArrowBack\n",
    "import androidx.compose.material.icons.automirrored.filled.ArrowBack\n",
)
replace(
    "lawnchair/src/app/lawnchair/slingshot/news/NewsSourceSort.kt",
    "                        imageVector = Icons.Filled.ArrowBack,\n",
    "                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,\n",
)
replace(
    "scripts/ci-news-fixes-check.sh",
    'python3 scripts/ci-news-fixes-check.py "$SHOTS"\nSTATUS=$?\n',
    'python3 scripts/ci-news-fixes-check.py "$SHOTS" 2>&1 | tee "$SHOTS/check.log"\nSTATUS=${PIPESTATUS[0]}\n',
)

p = pathlib.Path("scripts/ci-news-fixes-check.py")
s = p.read_text()
old_log = '    j.log(f"{tag}_SORT_ONLY_ON_FEEDS order={row_order(root)}")\n'
new_log = '    row_order_before = row_order(root)\n    j.log(f"{tag}_SORT_ONLY_ON_FEEDS order={row_order_before} saved={saved_order()}")\n'
if old_log in s:
    s = s.replace(old_log, new_log, 1)
elif new_log not in s:
    raise SystemExit("sort log line not found")

start_marker = "    # --- Move to bottom on the first row.\n"
end_marker = "def long_press_drag("
if start_marker in s:
    start = s.index(start_marker)
    end = s.index(end_marker)
    s = s[:start] + "@@NEW_BLOCK@@\n\n\n" + s[end:]

new_block = r'''    # --- Move to bottom on the first row.
    order_before = saved_order()
    if not order_before:
        fail("seeded saved order is missing on the Sort feeds page")
    first_id = order_before[0]
    first_name = next((name for name, id in NAME_TO_ID.items() if id == first_id), first_id)
    bottom_buttons = enabled_buttons(root, "Move to bottom")
    if not bottom_buttons:
        fail("no enabled Move to bottom button")
    j.tap_node(bottom_buttons[0][0])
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

    # --- Move to top on the second row. After Reset order the first row is Top stories,
    # the second row is World, and its Move to top button is the first enabled one.
    top_buttons = enabled_buttons(root, "Move to top")
    if not top_buttons:
        fail("no enabled Move to top button")
    j.tap_node(top_buttons[0][0])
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
    long_press_drag(x1, y1, x2, y2)
    time.sleep(1.2)
    root = j.dump_ui()
    ids_after_drag = saved_order()
    j.log(f"{tag}_DRAG_RESULT saved_after={ids_after_drag} top_after={story_box(root, 'Top stories')}")
    if not ids_after_drag or ids_after_drag[0] == TOP_STORIES:
        j.log(f"{tag}_DRAG_RETRY with input draganddrop")
        sh("input", "draganddrop", str(x1), str(y1), str(x2), str(y2), "3000", timeout=30)
        time.sleep(1.2)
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
    wait_visible("Refresh", stage=f"{tag} back from sort")'''
if "@@NEW_BLOCK@@" in s:
    s = s.replace("@@NEW_BLOCK@@", new_block, 1)
p.write_text(s)
print("patched news fixes check")
