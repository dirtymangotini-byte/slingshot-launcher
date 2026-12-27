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
package app.lawnchair.slingshot.extras

import android.content.Context
import android.content.SharedPreferences

/**
 * Slingshot 2.0.33 optional features. Everything here is local to the phone and uses one
 * preferences file so the normal backup includes it without a new format.
 */
object ExtrasPrefs {
    const val FILE = "slingshot_extras"

    const val KEY_NOTIFICATION_PREVIEW = "notification_preview"
    const val KEY_SEARCH_FOLDERS = "search_folders"
    const val KEY_SEARCH_HISTORY = "search_history"
    const val KEY_SEARCH_CHIPS = "search_chips"
    const val KEY_NOW_PAGE = "now_page"
    const val KEY_ADAPTIVE_LAYOUTS = "adaptive_layouts"
    const val KEY_STICKERS = "stickers_enabled"
    const val KEY_CENTRE_PAGE = "centre_page"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun bool(context: Context, key: String, def: Boolean): Boolean =
        prefs(context).getBoolean(key, def)

    private fun setBool(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    /** Default on when notification access is already granted; the switch turns it off. */
    fun notificationPreview(context: Context): Boolean =
        bool(context, KEY_NOTIFICATION_PREVIEW, true)
    fun setNotificationPreview(context: Context, value: Boolean) =
        setBool(context, KEY_NOTIFICATION_PREVIEW, value)

    /** Folder names in search. On by default; no new permission. */
    fun searchFolders(context: Context): Boolean = bool(context, KEY_SEARCH_FOLDERS, true)
    fun setSearchFolders(context: Context, value: Boolean) =
        setBool(context, KEY_SEARCH_FOLDERS, value)

    /** Local search history row. Off by default. */
    fun searchHistory(context: Context): Boolean = bool(context, KEY_SEARCH_HISTORY, false)
    fun setSearchHistory(context: Context, value: Boolean) =
        setBool(context, KEY_SEARCH_HISTORY, value)

    /** Search shortcut chips next to the search bar. Off by default. */
    fun searchChips(context: Context): Boolean = bool(context, KEY_SEARCH_CHIPS, false)
    fun setSearchChips(context: Context, value: Boolean) =
        setBool(context, KEY_SEARCH_CHIPS, value)

    /** Optional local Now page. Off by default. */
    fun nowPage(context: Context): Boolean = bool(context, KEY_NOW_PAGE, false)
    fun setNowPage(context: Context, value: Boolean) = setBool(context, KEY_NOW_PAGE, value)

    /** Separate cover, inner and landscape layout model. Off by default. */
    fun adaptiveLayouts(context: Context): Boolean = bool(context, KEY_ADAPTIVE_LAYOUTS, false)
    fun setAdaptiveLayouts(context: Context, value: Boolean) =
        setBool(context, KEY_ADAPTIVE_LAYOUTS, value)

    /** Home screen image stickers. Off by default. */
    fun stickers(context: Context): Boolean = bool(context, KEY_STICKERS, false)
    fun setStickers(context: Context, value: Boolean) = setBool(context, KEY_STICKERS, value)

    /** Centre page choice: home, app drawer, search, or an extra page id. */
    fun centrePage(context: Context): String = prefs(context).getString(KEY_CENTRE_PAGE, "home") ?: "home"
    fun setCentrePage(context: Context, value: String) {
        prefs(context).edit().putString(KEY_CENTRE_PAGE, value).apply()
    }

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
