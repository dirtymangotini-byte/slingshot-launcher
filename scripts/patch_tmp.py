p = 'scripts/ci-news-fixes-check.py'
s = open(p).read()
old = '''    handles = visible_nodes(root, "Drag to move feed", exact=True)
    target_rows = visible_nodes(root, order_before_drag[2], exact=True)
    if not handles or not target_rows:
        fail("drag handle or third row not found")
    handle_box = handles[0][1]
    target_box = target_rows[0][1]
    x1 = (handle_box[0] + handle_box[2]) // 2
    y1 = (handle_box[1] + handle_box[3]) // 2
    x2 = x1
    y2 = (target_box[1] + target_box[3]) // 2
'''
new = '''    handles = visible_nodes(root, "Drag to move feed", exact=True)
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
'''
assert old in s, 'drag block not found'
open(p, 'w').write(s.replace(old, new))
print('patched drag target')
