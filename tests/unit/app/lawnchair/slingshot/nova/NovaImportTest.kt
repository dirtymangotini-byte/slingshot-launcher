/*
 * Copyright 2026 Slingshot contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package app.lawnchair.slingshot.nova

import java.io.File
import java.sql.DriverManager
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaImportTest {

    private fun fixture(name: String) = File("tests/fixtures/$name")

    private fun readFixture(name: String): Pair<NovaPrefs, List<NovaFavoriteRow>> {
        val zip = ZipFile(fixture(name))
        val dir = createTempDir("novafixture")
        zip.use { z ->
            for (entry in z.entries()) {
                if (entry.isDirectory) continue
                val out = File(dir, entry.name)
                z.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
            }
        }
        val prefs = File(dir, "nova.xml").inputStream().use { NovaPrefsParser.parse(it) }
        val rows = ArrayList<NovaFavoriteRow>()
        DriverManager.getConnection("jdbc:sqlite:${File(dir, "nova.db").absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT * FROM favorites").use { rs ->
                    while (rs.next()) {
                        val container = rs.getObject("container") as? Number
                        val itemType = rs.getObject("itemType") as? Number
                        if (container == null || itemType == null) continue
                        rows += NovaFavoriteRow(
                            id = rs.getInt("_id"),
                            title = rs.getString("title"),
                            intent = rs.getString("intent"),
                            container = container.toInt(),
                            screen = rs.getInt("screen"),
                            cellX = rs.getDouble("cellX"),
                            cellY = rs.getDouble("cellY"),
                            spanX = rs.getDouble("spanX"),
                            spanY = rs.getDouble("spanY"),
                            itemType = itemType.toInt(),
                            appWidgetProvider = rs.getString("appWidgetProvider"),
                            icon = rs.getBytes("icon"),
                            flingUpIntent = rs.getString("flingUpIntent"),
                            flingDownIntent = rs.getString("flingDownIntent"),
                        )
                    }
                }
            }
        }
        return prefs to rows
    }

    @Test
    fun `fixture is a zip with nova db and nova xml`() {
        ZipFile(fixture("sample.novabackup")).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue("nova.db" in names)
            assertTrue("nova.xml" in names)
        }
    }

    @Test
    fun `parses nova xml values`() {
        val (prefs, _) = readFixture("sample.novabackup")
        assertEquals("6x5 subgrid", prefs.string("desktop_grid"))
        assertEquals(5, prefs.int("dock_grid_cols"))
        assertEquals(true, prefs.boolean("drawer_fastscroll"))
        assertNull(prefs.int("missing_key"))
    }

    @Test
    fun `parses grid rows first`() {
        assertEquals(6 to 5, NovaSettingsMapper.parseGrid("6x5 subgrid"))
        assertEquals(7 to 5, NovaSettingsMapper.parseGrid("7x5"))
        assertNull(NovaSettingsMapper.parseGrid("garbage"))
    }

    @Test
    fun `parses icon pack`() {
        assertEquals("com.whicons.pack", NovaSettingsMapper.parseIconPack("com.teslacoilsw.launcher:Whicons:com.whicons.pack"))
        assertEquals("com.example.pack", NovaSettingsMapper.parseIconPack("com.example.pack"))
        assertNull(NovaSettingsMapper.parseIconPack(""))
        assertNull(NovaSettingsMapper.parseIconPack("com.teslacoilsw.launcher:Whicons"))
    }

    @Test
    fun `maps supported settings and lists the rest honestly`() {
        val (prefs, _) = readFixture("sample.novabackup")
        val plan = NovaSettingsMapper.build(prefs)
        val ints = plan.intPrefs.toMap()
        assertEquals(5, ints[NovaSettingsMapper.KEY_WORKSPACE_COLUMNS])
        assertEquals(6, ints[NovaSettingsMapper.KEY_WORKSPACE_ROWS])
        assertEquals(5, ints[NovaSettingsMapper.KEY_HOTSEAT_COLUMNS])
        assertEquals(1, ints[NovaSettingsMapper.KEY_DOCK_PAGES])

        assertEquals("com.whicons.pack", plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_ICON_PACK])
        val bools = plan.boolPrefs.toMap()
        assertEquals(false, bools[NovaSettingsMapper.KEY_WALLPAPER_SCROLLING])
        assertEquals(true, bools[NovaSettingsMapper.KEY_DRAWER_LIST])
        assertEquals(true, plan.dataStoreBools.toMap()[NovaSettingsMapper.KEY_SHOW_SCROLLBAR])

        val gestures = plan.gesturePrefs.toMap()
        assertEquals("\"openAppDrawer\"", gestures[NovaSettingsMapper.GESTURE_SWIPE_UP])
        assertEquals("\"openNotificationdata\"", gestures[NovaSettingsMapper.GESTURE_SWIPE_DOWN])
        assertEquals("\"recents\"", gestures[NovaSettingsMapper.GESTURE_DOUBLE_TAP])
        // Nova Settings opens Slingshot settings. Nova Search (TEXT_SEARCH) opens Slingshot search.
        assertEquals("\"openSlingshotSettings\"", gestures[NovaSettingsMapper.GESTURE_TWO_FINGER_UP])
        assertEquals("\"openSearch\"", gestures[NovaSettingsMapper.GESTURE_TWO_FINGER_DOWN])

        // Folder style is decoded from folder_window_config and folder_icon_config.
        assertEquals("WINDOW", plan.folderStyle)
        assertEquals("window", plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_FOLDER_WINDOW_STYLE])
        assertEquals(3, plan.folderRows)
        assertEquals(4, plan.folderCols)
        // Nova -1 means "theme default", not a custom white folder colour.
        assertEquals(null, plan.folderBackgroundColor)
        assertEquals(172 / 255f, plan.folderBackgroundOpacity!!, 0.0001f)
        assertEquals("GRID_9", plan.folderPreviewStyle)

        assertTrue(plan.mapped.any { it.contains("Home grid 5x6") })
        assertTrue(plan.mapped.any { it.contains("Folder style Window (3 rows, 4 columns") })
        assertFalse(plan.notDecoded.any { it.contains("Folder style") })
        assertFalse(plan.notDecoded.any { it.contains("App drawer tabs") })
        assertFalse(plan.notDecoded.any { it.contains("App drawer grid columns") })
        assertTrue(plan.mapped.any { it.contains("App drawer grid 7 columns") })
        // Pinch gestures, night mode and screen orientation are mapped.
        assertEquals("\"showOverview\"", gestures[NovaSettingsMapper.GESTURE_PINCH_IN])
        assertEquals("dark", plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_LAUNCHER_THEME])
        assertEquals(false, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_ALLOW_ROTATION])
        assertTrue(plan.mapped.any { it.contains("Pinch in gesture") })
        assertTrue(plan.mapped.any { it.contains("Theme dark") })
        assertTrue(plan.mapped.any { it.contains("Screen rotation off (portrait)") })
        assertFalse(plan.notDecoded.any { it.contains("Pinch") })
        assertFalse(plan.notDecoded.any { it.contains("Dark theme mode") })
        assertFalse(plan.notDecoded.any { it.contains("Screen orientation") })

        // Icon and label sizes come from Nova cellspecs (1.25 scale = 100 %, 13 sp = 100 %).
        val floats = plan.dataStoreFloats.toMap()
        assertEquals(1.2f, floats.getValue("home_icon_size_factor"), 0.0001f)
        assertEquals(1.08f, floats.getValue("home_icon_label_size_factor"), 0.0001f)
        assertEquals(0.8f, floats.getValue("drawer_icon_size_factor"), 0.0001f)
        assertEquals(0.92f, floats.getValue("drawer_icon_label_size_factor"), 0.0001f)
        assertEquals(1.0f, floats.getValue("home_icon_label_folder_size_factor"), 0.0001f)
        assertEquals(1.5f, floats.getValue("workspace_padding_horizontal"), 0.0001f)
        val dsBools = plan.dataStoreBools.toMap()
        assertEquals(true, dsBools["show_icon_labels_on_home_screen"])
        assertEquals(false, dsBools["show_icon_labels_in_drawer"])
        assertEquals(true, dsBools["hide_app_drawer_search_bar"])
        assertEquals(7, plan.dataStoreInts.toMap()["drawer_columns"])
        assertEquals("custom|#ff112233", plan.dataStoreStrings.toMap()["app_drawer_bg_color"])

        // Scroll effects.
        assertEquals("cube", plan.homeEffect)
        assertEquals("zoom", plan.drawerEffect)
        assertTrue(plan.mapped.any { it.contains("Home page effect Cube") })
        assertTrue(plan.mapped.any { it.contains("App drawer scroll effect Zoom") })

        // Page indicator style is mapped from desktop_scroll_indicator.
        assertEquals("dots", plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_PAGE_INDICATOR_STYLE])
        assertTrue(plan.mapped.any { it.contains("Page indicator style dots") })
        assertFalse(plan.notDecoded.any { it.contains("Page indicator style") })

        // Settings with no Slingshot match stay open and say why.
        assertTrue(plan.notDecoded.any { it.contains("Other Nova settings") })
        assertFalse(plan.notDecoded.any { it.contains("Home grid") })
    }

    @Test
    fun `decodes folder style color and grid values`() {
        val window = NovaSettingsMapper.parseFolderWindowConfig("WINDOW:255:-1:24:true:true:3:4:HORIZONTAL:true:false:true")
        assertEquals("WINDOW", window!!.style)
        assertEquals(1f, window.backgroundOpacity!!, 0.0001f)
        // Nova -1 is the theme default, not a custom white colour.
        assertNull(window.backgroundColor)
        assertEquals(3 to 4, window.rows to window.cols)

        val immersive = NovaSettingsMapper.parseFolderWindowConfig("IMMERSIVE:128:#ffffffff:18:true:true:5:5:VERTICAL")
        assertEquals("IMMERSIVE", immersive!!.style)
        assertEquals(5 to 5, immersive.rows to immersive.cols)
        assertEquals(0xFFFFFFFF.toInt(), immersive.backgroundColor)
        assertNull(NovaSettingsMapper.parseFolderWindowConfig("garbage"))
        assertNull(NovaSettingsMapper.parseFolderWindowConfig(null))

        assertEquals(0xFFFFFFFF.toInt(), NovaSettingsMapper.parseNovaColor("-1"))
        assertEquals(0xFFFF0000.toInt(), NovaSettingsMapper.parseNovaColor("#ffff0000"))
        assertEquals(-16777216, NovaSettingsMapper.parseNovaColor("#000000"))
        // A five digit hex token from Nova is not a valid colour and is left alone.
        assertNull(NovaSettingsMapper.parseNovaColor("#40302"))
    }

    @Test
    fun `maps nova actions tokens to slingshot handlers`() {
        assertEquals("\"openAppDrawer\"", NovaSettingsMapper.resolveNovaAction("APP_DRAWER"))
        assertEquals("\"openAppSearch\"", NovaSettingsMapper.resolveNovaAction("APP_SEARCH"))
        assertEquals("\"openSearch\"", NovaSettingsMapper.resolveNovaAction("TEXT_SEARCH"))
        assertEquals("\"openSearch\"", NovaSettingsMapper.resolveNovaAction("SEARCH"))
        assertEquals("\"showOverview\"", NovaSettingsMapper.resolveNovaAction("SHOW_PREVIEWS"))
        assertEquals("\"recents\"", NovaSettingsMapper.resolveNovaAction("SHOW_RECENT_APPS"))
        assertEquals("\"openNotificationdata\"", NovaSettingsMapper.resolveNovaAction("EXPAND_STATUS_BAR"))
        assertEquals("\"openQuickSettings\"", NovaSettingsMapper.resolveNovaAction("QUICK_SETTINGS"))
        assertEquals("\"sleep\"", NovaSettingsMapper.resolveNovaAction("SCREEN_LOCK"))
        assertEquals("\"sleep\"", NovaSettingsMapper.resolveNovaAction("SCREEN_OFF"))
        assertEquals("\"openSearch\"", NovaSettingsMapper.resolveNovaAction("GLOBAL_SEARCH"))
        assertEquals("\"openAssistant\"", NovaSettingsMapper.resolveNovaAction("ASSIST"))
        assertNull(NovaSettingsMapper.resolveNovaAction("SOMETHING_NEW"))
    }

    @Test
    fun `normalizes nova components and maps drawer tabs`() {
        assertEquals("com.example.game/com.example.game.Main", NovaLayoutMapper.normalizeComponent("com.example.game/.Main"))
        assertEquals("com.android.chrome/com.google.android.apps.chrome.Main", NovaLayoutMapper.normalizeComponent("com.android.chrome/com.google.android.apps.chrome.Main#-1"))
        assertNull(NovaLayoutMapper.normalizeComponent("com.teslacoilsw.launcher/.NovaShortcutHandler"))
        assertNull(NovaLayoutMapper.normalizeComponent("not a component"))

        val tabs = NovaLayoutMapper.mapDrawerTabs(
            listOf(
                NovaDrawerGroupRow(1, "Games", "TAB_APP_GROUP", false),
                NovaDrawerGroupRow(2, "Social", "FOLDER_APP_GROUP", false),
                NovaDrawerGroupRow(3, "Empty", "TAB_APP_GROUP", false),
                NovaDrawerGroupRow(4, "Category", "CATEGORY", false),
                NovaDrawerGroupRow(5, "Smart", "TAB_APP_GROUP", false, flags = NOVA_AUTO_FOLDER_FLAG),
            ),
            mapOf(
                1 to listOf("com.example.game/.Main#-1", "com.example.game/.Main#-1"),
                2 to listOf("com.example.social/com.example.social.Home", "bad"),
                4 to listOf("com.example.cat/.Main"),
                5 to listOf("com.example.smart/.Main"),
            ),
        )
        assertEquals(2, tabs.size)
        assertEquals("Games", tabs[0].title)
        assertEquals(listOf("com.example.game/com.example.game.Main"), tabs[0].components)
        assertEquals("Social", tabs[1].title)
        assertEquals(listOf("com.example.social/com.example.social.Home"), tabs[1].components)
    }

    @Test
    fun `maps minimal backup grid from fallback keys`() {
        val (prefs, _) = readFixture("minimal.novabackup")
        val plan = NovaSettingsMapper.build(prefs)
        val ints = plan.intPrefs.toMap()
        assertEquals(4, ints[NovaSettingsMapper.KEY_WORKSPACE_COLUMNS])
        assertEquals(5, ints[NovaSettingsMapper.KEY_WORKSPACE_ROWS])
        assertEquals(true, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_WALLPAPER_SCROLLING])
        assertTrue(plan.notDecoded.any { it.contains("Icon pack") })
    }

    @Test
    fun `maps layout rows for home dock folders widgets and deep shortcuts`() {
        val (_, rows) = readFixture("sample.novabackup")
        val layout = NovaLayoutMapper.map(rows)
        val byId = layout.rows.associateBy { it.id }

        // Dock: slot comes from cellX and is stored in screen.
        val phone = byId.getValue(1)
        assertEquals(-101, phone.container)
        assertEquals(1, phone.screen)
        assertEquals(1, phone.cellX)
        assertEquals(0, phone.cellY)
        assertEquals(1, phone.rank) // rank = screen for hotseat
        val chrome = byId.getValue(2)
        assertEquals(3, chrome.screen)

        // Home screen icons keep screen and cells.
        val maps = byId.getValue(10)
        assertEquals(-100, maps.container)
        assertEquals(0, maps.screen)
        assertEquals(0, maps.cellX)
        assertEquals(0, maps.cellY)

        // Widgets keep provider and span but are never pre-bound.
        val widget = byId.getValue(12)
        assertEquals(4, widget.itemType)
        assertEquals("com.example.widget/.Provider", widget.appWidgetProvider)
        assertEquals(4, widget.spanX)
        assertEquals(2, widget.spanY)

        // Folder and children point at the folder row id.
        val folder = byId.getValue(13)
        assertEquals(2, folder.itemType)
        assertEquals(13, byId.getValue(14).container)
        assertEquals(13, byId.getValue(15).container)

        // Nova Settings shortcut is now mapped to Slingshot settings (with a package placeholder).
        val novaSettings = byId.getValue(16)
        assertTrue(novaSettings.intent!!.contains("lawnchair://settings/slingshot"))
        assertTrue(novaSettings.intent!!.contains("app.lawnchair.ui.preferences.PreferenceActivity"))
        assertTrue(novaSettings.intent!!.contains(NovaLayoutMapper.SLINGSHOT_PACKAGE_TOKEN))
        // Nova Actions shortcut is now mapped to an Slingshot action.
        val novaSearch = byId.getValue(41)
        assertTrue(novaSearch.intent!!.contains("app.lawnchair.START_ACTION"))
        assertTrue(novaSearch.intent!!.contains("app.lawnchair.gestures.ui.RunHandlerActivity"))
        assertTrue(novaSearch.intent!!.contains("EXTRA_HANDLER="))
        assertEquals(0, layout.skippedNovaOwn)
        assertEquals(2, layout.mappedNovaShortcuts)

        // The package placeholder is replaced with the real package.
        assertEquals(
            "x",
            NovaLayoutMapper.applyPackage("x", "com.mangotini.slingshot.debug"),
        )
        assertTrue(NovaLayoutMapper.applyPackage(novaSettings.intent, "com.mangotini.slingshot.debug")!!.contains("com.mangotini.slingshot.debug/app.lawnchair.ui.preferences.PreferenceActivity"))

        // Per-icon swipe actions: Maps swipe up opens the app drawer, Clock swipe down opens settings.
        val swipes = layout.swipeActions.associateBy { it.component }
        assertEquals("\"openAppDrawer\"", swipes.getValue("com.google.android.apps.maps/com.google.android.apps.maps.MapsActivity").upHandler)
        assertNull(swipes.getValue("com.google.android.apps.maps/com.google.android.apps.maps.MapsActivity").downHandler)
        assertEquals("\"openSlingshotSettings\"", swipes.getValue("com.android.deskclock/com.android.deskclock.DeskClock").downHandler)
        assertNull(swipes.getValue("com.android.deskclock/com.android.deskclock.DeskClock").upHandler)
        assertEquals(2, layout.swipeActions.size)

        // Deep shortcut extract package and shortcut id.
        val deep = byId.getValue(17)
        assertEquals(6, deep.itemType)
        assertEquals("com.android.dialer", deep.deepShortcutPackage)
        assertEquals("call_mum", deep.deepShortcutId)
        assertEquals(1, layout.deepShortcutCount)

        // Smart folder child is moved to the smart folder header row.
        val smartHeader = byId.getValue(20)
        assertEquals(2, smartHeader.itemType)
        assertEquals(20, byId.getValue(21).container)

        // Unknown Nova item type 1001 and drawer group children are not home items.
        assertFalse(byId.containsKey(30))
        assertEquals(1, layout.skippedUnknown)
        assertFalse(byId.containsKey(40))
        assertEquals(1, layout.skippedDrawerGroup)

        // Counts: 7 apps + 2 mapped Nova shortcuts (counted as shortcuts), 1 deep shortcut.
        assertEquals(9, layout.appCount)
        assertEquals(1, layout.widgetCount)
        assertEquals(2, layout.folderCount)
        assertEquals(3, layout.shortcutCount)
    }

    @Test
    fun `cleans nova-only intent extras`() {
        val raw = "#Intent;action=android.intent.action.MAIN;launchFlags=0x10200000;extendedLaunchFlags=0x4000000;component=com.a/.B;end"
        val cleaned = NovaLayoutMapper.cleanIntent(raw)!!
        assertFalse(cleaned.contains("extendedLaunchFlags"))
        assertTrue(cleaned.contains("component=com.a/.B"))
        assertNotNull(NovaLayoutMapper.extractSmartFolderContainerId("...component=com.teslacoilsw.launcher/FOLDER%3A-208;end")?.let { it.toInt() })
    }

    @Test
    fun `maps dock margins page indicator drawer rows and folder order`() {
        val prefs = NovaPrefs(
            mapOf(
                "dock_width_margin" to NovaPref("string", "LARGE"),
                "desktop_scroll_indicator" to NovaPref("string", "LINE"),
                "drawer_grid" to NovaPref("string", "6x5"),
                "drawer_folders_before_apps" to NovaPref("boolean", "false"),
            ),
        )
        val plan = NovaSettingsMapper.build(prefs)
        assertEquals(3, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_DOCK_SIDE_MARGIN])
        assertEquals("line", plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_PAGE_INDICATOR_STYLE])
        assertEquals(6, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_DRAWER_GRID_ROWS])
        assertEquals(false, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_DRAWER_FOLDERS_BEFORE_APPS])
        assertTrue(plan.mapped.any { it.contains("Dock side margins LARGE") })
        assertTrue(plan.mapped.any { it.contains("Page indicator style line") })
        assertTrue(plan.mapped.any { it.contains("App drawer grid 6 rows") })
        assertTrue(plan.mapped.any { it.contains("Drawer folders after apps") })
        assertFalse(plan.notDecoded.any { it.contains("Dock side margins") })
        assertFalse(plan.notDecoded.any { it.contains("Page indicator style") })
        assertFalse(plan.notDecoded.any { it.contains("Drawer folder order") })

        assertEquals(0, NovaSettingsMapper.resolveDockSideMargin("NONE"))
        assertEquals(4, NovaSettingsMapper.resolveDockSideMargin("XLARGE"))
        assertEquals("dots", NovaSettingsMapper.resolvePageIndicatorStyle("DOT"))
        assertEquals("line", NovaSettingsMapper.resolvePageIndicatorStyle("line"))
        assertNull(NovaSettingsMapper.resolveDockSideMargin("HUGE"))
        assertNull(NovaSettingsMapper.resolvePageIndicatorStyle("TEXT"))
    }

    @Test
    fun `unknown dock margins and page indicator styles stay listed`() {
        val prefs = NovaPrefs(
            mapOf(
                "dock_width_margin" to NovaPref("string", "HUGE"),
                "desktop_scroll_indicator" to NovaPref("string", "TEXT"),
            ),
        )
        val plan = NovaSettingsMapper.build(prefs)
        assertTrue(plan.notDecoded.any { it.contains("Dock side margins") })
        assertTrue(plan.notDecoded.any { it.contains("Page indicator style") })
    }

    @Test
    fun `maps night mode and screen orientation tokens`() {
        assertEquals("system", NovaSettingsMapper.resolveNightMode("AUTO"))
        assertEquals("dark", NovaSettingsMapper.resolveNightMode("ALWAYS"))
        assertEquals("light", NovaSettingsMapper.resolveNightMode("NEVER"))
        assertNull(NovaSettingsMapper.resolveNightMode("SOMETHING"))
        assertEquals(true, NovaSettingsMapper.resolveAllowRotation("AUTO"))
        assertEquals(false, NovaSettingsMapper.resolveAllowRotation("PORTRAIT"))
        // Landscape lock is not offered by the launcher, so the value stays open.
        assertNull(NovaSettingsMapper.resolveAllowRotation("LANDSCAPE"))
    }

    @Test
    fun `unknown night mode and landscape stay listed as not decoded`() {
        val prefs = NovaPrefs(
            mapOf(
                "night_mode" to NovaPref("string", "SOMETHING"),
                "screen_orientation" to NovaPref("string", "LANDSCAPE"),
            ),
        )
        val plan = NovaSettingsMapper.build(prefs)
        assertTrue(plan.notDecoded.any { it.contains("Dark theme mode") })
        assertTrue(plan.notDecoded.any { it.contains("Screen orientation") })
        assertNull(plan.stringPrefs.toMap()[NovaSettingsMapper.KEY_LAUNCHER_THEME])
        assertNull(plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_ALLOW_ROTATION])
    }

    @Test
    fun `unknown gesture returns null`() {
        assertNull(NovaSettingsMapper.resolveGesture("Take a screenshot$#Intent;end"))
        assertEquals("\"openSlingshotSettings\"", NovaSettingsMapper.resolveGesture("Nova Settings$#Intent;action=android.intent.action.MAIN;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end"))
        assertEquals("\"openAppSearch\"", NovaSettingsMapper.resolveGesture("Nova Search$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP_SEARCH;end"))
        assertEquals("\"showOverview\"", NovaSettingsMapper.resolveGesture("Desktop previews$#Intent;action=com.teslacoilsw.launcher.ACTION;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=SHOW_PREVIEWS;end"))
        assertEquals("", NovaSettingsMapper.resolveGesture("No action$#Intent;end"))
        assertEquals("\"openAssistant\"", NovaSettingsMapper.resolveGesture("Google$#Intent;end"))
    }

    private fun createTempDir(prefix: String): File = kotlin.io.path.createTempDirectory(prefix).toFile()
}
