# Free placement (part 1 of the bundled release, unreleased)

Free placement is an optional home screen mode. It is **off by default**. The normal cell grid
stays the default and keeps working when the mode is off.

## Where the setting is

Home screen -> Widgets -> **Free placement** (switch, off by default), with **Alignment guides**
below it (on by default, enabled only while free placement is on). Both rows are in settings
search, together with **Resize icon**.

The setting files are private `SharedPreferences`:

- `slingshot_free_placement` -> `free_placement_enabled` (default `false`)
- `slingshot_free_placement` -> `alignment_guides_enabled` (default `true`)

## What it does

- A free item is laid out at a page-relative position and size instead of at its grid cell.
  Icons, folders, icon groups, widgets and widget stacks all use the same fields, so all of
  them can sit at free positions on a home page.
- While a free item is dragged, the workspace does not push other items around and does not
  show the cell drop outline. It shows alignment guides instead.
- Snapping covers page edges, page centres, other items' edges and centres, and **equal gaps**
  between two neighbours on the same axis. A snap applies only inside the guide tolerance
  (8 dp). With **Alignment guides** off, the item keeps the raw drop position and no lines are
  drawn.
- Dropping a widget or icon group on a widget stack still adds a stack page. Dragging a widget
  or group onto another app icon still uses the normal folder rules. Dropping onto the dock
  uses the normal dock layout and clears free fields.
- With free placement on, long-press a home app icon -> **Resize icon** opens a size dialog
  (70% to 160%). For an icon group, open the group editor -> **Free size**. The dialog stores
  a free width and height; it does not change the grid span.
- Turning free placement off hides the free layout and returns items to their grid cells. The
  stored free values stay in the database, so turning the mode on again brings the free layout
  back. Dropping an item while the mode is off clears its free values.

## Data and backup

Four optional integer columns on `favorites` hold the values as permille of page width/height
(0..10000):

| Column | Meaning |
|---|---|
| `freeX`, `freeY` | left and top of the free rectangle on the page |
| `freeW`, `freeH` | width and height of the free rectangle |

All four are `0` for a normal grid item. `freeW > 0 && freeH > 0` means the item is free.
The page-relative unit keeps the layout when the screen size or orientation changes.

- Database schema: **39**, with a non-destructive 38 -> 39 upgrade that adds the four columns.
- Downgrade file: `res/raw/downgrade_schema.json` has `"version": 39` and
  `"downgrade_to_38": []`. Older versions ignore the extra columns, so no downgrade SQL is
  needed. The older `downgrade_to_37` entry is kept.
- Backup: `.slingshotbackup` carries the values in `launcher.db` (`backup.zip`) and also in a
  readable `free_placement.json` entry (version 1, ids, screen, container, `freeX`, `freeY`,
  `freeW`, `freeH`). Restore takes the layout from the database rows; the readable entry is
  validated and logged. Older backups without the entry restore as before. Free positions are
  restored with the same lister/loader as every other favorite row.

## Limits and known gaps

- Home screen pages only. The dock and folders keep their normal layout.
- Free placement uses the page box. An item can visually overlap another item; free mode does
  not resolve overlaps or push items away.
- Per-icon resize applies to apps, shortcuts and icon groups. Widgets can move freely but are
  not freely resized by this control; they keep the normal widget resize handles.
- Free sizes for icons and groups change the measured view size in `ShortcutAndWidgetContainer`.
  Widgets keep their cell-based measured size and are only moved.
- Widget stacks and folders are laid out at free positions, but their inner pages/cells are
  unchanged.
- The system long-press menu gets **Resize icon** only while free placement is on. Icon groups
  open their own editor, so their free size button is inside that editor.
- A free item still has a cell (`cellX`, `cellY`) as a fallback for older versions and for
  actions that use cells, including stack drop targets and folder creation.
- This mode was built and unit tested, not run on a phone or emulator screen in this pass.

## Tests

`tests/unit/app/lawnchair/slingshot/home/FreePlacementTest.kt` covers permille conversion and
clamping, edge and centre snapping with guides, equal spacing on both axes, no-snap when out of
range, resize limits, backup codec round trip and clamping, the archive reader entry, and the
schema/settings/layout wiring. `WidgetStackTest` checks the schema version and downgrade
entries.
