#!/usr/bin/env python3
"""Builds small .novabackup test fixtures from the public Nova backup structure.

A .novabackup is a ZIP file that holds a SQLite database (launcher.db/nova.db, schema
version 38 with a Launcher3-style `favorites` table) and nova.xml (Android SharedPreferences).
The fixtures below are synthetic; they are not taken from a real user backup.
"""
from pathlib import Path
import sqlite3
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent

FAVORITES_SCHEMA = """
CREATE TABLE favorites (
  _id INTEGER PRIMARY KEY, title TEXT, intent TEXT, container INTEGER, screen INTEGER,
  cellX REAL, cellY REAL, spanX REAL, spanY REAL, itemType INTEGER,
  appWidgetId INTEGER NOT NULL DEFAULT -1, iconType INTEGER, iconPackage TEXT,
  iconResource TEXT, icon BLOB, appWidgetProvider TEXT, modified INTEGER NOT NULL DEFAULT 0,
  restored INTEGER NOT NULL DEFAULT 0, profileId LONG DEFAULT -1, rank INTEGER DEFAULT 0,
  options INTEGER DEFAULT 0, customIconSource TEXT, novaFlags INTEGER NOT NULL DEFAULT 0,
  appWidgetSource TEXT, flingUpIntent TEXT, flingDownIntent TEXT
);
CREATE TABLE allapps (
  _id INTEGER PRIMARY KEY, componentName TEXT NOT NULL, profileId LONG DEFAULT -1,
  title TEXT, icon BLOB, flags INTEGER NOT NULL DEFAULT 0, modified INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE drawer_groups (
  _id INTEGER PRIMARY KEY, title TEXT, groupType TEXT, tabOrder INTEGER DEFAULT -1,
  tabColor INTEGER DEFAULT -1, hideApps BOOLEAN, flags INTEGER NOT NULL DEFAULT 0,
  icon BLOB, modified INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE appgroups (_id INTEGER PRIMARY KEY, groupId INTEGER, component TEXT, modified INTEGER NOT NULL DEFAULT 0);
CREATE TABLE workspaceScreens (_id INTEGER, screenRank INTEGER, modified INTEGER NOT NULL DEFAULT 0);
"""

LAUNCHER_INTENT = (
    "#Intent;action=android.intent.action.MAIN;"
    "category=android.intent.category.LAUNCHER;launchFlags=0x10200000;component={};end"
)

NOVA_XML = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="desktop_grid">6x5 subgrid</string>
    <int name="desktop_grid_rows" value="6" />
    <int name="desktop_grid_cols" value="5" />
    <int name="dock_grid_cols" value="5" />
    <int name="dock_pages_count" value="1" />
    <int name="workspace_screen_count" value="2" />
    <string name="theme_icon_pack">com.teslacoilsw.launcher:Whicons:com.whicons.pack</string>
    <string name="wallpaper_scrolling">OFF</string>
    <string name="drawer_style">VERTICAL</string>
    <boolean name="drawer_fastscroll" value="true" />
    <string name="gesture_swipe_up">App drawer$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP_DRAWER;end</string>
    <string name="gesture_swipe_down">Expand notifications$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=NOTIFICATIONS;end</string>
    <string name="gesture_two_finger_scroll_up">Nova Settings$#Intent;action=android.intent.action.MAIN;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end</string>
    <string name="gesture_double_tap">Show previews$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=RECENTS;end</string>
    <string name="gesture_pinch">Show previews$#Intent;action=com.teslacoilsw.launcher.ACTION;end</string>
    <string name="gesture_two_finger_scroll_down">Search$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=TEXT_SEARCH;end</string>
    <string name="folder_window_config">WINDOW:172:-1:24:true:true:3:4:VERTICAL</string>
    <string name="folder_icon_config">ROUNDED_SQUARE:GRID_9:true:#40302:0:false:false</string>
    <string name="drawer_scroll_effect">ZOOM</string>
    <string name="scroll_effect">CUBE</string>
    <string name="desktop_cellspecs">1.5:true:14.0:262914:true:sans-serif-condensed:true:false</string>
    <string name="drawer_cellspecs">1.0:false:12.0:262914:false:sans-serif-condensed:true:true</string>
    <string name="folder_cellspecs">1.25:true:13.0:262914:false:sans-serif-condensed:true:true</string>
    <string name="desktop_width_margin">LARGE</string>
    <string name="drawer_grid">5x7</string>
    <string name="drawer_background_color">#ff112233</string>
    <string name="drawer_searchbar_position">NONE</string>
    <string name="night_mode">ALWAYS</string>
    <string name="screen_orientation">PORTRAIT</string>
    <string name="desktop_scroll_indicator">DOT</string>
    <string name="desktop_searchbar_style">{false:true:#ffffffff:1.0}:false:{{APP_SEARCH:{favicon://}}}:{DATE:ASSIST}</string>
    <boolean name="did_quickstart" value="true" />
    <string name="some_future_setting">value</string>
</map>
"""


def build_fixture(path: Path, rows, xml: str) -> None:
    with tempfile.TemporaryDirectory() as tmp:
        db_path = Path(tmp) / "nova.db"
        db = sqlite3.connect(db_path)
        db.executescript(FAVORITES_SCHEMA)
        db.execute("PRAGMA user_version = 38")
        insert = "INSERT INTO favorites (_id, title, intent, container, screen, cellX, cellY, spanX, spanY, itemType, appWidgetId, icon, appWidgetProvider, profileId, rank, options, flingUpIntent, flingDownIntent) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        for row in rows:
            db.execute(insert, row)
        db.execute("INSERT INTO workspaceScreens (_id, screenRank, modified) VALUES (0, 0, 0)")
        db.execute("INSERT INTO allapps (componentName, title) VALUES ('com.android.chrome/com.google.android.apps.chrome.Main', 'Chrome')")
        db.execute("INSERT INTO allapps (componentName, title) VALUES ('com.example.hidden/com.example.hidden.Main', 'Hidden')")
        db.execute("INSERT INTO drawer_groups (_id, title, groupType, tabOrder, hideApps, flags) VALUES (1, 'Games', 'TAB_APP_GROUP', 1, 0, 0)")
        db.execute("INSERT INTO drawer_groups (_id, title, groupType, tabOrder, hideApps, flags) VALUES (2, 'Social', 'FOLDER_APP_GROUP', 2, 0, 0)")
        # Smart folder that Nova made itself (flags bit 128): must not be imported.
        db.execute("INSERT INTO drawer_groups (_id, title, groupType, tabOrder, hideApps, flags) VALUES (3, 'Auto Smart', 'TAB_APP_GROUP', 3, 0, 128)")
        db.execute("INSERT INTO appgroups (groupId, component) VALUES (1, 'com.example.game/.Main#-1')")
        db.execute("INSERT INTO appgroups (groupId, component) VALUES (2, 'com.android.chrome/com.google.android.apps.chrome.Main#-1')")
        db.execute("INSERT INTO appgroups (groupId, component) VALUES (3, 'com.example.social/.Main#-1')")
        # Nova hidden apps: appgroups rows with groupId = -1.
        db.execute("INSERT INTO appgroups (groupId, component) VALUES (-1, 'com.example.hidden/.Main#-1')")
        db.commit()
        db.close()
        with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
            z.write(db_path, "nova.db")
            z.writestr("nova.xml", xml)
            z.writestr("supportDetails.txt", "Nova test fixture\n")


def row(rid, title, intent, container, screen, x, y, sx, sy, item_type, provider=None, up=None, down=None):
    return (rid, title, intent, container, screen, x, y, sx, sy, item_type, -1, None, provider, -1, 0, 0, up, down)


APP_DRAWER = "App drawer$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP_DRAWER;end"
APP_SEARCH = "Nova Search$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP_SEARCH;end"
NOVA_SETTINGS = "Nova Settings$#Intent;action=android.intent.action.MAIN;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end"
UNKNOWN_ACTION = "Take a screenshot$#Intent;end"


def main() -> None:
    rows = [
        # Dock: Nova stores the hotseat slot in cellX.
        row(1, "Phone", LAUNCHER_INTENT.format("com.android.dialer/.DialtactsActivity"), -101, 0, 1.0, 0.0, 1.0, 1.0, 0),
        row(2, "Chrome", LAUNCHER_INTENT.format("com.android.chrome/com.google.android.apps.chrome.Main"), -101, 0, 3.0, 0.0, 1.0, 1.0, 0),
        # Desktop apps with Nova per-icon swipe actions, a widget, a folder with two children.
        row(10, "Maps", LAUNCHER_INTENT.format("com.google.android.apps.maps/.MapsActivity"), -100, 0, 0.0, 0.0, 1.0, 1.0, 0, up=APP_DRAWER),
        row(11, "Clock", LAUNCHER_INTENT.format("com.android.deskclock/.DeskClock"), -100, 0, 1.0, 0.0, 1.0, 1.0, 0, up=UNKNOWN_ACTION, down=NOVA_SETTINGS),
        row(12, None, None, -100, 0, 0.0, 2.0, 4.0, 2.0, 4, provider="com.example.widget/.Provider"),
        row(13, "Tools", None, -100, 1, 0.0, 0.0, 1.0, 1.0, 2),
        row(14, "Calendar", LAUNCHER_INTENT.format("com.google.android.calendar/.AllInOneActivity"), 13, 1, 0.0, 0.0, 1.0, 1.0, 0),
        row(15, "Settings", LAUNCHER_INTENT.format("com.android.settings/.Settings"), 13, 1, 1.0, 0.0, 1.0, 1.0, 0),
        # Nova Settings shortcut: now mapped to Slingshot settings.
        row(16, "Nova Settings", "#Intent;action=android.intent.action.MAIN;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end", -100, 1, 2.0, 0.0, 1.0, 1.0, 1),
        # Nova Actions shortcut: now mapped to an Slingshot action.
        row(41, "Nova Search", "#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP_SEARCH;end", -100, 1, 4.0, 1.0, 1.0, 1.0, 1),
        # Deep shortcut on the desktop.
        row(17, "Call Mum", "#Intent;action=android.intent.action.MAIN;component=com.android.dialer/.DialtactsActivity;S.shortcut_id=call_mum;end", -100, 1, 3.0, 0.0, 1.0, 1.0, 6),
        # Smart folder header on desktop and one child in container -208.
        row(20, "Smart", "#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/FOLDER%3A-208;end", -100, 0, 4.0, 3.0, 1.0, 1.0, 2),
        row(21, "YouTube", LAUNCHER_INTENT.format("com.google.android.youtube/.HomeActivity"), -208, 0, 0.0, 0.0, 1.0, 1.0, 0),
        # Nova-only item type that is not a launcher item.
        row(30, None, None, -100, 0, 0.0, 4.0, 1.0, 1.0, 1001),
        # Drawer group child (container = -200 - groupId, no smart folder header) -> not a home item.
        row(40, "Game", LAUNCHER_INTENT.format("com.example.game/.Main"), -201, 0, 0.0, 0.0, 1.0, 1.0, 0),
        # Empty sentinel row used by Nova.
        (99, None, None, None, 0, 0.0, 0.0, 1.0, 1.0, -1, -1, None, None, -1, 0, 0, None, None),
    ]
    build_fixture(HERE / "sample.novabackup", rows, NOVA_XML)

    minimal_xml = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <int name="desktop_grid_cols" value="4" />
    <int name="desktop_grid_rows" value="5" />
    <string name="wallpaper_scrolling">ON</string>
</map>
"""
    minimal_rows = [
        row(1, "Camera", LAUNCHER_INTENT.format("com.android.camera/.Camera"), -100, 0, 0.0, 0.0, 1.0, 1.0, 0),
    ]
    build_fixture(HERE / "minimal.novabackup", minimal_rows, minimal_xml)
    print("fixtures written")


if __name__ == "__main__":
    main()
