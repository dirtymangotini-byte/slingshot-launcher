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
package app.lawnchair.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Best-effort read-only counts from the launcher database inside a backup file. Old backups
 * may miss newer columns or tables; each count then returns null instead of failing the preview.
 * Nothing here changes the database file.
 */
object BackupDbCounter {

    fun count(context: Context, dbFile: File): BackupPreview {
        if (!dbFile.exists()) return BackupPreview()
        return try {
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val legacyRules = countOrNull(db, "SELECT COUNT(*) FROM prediction_rules")
                val customRules = countOrNull(db, "SELECT COUNT(*) FROM prediction_automation_rules")
                BackupPreview(
                    pages = countOrNull(
                        db,
                        "SELECT COUNT(DISTINCT screen) FROM favorites " +
                            "WHERE container = -100 AND screen >= 0",
                    ),
                    homeItems = countOrNull(db, "SELECT COUNT(*) FROM favorites WHERE container = -100"),
                    folders = countOrNull(
                        db,
                        "SELECT COUNT(*) FROM favorites WHERE container = -100 AND itemType = 2",
                    ),
                    iconGroups = countOrNull(db, "SELECT COUNT(*) FROM icon_groups")
                        ?: countOrNull(db, "SELECT COUNT(*) FROM favorites WHERE itemType = 13"),
                    widgetStacks = countOrNull(
                        db,
                        "SELECT COUNT(*) FROM favorites WHERE itemType = 12",
                    ),
                    stackPages = countOrNull(db, "SELECT COUNT(*) FROM widget_stack_pages"),
                    shortcuts = countOrNull(
                        db,
                        "SELECT COUNT(*) FROM favorites WHERE container = -100 AND itemType IN (1, 6)",
                    ),
                    freePlaced = countOrNull(
                        db,
                        "SELECT COUNT(*) FROM favorites WHERE container = -100 AND freeW > 0 AND freeH > 0",
                    ),
                    predictionRules = if (legacyRules == null && customRules == null) null else (legacyRules ?: 0) + (customRules ?: 0),
                    layoutCountsAvailable = true,
                )
            }
        } catch (_: Throwable) {
            // Not a readable launcher database (old or damaged backup): show no invented counts.
            BackupPreview()
        }
    }

    private fun countOrNull(db: SQLiteDatabase, sql: String): Int? = try {
        db.rawQuery(sql, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    } catch (_: Throwable) {
        null
    }
}
