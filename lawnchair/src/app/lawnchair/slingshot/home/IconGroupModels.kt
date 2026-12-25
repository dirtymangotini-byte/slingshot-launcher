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

/** State of one app inside an icon group. */
object IconGroupAppState {
    const val READY = 0

    /** The app is not installed (for example after a restore). Shown as a labelled placeholder. */
    const val MISSING = 1
}

/** One app of an icon group, in display order. */
data class IconGroupApp(
    val component: String = "",
    val label: String = "",
    val state: Int = IconGroupAppState.READY,
) {
    val flatComponent: String get() = component

    val packageName: String get() = component.substringBefore('/')
}

/** Result of looking at whether an app in a group is installed. */
enum class IconGroupAppStatus {
    READY,
    MISSING,
}

/** A saved icon group: title, grid size preference and its ordered apps. */
data class IconGroup(
    val id: Int = -1,
    val title: String = "",
    val gridSize: Int = IconGroupRules.AUTO_GRID,
    val apps: List<IconGroupApp> = emptyList(),
)

/**
 * Pure rules for home-screen icon groups. No Android types are used here so the rules can be
 * tested on the JVM.
 *
 * Layout rule:
 * - A 1x1 group shows a 2x2 grid (4 icons).
 * - A larger group shows more icons, up to 3x3 (9 icons), in a tidy grid.
 * - When there are more apps than slots, the last slot is a small "more" tile that opens the
 *   remaining apps as a list.
 * - The user can pick 2x2 or 3x3 in the editor when the item size allows it (3x3 needs at least
 *   2x2 cells). Automatic is the default.
 */
object IconGroupRules {
    const val MIN_APPS = 2
    const val AUTO_GRID = 0
    const val GRID_2 = 2
    const val GRID_3 = 3
    const val MAX_COLS = 3
    const val MAX_ROWS = 3

    fun normalizeGridPreference(value: Int): Int = when (value) {
        GRID_2 -> GRID_2
        GRID_3 -> GRID_3
        else -> AUTO_GRID
    }

    /** True when a group of this cell size can show a grid with [grid] columns and rows. */
    fun canUseGrid(spanX: Int, spanY: Int, grid: Int): Boolean = when (grid) {
        GRID_2 -> true
        GRID_3 -> spanX >= 2 && spanY >= 2
        else -> true
    }

    fun gridDims(spanX: Int, spanY: Int, preference: Int = AUTO_GRID): Pair<Int, Int> {
        val preference = normalizeGridPreference(preference)
        val autoCols = (spanX + 1).coerceIn(2, MAX_COLS)
        val autoRows = (spanY + 1).coerceIn(2, MAX_ROWS)
        if (preference == AUTO_GRID) return Pair(autoCols, autoRows)
        if (!canUseGrid(spanX, spanY, preference)) return Pair(2, 2)
        return Pair(preference.coerceAtMost(MAX_COLS), preference.coerceAtMost(MAX_ROWS))
    }

    fun capacity(spanX: Int, spanY: Int, preference: Int = AUTO_GRID): Int {
        val (cols, rows) = gridDims(spanX, spanY, preference)
        return cols * rows
    }

    /** Apps shown as small icon tiles. When there are more apps than slots, the last slot is "more". */
    fun visibleApps(apps: List<IconGroupApp>, capacity: Int): List<IconGroupApp> =
        if (apps.size <= capacity) apps else apps.take((capacity - 1).coerceAtLeast(1))

    fun hasMore(apps: List<IconGroupApp>, capacity: Int): Boolean = apps.size > capacity

    /** Apps behind the "more" tile. */
    fun moreApps(apps: List<IconGroupApp>, capacity: Int): List<IconGroupApp> =
        if (hasMore(apps, capacity)) apps.drop((capacity - 1).coerceAtLeast(1)) else emptyList()

    fun moreCount(apps: List<IconGroupApp>, capacity: Int): Int = moreApps(apps, capacity).size

    fun normalizeApps(apps: List<IconGroupApp>): List<IconGroupApp> =
        apps.filter { it.component.isNotBlank() || it.label.isNotBlank() }

    fun canCreateGroup(apps: List<IconGroupApp>): Boolean =
        normalizeApps(apps).map { it.component }.distinct().size >= MIN_APPS

    /** Adds an app once. Returns the same list when the component is already in the group. */
    fun addApp(apps: List<IconGroupApp>, app: IconGroupApp): List<IconGroupApp> {
        if (apps.any { it.component == app.component && app.component.isNotBlank() }) return apps
        if (app.component.isBlank()) return apps
        return apps + app
    }

    fun removeApp(apps: List<IconGroupApp>, index: Int): List<IconGroupApp> {
        if (index !in apps.indices) return apps
        return apps.filterIndexed { i, _ -> i != index }
    }

    fun removeAppByComponent(apps: List<IconGroupApp>, component: String): List<IconGroupApp> =
        apps.filterNot { it.component == component }

    /** Moves the app at [from] to [to] and keeps the other apps in order. */
    fun moveApp(apps: List<IconGroupApp>, from: Int, to: Int): List<IconGroupApp> {
        if (from !in apps.indices || apps.isEmpty()) return apps
        val target = to.coerceIn(0, apps.size - 1)
        if (target == from) return apps
        val mutable = apps.toMutableList()
        val app = mutable.removeAt(from)
        mutable.add(target, app)
        return mutable
    }

    fun appStatus(app: IconGroupApp, installed: Boolean): IconGroupAppStatus =
        if (installed) IconGroupAppStatus.READY else IconGroupAppStatus.MISSING

    /** Text for a missing app tile: keeps the saved name so the placeholder is labelled. */
    fun missingLabel(app: IconGroupApp): String =
        app.label.ifBlank { app.component.ifBlank { "App" } }

    /** Order-preserving apps returned when a group is ungrouped back to single icons. */
    fun ungroup(apps: List<IconGroupApp>): List<IconGroupApp> = normalizeApps(apps)
}

/** Storage for icon group apps. The SQLite implementation is [IconGroupDb]; tests use memory. */
interface IconGroupStorage {
    fun readApps(groupId: Int): List<IconGroupApp>
    fun writeApps(groupId: Int, apps: List<IconGroupApp>)
    fun deleteGroup(groupId: Int)
}

/** In-memory storage used by unit tests and as a safe fallback. */
class MemoryIconGroupStorage : IconGroupStorage {
    private val apps = LinkedHashMap<Int, MutableList<IconGroupApp>>()

    override fun readApps(groupId: Int): List<IconGroupApp> = apps[groupId]?.toList() ?: emptyList()

    override fun writeApps(groupId: Int, list: List<IconGroupApp>) {
        apps[groupId] = list.toMutableList()
    }

    override fun deleteGroup(groupId: Int) {
        apps.remove(groupId)
    }
}

/**
 * Icon group app persistence. App order is the list order and is written as `rank` by the
 * storage. The grid size preference is stored on the group item (`favorites.options`) or in
 * `icon_groups` for a group page inside a widget stack.
 */
class IconGroupRepository(private val storage: IconGroupStorage) {
    fun apps(groupId: Int): List<IconGroupApp> = IconGroupRules.normalizeApps(storage.readApps(groupId))

    fun saveApps(groupId: Int, apps: List<IconGroupApp>) {
        storage.writeApps(groupId, IconGroupRules.normalizeApps(apps))
    }

    fun addApp(groupId: Int, app: IconGroupApp): List<IconGroupApp> {
        val apps = IconGroupRules.addApp(apps(groupId), app)
        saveApps(groupId, apps)
        return apps
    }

    fun removeApp(groupId: Int, index: Int): List<IconGroupApp> {
        val apps = IconGroupRules.removeApp(apps(groupId), index)
        saveApps(groupId, apps)
        return apps
    }

    fun moveApp(groupId: Int, from: Int, to: Int): List<IconGroupApp> {
        val apps = IconGroupRules.moveApp(apps(groupId), from, to)
        saveApps(groupId, apps)
        return apps
    }

    /** Returns the apps in order and deletes the group. */
    fun ungroup(groupId: Int): List<IconGroupApp> {
        val apps = IconGroupRules.ungroup(apps(groupId))
        storage.deleteGroup(groupId)
        return apps
    }

    fun delete(groupId: Int) = storage.deleteGroup(groupId)
}
