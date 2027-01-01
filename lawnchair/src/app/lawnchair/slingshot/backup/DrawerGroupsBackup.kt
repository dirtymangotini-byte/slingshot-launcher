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
package app.lawnchair.slingshot.backup

import android.content.Context
import app.lawnchair.slingshot.categories.DrawerGroupsCodec
import app.lawnchair.slingshot.categories.GroupStore

/** Reads and writes the readable `drawer_groups.json` entry of a Slingshot backup. */
object DrawerGroupsBackup {
    fun snapshot(context: Context): DrawerGroupsCodec.Snapshot = DrawerGroupsCodec.Snapshot(
        groups = GroupStore.groups(context),
        categoryOverrides = GroupStore.overrides(context),
        sort = GroupStore.sort(context),
        alsoShowInDefault = GroupStore.alsoShowInDefault(context),
        autoPlaceEnabled = GroupStore.autoPlaceEnabled(context),
        autoPlaceRules = GroupStore.autoPlaceRules(context),
        hiddenDefaults = GroupStore.hiddenDefaults(context),
    )

    fun exportJson(context: Context): String = DrawerGroupsCodec.encode(snapshot(context))

    fun applyJson(context: Context, text: String): Boolean {
        val snapshot = DrawerGroupsCodec.decode(text) ?: return false
        GroupStore.restoreSnapshot(context, snapshot)
        return true
    }
}
