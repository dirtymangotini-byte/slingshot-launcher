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
package app.lawnchair.slingshot.categories

import android.content.Context

/** Screen rectangle of one category target (a page tab or a section header). */
data class CategoryDropRect(
    val categoryId: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    fun contains(x: Int, y: Int): Boolean = x >= left && x < right && y >= top && y < bottom

    val area: Long get() = (right - left).toLong() * (bottom - top).toLong()
}

/**
 * Rules for dropping an app on a category page tab or a section header in the app drawer.
 * The drop writes the same per-app override that Edit categories writes, so the choice is kept
 * when the app updates. Small, pure rules so they can be unit tested on the JVM.
 */
object CategoryDrop {
    /** The category under the point. "All apps" is never a drop target. */
    fun targetAt(x: Int, y: Int, targets: List<CategoryDropRect>): String? =
        targets
            .filter { it.categoryId != AppCategories.ALL && it.contains(x, y) }
            .minByOrNull { it.area }
            ?.categoryId

    /** True when the app can move to that category. */
    fun canDrop(componentKey: String?, categoryId: String?): Boolean =
        !componentKey.isNullOrBlank() &&
            !categoryId.isNullOrBlank() &&
            categoryId != AppCategories.ALL

    /** Saves the drop. Returns false when the drop is not valid. */
    fun applyDrop(context: Context, componentKey: String?, categoryId: String?): Boolean {
        if (!canDrop(componentKey, categoryId)) return false
        AppCategoryStore.setOverride(context, componentKey!!, categoryId!!)
        return true
    }
}
