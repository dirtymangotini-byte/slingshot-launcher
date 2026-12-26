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
package app.lawnchair.slingshot.predictions

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Process
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import app.lawnchair.usage.LocationSignal
import app.lawnchair.usage.PredictionRuntime
import app.lawnchair.usage.UsageStore
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.R

enum class PredictionWidgetKind {
    MOST_USED,
    PREDICTED,
}

/** Grid size choices for the two prediction widgets. */
enum class PredictionWidgetGrid(val key: String, val columns: Int, val rows: Int) {
    TWO_BY_ONE("2x1", 2, 1),
    TWO_BY_TWO("2x2", 2, 2),
    FOUR_BY_TWO("4x2", 4, 2),
    ;

    val count: Int get() = columns * rows

    companion object {
        fun fromKey(key: String?): PredictionWidgetGrid =
            entries.firstOrNull { it.key == key } ?: TWO_BY_TWO
    }
}

/** On-phone store for each prediction widget's grid size. Backed up with Slingshot settings. */
object PredictionWidgetStore {
    const val PREFS_NAME = "slingshot_app_widgets"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun grid(context: Context, widgetId: Int): PredictionWidgetGrid =
        PredictionWidgetGrid.fromKey(prefs(context).getString("grid_$widgetId", null))

    fun setGrid(context: Context, widgetId: Int, grid: PredictionWidgetGrid) {
        prefs(context).edit().putString("grid_$widgetId", grid.key).apply()
    }

    fun remove(context: Context, widgetId: Int) {
        prefs(context).edit().remove("grid_$widgetId").apply()
    }

    /** Keeps the chosen grid when Android restores a widget with a new widget id. */
    fun move(context: Context, oldWidgetId: Int, newWidgetId: Int) {
        val p = prefs(context)
        val grid = p.getString("grid_$oldWidgetId", null) ?: return
        p.edit().putString("grid_$newWidgetId", grid).remove("grid_$oldWidgetId").apply()
    }
}

/** Pure helper for selecting widget items: takes the first grid-sized slice. */
object PredictionWidgetLogic {
    fun slice(keys: List<String>, grid: PredictionWidgetGrid): List<String> =
        keys.take(grid.count)

    fun allKeys(context: Context): Set<String> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching {
            pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
                val activity = ri.activityInfo ?: return@mapNotNull null
                ComponentName(activity.packageName, activity.name).flattenToString() +
                    "#" + Process.myUserHandle().hashCode()
            }.toSet()
        }.getOrDefault(emptySet())
    }
}

object PredictionWidgets {

    fun widgetIds(context: Context, kind: PredictionWidgetKind): IntArray {
        val provider = providerClass(kind)
        return AppWidgetManager.getInstance(context.applicationContext)
            .getAppWidgetIds(ComponentName(context.applicationContext, provider))
    }

    fun allWidgetIds(context: Context): IntArray =
        PredictionWidgetKind.entries.flatMap { widgetIds(context, it).toList() }.toIntArray()

    fun hasWidgets(context: Context): Boolean =
        PredictionWidgetKind.entries.any { widgetIds(context, it).isNotEmpty() }

    fun kindFor(context: Context, widgetId: Int): PredictionWidgetKind {
        val info = AppWidgetManager.getInstance(context.applicationContext).getAppWidgetInfo(widgetId)
        return kindFromProvider(info?.provider)
    }

    fun kindFromProvider(provider: ComponentName?): PredictionWidgetKind {
        val name = provider?.className.orEmpty()
        return if (name == PredictedAppsWidgetProvider::class.java.name) {
            PredictionWidgetKind.PREDICTED
        } else {
            PredictionWidgetKind.MOST_USED
        }
    }

    fun updateWidget(context: Context, widgetId: Int) {
        val app = context.applicationContext
        val kind = kindFor(app, widgetId)
        AppWidgetManager.getInstance(app).updateAppWidget(widgetId, PredictionWidgetRenderer.build(app, widgetId, kind))
    }

    fun notifyWidgets(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        for (kind in PredictionWidgetKind.entries) {
            for (id in widgetIds(app, kind)) {
                manager.updateAppWidget(id, PredictionWidgetRenderer.build(app, id, kind))
            }
        }
    }

    private fun providerClass(kind: PredictionWidgetKind): Class<out AppWidgetProvider> = when (kind) {
        PredictionWidgetKind.MOST_USED -> MostUsedAppsWidgetProvider::class.java
        PredictionWidgetKind.PREDICTED -> PredictedAppsWidgetProvider::class.java
    }
}

abstract class BasePredictionAppsWidgetProvider : AppWidgetProvider() {

    abstract val kind: PredictionWidgetKind

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, PredictionWidgetRenderer.build(app, id, kind))
        }
        PredictionRuntime.onWidgetsChanged(app)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val app = context.applicationContext
        appWidgetManager.updateAppWidget(appWidgetId, PredictionWidgetRenderer.build(app, appWidgetId, kind))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext
        appWidgetIds.forEach { PredictionWidgetStore.remove(app, it) }
        PredictionRuntime.onWidgetsChanged(app)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val app = context.applicationContext
        oldWidgetIds.forEachIndexed { index, oldId ->
            newWidgetIds.getOrNull(index)?.let { newId -> PredictionWidgetStore.move(app, oldId, newId) }
        }
        PredictionRuntime.onWidgetsChanged(app)
    }

    override fun onEnabled(context: Context) {
        PredictionRuntime.onWidgetsChanged(context.applicationContext)
    }

    override fun onDisabled(context: Context) {
        PredictionRuntime.onWidgetsChanged(context.applicationContext)
    }
}

/** Widget with the apps that Mango uses most, from the on-phone launch counts. */
class MostUsedAppsWidgetProvider : BasePredictionAppsWidgetProvider() {
    override val kind: PredictionWidgetKind = PredictionWidgetKind.MOST_USED
}

/** Widget with the apps that Slingshot predicts for right now, including custom rules. */
class PredictedAppsWidgetProvider : BasePredictionAppsWidgetProvider() {
    override val kind: PredictionWidgetKind = PredictionWidgetKind.PREDICTED
}

/** Builds the views of a most-used or predicted apps widget. */
object PredictionWidgetRenderer {

    fun build(context: Context, widgetId: Int, kind: PredictionWidgetKind): RemoteViews {
        val app = context.applicationContext
        val grid = PredictionWidgetStore.grid(app, widgetId)
        val views = RemoteViews(app.packageName, R.layout.slingshot_prediction_widget)
        views.removeAllViews(R.id.prediction_widget_rows)
        val title = if (kind == PredictionWidgetKind.MOST_USED) {
            app.getString(R.string.slingshot_most_used_widget_label)
        } else {
            app.getString(R.string.slingshot_predicted_widget_label)
        }
        views.setTextViewText(R.id.prediction_widget_title, title)

        val keys = keysFor(app, kind, grid)
        val launchable = PredictionWidgetLogic.allKeys(app)
        val apps = keys.mapNotNull { key -> appInfo(app, key, launchable) }
        if (apps.isEmpty()) {
            views.setViewVisibility(R.id.prediction_widget_empty, View.VISIBLE)
            views.setTextViewText(
                R.id.prediction_widget_empty,
                if (kind == PredictionWidgetKind.MOST_USED) {
                    app.getString(R.string.slingshot_most_used_widget_empty)
                } else {
                    app.getString(R.string.slingshot_predicted_widget_empty)
                },
            )
        } else {
            views.setViewVisibility(R.id.prediction_widget_empty, View.GONE)
            apps.chunked(grid.columns).forEach { rowApps ->
                val row = RemoteViews(app.packageName, R.layout.slingshot_app_widget_row)
                rowApps.forEach { info ->
                    row.addView(R.id.app_widget_row, buildItem(app, info))
                }
                views.addView(R.id.prediction_widget_rows, row)
            }
        }
        return views
    }

    private fun keysFor(context: Context, kind: PredictionWidgetKind, grid: PredictionWidgetGrid): List<String> {
        val store = UsageStore.getInstance(context)
        val keys = PredictionWidgetLogic.allKeys(context)
        return when (kind) {
            PredictionWidgetKind.MOST_USED -> PredictionWidgetLogic.slice(store.getMostUsed(keys, grid.count), grid)
            PredictionWidgetKind.PREDICTED -> {
                val prefs = PreferenceManager.getInstance(context)
                val location = if (prefs.usageLocationEnabled.get()) LocationSignal.currentLocation(context) else null
                PredictionWidgetLogic.slice(
                    store.getPredictedItems(
                        visibleKeys = keys,
                        limit = grid.count,
                        nowMillis = System.currentTimeMillis(),
                        location = location,
                    ).map { it.key },
                    grid,
                )
            }
        }
    }

    private data class WidgetApp(val packageName: String, val label: String)

    private fun appInfo(context: Context, key: String, launchable: Set<String>): WidgetApp? {
        if (key !in launchable) return null
        val packageName = key.substringBefore('#').substringBefore('/')
        if (packageName.isBlank()) return null
        val pm = context.packageManager
        val label = runCatching {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName
        return WidgetApp(packageName, label)
    }

    private fun buildItem(context: Context, info: WidgetApp): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.slingshot_app_widget_item)
        views.setTextViewText(R.id.app_widget_label, info.label)
        val icon: Bitmap? = runCatching {
            context.packageManager.getApplicationIcon(info.packageName).toBitmap(96, 96)
        }.getOrNull()
        if (icon != null) {
            views.setImageViewBitmap(R.id.app_widget_icon, icon)
        } else {
            views.setImageViewResource(R.id.app_widget_icon, android.R.drawable.sym_def_app_icon)
        }
        val launch = context.packageManager.getLaunchIntentForPackage(info.packageName)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            val pending = PendingIntent.getActivity(
                context,
                9000 + info.packageName.hashCode(),
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.app_widget_item_root, pending)
        }
        return views
    }
}
