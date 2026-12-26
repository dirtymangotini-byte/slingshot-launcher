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
package app.lawnchair.slingshot.integrations.livecards

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import app.lawnchair.slingshot.combo.ComboWidgetRenderer
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.integrations.messages.MessagesWidgetRenderer
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesWidgetProvider
import app.lawnchair.slingshot.integrations.smarthome.SmartHomeLogic
import app.lawnchair.slingshot.integrations.smarthome.SmartHomeSystem
import com.android.launcher3.R

/** Builds the views of one Live cards panel: the shown card, its data and flip/action buttons. */
object LiveCardsRenderer {

    fun build(context: Context, widgetId: Int): RemoteViews {
        val app = context.applicationContext
        val selected = LiveCardsStore.cards(app, widgetId)
        val views = RemoteViews(app.packageName, R.layout.slingshot_live_cards_widget)
        views.setInt(
            R.id.live_flipper,
            "setDisplayedChild",
            LiveCardsLogic.displayedChildIndex(selected, LiveCardsStore.index(app, widgetId)),
        )
        fillMessages(app, views)
        fillHome(app, views)
        fillMedia(app, views)
        fillCalendar(app, views)
        fillBattery(app, views)
        fillAlarm(app, views)

        views.setOnClickPendingIntent(
            R.id.live_root,
            pending(app, widgetId, SlingshotLiveCardsWidgetProvider.ACTION_NEXT, 0),
        )
        views.setOnClickPendingIntent(
            R.id.live_next,
            pending(app, widgetId, SlingshotLiveCardsWidgetProvider.ACTION_NEXT, 1),
        )
        views.setOnClickPendingIntent(
            R.id.live_prev,
            pending(app, widgetId, SlingshotLiveCardsWidgetProvider.ACTION_PREV, 2),
        )
        return views
    }

    private fun pending(context: Context, widgetId: Int, action: String, slot: Int): PendingIntent {
        val intent = Intent(context, SlingshotLiveCardsWidgetProvider::class.java).apply {
            this.action = action
            putExtra(SlingshotLiveCardsWidgetProvider.EXTRA_WIDGET_ID, widgetId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, widgetId * 32 + slot + 600, intent, flags)
    }

    private fun fillMessages(context: Context, views: RemoteViews) {
        views.removeAllViews(R.id.live_messages_list)
        val enabled = IntegrationPrefs.messagesEnabled(context)
        val access = IntegrationPrefs.notificationAccessGranted(context)
        views.setOnClickPendingIntent(
            R.id.live_messages_title,
            if (enabled) {
                SlingshotMessagesWidgetProvider.pendingOpenMessages(context)
            } else {
                SlingshotMessagesWidgetProvider.pendingSlingshotSettings(context)
            },
        )
        if (!enabled) {
            views.setViewVisibility(R.id.live_messages_list, View.GONE)
            views.setViewVisibility(R.id.live_messages_hint, View.VISIBLE)
            views.setTextViewText(R.id.live_messages_hint, context.getString(R.string.slingshot_messages_card_off))
            return
        }
        if (!access) {
            views.setViewVisibility(R.id.live_messages_list, View.GONE)
            views.setViewVisibility(R.id.live_messages_hint, View.VISIBLE)
            views.setTextViewText(R.id.live_messages_hint, context.getString(R.string.slingshot_messages_access_missing))
            views.setOnClickPendingIntent(
                R.id.live_messages_title,
                SlingshotMessagesWidgetProvider.pendingNotificationAccess(context),
            )
            return
        }
        val rows = MessageStore.conversations(context).take(2)
        if (rows.isEmpty()) {
            views.setViewVisibility(R.id.live_messages_list, View.GONE)
            views.setViewVisibility(R.id.live_messages_hint, View.VISIBLE)
            views.setTextViewText(
                R.id.live_messages_hint,
                context.getString(R.string.slingshot_messages_no_conversations),
            )
        } else {
            views.setViewVisibility(R.id.live_messages_hint, View.GONE)
            views.setViewVisibility(R.id.live_messages_list, View.VISIBLE)
            for (row in rows) {
                views.addView(R.id.live_messages_list, MessagesWidgetRenderer.buildRow(context, row))
            }
        }
    }

    private fun fillHome(context: Context, views: RemoteViews) {
        views.removeAllViews(R.id.live_home_list)
        views.setTextViewText(R.id.live_home_title, context.getString(R.string.slingshot_smarthome_title))
        val enabled = IntegrationPrefs.smartHomeEnabled(context)
        val api = android.os.Build.VERSION.SDK_INT
        val state = SmartHomeLogic.cardState(api, SmartHomeSystem.installedProviders(context))
        if (!enabled) {
            views.setViewVisibility(R.id.live_home_list, View.GONE)
            views.setViewVisibility(R.id.live_home_open, View.GONE)
            views.setViewVisibility(R.id.live_home_hint, View.VISIBLE)
            views.setTextViewText(R.id.live_home_hint, context.getString(R.string.slingshot_smarthome_card_off))
            return
        }
        if (!state.available) {
            views.setViewVisibility(R.id.live_home_list, View.GONE)
            views.setViewVisibility(R.id.live_home_open, View.GONE)
            views.setViewVisibility(R.id.live_home_hint, View.VISIBLE)
            views.setTextViewText(
                R.id.live_home_hint,
                context.getString(R.string.slingshot_smarthome_not_available),
            )
            return
        }
        if (state.apps.isEmpty()) {
            views.setViewVisibility(R.id.live_home_list, View.GONE)
            views.setViewVisibility(R.id.live_home_hint, View.VISIBLE)
            views.setTextViewText(
                R.id.live_home_hint,
                context.getString(R.string.slingshot_smarthome_no_apps),
            )
        } else {
            views.setViewVisibility(R.id.live_home_hint, View.GONE)
            views.setViewVisibility(R.id.live_home_list, View.VISIBLE)
            for (provider in state.apps) {
                val row = RemoteViews(context.packageName, R.layout.slingshot_live_home_row)
                row.setTextViewText(R.id.live_home_app_row, provider.label)
                val launch = context.packageManager.getLaunchIntentForPackage(provider.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val pi = PendingIntent.getActivity(
                        context,
                        700 + provider.packageName.hashCode(),
                        launch,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    row.setOnClickPendingIntent(R.id.live_home_app_row, pi)
                }
                views.addView(R.id.live_home_list, row)
            }
        }
        views.setViewVisibility(R.id.live_home_open, View.VISIBLE)
        views.setTextViewText(R.id.live_home_open, context.getString(R.string.slingshot_smarthome_open))
        views.setOnClickPendingIntent(
            R.id.live_home_open,
            pending(context, 0, SlingshotLiveCardsWidgetProvider.ACTION_OPEN_HOME_CONTROLS, 9),
        )
    }

    private fun fillMedia(context: Context, views: RemoteViews) {
        val enabled = IntegrationPrefs.liveCardsEnabled(context)
        val access = IntegrationPrefs.notificationAccessGranted(context)
        val state = LiveCardsMedia.current()
        if (!enabled) {
            views.setTextViewText(R.id.live_media_title, context.getString(R.string.slingshot_live_cards_off_title))
            views.setTextViewText(R.id.live_media_artist, context.getString(R.string.slingshot_live_cards_off_hint))
            views.setViewVisibility(R.id.live_media_prev, View.GONE)
            views.setViewVisibility(R.id.live_media_toggle, View.GONE)
            views.setViewVisibility(R.id.live_media_next, View.GONE)
            return
        }
        if (!access) {
            views.setTextViewText(R.id.live_media_title, context.getString(R.string.slingshot_live_media_no_access_title))
            views.setTextViewText(R.id.live_media_artist, context.getString(R.string.slingshot_live_media_no_access_hint))
            views.setViewVisibility(R.id.live_media_prev, View.GONE)
            views.setViewVisibility(R.id.live_media_toggle, View.GONE)
            views.setViewVisibility(R.id.live_media_next, View.GONE)
            return
        }
        if (state == null || state.title.isBlank()) {
            views.setTextViewText(R.id.live_media_title, context.getString(R.string.slingshot_live_media_nothing))
            views.setTextViewText(R.id.live_media_artist, context.getString(R.string.slingshot_live_media_nothing_hint))
            views.setViewVisibility(R.id.live_media_prev, View.GONE)
            views.setViewVisibility(R.id.live_media_toggle, View.GONE)
            views.setViewVisibility(R.id.live_media_next, View.GONE)
            return
        }
        views.setTextViewText(R.id.live_media_title, state.title)
        views.setTextViewText(
            R.id.live_media_artist,
            state.artist.ifBlank { if (state.playing) "Playing" else "Paused" },
        )
        views.setViewVisibility(R.id.live_media_prev, if (state.canPrev) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.live_media_toggle, if (state.canToggle) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.live_media_next, if (state.canNext) View.VISIBLE else View.GONE)
        views.setTextViewText(
            R.id.live_media_toggle,
            if (state.playing) context.getString(R.string.slingshot_live_media_pause) else context.getString(R.string.slingshot_live_media_play),
        )
        views.setOnClickPendingIntent(
            R.id.live_media_prev,
            pending(context, 0, SlingshotLiveCardsWidgetProvider.ACTION_MEDIA_PREV, 10),
        )
        views.setOnClickPendingIntent(
            R.id.live_media_toggle,
            pending(context, 0, SlingshotLiveCardsWidgetProvider.ACTION_MEDIA_TOGGLE, 11),
        )
        views.setOnClickPendingIntent(
            R.id.live_media_next,
            pending(context, 0, SlingshotLiveCardsWidgetProvider.ACTION_MEDIA_NEXT, 12),
        )
    }

    private fun fillCalendar(context: Context, views: RemoteViews) {
        if (!IntegrationPrefs.liveCardsEnabled(context)) {
            views.setTextViewText(R.id.combo_calendar_title, context.getString(R.string.slingshot_live_cards_off_title))
            views.setTextViewText(R.id.combo_calendar_when, context.getString(R.string.slingshot_live_cards_off_hint))
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        val offMessage = LiveCardsLogic.calendarOffMessage(granted)
        if (offMessage != null) {
            views.setTextViewText(R.id.combo_calendar_title, offMessage)
            views.setTextViewText(
                R.id.combo_calendar_when,
                LiveCardsLogic.calendarOffHint(granted) ?: "",
            )
            return
        }
        val event = ComboWidgetRenderer.nextCalendarEvent(context)
        if (event == null) {
            views.setTextViewText(R.id.combo_calendar_title, context.getString(R.string.slingshot_live_calendar_none))
            views.setTextViewText(R.id.combo_calendar_when, context.getString(R.string.slingshot_live_calendar_none_hint))
        } else {
            views.setTextViewText(R.id.combo_calendar_title, event.first)
            views.setTextViewText(R.id.combo_calendar_when, event.second)
        }
    }

    private fun fillBattery(context: Context, views: RemoteViews) {
        if (!IntegrationPrefs.liveCardsEnabled(context)) {
            views.setTextViewText(R.id.combo_battery_level, context.getString(R.string.slingshot_live_cards_off_title))
            views.setTextViewText(R.id.combo_battery_status, context.getString(R.string.slingshot_live_cards_off_hint))
            return
        }
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        views.setTextViewText(R.id.combo_battery_level, if (percent >= 0) "$percent%" else "--%")
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        views.setTextViewText(R.id.combo_battery_status, if (charging) "Charging" else "On battery")
    }

    private fun fillAlarm(context: Context, views: RemoteViews) {
        views.setTextViewText(R.id.live_alarm_title, context.getString(R.string.slingshot_live_alarm_title))
        if (!IntegrationPrefs.liveCardsEnabled(context)) {
            views.setTextViewText(R.id.live_alarm_time, context.getString(R.string.slingshot_live_cards_off_hint))
            return
        }
        val next = runCatching {
            val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            manager?.nextAlarmClock?.triggerTime
        }.getOrNull()
        views.setTextViewText(R.id.live_alarm_time, LiveCardsLogic.alarmText(next))
    }

    fun widgetIds(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context.applicationContext, SlingshotLiveCardsWidgetProvider::class.java))
}
