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
package app.lawnchair.slingshot.nova

/**
 * Pure mapping from `nova.xml` values to Lawnchair settings.
 *
 * Only keys whose meaning is verified against public knowledge of Nova backups are mapped.
 * Every other key is listed in [NovaSettingsPlan.notDecoded] so the app and the release
 * notes can state exactly what does not import yet.
 */
data class NovaSettingsPlan(
    /** Lawnchair legacy SharedPreferences (xsp) key to Int value. */
    val intPrefs: List<Pair<String, Int>>,
    /** Lawnchair legacy SharedPreferences key to String value. */
    val stringPrefs: List<Pair<String, String>>,
    /** Lawnchair legacy SharedPreferences key to Boolean value. */
    val boolPrefs: List<Pair<String, Boolean>>,
    /** Lawnchair DataStore gesture key to serialized GestureHandlerConfig. */
    val gesturePrefs: List<Pair<String, String>>,
    /** Lawnchair DataStore boolean key name to value (e.g. all_apps_show_scrollbar). */
    val dataStoreBools: List<Pair<String, Boolean>>,
    /** Folder style decoded from `folder_window_config` and `folder_icon_config`. */
    val folderStyle: String? = null,
    val folderPreviewStyle: String? = null,
    val folderRows: Int? = null,
    val folderCols: Int? = null,
    val folderBackgroundColor: Int? = null,
    val folderBackgroundOpacity: Float? = null,
    /** Human-readable list of what will be applied. */
    val mapped: List<String>,
    /** Human-readable list of Nova settings that are not decoded yet. */
    val notDecoded: List<String>,
) {
    val hasAnythingToApply: Boolean
        get() = intPrefs.isNotEmpty() || stringPrefs.isNotEmpty() || boolPrefs.isNotEmpty() ||
            gesturePrefs.isNotEmpty() || dataStoreBools.isNotEmpty()
}

object NovaSettingsMapper {

    const val KEY_WORKSPACE_COLUMNS = "pref_workspaceColumns"
    const val KEY_WORKSPACE_ROWS = "pref_workspaceRows"
    const val KEY_HOTSEAT_COLUMNS = "pref_hotseatColumns"
    const val KEY_HOTSEAT_UNFOLDED = "pref_hotseatColumnsUnfolded"
    const val KEY_DOCK_PAGES = "pref_dockPages"
    const val KEY_ICON_PACK = "pref_iconPackPackage"
    const val KEY_WALLPAPER_SCROLLING = "pref_wallpaperScrolling"
    const val KEY_DRAWER_LIST = "pref_drawerList"
    const val KEY_SHOW_SCROLLBAR = "all_apps_show_scrollbar"

    const val GESTURE_DOUBLE_TAP = "double_tap_gesture_handler"
    const val GESTURE_SWIPE_UP = "swipe_up_gesture_handler"
    const val GESTURE_SWIPE_DOWN = "swipe_down_gesture_handler"
    const val GESTURE_TWO_FINGER_UP = "two_finger_swipe_up_gesture_handler"
    const val GESTURE_TWO_FINGER_DOWN = "two_finger_swipe_down_gesture_handler"
    const val GESTURE_HOME_PRESS = "home_press_gesture_handler"
    const val GESTURE_BACK_PRESS = "back_press_gesture_handler"

    /** Keys this mapper knows about and deliberately leaves alone. */
    private val KNOWN_NOT_DECODED: List<Pair<String, String>> = listOf(
        "folder_cellspecs" to "Folder icon and label size",
        "desktop_cellspecs" to "Home screen icon and label size",
        "drawer_cellspecs" to "App drawer icon and label size",
        "desktop_searchbar_style" to "Home search bar style",
        "qsb_style" to "Search bar look",
        "searchbar_placement" to "Search bar position",
        "desktop_width_margin" to "Home screen side margins",
        "dock_width_margin" to "Dock side margins",
        "desktop_scroll_indicator" to "Page indicator style",
        "scroll_effect" to "Home page transition",
        "drawer_scroll_effect" to "App drawer scroll effect",
        "drawer_app_grid_cols" to "App drawer grid columns",
        "drawer_app_grid_rows" to "App drawer grid rows",
        "drawer_background_color" to "App drawer background color",
        "drawer_transparency" to "App drawer transparency",
        "drawer_folders_before_apps" to "Drawer folder order",
        "gesture_pinch" to "Pinch gesture",
        "gesture_pinch_out" to "Pinch out gesture",
        "screen_orientation" to "Screen orientation",
        "night_mode" to "Dark theme mode",
    )

    fun build(prefs: NovaPrefs): NovaSettingsPlan {
        val ints = ArrayList<Pair<String, Int>>()
        val strings = ArrayList<Pair<String, String>>()
        val bools = ArrayList<Pair<String, Boolean>>()
        val gestures = ArrayList<Pair<String, String>>()
        val dataStoreBools = ArrayList<Pair<String, Boolean>>()
        val mapped = ArrayList<String>()
        val notDecoded = ArrayList<String>()

        // Grid -------------------------------------------------------------
        val grid = parseGrid(prefs.string("desktop_grid"))
            ?: fallbackGrid(prefs)
        if (grid != null) {
            val (rows, cols) = grid
            ints += KEY_WORKSPACE_COLUMNS to cols
            ints += KEY_WORKSPACE_ROWS to rows
            mapped += "Home grid ${cols}x$rows"
        } else {
            notDecoded += "Home grid size (missing desktop_grid)"
        }

        prefs.int("dock_grid_cols")?.takeIf { it in 1..12 }?.let { dockCols ->
            ints += KEY_HOTSEAT_COLUMNS to dockCols
            ints += KEY_HOTSEAT_UNFOLDED to dockCols
            mapped += "Dock columns $dockCols"
        } ?: notDecoded.let { if (!prefs.values.containsKey("dock_grid_cols")) it += "Dock columns (missing dock_grid_cols)" }

        prefs.int("dock_pages_count")?.takeIf { it in 1..5 }?.let { dockPages ->
            ints += KEY_DOCK_PAGES to dockPages
            mapped += "Dock pages $dockPages"
        }

        // Icon pack --------------------------------------------------------
        val iconPack = parseIconPack(prefs.string("theme_icon_pack"))
        if (iconPack != null) {
            strings += KEY_ICON_PACK to iconPack
            mapped += "Icon pack $iconPack"
        } else {
            notDecoded += "Icon pack (not set in backup)"
        }

        // Wallpaper --------------------------------------------------------
        when (prefs.string("wallpaper_scrolling")?.uppercase()) {
            "ON" -> {
                bools += KEY_WALLPAPER_SCROLLING to true
                mapped += "Scrolling wallpaper"
            }
            "OFF" -> {
                bools += KEY_WALLPAPER_SCROLLING to false
                mapped += "Static wallpaper"
            }
            else -> notDecoded += "Wallpaper scrolling (missing or unknown value)"
        }

        // App drawer style -------------------------------------------------
        when (prefs.string("drawer_style")?.uppercase()) {
            "VERTICAL" -> {
                bools += KEY_DRAWER_LIST to true
                mapped += "App drawer as vertical list"
            }
            "PAGED", "HORIZONTAL" -> {
                bools += KEY_DRAWER_LIST to false
                mapped += "App drawer as paged grid"
            }
            else -> notDecoded += "App drawer style (missing or unknown value)"
        }

        // Fast scroll ------------------------------------------------------
        prefs.boolean("drawer_fastscroll")?.let { fastScroll ->
            dataStoreBools += KEY_SHOW_SCROLLBAR to fastScroll
            mapped += if (fastScroll) "App drawer alphabet fast scroll" else "App drawer fast scroll off"
        }

        // Gestures ---------------------------------------------------------
        mapGesture(prefs.string("gesture_double_tap"), GESTURE_DOUBLE_TAP, "Double tap", mapped, gestures, notDecoded)
        mapGesture(
            prefs.string("gesture_swipe_up") ?: prefs.string("gesture_swipe_up_action"),
            GESTURE_SWIPE_UP,
            "Swipe up",
            mapped,
            gestures,
            notDecoded,
        )
        mapGesture(prefs.string("gesture_swipe_down"), GESTURE_SWIPE_DOWN, "Swipe down", mapped, gestures, notDecoded)
        mapGesture(
            prefs.string("gesture_two_finger_scroll_up"),
            GESTURE_TWO_FINGER_UP,
            "Two finger swipe up",
            mapped,
            gestures,
            notDecoded,
        )
        mapGesture(
            prefs.string("gesture_two_finger_scroll_down"),
            GESTURE_TWO_FINGER_DOWN,
            "Two finger swipe down",
            mapped,
            gestures,
            notDecoded,
        )
        mapGesture(
            prefs.string("home_button_intent"),
            GESTURE_HOME_PRESS,
            "Home button",
            mapped,
            gestures,
            notDecoded,
        )
        mapGesture(
            prefs.string("back_button_intent"),
            GESTURE_BACK_PRESS,
            "Back button",
            mapped,
            gestures,
            notDecoded,
        )

        // Folder style (Window / Immersive), grid and background -----------------
        val folder = parseFolderWindowConfig(prefs.string("folder_window_config"))
        val folderIcon = parseFolderIconConfig(prefs.string("folder_icon_config"))
        if (folder != null) {
            folder.style?.let { style ->
                val label = style.lowercase().replaceFirstChar { it.uppercase() }
                val parts = ArrayList<String>()
                folder.rows?.let { parts += "$it rows" }
                folder.cols?.let { parts += "$it columns" }
                folder.backgroundColor?.let { parts += "background #${String.format("%08x", it)}" }
                folder.backgroundOpacity?.let { parts += "${(it * 100).toInt()}% opacity" }
                mapped += "Folder style $label" + if (parts.isEmpty()) "" else " (${parts.joinToString(", ")})"
            }
        } else {
            notDecoded += "Folder style (missing or unknown folder_window_config)"
        }
        if (folderIcon != null) {
            folderIcon.previewStyle?.let { mapped += "Folder preview $it" }
        }

        // Report the documented Nova keys that are not decoded in this version.
        for ((key, description) in KNOWN_NOT_DECODED) {
            if (prefs.values.containsKey(key) && notDecoded.none { it.startsWith(description) }) {
                notDecoded += description
            }
        }
        // Report any unknown keys that are not part of Nova's own bookkeeping.
        val ignoredBookkeeping = setOf(
            "system_build_prop_md5",
            "did_quickstart",
            "first_install_version",
            "preference_version",
            "nova_prime",
            "allapps_locale",
            "backup_location",
            "system_dpi",
            "theme_icon_pack_last_update_time",
            "night_mode_auto_searchbar",
            "night_mode_auto_drawer",
            "night_mode_auto_drawer_icon",
            "night_mode_auto_folder",
            "night_mode_bg_color",
            "workspace_screen_count",
            "desktop_grid_rows",
            "desktop_grid_cols",
            "dock_grid_cols",
            "dock_pages_count",
            "drawer_app_grid_land_cols",
            "drawer_app_grid_land_rows",
            "drawer_cards",
            "drawer_menu_action_set",
            "drawer_persistent_search",
            "desktop_indicator_drawerdock_swipe",
            "desktop_grid",
            "drawer_grid",
            "home_button_action_default_page_only",
            "long_menu_intent",
            "0",
            "1",
        )
        val handled = setOf(
            "folder_window_config",
            "folder_icon_config",
            "drawer_enable_tabs",
            "theme_icon_pack",
            "wallpaper_scrolling",
            "drawer_style",
            "drawer_fastscroll",
            "gesture_double_tap",
            "gesture_swipe_up",
            "gesture_swipe_up_action",
            "gesture_swipe_down",
            "gesture_two_finger_scroll_up",
            "gesture_two_finger_scroll_down",
            "home_button_intent",
            "back_button_intent",
        ) + KNOWN_NOT_DECODED.map { it.first } + ignoredBookkeeping
        val otherKeys = prefs.values.keys.filter { it !in handled }
        if (otherKeys.isNotEmpty()) {
            notDecoded += "Other Nova settings (${otherKeys.size} keys not decoded)"
        }

        return NovaSettingsPlan(
            intPrefs = ints,
            stringPrefs = strings,
            boolPrefs = bools,
            gesturePrefs = gestures,
            dataStoreBools = dataStoreBools,
            folderStyle = folder?.style,
            folderPreviewStyle = folderIcon?.previewStyle,
            folderRows = folder?.rows,
            folderCols = folder?.cols,
            folderBackgroundColor = folder?.backgroundColor,
            folderBackgroundOpacity = folder?.backgroundOpacity,
            mapped = mapped.distinct(),
            notDecoded = notDecoded.distinct(),
        )
    }

    /** Nova stores the grid as "ROWSxCOLS", optionally followed by " subgrid". */
    fun parseGrid(value: String?): Pair<Int, Int>? {
        if (value.isNullOrBlank()) return null
        val match = Regex("(\\d+)\\s*x\\s*(\\d+)").find(value) ?: return null
        val rows = match.groupValues[1].toIntOrNull() ?: return null
        val cols = match.groupValues[2].toIntOrNull() ?: return null
        if (rows !in 1..15 || cols !in 1..15) return null
        return rows to cols
    }

    private fun fallbackGrid(prefs: NovaPrefs): Pair<Int, Int>? {
        val cols = prefs.int("desktop_grid_cols") ?: return null
        val rows = prefs.int("desktop_grid_rows") ?: return null
        if (cols !in 1..15 || rows !in 1..15) return null
        return rows to cols
    }

    /** `theme_icon_pack` looks like `user:label:package` or `package`. */
    fun parseIconPack(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val parts = value.split(":")
        val candidate = when {
            parts.size >= 3 -> parts[2]
            parts.size == 1 -> parts[0]
            else -> parts.last()
        }.trim()
        if (candidate.isEmpty() || candidate == "null") return null
        if (!candidate.contains('.')) return null
        return candidate
    }

    private fun mapGesture(
        rawValue: String?,
        key: String,
        label: String,
        mapped: MutableList<String>,
        gestures: MutableList<Pair<String, String>>,
        notDecoded: MutableList<String>,
    ) {
        if (rawValue.isNullOrBlank()) return
        val handler = resolveGesture(rawValue)
        if (handler == null) {
            notDecoded += "$label gesture (action not decoded)"
            return
        }
        if (handler.isBlank()) {
            mapped += "$label gesture: no action"
            return
        }
        gestures += key to handler
        mapped += "$label gesture: ${handler.trim('"')}"
    }

    /**
     * Maps a Nova gesture value ("Label$#Intent;...") to a serialized Lawnchair
     * [app.lawnchair.gestures.config.GestureHandlerConfig]. Returns null when the Nova action
     * is not known. Returns an empty string for "no action".
     */
    fun resolveGesture(rawValue: String): String? {
        val label = rawValue.substringBefore("$#Intent;").trim()
        val lower = label.lowercase()
        val action = rawValue.substringAfter("S.LAUNCHER_ACTION=", "").substringBefore(";").uppercase()
        if (action == "NO_OP" || lower in setOf("no action", "none", "nothing")) return ""
        // Nova Settings opens Slingshot's own settings screen.
        if (lower == "nova settings" || rawValue.contains(".preferences.SettingsActivity")) {
            return "\"openSlingshotSettings\""
        }
        // Nova Actions use the same labels and LAUNCHER_ACTION tokens as gestures.
        resolveNovaAction(action, lower, rawValue)?.let { return it }
        if (rawValue.contains("component=com.teslacoilsw.launcher/") && !rawValue.contains("NovaShortcutHandler")) return null
        return null
    }

    /**
     * Maps a Nova Actions token (`S.LAUNCHER_ACTION=...`) or its label to a serialized
     * Lawnchair gesture handler. Returns null when the Nova action is not known.
     * Returns an empty string for "no action".
     */
    fun resolveNovaAction(action: String, lowerLabel: String = "", rawValue: String = ""): String? {
        return when {
            action == "APP_DRAWER" || lowerLabel == "app drawer" -> "\"openAppDrawer\""
            action == "APP_SEARCH" || lowerLabel in setOf("app search", "nova search") -> "\"openAppSearch\""
            action == "TEXT_SEARCH" || action == "SEARCH" || lowerLabel == "search" -> "\"openSearch\""
            action in setOf("RECENTS", "SHOW_PREVIEWS", "SHOW_RECENT_APPS") ||
                lowerLabel in setOf("recent apps", "show previews", "recents", "desktop previews") -> "\"recents\""
            action in setOf("NOTIFICATIONS", "EXPAND_STATUS_BAR") || lowerLabel == "expand notifications" ->
                "\"openNotificationdata\""
            action in setOf("QUICK_SETTINGS", "EXPAND_QUICK_SETTINGS") || lowerLabel == "expand quick settings" ->
                "\"openQuickSettings\""
            action in setOf("SCREEN_LOCK", "SLEEP") || lowerLabel == "sleep" -> "\"sleep\""
            action in setOf("ASSISTANT", "GOOGLE_ASSISTANT", "VOICE_SEARCH") ||
                lowerLabel in setOf("google", "google assistant", "assistant") -> "\"openAssistant\""
            rawValue.contains("NovaShortcutHandler") && action.isNotEmpty() -> null
            else -> null
        }
    }

    /** True when a Nova shortcut row points at Nova Settings or a Nova Action. */
    fun isNovaOwnShortcut(rawValue: String): Boolean {
        return rawValue.contains(".preferences.SettingsActivity") ||
            rawValue.contains("NovaShortcutHandler") ||
            rawValue.contains("S.LAUNCHER_ACTION=")
    }

    /** Decoded `folder_window_config`: style, background, grid and opacity. */
    data class FolderWindowConfig(
        val style: String?,
        val backgroundColor: Int?,
        val backgroundOpacity: Float?,
        val rows: Int?,
        val cols: Int?,
    )

    /** Decoded `folder_icon_config`: preview layout and icon shape token. */
    data class FolderIconConfig(val shape: String?, val previewStyle: String?)

    /**
     * Nova stores `folder_window_config` as
     * `style:bgAlpha:bgColor:cornerRadiusDp:cardBg:showFolderName:rows:cols:scrollDirection:...`
     * with `style` = `WINDOW` or `IMMERSIVE`.
     */
    fun parseFolderWindowConfig(value: String?): FolderWindowConfig? {
        if (value.isNullOrBlank()) return null
        val f = value.split(":")
        if (f.size < 8) return null
        val style = f[0].trim().uppercase().takeIf { it in setOf("WINDOW", "IMMERSIVE") }
        val alpha = f[1].trim().toIntOrNull()?.takeIf { it in 0..255 }
        val color = parseNovaColor(f[2].trim())
        val rows = f[6].trim().toIntOrNull()?.takeIf { it in 1..10 }
        val cols = f[7].trim().toIntOrNull()?.takeIf { it in 1..10 }
        if (style == null && color == null && rows == null && cols == null) return null
        return FolderWindowConfig(
            style = style,
            backgroundColor = color,
            backgroundOpacity = alpha?.let { it / 255f },
            rows = rows,
            cols = cols,
        )
    }

    /** `folder_icon_config` is `shape:previewStyle:clipToBounds:color:...`. */
    fun parseFolderIconConfig(value: String?): FolderIconConfig? {
        if (value.isNullOrBlank()) return null
        val f = value.split(":")
        if (f.isEmpty()) return null
        return FolderIconConfig(
            shape = f.getOrNull(0)?.trim()?.takeIf { it.isNotBlank() && it != "{NONE}" },
            previewStyle = f.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() },
        )
    }

    /** Nova colors are signed decimals (`-1`) or `#rrggbb`/`#aarrggbb`. Returns ARGB. */
    fun parseNovaColor(value: String?): Int? {
        if (value.isNullOrBlank()) return null
        val v = value.trim()
        v.toLongOrNull()?.let { return it.toInt() }
        if (!v.startsWith("#")) return null
        val hex = v.substring(1)
        if (hex.length !in setOf(6, 8) || hex.any { it !in "0123456789abcdefABCDEF" }) return null
        val parsed = hex.toLong(16)
        return if (hex.length == 6) (0xFF000000 or parsed).toInt() else parsed.toInt()
    }

}
