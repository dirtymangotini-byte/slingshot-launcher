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
package app.lawnchair.slingshot.combo

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import app.lawnchair.slingshot.news.NewsSources
import app.lawnchair.slingshot.news.NewsStore
import com.android.launcher3.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Builds the views of one combo widget: the card shown, its text, and the flip actions. */
object ComboWidgetRenderer {

    fun layoutFor(size: ComboSize): Int = when (size) {
        ComboSize.SMALL -> R.layout.slingshot_combo_widget_small
        ComboSize.MEDIUM -> R.layout.slingshot_combo_widget_medium
        ComboSize.LARGE -> R.layout.slingshot_combo_widget_large
    }

    fun build(context: Context, widgetId: Int): RemoteViews {
        val app = context.applicationContext
        val selected = ComboWidgetStore.cards(app, widgetId)
        val size = ComboWidgetStore.size(app, widgetId)
        val views = RemoteViews(app.packageName, layoutFor(size))
        // The flipper always holds all six cards, so map the enabled-card position to its child.
        views.setInt(
            R.id.combo_flipper,
            "setDisplayedChild",
            ComboStack.displayedChildIndex(selected, ComboWidgetStore.index(app, widgetId)),
        )

        fillClock(views)
        fillWeather(app, views)
        fillNews(app, views, widgetId)
        fillCalendar(app, views)
        fillBattery(app, views)
        fillMusic(app, views)

        views.setOnClickPendingIntent(
            R.id.combo_root,
            pendingIntent(app, widgetId, SlingshotComboWidgetProvider.ACTION_NEXT, 0),
        )
        views.setOnClickPendingIntent(
            R.id.combo_next,
            pendingIntent(app, widgetId, SlingshotComboWidgetProvider.ACTION_NEXT, 1),
        )
        views.setOnClickPendingIntent(
            R.id.combo_prev,
            pendingIntent(app, widgetId, SlingshotComboWidgetProvider.ACTION_PREV, 2),
        )
        return views
    }

    private fun pendingIntent(context: Context, widgetId: Int, action: String, slot: Int): PendingIntent {
        val intent = Intent(context, SlingshotComboWidgetProvider::class.java).apply {
            this.action = action
            putExtra(SlingshotComboWidgetProvider.EXTRA_WIDGET_ID, widgetId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, widgetId * 16 + slot, intent, flags)
    }

    private fun fillClock(views: RemoteViews) {
        val now = Date()
        views.setTextViewText(R.id.combo_clock_time, SimpleDateFormat("HH:mm", Locale.getDefault()).format(now))
        views.setTextViewText(R.id.combo_clock_date, SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now))
    }

    private fun fillWeather(context: Context, views: RemoteViews) {
        val weather = ComboWidgetStore.weather(context)
        if (weather != null) {
            views.setTextViewText(R.id.combo_weather_temp, ComboWeather.formatTemperature(weather.tempC))
            val desc = ComboWeather.describe(weather.code)
            views.setTextViewText(
                R.id.combo_weather_line,
                if (desc.isBlank()) "Local weather" else desc,
            )
        } else {
            views.setTextViewText(R.id.combo_weather_temp, "--°")
            views.setTextViewText(
                R.id.combo_weather_line,
                if (ComboWeather.hasLocationPermission(context)) {
                    "Waiting for local weather"
                } else {
                    "Allow location for local weather"
                },
            )
        }
    }

    private fun fillNews(context: Context, views: RemoteViews, widgetId: Int) {
        // Slingshot 2.0.38: the card shows the first two headlines from the chosen feed.
        val sourceId = ComboWidgetStore.newsSourceId(context, widgetId) ?: NewsSources.topStories.id
        val sourceName = NewsStore.allSources(context).firstOrNull { it.id == sourceId }?.name
            ?: NewsSources.topStories.name
        val headlines = NewsStore.headlinesFor(context, sourceId, 2)
        if (headlines.isNotEmpty()) {
            views.setTextViewText(R.id.combo_news_title, headlines[0].title)
            views.setTextViewText(R.id.combo_news_second, headlines.getOrNull(1)?.title.orEmpty())
            views.setTextViewText(R.id.combo_news_source, sourceName)
        } else {
            val headline = NewsStore.lastHeadline(context)
            if (headline != null) {
                views.setTextViewText(R.id.combo_news_title, headline.first)
                views.setTextViewText(R.id.combo_news_second, "")
                views.setTextViewText(R.id.combo_news_source, headline.second.ifBlank { sourceName })
            } else {
                views.setTextViewText(R.id.combo_news_title, "No headlines yet")
                views.setTextViewText(R.id.combo_news_second, "")
                views.setTextViewText(R.id.combo_news_source, "Open the news panel to load them")
            }
        }
    }

    private fun fillCalendar(context: Context, views: RemoteViews) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            views.setTextViewText(R.id.combo_calendar_title, "Calendar is off")
            views.setTextViewText(R.id.combo_calendar_when, "Allow calendar access in the widget settings")
            return
        }
        val event = nextCalendarEvent(context)
        if (event == null) {
            views.setTextViewText(R.id.combo_calendar_title, "No upcoming events")
            views.setTextViewText(R.id.combo_calendar_when, "Next 7 days")
        } else {
            views.setTextViewText(R.id.combo_calendar_title, event.first)
            views.setTextViewText(R.id.combo_calendar_when, event.second)
        }
    }

    /** Title and plain time of the next calendar event in the next 7 days; null when none. */
    internal fun nextCalendarEvent(context: Context): Pair<String, String>? {
        return try {
            val begin = System.currentTimeMillis()
            val end = begin + 7L * 24 * 60 * 60 * 1000
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(begin.toString())
                .appendPath(end.toString())
                .build()
            val projection = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN)
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC",
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val title = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "Busy"
                val start = cursor.getLong(1)
                return title to formatEventTime(start)
            }
            null
        } catch (_: SecurityException) {
            "Calendar is off" to "Allow calendar access in the widget settings"
        } catch (_: Exception) {
            null
        }
    }

    internal fun formatEventTime(start: Long): String {
        val now = Calendar.getInstance()
        val whenCal = Calendar.getInstance().apply { timeInMillis = start }
        val sameDay = now.get(Calendar.YEAR) == whenCal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == whenCal.get(Calendar.DAY_OF_YEAR)
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis() + 24L * 60 * 60 * 1000
        }
        val isTomorrow = tomorrow.get(Calendar.YEAR) == whenCal.get(Calendar.YEAR) &&
            tomorrow.get(Calendar.DAY_OF_YEAR) == whenCal.get(Calendar.DAY_OF_YEAR)
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(start))
        return when {
            sameDay -> "Today $time"
            isTomorrow -> "Tomorrow $time"
            else -> SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(start))
        }
    }

    private fun fillBattery(context: Context, views: RemoteViews) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        views.setTextViewText(R.id.combo_battery_level, if (percent >= 0) "$percent%" else "--%")
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        views.setTextViewText(
            R.id.combo_battery_status,
            if (charging) "Charging" else "On battery",
        )
    }

    private fun fillMusic(context: Context, views: RemoteViews) {
        val media = ComboWidgetStore.media(context)
        if (media == null) {
            views.setTextViewText(R.id.combo_music_title, "Nothing playing")
            views.setTextViewText(R.id.combo_music_artist, "Play music to see it here")
        } else {
            views.setTextViewText(R.id.combo_music_title, media.title)
            val sub = buildString {
                append(media.artist.ifBlank { "Now playing" })
                if (media.playing) append(" · Playing")
            }
            views.setTextViewText(R.id.combo_music_artist, sub)
        }
    }

    /** Widget ids currently on the home screen for the Slingshot combo provider. */
    fun widgetIds(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context.applicationContext, SlingshotComboWidgetProvider::class.java))
}
