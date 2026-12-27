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
package app.lawnchair.slingshot.extras

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.sqlite.SQLiteDatabase
import android.os.BatteryManager
import app.lawnchair.search.algorithms.data.RecentKeyword
import app.lawnchair.search.algorithms.engine.SearchResult
import app.lawnchair.slingshot.combo.ComboWidgetRenderer
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.search.ActionIntentSpec
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R

/** Local search history, off by default. Stored only in this app's private preferences. */
object SearchHistoryStore {
    private const val KEY = "search_history_rows"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(ExtrasPrefs.FILE, Context.MODE_PRIVATE)

    fun recent(context: Context, limit: Int = 8): List<String> {
        if (!ExtrasPrefs.searchHistory(context)) return emptyList()
        val raw = prefs(context).getString(KEY, "") ?: ""
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(limit)
    }

    fun remember(context: Context, query: String) {
        if (!ExtrasPrefs.searchHistory(context)) return
        val q = query.trim()
        if (q.length < 2) return
        val next = (listOf(q) + recent(context, 20).filterNot { it.equals(q, ignoreCase = true) }).take(20)
        prefs(context).edit().putString(KEY, next.joinToString("\n")).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    fun asResults(context: Context, limit: Int = 6): List<SearchResult.History> =
        recent(context, limit).map { q ->
            SearchResult.History(RecentKeyword(mapOf("display1" to q, "display2" to q, "source" to "local")))
        }
}

/** Folder names in local search. Tapping a folder opens it on the home screen. */
object SearchExtras {
    fun folderResults(context: Context, query: String): List<SearchResult.Action.ActionCommand> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val dbFile = context.getDatabasePath("launcher.db")
        if (!dbFile.exists()) return emptyList()
        return runCatching {
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val result = ArrayList<SearchResult.Action.ActionCommand>()
                db.query(
                    LauncherSettings.Favorites.TABLE_NAME,
                    arrayOf(LauncherSettings.Favorites._ID, LauncherSettings.Favorites.TITLE),
                    "${LauncherSettings.Favorites.ITEM_TYPE} = ? AND ${LauncherSettings.Favorites.TITLE} LIKE ?",
                    arrayOf("2", "%$q%"),
                    null,
                    null,
                    null,
                    "6",
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val title = cursor.getString(1) ?: continue
                        if (title.isBlank()) continue
                        result += SearchResult.Action.ActionCommand(
                            id = "folder:$id",
                            titleRes = R.string.slingshot_search_folder_title,
                            titleArgs = listOf(title),
                            subtitleRes = R.string.slingshot_search_folder_desc,
                            intent = ActionIntentSpec(
                                action = Intent.ACTION_VIEW,
                                dataScheme = "slingshot",
                                dataPart = "folder/$id",
                            ),
                            enabled = true,
                            iconRes = R.drawable.ic_folder,
                        )
                    }
                }
                result
            }
        }.getOrDefault(emptyList())
    }
}

/** Optional chips beside the search bar, from data already on the phone. */
object SearchChips {
    data class Chip(val kind: String, val label: String)

    fun chips(context: Context): List<Chip> {
        if (!ExtrasPrefs.searchChips(context)) return emptyList()
        val result = ArrayList<Chip>()
        val battery = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level >= 0) result += Chip("battery", "Battery ${level * 100 / scale}%")
        }
        runCatching { ComboWidgetRenderer.nextCalendarEvent(context) }.getOrNull()?.let { (title, _) ->
            if (title.isNotBlank()) result += Chip("calendar", title.take(40))
        }
        val unread = runCatching { MessageStore.unreadCount(context) }.getOrDefault(0)
        if (unread > 0) result += Chip("messages", "$unread unread message" + if (unread == 1) "" else "s")
        return result
    }

    fun onClick(context: Context, kind: String) {
        val intent = when (kind) {
            "messages" -> Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(android.net.Uri.parse("slingshot://message-centre"), "vnd.android.cursor.item/vnd.slingshot.message")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            "calendar" -> Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_CALENDAR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            else -> Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }
}
