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
package app.lawnchair.slingshot.integrations.messages

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.lawnchair.slingshot.extras.NotificationPreviews
import app.lawnchair.slingshot.integrations.IntegrationPrefs

/**
 * Optional listener for the Messages integration and message centre. It only reads notifications
 * while Messages is switched on and notification access is granted. Message text stays in memory;
 * it is never written to disk or backups. When the feature is off, the list is cleared and nothing
 * is kept in memory.
 */
class SlingshotMessagesListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        MessageStore.lastRemovedWasMessaging = false
        NotificationPreviews.clear()
        activeNotificationsSafely()?.forEach { NotificationPreviews.onPosted(it) }
        val app = applicationContext
        if (!IntegrationPrefs.messagesEnabled(app)) {
            MessageStore.clearAll(app)
            return
        }
        // 2.0.30: existing notifications and the on-phone archive are read as soon as the
        // listener connects, so the Message centre shows rows even after a restart.
        MessageStore.reloadFromActive(app)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        NotificationPreviews.onPosted(sbn)
        MessageStore.onPosted(applicationContext, sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        NotificationPreviews.onRemoved(sbn)
        MessageStore.onRemoved(applicationContext, sbn)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
        // Access was revoked or the system unbound the listener. Clear rows so stale text is gone.
        MessageStore.clearAll(applicationContext)
        NotificationPreviews.clear()
        // 2.0.30: ask for a rebind and arm the watchdog so the listener comes back on its own.
        MessageCentreListenerWatchdog.sync(applicationContext, rebindNow = true)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun activeNotificationsSafely(): Array<StatusBarNotification>? =
        runCatching { activeNotifications }.getOrNull()


    companion object {
        @Volatile
        var instance: SlingshotMessagesListenerService? = null
    }
}
