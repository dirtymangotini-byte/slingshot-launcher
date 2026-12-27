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
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.util.Log

/**
 * Slingshot 2.0.33 manual app drawer order. The order lives in a small table inside the
 * launcher's own launcher.db, so it survives restarts and is included in normal backups.
 */
object ManualOrderStore {
    private const val TAG = "ManualOrderStore"
    private const val TABLE = "slingshot_drawer_order"

    private fun open(context: Context): SQLiteDatabase? {
        val file = context.getDatabasePath("launcher.db")
        if (!file.exists()) return null
        return runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).also { db ->
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS $TABLE (" +
                        "component_key TEXT PRIMARY KEY, position INTEGER NOT NULL)",
                )
            }
        }.getOrNull()
    }

    fun order(context: Context): List<String> {
        val db = open(context) ?: return emptyList()
        return runCatching {
            db.query(TABLE, arrayOf("component_key"), null, null, null, null, "position ASC").use { c ->
                val list = ArrayList<String>()
                while (c.moveToNext()) list += c.getString(0)
                list
            }
        }.getOrElse {
            Log.w(TAG, "Could not read manual order", it)
            emptyList()
        }.also { db.close() }
    }

    fun saveOrder(context: Context, keys: List<String>) {
        val db = open(context) ?: return
        runCatching {
            db.beginTransaction()
            try {
                db.delete(TABLE, null, null)
                keys.forEachIndexed { index, key ->
                    db.insertWithOnConflict(
                        TABLE,
                        null,
                        ContentValues().apply {
                            put("component_key", key)
                            put("position", index)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }.onFailure { Log.w(TAG, "Could not save manual order", it) }
        db.close()
    }

    /** Moves [fromKey] to just before [toKey], keeping every known app in the saved order. */
    fun move(context: Context, fromKey: String, toKey: String, allKeys: List<String>) {
        if (fromKey == toKey) return
        val current = order(context).toMutableList()
        val missing = allKeys.filterNot { it in current }
        current.addAll(missing)
        current.removeAll { it == fromKey }
        val target = current.indexOf(toKey)
        if (target < 0) {
            current.add(fromKey)
        } else {
            current.add(target, fromKey)
        }
        saveOrder(context, current)
    }

    /** Pure ordering helper, also used by unit tests. */
    fun <T> applyOrder(apps: List<T>, saved: List<String>, keyOf: (T) -> String, labelOf: (T) -> String): List<T> {
        val index = saved.withIndex().associate { it.value to it.index }
        return apps.sortedWith(
            compareBy<T>(
                { index[keyOf(it)] ?: Int.MAX_VALUE },
                { labelOf(it).lowercase() },
                { keyOf(it) },
            ),
        )
    }
}
