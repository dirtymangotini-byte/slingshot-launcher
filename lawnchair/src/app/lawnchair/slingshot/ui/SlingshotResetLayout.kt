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
package app.lawnchair.slingshot.ui

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import app.lawnchair.preferences.PreferenceManager as LawnchairPreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherAppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resets the home layout to its default state without touching installed apps, backups,
 * import/export or unrelated settings.
 *
 * The key lists are plain data so the unit tests can check exactly what is reset and what is
 * kept. [reset] clears every launcher database file, including the grid-specific database
 * files, so switching the grid back to default cannot bring back old pages.
 */
object SlingshotResetLayout {

    /** Preferences stored in PreferenceManager2's DataStore that describe the layout. */
    val DATASTORE_KEYS: Set<String> = setOf(
        "drawer_columns",
        "drawer_columns_unfolded",
        "folder_columns",
        "home_icon_size_factor",
        "drawer_icon_size_factor",
        "home_icon_label_size_factor",
        "home_icon_label_folder_size_factor",
        "drawer_icon_label_size_factor",
        "drawer_cell_height_factor",
        "drawer_left_right_factor",
        "hotseat_bottom_factor",
        "workspace_padding_horizontal",
        "workspace_padding_vertical",
        "widget_padding_factor",
        "drawer_padding_top",
        "page_indicator_height_factor",
        "folder_color",
        "folder_preview_background_opacity",
        "folder_background_opacity",
        "show_icon_labels_on_home_screen",
        "show_icon_labels_on_home_screen_folder",
        "show_icon_labels_in_drawer",
        "hotseat_mode",
        "hotseat_bg_color",
        "hotseat_bg_corner_radius",
        "pref_show_hotseat",
        "enable_label_dock",
        "themed_hotseat_qsb",
    )

    /** Preferences stored in LauncherPrefs' SharedPreferences that describe the layout. */
    val LEGACY_KEYS: Set<String> = setOf(
        "pref_workspaceColumns",
        "pref_workspaceRows",
        "pref_hotseatColumns",
        "pref_hotseatColumnsUnfolded",
        "pref_hotseatRows",
        "pref_dockPages",
        "pref_dockSideMargin",
        "pref_folderRows",
        "pref_folderWindowStyle",
        "pref_drawerGridRows",
        "pref_hotseatBG",
        "pref_hotseatBGHRinsetLeft",
        "pref_hotseatBGVRinsetTop",
        "pref_hotseatBGHRinsetRight",
        "pref_hotseatBGVRinsetBottom",
        "pref_hotseatBGTransparency",
    )

    /** Tables in the launcher database that hold home layout items. */
    val LAYOUT_TABLES: List<String> = listOf(
        "favorites",
        "workspaceScreens",
        "icon_group_apps",
        "icon_groups",
        "widget_stack_pages",
    )

    /** Preference names that must NOT be reset: backups, news, style, gestures, search. */
    val KEPT_PREFERENCE_EXAMPLES: Set<String> = setOf(
        "news_enabled",
        "news_user_sources",
        "news_saved_stories",
        "icon_shape",
        "icon_pack",
        "launcher_theme",
        "slingshot_backup",
        "lawnchair_gesture",
        "pref_enableDebugMenu",
    )

    suspend fun reset(context: Context) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            clearLayoutDatabases(app)
            PreferenceManager2.getInstance(app).clearLayoutPreferences(DATASTORE_KEYS)
            LawnchairPreferenceManager.getInstance(app).sp.edit {
                LEGACY_KEYS.forEach { key -> remove(key) }
            }
        }
        runCatching { InvariantDeviceProfile.INSTANCE.get(app).onPreferencesChanged(app) }
        runCatching { LauncherAppState.getInstance(app).model.forceReload() }
    }

    private fun clearLayoutDatabases(context: Context) {
        val dbNames = context.databaseList()
            .filter { it.startsWith("launcher") && it.endsWith(".db") }
        for (name in dbNames) {
            val file = context.getDatabasePath(name)
            if (!file.exists()) continue
            val db = runCatching {
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
            }.getOrNull() ?: continue
            try {
                for (table in LAYOUT_TABLES) {
                    runCatching { db.delete(table, null, null) }
                }
            } finally {
                db.close()
            }
        }
    }
}
