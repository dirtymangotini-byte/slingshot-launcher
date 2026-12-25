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

import android.content.Context
import com.android.launcher3.LauncherAppState

/**
 * Builds the readable `icon_groups.json` entry for a `.slingshotbackup` from the launcher
 * database. `backup.zip` carries the same rows in `icon_groups` and `icon_group_apps`, and
 * widget stacks reference their icon group pages in `widget_stack_pages`.
 */
object IconGroupBackupExporter {
    fun exportJson(context: Context): String {
        val groups = ArrayList<IconGroupBackup>()
        try {
            val db = LauncherAppState.getInstance(context).model.modelDbController.db
            IconGroupDb.readGroups(db).forEach { group ->
                groups.add(
                    IconGroupBackup(
                        groupId = group.id,
                        title = group.title,
                        gridSize = group.gridSize,
                        apps = group.apps,
                    ),
                )
            }
        } catch (_: Throwable) {
            // No database yet: write an empty, valid entry.
        }
        return IconGroupCodec.encode(groups)
    }
}
