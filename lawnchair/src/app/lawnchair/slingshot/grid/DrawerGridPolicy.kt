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

import kotlin.math.max

/**
 * 2.0.23: the app drawer has its own rows and columns, separate from the home grid.
 * The values the user picks are used as-is inside the safe ranges. Rows set the cell height
 * from the real drawer height, so the chosen row count reaches the grid without a restart.
 */
object DrawerGridPolicy {
    const val MIN_COLUMNS = 3
    const val MAX_COLUMNS = 10
    const val MIN_ROWS = 3
    const val MAX_ROWS = 8
    const val ROWS_PREF_KEY = "pref_drawerGridRows"

    @JvmStatic
    fun columns(requested: Int): Int = requested.coerceIn(MIN_COLUMNS, MAX_COLUMNS)

    @JvmStatic
    fun rows(requested: Int): Int = requested.coerceIn(MIN_ROWS, MAX_ROWS)

    /** Cell height for [rows] visible rows in [availableHeightPx], never below [minCellHeightPx]. */
    @JvmStatic
    fun cellHeightPx(availableHeightPx: Int, rows: Int, minCellHeightPx: Int): Int {
        val safeRows = rows(rows)
        val usable = max(1, availableHeightPx)
        return max(minCellHeightPx, usable / safeRows)
    }
}
