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

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.lawnchair.slingshot.integrations.IntegrationPrefs

/**
 * One alarm for the next snooze end. It uses setAndAllowWhileIdle so Android sleep mode (Doze)
 * can move it; there is no wake lock. Without snoozes or with the message centre off, the alarm
 * is cancelled.
 */
object MessageCentreAlarm {

    const val ACTION_SNOOZE_END = "app.lawnchair.slingshot.action.MESSAGE_SNOOZE_END"
    private const val REQUEST_CODE = 0x5A18

    @Synchronized
    fun sync(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(app)
        val enabled = IntegrationPrefs.messagesEnabled(app)
        val next = if (enabled) {
            IntegrationPrefs.snoozeState(app).nextExpiry(System.currentTimeMillis())
        } else {
            null
        }
        if (next == null) {
            manager.cancel(pending)
            return
        }
        runCatching {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    private fun pendingIntent(app: Context): PendingIntent {
        val intent = Intent(app, MessageCentreAlarmReceiver::class.java).setAction(ACTION_SNOOZE_END)
        return PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Wakes briefly at the snooze end, shows the returned messages, and sets the next alarm. */
class MessageCentreAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        // Drop ended snoozes from the list, refresh the badge and widgets, then set the next one.
        MessageStore.refresh(app)
        MessageCentreAlarm.sync(app)
    }
}
