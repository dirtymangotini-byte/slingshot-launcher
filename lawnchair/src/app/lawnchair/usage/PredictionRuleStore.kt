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
import java.time.DayOfWeek

/**
 * SQLite access for prediction rules (schema 37). Columns: app, rule type, place or time window
 * (days, startMinute, endMinute) and an enabled flag.
 */
object PredictionRuleDb {
    private const val TAG = "PredictionRuleDb"
    const val TABLE = "prediction_rules"

    const val COLUMN_APP = "app"
    const val COLUMN_TYPE = "type"
    const val COLUMN_PLACE = "place"
    const val COLUMN_DAYS = "days"
    const val COLUMN_START = "startMinute"
    const val COLUMN_END = "endMinute"
    const val COLUMN_ENABLED = "enabled"

    const val CREATE_SQL = "CREATE TABLE IF NOT EXISTS $TABLE (" +
        "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
        "$COLUMN_APP TEXT NOT NULL DEFAULT '', " +
        "$COLUMN_TYPE INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_PLACE TEXT, " +
        "$COLUMN_DAYS TEXT, " +
        "$COLUMN_START INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_END INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_ENABLED INTEGER NOT NULL DEFAULT 1)"

    const val DROP_SQL = "DROP TABLE IF EXISTS $TABLE"

    fun createTable(db: SQLiteDatabase) {
        db.execSQL(CREATE_SQL)
    }

    fun readRules(db: SQLiteDatabase): List<PredictionRule> {
        val rules = ArrayList<PredictionRule>()
        try {
            db.query(
                TABLE,
                arrayOf("_id", COLUMN_APP, COLUMN_TYPE, COLUMN_PLACE, COLUMN_DAYS, COLUMN_START, COLUMN_END, COLUMN_ENABLED),
                null,
                null,
                null,
                null,
                "_id ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val type = PredictionRuleType.fromDb(cursor.getInt(2)) ?: continue
                    val app = cursor.getString(1) ?: continue
                    if (app.isBlank()) continue
                    val rawPlace = cursor.getString(3)
                    val placeId: String?
                    val placeName: String?
                    val place: PlaceLabel?
                    if (rawPlace != null && rawPlace.startsWith("id:")) {
                        val body = rawPlace.removePrefix("id:")
                        val split = body.split("|", limit = 2)
                        placeId = split[0].trim().takeIf { it.isNotEmpty() }
                        placeName = split.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
                        place = PlaceLabel.entries.firstOrNull { it.name.equals(split.getOrNull(1)?.trim(), ignoreCase = true) }
                            ?: PlaceLabel.OTHER
                    } else {
                        placeId = null
                        placeName = null
                        place = rawPlace?.let { value ->
                            PlaceLabel.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                        }
                    }
                    val days = (cursor.getString(4) ?: "").split(',').mapNotNull { value ->
                        value.trim().toIntOrNull()?.let { day -> DayOfWeek.entries.firstOrNull { it.value == day } }
                    }.toSet()
                    val rule = PredictionRuleCodec.normalize(
                        PredictionRule(
                            id = cursor.getLong(0),
                            appKey = app,
                            type = type,
                            place = place,
                            days = days,
                            startMinute = cursor.getInt(5),
                            endMinute = cursor.getInt(6),
                            enabled = cursor.getInt(7) != 0,
                            placeId = placeId,
                            placeName = placeName,
                        ),
                    ) ?: continue
                    rules.add(rule)
                }
            }
        } catch (t: Exception) {
            FileLog.d(TAG, "Could not read prediction rules: ${t.message}")
        }
        return rules
    }

    fun insert(db: SQLiteDatabase, rule: PredictionRule): Long {
        val normalized = PredictionRuleCodec.normalize(rule) ?: return -1L
        return try {
            db.insert(TABLE, null, valuesOf(normalized).apply { remove("_id") })
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not insert prediction rule", t)
            -1L
        }
    }

    fun update(db: SQLiteDatabase, rule: PredictionRule) {
        val normalized = PredictionRuleCodec.normalize(rule) ?: return
        try {
            db.update(TABLE, valuesOf(normalized), "_id = ?", arrayOf(rule.id.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not update prediction rule", t)
        }
    }

    fun delete(db: SQLiteDatabase, id: Long) {
        try {
            db.delete(TABLE, "_id = ?", arrayOf(id.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not delete prediction rule", t)
        }
    }

    private fun valuesOf(rule: PredictionRule): ContentValues {
        val values = ContentValues()
        values.put(COLUMN_APP, rule.appKey)
        values.put(COLUMN_TYPE, rule.type.dbValue)
        val placeId = rule.placeId?.trim()?.takeIf { it.isNotEmpty() }
        values.put(
            COLUMN_PLACE,
            if (placeId != null) {
                "id:" + placeId + "|" + (rule.placeName?.trim().orEmpty())
            } else {
                rule.place?.name?.lowercase()
            },
        )
        values.put(
            COLUMN_DAYS,
            if (rule.type == PredictionRuleType.TIME_WINDOW) {
                rule.days.sortedBy { it.value }.joinToString(",") { it.value.toString() }
            } else {
                null
            },
        )
        values.put(COLUMN_START, rule.startMinute)
        values.put(COLUMN_END, rule.endMinute)
        values.put(COLUMN_ENABLED, if (rule.enabled) 1 else 0)
        return values
    }
}

/**
 * In-memory copy of the user's prediction rules, backed by the launcher database. The drawer
 * reads [rules] on the UI thread; changes go to the database right away.
 */
class PredictionRuleStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var cached: List<PredictionRule> = loadFromDb()
    private val listeners = ArrayList<() -> Unit>()

    val rules: List<PredictionRule>
        get() = synchronized(lock) { cached }

    fun reload(): List<PredictionRule> {
        val fresh = loadFromDb()
        synchronized(lock) { cached = fresh }
        notifyListeners()
        return fresh
    }

    fun add(rule: PredictionRule): Long {
        val normalized = PredictionRuleCodec.normalize(rule) ?: return -1L
        val id = runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            PredictionRuleDb.createTable(db)
            PredictionRuleDb.insert(db, normalized)
        }.getOrDefault(-1L)
        reload()
        PredictionRuntime.sync(appContext)
        return id
    }

    fun update(rule: PredictionRule) {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            PredictionRuleDb.createTable(db)
            PredictionRuleDb.update(db, rule)
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    fun setEnabled(rule: PredictionRule, enabled: Boolean) {
        update(rule.copy(enabled = enabled))
    }

    fun delete(id: Long) {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            PredictionRuleDb.delete(db, id)
        }
        reload()
        PredictionRuntime.sync(appContext)
    }

    fun deleteAll() {
        runCatching {
            val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
            rules.forEach { PredictionRuleDb.delete(db, it.id) }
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

    private fun loadFromDb(): List<PredictionRule> = runCatching {
        val db = LauncherAppState.getInstance(appContext).model.modelDbController.db
        // The table exists on schema 37. A fresh database in a test or an old schema simply
        // has no rules yet.
        PredictionRuleDb.readRules(db)
    }.getOrDefault(emptyList())

    companion object {
        @Volatile
        private var instance: PredictionRuleStore? = null

        fun getInstance(context: Context): PredictionRuleStore =
            instance ?: synchronized(this) {
                instance ?: PredictionRuleStore(context.applicationContext).also { instance = it }
            }
    }
}

/** Builds the readable `prediction_rules.json` entry for `.slingshotbackup`. */
object PredictionRuleBackupExporter {
    fun exportJson(context: Context): String {
        val rules = runCatching {
            val db = LauncherAppState.getInstance(context.applicationContext).model.modelDbController.db
            PredictionRuleDb.readRules(db)
        }.getOrDefault(emptyList())
        val automation = AutomationRuleStore.readForBackup(context)
        return PredictionRuleCodec.encode(rules, automation)
    }
}
