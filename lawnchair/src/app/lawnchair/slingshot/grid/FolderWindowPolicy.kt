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
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Slingshot 2.0.32: folders follow Nova: one page, the window shrinks to its icons and it opens
 * next to the icon that opened it.
 *
 * 1. A folder icon on the home screen uses the same visible size as an app icon and never
 *    grows larger, however many apps the folder holds.
 * 2. An open folder shows every icon at once in one grid and never pages or scrolls. The grid
 *    is only as wide and tall as the icons need, so there are no empty rows or columns of
 *    padding. The configured folder rows are the normal limit; a folder with more icons grows
 *    taller instead of making a second page.
 * 3. A dock folder opens just above the icon that opened it. A home screen folder opens just
 *    below its icon. The edge nearest the icon stays close to it.
 */
object FolderWindowPolicy {

    /** Gap between the folder window edge and the icon that opened it, in dp. */
    const val ANCHOR_GAP_DP = 8f

    /** The folder window columns for [count] icons: a balanced grid up to [maxColumns]. */
    @JvmStatic
    fun gridColumns(count: Int, maxColumns: Int): Int {
        if (count <= 0) return 0
        val max = maxOf(1, maxColumns)
        val balanced = ceil(sqrt(count.toDouble())).toInt()
        return balanced.coerceIn(1, max)
    }

    /** The folder window rows for [count] icons in [columns] columns. Never creates a page. */
    @JvmStatic
    fun gridRows(count: Int, columns: Int): Int {
        if (count <= 0 || columns <= 0) return 0
        return (count + columns - 1) / columns
    }

    /** Folder icon background size in pixels. It matches the visible part of an app icon and is
     * never larger than the icon box itself. */
    @JvmStatic
    fun iconPreviewSizePx(iconSizePx: Int, visibleAreaFactor: Float): Int {
        if (iconSizePx <= 0) return 0
        val factor = visibleAreaFactor.coerceIn(0.5f, 1f)
        return minOf(iconSizePx, (iconSizePx * factor).roundToInt())
    }

    /** Gap in pixels between the folder window and the icon that opened it. */
    @JvmStatic
    fun anchorGapPx(density: Float): Int {
        if (density <= 0f) return 0
        return (density * ANCHOR_GAP_DP).roundToInt()
    }

    /**
     * Position of an open folder of [width] x [height] next to the icon rectangle
     * ([iconLeft], [iconTop], [iconRight], [iconBottom]), all in drag layer pixels.
     *
     * A dock folder sits just above its icon: its bottom edge is [gapPx] above the icon top and
     * it grows upward. A home screen folder sits just below its icon: its top edge is [gapPx]
     * below the icon bottom and it grows downward, down to [homeBottomLimitPx]. The folder is
     * centered on the icon sideways and kept inside the horizontal bounds.
     *
     * @return a two item array with the folder left and top.
     */
    @JvmStatic
    fun anchoredPosition(
        iconLeft: Int,
        iconTop: Int,
        iconRight: Int,
        iconBottom: Int,
        width: Int,
        height: Int,
        boundsLeft: Int,
        boundsTop: Int,
        boundsRight: Int,
        boundsBottom: Int,
        dock: Boolean,
        gapPx: Int,
        homeBottomLimitPx: Int,
    ): IntArray {
        val centeredLeft = (iconLeft + iconRight) / 2 - width / 2
        val maxLeft = maxOf(boundsLeft, boundsRight - width)
        val left = centeredLeft.coerceIn(boundsLeft, maxLeft)
        val top = if (dock) {
            // Bottom edge next to the dock icon, then grow upward.
            val bottom = iconTop - gapPx
            (bottom - height).coerceAtLeast(boundsTop)
        } else {
            // Top edge next to the home screen icon, then grow downward.
            val wanted = iconBottom + gapPx
            val limit = maxOf(boundsBottom, homeBottomLimitPx)
            val maxTop = maxOf(boundsTop, limit - height)
            wanted.coerceAtMost(maxTop).coerceAtLeast(boundsTop)
        }
        return intArrayOf(left, top)
    }
}
