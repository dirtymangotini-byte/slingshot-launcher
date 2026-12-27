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

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageWatchdogTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `listener watchdog rebinds the service and survives restart and reboot`() {
        val watchdog = source(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageListenerWatchdog.kt",
        )
        assertTrue(watchdog.contains("NotificationListenerService.requestRebind"))
        assertTrue(watchdog.contains("setAndAllowWhileIdle"))
        assertTrue(watchdog.contains("BOOT_COMPLETED"))
        assertTrue(watchdog.contains("MY_PACKAGE_REPLACED"))
        assertTrue(watchdog.contains("MessageStore.reloadFromActive(app)"))
        assertFalse("The watchdog must not hold a wakelock", watchdog.contains("newWakeLock"))
        assertFalse("The watchdog must not poll with a loop", watchdog.contains("while ("))
        val manifest = source("lawnchair/AndroidManifest.xml")
        assertTrue(manifest.contains("MessageListenerWatchdogReceiver"))
        assertTrue(manifest.contains("MessageCentreBootReceiver"))
        assertTrue(manifest.contains("BIND_NOTIFICATION_LISTENER_SERVICE"))
        val app = source("lawnchair/src/app/lawnchair/LawnchairApp.kt")
        assertTrue(app.contains("MessageCentreListenerWatchdog.sync(this)"))
        val integrations = source("lawnchair/src/app/lawnchair/slingshot/integrations/Integrations.kt")
        assertTrue(integrations.contains("MessageCentreListenerWatchdog.sync(appCtx"))
        assertTrue(integrations.contains("MessageCentreListenerWatchdog.cancel(appCtx)"))
        val page = source("lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt")
        assertTrue(page.contains("MessageCentreListenerWatchdog.sync(context)"))
    }

    @Test
    fun `listener seeds rows from active notifications and the archive when it connects`() {
        val listener = source(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesListenerService.kt",
        )
        assertTrue(listener.contains("MessageStore.reloadFromActive(app)"))
        assertTrue(listener.contains("MessageCentreListenerWatchdog.sync(applicationContext, rebindNow = true)"))
        assertFalse(listener.contains("postDelayed"))
        val store = source("lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt")
        assertTrue(store.contains("fun seedFromArchiveIfEmpty"))
        assertTrue(store.contains("seedFromArchiveIfEmpty(app)"))
        assertTrue(store.contains("seedFromArchiveIfEmpty(context.applicationContext)"))
        assertTrue(store.contains("7L * 24L * 60L * 60L * 1000L"))
        // The store itself still never writes message text to preferences or files.
        assertFalse(store.contains("getSharedPreferences"))
        assertFalse(store.contains("FileOutputStream"))
    }
}
