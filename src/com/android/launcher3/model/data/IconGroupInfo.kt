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
package com.android.launcher3.model.data

import app.lawnchair.slingshot.home.IconGroupApp
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.util.ContentWriter

/**
 * Home screen item that shows two or more apps as a grid of small icons, each one tap away.
 *
 * `options` stores the grid size preference (0 auto, 2 or 3). The ordered apps live in
 * `icon_group_apps` (schema 36), keyed by the group id (`favorites._id`). [pendingApps] is only
 * set for a group that was just created and whose apps are still waiting for the model thread
 * to write them to the database.
 */
class IconGroupInfo() : ItemInfo() {
    @JvmField
    public var options: Int = 0

    @JvmField
    public var pendingApps: List<IconGroupApp>? = null

    init {
        itemType = Favorites.ITEM_TYPE_ICON_GROUP
        spanX = 1
        spanY = 1
    }

    override fun onAddToDatabase(writer: ContentWriter) {
        super.onAddToDatabase(writer)
        writer.put(Favorites.OPTIONS, options)
    }
}
