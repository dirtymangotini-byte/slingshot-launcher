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

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import app.lawnchair.slingshot.integrations.smarthome.SmartHomeSystem

/**
 * The Live cards panel widget: one home screen card that flips between Messages, Smart home,
 * Now playing, Next calendar event, Battery and Next alarm. Each card can be turned off in the
 * widget settings and each integration starts off in Slingshot settings.
 */
class SlingshotLiveCardsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, LiveCardsRenderer.build(app, id))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext
        for (id in appWidgetIds) LiveCardsStore.remove(app, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext
        when (intent.action) {
            ACTION_NEXT, ACTION_PREV -> {
                val id = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    flip(app, id, if (intent.action == ACTION_NEXT) 1 else -1)
                }
            }
            ACTION_OPEN_HOME_CONTROLS -> {
                if (!SmartHomeSystem.openHomeControls(app)) {
                    // No system panel entry matched; the settings row explains the limit.
                }
            }
            ACTION_MEDIA_TOGGLE -> {
                LiveCardsMedia.toggle(app)
                notifyWidgets(app)
            }
            ACTION_MEDIA_NEXT -> {
                LiveCardsMedia.next(app)
                notifyWidgets(app)
            }
            ACTION_MEDIA_PREV -> {
                LiveCardsMedia.prev(app)
                notifyWidgets(app)
            }
            ACTION_REFRESH -> notifyWidgets(app)
        }
    }

    companion object {
        const val ACTION_NEXT = "app.lawnchair.slingshot.livecards.action.NEXT"
        const val ACTION_PREV = "app.lawnchair.slingshot.livecards.action.PREV"
        const val ACTION_REFRESH = "app.lawnchair.slingshot.livecards.action.REFRESH"
        const val ACTION_OPEN_HOME_CONTROLS = "app.lawnchair.slingshot.livecards.action.OPEN_HOME_CONTROLS"
        const val ACTION_MEDIA_TOGGLE = "app.lawnchair.slingshot.livecards.action.MEDIA_TOGGLE"
        const val ACTION_MEDIA_NEXT = "app.lawnchair.slingshot.livecards.action.MEDIA_NEXT"
        const val ACTION_MEDIA_PREV = "app.lawnchair.slingshot.livecards.action.MEDIA_PREV"
        const val EXTRA_WIDGET_ID = "appwidget_id"

        @JvmStatic
        fun flip(context: Context, widgetId: Int, delta: Int) {
            val app = context.applicationContext
            val cards = LiveCardsLogic.enabledCards(LiveCardsStore.cards(app, widgetId))
            val current = LiveCardsLogic.normalizeIndex(LiveCardsStore.index(app, widgetId), cards.size)
            val next = if (delta >= 0) {
                LiveCardsLogic.nextIndex(current, cards.size)
            } else {
                LiveCardsLogic.prevIndex(current, cards.size)
            }
            LiveCardsStore.setIndex(app, widgetId, next)
            updateWidget(app, widgetId)
        }

        @JvmStatic
        fun updateWidget(context: Context, widgetId: Int) {
            val app = context.applicationContext
            AppWidgetManager.getInstance(app).updateAppWidget(widgetId, LiveCardsRenderer.build(app, widgetId))
        }

        @JvmStatic
        fun notifyWidgets(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            for (id in LiveCardsRenderer.widgetIds(app)) {
                manager.updateAppWidget(id, LiveCardsRenderer.build(app, id))
            }
        }
    }
}
