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
package app.lawnchair.slingshot.home

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.logging.FileLog

/**
 * SQLite access for icon groups (schema 36).
 *
 * A standalone home screen group lives in `favorites` with `itemType = 13`; its id in `favorites`
 * is also its `icon_groups._id`. A group page inside a widget stack has its own `icon_groups` row
 * and no `favorites` row. Ordered apps live in `icon_group_apps`, keyed by `groupId` and ordered
 * by `rank`.
 */
object IconGroupDb {
    private const val TAG = "IconGroupDb"
    const val TABLE_GROUPS = "icon_groups"
    const val TABLE_APPS = "icon_group_apps"

    const val COLUMN_GROUP_ID = "groupId"
    const val COLUMN_RANK = "rank"
    const val COLUMN_COMPONENT = "component"
    const val COLUMN_LABEL = "label"
    const val COLUMN_STATE = "state"

    const val CREATE_GROUPS_SQL = "CREATE TABLE IF NOT EXISTS $TABLE_GROUPS (" +
        "_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
        "title TEXT, " +
        "gridSize INTEGER NOT NULL DEFAULT 0)"

    const val CREATE_APPS_SQL = "CREATE TABLE IF NOT EXISTS $TABLE_APPS (" +
        "$COLUMN_GROUP_ID INTEGER NOT NULL, " +
        "$COLUMN_RANK INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_COMPONENT TEXT, " +
        "$COLUMN_LABEL TEXT, " +
        "$COLUMN_STATE INTEGER NOT NULL DEFAULT 0, " +
        "PRIMARY KEY ($COLUMN_GROUP_ID, $COLUMN_RANK))"

    const val DROP_APPS_SQL = "DROP TABLE IF EXISTS $TABLE_APPS"
    const val DROP_GROUPS_SQL = "DROP TABLE IF EXISTS $TABLE_GROUPS"

    fun createTables(db: SQLiteDatabase) {
        db.execSQL(CREATE_GROUPS_SQL)
        db.execSQL(CREATE_APPS_SQL)
    }

    fun dropTables(db: SQLiteDatabase) {
        db.execSQL(DROP_APPS_SQL)
        db.execSQL(DROP_GROUPS_SQL)
    }

    fun readApps(db: SQLiteDatabase, groupId: Int): List<IconGroupApp> {
        val apps = ArrayList<IconGroupApp>()
        try {
            db.query(
                TABLE_APPS,
                arrayOf(COLUMN_COMPONENT, COLUMN_LABEL, COLUMN_STATE),
                "$COLUMN_GROUP_ID = ?",
                arrayOf(groupId.toString()),
                null,
                null,
                "$COLUMN_RANK ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    apps.add(
                        IconGroupApp(
                            component = cursor.getString(0) ?: "",
                            label = cursor.getString(1) ?: "",
                            state = cursor.getInt(2),
                        ),
                    )
                }
            }
        } catch (t: Exception) {
            // Older backups have no icon group tables.
            FileLog.d(TAG, "Could not read icon group apps: ${t.message}")
        }
        return apps
    }

    fun writeApps(db: SQLiteDatabase, groupId: Int, apps: List<IconGroupApp>) {
        val inTransaction = db.inTransaction()
        if (!inTransaction) db.beginTransaction()
        try {
            db.delete(TABLE_APPS, "$COLUMN_GROUP_ID = ?", arrayOf(groupId.toString()))
            apps.forEachIndexed { rank, app ->
                val values = ContentValues()
                values.put(COLUMN_GROUP_ID, groupId)
                values.put(COLUMN_RANK, rank)
                values.put(COLUMN_COMPONENT, app.component)
                values.put(COLUMN_LABEL, app.label)
                values.put(COLUMN_STATE, app.state)
                db.insert(TABLE_APPS, null, values)
            }
            if (!inTransaction) db.setTransactionSuccessful()
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not write icon group apps", t)
        } finally {
            if (!inTransaction) db.endTransaction()
        }
    }

    /** Writes (or replaces) a group row and its apps. */
    fun writeGroup(db: SQLiteDatabase, groupId: Int, title: String, gridSize: Int, apps: List<IconGroupApp>) {
        try {
            val values = ContentValues()
            values.put("_id", groupId)
            values.put("title", title)
            values.put("gridSize", IconGroupRules.normalizeGridPreference(gridSize))
            db.insertWithOnConflict(TABLE_GROUPS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not write icon group row", t)
        }
        writeApps(db, groupId, apps)
    }

    /** Creates a new group row (used for icon group pages inside a widget stack). */
    fun createGroup(db: SQLiteDatabase, title: String, gridSize: Int, apps: List<IconGroupApp>): Int {
        var id = -1
        try {
            val values = ContentValues()
            values.put("title", title)
            values.put("gridSize", IconGroupRules.normalizeGridPreference(gridSize))
            id = db.insert(TABLE_GROUPS, null, values).toInt()
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not create icon group row", t)
        }
        if (id > 0) writeApps(db, id, apps)
        return id
    }

    fun readGridSize(db: SQLiteDatabase, groupId: Int): Int {
        try {
            db.query(
                TABLE_GROUPS,
                arrayOf("gridSize"),
                "_id = ?",
                arrayOf(groupId.toString()),
                null,
                null,
                null,
            ).use { cursor ->
                if (cursor.moveToFirst()) return IconGroupRules.normalizeGridPreference(cursor.getInt(0))
            }
        } catch (_: Exception) {
            // No icon group tables yet.
        }
        return IconGroupRules.AUTO_GRID
    }

    fun deleteGroup(db: SQLiteDatabase, groupId: Int) {
        try {
            db.delete(TABLE_APPS, "$COLUMN_GROUP_ID = ?", arrayOf(groupId.toString()))
            db.delete(TABLE_GROUPS, "_id = ?", arrayOf(groupId.toString()))
        } catch (t: Exception) {
            FileLog.d(TAG, "Could not delete icon group: ${t.message}")
        }
    }

    /** All icon groups in `icon_groups`, with their ordered apps. */
    fun readGroups(db: SQLiteDatabase): List<IconGroup> {
        val groups = ArrayList<IconGroup>()
        try {
            db.query(
                TABLE_GROUPS,
                arrayOf("_id", "title", "gridSize"),
                null,
                null,
                null,
                null,
                "_id ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    groups.add(
                        IconGroup(
                            id = id,
                            title = cursor.getString(1) ?: "",
                            gridSize = IconGroupRules.normalizeGridPreference(cursor.getInt(2)),
                            apps = readApps(db, id),
                        ),
                    )
                }
            }
        } catch (t: Exception) {
            FileLog.d(TAG, "Could not read icon groups: ${t.message}")
        }
        return groups
    }

    /** Standalone home screen group ids. */
    fun standaloneGroupIds(db: SQLiteDatabase): List<Int> {
        val ids = ArrayList<Int>()
        try {
            db.query(
                Favorites.TABLE_NAME,
                arrayOf(Favorites._ID),
                Favorites.ITEM_TYPE + " = ?",
                arrayOf(Favorites.ITEM_TYPE_ICON_GROUP.toString()),
                null,
                null,
                Favorites._ID + " ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) ids.add(cursor.getInt(0))
            }
        } catch (t: Exception) {
            FileLog.d(TAG, "Could not list icon groups: ${t.message}")
        }
        return ids
    }

    fun hasGroups(db: SQLiteDatabase): Boolean = standaloneGroupIds(db).isNotEmpty()

    fun hasGroups(context: Context): Boolean = db(context)?.let { hasGroups(it) } ?: false

    private fun db(context: Context): SQLiteDatabase? = try {
        LauncherAppState.getInstance(context).model.modelDbController.db
    } catch (t: Exception) {
        FileLog.d(TAG, "No launcher database: ${t.message}")
        null
    }

    fun readApps(context: Context, groupId: Int): List<IconGroupApp> =
        db(context)?.let { readApps(it, groupId) } ?: emptyList()

    fun readGridSize(context: Context, groupId: Int): Int =
        db(context)?.let { readGridSize(it, groupId) } ?: IconGroupRules.AUTO_GRID

    fun writeGroup(context: Context, groupId: Int, title: String, gridSize: Int, apps: List<IconGroupApp>) {
        db(context)?.let { writeGroup(it, groupId, title, gridSize, apps) }
    }

    fun createGroup(context: Context, title: String, gridSize: Int, apps: List<IconGroupApp>): Int =
        db(context)?.let { createGroup(it, title, gridSize, apps) } ?: -1

    fun deleteGroup(context: Context, groupId: Int) {
        db(context)?.let { deleteGroup(it, groupId) }
    }

    /** Groups that can receive an app from the long-press menu (standalone groups only). */
    fun readStandaloneGroups(context: Context): List<IconGroup> {
        val d = db(context) ?: return emptyList()
        val ids = standaloneGroupIds(d)
        if (ids.isEmpty()) return emptyList()
        val all = readGroups(d).associateBy { it.id }
        return ids.map { id ->
            all[id] ?: IconGroup(id = id, apps = readApps(d, id))
        }
    }
}
