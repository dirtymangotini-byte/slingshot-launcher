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

/**
 * Optional listener for the Messages integration. It only runs while Messages is switched on in
 * Slingshot settings and only reads notifications of messaging apps or the message category.
 * Notification text stays in memory; it is never written to disk or backups.
 */
class SlingshotMessagesListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MessageStore.lastRemovedWasMessaging = false
        // Existing notifications were posted before Slingshot connected; read the active set now.
        runCatching {
            for (sbn in activeNotifications ?: emptyArray()) {
                MessageStore.onPosted(applicationContext, sbn)
            }
        }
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
        // Access was revoked or the system unbound the listener. Clear rows so stale text is gone.
        MessageStore.clearAll(applicationContext)
        runCatching { requestRebind(android.content.ComponentName(this, SlingshotMessagesListenerService::class.java)) }
    }
}
