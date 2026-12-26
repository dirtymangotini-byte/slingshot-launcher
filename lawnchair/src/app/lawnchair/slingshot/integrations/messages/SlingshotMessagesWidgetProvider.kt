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

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.Integrations
import com.android.launcher3.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Baked-in Messages card. One row per unread conversation, built from messaging notifications.
 * It never needs a WhatsApp or Telegram widget. Tapping a row opens the conversation; the
 * Open messages row opens the in-app panel with inline RemoteInput quick reply.
 */
class SlingshotMessagesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, MessagesWidgetRenderer.build(app))
    }

    companion object {
        @JvmStatic
        fun notifyWidgets(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(
                ComponentName(app, SlingshotMessagesWidgetProvider::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, MessagesWidgetRenderer.build(app))
        }

        @JvmStatic
        fun openMessages(context: Context) {
            val intent = Intent(context, SlingshotMessagesActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        @JvmStatic
        fun pendingOpenMessages(context: Context): PendingIntent {
            val intent = Intent(context, SlingshotMessagesActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            return PendingIntent.getActivity(
                context,
                400,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        @JvmStatic
        fun pendingNotificationAccess(context: Context): PendingIntent {
            val intent = Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context,
                401,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        @JvmStatic
        fun pendingSlingshotSettings(context: Context): PendingIntent {
            val intent = app.lawnchair.slingshot.home.SlingshotSettingsShortcut.createIntent(context)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context,
                402,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

/** Builds the Messages RemoteViews card and its conversation rows. */
object MessagesWidgetRenderer {

    fun build(context: Context): RemoteViews {
        val app = context.applicationContext
        val views = RemoteViews(app.packageName, R.layout.slingshot_messages_widget)
        views.removeAllViews(R.id.messages_list)
        views.setTextViewText(R.id.messages_title, app.getString(R.string.slingshot_messages_card_title))

        val enabled = IntegrationPrefs.messagesEnabled(app)
        val access = IntegrationPrefs.notificationAccessGranted(app)
        when {
            !enabled -> {
                views.setViewVisibility(R.id.messages_list, android.view.View.GONE)
                views.setViewVisibility(R.id.messages_hint, android.view.View.VISIBLE)
                views.setTextViewText(
                    R.id.messages_hint,
                    app.getString(R.string.slingshot_messages_card_off),
                )
                views.setOnClickPendingIntent(
                    R.id.messages_root,
                    SlingshotMessagesWidgetProvider.pendingSlingshotSettings(app),
                )
            }
            !access -> {
                views.setViewVisibility(R.id.messages_list, android.view.View.GONE)
                views.setViewVisibility(R.id.messages_hint, android.view.View.VISIBLE)
                views.setTextViewText(
                    R.id.messages_hint,
                    app.getString(R.string.slingshot_messages_access_missing),
                )
                views.setOnClickPendingIntent(
                    R.id.messages_root,
                    SlingshotMessagesWidgetProvider.pendingNotificationAccess(app),
                )
            }
            else -> {
                val rows = MessageStore.conversations(app).take(3)
                if (rows.isEmpty()) {
                    views.setViewVisibility(R.id.messages_list, android.view.View.GONE)
                    views.setViewVisibility(R.id.messages_hint, android.view.View.VISIBLE)
                    views.setTextViewText(
                        R.id.messages_hint,
                        app.getString(R.string.slingshot_messages_no_conversations),
                    )
                } else {
                    views.setViewVisibility(R.id.messages_list, android.view.View.VISIBLE)
                    views.setViewVisibility(R.id.messages_hint, android.view.View.GONE)
                    for (row in rows) {
                        views.addView(R.id.messages_list, buildRow(app, row))
                    }
                }
                views.setOnClickPendingIntent(
                    R.id.messages_root,
                    SlingshotMessagesWidgetProvider.pendingOpenMessages(app),
                )
            }
        }
        views.setOnClickPendingIntent(
            R.id.messages_open,
            if (enabled) {
                SlingshotMessagesWidgetProvider.pendingOpenMessages(app)
            } else {
                SlingshotMessagesWidgetProvider.pendingSlingshotSettings(app)
            },
        )
        return views
    }

    /** One conversation row RemoteViews, reused by the Live cards Messages page. */
    fun buildRow(context: Context, row: ConversationRow): RemoteViews {
        val c = row.conversation
        val views = RemoteViews(context.packageName, R.layout.slingshot_messages_row)
        views.setTextViewText(R.id.message_initial, c.initial)
        views.setTextViewText(R.id.message_name, c.conversationName.ifBlank { c.appLabel })
        views.setTextViewText(R.id.message_snippet, c.snippet)
        views.setTextViewText(
            R.id.message_meta,
            c.appLabel + " · " + formatTime(c.time),
        )
        if (c.unreadCount != null && c.unreadCount > 1) {
            views.setViewVisibility(R.id.message_count, android.view.View.VISIBLE)
            views.setTextViewText(R.id.message_count, c.unreadCount.toString())
        } else {
            views.setViewVisibility(R.id.message_count, android.view.View.GONE)
        }
        val target = row.contentIntent ?: SlingshotMessagesWidgetProvider.pendingOpenMessages(context)
        views.setOnClickPendingIntent(R.id.message_row_root, target)
        return views
    }

    private fun formatTime(time: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = time }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))
        } else {
            SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(time))
        }
    }

    /** App label for the settings mute list. */
    fun appLabel(context: Context, packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

    /** Integration kind used by the settings screen to keep the imports together. */
    val kind: Integrations.Kind = Integrations.Kind.MESSAGES
}
