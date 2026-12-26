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
    fun `settings rows follow the stable 2_0_16 order`() {
        val body = settingsListBody()
        val order = listOf(
            "slingshot_icon_style",
            "slingshot_home_screen",
            "slingshot_page_effects",
            "slingshot_dock",
            "slingshot_app_drawer",
            "slingshot_folders",
            "slingshot_gestures",
            "slingshot_news",
            "slingshot_integrations",
            "slingshot_backup",
            "slingshot_import_nova",
            "slingshot_your_data",
            "slingshot_reset_layout",
            "slingshot_switching_nova",
            "slingshot_oem_gestures",
            "slingshot_simple_mode",
            "slingshot_whats_new",
            "slingshot_check_updates",
            "slingshot_about_entry",
        )
        var lastIndex = -1
        order.forEach { key ->
            // Search only inside a label = stringResource(R.string.<key>) row.
            val needle = "label = stringResource(R.string.$key"
            val index = body.indexOf(needle)
            assertTrue("Row $key not found in SlingshotSettingsList", index >= 0)
            assertTrue("Row $key is out of order", index > lastIndex)
            lastIndex = index
        }
        // Groups are kept: Simple mode group, Integrations, Backup, Help and the main group.
        listOf(
            "slingshot_simple_mode_group",
            "slingshot_integrations",
            "slingshot_backup_restore_heading",
            "slingshot_help_group",
        ).forEach { group -> assertTrue("Missing group $group", body.contains("heading = stringResource(R.string.$group)")) }
        // PerfModePreference stays in the Simple mode group after Simple mode.
        val simple = body.indexOf("R.string.slingshot_simple_mode)")
        val perf = body.indexOf("PerfModePreference()")
        assertTrue(simple >= 0 && perf > simple)
    }

    @Test
    fun `simple mode filtering and settings search still include the new rows`() {
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("R.string.slingshot_news_open_gesture"))
        assertTrue(search.contains("R.string.slingshot_folder_background_color"))
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt").readText()
        assertTrue(settings.contains("SimpleMode.filterSearchEntries"))
        assertTrue(settings.contains("SimpleMode.isEnabled"))
        assertTrue(settings.contains("SlingshotSettingsSearchResults"))
    }
}
