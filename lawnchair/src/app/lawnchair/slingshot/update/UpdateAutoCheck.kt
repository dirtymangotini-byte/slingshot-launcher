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

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.lawnchair.ui.preferences.PreferenceActivity
import com.android.launcher3.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking

/** How often the background update check runs. The default is [OFF]. */
enum class UpdateCheckInterval(val key: String, val days: Int) {
    OFF("off", 0),
    DAILY("daily", 1),
    WEEKLY("weekly", 7),
    MONTHLY("monthly", 30),
    ;

    val intervalMs: Long get() = days * 24L * 60L * 60L * 1000L

    companion object {
        fun fromKey(key: String?): UpdateCheckInterval =
            entries.firstOrNull { it.key == key } ?: OFF
    }
}

/**
 * 2.0.29: automatic update check setting and alarm. One inexact repeating alarm asks GitHub
 * Releases on the chosen period (off by default). It only saves the result into the normal
 * update cache and posts a notification that opens the update page; it never downloads or
 * installs an update by itself.
 */
object UpdateAutoCheck {

    const val PREFS_NAME = "slingshot_update_auto"
    private const val KEY_INTERVAL = "interval"
    private const val KEY_LAST_NOTIFIED = "last_notified"
    const val ACTION_CHECK = "app.lawnchair.slingshot.action.UPDATE_CHECK"
    private const val REQUEST_CODE = 0x5A33

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun interval(context: Context): UpdateCheckInterval =
        UpdateCheckInterval.fromKey(prefs(context).getString(KEY_INTERVAL, UpdateCheckInterval.OFF.key))

    fun setInterval(context: Context, interval: UpdateCheckInterval) {
        val app = context.applicationContext
        prefs(app).edit().putString(KEY_INTERVAL, interval.key).apply()
        schedule(app)
    }

    /** Sets or cancels the one repeating alarm. Inexact, no wake lock, low power. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(app)
        val interval = interval(app)
        if (interval == UpdateCheckInterval.OFF) {
            manager.cancel(pending)
            return
        }
        runCatching {
            manager.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + interval.intervalMs,
                interval.intervalMs,
                pending,
            )
        }
    }

    private fun pendingIntent(app: Context): PendingIntent {
        val intent = Intent(app, UpdateCheckReceiver::class.java).setAction(ACTION_CHECK)
        return PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** True when this release is newer and has not been announced yet. */
    fun shouldNotify(context: Context, status: SlingshotUpdater.UpdateStatus): Boolean {
        val release = status.release ?: return false
        if (!status.isNewer || release.versionCode <= 0) return false
        return prefs(context).getString(KEY_LAST_NOTIFIED, null) != notificationKey(status)
    }

    fun markNotified(context: Context, status: SlingshotUpdater.UpdateStatus) {
        prefs(context).edit().putString(KEY_LAST_NOTIFIED, notificationKey(status)).apply()
    }

    private fun notificationKey(status: SlingshotUpdater.UpdateStatus): String {
        val release = status.release ?: return ""
        return release.versionCode.toString() + ":" + release.version
    }

    /** Runs one check: saves the result in the update cache and posts a tap-to-open notice. */
    suspend fun runCheck(context: Context): Result<SlingshotUpdater.UpdateStatus> {
        val app = context.applicationContext
        val result = SlingshotUpdater.checkCached(app, force = true)
        result.onSuccess { status ->
            if (shouldNotify(app, status) && UpdateCheckNotifier.notify(app, status)) {
                markNotified(app, status)
            }
        }
        return result
    }
}

/** Posts the "update available" notification. Tapping it opens the Slingshot update page. */
object UpdateCheckNotifier {
    const val CHANNEL_ID = "slingshot_updates"
    const val NOTIFICATION_ID = 0x5A34
    private val channelCreated = AtomicBoolean(false)

    fun notify(context: Context, status: SlingshotUpdater.UpdateStatus): Boolean {
        val release = status.release ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (channelCreated.compareAndSet(false, true)) {
                val name = context.getString(R.string.slingshot_update_channel_name)
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("lawnchair://settings/slingshot-update")).apply {
                setClassName(context.packageName, PreferenceActivity::class.java.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pending = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val title = context.getString(R.string.slingshot_update_notification_title)
            val text = context.getString(
                R.string.slingshot_update_notification_text,
                release.version,
                release.versionCode,
                status.currentVersionCode,
            )
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_auto_update)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setCategory(Notification.CATEGORY_RECOMMENDATION)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}

/** Alarm receiver: checks GitHub Releases off the main thread, saves the result, notifies. */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                runBlocking { UpdateAutoCheck.runCheck(app) }
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** Re-arms the repeating check after a reboot; harmless when the setting is off. */
class UpdateCheckBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            UpdateAutoCheck.schedule(context.applicationContext)
        }
    }
}
