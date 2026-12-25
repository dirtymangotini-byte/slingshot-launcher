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

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * The "Combo widget" (Smart Widget style): one home screen card that stacks clock, weather,
 * news, calendar, battery and music. Tap the card, swipe it, or use the small arrows to flip.
 * It shows in the normal widget picker as a Slingshot widget, and several can be added.
 */
class SlingshotComboWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        var needsWeather = false
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, ComboWidgetRenderer.build(app, id))
            if (ComboCard.WEATHER in ComboWidgetStore.cards(app, id) && ComboWeather.isStale(app)) {
                needsWeather = true
            }
        }
        if (needsWeather && ComboWeather.hasLocationPermission(app)) {
            val pending = goAsync()
            Thread {
                try {
                    if (ComboWeather.refresh(app)) notifyWidgets(app)
                } finally {
                    pending.finish()
                }
            }.start()
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        appWidgetManager.updateAppWidget(appWidgetId, ComboWidgetRenderer.build(context.applicationContext, appWidgetId))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext
        for (id in appWidgetIds) ComboWidgetStore.remove(app, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_NEXT, ACTION_PREV -> {
                val id = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    flip(context, id, if (intent.action == ACTION_NEXT) 1 else -1)
                }
            }
            ACTION_REFRESH -> notifyWidgets(context)
        }
    }

    companion object {
        const val ACTION_NEXT = "app.lawnchair.slingshot.combo.action.NEXT"
        const val ACTION_PREV = "app.lawnchair.slingshot.combo.action.PREV"
        const val ACTION_REFRESH = "app.lawnchair.slingshot.combo.action.REFRESH"
        const val EXTRA_WIDGET_ID = "appwidget_id"

        /** Flips one widget forward (+1) or back (-1), wrapping around its enabled cards. */
        @JvmStatic
        fun flip(context: Context, widgetId: Int, delta: Int) {
            val app = context.applicationContext
            val cards = ComboStack.enabledCards(ComboWidgetStore.cards(app, widgetId))
            val current = ComboStack.normalizeIndex(ComboWidgetStore.index(app, widgetId), cards.size)
            val next = if (delta >= 0) {
                ComboStack.nextIndex(current, cards.size)
            } else {
                ComboStack.prevIndex(current, cards.size)
            }
            ComboWidgetStore.setIndex(app, widgetId, next)
            updateWidget(app, widgetId)
        }

        @JvmStatic
        fun updateWidget(context: Context, widgetId: Int) {
            val app = context.applicationContext
            AppWidgetManager.getInstance(app).updateAppWidget(widgetId, ComboWidgetRenderer.build(app, widgetId))
        }

        /** Redraws every combo widget on the home screen, for example after new news or music. */
        @JvmStatic
        fun notifyWidgets(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            for (id in ComboWidgetRenderer.widgetIds(app)) {
                manager.updateAppWidget(id, ComboWidgetRenderer.build(app, id))
            }
        }
    }
}
