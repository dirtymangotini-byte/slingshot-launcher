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
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** Where a group comes from. Every entry in the drawer organiser is one of these. */
enum class GroupKind(val id: String) {
    CUSTOM("custom"),
    PROFILE("profile"),
    ALL_APPS("all"),
    CATEGORY("category"),
    ;

    companion object {
        fun fromId(id: String?): GroupKind =
            entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

/**
 * Slingshot 2.0.43: one model for every group in the app drawer. A group is a named set of
 * apps shown as a Tab or a Folder. Default groups (Personal, Work profile, All apps and the
 * built-in categories) use the same model as groups the user adds.
 */
data class DrawerGroup(
    val id: String,
    val name: String = "",
    val appKeys: List<String> = emptyList(),
    val style: AppGroupStyle = AppGroupStyle.TAB,
    val showInMainList: Boolean = true,
    val kind: GroupKind = GroupKind.CUSTOM,
)

/** Pure rules for the unified group model. No Android calls so unit tests run on the JVM. */
object DrawerGroups {

    const val PERSONAL = DrawerTabOrder.PERSONAL
    const val WORK = DrawerTabOrder.WORK
    const val ALL = AppCategories.ALL
    const val MAX_NAME_LENGTH = 32
    const val MAX_GROUPS = 40

    fun cleanName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME_LENGTH)

    private fun slug(name: String): String {
        val sb = StringBuilder()
        for (ch in name.lowercase()) {
            if (ch.isLetterOrDigit()) sb.append(ch) else if (sb.isNotEmpty() && sb.last() != '-') sb.append('-')
        }
        return sb.toString().trim('-').ifEmpty { "group" }
    }

    /** True for default groups that the user cannot delete. */
    fun isLocked(group: DrawerGroup): Boolean = when (group.kind) {
        GroupKind.PROFILE, GroupKind.ALL_APPS -> true
        GroupKind.CATEGORY -> AppCategories.isBuiltIn(group.id)
        GroupKind.CUSTOM -> false
    }

    /** Built-in defaults in their default display order. User groups are stored as CUSTOM. */
    fun defaultGroups(): List<DrawerGroup> = buildList {
        add(DrawerGroup(PERSONAL, kind = GroupKind.PROFILE, style = AppGroupStyle.TAB))
        add(DrawerGroup(WORK, kind = GroupKind.PROFILE, style = AppGroupStyle.TAB))
        add(DrawerGroup(ALL, kind = GroupKind.ALL_APPS, style = AppGroupStyle.TAB))
        AppCategories.BUILT_IN_ORDER.forEach { id ->
            add(DrawerGroup(id, kind = GroupKind.CATEGORY, style = AppGroupStyle.TAB))
        }
    }

    /** Keeps the stored order and stored fields, then adds any missing defaults at the end. */
    fun merge(stored: List<DrawerGroup>, defaults: List<DrawerGroup> = defaultGroups()): List<DrawerGroup> {
        val result = ArrayList<DrawerGroup>()
        val seen = HashSet<String>()
        stored.forEach { group ->
            if (group.id.isNotEmpty() && seen.add(group.id)) {
                val fallback = defaults.firstOrNull { it.id == group.id }
                result += if (fallback != null) {
                    group.copy(kind = fallback.kind, name = if (group.kind == GroupKind.CATEGORY && fallback.kind == GroupKind.CATEGORY) group.name else group.name)
                } else {
                    group
                }
            }
        }
        defaults.forEach { group ->
            if (seen.add(group.id)) result += group
        }
        return result
    }

    fun add(
        groups: List<DrawerGroup>,
        rawName: String,
        style: AppGroupStyle = AppGroupStyle.TAB,
    ): List<DrawerGroup> {
        val name = cleanName(rawName)
        if (groups.size >= MAX_GROUPS || name.isEmpty()) return groups
        if (groups.any { it.name.equals(name, ignoreCase = true) }) return groups
        val base = "tab:" + slug(name)
        var id = base
        var suffix = 2
        while (groups.any { it.id == id }) {
            id = "$base-$suffix"
            suffix++
        }
        return groups + DrawerGroup(id = id, name = name, style = style, kind = GroupKind.CUSTOM)
    }

    fun rename(groups: List<DrawerGroup>, id: String, rawName: String): List<DrawerGroup> {
        val name = cleanName(rawName)
        if (name.isEmpty()) return groups
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (isLocked(target)) return groups
        if (groups.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return groups
        return groups.map { if (it.id == id) it.copy(name = name) else it }
    }

    fun remove(groups: List<DrawerGroup>, id: String): List<DrawerGroup> {
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (isLocked(target)) return groups
        return groups.filterNot { it.id == id }
    }

    fun setStyle(groups: List<DrawerGroup>, id: String, style: AppGroupStyle): List<DrawerGroup> {
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (target.kind == GroupKind.PROFILE || target.kind == GroupKind.ALL_APPS) return groups
        return groups.map { if (it.id == id) it.copy(style = style) else it }
    }

    fun setShowInMainList(groups: List<DrawerGroup>, id: String, show: Boolean): List<DrawerGroup> {
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (target.kind == GroupKind.PROFILE || target.kind == GroupKind.ALL_APPS) return groups
        return groups.map { if (it.id == id) it.copy(showInMainList = show) else it }
    }

    /** Assigns or removes one app on one custom group. The list keeps the order the user set. */
    fun setApp(groups: List<DrawerGroup>, groupId: String, appKey: String, assigned: Boolean): List<DrawerGroup> {
        if (appKey.isEmpty()) return groups
        return groups.map { group ->
            if (group.id != groupId || group.kind == GroupKind.CATEGORY) {
                group
            } else if (assigned) {
                if (appKey in group.appKeys) group else group.copy(appKeys = group.appKeys + appKey)
            } else {
                group.copy(appKeys = group.appKeys - appKey)
            }
        }
    }

    fun move(groups: List<DrawerGroup>, id: String, targetIndex: Int): List<DrawerGroup> {
        val from = groups.indexOfFirst { it.id == id }
        if (from < 0) return groups
        val to = targetIndex.coerceIn(0, groups.lastIndex)
        if (from == to) return groups
        val copy = groups.toMutableList()
        val item = copy.removeAt(from)
        copy.add(to, item)
        return copy
    }

    fun moveToTop(groups: List<DrawerGroup>, id: String): List<DrawerGroup> = move(groups, id, 0)

    fun moveToBottom(groups: List<DrawerGroup>, id: String): List<DrawerGroup> = move(groups, id, groups.lastIndex)

    /** Drag and drop: puts [fromId] at the place of [toId]. */
    fun moveTo(groups: List<DrawerGroup>, fromId: String, toId: String): List<DrawerGroup> {
        val to = groups.indexOfFirst { it.id == toId }
        if (to < 0) return groups
        return move(groups, fromId, to)
    }

    /** Pure key-list move used by app lists inside a group. */
    fun moveKey(keys: List<String>, id: String, targetIndex: Int): List<String> {
        val from = keys.indexOf(id)
        if (from < 0) return keys
        val to = targetIndex.coerceIn(0, keys.lastIndex)
        if (from == to) return keys
        val copy = keys.toMutableList()
        val item = copy.removeAt(from)
        copy.add(to, item)
        return copy
    }

    fun moveKeyToTop(keys: List<String>, id: String): List<String> = moveKey(keys, id, 0)

    fun moveKeyToBottom(keys: List<String>, id: String): List<String> = moveKey(keys, id, keys.lastIndex)

    fun moveKeyTo(keys: List<String>, fromId: String, toId: String): List<String> {
        val to = keys.indexOf(toId)
        if (to < 0) return keys
        return moveKey(keys, fromId, to)
    }

    /** Component keys hidden from the main list by custom groups that turn that off. */
    fun hiddenFromMainList(groups: List<DrawerGroup>): Set<String> =
        groups.filter { !it.showInMainList && it.kind == GroupKind.CUSTOM }
            .flatMap { it.appKeys }
            .toSet()

    fun hiddenIds(groups: List<DrawerGroup>): Set<String> =
        groups.filter { !it.showInMainList && it.kind != GroupKind.PROFILE && it.kind != GroupKind.ALL_APPS }
            .map { it.id }
            .toSet()

    fun tabIds(groups: List<DrawerGroup>): Set<String> =
        groups.filter { it.style == AppGroupStyle.TAB }.map { it.id }.toSet()

    fun tabGroups(groups: List<DrawerGroup>, hasWork: Boolean): List<DrawerGroup> =
        groups.filter { it.style == AppGroupStyle.TAB && (it.id != WORK || hasWork) }

    fun folderGroups(groups: List<DrawerGroup>): List<DrawerGroup> =
        groups.filter { it.style == AppGroupStyle.FOLDER }

    /** Result of migrating the old category and app-group stores to the unified model. */
    data class MigrationResult(
        val groups: List<DrawerGroup>,
        val overrides: Map<String, String>,
        val sort: CategorySort,
    )

    /**
     * Pure migration of 2.0.42 settings: old tab order, custom app groups (tabs and folders),
     * user categories, category overrides and sort. User categories become normal custom
     * groups with their old overridden apps as members. No tab setup or app assignment is lost.
     */
    fun migrateLegacy(
        oldOrder: List<String>,
        fallbackCategoryOrder: List<String>,
        hasWork: Boolean,
        oldTabs: List<DrawerTab>,
        oldOverrides: Map<String, String>,
        userCategories: List<UserCategory>,
        sort: CategorySort,
    ): MigrationResult {
        val userNames = userCategories.associate { it.id to it.name }
        val categoryIds = AppCategories.BUILT_IN_ORDER.toSet()
        val order = if (oldOrder.isNotEmpty()) {
            oldOrder
        } else {
            DrawerTabOrder.defaultOrder(
                hasWork = hasWork,
                categoryOrder = fallbackCategoryOrder,
                groupTabIds = oldTabs.filter { it.style == AppGroupStyle.TAB }.map { it.id },
            )
        }
        val groups = ArrayList<DrawerGroup>()
        val seen = HashSet<String>()
        order.forEach { id ->
            if (!seen.add(id)) return@forEach
            when {
                id == PERSONAL -> groups += DrawerGroup(id, kind = GroupKind.PROFILE)
                id == WORK -> groups += DrawerGroup(id, kind = GroupKind.PROFILE)
                id == ALL -> groups += DrawerGroup(id, kind = GroupKind.ALL_APPS)
                id in categoryIds -> groups += DrawerGroup(id, kind = GroupKind.CATEGORY)
                id in userNames -> groups += DrawerGroup(
                    id = id,
                    name = userNames[id].orEmpty(),
                    appKeys = oldOverrides.filterValues { it == id }.keys.toList().sorted(),
                    kind = GroupKind.CUSTOM,
                )
                else -> {
                    val tab = oldTabs.firstOrNull { it.id == id }
                    if (tab != null) {
                        groups += DrawerGroup(
                            id = tab.id,
                            name = tab.name,
                            appKeys = tab.appKeys.toList(),
                            style = tab.style,
                            showInMainList = tab.showInMainList,
                            kind = GroupKind.CUSTOM,
                        )
                    }
                }
            }
        }
        // Folder groups were not part of the old shared tab order. Keep their old relative order.
        oldTabs.forEach { tab ->
            if (seen.add(tab.id)) {
                groups += DrawerGroup(
                    id = tab.id,
                    name = tab.name,
                    appKeys = tab.appKeys.toList(),
                    style = tab.style,
                    showInMainList = tab.showInMainList,
                    kind = GroupKind.CUSTOM,
                )
            }
        }
        val merged = merge(groups, defaultGroups())
        return MigrationResult(
            groups = merged,
            overrides = oldOverrides.filterValues { it in categoryIds },
            sort = sort,
        )
    }

    private fun b64(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()

    /** Text form for SharedPreferences. Every line is one group. */
    fun encode(groups: List<DrawerGroup>): String = buildString {
        for (group in groups.take(MAX_GROUPS)) {
            val keys = group.appKeys.joinToString(",") { b64(it) }
            appendLine(
                listOf(
                    group.id,
                    b64(group.name),
                    group.kind.id,
                    group.style.id,
                    if (group.showInMainList) "1" else "0",
                    keys,
                ).joinToString("\t"),
            )
        }
    }.trimEnd()

    fun decode(text: String?): List<DrawerGroup> {
        if (text.isNullOrBlank()) return defaultGroups()
        val groups = ArrayList<DrawerGroup>()
        val seen = HashSet<String>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 5) continue
            val id = parts[0]
            if (id.isEmpty() || !seen.add(id)) continue
            val name = unb64(parts[1]).orEmpty()
            val kind = GroupKind.fromId(parts[2])
            val style = AppGroupStyle.fromId(parts[3])
            val show = parts[4] != "0"
            val keys = parts.getOrNull(5).orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .mapNotNull { unb64(it) }
            val default = defaultGroups().firstOrNull { it.id == id }
            groups += DrawerGroup(
                id = id,
                name = name,
                appKeys = if (kind == GroupKind.CATEGORY) emptyList() else keys,
                style = if (default != null && (default.kind == GroupKind.PROFILE || default.kind == GroupKind.ALL_APPS)) {
                    AppGroupStyle.TAB
                } else {
                    style
                },
                showInMainList = if (default != null && (default.kind == GroupKind.PROFILE || default.kind == GroupKind.ALL_APPS)) {
                    true
                } else {
                    show
                },
                kind = default?.kind ?: kind,
            )
        }
        return merge(groups, defaultGroups()).take(MAX_GROUPS)
    }
}

/**
 * One store for all groups, their order, category overrides, sort and selected tab. Old
 * category and app-group settings are migrated once into `slingshot_groups.xml`; a backup of
 * the old files still migrates too.
 */
object GroupStore {
    const val PREFS_NAME = "slingshot_groups"
    private const val KEY_GROUPS = "groups_data"
    private const val KEY_OVERRIDES = "category_overrides"
    private const val KEY_SORT = "sort"
    private const val KEY_SELECTED = "selected_tab"
    private const val KEY_MIGRATED = "migrated_from_old_stores"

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

    /** Reads the old 2.0.42 settings once and writes the unified model. */
    private fun migrate(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_MIGRATED, false) || p.contains(KEY_GROUPS)) return

        val userCategories = runCatching { AppCategoryStore.userCategories(context) }.getOrDefault(emptyList())
        val oldOverrides = runCatching { AppCategoryStore.overrides(context) }.getOrDefault(emptyMap())
        val oldTabs = runCatching { DrawerTabStore.tabs(context) }.getOrDefault(emptyList())
        val hasWork = runCatching { DrawerTabOrderStore.hasWorkTab(context) }.getOrDefault(false)
        val oldOrder = runCatching {
            DrawerTabOrderStore.order(
                context,
                hasWork = hasWork,
                groupTabs = oldTabs.filter { it.style == AppGroupStyle.TAB },
            )
        }.getOrDefault(emptyList())
        val result = DrawerGroups.migrateLegacy(
            oldOrder = oldOrder,
            fallbackCategoryOrder = AppCategoryStore.baseOrder(context),
            hasWork = hasWork,
            oldTabs = oldTabs,
            oldOverrides = oldOverrides,
            userCategories = userCategories,
            sort = AppCategoryStore.sort(context),
        )

        val edit = p.edit()
            .putString(KEY_GROUPS, DrawerGroups.encode(result.groups))
            .putString(KEY_OVERRIDES, encodeOverrides(result.overrides))
            .putString(KEY_SORT, result.sort.id)
            .putBoolean(KEY_MIGRATED, true)
        runCatching { DrawerTabOrderStore.selectedTab(context) }.getOrNull()?.let {
            edit.putString(KEY_SELECTED, it)
        }
        edit.apply()
    }

    private fun encodeOverrides(map: Map<String, String>): String =
        map.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    private fun decodeOverrides(raw: String?): Map<String, String> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val map = HashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.length - 1) {
                map[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        return map
    }

    private fun load(context: Context): List<DrawerGroup> {
        migrate(context)
        val decoded = DrawerGroups.decode(prefs(context).getString(KEY_GROUPS, null))
        return DrawerGroups.merge(decoded, DrawerGroups.defaultGroups())
    }

    private fun save(context: Context, groups: List<DrawerGroup>) {
        prefs(context).edit().putString(KEY_GROUPS, DrawerGroups.encode(groups)).apply()
        notifyChanged()
    }

    fun groups(context: Context): List<DrawerGroup> = load(context)

    fun group(context: Context, id: String): DrawerGroup? = load(context).firstOrNull { it.id == id }

    fun label(context: Context, group: DrawerGroup): String {
        if (group.name.isNotBlank()) return group.name
        return when (group.id) {
            DrawerGroups.PERSONAL -> context.getString(R.string.all_apps_personal_tab)
            DrawerGroups.WORK -> context.getString(R.string.all_apps_work_tab)
            DrawerGroups.ALL -> context.getString(R.string.slingshot_category_all)
            else -> {
                val res = AppCategoryStore.builtInLabelRes(group.id)
                if (res != 0) context.getString(res) else group.id
            }
        }
    }

    fun groupCount(context: Context, group: DrawerGroup, appKeys: Set<String>, categoryOf: (String) -> String): Int =
        when (group.kind) {
            GroupKind.CUSTOM -> group.appKeys.count { it in appKeys }
            GroupKind.CATEGORY -> appKeys.count { categoryOf(it) == group.id }
            GroupKind.ALL_APPS -> appKeys.size
            GroupKind.PROFILE -> appKeys.size
        }

    fun addGroup(context: Context, rawName: String, style: AppGroupStyle = AppGroupStyle.TAB): DrawerGroup? {
        val current = load(context)
        val next = DrawerGroups.add(current, rawName, style)
        if (next.size == current.size) return null
        save(context, next)
        return next.last()
    }

    fun renameGroup(context: Context, id: String, rawName: String) {
        val current = load(context)
        val next = DrawerGroups.rename(current, id, rawName)
        if (next != current) save(context, next)
    }

    fun deleteGroup(context: Context, id: String) {
        val current = load(context)
        val next = DrawerGroups.remove(current, id)
        if (next == current) return
        val overrides = decodeOverrides(prefs(context).getString(KEY_OVERRIDES, null))
        if (overrides.values.any { it == id }) {
            prefs(context).edit().putString(KEY_OVERRIDES, encodeOverrides(overrides.filterValues { it != id })).apply()
        }
        save(context, next)
    }

    fun setGroupStyle(context: Context, id: String, style: AppGroupStyle) {
        val current = load(context)
        val next = DrawerGroups.setStyle(current, id, style)
        if (next != current) save(context, next)
    }

    fun setShowInMainList(context: Context, id: String, show: Boolean) {
        val current = load(context)
        val next = DrawerGroups.setShowInMainList(current, id, show)
        if (next != current) save(context, next)
    }

    fun moveGroup(context: Context, id: String, targetIndex: Int) {
        val current = load(context)
        val next = DrawerGroups.move(current, id, targetIndex)
        if (next != current) save(context, next)
    }

    fun moveGroupTo(context: Context, fromId: String, toId: String) {
        val current = load(context)
        val next = DrawerGroups.moveTo(current, fromId, toId)
        if (next != current) save(context, next)
    }

    fun moveGroupTop(context: Context, id: String) {
        val current = load(context)
        val next = DrawerGroups.moveToTop(current, id)
        if (next != current) save(context, next)
    }

    fun moveGroupBottom(context: Context, id: String) {
        val current = load(context)
        val next = DrawerGroups.moveToBottom(current, id)
        if (next != current) save(context, next)
    }

    fun resetGroupOrder(context: Context) {
        val current = load(context)
        val saved = DrawerGroups.decode(prefs(context).getString(KEY_GROUPS, null))
        val custom = saved.filter { it.kind == GroupKind.CUSTOM }
        // Built-ins go back to the default order; custom groups keep their settings and follow.
        val next = DrawerGroups.merge(DrawerGroups.defaultGroups() + custom, DrawerGroups.defaultGroups())
        if (next != current) save(context, next)
    }

    fun sort(context: Context): CategorySort {
        migrate(context)
        return CategorySort.fromId(prefs(context).getString(KEY_SORT, null))
    }

    fun setSort(context: Context, sort: CategorySort) {
        migrate(context)
        prefs(context).edit().putString(KEY_SORT, sort.id).apply()
        notifyChanged()
    }

    fun overrides(context: Context): Map<String, String> {
        migrate(context)
        return decodeOverrides(prefs(context).getString(KEY_OVERRIDES, null))
    }

    fun overrideFor(context: Context, componentKey: String): String? = overrides(context)[componentKey]

    fun setOverride(context: Context, componentKey: String, groupId: String) {
        val map = HashMap(overrides(context))
        map[componentKey] = groupId
        prefs(context).edit().putString(KEY_OVERRIDES, encodeOverrides(map)).apply()
        notifyChanged()
    }

    fun clearOverride(context: Context, componentKey: String) {
        val map = HashMap(overrides(context))
        if (map.remove(componentKey) != null) {
            prefs(context).edit().putString(KEY_OVERRIDES, encodeOverrides(map)).apply()
            notifyChanged()
        }
    }

    /** Adds or removes an app on any group. Category groups use the override map. */
    fun setGroupApp(context: Context, groupId: String, appKey: String, assigned: Boolean) {
        if (appKey.isEmpty()) return
        val target = group(context, groupId) ?: return
        if (target.kind == GroupKind.CATEGORY) {
            if (assigned) {
                setOverride(context, appKey, groupId)
            } else if (overrideFor(context, appKey) == groupId) {
                clearOverride(context, appKey)
            } else if (groupId != AppCategories.OTHER) {
                setOverride(context, appKey, AppCategories.OTHER)
            }
            return
        }
        val current = load(context)
        val next = DrawerGroups.setApp(current, groupId, appKey, assigned)
        if (next != current) save(context, next)
    }

    /** Saves the full ordered app key list of a custom group. */
    fun setGroupAppKeys(context: Context, groupId: String, keys: List<String>) {
        val current = load(context)
        val target = current.firstOrNull { it.id == groupId } ?: return
        if (target.kind != GroupKind.CUSTOM) return
        val next = current.map { if (it.id == groupId) it.copy(appKeys = keys.distinct()) else it }
        if (next != current) save(context, next)
    }

    /** Reorders the apps inside a custom group. */
    fun moveGroupApp(context: Context, groupId: String, fromKey: String, targetIndex: Int) {
        val current = load(context)
        val target = current.firstOrNull { it.id == groupId } ?: return
        if (target.kind != GroupKind.CUSTOM) return
        val nextKeys = DrawerGroups.moveKey(target.appKeys, fromKey, targetIndex)
        if (nextKeys == target.appKeys) return
        val next = current.map { if (it.id == groupId) it.copy(appKeys = nextKeys) else it }
        save(context, next)
    }

    /** Reorders the apps of any group with top and bottom move helpers. */
    fun moveGroupAppTop(context: Context, groupId: String, appKey: String) {
        val target = group(context, groupId) ?: return
        if (target.kind == GroupKind.CUSTOM) moveGroupApp(context, groupId, appKey, 0)
    }

    fun moveGroupAppBottom(context: Context, groupId: String, appKey: String) {
        val target = group(context, groupId) ?: return
        if (target.kind == GroupKind.CUSTOM) moveGroupApp(context, groupId, appKey, target.appKeys.lastIndex)
    }

    fun selectedTab(context: Context): String? {
        migrate(context)
        return prefs(context).getString(KEY_SELECTED, null)?.takeIf { it.isNotEmpty() }
    }

    fun setSelectedTab(context: Context, tabId: String): Boolean {
        migrate(context)
        if (tabId.isEmpty() || selectedTab(context) == tabId) return false
        prefs(context).edit().putString(KEY_SELECTED, tabId).apply()
        notifyChanged()
        return true
    }
}
