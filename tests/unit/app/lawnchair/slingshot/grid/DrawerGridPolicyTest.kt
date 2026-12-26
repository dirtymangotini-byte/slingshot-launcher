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
package app.lawnchair.slingshot.grid

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerGridPolicyTest {

    @Test
    fun `drawer columns accept every value from three to ten`() {
        (3..10).forEach { requested -> assertEquals(requested, DrawerGridPolicy.columns(requested)) }
        assertEquals(3, DrawerGridPolicy.columns(0))
        assertEquals(10, DrawerGridPolicy.columns(15))
        assertEquals(7, DrawerGridPolicy.columns(7))
    }

    @Test
    fun `drawer rows accept every value from three to eight separately from the home grid`() {
        (3..8).forEach { requested -> assertEquals(requested, DrawerGridPolicy.rows(requested)) }
        assertEquals(3, DrawerGridPolicy.rows(-1))
        assertEquals(8, DrawerGridPolicy.rows(20))
        assertEquals(4, DrawerGridPolicy.rows(4))
    }

    @Test
    fun `row count sets the cell height from the real drawer height`() {
        assertEquals(400, DrawerGridPolicy.cellHeightPx(2000, 5, 150))
        assertEquals(666, DrawerGridPolicy.cellHeightPx(2000, 3, 150))
        assertEquals(250, DrawerGridPolicy.cellHeightPx(2000, 8, 150))
        assertEquals(300, DrawerGridPolicy.cellHeightPx(1800, 8, 300))
        assertTrue(DrawerGridPolicy.cellHeightPx(2000, 8, 150) < DrawerGridPolicy.cellHeightPx(2000, 5, 150))
        assertTrue(DrawerGridPolicy.cellHeightPx(2000, 5, 150) < DrawerGridPolicy.cellHeightPx(2000, 3, 150))
    }

    @Test
    fun `drawer grid is wired to preferences live and backup`() {
        val profile = File("src/com/android/launcher3/DeviceProfile.java").readText()
        assertTrue(profile.contains("DrawerGridPolicy.columns(displayOptionSpec.numAllAppsColumns)"))
        assertTrue(profile.contains("numShownAllAppsColumns = requestedAllAppsColumns"))
        assertTrue(profile.contains("DrawerGridPolicy.cellHeightPx(availableDrawerHeight, drawerRows, minCellHeight)"))
        assertFalse(profile.contains("SlingshotGridSizing.effectiveColumns(\n                    requestedAllAppsColumns"))

        val prefs = File("lawnchair/src/app/lawnchair/preferences/PreferenceManager.kt").readText()
        assertTrue(prefs.contains("val drawerGridRows = IntPref(\"pref_drawerGridRows\", 5, reloadGrid)"))
        val prefs2 = File("lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt").readText()
        assertTrue(prefs2.contains("name = \"drawer_columns\""))
        assertTrue(prefs2.contains("onSet = { reloadHelper.reloadGrid() }"))

        val settings = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerPreferences.kt").readText()
        assertTrue(settings.contains("prefs2.drawerColumns.getAdapter()"))
        assertTrue(settings.contains("preferenceManager().drawerGridRows.getAdapter()"))
        assertTrue(settings.contains("drawerGridRows"))
        assertTrue(settings.contains("R.string.app_drawer_columns"))

        val touch = File("lawnchair/src/app/lawnchair/slingshot/interactions/SlingshotDrawerTouch.kt").readText()
        assertTrue(touch.contains("DrawerGridPolicy.columns("))
        assertFalse(touch.contains("effectiveColumns("))

        // Drawer columns are in DataStore and drawer rows in launcher prefs; both are backed up.
        val backup = File("lawnchair/src/app/lawnchair/backup/BackupPreview.kt").readText()
        assertTrue(backup.contains("PREFS_DATASTORE_FILE_NAME = \"preferences.preferences_pb\""))
        assertTrue(backup.contains("PREFS_FILE_NAME = \"com.android.launcher3.prefs.xml\""))
        assertTrue(backup.contains("preferences.preferences_pb"))
        val backupFiles = File("lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt").readText()
        assertTrue(backupFiles.contains("put(PREFS_DATASTORE_FILE_NAME, prefsDataStoreFile(context))"))
        assertTrue(backupFiles.contains("put(PREFS_FILE_NAME, prefsFile(context))"))
    }
}
