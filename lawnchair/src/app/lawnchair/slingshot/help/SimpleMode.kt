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
package app.lawnchair.slingshot.help

import android.content.Context
import android.content.SharedPreferences
import app.lawnchair.slingshot.ui.SearchEntryRes

/**
 * Simple mode hides advanced rows and keeps the Slingshot settings list short. Off by default.
 * Stored in its own private preferences file, so turning it off brings every row back and keeps
 * the user's saved advanced choices.
 */
object SimpleMode {
    const val PREFS_NAME = "slingshot_help"
    const val KEY_SIMPLE_MODE = "simple_mode"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_SIMPLE_MODE, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SIMPLE_MODE, enabled).apply()
    }

    /** Advanced search rows are hidden when [simpleMode] is on. Core rows always stay. */
    fun filterSearchEntries(entries: List<SearchEntryRes>, simpleMode: Boolean): List<SearchEntryRes> =
        if (simpleMode) entries.filterNot { it.advanced } else entries
}
