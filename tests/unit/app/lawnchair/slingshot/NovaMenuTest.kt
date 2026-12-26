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
package app.lawnchair.slingshot

import app.lawnchair.ui.popup.LauncherOptionsPopup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the Nova-style default home screen menu order and its optional rows. */
class NovaMenuTest {

    private fun shownIds() = LauncherOptionsPopup.DEFAULT_ORDER
        .filter { it.isEnabled && it.identifier != "carousel" }
        .map { it.identifier }

    @Test
    fun `home menu shows Nova items in order`() {
        assertEquals(
            listOf(
                "wallpaper",
                "widgets",
                "icon_group",
                "home_settings",
                "settings_shortcut",
                "message_shortcut",
                "add_page",
                "edit_mode",
            ),
            shownIds(),
        )
    }

    @Test
    fun `internal carousel flag stays enabled for Slingshot popup`() {
        val carousel = LauncherOptionsPopup.DEFAULT_ORDER.first { it.identifier == "carousel" }
        assertTrue(carousel.isEnabled)
    }

    @Test
    fun `extras are off by default`() {
        val off = LauncherOptionsPopup.DEFAULT_ORDER.filter { !it.isEnabled }.map { it.identifier }
        assertEquals(listOf("lock", "all_apps", "sys_settings", "default_page"), off)
        assertFalse("add_page" in off)
    }
}
