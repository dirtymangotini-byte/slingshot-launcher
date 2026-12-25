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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingshotResetLayoutTest {

    private val allKeys = SlingshotResetLayout.DATASTORE_KEYS + SlingshotResetLayout.LEGACY_KEYS

    @Test
    fun `reset covers pages grid dock sizes folders stacks and groups`() {
        val required = listOf(
            "pref_workspaceColumns",
            "pref_workspaceRows",
            "pref_hotseatColumns",
            "pref_folderRows",
            "home_icon_size_factor",
            "home_icon_label_size_factor",
            "folder_columns",
            "hotseat_mode",
            "hotseat_bg_color",
        )
        required.forEach { key ->
            assertTrue("$key must be reset", key in allKeys)
        }
        assertTrue("favorites" in SlingshotResetLayout.LAYOUT_TABLES)
        assertTrue("workspaceScreens" in SlingshotResetLayout.LAYOUT_TABLES)
        assertTrue("icon_groups" in SlingshotResetLayout.LAYOUT_TABLES)
        assertTrue("icon_group_apps" in SlingshotResetLayout.LAYOUT_TABLES)
        assertTrue("widget_stack_pages" in SlingshotResetLayout.LAYOUT_TABLES)
    }

    @Test
    fun `reset keeps backups import export news style gestures and search`() {
        val kept = listOf(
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
        kept.forEach { key ->
            assertFalse("$key must be kept", key in allKeys)
        }
        kept.forEach { key ->
            assertTrue("$key must be named in the kept examples", key in SlingshotResetLayout.KEPT_PREFERENCE_EXAMPLES)
        }
        assertTrue(SlingshotResetLayout.KEPT_PREFERENCE_EXAMPLES.none { it in allKeys })
    }

    @Test
    fun `confirm dialog names what is removed and what is kept`() {
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        val removed = strings.substringAfter("name=\"slingshot_reset_layout_removed\">").substringBefore("<")
        val kept = strings.substringAfter("name=\"slingshot_reset_layout_kept\">").substringBefore("<")
        listOf("home screen", "dock", "folders", "icon groups", "widget stacks").forEach {
            assertTrue("removed text should name $it", removed.contains(it))
        }
        listOf("backups", "installed apps", "import and export", "unrelated settings").forEach {
            assertTrue("kept text should name $it", kept.contains(it))
        }
    }
}
