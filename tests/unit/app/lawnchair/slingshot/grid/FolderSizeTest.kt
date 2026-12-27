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
    fun `folder grid shrinks to its icons and shows every icon on one page`() {
        // A balanced grid: no empty rows, no empty columns beyond the icons it holds.
        assertEquals(1, FolderWindowPolicy.gridColumns(1, 5))
        assertEquals(1, FolderWindowPolicy.gridRows(1, 1))
        assertEquals(2, FolderWindowPolicy.gridColumns(2, 5))
        assertEquals(1, FolderWindowPolicy.gridRows(2, 2))
        assertEquals(2, FolderWindowPolicy.gridColumns(3, 5))
        assertEquals(2, FolderWindowPolicy.gridRows(3, 2))
        assertEquals(2, FolderWindowPolicy.gridColumns(4, 5))
        assertEquals(2, FolderWindowPolicy.gridRows(4, 2))
        assertEquals(3, FolderWindowPolicy.gridColumns(5, 5))
        assertEquals(2, FolderWindowPolicy.gridRows(5, 3))
        assertEquals(3, FolderWindowPolicy.gridColumns(9, 5))
        assertEquals(3, FolderWindowPolicy.gridRows(9, 3))
        // A folder with more icons than the old grid allows grows taller, never a second page.
        assertEquals(4, FolderWindowPolicy.gridColumns(20, 4))
        assertEquals(5, FolderWindowPolicy.gridRows(20, 4))
        assertEquals(4, FolderWindowPolicy.gridColumns(30, 4))
        assertEquals(8, FolderWindowPolicy.gridRows(30, 4))
        for (count in 1..60) {
            for (maxColumns in 2..6) {
                val cols = FolderWindowPolicy.gridColumns(count, maxColumns)
                val rows = FolderWindowPolicy.gridRows(count, cols)
                assertTrue(cols in 1..maxColumns)
                assertTrue("count=$count cols=$cols rows=$rows", cols * rows >= count)
                assertTrue("count=$count cols=$cols rows=$rows", (rows - 1) * cols < count)
            }
        }
        assertEquals(0, FolderWindowPolicy.gridColumns(0, 5))
        assertEquals(0, FolderWindowPolicy.gridRows(0, 5))

        val organizer = source("src/com/android/launcher3/folder/FolderGridOrganizer.java")
        assertFalse(organizer.contains("mFixedGrid"))
        assertFalse(organizer.contains("setFixedGrid"))
        assertTrue(organizer.contains("FolderWindowPolicy.INSTANCE"))
        assertTrue(organizer.contains(".gridColumns(count, mMaxCountX)"))
        assertTrue(organizer.contains(".gridRows(count, mCountX)"))
        assertTrue(organizer.contains("int pagePos = rank;"))
        assertTrue(organizer.contains("int gridItems = mCountX * mCountY;"))
        val pagedView = source("src/com/android/launcher3/folder/FolderPagedView.java")
        assertFalse(pagedView.contains("setFixedGrid"))
        assertTrue(pagedView.contains("getPageAt(i).getDesiredHeightForOccupiedRows()"))
        val folder = source("src/com/android/launcher3/folder/Folder.java")
        assertTrue(folder.contains("mContent.getDesiredHeight()"))
        assertTrue(folder.contains("mContent.getDesiredWidth()"))
        // The footer no longer becomes a paging footer: one page hides the page dots.
        assertTrue(pagedView.contains("mPageIndicator.setVisibility(getPageCount() > 1 ? View.VISIBLE : View.GONE)"))
    }

    @Test
    fun `open folder anchors next to the icon that opened it`() {
        // Dock folder: bottom edge 8dp (24px) above the dock icon top and grows upward.
        val dock = FolderWindowPolicy.anchoredPosition(
            iconLeft = 700, iconTop = 2200, iconRight = 820, iconBottom = 2320,
            width = 800, height = 600,
            boundsLeft = 0, boundsTop = 100, boundsRight = 1080, boundsBottom = 2050,
            dock = true, gapPx = 24, homeBottomLimitPx = 2340,
        )
        assertEquals(280, dock[0]) // centered on the icon would be 360, clamped to 1080 - 800
        assertEquals(1576, dock[1]) // 2200 - 24 - 600
        // The bottom edge is exactly the gap above the dock icon, not the page bottom.
        assertEquals(2200 - 24, dock[1] + 600)

        // A dock folder near the left edge stays inside the bounds, centered on its icon.
        val dockEdge = FolderWindowPolicy.anchoredPosition(
            iconLeft = 20, iconTop = 2200, iconRight = 140, iconBottom = 2320,
            width = 800, height = 600,
            boundsLeft = 40, boundsTop = 100, boundsRight = 1080, boundsBottom = 2050,
            dock = true, gapPx = 24, homeBottomLimitPx = 2340,
        )
        assertEquals(40, dockEdge[0])

        // Home screen folder: top edge 24px below the icon bottom and grows downward.
        val home = FolderWindowPolicy.anchoredPosition(
            iconLeft = 100, iconTop = 500, iconRight = 220, iconBottom = 620,
            width = 600, height = 500,
            boundsLeft = 20, boundsTop = 100, boundsRight = 1060, boundsBottom = 2050,
            dock = false, gapPx = 24, homeBottomLimitPx = 2340,
        )
        assertEquals(20, home[0]) // centered left would be -140, clamped to 20
        assertEquals(644, home[1]) // 620 + 24

        // A home screen folder in the bottom row starts below its icon and moves up only as far
        // as needed to stay on the screen.
        val homeBottom = FolderWindowPolicy.anchoredPosition(
            iconLeft = 400, iconTop = 1900, iconRight = 520, iconBottom = 2020,
            width = 600, height = 500,
            boundsLeft = 20, boundsTop = 100, boundsRight = 1060, boundsBottom = 2050,
            dock = false, gapPx = 24, homeBottomLimitPx = 2300,
        )
        assertEquals(1800, homeBottom[1]) // screen bottom 2300 - 500

        // A tall dock folder never leaves the top of the bounds.
        val tall = FolderWindowPolicy.anchoredPosition(
            iconLeft = 400, iconTop = 2200, iconRight = 520, iconBottom = 2320,
            width = 600, height = 2200,
            boundsLeft = 0, boundsTop = 100, boundsRight = 1080, boundsBottom = 2050,
            dock = true, gapPx = 24, homeBottomLimitPx = 2340,
        )
        assertEquals(100, tall[1])
        assertEquals(16, FolderWindowPolicy.anchorGapPx(2f))
        assertEquals(0, FolderWindowPolicy.anchorGapPx(0f))

        val folder = source("src/com/android/launcher3/folder/Folder.java")
        assertTrue(folder.contains("FolderWindowPolicy.INSTANCE"))
        assertTrue(folder.contains(".anchoredPosition(iconLeft, iconTop, iconRight, iconBottom, width, height,"))
        assertTrue(folder.contains("mInfo.isInHotseat()"))
        val launcher = source("src/com/android/launcher3/Launcher.java")
        assertFalse(launcher.contains("Folder height is greater than page height, center on page"))
        assertFalse(launcher.contains("folderBounds.bottom - height"))
    }
}
