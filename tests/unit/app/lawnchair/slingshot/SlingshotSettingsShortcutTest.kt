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

import app.lawnchair.slingshot.home.SlingshotSettingsShortcut
import app.lawnchair.ui.popup.LauncherOptionsPopup
import com.android.launcher3.LauncherSettings.Favorites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingshotSettingsShortcutTest {

    @Test
    fun `shortcut item uses the legacy shortcut type that backup keeps`() {
        assertEquals(Favorites.ITEM_TYPE_SHORTCUT, SlingshotSettingsShortcut.ITEM_TYPE)
        assertEquals("lawnchair://settings/slingshot", SlingshotSettingsShortcut.URI)
    }

    @Test
    fun `home menu has a settings shortcut option enabled by default`() {
        val item = LauncherOptionsPopup.DEFAULT_ORDER.firstOrNull { it.identifier == "settings_shortcut" }
        assertTrue("settings_shortcut must be in the home menu", item != null)
        assertTrue(item!!.isEnabled)
        val metadata = LauncherOptionsPopup.getMetadataForOption("settings_shortcut")
        assertEquals(com.android.launcher3.R.string.slingshot_settings_shortcut_option, metadata.label)
    }
}
