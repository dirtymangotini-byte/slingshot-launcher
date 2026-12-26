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

import androidx.annotation.StringRes
import com.android.launcher3.R

/** One titled paragraph on a help page. */
data class HelpRow(
    @StringRes val title: Int,
    @StringRes val body: Int,
)

/** One group of rows on a help page. */
data class HelpSection(
    @StringRes val heading: Int,
    val rows: List<HelpRow>,
)

/** One plain sentence or paragraph with no title. */
data class HelpLine(@StringRes val text: Int)

/**
 * Plain-word help and privacy content. The screens only render this data, so the same text is
 * easy to test and translate. Every string is a resource in res/values/slingshot_help_strings.xml.
 */
object NovaHelpContent {
    val intro: Int = R.string.slingshot_nova_help_intro
    val imports: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_nova_help_imports_layout_title, R.string.slingshot_nova_help_imports_layout_body),
        HelpRow(R.string.slingshot_nova_help_imports_widgets_title, R.string.slingshot_nova_help_imports_widgets_body),
        HelpRow(R.string.slingshot_nova_help_imports_drawer_title, R.string.slingshot_nova_help_imports_drawer_body),
        HelpRow(R.string.slingshot_nova_help_imports_look_title, R.string.slingshot_nova_help_imports_look_body),
        HelpRow(R.string.slingshot_nova_help_imports_gestures_title, R.string.slingshot_nova_help_imports_gestures_body),
    )
    val doesNotImport: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_nova_help_not_widgets_title, R.string.slingshot_nova_help_not_widgets_body),
        HelpRow(R.string.slingshot_nova_help_not_settings_title, R.string.slingshot_nova_help_not_settings_body),
        HelpRow(R.string.slingshot_nova_help_not_apps_title, R.string.slingshot_nova_help_not_apps_body),
        HelpRow(R.string.slingshot_nova_help_not_files_title, R.string.slingshot_nova_help_not_files_body),
    )
    val manual: List<Int> = listOf(
        R.string.slingshot_nova_help_manual_1,
        R.string.slingshot_nova_help_manual_2,
        R.string.slingshot_nova_help_manual_3,
        R.string.slingshot_nova_help_manual_4,
        R.string.slingshot_nova_help_manual_5,
        R.string.slingshot_nova_help_manual_6,
    )
    val headings: List<Int> = listOf(
        R.string.slingshot_nova_help_imports_heading,
        R.string.slingshot_nova_help_not_heading,
        R.string.slingshot_nova_help_manual_heading,
    )
}

object YourDataContent {
    val intro: Int = R.string.slingshot_data_intro
    val statement: Int = R.string.slingshot_data_statement
    val network: HelpRow = HelpRow(R.string.slingshot_data_network_title, R.string.slingshot_data_network_body)
    val permissions: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_data_contacts_title, R.string.slingshot_data_contacts_body),
        HelpRow(R.string.slingshot_data_files_title, R.string.slingshot_data_files_body),
        HelpRow(R.string.slingshot_data_location_title, R.string.slingshot_data_location_body),
        HelpRow(R.string.slingshot_data_calendar_title, R.string.slingshot_data_calendar_body),
        HelpRow(R.string.slingshot_data_notifications_title, R.string.slingshot_data_notifications_body),
        HelpRow(R.string.slingshot_data_updates_title, R.string.slingshot_data_updates_body),
        HelpRow(R.string.slingshot_data_usage_title, R.string.slingshot_data_usage_body),
        HelpRow(R.string.slingshot_data_storage_title, R.string.slingshot_data_storage_body),
        HelpRow(R.string.slingshot_data_accessibility_title, R.string.slingshot_data_accessibility_body),
        HelpRow(R.string.slingshot_data_system_title, R.string.slingshot_data_system_body),
        HelpRow(R.string.slingshot_data_legacy_title, R.string.slingshot_data_legacy_body),
        HelpRow(R.string.slingshot_data_phone_title, R.string.slingshot_data_phone_body),
    )
    val onPhone: List<Int> = listOf(
        R.string.slingshot_data_onphone_1,
        R.string.slingshot_data_onphone_2,
        R.string.slingshot_data_onphone_3,
        R.string.slingshot_data_onphone_4,
    )
    val services: HelpRow = HelpRow(
        R.string.slingshot_data_services_heading,
        R.string.slingshot_data_services_body,
    )
    val headings: List<Int> = listOf(
        R.string.slingshot_data_network_heading,
        R.string.slingshot_data_permissions_heading,
        R.string.slingshot_data_onphone_heading,
    )
}

object OemGestureContent {
    val intro: Int = R.string.slingshot_oem_intro
    val samsung: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_oem_samsung_home_title, R.string.slingshot_oem_samsung_home_body),
        HelpRow(R.string.slingshot_oem_samsung_back_title, R.string.slingshot_oem_samsung_back_body),
        HelpRow(R.string.slingshot_oem_samsung_recent_title, R.string.slingshot_oem_samsung_recent_body),
        HelpRow(R.string.slingshot_oem_samsung_limit_title, R.string.slingshot_oem_samsung_limit_body),
    )
    val oneplus: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_oem_oneplus_home_title, R.string.slingshot_oem_oneplus_home_body),
        HelpRow(R.string.slingshot_oem_oneplus_back_title, R.string.slingshot_oem_oneplus_back_body),
        HelpRow(R.string.slingshot_oem_oneplus_recent_title, R.string.slingshot_oem_oneplus_recent_body),
        HelpRow(R.string.slingshot_oem_oneplus_limit_body, R.string.slingshot_oem_oneplus_limit_body),
    )
    val xiaomi: List<HelpRow> = listOf(
        HelpRow(R.string.slingshot_oem_xiaomi_home_title, R.string.slingshot_oem_xiaomi_home_body),
        HelpRow(R.string.slingshot_oem_xiaomi_back_title, R.string.slingshot_oem_xiaomi_back_body),
        HelpRow(R.string.slingshot_oem_xiaomi_recent_title, R.string.slingshot_oem_xiaomi_recent_body),
        HelpRow(R.string.slingshot_oem_xiaomi_limit_body, R.string.slingshot_oem_xiaomi_limit_body),
    )
    val headings: List<Int> = listOf(
        R.string.slingshot_oem_samsung_heading,
        R.string.slingshot_oem_oneplus_heading,
        R.string.slingshot_oem_xiaomi_heading,
        R.string.slingshot_oem_general_heading,
    )
    val general: Int = R.string.slingshot_oem_general_body
}
