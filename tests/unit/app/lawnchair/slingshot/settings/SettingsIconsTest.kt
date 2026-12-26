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
package app.lawnchair.slingshot.settings

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsIconsTest {

    private fun text(path: String) = File(path).readText()

    @Test
    fun `integrations and app rules have their own icons and no settings row uses the placeholder`() {
        val settings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt")
        val areas = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt")
        val uiFiles = File("lawnchair/src/app/lawnchair/slingshot/ui").listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".kt") }
        uiFiles.forEach { file ->
            val source = file.readText()
            assertFalse(
                "${file.name} still uses the grey placeholder icon",
                source.contains("ic_settings_background"),
            )
        }
        assertTrue(areas.contains("R.drawable.ic_integrations"))
        assertTrue(areas.contains("R.drawable.ic_app_rules"))
        assertTrue(settings.contains("R.drawable.ic_integrations"))
        assertTrue(settings.contains("R.drawable.ic_tune"))
        assertTrue(areas.contains("R.drawable.ic_simple_mode"))
        assertFalse(text("lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt").contains("ic_settings_background"))
    }

    @Test
    fun `new icon vectors are real icons and not the square placeholder`() {
        listOf(
            "ic_integrations.xml",
            "ic_app_rules.xml",
            "ic_tune.xml",
            "ic_simple_mode.xml",
            "ic_auto_update.xml",
        ).forEach { name ->
            val file = File("lawnchair/res/drawable/$name")
            assertTrue("Missing drawable $name", file.isFile)
            val source = file.readText()
            assertTrue("$name must declare a 24dp vector", source.contains("android:width=\"24dp\""))
            assertTrue("$name must contain a path", source.contains("<path"))
            assertFalse("$name must not be an aapt gradient placeholder", source.contains("aapt:attr"))
            assertFalse("$name must not be a plain square", source.contains("M0,0h108v108h-108z"))
        }
    }

    @Test
    fun `every setting row type falls back to an icon and integration rows pass one`() {
        val switch = text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/SwitchPreference.kt")
        assertTrue(switch.contains("iconResource: Int? = null"))
        assertTrue(switch.contains("startWidget = { PreferenceIcon(iconResource ?: R.drawable.ic_edit) }"))
        val slider = text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/SliderPreference.kt")
        assertTrue(slider.contains("iconResource: Int? = null"))
        assertTrue(slider.contains("startWidget = { PreferenceIcon(iconResource ?: R.drawable.ic_edit) }"))
        val list = text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/ListPreference.kt")
        assertTrue(list.contains("iconResource: Int? = null"))
        assertTrue(list.contains("startWidget = startWidget ?: { PreferenceIcon(iconResource ?: R.drawable.ic_edit) }"))
        val clickable = text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/ClickablePreference.kt")
        assertTrue(clickable.contains("PreferenceIcon(iconResource ?: R.drawable.ic_edit)"))
        val integrations = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotIntegrationsPreference.kt")
        assertTrue(integrations.contains("iconResource: Int,"))
        assertTrue(integrations.contains("PreferenceIcon(iconResource)"))
        assertTrue(integrations.contains("R.drawable.ic_message"))
        assertTrue(integrations.contains("R.drawable.ic_lightbulb"))
        assertTrue(integrations.contains("R.drawable.ic_smartspace"))
        // Every navigation row in the Slingshot settings screens names its own icon.
        listOf("SlingshotSettings.kt", "SlingshotSettingsAreas.kt").forEach { name ->
            val source = text("lawnchair/src/app/lawnchair/slingshot/ui/$name")
            val calls = Regex("NavigationActionPreference\\(").findAll(source).count()
            val icons = Regex("iconResource\\s*=").findAll(source).count()
            assertTrue("$name: $calls navigation rows need icons, found $icons", icons >= calls)
        }
    }
}
