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
package app.lawnchair.slingshot.home

import android.content.Context

/**
 * Half-cell snapping rules for the home screen. Nova says "snap icons and widgets in between
 * grid cells" but its exact snap rule is not published, so Slingshot uses this rule:
 * a drop in the second half of a cell snaps to the half-cell offset (one half-cell right or
 * down). The launcher still reserves the whole cell for overlap checks. At the right or bottom
 * edge of the grid there is no room for an offset, so the offset stays 0.
 *
 * Pure functions so the unit tests run on the JVM.
 */
object SubgridSnap {

    /** Half-cell offset (0 or 1) for one axis, from the centre position inside the cell. */
    @JvmStatic
    fun offset(rel: Float, cellIndex: Int, span: Int, gridSize: Int): Int {
        if (gridSize <= 0) return 0
        if (cellIndex + span >= gridSize) return 0
        return if (rel >= 0.5f) 1 else 0
    }

    /** Half-cell offset for one axis from the drop centre in pixels. */
    @JvmStatic
    fun offsetAt(center: Float, cellStart: Float, cellSize: Float, cellIndex: Int, span: Int, gridSize: Int): Int {
        if (cellSize <= 0f) return 0
        val rel = ((center - cellStart) / cellSize).coerceIn(0f, 1f)
        return offset(rel, cellIndex, span, gridSize)
    }
}

/** On/off setting for subgrid placement, in one private SharedPreferences file on the phone. */
object SubgridPrefs {
    const val PREFS_NAME = "slingshot_subgrid"
    private const val KEY_ENABLED = "subgrid_enabled"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
