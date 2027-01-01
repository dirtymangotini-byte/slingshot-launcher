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
package app.lawnchair.slingshot.categories

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerTabsTest {

    @Test
    fun `add rename reorder and delete tabs`() {
        var tabs = DrawerTabs.add(emptyList(), "  Work   apps ")
        assertEquals(1, tabs.size)
        assertEquals("Work apps", tabs[0].name)
        assertTrue(tabs[0].id.startsWith("tab:"))
        val id = tabs[0].id
        assertTrue(DrawerTabs.add(tabs, "work apps").size == 1)
        assertTrue(DrawerTabs.add(tabs, "   ").size == 1)
        assertEquals(tabs, DrawerTabs.add(tabs, "work apps"))

        tabs = DrawerTabs.add(tabs, "Games")
        tabs = DrawerTabs.add(tabs, "Tools")
        assertEquals(listOf("Work apps", "Games", "Tools"), tabs.map { it.name })

        tabs = DrawerTabs.move(tabs, tabs[2].id, -1)
        assertEquals(listOf("Work apps", "Tools", "Games"), tabs.map { it.name })
        tabs = DrawerTabs.move(tabs, id, 5)
        assertEquals(listOf("Tools", "Games", "Work apps"), tabs.map { it.name })

        tabs = DrawerTabs.rename(tabs, id, "Monday")
        assertEquals("Monday", tabs.first { it.id == id }.name)
        assertEquals(tabs, DrawerTabs.rename(tabs, id, "Games"))
        assertEquals(tabs, DrawerTabs.rename(tabs, id, "  "))

        tabs = DrawerTabs.remove(tabs, tabs[0].id)
        assertEquals(listOf("Games", "Monday"), tabs.map { it.name })
    }

    @Test
    fun `assign apps to tabs and pick a safe default tab`() {
        var tabs = DrawerTabs.add(DrawerTabs.add(emptyList(), "Chat"), "Games")
        val chat = tabs[0].id
        val games = tabs[1].id
        tabs = DrawerTabs.setApp(tabs, chat, "com.example.chat/.Main#0", true)
        tabs = DrawerTabs.setApp(tabs, games, "com.example.chat/.Main#0", true)
        assertTrue("com.example.chat/.Main#0" in tabs[0].appKeys)
        assertTrue("com.example.chat/.Main#0" in tabs[1].appKeys)
        tabs = DrawerTabs.setApp(tabs, chat, "com.example.chat/.Main#0", false)
        assertFalse("com.example.chat/.Main#0" in tabs[0].appKeys)
        assertTrue("com.example.chat/.Main#0" in tabs[1].appKeys)

        assertEquals(chat, DrawerTabs.safeDefault(chat, tabs))
        assertEquals(DrawerTabs.ALL, DrawerTabs.safeDefault("tab:missing", tabs))
        tabs = DrawerTabs.remove(tabs, chat)
        assertEquals(DrawerTabs.ALL, DrawerTabs.safeDefault(chat, tabs))
    }

    @Test
    fun `tab names and default survive encode and decode`() {
        var tabs = DrawerTabs.add(emptyList(), "Chat & calls")
        tabs = DrawerTabs.setApp(tabs, tabs[0].id, "com.example.chat/.Main#0", true)
        val encoded = DrawerTabs.encode(tabs, tabs[0].id)
        val (decoded, defaultId) = DrawerTabs.decode(encoded)
        assertEquals(tabs, decoded)
        assertEquals(tabs[0].id, defaultId)
        assertTrue(DrawerTabs.decode(null).first.isEmpty())
        assertEquals(DrawerTabs.ALL, DrawerTabs.decode("broken").second)
        assertNull(DrawerTabs.add(emptyList(), " ").firstOrNull())
    }

    @Test
    fun `each group chooses folder or tab and whether apps stay in the main list`() {
        var tabs = DrawerTabs.add(emptyList(), "Chat")
        val id = tabs[0].id
        assertEquals(AppGroupStyle.TAB, tabs[0].style)
        assertTrue(tabs[0].showInMainList)
        tabs = DrawerTabs.setApp(tabs, id, "com.example.chat/.Main#0", true)
        tabs = DrawerTabs.setShowInMainList(tabs, id, false)
        assertFalse(tabs[0].showInMainList)
        assertTrue("com.example.chat/.Main#0" in DrawerTabs.hiddenFromMainList(tabs))
        tabs = DrawerTabs.setStyle(tabs, id, AppGroupStyle.FOLDER)
        assertEquals(AppGroupStyle.FOLDER, tabs[0].style)
        assertEquals(setOf(DrawerTabs.ALL), DrawerTabs.ids(tabs))
        assertEquals(DrawerTabs.ALL, DrawerTabs.safeDefault(id, tabs))
        // Style, main-list choice and apps survive encode and decode.
        val (decoded, defaultId) = DrawerTabs.decode(DrawerTabs.encode(tabs, id))
        assertEquals(tabs, decoded)
        assertEquals(DrawerTabs.ALL, defaultId)
        // Old rows without style columns load as a tab that keeps apps in the main list.
        val old = DrawerTabs.encode(listOf(DrawerTab(id, "Old", setOf("k"))), DrawerTabs.ALL)
            .lineSequence().filterNot { it.startsWith("default") }
            .map { it.split('\t').take(3).joinToString("\t") }
            .joinToString("\n")
        val (oldDecoded, _) = DrawerTabs.decode(old)
        assertEquals(AppGroupStyle.TAB, oldDecoded[0].style)
        assertTrue(oldDecoded[0].showInMainList)
    }

    @Test
    fun `drawer groups are edited in the organiser shown in the drawer and included in backup`() {
        val store = File("lawnchair/src/app/lawnchair/slingshot/categories/DrawerGroups.kt").readText()
        assertTrue(store.contains("\"slingshot_groups\""))
        listOf(
            "addGroup", "addTab", "addFolder", "renameGroup", "deleteGroup", "setGroupStyle",
            "setFolderParent", "setShowInMainList", "setGroupApp", "placeApp",
            "setAlsoShowInDefault", "moveTabTo", "moveTabTop", "moveTabBottom",
            "moveFolderTo", "moveFolderTop", "moveFolderBottom", "moveGroupTop", "moveGroupBottom",
        ).forEach {
            assertTrue("Missing store operation $it", store.contains("fun $it("))
        }
        val ui = File("lawnchair/src/app/lawnchair/slingshot/ui/OrganiseDrawerSettings.kt").readText()
        listOf(
            "GroupStore.addTab", "GroupStore.addFolder", "GroupStore.renameGroup", "GroupStore.deleteGroup",
            "GroupStore.setGroupStyle", "GroupStore.setFolderParent", "GroupStore.setShowInMainList",
            "GroupStore.placeApp", "GroupStore.setAlsoShowInDefault", "GroupStore.moveTabTo",
            "GroupStore.moveTabTop", "GroupStore.moveTabBottom", "GroupStore.moveFolderTo",
            "GroupStore.moveFolderTop", "GroupStore.moveFolderBottom",
            "longPressDraggableHandle", "R.string.slingshot_groups_explanation",
            "R.string.slingshot_groups_keep_main", "R.string.slingshot_groups_shown_as",
            "R.string.slingshot_groups_which_tab", "R.string.slingshot_groups_placement_title",
            "R.string.slingshot_groups_move_top", "R.string.slingshot_groups_move_bottom",
        ).forEach { assertTrue("Missing UI operation $it", ui.contains(it)) }
        assertTrue(ui.contains("AppGroupStyle.FOLDER"))
        assertTrue(ui.contains("AppGroupStyle.TAB"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("name=\"slingshot_organise_drawer\">Organise drawer</string>"))
        assertTrue(strings.contains("name=\"slingshot_groups_explanation\">A group is a set of apps. Show it as a tab, or as a folder.</string>"))
        assertTrue(strings.contains("name=\"slingshot_groups_keep_main\">Keep apps in main list</string>"))
        assertTrue(strings.contains("name=\"slingshot_groups_add_tab\">Add tab</string>"))
        assertTrue(strings.contains("name=\"slingshot_groups_which_tab\">Which tab</string>"))
        assertTrue(strings.contains("name=\"slingshot_groups_also_show_default\">Also show in default tab</string>"))
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        assertTrue(list.contains("GroupStore.groups(context)"))
        assertTrue(list.contains("DrawerGroups.tabGroups"))
        assertTrue(list.contains("resolveGroupFolders"))
        assertTrue(list.contains("DrawerGroups.hiddenFromMainList(groups, alsoShowInDefault)"))
        assertTrue(list.contains("CategoryBarAdapterItem(entries, selectedCategoryId)"))
        assertTrue(list.contains("GroupStore.overrides(context)"))
        val appDrawer = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerPreferences.kt").readText()
        assertTrue(appDrawer.contains("destination = SlingshotOrganiseDrawer"))
        assertFalse(appDrawer.contains("destination = SlingshotCategories"))
        assertFalse(appDrawer.contains("destination = SlingshotDrawerTabs"))
        assertFalse(appDrawer.contains("destination = SlingshotTabOrder"))
        // The App drawer screen is short: layout, Organise drawer and Flower grid.
        assertFalse(appDrawer.contains("R.string.slingshot_grouping"))
        assertFalse(appDrawer.contains("R.string.slingshot_edit_categories"))
        assertFalse(appDrawer.contains("R.string.slingshot_tab_order_title"))
        val nav = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt").readText()
        assertTrue(nav.contains("SlingshotOrganiseDrawerPreference()"))
        val backup = File("lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt").readText()
        assertTrue(backup.contains("slingshot_groups.xml"))
        val preview = File("lawnchair/src/app/lawnchair/backup/BackupPreview.kt").readText()
        assertTrue(preview.contains("slingshot_groups.xml"))
        val journey = File("scripts/ci-feature-journey.py").readText()
        assertTrue(journey.contains("Organise drawer"))
        assertTrue(journey.contains("Move to top"))
        assertTrue(journey.contains("Move to bottom"))
    }
}
