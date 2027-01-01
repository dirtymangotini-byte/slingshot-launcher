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
package app.lawnchair.slingshot.ui

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.ui.preferences.PreferenceActivity
import app.lawnchair.ui.preferences.navigation.SlingshotAppPlacement
import com.android.launcher3.R
import com.android.launcher3.util.Executors

/**
 * Auto-places a newly installed app into the custom tab or folder that matches its category
 * rule. When no rule matches, or auto-place is off, it offers a quick "Add to tab..." prompt
 * that opens the app's placement screen.
 */
class AutoPlaceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val packageName = intent.data?.schemeSpecificPart ?: return
        val app = context.applicationContext
        val apps = loadGroupApps(app).filter { it.packageName == packageName }
        if (apps.isEmpty()) return
        handle(app, apps)
        GroupStore.autoPlaceSeenApps(app)?.let { seen ->
            GroupStore.setAutoPlaceSeenApps(app, seen + apps.map { it.key })
        }
    }

    companion object {
        const val CHANNEL_ID = "slingshot_auto_place"
        const val NOTIFICATION_ID = 0x5A60

        /** Places or prompts for one or more apps of a newly installed package. */
        private fun handle(context: Context, apps: List<GroupApp>) {
            val enabled = GroupStore.autoPlaceEnabled(context)
            val overrides = if (enabled) GroupStore.overrides(context) else emptyMap()
            apps.forEach { appInfo ->
                val placedIn = if (enabled) {
                    GroupStore.autoPlaceNewApp(context, appInfo.key, categoryOf(appInfo, overrides))
                } else {
                    null
                }
                if (placedIn != null) {
                    val text = context.getString(R.string.slingshot_groups_auto_place_added, appInfo.label, placedIn)
                    show(context, appInfo, context.getString(R.string.slingshot_groups_auto_place), text)
                } else {
                    val text = context.getString(R.string.slingshot_groups_auto_place_prompt, appInfo.label)
                    show(context, appInfo, context.getString(R.string.slingshot_groups_auto_place_prompt_title), text)
                }
            }
        }

        private fun show(context: Context, appInfo: GroupApp, title: String, text: String) {
            val channelId = CHANNEL_ID
            val notificationId = NOTIFICATION_ID + appInfo.key.hashCode()
            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!canNotify) {
                runCatching { Toast.makeText(context, "$title: $text", Toast.LENGTH_LONG).show() }
                return
            }
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        context.getString(R.string.slingshot_groups_auto_place_prompt_title),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
                val route = SlingshotAppPlacement(appInfo.key, appInfo.label)
                val intent = PreferenceActivity.createIntent(context, route).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val pending = PendingIntent.getActivity(
                    context,
                    notificationId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = Notification.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_apps)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .setCategory(Notification.CATEGORY_RECOMMENDATION)
                    .build()
                manager.notify(notificationId, notification)
            }.onFailure {
                runCatching { Toast.makeText(context, "$title: $text", Toast.LENGTH_LONG).show() }
            }
        }

        /** Package-added broadcasts are blocked for manifest receivers, so listen while the app runs. */
        fun register(context: Context): BroadcastReceiver {
            val receiver = AutoPlaceReceiver()
            val filter = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            return receiver
        }

        /**
         * Handles apps installed while the launcher process was not running. The first run
         * only saves the current apps, so apps already on the phone are not touched.
         */
        fun catchUp(context: Context) {
            val app = context.applicationContext
            Executors.ORDERED_BG_EXECUTOR.handler.post {
                val apps = loadGroupApps(app)
                Executors.MAIN_EXECUTOR.execute {
                    val installed = apps.map { it.key }.toSet()
                    val seen = GroupStore.autoPlaceSeenApps(app)
                    if (seen == null) {
                        GroupStore.setAutoPlaceSeenApps(app, installed)
                        return@execute
                    }
                    val fresh = installed - seen
                    if (fresh.isNotEmpty()) {
                        handle(app, apps.filter { it.key in fresh })
                    }
                    if (installed != seen) {
                        GroupStore.setAutoPlaceSeenApps(app, installed)
                    }
                }
            }
        }
    }
}
