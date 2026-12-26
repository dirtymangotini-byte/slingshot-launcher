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
package app.lawnchair.slingshot.integrations

import app.lawnchair.slingshot.ui.SettingDestination
import app.lawnchair.slingshot.ui.SlingshotSearchRegistry
import app.lawnchair.slingshot.ui.buildSearchableSettings
import app.lawnchair.slingshot.ui.filterSettings
import com.android.launcher3.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntegrationsSettingsTest {

    private val strings: Map<Int, String> = mapOf(
        R.string.slingshot_integrations to "Integrations",
        R.string.slingshot_integrations_messages to "Messages",
        R.string.slingshot_integrations_messages_why to "Shows unread conversations from messaging notifications.",
        R.string.slingshot_integrations_smarthome to "Smart home",
        R.string.slingshot_integrations_smarthome_why to "Shows installed Android Home controls apps and opens the system panel.",
        R.string.slingshot_integrations_livecards to "Live cards",
        R.string.slingshot_integrations_livecards_why to "Shows now playing, calendar, battery and the next alarm.",
    )

    @Test
    fun `integrations entries are in settings search under the Integrations group`() {
        val entries = buildSearchableSettings(SlingshotSearchRegistry.entries) { id -> strings[id] }
        val integrations = entries.filter { it.destination == SettingDestination.INTEGRATIONS }
        assertEquals(3, integrations.size)
        assertEquals(listOf("Messages", "Smart home", "Live cards"), integrations.map { it.title })
        assertTrue(integrations.all { it.group == "Integrations" })
        assertTrue(integrations.all { it.description.isNotBlank() })
        assertEquals(listOf("Smart home"), filterSettings(entries, "smart home").map { it.title })
        assertEquals(listOf("Messages"), filterSettings(entries, "unread conversations").map { it.title })
        assertEquals(1, filterSettings(entries, "next alarm").size)
    }

    @Test
    fun `settings screen shows off switches, permission status, system buttons and your data note`() {
        val source = File(
            "lawnchair/src/app/lawnchair/slingshot/ui/SlingshotIntegrationsPreference.kt",
        ).readText()
        listOf(
            "slingshot_integrations_messages",
            "slingshot_integrations_smarthome",
            "slingshot_integrations_livecards",
            "slingshot_integrations_your_data",
            "slingshot_integrations_status_notification_granted",
            "slingshot_integrations_status_notification_missing",
            "slingshot_integrations_status_calendar_granted",
            "slingshot_integrations_status_calendar_missing",
            "slingshot_integrations_access_notification",
            "slingshot_integrations_access_home",
            "slingshot_integrations_access_calendar",
            "slingshot_integrations_muted_apps",
        ).forEach { name -> assertTrue("Missing $name", source.contains(name)) }
        assertTrue(source.contains("IntegrationPrefs.setMessagesEnabled"))
        assertTrue(source.contains("IntegrationPrefs.setSmartHomeEnabled"))
        assertTrue(source.contains("IntegrationPrefs.setLiveCardsEnabled"))
        assertTrue(source.contains("IntegrationPrefs.openNotificationAccess"))
        assertTrue(source.contains("SmartHomeSystem.openHomeControls"))
        assertTrue(source.contains("RequestPermission()"))
    }

    @Test
    fun `messages integration never writes notification text to preferences or backups`() {
        val prefs = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/Integrations.kt",
        ).readText()
        listOf("slingshot_messages", "conversationName", "snippet", "notification.text").forEach {
            assertFalse("Prefs must not store $it", prefs.contains(it))
        }
        val listener = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesListenerService.kt",
        ).readText()
        assertTrue(listener.contains("MessageStore.onPosted"))
        val store = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        assertFalse("MessageStore must be memory only", store.contains("getSharedPreferences"))
        assertFalse("MessageStore must not write files", store.contains("FileOutputStream"))
    }
}
