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
package app.lawnchair.slingshot.integrations.smarthome

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartHomeTest {

    private val providers = listOf(
        HomeControlApp("com.google.android.apps.home", "Google Home"),
        HomeControlApp("com.samsung.android.oneconnect", "SmartThings"),
        HomeControlApp("com.philips.lighting.hue2", "Hue"),
        HomeControlApp("com.example.extra", "Extra Controls"),
    )

    @Test
    fun `android 10 and lower gets the not available fallback row`() {
        val state = SmartHomeLogic.cardState(29, providers)
        assertFalse(state.available)
        assertTrue(state.apps.isEmpty())
        assertEquals("Not available on this Android version", state.message)
        assertFalse(SmartHomeLogic.available(29))
        assertEquals(
            "Not available on this Android version",
            SmartHomeLogic.settingsStatus(29, providers.size),
        )
    }

    @Test
    fun `android 11 and higher maps providers to card rows sorted and capped`() {
        assertTrue(SmartHomeLogic.available(30))
        val state = SmartHomeLogic.cardState(30, providers)
        assertTrue(state.available)
        assertEquals(listOf("Extra Controls", "Google Home", "Hue"), state.apps.map { it.label })
        assertEquals("Open home controls", state.buttonLabel)
        assertEquals("Extra Controls, Google Home, Hue", state.message)
    }

    @Test
    fun `duplicate provider packages are counted once`() {
        val state = SmartHomeLogic.cardState(
            35,
            listOf(
                HomeControlApp("com.google.android.apps.home", "Google Home"),
                HomeControlApp("com.google.android.apps.home", "Google Home"),
            ),
        )
        assertEquals(1, state.apps.size)
        assertEquals("Home controls available · 1 control app found", SmartHomeLogic.settingsStatus(35, 1))
    }

    @Test
    fun `no installed provider apps shows the empty hint`() {
        val state = SmartHomeLogic.cardState(35, emptyList())
        assertTrue(state.available)
        assertTrue(state.apps.isEmpty())
        assertEquals("No home control apps found", state.message)
        assertEquals(
            "Home controls available · no control apps found",
            SmartHomeLogic.settingsStatus(35, 0),
        )
    }

    @Test
    fun `smart home uses the system panel and does not claim hidden controls access`() {
        val source = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/smarthome/SmartHome.kt",
        ).readText()
        assertTrue(source.contains("android.service.controls.ControlsProviderService"))
        assertTrue(source.contains("android.settings.ACTION_DEVICE_CONTROLS_SETTINGS"))
        assertFalse(
            "Must not use the hidden system-only manager",
            source.contains("import android.service.controls.ControlsProviderManager") ||
                source.contains("getSystemService(ControlsProviderManager"),
        )
        assertTrue(source.contains("system-only"))
    }
}
