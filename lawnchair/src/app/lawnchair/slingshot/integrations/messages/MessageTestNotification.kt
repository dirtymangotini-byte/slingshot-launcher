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

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.android.launcher3.R

/**
 * Slingshot 2.0.32: posts a small test notification from the Message centre. The normal message
 * listener reads it like any other message notification, so a row appears in the Message centre
 * when notification capture works. Only this test notification from the Slingshot package is
 * accepted by [MessageParser]; other Slingshot notifications are still ignored.
 */
object MessageTestNotification {

    const val CHANNEL_ID = "slingshot_test_message"
    const val NOTIFICATION_TAG = "slingshot_test_message"
    const val NOTIFICATION_ID = 0x5A35
    const val EXTRA_IS_TEST = "app.lawnchair.slingshot.TEST_MESSAGE"

    /** True when Android allows Slingshot to post notifications. */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context.applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    /** Posts the test notification. Returns false when it could not be posted. */
    fun post(context: Context): Boolean {
        val app = context.applicationContext
        if (!canPost(app)) return false
        return runCatching {
            val manager = app.getSystemService(NotificationManager::class.java) ?: return false
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    app.getString(R.string.slingshot_mc_test_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
            val title = app.getString(R.string.slingshot_mc_test_title)
            val text = app.getString(R.string.slingshot_mc_test_text)
            val extras = Bundle().apply { putBoolean(EXTRA_IS_TEST, true) }
            val notification = Notification.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_message)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis())
                .addExtras(extras)
                .build()
            manager.notify(NOTIFICATION_TAG, NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}
