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
package app.lawnchair.slingshot.stack

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.logging.FileLog

/**
 * SQLite access for the `widget_stack_pages` table (schema 35). A stack item lives in `favorites`
 * with `itemType = 12`; its pages live here, ordered by `rank`.
 */
object WidgetStackDb {
    private const val TAG = "WidgetStackDb"
    const val TABLE = "widget_stack_pages"

    const val COLUMN_STACK_ID = "stackId"
    const val COLUMN_RANK = "rank"
    const val COLUMN_APPWIDGET_ID = "appWidgetId"
    const val COLUMN_PROVIDER = "provider"
    const val COLUMN_LABEL = "label"
    const val COLUMN_STATE = "state"
    const val COLUMN_KIND = "kind"
    const val COLUMN_GROUP_ID = "groupId"

    const val CREATE_SQL = "CREATE TABLE IF NOT EXISTS $TABLE (" +
        "$COLUMN_STACK_ID INTEGER NOT NULL, " +
        "$COLUMN_RANK INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_APPWIDGET_ID INTEGER NOT NULL DEFAULT -1, " +
        "$COLUMN_PROVIDER TEXT, " +
        "$COLUMN_LABEL TEXT, " +
        "$COLUMN_STATE INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_KIND INTEGER NOT NULL DEFAULT 0, " +
        "$COLUMN_GROUP_ID INTEGER NOT NULL DEFAULT -1, " +
        "PRIMARY KEY ($COLUMN_STACK_ID, $COLUMN_RANK))"

    const val DROP_SQL = "DROP TABLE IF EXISTS $TABLE"

    fun createTable(db: SQLiteDatabase) {
        db.execSQL(CREATE_SQL)
    }

    fun dropTable(db: SQLiteDatabase) {
        db.execSQL(DROP_SQL)
    }

    /** Schema 36 upgrade: adds the icon group page columns to an existing stack table. */
    fun ensureColumns(db: SQLiteDatabase) {
        addColumn(db, COLUMN_KIND, "INTEGER NOT NULL DEFAULT 0")
        addColumn(db, COLUMN_GROUP_ID, "INTEGER NOT NULL DEFAULT -1")
    }

    private fun addColumn(db: SQLiteDatabase, column: String, definition: String) {
        try {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $column $definition")
        } catch (_: Exception) {
            // The column already exists (fresh install or repeated upgrade).
        }
    }

    fun readPages(db: SQLiteDatabase, stackId: Int): List<StackPage> {
        val pages = ArrayList<StackPage>()
        try {
            db.query(
                TABLE,
                arrayOf(
                    COLUMN_APPWIDGET_ID, COLUMN_PROVIDER, COLUMN_LABEL, COLUMN_STATE,
                    COLUMN_KIND, COLUMN_GROUP_ID,
                ),
                "$COLUMN_STACK_ID = ?",
                arrayOf(stackId.toString()),
                null,
                null,
                "$COLUMN_RANK ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    pages.add(
                        StackPage(
                            appWidgetId = cursor.getInt(0),
                            provider = cursor.getString(1) ?: "",
                            label = cursor.getString(2) ?: "",
                            state = cursor.getInt(3),
                            kind = cursor.getInt(4),
                            groupId = cursor.getInt(5),
                        ),
                    )
                }
            }
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not read stack pages", t)
        }
        return pages
    }

    fun writePages(db: SQLiteDatabase, stackId: Int, pages: List<StackPage>) {
        val inTransaction = db.inTransaction()
        if (!inTransaction) db.beginTransaction()
        try {
            db.delete(TABLE, "$COLUMN_STACK_ID = ?", arrayOf(stackId.toString()))
            pages.forEachIndexed { rank, page ->
                val values = ContentValues()
                values.put(COLUMN_STACK_ID, stackId)
                values.put(COLUMN_RANK, rank)
                values.put(COLUMN_APPWIDGET_ID, page.appWidgetId)
                values.put(COLUMN_PROVIDER, page.provider)
                values.put(COLUMN_LABEL, page.label)
                values.put(COLUMN_STATE, page.state)
                values.put(COLUMN_KIND, page.kind)
                values.put(COLUMN_GROUP_ID, page.groupId)
                db.insert(TABLE, null, values)
            }
            if (!inTransaction) db.setTransactionSuccessful()
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not write stack pages", t)
        } finally {
            if (!inTransaction) db.endTransaction()
        }
    }

    fun deletePages(db: SQLiteDatabase, stackId: Int) {
        try {
            db.delete(TABLE, "$COLUMN_STACK_ID = ?", arrayOf(stackId.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not delete stack pages", t)
        }
    }

    fun updateCurrentPage(db: SQLiteDatabase, stackId: Int, page: Int) {
        try {
            val values = ContentValues()
            values.put(Favorites.OPTIONS, page)
            db.update(Favorites.TABLE_NAME, values, Favorites._ID + " = ?", arrayOf(stackId.toString()))
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not save current stack page", t)
        }
    }

    fun resetForRestore(db: SQLiteDatabase) {
        try {
            db.execSQL(
                "UPDATE $TABLE SET $COLUMN_APPWIDGET_ID = -1, " +
                    "$COLUMN_STATE = ${StackPageState.NEEDS_BIND}",
            )
        } catch (t: Exception) {
            // Older backups have no stack table.
            FileLog.d(TAG, "No stack table to reset: ${t.message}")
        }
    }

    /** All stack ids on the home screen. */
    fun stackIds(db: SQLiteDatabase): List<Int> {
        val ids = ArrayList<Int>()
        try {
            db.query(
                Favorites.TABLE_NAME,
                arrayOf(Favorites._ID),
                Favorites.ITEM_TYPE + " = ?",
                arrayOf(Favorites.ITEM_TYPE_WIDGET_STACK.toString()),
                null,
                null,
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) ids.add(cursor.getInt(0))
            }
        } catch (t: Exception) {
            FileLog.e(TAG, "Could not list stacks", t)
        }
        return ids
    }

    fun hasStacks(db: SQLiteDatabase): Boolean = stackIds(db).isNotEmpty()

    /** Widget ids owned by stack pages, used so `removeGhostWidgets` keeps them alive. */
    fun stackWidgetIds(db: SQLiteDatabase): List<Int> {
        val ids = ArrayList<Int>()
        try {
            db.rawQuery(
                "SELECT $COLUMN_APPWIDGET_ID FROM $TABLE WHERE $COLUMN_APPWIDGET_ID > 0",
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) ids.add(cursor.getInt(0))
            }
        } catch (t: Throwable) {
            // Table missing before the upgrade completes.
        }
        return ids
    }

    private fun db(context: Context): SQLiteDatabase? = try {
        LauncherAppState.getInstance(context).model.modelDbController.db
    } catch (t: Exception) {
        FileLog.e(TAG, "No launcher database", t)
        null
    }

    fun hasStacks(context: Context): Boolean = db(context)?.let { hasStacks(it) } ?: false

    fun readPages(context: Context, stackId: Int): List<StackPage> =
        db(context)?.let { readPages(it, stackId) } ?: emptyList()

    fun writePages(context: Context, stackId: Int, pages: List<StackPage>) {
        db(context)?.let { writePages(it, stackId, pages) }
    }
}
