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
import android.content.SharedPreferences
import com.android.launcher3.R
import java.util.concurrent.CopyOnWriteArrayList

/** A category the user added. Its id starts with "user:". */
data class UserCategory(val id: String, val name: String)

/**
 * Settings and per-app category choices, all in one private SharedPreferences file on the
 * phone. A choice is stored by component key, so an app update keeps the user's category.
 * Nothing leaves the phone and there is no account.
 */
object AppCategoryStore {

    const val PREFS_NAME = "slingshot_app_categories"
    private const val KEY_ENABLED = "categories_enabled"
    private const val KEY_GROUPING = "categories_grouping"
    private const val KEY_SORT = "categories_sort"
    private const val KEY_OVERRIDES = "categories_overrides"
    private const val KEY_USER_CATEGORIES = "categories_user"
    private const val KEY_ORDER = "categories_order"

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun notifyChanged() {
        listeners.forEach { it() }
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        notifyChanged()
    }

    /**
     * Slingshot 2.0.35: no stored choice means Pages, so turning categories on actually filters
     * the drawer (a category tab bar) instead of leaving a flat A to Z list. An explicit Flat
     * choice is still honored.
     */
    fun defaultGrouping(): DrawerGrouping = DrawerGrouping.PAGES

    fun grouping(context: Context): DrawerGrouping =
        prefs(context).getString(KEY_GROUPING, null)?.let { DrawerGrouping.fromId(it) }
            ?: defaultGrouping()

    fun setGrouping(context: Context, grouping: DrawerGrouping) {
        prefs(context).edit().putString(KEY_GROUPING, grouping.id).apply()
        notifyChanged()
    }

    fun sort(context: Context): CategorySort =
        CategorySort.fromId(prefs(context).getString(KEY_SORT, null))

    fun setSort(context: Context, sort: CategorySort) {
        prefs(context).edit().putString(KEY_SORT, sort.id).apply()
        notifyChanged()
    }

    /** Component key -> category id, only for apps the user changed by hand. */
    fun overrides(context: Context): Map<String, String> {
        val raw = prefs(context).getString(KEY_OVERRIDES, null) ?: return emptyMap()
        val map = HashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.length - 1) {
                map[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        return map
    }

    fun overrideFor(context: Context, componentKey: String): String? = overrides(context)[componentKey]

    fun setOverride(context: Context, componentKey: String, categoryId: String) {
        val map = HashMap(overrides(context))
        map[componentKey] = categoryId
        saveOverrides(context, map)
        notifyChanged()
    }

    fun clearOverride(context: Context, componentKey: String) {
        val map = HashMap(overrides(context))
        if (map.remove(componentKey) != null) {
            saveOverrides(context, map)
            notifyChanged()
        }
    }

    private fun saveOverrides(context: Context, map: Map<String, String>) {
        val encoded = map.entries.joinToString("\n") { "${it.key}\t${it.value}" }
        prefs(context).edit().putString(KEY_OVERRIDES, encoded).apply()
    }

    fun userCategories(context: Context): List<UserCategory> {
        val raw = prefs(context).getString(KEY_USER_CATEGORIES, null) ?: return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.length - 1) {
                UserCategory(line.substring(0, tab), line.substring(tab + 1))
            } else {
                null
            }
        }.toList()
    }

    private fun saveUserCategories(context: Context, list: List<UserCategory>) {
        val encoded = list.joinToString("\n") { "${it.id}\t${it.name}" }
        prefs(context).edit().putString(KEY_USER_CATEGORIES, encoded).apply()
    }

    /**
     * Adds a category the user named. Returns null when the name is blank or already used.
     * The new category is added at the end of the order.
     */
    fun addUserCategory(context: Context, rawName: String): UserCategory? {
        val name = rawName.trim().replace(Regex("\\s+"), " ").take(32)
        if (name.isEmpty()) return null
        val existing = userCategories(context)
        val labels = labels(context)
        if (labels.values.any { it.equals(name, ignoreCase = true) }) return null
        val base = "user:" + slug(name)
        var id = base
        var suffix = 2
        while (id in AppCategories.BUILT_IN_ORDER || existing.any { it.id == id }) {
            id = "$base-$suffix"
            suffix++
        }
        saveUserCategories(context, existing + UserCategory(id, name))
        // order(context) already adds the new category once; adding id again made a duplicate.
        val order = order(context)
        saveOrder(context, order)
        notifyChanged()
        return UserCategory(id, name)
    }

    private fun slug(name: String): String {
        val sb = StringBuilder()
        for (ch in name.lowercase()) {
            if (ch.isLetterOrDigit()) sb.append(ch) else if (sb.isNotEmpty() && sb.last() != '-') sb.append('-')
        }
        return sb.toString().trim('-').ifEmpty { "category" }
    }

    /** Removes a user category. Apps in it go back to their suggested category. */
    fun removeUserCategory(context: Context, id: String) {
        if (AppCategories.isBuiltIn(id)) return
        saveUserCategories(context, userCategories(context).filterNot { it.id == id })
        saveOrder(context, order(context).filterNot { it == id })
        val map = HashMap(overrides(context))
        val changed = map.entries.removeAll { it.value == id }
        if (changed) saveOverrides(context, map)
        notifyChanged()
    }

    /** Every category id: built-in plus user-added. */
    fun allCategories(context: Context): List<String> =
        AppCategories.BUILT_IN_ORDER + userCategories(context).map { it.id }

    /** Category ids in their own saved order (before the shared drawer tab order). */
    fun baseOrder(context: Context): List<String> {
        val all = allCategories(context)
        val stored = prefs(context).getString(KEY_ORDER, null)
            ?.split(',')
            ?.map { it.trim() }
            .orEmpty()
        return mergeOrder(stored, all)
    }

    /** All category ids in the order the user set: built-in plus user-added. */
    fun order(context: Context): List<String> {
        val base = baseOrder(context)
        val storedTabs = DrawerTabOrderStore.storedOrder(context)
        if (storedTabs.isEmpty()) return base
        return mergeOrder(storedTabs.filter { it in base }, base)
    }

    /** Keeps the stored order, drops duplicates and unknown ids, and adds new ids once at the end. */
    internal fun mergeOrder(stored: List<String>, all: List<String>): List<String> {
        val result = ArrayList<String>(all.size)
        stored.forEach { id ->
            if (id.isNotEmpty() && id in all && id !in result) result.add(id)
        }
        all.forEach { id -> if (id !in result) result.add(id) }
        return result
    }

    private fun saveOrder(context: Context, order: List<String>) {
        prefs(context).edit().putString(KEY_ORDER, order.joinToString(",")).apply()
    }

    /** Removes the saved category order so the categories go back to the default order. */
    fun resetOrder(context: Context) {
        prefs(context).edit().remove(KEY_ORDER).apply()
        notifyChanged()
    }

    /**
     * Moves a category one step up (delta = -1) or down (delta = +1). 2.0.39: the categories and
     * the main tabs share one order, so the move is saved in the shared drawer tab order.
     */
    fun moveCategory(context: Context, id: String, delta: Int): Boolean {
        val categories = order(context)
        val index = categories.indexOf(id)
        if (index < 0) return false
        val target = (index + delta).coerceIn(0, categories.size - 1)
        if (target == index) return false
        val moved = categories.toMutableList()
        val item = moved.removeAt(index)
        moved.add(target, item)
        val all = allCategories(context)
        val current = DrawerTabOrderStore.order(context)
        val next = DrawerTabOrder.withCategoryOrder(current, all.toSet(), moved)
        if (next == current) return false
        DrawerTabOrderStore.saveOrder(context, next)
        return true
    }

    /** Id -> display name for every category: built-in names plus user names. */
    fun labels(context: Context): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (id in order(context)) {
            val user = if (AppCategories.isBuiltIn(id)) null else userCategories(context).firstOrNull { it.id == id }
            if (user != null) {
                map[id] = user.name
            } else {
                val res = builtInLabelRes(id)
                map[id] = if (res != 0) context.getString(res) else id
            }
        }
        return map
    }

    fun label(context: Context, id: String): String =
        if (id == AppCategories.ALL) {
            context.getString(R.string.slingshot_category_all)
        } else {
            labels(context)[id] ?: context.getString(R.string.slingshot_category_other)
        }

    fun builtInLabelRes(id: String): Int = when (id) {
        AppCategories.COMMUNICATION -> R.string.slingshot_category_communication
        AppCategories.MEDIA -> R.string.slingshot_category_media
        AppCategories.GAMES -> R.string.slingshot_category_games
        AppCategories.TOOLS -> R.string.slingshot_category_tools
        AppCategories.SHOPPING -> R.string.slingshot_category_shopping
        AppCategories.NEWS -> R.string.slingshot_category_news
        AppCategories.TRAVEL -> R.string.slingshot_category_travel
        AppCategories.HEALTH -> R.string.slingshot_category_health
        AppCategories.FINANCE -> R.string.slingshot_category_finance
        AppCategories.FOOD -> R.string.slingshot_category_food
        AppCategories.WORK -> R.string.slingshot_category_work
        AppCategories.OTHER -> R.string.slingshot_category_other
        else -> 0
    }
}
