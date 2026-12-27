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

import kotlin.math.roundToInt

/**
 * Slingshot 2.0.30: one fixed size for folders, like a separate folder window.
 *
 * 1. A folder icon on the home screen uses the same visible size as an app icon and never
 *    grows larger, however many apps the folder holds.
 * 2. The open folder keeps one fixed grid (the chosen folder columns and rows) and pages when
 *    there are more apps. It no longer grows or shrinks as apps are added or removed.
 */
object FolderWindowPolicy {

    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 5
    const val MIN_ROWS = 2
    const val MAX_ROWS = 5

    /** The fixed folder window columns. */
    @JvmStatic
    fun fixedColumns(configured: Int): Int = configured.coerceIn(MIN_COLUMNS, MAX_COLUMNS)

    /** The fixed folder window rows. */
    @JvmStatic
    fun fixedRows(configured: Int): Int = configured.coerceIn(MIN_ROWS, MAX_ROWS)

    /**
     * Folder icon background size in pixels. It matches the visible part of an app icon and is
     * never larger than the icon box itself.
     */
    @JvmStatic
    fun iconPreviewSizePx(iconSizePx: Int, visibleAreaFactor: Float): Int {
        if (iconSizePx <= 0) return 0
        val factor = visibleAreaFactor.coerceIn(0.5f, 1f)
        return minOf(iconSizePx, (iconSizePx * factor).roundToInt())
    }
}
