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

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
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
        val app = applicationContext
        if (!IntegrationPrefs.messagesEnabled(app)) {
            MessageStore.clearAll(app)
            return
        }
        // Existing notifications were posted before Slingshot connected; read the active set now.
        refreshActive()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        MessageStore.onPosted(applicationContext, sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        MessageStore.onRemoved(applicationContext, sbn)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
        // Access was revoked or the system unbound the listener. Clear rows so stale text is gone.
        MessageStore.clearAll(applicationContext)
        if (IntegrationPrefs.messagesEnabled(applicationContext)) {
            runCatching { requestRebind(ComponentName(this, SlingshotMessagesListenerService::class.java)) }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun activeNotificationsSafely(): Array<StatusBarNotification>? =
        runCatching { activeNotifications }.getOrNull()

    private fun refreshActive() {
        val app = applicationContext
        val notifications = activeNotificationsSafely() ?: return
        val extra = IntegrationPrefs.extraMessagePackages(app)
        for (sbn in notifications) {
            MessageStore.onPosted(app, sbn)
        }
    }

    companion object {
        @Volatile
        var instance: SlingshotMessagesListenerService? = null
    }
}
