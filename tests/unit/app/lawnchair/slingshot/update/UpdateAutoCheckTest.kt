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
package app.lawnchair.slingshot.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateAutoCheckTest {

    private fun text(path: String) = File(path).readText()

    @Test
    fun `auto check choices are off daily weekly monthly with off as default`() {
        assertEquals(
            listOf("off", "daily", "weekly", "monthly"),
            UpdateCheckInterval.entries.map { it.key },
        )
        assertEquals(UpdateCheckInterval.OFF, UpdateCheckInterval.fromKey(null))
        assertEquals(UpdateCheckInterval.OFF, UpdateCheckInterval.fromKey("unknown"))
        assertEquals(UpdateCheckInterval.DAILY, UpdateCheckInterval.fromKey("daily"))
        assertEquals(UpdateCheckInterval.WEEKLY, UpdateCheckInterval.fromKey("weekly"))
        assertEquals(UpdateCheckInterval.MONTHLY, UpdateCheckInterval.fromKey("monthly"))
        assertEquals(0L, UpdateCheckInterval.OFF.intervalMs)
        assertEquals(1L * 24 * 60 * 60 * 1000, UpdateCheckInterval.DAILY.intervalMs)
        assertEquals(7L * 24 * 60 * 60 * 1000, UpdateCheckInterval.WEEKLY.intervalMs)
        assertEquals(30L * 24 * 60 * 60 * 1000, UpdateCheckInterval.MONTHLY.intervalMs)
        val auto = text("lawnchair/src/app/lawnchair/slingshot/update/UpdateAutoCheck.kt")
        assertTrue(auto.contains("getString(KEY_INTERVAL, UpdateCheckInterval.OFF.key)"))
        assertEquals(UpdateCheckInterval.OFF, UpdateCheckInterval.fromKey("off"))
    }

    @Test
    fun `auto check uses one inexact repeating alarm and never downloads or installs`() {
        val auto = text("lawnchair/src/app/lawnchair/slingshot/update/UpdateAutoCheck.kt")
        assertTrue(auto.contains("setInexactRepeating("))
        assertTrue(auto.contains("AlarmManager.ELAPSED_REALTIME"))
        assertTrue(auto.contains("manager.cancel(pending)"))
        assertTrue(auto.contains("SlingshotUpdater.checkCached(app, force = true)"))
        assertFalse(auto.contains("SlingshotUpdater.download("))
        assertFalse(auto.contains("SlingshotUpdater.install("))
        assertFalse(auto.contains("postDelayed"))
        assertFalse(auto.contains("while ("))
        // The check result goes into the same cache the 2.0.28 settings banner reads.
        assertTrue(auto.contains("slingshot-update"))
        assertTrue(auto.contains("PreferenceActivity::class.java.name"))
        assertTrue(auto.contains("UpdateCheckNotifier"))
        assertTrue(auto.contains("slingshot_update_notification_text"))
        // The boot receiver re-arms the alarm after a reboot.
        assertTrue(auto.contains("UpdateCheckBootReceiver"))
        assertTrue(auto.contains("Intent.ACTION_BOOT_COMPLETED"))
        val manifest = text("lawnchair/AndroidManifest.xml")
        assertTrue(manifest.contains("app.lawnchair.slingshot.update.UpdateCheckReceiver"))
        assertTrue(manifest.contains("app.lawnchair.slingshot.update.UpdateCheckBootReceiver"))
        assertTrue(manifest.contains("android.intent.action.BOOT_COMPLETED"))
        val common = text("AndroidManifest-common.xml")
        assertTrue(common.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
        assertTrue(common.contains("android.permission.POST_NOTIFICATIONS"))
    }

    @Test
    fun `update page offers off daily weekly monthly and the banner reuses the saved result`() {
        val settings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt")
        listOf(
            "UpdateAutoCheck.setInterval(context, picked)",
            "UpdateCheckInterval.OFF",
            "UpdateCheckInterval.DAILY",
            "UpdateCheckInterval.WEEKLY",
            "UpdateCheckInterval.MONTHLY",
            "slingshot_update_auto_off",
            "slingshot_update_auto_daily",
            "slingshot_update_auto_weekly",
            "slingshot_update_auto_monthly",
            "iconResource = R.drawable.ic_auto_update",
        ).forEach { piece -> assertTrue("Missing update setting piece $piece", settings.contains(piece)) }
        assertTrue(settings.contains("SlingshotUpdater.checkCached(context, force = false)"))
        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        assertTrue(strings.contains("name=\"slingshot_update_auto_off\">Off</string>"))
        assertTrue(strings.contains("name=\"slingshot_update_auto_daily\">Every day</string>"))
        assertTrue(strings.contains("name=\"slingshot_update_auto_weekly\">Every week</string>"))
        assertTrue(strings.contains("name=\"slingshot_update_auto_monthly\">Every month</string>"))
        assertTrue(strings.contains("never downloads or installs by itself"))
    }
}
