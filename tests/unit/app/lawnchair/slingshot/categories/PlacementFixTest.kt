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
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue 99 and issue 98: placement sheet selection and one pencil in the app popup. */
class PlacementFixTest {

    @Test
    fun `placement sheet picks targets and radio state from the resolved placement`() {
        val ui = File("lawnchair/src/app/lawnchair/slingshot/ui/OrganiseDrawerSettings.kt").readText()
        val placement = ui.substringAfter("fun SlingshotAppPlacementPreference(")
            .substringBefore("private fun AppOrderRow")
        assertTrue("Placement list must skip tabs that cannot hold an app", placement.contains("DrawerGroups.placementTabs"))
        assertTrue("Placement folders must belong to the selected tab", placement.contains("DrawerGroups.placementFolders"))
        assertTrue("Placement must read category overrides", placement.contains("GroupStore.overrides(context)"))
        assertTrue("Placement must resolve the selected tab and folder", placement.contains("DrawerGroups.selectedPlacement"))
        assertTrue("Placement must use the resolved tab for its radio state", placement.contains("selectedTabId = selection.tabId"))
        assertTrue("Placement must use the resolved folder for its radio state", placement.contains("selectedFolderId = selection.folderId"))
        assertTrue("Tapping a tab must save the placement", placement.contains("GroupStore.placeApp(context, appKey, tab.id, null)"))
        assertTrue("Tapping a folder must save the folder placement", placement.contains("GroupStore.placeApp(context, appKey, selectedTabId, folder.id)"))
        assertFalse("Placement must not list every drawer tab unfiltered", placement.contains("groups.filter { it.style == AppGroupStyle.TAB }"))
    }

    @Test
    fun `placement radio state works for default category and custom targets`() {
        val defaults = DrawerGroups.defaultGroups()
        var groups = DrawerGroups.addTab(defaults, "Projects")
        val customTab = groups.last()
        groups = DrawerGroups.addFolder(groups, customTab.id, "ProjectBox")
        val folder = groups.last()
        val key = "app:temu"

        // No placement and no category override: the Default tab is selected.
        assertEquals(
            AppPlacement(DrawerGroups.ALL, null),
            DrawerGroups.selectedPlacement(groups, key),
        )
        // A category override selects that category tab.
        assertEquals(
            AppPlacement(AppCategories.SHOPPING, null),
            DrawerGroups.selectedPlacement(groups, key, AppCategories.SHOPPING),
        )
        // A custom tab or folder placement wins over the category override.
        groups = DrawerGroups.placeApp(groups, key, customTab.id, null)
        assertEquals(
            AppPlacement(customTab.id, null),
            DrawerGroups.selectedPlacement(groups, key, AppCategories.SHOPPING),
        )
        groups = DrawerGroups.placeApp(groups, key, customTab.id, folder.id)
        assertEquals(
            AppPlacement(customTab.id, folder.id),
            DrawerGroups.selectedPlacement(groups, key, AppCategories.SHOPPING),
        )
        // The placement tab list leaves out the Work profile tab, which cannot take apps.
        val tabs = DrawerGroups.placementTabs(groups)
        assertTrue(tabs.any { it.id == customTab.id })
        assertTrue(tabs.any { it.id == DrawerGroups.ALL })
        assertTrue(tabs.any { it.id == AppCategories.SHOPPING })
        assertFalse(tabs.any { it.id == DrawerGroups.WORK })
        // Only custom folders in the selected tab are folder choices.
        assertEquals(listOf(folder.id), DrawerGroups.placementFolders(groups, customTab.id).map { it.id })
        assertTrue(DrawerGroups.placementFolders(groups, AppCategories.SHOPPING).isEmpty())
    }

    @Test
    fun `app popup keeps one pencil and gives Placement its own icon`() {
        val shortcuts = File("lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt").readText()
        val customize = shortcuts.substringAfter("class Customize(").substringBefore("class PauseApps(")
        val placement = shortcuts.substringAfter("class Placement(").substringBefore("class AddToIconGroup(")
        assertTrue("Edit keeps the pencil icon", customize.contains("R.drawable.ic_edit"))
        assertFalse("Placement must not reuse the edit pencil", placement.contains("R.drawable.ic_edit"))
        assertTrue("Placement has its own icon", placement.contains("R.drawable.ic_placement"))
        assertTrue(
            "The placement icon drawable must exist",
            File("lawnchair/res/drawable/ic_placement.xml").exists(),
        )
    }
}
