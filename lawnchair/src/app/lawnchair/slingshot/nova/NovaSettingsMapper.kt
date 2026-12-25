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

import app.lawnchair.slingshot.effects.SlingshotEffects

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
    /** Lawnchair DataStore float key name to value (icon and label size factors, margins). */
    val dataStoreFloats: List<Pair<String, Float>> = emptyList(),
    /** Lawnchair DataStore int key name to value (`drawer_columns`). */
    val dataStoreInts: List<Pair<String, Int>> = emptyList(),
    /** Lawnchair DataStore string key name to value (`app_drawer_bg_color`). */
    val dataStoreStrings: List<Pair<String, String>> = emptyList(),
    /** Home page effect decoded from Nova `scroll_effect`, or null. */
    val homeEffect: String? = null,
    /** App drawer scroll effect decoded from Nova `drawer_scroll_effect`, or null. */
    val drawerEffect: String? = null,
    /** Human-readable list of what will be applied. */
    val mapped: List<String>,
    /** Human-readable list of Nova settings that are not decoded yet. */
    val notDecoded: List<String>,
    /** One entry per key in the backup preferences file, for the import log. */
    val keyAudit: List<NovaSettingsAudit> = emptyList(),
) {
    val hasAnythingToApply: Boolean
        get() = intPrefs.isNotEmpty() || stringPrefs.isNotEmpty() || boolPrefs.isNotEmpty() ||
            gesturePrefs.isNotEmpty() || dataStoreBools.isNotEmpty() || dataStoreFloats.isNotEmpty() ||
            dataStoreInts.isNotEmpty() || dataStoreStrings.isNotEmpty() ||
            homeEffect != null || drawerEffect != null
}

/** Outcome for one raw key of `nova.xml`; written to the import log with its raw value. */
data class NovaSettingsAudit(
    val key: String,
    val type: String,
    val rawValue: String,
    /** `decoded`, `unmapped` or `skipped`. */
    val status: String,
    val note: String?,
)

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
    const val GESTURE_PINCH_IN = "pinch_in_gesture_handler"
    const val GESTURE_PINCH_OUT = "pinch_out_gesture_handler"

    /** Lawnchair legacy preference keys applied from `nova.xml`. */
    const val KEY_LAUNCHER_THEME = "pref_launcherTheme"
    const val KEY_ALLOW_ROTATION = "pref_allowRotation"
    const val KEY_DOCK_SIDE_MARGIN = "pref_dockSideMargin"
    const val KEY_PAGE_INDICATOR_STYLE = "pref_pageIndicatorStyle"
    const val KEY_DRAWER_GRID_ROWS = "pref_drawerGridRows"
    const val KEY_DRAWER_FOLDERS_BEFORE_APPS = "pref_drawerFoldersBeforeApps"
    const val KEY_FOLDER_WINDOW_STYLE = "pref_folderWindowStyle"

    /**
     * Keys this mapper knows about and deliberately leaves alone, each with the reason.
     * These are Nova settings that Slingshot has no matching setting for.
     */
    private val KNOWN_NOT_DECODED: List<Pair<String, String>> = listOf(
        "desktop_searchbar_style" to "Home search bar style (Slingshot has one search bar look)",
        "qsb_style" to "Search bar look (Slingshot has one search bar look)",
        "searchbar_placement" to "Home search bar position (Slingshot has one search bar position)",
        "drawer_transparency" to "App drawer transparency (hidden by Slingshot theme colors)",
    )

    /** Every key [build] reads from the preferences file. Used for the import log audit. */
    private val DECODED_KEYS: Set<String> = setOf(
        "desktop_grid", "desktop_grid_cols", "desktop_grid_rows", "dock_grid_cols", "dock_pages_count",
        "theme_icon_pack", "wallpaper_scrolling", "night_mode", "screen_orientation",
        "dock_width_margin", "desktop_scroll_indicator", "drawer_style", "drawer_fastscroll",
        "desktop_cellspecs", "drawer_cellspecs", "folder_cellspecs", "desktop_width_margin",
        "drawer_app_grid_cols", "drawer_app_grid_rows", "drawer_grid", "drawer_folders_before_apps",
        "drawer_background_color", "drawer_searchbar_position", "scroll_effect", "drawer_scroll_effect",
        "gesture_double_tap", "gesture_swipe_up", "gesture_swipe_up_action", "gesture_swipe_down",
        "gesture_two_finger_scroll_up", "gesture_two_finger_scroll_down", "home_button_intent",
        "back_button_intent", "gesture_pinch", "gesture_pinch_out", "folder_window_config",
        "folder_icon_config",
    )

    fun build(prefs: NovaPrefs): NovaSettingsPlan {
        val ints = ArrayList<Pair<String, Int>>()
        val strings = ArrayList<Pair<String, String>>()
        val bools = ArrayList<Pair<String, Boolean>>()
        val gestures = ArrayList<Pair<String, String>>()
        val dataStoreBools = ArrayList<Pair<String, Boolean>>()
        val dataStoreFloats = ArrayList<Pair<String, Float>>()
        val dataStoreInts = ArrayList<Pair<String, Int>>()
        val dataStoreStrings = ArrayList<Pair<String, String>>()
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

        // Night mode and screen orientation ---------------------------------
        prefs.string("night_mode")?.let { raw ->
            val theme = resolveNightMode(raw)
            if (theme != null) {
                strings += KEY_LAUNCHER_THEME to theme
                mapped += "Theme ${themeLabel(theme)}"
            } else {
                notDecoded += "Dark theme mode (unknown value)"
            }
        }
        prefs.string("screen_orientation")?.let { raw ->
            val allowRotation = resolveAllowRotation(raw)
            if (allowRotation != null) {
                bools += KEY_ALLOW_ROTATION to allowRotation
                mapped += if (allowRotation) "Screen rotation on (auto)" else "Screen rotation off (portrait)"
            } else {
                notDecoded += "Screen orientation (value not supported; landscape lock is not available)"
            }
        }

        // Dock side margins and page indicator style ------------------------
        prefs.string("dock_width_margin")?.let { raw ->
            val level = resolveDockSideMargin(raw)
            if (level != null) {
                ints += KEY_DOCK_SIDE_MARGIN to level
                mapped += "Dock side margins ${raw.trim().uppercase()}"
            } else {
                notDecoded += "Dock side margins (unknown value)"
            }
        }
        prefs.string("desktop_scroll_indicator")?.let { raw ->
            val style = resolvePageIndicatorStyle(raw)
            if (style != null) {
                strings += KEY_PAGE_INDICATOR_STYLE to style
                mapped += "Page indicator style ${styleLabel(style)}"
            } else {
                notDecoded += "Page indicator style (Nova style not supported)"
            }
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

        // Icon and label sizes (Nova cellspecs). Nova defaults: scale 1.25 = 100 %, label 13 sp.
        val deskCells = parseCells(prefs.string("desktop_cellspecs"))
        if (deskCells != null) {
            val iconFactor = ratio(deskCells.scale, 1.25, 0.5f, 1.5f)
            dataStoreFloats += "home_icon_size_factor" to iconFactor
            val parts = ArrayList<String>()
            parts += "icons ${percent(iconFactor)}%"
            deskCells.labelSp?.let { sp ->
                val labelFactor = ratio(sp, 13.0, 0.5f, 1.5f)
                dataStoreFloats += "home_icon_label_size_factor" to labelFactor
                parts += "labels ${percent(labelFactor)}%"
            }
            deskCells.labels?.let { labels ->
                dataStoreBools += "show_icon_labels_on_home_screen" to labels
                parts += if (labels) "labels on" else "labels off"
            }
            mapped += "Home screen icon and label size (${parts.joinToString(", ")})"
        }
        val drawerCells = parseCells(prefs.string("drawer_cellspecs"))
        if (drawerCells != null) {
            val iconFactor = ratio(drawerCells.scale, 1.25, 0.5f, 1.5f)
            dataStoreFloats += "drawer_icon_size_factor" to iconFactor
            val parts = ArrayList<String>()
            parts += "icons ${percent(iconFactor)}%"
            drawerCells.labelSp?.let { sp ->
                val labelFactor = ratio(sp, 13.0, 0.5f, 1.5f)
                dataStoreFloats += "drawer_icon_label_size_factor" to labelFactor
                parts += "labels ${percent(labelFactor)}%"
            }
            drawerCells.labels?.let { labels ->
                dataStoreBools += "show_icon_labels_in_drawer" to labels
                parts += if (labels) "labels on" else "labels off"
            }
            mapped += "App drawer icon and label size (${parts.joinToString(", ")})"
        }
        val folderCells = parseCells(prefs.string("folder_cellspecs"))
        if (folderCells != null) {
            folderCells.labelSp?.let { sp ->
                val labelFactor = ratio(sp, 13.0, 0.5f, 1.5f)
                dataStoreFloats += "home_icon_label_folder_size_factor" to labelFactor
                mapped += "Folder label size (${percent(labelFactor)}%)"
            }
        }

        // Home screen side margins -----------------------------------------
        prefs.string("desktop_width_margin")?.let { raw ->
            val factor = resolveMarginFactor(raw)
            if (factor != null) {
                dataStoreFloats += "workspace_padding_horizontal" to factor
                mapped += "Home screen side margins (${raw.trim().uppercase()})"
            } else {
                notDecoded += "Home screen side margins (unknown value)"
            }
        }

        // App drawer grid, background and search bar -----------------------
        val drawerCols = prefs.int("drawer_app_grid_cols")?.takeIf { it in 3..10 }
            ?: parseGrid(prefs.string("drawer_grid"))?.second?.takeIf { it in 3..10 }
        if (drawerCols != null) {
            dataStoreInts += "drawer_columns" to drawerCols
            mapped += "App drawer grid $drawerCols columns"
        }
        val drawerRows = prefs.int("drawer_app_grid_rows")?.takeIf { it in 3..9 }
            ?: parseGrid(prefs.string("drawer_grid"))?.first?.takeIf { it in 3..9 }
        if (drawerRows != null) {
            ints += KEY_DRAWER_GRID_ROWS to drawerRows.coerceIn(3, 8)
            mapped += "App drawer grid $drawerRows rows"
        }
        prefs.boolean("drawer_folders_before_apps")?.let { before ->
            bools += KEY_DRAWER_FOLDERS_BEFORE_APPS to before
            mapped += if (before) "Drawer folders before apps" else "Drawer folders after apps"
        }
        parseNovaColor(prefs.string("drawer_background_color"))?.let { color ->
            dataStoreStrings += "app_drawer_bg_color" to "custom|#${String.format("%08x", color)}"
            mapped += "App drawer background colour"
        }
        when (prefs.string("drawer_searchbar_position")?.trim()?.uppercase()) {
            "NONE" -> {
                dataStoreBools += "hide_app_drawer_search_bar" to true
                mapped += "App drawer search bar off"
            }
            "TOP", "BOTTOM" -> {
                dataStoreBools += "hide_app_drawer_search_bar" to false
                mapped += "App drawer search bar on"
            }
        }

        // Home page and app drawer scroll effects --------------------------
        val homeEffect = SlingshotEffects.resolveNovaHomeEffect(prefs.string("scroll_effect"))
        if (homeEffect != null) {
            mapped += "Home page effect ${SlingshotEffects.homeEffectName(homeEffect)}"
        } else if (prefs.values.containsKey("scroll_effect")) {
            notDecoded += "Home page transition (Nova effect not supported)"
        }
        val drawerEffect = SlingshotEffects.resolveNovaDrawerEffect(prefs.string("drawer_scroll_effect"))
        if (drawerEffect != null) {
            mapped += "App drawer scroll effect ${SlingshotEffects.drawerEffectName(drawerEffect)}"
        } else if (prefs.values.containsKey("drawer_scroll_effect")) {
            notDecoded += "App drawer scroll effect (Nova effect not supported)"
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
        mapGesture(
            prefs.string("gesture_pinch"),
            GESTURE_PINCH_IN,
            "Pinch in",
            mapped,
            gestures,
            notDecoded,
        )
        mapGesture(
            prefs.string("gesture_pinch_out"),
            GESTURE_PINCH_OUT,
            "Pinch out",
            mapped,
            gestures,
            notDecoded,
        )

        // Folder style (Window / Immersive), grid and background -----------------
        val folder = parseFolderWindowConfig(prefs.string("folder_window_config"))
        val folderIcon = parseFolderIconConfig(prefs.string("folder_icon_config"))
        if (folder != null) {
            folder.style?.let { style ->
                strings += KEY_FOLDER_WINDOW_STYLE to
                    if (style.equals("IMMERSIVE", ignoreCase = true)) "immersive" else "window"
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
            "desktop_cellspecs",
            "drawer_cellspecs",
            "folder_cellspecs",
            "desktop_width_margin",
            "drawer_app_grid_cols",
            "drawer_background_color",
            "drawer_searchbar_position",
            "scroll_effect",
            "drawer_scroll_effect",
            "gesture_double_tap",
            "gesture_swipe_up",
            "gesture_swipe_up_action",
            "gesture_swipe_down",
            "gesture_two_finger_scroll_up",
            "gesture_two_finger_scroll_down",
            "home_button_intent",
            "back_button_intent",
            "gesture_pinch",
            "gesture_pinch_out",
            "night_mode",
            "screen_orientation",
            "dock_width_margin",
            "desktop_scroll_indicator",
            "drawer_app_grid_rows",
            "drawer_folders_before_apps",
        ) + KNOWN_NOT_DECODED.map { it.first } + ignoredBookkeeping
        val otherKeys = prefs.values.keys.filter { it !in handled }
        if (otherKeys.isNotEmpty()) {
            notDecoded += "Other Nova settings (${otherKeys.size} keys not decoded)"
        }

        // One audit row per key in the file: decoded, unmapped (with the reason) or skipped.
        val knownNotDecoded = KNOWN_NOT_DECODED.toMap()
        val keyAudit = prefs.values.map { (key, pref) ->
            when {
                key in DECODED_KEYS -> NovaSettingsAudit(
                    key = key,
                    type = pref.type,
                    rawValue = pref.value,
                    status = "decoded",
                    note = null,
                )
                key in knownNotDecoded -> NovaSettingsAudit(
                    key = key,
                    type = pref.type,
                    rawValue = pref.value,
                    status = "unmapped",
                    note = knownNotDecoded[key],
                )
                key in ignoredBookkeeping -> NovaSettingsAudit(
                    key = key,
                    type = pref.type,
                    rawValue = pref.value,
                    status = "skipped",
                    note = "Nova bookkeeping",
                )
                key in handled -> NovaSettingsAudit(
                    key = key,
                    type = pref.type,
                    rawValue = pref.value,
                    status = "decoded",
                    note = null,
                )
                else -> NovaSettingsAudit(
                    key = key,
                    type = pref.type,
                    rawValue = pref.value,
                    status = "unmapped",
                    note = "unknown Nova setting",
                )
            }
        }

        return NovaSettingsPlan(
            intPrefs = ints,
            stringPrefs = strings,
            boolPrefs = bools,
            gesturePrefs = gestures,
            dataStoreBools = dataStoreBools,
            dataStoreFloats = dataStoreFloats.distinctBy { it.first },
            dataStoreInts = dataStoreInts.distinctBy { it.first },
            dataStoreStrings = dataStoreStrings.distinctBy { it.first },
            homeEffect = homeEffect,
            drawerEffect = drawerEffect,
            folderStyle = folder?.style,
            folderPreviewStyle = folderIcon?.previewStyle,
            folderRows = folder?.rows,
            folderCols = folder?.cols,
            folderBackgroundColor = folder?.backgroundColor,
            folderBackgroundOpacity = folder?.backgroundOpacity,
            mapped = mapped.distinct(),
            notDecoded = notDecoded.distinct(),
            keyAudit = keyAudit,
        )
    }

    /** Decoded Nova cellspecs: icon scale, label visibility and label size in sp. */
    data class NovaCells(val scale: Double, val labels: Boolean?, val labelSp: Double?)

    /**
     * Nova stores a cell spec as `scale:labels:labelSp:color:int:font:oneLine:matchDesktop`.
     * A scale of 1.25 is Nova's default 100 %, and 13 sp is the default label size.
     */
    fun parseCells(value: String?): NovaCells? {
        if (value.isNullOrBlank()) return null
        val f = value.split(":")
        if (f.size < 3) return null
        val scale = f[0].trim().toDoubleOrNull() ?: return null
        if (scale !in 0.25..5.0) return null
        val labels = when (f[1].trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
        val labelSp = f[2].trim().toDoubleOrNull()?.takeIf { it in 4.0..48.0 }
        return NovaCells(scale = scale, labels = labels, labelSp = labelSp)
    }

    /**
     * Maps Nova `night_mode` to Lawnchair's launcher theme value: `system`, `dark` or `light`.
     * Nova stores tokens such as `AUTO`, `ALWAYS` and `NEVER`.
     */
    fun resolveNightMode(raw: String?): String? = when (raw?.trim()?.uppercase()) {
        "AUTO", "SYSTEM", "FOLLOW_SYSTEM" -> "system"
        "ALWAYS", "ON", "DARK", "ENABLED", "TRUE" -> "dark"
        "NEVER", "OFF", "LIGHT", "DISABLED", "FALSE" -> "light"
        else -> null
    }

    private fun themeLabel(theme: String): String = when (theme) {
        "dark" -> "dark"
        "light" -> "light"
        else -> "follow system"
    }

    /**
     * Maps Nova `screen_orientation` to Lawnchair's screen rotation switch.
     * Returns true for auto rotation, false for portrait only, and null when the value cannot be
     * applied (Landscape lock).
     */
    fun resolveAllowRotation(raw: String?): Boolean? = when (raw?.trim()?.uppercase()) {
        "AUTO", "UNSPECIFIED", "ROTATE", "DEFAULT" -> true
        "PORTRAIT" -> false
        else -> null
    }

    /** Maps Nova `dock_width_margin` tokens to the Dock side margins level (None to Extra large). */
    fun resolveDockSideMargin(raw: String?): Int? = when (raw?.trim()?.uppercase()) {
        "NONE" -> 0
        "SMALL" -> 1
        "MEDIUM" -> 2
        "LARGE" -> 3
        "XLARGE" -> 4
        else -> null
    }

    /** Maps Nova `desktop_scroll_indicator` to the page indicator style: `dots` or `line`. */
    fun resolvePageIndicatorStyle(raw: String?): String? = when (raw?.trim()?.uppercase()) {
        "DOT", "DOTS" -> "dots"
        "LINE" -> "line"
        else -> null
    }

    private fun styleLabel(style: String): String = if (style == "line") "line" else "dots"

    /** Maps Nova `desktop_width_margin` tokens to Lawnchair's horizontal padding factor. */
    fun resolveMarginFactor(raw: String): Float? = when (raw.trim().uppercase()) {
        "NONE" -> 0f
        "SMALL" -> 0.5f
        "MEDIUM" -> 1f
        "LARGE" -> 1.5f
        "XLARGE" -> 2f
        else -> null
    }

    private fun ratio(value: Double, base: Double, min: Float, max: Float): Float =
        round2((value / base).toFloat().coerceIn(min, max))

    private fun round2(value: Float): Float = Math.round(value * 100f) / 100f

    private fun percent(factor: Float): Int = Math.round(factor * 100f)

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
            action in setOf("GLOBAL_SEARCH", "GOOGLE_SEARCH") || lowerLabel == "google search" -> "\"openSearch\""
            action in setOf("RECENTS", "SHOW_RECENT_APPS") ||
                lowerLabel in setOf("recent apps", "recents") -> "\"recents\""
            action == "SHOW_PREVIEWS" || lowerLabel in setOf("show previews", "desktop previews") ->
                "\"showOverview\""
            action in setOf("NOTIFICATIONS", "EXPAND_STATUS_BAR") || lowerLabel == "expand notifications" ->
                "\"openNotificationdata\""
            action in setOf("QUICK_SETTINGS", "EXPAND_QUICK_SETTINGS") || lowerLabel == "expand quick settings" ->
                "\"openQuickSettings\""
            action in setOf("SCREEN_LOCK", "SCREEN_OFF", "SLEEP") || lowerLabel == "sleep" -> "\"sleep\""
            action in setOf("ASSISTANT", "GOOGLE_ASSISTANT", "VOICE_SEARCH", "ASSIST") ||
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
        // Nova stores -1 for "use the Nova theme default". It is not a white custom colour;
        // keep Slingshot's dark/light default instead of pinning white. An explicit
        // #ffffffff colour token is still kept.
        val rawColor = f[2].trim()
        val color = if (rawColor == "-1") null else parseNovaColor(rawColor)?.takeIf { it != 0 }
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
