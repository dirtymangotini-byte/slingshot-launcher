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
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderSizeTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `folder icon never grows larger than an app icon`() {
        // 144 px icon at 0.92 visible area factor is the same visible size as an app icon.
        assertEquals(132, FolderWindowPolicy.iconPreviewSizePx(144, 0.92f))
        // A stray factor above 1 can never make a folder icon bigger than the icon box.
        assertEquals(144, FolderWindowPolicy.iconPreviewSizePx(144, 1.4f))
        assertEquals(0, FolderWindowPolicy.iconPreviewSizePx(0, 0.92f))
        val deviceProfile = source("src/com/android/launcher3/DeviceProfile.java")
        assertTrue(deviceProfile.contains("FolderWindowPolicy.INSTANCE"))
        assertTrue(deviceProfile.contains("iconPreviewSizePx(iconSizePx, ICON_VISIBLE_AREA_FACTOR)"))
        val background = source("src/com/android/launcher3/folder/PreviewBackground.java")
        assertTrue(background.contains("iconPreviewSizePx(grid.iconSizePx, ICON_VISIBLE_AREA_FACTOR)"))
        assertTrue(background.contains("iconPreviewSizePx(allAppsIconSize, ICON_VISIBLE_AREA_FACTOR)"))
    }

    @Test
    fun `open folder keeps one fixed window grid and pages instead of growing`() {
        assertEquals(2, FolderWindowPolicy.fixedColumns(1))
        assertEquals(4, FolderWindowPolicy.fixedColumns(4))
        assertEquals(5, FolderWindowPolicy.fixedColumns(9))
        assertEquals(2, FolderWindowPolicy.fixedRows(0))
        assertEquals(5, FolderWindowPolicy.fixedRows(8))
        val organizer = source("src/com/android/launcher3/folder/FolderGridOrganizer.java")
        assertTrue(organizer.contains("mFixedGrid"))
        assertTrue(organizer.contains("setFixedGrid(boolean fixedGrid)"))
        assertTrue(organizer.contains("mCountX = Math.max(1, mMaxCountX);"))
        assertTrue(organizer.contains("mCountY = Math.max(1, mMaxCountY);"))
        val pagedView = source("src/com/android/launcher3/folder/FolderPagedView.java")
        assertTrue(pagedView.contains(".setFixedGrid(true)"))
        assertTrue(pagedView.contains("getPageAt(i).getDesiredHeight()"))
        val folder = source("src/com/android/launcher3/folder/Folder.java")
        assertTrue(folder.contains("mContent.getDesiredHeight()"))
        assertTrue(folder.contains("mContent.getDesiredWidth()"))
    }
}
