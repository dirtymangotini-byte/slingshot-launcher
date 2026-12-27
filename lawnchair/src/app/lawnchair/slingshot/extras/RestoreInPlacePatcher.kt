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

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.android.launcher3.LauncherSettings
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Slingshot 2.0.33 "Restore in place": before the normal staged restore, rewrite the widget ids
 * in the backup's launcher.db for widgets that are still in the same cell, span and provider on
 * this phone. Widgets that moved or are new keep their backup ids and use today's staged path.
 * This only changes data; it does not touch widget hosts or add a wake lock.
 */
object RestoreInPlacePatcher {
    private const val TAG = "RestoreInPlace"

    fun patchPayload(context: Context, payload: File, enabled: Boolean): Int {
        if (!enabled || !payload.exists()) return 0
        val currentDb = context.getDatabasePath("launcher.db")
        if (!currentDb.exists()) return 0
        val current = readWidgets(currentDb, writable = false)
        if (current.isEmpty()) return 0
        val temp = File(payload.parentFile, payload.name + ".inplace")
        var mapped = 0
        try {
            ZipFile(payload).use { zip ->
                ZipOutputStream(temp.outputStream().buffered()).use { out ->
                    for (entry in zip.entries()) {
                        val copy = ZipEntry(entry.name)
                        if (entry.time >= 0) copy.time = entry.time
                        out.putNextEntry(copy)
                        if (entry.name.substringAfterLast('/') == "launcher.db") {
                            val dbFile = File(context.cacheDir, "restore_in_place_${System.nanoTime()}.db")
                            try {
                                zip.getInputStream(entry).use { input ->
                                    dbFile.outputStream().use { output -> input.copyTo(output) }
                                }
                                val backup = readWidgets(dbFile, writable = false)
                                val mapping = RestoreInPlacePolicy.mapping(backup, current)
                                mapped = mapping.size
                                if (mapping.isNotEmpty()) {
                                    applyMapping(dbFile, mapping)
                                }
                                out.write(dbFile.readBytes())
                            } finally {
                                dbFile.delete()
                            }
                        } else {
                            zip.getInputStream(entry).use { it.copyTo(out) }
                        }
                        out.closeEntry()
                    }
                }
            }
            if (mapped > 0) {
                if (!temp.renameTo(payload)) {
                    temp.copyTo(payload, overwrite = true)
                    temp.delete()
                }
            } else {
                temp.delete()
            }
            RestoreInPlace.lastMappedCount = mapped
            Log.d(TAG, "Restore in place mapped $mapped widget(s)")
        } catch (t: Throwable) {
            temp.delete()
            RestoreInPlace.lastMappedCount = 0
            Log.w(TAG, "Restore in place skipped; using staged restore", t)
        }
        return mapped
    }

    private fun readWidgets(dbFile: File, writable: Boolean): List<WidgetPlacement> {
        val flags = if (writable) SQLiteDatabase.OPEN_READWRITE else SQLiteDatabase.OPEN_READONLY
        return runCatching {
            SQLiteDatabase.openDatabase(dbFile.path, null, flags).use { db ->
                val columns = arrayOf(
                    LauncherSettings.Favorites.CONTAINER,
                    LauncherSettings.Favorites.SCREEN,
                    LauncherSettings.Favorites.CELLX,
                    LauncherSettings.Favorites.CELLY,
                    LauncherSettings.Favorites.SPANX,
                    LauncherSettings.Favorites.SPANY,
                    LauncherSettings.Favorites.APPWIDGET_ID,
                    LauncherSettings.Favorites.APPWIDGET_PROVIDER,
                )
                db.query(
                    LauncherSettings.Favorites.TABLE_NAME,
                    columns,
                    "${LauncherSettings.Favorites.ITEM_TYPE} IN (4, 5)",
                    null,
                    null,
                    null,
                    null,
                ).use { cursor ->
                    val result = ArrayList<WidgetPlacement>()
                    while (cursor.moveToNext()) {
                        val id = if (cursor.isNull(6)) -1 else cursor.getInt(6)
                        val provider = if (cursor.isNull(7)) "" else cursor.getString(7)
                        if (id <= 0) continue
                        result += WidgetPlacement(
                            container = cursor.getInt(0),
                            screen = cursor.getInt(1),
                            cellX = cursor.getInt(2),
                            cellY = cursor.getInt(3),
                            spanX = cursor.getInt(4),
                            spanY = cursor.getInt(5),
                            provider = provider,
                            widgetId = id,
                        )
                    }
                    result
                }
            }
        }.getOrElse {
            Log.w(TAG, "Could not read widgets", it)
            emptyList()
        }
    }

    private fun applyMapping(dbFile: File, mapping: Map<Int, Int>) {
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.beginTransaction()
            try {
                mapping.forEach { (backupId, currentId) ->
                    val values = ContentValues().apply {
                        put(LauncherSettings.Favorites.APPWIDGET_ID, currentId)
                    }
                    db.update(
                        LauncherSettings.Favorites.TABLE_NAME,
                        values,
                        "${LauncherSettings.Favorites.APPWIDGET_ID} = ?",
                        arrayOf(backupId.toString()),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
