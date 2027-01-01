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
import com.android.launcher3.pm.UserCache
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 2.0.45: one tab row in the app drawer holds the Default tab, the Work tab, the category tabs
 * and the app group tabs. This object holds the pure rules for the shared tab order. Nothing
 * leaves the phone.
 */
object DrawerTabOrder {

    /** Legacy 2.0.44 id for the Personal tab. Only read to migrate old settings and backups. */
    const val PERSONAL = "profile:personal"

    /** Main tab for the work profile. It only shows when the device has work apps. */
    const val WORK = "profile:work"

    /** The first tab: the old All apps and Personal tabs combined. Its name is "Default". */
    const val ALL = AppCategories.ALL

    /** The default order: Default first, then Work, the categories and the app group tabs. */
    fun defaultOrder(
        hasWork: Boolean,
        categoryOrder: List<String>,
        groupTabIds: List<String>,
    ): List<String> {
        val ids = ArrayList<String>()
        ids.add(ALL)
        if (hasWork) ids.add(WORK)
        ids.addAll(categoryOrder)
        ids.addAll(groupTabIds)
        return ids.distinct()
    }

    /**
     * 2.0.45: replaces the legacy Personal id with Default and keeps the other tabs in their
     * order. A saved order with Personal first therefore starts with Default.
     */
    fun migrateLegacyOrder(order: List<String>): List<String> =
        order.map { if (it == PERSONAL) ALL else it }.distinct()

    /** Keeps the saved order for tabs that exist now, then adds any missing tab at the end. */
    fun merge(stored: List<String>, available: List<String>): List<String> {
        val result = ArrayList<String>(available.size)
        stored.forEach { id -> if (id in available && id !in result) result.add(id) }
        available.forEach { id -> if (id !in result) result.add(id) }
        return result
    }

    /** Moves [fromId] to the place of [toId]. Returns the same list when a move is not possible. */
    fun moveTo(order: List<String>, fromId: String, toId: String): List<String> {
        val from = order.indexOf(fromId)
        val to = order.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return order
        val copy = order.toMutableList()
        val item = copy.removeAt(from)
        copy.add(to, item)
        return copy
    }

    /** Returns the tab [step] places from [currentId], or null at either end of the row. */
    fun adjacent(order: List<String>, currentId: String, step: Int): String? {
        val index = order.indexOf(currentId)
        if (index < 0 || order.size < 2 || step == 0) return null
        val target = index + step
        if (target !in order.indices) return null
        return order[target]
    }

    /** Result of one sideways drawer swipe. [changed] is false at either end of the tab row. */
    data class TabSwipe(val tabId: String, val changed: Boolean)

    /** Returns the tab [step] places from [currentId], or [currentId] with changed=false at an end. */
    fun swipe(order: List<String>, currentId: String, step: Int): TabSwipe {
        val target = adjacent(order, currentId, step)
        return if (target == null) TabSwipe(currentId, false) else TabSwipe(target, true)
    }

    /**
     * Swipe direction in tab-row order: swipe left goes to the next tab in LTR, and to the
     * previous tab in RTL. Swipe right does the opposite.
     */
    fun swipeStep(swipeLeft: Boolean, rtl: Boolean): Int =
        if (swipeLeft != rtl) 1 else -1

    /**
     * Apps for one drawer tab: the Work tab shows work apps only, the other tabs show the
     * personal apps only. The Work tab is a filter in the normal drawer list.
     */
    fun <T> appsForTab(apps: List<T>, selectedId: String, isWork: (T) -> Boolean): List<T> =
        if (selectedId == WORK) apps.filter(isWork) else apps.filterNot(isWork)

    /** Moves one tab one or more steps up (delta < 0) or down (delta > 0). */
    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val index = order.indexOf(id)
        if (index < 0) return order
        val target = (index + delta).coerceIn(0, order.size - 1)
        if (target == index) return order
        val copy = order.toMutableList()
        val item = copy.removeAt(index)
        copy.add(target, item)
        return copy
    }

    /**
     * Puts the categories into [newCategories] while the other tabs (main tabs and app group tabs)
     * keep their places in the shared order.
     */
    fun withCategoryOrder(
        order: List<String>,
        allCategories: Set<String>,
        newCategories: List<String>,
    ): List<String> {
        val source = newCategories.filter { it in allCategories }
        var next = 0
        return order.map { id ->
            if (id in allCategories) source.getOrElse(next++) { id } else id
        }
    }

    /** True when the id is a category tab (All apps or a built-in or user category). */
    fun isCategoryTab(id: String, allCategories: Set<String>): Boolean = id in allCategories

    /** A folder belongs to the Work tab only when every app in it is a work profile app. */
    fun folderOwner(isWorkApp: List<Boolean>): String =
        if (isWorkApp.isNotEmpty() && isWorkApp.all { it }) WORK else ALL

    /** Display name for a tab id in settings. */
    fun label(
        context: Context,
        id: String,
        labels: Map<String, String>,
        groupTabs: List<DrawerTab>,
    ): String = when (id) {
        PERSONAL -> context.getString(R.string.slingshot_tab_default)
        WORK -> context.getString(R.string.all_apps_work_tab)
        ALL -> AppCategoryStore.label(context, ALL)
        else -> groupTabs.firstOrNull { it.id == id }?.name ?: labels[id] ?: id
    }
}

/**
 * Shared preferences for the tab order and the selected drawer tab. Both live in the
 * `slingshot_app_categories.xml` file, so they go into launcher backups with the categories.
 */
object DrawerTabOrderStore {
    private const val KEY_TAB_ORDER = "tab_order"
    private const val KEY_SELECTED_TAB = "selected_tab"

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(AppCategoryStore.PREFS_NAME, Context.MODE_PRIVATE)

    private fun notifyChanged() {
        listeners.forEach { it() }
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** The saved shared tab order. Empty when the user never changed it. */
    fun storedOrder(context: Context): List<String> =
        prefs(context).getString(KEY_TAB_ORDER, null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

    internal fun saveOrder(context: Context, order: List<String>) {
        prefs(context).edit().putString(KEY_TAB_ORDER, order.joinToString(",")).apply()
        notifyChanged()
    }

    /** True when the device has a work profile, so the Work main tab can be shown. */
    fun hasWorkTab(context: Context): Boolean = runCatching {
        val userCache = UserCache.INSTANCE.get(context)
        userCache.userProfiles.any { user -> userCache.getUserInfo(user).isWork }
    }.getOrDefault(false)

    /**
     * The shared order of every tab: main tabs, All apps, categories and app group tabs. Uses the
     * saved order when there is one and appends new tabs at the end.
     */
    fun order(
        context: Context,
        hasWork: Boolean = hasWorkTab(context),
        groupTabs: List<DrawerTab> = DrawerTabStore.tabs(context).filter { it.style == AppGroupStyle.TAB },
    ): List<String> {
        val defaults = DrawerTabOrder.defaultOrder(
            hasWork = hasWork,
            categoryOrder = AppCategoryStore.baseOrder(context),
            groupTabIds = groupTabs.map { it.id },
        )
        // 2.0.45: old saved orders may still contain the removed Personal tab.
        return DrawerTabOrder.merge(DrawerTabOrder.migrateLegacyOrder(storedOrder(context)), defaults)
    }

    /** Moves a dragged tab to the place of another tab and saves the order. */
    fun moveTabTo(context: Context, fromId: String, toId: String): Boolean {
        val current = order(context)
        val moved = DrawerTabOrder.moveTo(current, fromId, toId)
        if (moved == current) return false
        saveOrder(context, moved)
        return true
    }

    /** Moves a tab one step (or more) up or down and saves the order. */
    fun moveTab(context: Context, id: String, delta: Int): Boolean {
        val current = order(context)
        val moved = DrawerTabOrder.move(current, id, delta)
        if (moved == current) return false
        saveOrder(context, moved)
        return true
    }

    /** Restores the default order for tabs and categories. */
    fun resetOrder(context: Context) {
        prefs(context).edit().remove(KEY_TAB_ORDER).apply()
        AppCategoryStore.resetOrder(context)
        notifyChanged()
    }

    /** The remembered selected tab, or null when the user never picked one. */
    fun selectedTab(context: Context): String? =
        prefs(context).getString(KEY_SELECTED_TAB, null)
            ?.takeIf { it.isNotEmpty() }
            ?.let { if (it == DrawerTabOrder.PERSONAL) DrawerTabOrder.ALL else it }

    /** Saves the selected tab so the drawer opens on it again. */
    fun setSelectedTab(context: Context, tabId: String): Boolean {
        val target = if (tabId == DrawerTabOrder.PERSONAL) DrawerTabOrder.ALL else tabId
        if (target.isEmpty() || selectedTab(context) == target) return false
        prefs(context).edit().putString(KEY_SELECTED_TAB, target).apply()
        notifyChanged()
        return true
    }
}
