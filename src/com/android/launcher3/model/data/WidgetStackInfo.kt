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

import app.lawnchair.slingshot.stack.StackPage
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.util.ContentWriter

/**
 * Home screen item that holds two or more app widgets as pages.
 *
 * `options` stores the current page index. The pages live in `widget_stack_pages` (schema 35).
 * [pendingPages] is only set for a stack that was just created and whose pages are still waiting
 * for the model thread to write them to the database.
 */
class WidgetStackInfo() : ItemInfo() {
    public var options: Int = 0

    @JvmField
    public var pendingPages: List<StackPage>? = null

    init {
        itemType = Favorites.ITEM_TYPE_WIDGET_STACK
        spanX = 2
        spanY = 2
    }

    override fun onAddToDatabase(writer: ContentWriter) {
        super.onAddToDatabase(writer)
        writer.put(Favorites.OPTIONS, options)
    }
}
