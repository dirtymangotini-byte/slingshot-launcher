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

import androidx.annotation.StringRes
import com.android.launcher3.R

/** The settings screen a search result opens. */
enum class SettingDestination {
    HOME_SCREEN,
    APP_DRAWER,
    FOLDERS,
    DOCK,
    DOCK_SEARCH,
    ICON_STYLE,
    GESTURES,
    PAGE_EFFECTS,
    NEWS,
    INTEGRATIONS,
    CATEGORIES,
    BACKUP,
    NOVA_IMPORT,
    SIMPLE_MODE,
    NOVA_HELP,
    YOUR_DATA,
    OEM_GESTURES,
    PERF_MODE,
    WHATS_NEW,
    UPDATE,
    FEEDBACK,
    ABOUT,
    EXTRAS,
}

/** One searchable setting with the text and the screen that are shown for it. */
data class SearchableSetting(
    val title: String,
    val description: String,
    val group: String,
    val destination: SettingDestination,
)

/** A registry row: string resources until it is shown, so it can be translated and tested. */
data class SearchEntryRes(
    @StringRes val title: Int,
    @StringRes val description: Int?,
    @StringRes val group: Int,
    val destination: SettingDestination,
    /** Advanced rows are hidden from search while Simple mode is on. */
    val advanced: Boolean = false,
)

/**
 * Every setting of the Slingshot settings screens. [filterSettings] matches a query against the
 * title and the description, and each result keeps the group (screen name) it belongs to.
 */
object SlingshotSearchRegistry {

    // Not const: AGP's compile-time R class has value 0, and a const val would inline that 0.
    // Plain values load the real resource id from the runtime R class.
    private val HOME = R.string.slingshot_home_screen
    private val DRAWER = R.string.slingshot_app_drawer
    private val FOLDERS = R.string.slingshot_folders
    private val DOCK = R.string.slingshot_dock
    private val ICONS = R.string.slingshot_icon_style
    private val GESTURES = R.string.slingshot_gestures
    private val EFFECTS = R.string.slingshot_page_effects
    private val NEWS = R.string.slingshot_news
    private val INTEGRATIONS = R.string.slingshot_integrations
    private val BACKUP = R.string.slingshot_backup_restore_heading
    private val SLINGSHOT = R.string.slingshot_settings_label
    private val EXTRAS = R.string.slingshot_area_extras

    private fun entry(
        @StringRes title: Int,
        @StringRes description: Int? = null,
        @StringRes group: Int,
        destination: SettingDestination,
        advanced: Boolean = false,
    ) = SearchEntryRes(title, description, group, destination, advanced)

    val entries: List<SearchEntryRes> = listOf(
        // Home screen
        entry(R.string.slingshot_search_bar_position, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_subgrid, R.string.slingshot_subgrid_desc, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_free_placement, R.string.slingshot_free_placement_desc, HOME, SettingDestination.HOME_SCREEN, advanced = true),
        entry(R.string.slingshot_free_guides, R.string.slingshot_free_guides_desc, HOME, SettingDestination.HOME_SCREEN, advanced = true),
        entry(R.string.slingshot_free_resize_action, null, HOME, SettingDestination.HOME_SCREEN, advanced = true),
        entry(R.string.auto_add_shortcuts_label, R.string.home_screen_locked, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.gesture_double_tap, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.infinite_scrolling_label, R.string.infinite_scrolling_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.pan_to_move_icon_label, R.string.pan_to_move_icon_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.pan_to_move_sensitivity_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.app_closing_animation, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.wallpaper_scrolling_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.wallpaper_depth_effect_label, R.string.wallpaper_depth_effect_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.show_sys_ui_scrim, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.home_screen_rotation_label, R.string.home_screen_rotation_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.home_screen_grid, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.horizontal_padding_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.vertical_padding_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.home_screen_lock, R.string.home_screen_lock_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.show_status_bar, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.dark_status_bar_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.status_bar_clock_label, R.string.status_bar_clock_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.force_rounded_widgets, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.allow_widget_overlap, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.widget_unlimited_size_label, R.string.widget_unlimited_size_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.force_widget_resize_label, R.string.force_widget_resize_description, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.widget_padding_label, null, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_stack_haptics, R.string.slingshot_stack_haptics_desc, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_popup_widget, R.string.slingshot_popup_widget_desc, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_stack_drag_widget_title, R.string.slingshot_stack_drag_widget_desc, HOME, SettingDestination.HOME_SCREEN),
        entry(R.string.slingshot_stack_drag_group_title, R.string.slingshot_stack_drag_group_desc, HOME, SettingDestination.HOME_SCREEN),

        // App drawer
        entry(R.string.hidden_apps_label, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.suggestion_pref_screen_title, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_show_most_used, R.string.slingshot_show_most_used_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_most_used_count, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_show_predicted, R.string.slingshot_show_predicted_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_predicted_count, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_usage_location, R.string.slingshot_usage_location_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_reset_usage, R.string.slingshot_reset_usage_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_prediction_data_title, R.string.slingshot_prediction_data_desc, DRAWER, SettingDestination.APP_DRAWER, advanced = true),
        entry(R.string.slingshot_prediction_predictions_search, R.string.slingshot_prediction_predictions_search_desc, DRAWER, SettingDestination.APP_DRAWER, advanced = true),
        entry(R.string.slingshot_app_rules_title, R.string.slingshot_app_rules_desc, DRAWER, SettingDestination.APP_DRAWER, advanced = true),
        entry(R.string.slingshot_app_rule_never_suggest, R.string.slingshot_app_rule_never_suggest_desc, DRAWER, SettingDestination.APP_DRAWER, advanced = true),
        entry(R.string.slingshot_app_rule_always_show, R.string.slingshot_app_rule_always_show_desc, DRAWER, SettingDestination.APP_DRAWER, advanced = true),
        entry(R.string.background_opacity, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.work_profile_tab_container_background_label, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.pref_all_apps_search_bar_background, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.app_drawer_columns, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_drawer_rows, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_drawer_folders_first, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.app_drawer_indent_label, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.top_padding_label, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.pref_all_apps_remember_position_title, R.string.pref_all_apps_remember_position_description, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.pref_all_apps_show_scrollbar_title, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_categories_on, R.string.slingshot_categories_on_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_grouping, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_category_sort, R.string.slingshot_category_sort_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_edit_categories, R.string.slingshot_edit_categories_desc, DRAWER, SettingDestination.CATEGORIES),
        entry(R.string.slingshot_flower_grid, R.string.slingshot_flower_grid_desc, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_flower_rows, null, DRAWER, SettingDestination.APP_DRAWER),
        entry(R.string.slingshot_letter_index_title, R.string.slingshot_letter_index_desc, DRAWER, SettingDestination.APP_DRAWER),

        // Folders
        entry(R.string.slingshot_folder_style, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.slingshot_folder_swipe_title, R.string.slingshot_folder_swipe_desc, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.folder_shape_label, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.slingshot_folder_background_color, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.folder_preview_bg_opacity_label, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.folder_bg_opacity_label, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.max_folder_columns, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.max_folder_rows, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.show_labels, null, FOLDERS, SettingDestination.FOLDERS),
        entry(R.string.label_size, null, FOLDERS, SettingDestination.FOLDERS),

        // Dock
        entry(R.string.show_hotseat_title, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_background, null, DOCK, SettingDestination.DOCK),
        entry(R.string.show_labels, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_corner_radius, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_alpha, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_horizontal_inset_left, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_horizontal_inset_right, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_vertical_inset_top, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bg_vertical_inset_bottom, null, DOCK, SettingDestination.DOCK),
        entry(R.string.dock_icons, null, DOCK, SettingDestination.DOCK),
        entry(R.string.dock_rows, null, DOCK, SettingDestination.DOCK),
        entry(R.string.dock_pages, null, DOCK, SettingDestination.DOCK),
        entry(R.string.hotseat_bottom_space_label, null, DOCK, SettingDestination.DOCK),
        entry(R.string.page_indicator_height, null, DOCK, SettingDestination.DOCK),
        entry(R.string.slingshot_page_indicator_style, null, DOCK, SettingDestination.DOCK),
        entry(R.string.slingshot_dock_side_margins, null, DOCK, SettingDestination.DOCK),

        // Dock search bar
        entry(R.string.slingshot_dock_search_title, R.string.slingshot_dock_search_row_desc, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_dock_search_sources, R.string.slingshot_dock_search_privacy, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_dock_search_provider, null, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_dock_search_legacy, R.string.slingshot_dock_search_legacy_desc, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_search_actions_group, R.string.slingshot_search_actions_group_desc, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_search_action_messages_title, R.string.slingshot_search_action_messages_desc, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_search_action_music_title, R.string.slingshot_search_action_music_desc, DOCK, SettingDestination.DOCK_SEARCH),
        entry(R.string.slingshot_search_action_call_title, R.string.slingshot_search_action_call_desc, DOCK, SettingDestination.DOCK_SEARCH),

        // Icon style
        entry(R.string.color_style_label, null, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_icon_theme, R.string.slingshot_icon_theme_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.icon_shape_label, R.string.slingshot_icon_shape_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.themed_icon_title, R.string.slingshot_themed_icons_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_adaptive_icons, R.string.slingshot_adaptive_icons_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_pure_black_title, R.string.slingshot_pure_black_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_dark_schedule_title, R.string.slingshot_dark_schedule_desc, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_icon_size, null, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_label, null, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.slingshot_label_size, null, ICONS, SettingDestination.ICON_STYLE),
        entry(R.string.twoline_label, null, ICONS, SettingDestination.ICON_STYLE),

        // Gestures and inputs
        entry(R.string.slingshot_ultra_immersive_title, R.string.slingshot_ultra_immersive_desc, GESTURES, SettingDestination.GESTURES),
        entry(R.string.slingshot_face_down_title, R.string.slingshot_face_down_desc, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_double_tap, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_swipe_up, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_swipe_down, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_two_finger_swipe_up, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_two_finger_swipe_down, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_pinch_in, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_pinch_out, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_rotate, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_left_edge_swipe, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_right_edge_swipe, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.side_drawer_label, R.string.side_drawer_settings_description, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_home_tap, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.gesture_back_tap, null, GESTURES, SettingDestination.GESTURES),
        entry(R.string.sleep_mode_label, null, GESTURES, SettingDestination.GESTURES),

        // Page effects
        entry(R.string.slingshot_home_effect, null, EFFECTS, SettingDestination.PAGE_EFFECTS),
        entry(R.string.slingshot_drawer_effect, null, EFFECTS, SettingDestination.PAGE_EFFECTS, advanced = true),

        // News panel
        entry(R.string.slingshot_news_open, R.string.slingshot_news_open_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_show, R.string.slingshot_news_show_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_open_gesture, R.string.slingshot_news_open_gesture_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_sources, R.string.slingshot_news_sources_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_add_source, R.string.slingshot_news_add_source_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_add_custom_source, R.string.slingshot_news_add_custom_source_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_refresh_interval, R.string.slingshot_news_refresh_interval_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_clear_cache, null, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_reading_mode, R.string.slingshot_news_reading_mode_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_open_stories_in_slingshot, R.string.slingshot_news_open_stories_in_slingshot_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_clear_article_text, R.string.slingshot_news_clear_article_text_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.slingshot_news_reader_font_size, R.string.slingshot_news_reader_font_size_desc, NEWS, SettingDestination.NEWS),
        entry(R.string.gesture_handler_open_news, null, GESTURES, SettingDestination.GESTURES),

        // Integrations
        entry(R.string.slingshot_integrations_messages, R.string.slingshot_integrations_messages_why, INTEGRATIONS, SettingDestination.INTEGRATIONS, advanced = true),
        entry(R.string.slingshot_integrations_smarthome, R.string.slingshot_integrations_smarthome_why, INTEGRATIONS, SettingDestination.INTEGRATIONS, advanced = true),
        entry(R.string.slingshot_integrations_livecards, R.string.slingshot_integrations_livecards_why, INTEGRATIONS, SettingDestination.INTEGRATIONS, advanced = true),

        // Backup and restore
        entry(R.string.slingshot_backup, R.string.slingshot_backup_desc, BACKUP, SettingDestination.BACKUP),
        entry(R.string.slingshot_backup_create, R.string.slingshot_backup_create_desc, BACKUP, SettingDestination.BACKUP),
        entry(R.string.slingshot_backup_restore, R.string.slingshot_backup_restore_desc, BACKUP, SettingDestination.BACKUP),
        entry(R.string.slingshot_import_nova, R.string.slingshot_import_nova_desc, BACKUP, SettingDestination.NOVA_IMPORT),

        // Simple mode, performance and help
        entry(R.string.slingshot_simple_mode, R.string.slingshot_simple_mode_desc, SLINGSHOT, SettingDestination.SIMPLE_MODE),
        entry(R.string.slingshot_perf_mode, null, SLINGSHOT, SettingDestination.PERF_MODE),
        entry(R.string.slingshot_switching_nova, R.string.slingshot_switching_nova_desc, SLINGSHOT, SettingDestination.NOVA_HELP),
        entry(R.string.slingshot_oem_gestures, R.string.slingshot_oem_gestures_desc, SLINGSHOT, SettingDestination.OEM_GESTURES),
        entry(R.string.slingshot_your_data, R.string.slingshot_your_data_desc, SLINGSHOT, SettingDestination.YOUR_DATA),

        // About and updates
        entry(R.string.slingshot_feedback_title, R.string.slingshot_feedback_desc, SLINGSHOT, SettingDestination.FEEDBACK),
        entry(R.string.slingshot_whats_new, R.string.slingshot_whats_new_desc, SLINGSHOT, SettingDestination.WHATS_NEW),
        entry(R.string.slingshot_check_updates, R.string.slingshot_check_updates_desc, SLINGSHOT, SettingDestination.UPDATE),
        entry(R.string.slingshot_about_entry, R.string.slingshot_about_entry_desc, SLINGSHOT, SettingDestination.ABOUT),
        entry(R.string.slingshot_about_credit, R.string.slingshot_about_credit_desc, SLINGSHOT, SettingDestination.ABOUT),
        // Slingshot extras (2.0.33)
        entry(R.string.slingshot_area_extras, R.string.slingshot_extras_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_notification_preview, R.string.slingshot_extras_notification_preview_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_search_history, R.string.slingshot_extras_search_history_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_search_chips, R.string.slingshot_extras_search_chips_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_now_page, R.string.slingshot_extras_now_page_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_theme_import, R.string.slingshot_extras_theme_import_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),
        entry(R.string.slingshot_extras_stickers, R.string.slingshot_extras_stickers_desc, EXTRAS, SettingDestination.EXTRAS, advanced = true),

    )
}

/**
 * Turns registry rows into strings for the search results. A row whose title or group resource is
 * 0 or cannot be resolved is skipped, and a bad description becomes empty. [resolve] is never
 * called with resource id 0, so one bad entry cannot crash the settings screen.
 */
fun buildSearchableSettings(
    entries: List<SearchEntryRes>,
    resolve: (Int) -> String?,
): List<SearchableSetting> {
    fun resolveId(id: Int): String? {
        if (id == 0) return null
        return runCatching { resolve(id) }.getOrNull()?.takeIf { it.isNotBlank() }
    }
    return entries.mapNotNull { entry ->
        val title = resolveId(entry.title) ?: return@mapNotNull null
        val group = resolveId(entry.group) ?: return@mapNotNull null
        val description = entry.description?.let { resolveId(it) }.orEmpty()
        SearchableSetting(
            title = title,
            description = description,
            group = group,
            destination = entry.destination,
        )
    }
}

/**
 * Filters settings by a query. Each word in the query must appear in the title or the
 * description (case-insensitive). A blank query returns an empty list; the settings screen then
 * shows its normal list.
 */
fun filterSettings(all: List<SearchableSetting>, query: String): List<SearchableSetting> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return all.filter { setting ->
        val title = setting.title.lowercase()
        val description = setting.description.lowercase()
        words.all { word -> word in title || word in description }
    }
}
