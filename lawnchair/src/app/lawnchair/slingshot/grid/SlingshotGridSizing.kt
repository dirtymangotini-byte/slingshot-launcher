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

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Pure sizing rules for the app drawer and folder grids.
 *
 * A column must be wide enough for the icon and for a readable label at the current icon/label
 * size setting. When the user asks for more columns than fit, the launcher shows fewer columns
 * instead of clipping every label to two or three letters.
 */
object SlingshotGridSizing {
    const val MIN_DRAWER_COLUMNS = 3
    const val MIN_FOLDER_COLUMNS = 2

    /** Approximate characters on one label line: 4.8 on one line, 3.8 per line on two lines. */
    private const val SINGLE_LINE_CHAR_WIDTHS = 4.8f
    private const val TWO_LINE_CHAR_WIDTHS = 3.8f
    private const val MIN_DRAWER_COLUMN_WIDTH_DP = 72f
    private const val MIN_FOLDER_COLUMN_WIDTH_DP = 58f
    private const val LABEL_LINE_HEIGHT_FACTOR = 1.35f
    private const val LABEL_BOX_PADDING_DP = 3f
    private const val ROW_SPACING_DP = 8f
    private const val FOLDER_ROW_SPACING_DP = 4f

    /** Smallest readable label height for one line at the given label text size. */
    @JvmStatic
    fun labelTextHeightPx(labelTextSizePx: Float): Int =
        max(1, ceil(labelTextSizePx * LABEL_LINE_HEIGHT_FACTOR).toInt())

    /**
     * Minimum width for one drawer column: enough for the icon, for about nine characters on
     * a single line (or about seven per line on two lines), and never below the base width.
     */
    @JvmStatic
    fun minDrawerColumnWidthPx(
        iconSizePx: Int,
        labelTextSizePx: Float,
        twoLine: Boolean,
        density: Float,
    ): Int {
        val iconMin = iconSizePx.toFloat()
        val labelMin = if (labelTextSizePx <= 0f) {
            0f
        } else {
            labelTextSizePx * if (twoLine) TWO_LINE_CHAR_WIDTHS else SINGLE_LINE_CHAR_WIDTHS
        }
        val densityMin = MIN_DRAWER_COLUMN_WIDTH_DP * density
        return max(1, ceil(max(iconMin, max(labelMin, densityMin))).toInt())
    }

    /**
     * Minimum width for one folder column: icon, label text and the cell's horizontal padding.
     * Folder labels can use two lines, so the label target is narrower per line.
     */
    @JvmStatic
    fun minFolderColumnWidthPx(
        iconSizePx: Int,
        labelTextSizePx: Float,
        cellPaddingXPx: Int,
        density: Float,
    ): Int {
        val horizontalPadding = cellPaddingXPx * 2
        val iconMin = iconSizePx + horizontalPadding
        val labelMin: Int = if (labelTextSizePx <= 0f) {
            0
        } else {
            ceil(labelTextSizePx * TWO_LINE_CHAR_WIDTHS + horizontalPadding).toInt()
        }
        val densityMin = ceil(MIN_FOLDER_COLUMN_WIDTH_DP * density).toInt()
        return max(1, max(iconMin, max(labelMin, densityMin)))
    }

    /**
     * Requested columns clamped to the number that fit in [availableWidthPx] with the minimum
     * column width. Never returns fewer than [minColumns].
     */
    @JvmStatic
    fun effectiveColumns(
        requestedColumns: Int,
        availableWidthPx: Int,
        horizontalPaddingPx: Int,
        minColumnWidthPx: Int,
        minColumns: Int,
    ): Int {
        val requested = max(minColumns, requestedColumns)
        val usableWidth = availableWidthPx - horizontalPaddingPx
        if (usableWidth <= 0 || minColumnWidthPx <= 0) return requested
        val fitting = max(minColumns, usableWidth / minColumnWidthPx)
        return min(requested, fitting)
    }

    /** Minimum cell height with room for the icon, label lines, a label box and row spacing. */
    @JvmStatic
    fun minRowHeightPx(
        iconSizePx: Int,
        iconDrawablePaddingPx: Int,
        labelTextSizePx: Float,
        lineCount: Int,
        labelBoxPaddingPx: Int,
        rowSpacingPx: Int,
    ): Int {
        val lines = max(1, lineCount)
        return iconSizePx + iconDrawablePaddingPx +
            labelTextHeightPx(labelTextSizePx) * lines +
            labelBoxPaddingPx * 2 + rowSpacingPx
    }

    /** Minimum drawer cell height in pixels for the current density. */
    @JvmStatic
    fun minDrawerCellHeightPx(
        iconSizePx: Int,
        iconDrawablePaddingPx: Int,
        labelTextSizePx: Float,
        lineCount: Int,
        density: Float,
    ): Int = minRowHeightPx(
        iconSizePx = iconSizePx,
        iconDrawablePaddingPx = iconDrawablePaddingPx,
        labelTextSizePx = labelTextSizePx,
        lineCount = lineCount,
        labelBoxPaddingPx = ceil(LABEL_BOX_PADDING_DP * density).toInt(),
        rowSpacingPx = ceil(ROW_SPACING_DP * density).toInt(),
    )

    /** Minimum folder cell height in pixels: two-line label room plus a little row gap. */
    @JvmStatic
    fun minFolderCellHeightPx(
        iconSizePx: Int,
        iconDrawablePaddingPx: Int,
        labelTextSizePx: Float,
        lineCount: Int,
        density: Float,
    ): Int = minRowHeightPx(
        iconSizePx = iconSizePx,
        iconDrawablePaddingPx = iconDrawablePaddingPx,
        labelTextSizePx = labelTextSizePx,
        lineCount = lineCount,
        labelBoxPaddingPx = ceil(LABEL_BOX_PADDING_DP * density).toInt(),
        rowSpacingPx = ceil(FOLDER_ROW_SPACING_DP * density).toInt(),
    )
}
