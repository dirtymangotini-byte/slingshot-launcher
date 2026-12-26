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
package app.lawnchair.usage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.android.launcher3.LauncherAppState
import com.android.launcher3.logging.FileLog

/**
 * SQLite access for custom prediction rules. The table is created on demand with
 * `CREATE TABLE IF NOT EXISTS`, so the launcher database schema stays at 39. Older builds
 * ignore the extra table; older backups without it give an empty rule list.
 */
object AutomationRuleDb {
    private const val TAG = "AutomationRuleDb"
    const val TABLE = "prediction_automation_rules"

    const val CREATE_SQL = "CREATE TABLE IF NOT EXISTS $TABLE (" +
        "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
        "name TEXT NOT NULL DEFAULT '', " +
        "priority INTEGER NOT NULL DEFAULT 0, " +
        "enabled INTEGER NOT NULL DEFAULT 1, " +
        "rule_json TEXT NOT NULL DEFAULT '')"

    fun createTable(db: SQLiteDatabase) {
        db.execSQL(CREATE_SQL)
    }

    fun readRules(db: SQLiteDatabase): List<AutomationRule> {
        val rules = ArrayList<AutomationRule>()
        try {
            createTable(db)
            db.query(
                TABLE,
                arrayOf("_id", "rule_json"),
                null,
                null,
                null,
                null,
                "priority ASC, _id ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val rule = AutomationRuleCodec.decodeRuleText(cursor.getString(1)) ?: continue
                    rules.add(rule.copy(id = id))
                }
            }
        } catch (t: Exception) {
            FileLog.d(TAG, "Could not read custom prediction rules: ${t.message}")
        }
        return AutomationRules.ordered(rules)
    }

    fun insert(db: SQLiteDatabase, rule: AutomationRule): Long {
        val normalized = AutomationRules.normalize(rule) ?: return -1L
        return try {
            createTable(db)
            val values = ContentValues()
            values.put("name", normalized.name)
            values.put("priority", normalized.priority)
            values.put("enabled", if (normalized.enabled) 1 else 0)
            values.put("rule_json", AutomationRuleCodec.encodeRuleText(normalized))
            db.insert(TABLE, null, values)
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not insert custom prediction rule", t)
            -1L
        }
    }

    fun update(db: SQLiteDatabase, rule: AutomationRule) {
        val normalized = AutomationRules.normalize(rule) ?: return
        try {
            createTable(db)
            val values = ContentValues()
            values.put("name", normalized.name)
            values.put("priority", normalized.priority)
            values.put("enabled", if (normalized.enabled) 1 else 0)
            values.put("rule_json", AutomationRuleCodec.encodeRuleText(normalized))
            db.update(TABLE, values, "_id = ?", arrayOf(rule.id.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not update custom prediction rule", t)
        }
    }

    fun delete(db: SQLiteDatabase, id: Long) {
        try {
            createTable(db)
            db.delete(TABLE, "_id = ?", arrayOf(id.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not delete custom prediction rule", t)
        }
    }
}

/** On-phone store for custom prediction rules. Nothing leaves the phone. */
class AutomationRuleStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var cached: List<AutomationRule> = loadFromDb()
    private val listeners = ArrayList<() -> Unit>()

    val rules: List<AutomationRule>
        get() = synchronized(lock) { cached }

    fun reload(): List<AutomationRule> {
        val fresh = loadFromDb()
        synchronized(lock) { cached = fresh }
        notifyListeners()
        return fresh
    }

    fun add(rule: AutomationRule): Long {
        val normalized = AutomationRules.normalize(rule) ?: return -1L
        var id = -1L
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            AutomationRuleDb.createTable(db)
            val nextPriority = (synchronized(lock) { cached }.maxOfOrNull { it.priority } ?: -1) + 1
            id = AutomationRuleDb.insert(db, normalized.copy(priority = nextPriority))
        }
        reload()
        PredictionRuntime.sync(appContext)
        return id
    }

    fun update(rule: AutomationRule) {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            AutomationRuleDb.createTable(db)
            AutomationRuleDb.update(db, rule)
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    fun setEnabled(rule: AutomationRule, enabled: Boolean) {
        update(rule.copy(enabled = enabled))
    }

    fun delete(id: Long) {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            AutomationRuleDb.delete(db, id)
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    /** Moves one rule up or down and writes the new priority order. */
    fun move(id: Long, up: Boolean) {
        val moved = AutomationRules.move(synchronized(lock) { cached }, id, up)
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            AutomationRuleDb.createTable(db)
            moved.forEach { AutomationRuleDb.update(db, it) }
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    fun deleteAll() {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            synchronized(lock) { cached }.forEach { AutomationRuleDb.delete(db, it.id) }
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    fun addListener(listener: () -> Unit) {
        synchronized(lock) { listeners.add(listener) }
    }

    fun removeListener(listener: () -> Unit) {
        synchronized(lock) { listeners.remove(listener) }
    }

    private fun notifyListeners() {
        val copy = synchronized(lock) { ArrayList(listeners) }
        copy.forEach { runCatching { it() } }
    }

    private fun loadFromDb(): List<AutomationRule> = runCatching {
        val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
        AutomationRuleDb.readRules(db)
    }.getOrDefault(emptyList())

    companion object {
        @Volatile
        private var instance: AutomationRuleStore? = null

        fun getInstance(context: Context): AutomationRuleStore =
            instance ?: synchronized(this) {
                instance ?: AutomationRuleStore(context.applicationContext).also { instance = it }
            }

        /** Reads custom rules straight from the database for the readable backup entry. */
        fun readForBackup(context: Context): List<AutomationRule> = runCatching {
            val db = LauncherAppState.getInstance(context.applicationContext).model.modelDbController.db
            AutomationRuleDb.readRules(db)
        }.getOrDefault(emptyList())
    }
}
