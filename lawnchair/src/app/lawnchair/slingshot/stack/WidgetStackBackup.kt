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

import android.content.Context
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites

/**
 * Builds the readable `widget_stacks.json` entry for a `.slingshotbackup` from the launcher
 * database. `backup.zip` carries the same rows in `favorites` and `widget_stack_pages`.
 */
object WidgetStackBackup {
    fun exportJson(context: Context): String {
        val stacks = ArrayList<StackBackup>()
        try {
            val db = LauncherAppState.getInstance(context).model.modelDbController.db
            db.query(
                Favorites.TABLE_NAME,
                arrayOf(Favorites._ID, Favorites.OPTIONS),
                Favorites.ITEM_TYPE + " = ?",
                arrayOf(Favorites.ITEM_TYPE_WIDGET_STACK.toString()),
                null,
                null,
                Favorites._ID + " ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    val currentPage = cursor.getInt(1)
                    stacks.add(StackBackup(id, currentPage, WidgetStackDb.readPages(db, id)))
                }
            }
        } catch (_: Throwable) {
            // No database yet: write an empty, valid entry.
        }
        return WidgetStackCodec.encode(stacks)
    }
}
