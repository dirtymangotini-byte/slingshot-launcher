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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsOrderTest {

    private fun settingsListBody(): String {
        val source = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt").readText()
        val start = source.indexOf("fun ColumnScope.SlingshotSettingsList")
        assertTrue("SlingshotSettingsList not found", start >= 0)
        val end = source.indexOf("/** Search results grouped", start)
        return if (end > start) source.substring(start, end) else source.substring(start)
    }

    @Test
    fun `main settings page has one short row per area in the stable order`() {
        val body = settingsListBody()
        val order = listOf(
            "slingshot_area_appearance",
            "slingshot_area_dock_drawer",
            "slingshot_area_folders",
            "slingshot_area_widgets",
            "slingshot_area_gestures",
            "slingshot_area_integrations",
            "slingshot_area_backup",
            "slingshot_area_advanced",
            "slingshot_area_about",
        )
        var lastIndex = -1
        order.forEach { key ->
            val needle = "label = stringResource(R.string.$key"
            val index = body.indexOf(needle)
            assertTrue("Area row $key not found in SlingshotSettingsList", index >= 0)
            assertTrue("Area row $key is out of order", index > lastIndex)
            lastIndex = index
        }
        // The old long list rows must not be on the main page any more.
        listOf(
            "slingshot_icon_style",
            "slingshot_home_screen",
            "slingshot_dock",
            "slingshot_app_drawer",
            "slingshot_integrations",
            "slingshot_backup",
            "slingshot_import_nova",
            "slingshot_your_data",
            "slingshot_reset_layout",
            "slingshot_switching_nova",
            "slingshot_simple_mode",
            "slingshot_whats_new",
            "slingshot_check_updates",
            "slingshot_about_entry",
        ).forEach { key ->
            assertTrue("Old long row $key is still on the main page", !body.contains("label = stringResource(R.string.$key"))
        }
        // 2.0.27: News is no longer its own row on the main page. Its row and summary line
        // now live inside the Integrations and predictions area.
        assertFalse("Old News row is still on the main page", body.contains("label = stringResource(R.string.slingshot_area_news"))
        val areas = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        assertTrue(areas.contains("R.string.slingshot_area_news_summary"))
        assertTrue(areas.contains("destination = SlingshotNewsRoute"))
        assertTrue(areas.contains("SlingshotNews as SlingshotNewsRoute"))
        // Search and dynamic summaries stay on the main page.
        assertTrue(body.contains("SlingshotSettingsSearchResults"))
        assertTrue(body.contains("slingshot_area_appearance_summary"))
        assertTrue(body.contains("slingshot_area_gestures_summary"))
        assertTrue(body.contains("slingshot_area_advanced_summary"))
        assertTrue(body.contains("slingshot_area_about_summary"))
    }

    @Test
    fun `area sub-screens keep all old rows in the old order and hide debug in release`() {
        val areas = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        val order = listOf(
            "slingshot_icon_style",
            "slingshot_home_screen",
            "slingshot_page_effects",
            "slingshot_dock",
            "slingshot_app_drawer",
            "slingshot_dock_search_title",
            "slingshot_categories_heading",
            "slingshot_area_widgets_options",
            "slingshot_area_news",
            "slingshot_integrations",
            "slingshot_message_centre",
            "slingshot_prediction_data_link",
            "slingshot_app_rules_title",
            "slingshot_backup",
            "slingshot_import_nova",
            "slingshot_your_data",
            "slingshot_reset_layout",
            "slingshot_switching_nova",
            "slingshot_oem_gestures",
            "slingshot_simple_mode",
            "PerfModePreference()",
            "slingshot_about_entry",
            "slingshot_whats_new",
            "slingshot_check_updates",
        )
        var lastIndex = -1
        order.forEach { key ->
            val needle = if (key == "PerfModePreference()") key else "R.string.$key"
            val index = areas.indexOf(needle)
            assertTrue("Area row $key not found", index >= 0)
            assertTrue("Area row $key is out of order", index > lastIndex)
            lastIndex = index
        }
        // Groups remain, and the debug section only exists inside BuildConfig.DEBUG.
        listOf(
            "slingshot_help_group",
            "slingshot_simple_mode_group",
            "slingshot_debug_section",
        ).forEach { group -> assertTrue("Missing group $group", areas.contains("heading = stringResource(R.string.$group)")) }
        val debugIndex = areas.indexOf("if (BuildConfig.DEBUG)")
        val debugPrefIndex = areas.indexOf("DebugCrashUploadPreference()")
        assertTrue("Debug UI is not guarded by BuildConfig.DEBUG", debugIndex >= 0 && debugPrefIndex > debugIndex)
        assertTrue(areas.contains("DebugCrashUploadPreference()"))
        assertTrue(areas.contains("SlingshotPerfDebugRow()"))

        val routes = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceRoutes.kt").readText()
        listOf(
            "SlingshotAppearanceArea",
            "SlingshotDockDrawerArea",
            "SlingshotWidgetsArea",
            "SlingshotIntegrationsArea",
            "SlingshotBackupArea",
            "SlingshotAdvancedArea",
            "SlingshotAboutArea",
        ).forEach { route ->
            assertTrue("Missing area route $route", routes.contains("data object $route"))
        }
    }

    @Test
    fun `simple mode filtering and settings search still include all rows`() {
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("R.string.slingshot_news_open_gesture"))
        assertTrue(search.contains("R.string.slingshot_folder_background_color"))
        assertTrue(search.contains("R.string.slingshot_your_data"))
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt").readText()
        assertTrue(settings.contains("SimpleMode.filterSearchEntries"))
        assertTrue(settings.contains("SimpleMode.isEnabled"))
        assertTrue(settings.contains("SlingshotSettingsSearchResults"))
        assertEquals(9, Regex("label = stringResource\\(R\\.string\\.slingshot_area_").findAll(settingsListBody()).count())
    }
}
