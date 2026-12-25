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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingshotGridSizingTest {

    @Test
    fun `drawer column width grows with label and icon size`() {
        val standard = SlingshotGridSizing.minDrawerColumnWidthPx(
            iconSizePx = 144,
            labelTextSizePx = 34f,
            twoLine = false,
            density = 3f,
        )
        val largeLabel = SlingshotGridSizing.minDrawerColumnWidthPx(
            iconSizePx = 144,
            labelTextSizePx = 56f,
            twoLine = false,
            density = 3f,
        )
        val largeIcon = SlingshotGridSizing.minDrawerColumnWidthPx(
            iconSizePx = 220,
            labelTextSizePx = 34f,
            twoLine = false,
            density = 3f,
        )
        assertTrue(largeLabel > standard)
        assertTrue(largeIcon > standard)
        // Base minimum is 72dp even when icon and label are small.
        assertEquals(216, SlingshotGridSizing.minDrawerColumnWidthPx(60, 10f, true, 3f))
    }

    @Test
    fun `two line labels need a narrower column than one line at the same text size`() {
        val oneLine = SlingshotGridSizing.minDrawerColumnWidthPx(100, 60f, false, 3f)
        val twoLine = SlingshotGridSizing.minDrawerColumnWidthPx(100, 60f, true, 3f)
        assertTrue(twoLine < oneLine)
    }

    @Test
    fun `seven columns on a phone are capped to readable columns`() {
        // Galaxy S23 Ultra: 1440px wide, 3x density, default icons, labels.
        val minColumn = SlingshotGridSizing.minDrawerColumnWidthPx(144, 34f, true, 3f)
        val insane = SlingshotGridSizing.effectiveColumns(
            requestedColumns = 7,
            availableWidthPx = 1440,
            horizontalPaddingPx = 72,
            minColumnWidthPx = minColumn,
            minColumns = 3,
        )
        val readable = SlingshotGridSizing.effectiveColumns(
            requestedColumns = 6,
            availableWidthPx = 1440,
            horizontalPaddingPx = 72,
            minColumnWidthPx = minColumn,
            minColumns = 3,
        )
        assertTrue(insane < 7)
        assertEquals(insane, readable)
        assertTrue(insane >= 3)
    }

    @Test
    fun `column clamping never drops below the minimum`() {
        val result = SlingshotGridSizing.effectiveColumns(
            requestedColumns = 5,
            availableWidthPx = 300,
            horizontalPaddingPx = 72,
            minColumnWidthPx = 162,
            minColumns = 3,
        )
        assertEquals(3, result)
    }

    @Test
    fun `folder column width includes padding and scales with label size`() {
        val small = SlingshotGridSizing.minFolderColumnWidthPx(144, 32f, 12, 3f)
        val large = SlingshotGridSizing.minFolderColumnWidthPx(144, 44f, 12, 3f)
        assertTrue(large > small)
        assertTrue(small >= 144 + 24)
        assertTrue(small >= (58f * 3f).toInt())
    }

    @Test
    fun `folder columns are capped when the card is too narrow`() {
        val minFolder = SlingshotGridSizing.minFolderColumnWidthPx(144, 34f, 12, 3f)
        val cols = SlingshotGridSizing.effectiveColumns(
            requestedColumns = 5,
            availableWidthPx = 1080,
            horizontalPaddingPx = 0,
            minColumnWidthPx = minFolder,
            minColumns = 2,
        )
        assertTrue(cols in 2..5)
        assertTrue(cols * minFolder <= 1080)
    }

    @Test
    fun `row height reserves label lines, box padding and row gap`() {
        val oneLine = SlingshotGridSizing.minDrawerCellHeightPx(144, 18, 34f, 1, 3f)
        val twoLines = SlingshotGridSizing.minDrawerCellHeightPx(144, 18, 34f, 2, 3f)
        val labelLine = SlingshotGridSizing.labelTextHeightPx(34f)
        assertEquals(labelLine, twoLines - oneLine)
        assertTrue(oneLine >= 144 + 18 + labelLine + 6 + 24)
        val folder = SlingshotGridSizing.minFolderCellHeightPx(144, 18, 34f, 2, 3f)
        assertTrue(folder >= 144 + 18 + labelLine * 2)
        assertTrue(twoLines > oneLine)
    }
}
