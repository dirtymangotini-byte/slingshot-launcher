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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import app.lawnchair.slingshot.integrations.IntegrationPrefs

/**
 * Slingshot 2.0.30: keeps the message notification listener alive across launcher restarts,
 * reboots and times when the system unbinds it. When the Message centre is on and notification
 * access is granted, one low-power alarm checks every 15 minutes: if the listener is not
 * connected it asks Android to rebind it, and it re-reads the active notifications and the
 * on-phone archive so rows show in the Message centre, the badge and the widgets. The alarm
 * stops when the Message centre is off or access is missing. No wake lock is used.
 */
object MessageCentreListenerWatchdog {

    const val ACTION_TICK = "app.lawnchair.slingshot.action.MESSAGE_LISTENER_WATCHDOG"
    const val WATCH_INTERVAL_MS = 15L * 60L * 1000L
    private const val REQUEST_CODE = 0x5A19

    /** True when the listener can run: the Message centre is on and access is granted. */
    fun shouldRun(context: Context): Boolean =
        IntegrationPrefs.messagesEnabled(context) &&
            IntegrationPrefs.notificationAccessGranted(context)

    /** Arms the next check, rebinds the listener when needed, and reloads the message list. */
    fun sync(context: Context, rebindNow: Boolean = false) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pending = pendingIntent(app)
        if (!shouldRun(app)) {
            runCatching { manager?.cancel(pending) }
            return
        }
        if (rebindNow || SlingshotMessagesListenerService.instance == null) {
            requestRebind(app)
        }
        MessageStore.reloadFromActive(app)
        runCatching {
            manager?.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + WATCH_INTERVAL_MS,
                pending,
            )
        }
    }

    /** Asks Android to bind the message listener again. Safe when access is missing. */
    fun requestRebind(context: Context) {
        val app = context.applicationContext
        if (!shouldRun(app)) return
        runCatching {
            NotificationListenerService.requestRebind(
                ComponentName(app, SlingshotMessagesListenerService::class.java),
            )
        }
    }

    /** Stops the watchdog alarm when the Message centre is switched off. */
    fun cancel(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { manager.cancel(pendingIntent(app)) }
    }

    private fun pendingIntent(app: Context): PendingIntent {
        val intent = Intent(app, MessageListenerWatchdogReceiver::class.java).setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Re-arms the watchdog, rebinds a missing listener and reloads the message list. */
class MessageListenerWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MessageCentreListenerWatchdog.sync(context.applicationContext)
    }
}

/** Runs after a reboot or an app update so the listener and the message list come back. */
class MessageCentreBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_UNLOCKED,
            -> MessageCentreListenerWatchdog.sync(context.applicationContext, rebindNow = true)
        }
    }
}
