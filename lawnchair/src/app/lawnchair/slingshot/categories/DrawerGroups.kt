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
 * apps shown as a Tab or a Folder. Default groups (Default, Work profile and the built-in
 * categories) use the same model as groups the user adds.
 *
 * Slingshot 2.0.43 (58): tabs are the top level. A Folder has a parent tab in [parentId].
 * Folders nest one level only: a folder cannot hold another folder. Apps can sit directly in
 * a tab, in a folder inside a tab, or stay in the default tab through the per-app flag.
 */
data class DrawerGroup(
    val id: String,
    val name: String = "",
    val appKeys: List<String> = emptyList(),
    val style: AppGroupStyle = AppGroupStyle.TAB,
    val showInMainList: Boolean = true,
    val kind: GroupKind = GroupKind.CUSTOM,
    val parentId: String? = null,
)

/** Where one app sits in a custom tab or folder. */
data class AppPlacement(
    val tabId: String?,
    val folderId: String?,
)

/** Pure rules for the unified group model. No Android calls so unit tests run on the JVM. */
object DrawerGroups {

    const val PERSONAL = DrawerTabOrder.PERSONAL
    const val WORK = DrawerTabOrder.WORK
    const val ALL = AppCategories.ALL
    const val OTHER = "tab:other"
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

    /**
     * 2.0.45 built-in defaults in their default display order: Default first, then Work and
     * the categories. User groups are stored as CUSTOM. Fresh installs never create Personal.
     */
    fun defaultGroups(): List<DrawerGroup> = buildList {
        add(DrawerGroup(ALL, kind = GroupKind.ALL_APPS, style = AppGroupStyle.TAB))
        add(DrawerGroup(WORK, kind = GroupKind.PROFILE, style = AppGroupStyle.TAB))
        AppCategories.BUILT_IN_ORDER.forEach { id ->
            add(DrawerGroup(id, kind = GroupKind.CATEGORY, style = AppGroupStyle.TAB))
        }
    }

    /**
     * 2.0.45: merges the legacy Personal tab into Default (id [ALL]) and removes Personal.
     * Default takes the place of Personal when Personal was first, folders that lived in
     * Personal move to Default, and every other tab keeps its place in the list.
     */
    fun migrateLegacyPersonal(groups: List<DrawerGroup>): List<DrawerGroup> {
        val personalIndex = groups.indexOfFirst { it.id == PERSONAL }
        if (personalIndex < 0) {
            return groups.map { group ->
                if (group.style == AppGroupStyle.FOLDER && group.parentId == PERSONAL) {
                    group.copy(parentId = ALL)
                } else {
                    group
                }
            }
        }
        val personal = groups[personalIndex]
        val allIndex = groups.indexOfFirst { it.id == ALL }
        val existingAll = groups.getOrNull(allIndex)
        val mergedAll = (existingAll ?: DrawerGroup(ALL, kind = GroupKind.ALL_APPS, style = AppGroupStyle.TAB)).copy(
            appKeys = ((existingAll?.appKeys ?: emptyList()) + personal.appKeys).distinct(),
            showInMainList = true,
            style = AppGroupStyle.TAB,
            parentId = null,
        )
        val placeAllAt = if (allIndex in 0 until personalIndex) allIndex else personalIndex
        val result = ArrayList<DrawerGroup>(groups.size - 1)
        groups.forEachIndexed { index, group ->
            when {
                group.id == ALL && index != placeAllAt -> Unit
                group.id == ALL -> result += mergedAll
                group.id == PERSONAL -> if (index == placeAllAt) result += mergedAll
                group.style == AppGroupStyle.FOLDER && group.parentId == PERSONAL -> result += group.copy(parentId = ALL)
                else -> result += group
            }
        }
        return result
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

    private fun uniqueName(groups: List<DrawerGroup>, base: String): String {
        if (groups.none { it.name.equals(base, ignoreCase = true) }) return base
        var index = 2
        while (groups.any { it.name.equals("$base $index", ignoreCase = true) }) index++
        return "$base $index"
    }

    private fun otherTab(groups: List<DrawerGroup>): DrawerGroup {
        val baseId = OTHER
        var id = baseId
        var suffix = 2
        while (groups.any { it.id == id }) {
            id = "$baseId-$suffix"
            suffix++
        }
        return DrawerGroup(
            id = id,
            name = uniqueName(groups, "Other"),
            style = AppGroupStyle.TAB,
            kind = GroupKind.CUSTOM,
        )
    }

    fun add(
        groups: List<DrawerGroup>,
        rawName: String,
        style: AppGroupStyle = AppGroupStyle.TAB,
        parentId: String? = null,
    ): List<DrawerGroup> {
        val name = cleanName(rawName)
        if (groups.size >= MAX_GROUPS || name.isEmpty()) return groups
        if (groups.any { it.name.equals(name, ignoreCase = true) }) return groups
        val base = (if (style == AppGroupStyle.FOLDER) "folder:" else "tab:") + slug(name)
        var id = base
        var suffix = 2
        while (groups.any { it.id == id }) {
            id = "$base-$suffix"
            suffix++
        }
        val parent = if (style == AppGroupStyle.FOLDER) {
            groups.firstOrNull { it.id == parentId && it.style == AppGroupStyle.TAB }?.id ?: return groups
        } else {
            null
        }
        return groups + DrawerGroup(id = id, name = name, style = style, kind = GroupKind.CUSTOM, parentId = parent)
    }

    /** Adds a tab at the end of the tab order. */
    fun addTab(groups: List<DrawerGroup>, rawName: String): List<DrawerGroup> =
        add(groups, rawName, AppGroupStyle.TAB)

    /** Adds a folder inside one tab. Folders nest one level only. */
    fun addFolder(groups: List<DrawerGroup>, parentTabId: String, rawName: String): List<DrawerGroup> =
        add(groups, rawName, AppGroupStyle.FOLDER, parentTabId)

    fun rename(groups: List<DrawerGroup>, id: String, rawName: String): List<DrawerGroup> {
        val name = cleanName(rawName)
        if (name.isEmpty()) return groups
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (isLocked(target)) return groups
        if (groups.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return groups
        return groups.map { if (it.id == id) it.copy(name = name) else it }
    }

    /**
     * Removes a custom group. A deleted folder leaves its apps on the phone. A deleted tab
     * moves its folders into the first remaining tab, or into a new Other tab when none remain,
     * so no folder or app assignment is lost.
     */
    fun remove(groups: List<DrawerGroup>, id: String): List<DrawerGroup> {
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (isLocked(target)) return groups
        var next = groups.filterNot { it.id == id }
        if (target.style == AppGroupStyle.TAB) {
            val children = next.filter { it.style == AppGroupStyle.FOLDER && it.parentId == id }
            if (children.isNotEmpty()) {
                val remainingTabs = next.filter { it.style == AppGroupStyle.TAB }
                val newParent = if (remainingTabs.isNotEmpty()) {
                    remainingTabs.first().id
                } else {
                    val other = otherTab(next)
                    next = next + other
                    other.id
                }
                next = next.map {
                    if (it.style == AppGroupStyle.FOLDER && it.parentId == id) it.copy(parentId = newParent) else it
                }
            }
        }
        return next
    }

    /**
     * Makes sure every folder has one valid parent tab. A folder with no parent goes into the
     * first tab, or into a new Other tab when there is no tab at all. A folder never holds a
     * folder: a nested parent is replaced by the tab above it, or by the first tab.
     */
    fun normalize(groups: List<DrawerGroup>): List<DrawerGroup> {
        if (groups.isEmpty()) return groups
        var list = groups.toList()
        var tabs = list.filter { it.style == AppGroupStyle.TAB }
        if (tabs.isEmpty()) {
            val other = otherTab(list)
            list = listOf(other) + list
            tabs = listOf(other)
        }
        val primaryTab = tabs.first().id
        return list.map { group ->
            if (group.style != AppGroupStyle.FOLDER) {
                if (group.parentId != null) group.copy(parentId = null) else group
            } else {
                var parent = group.parentId
                val seen = HashSet<String>()
                var valid: String? = null
                while (parent != null && seen.add(parent)) {
                    val node = list.firstOrNull { it.id == parent }
                    if (node != null && node.style == AppGroupStyle.TAB && node.id != group.id) {
                        valid = node.id
                        break
                    }
                    parent = node?.parentId
                }
                val chosen = valid ?: primaryTab
                if (group.parentId == chosen) group else group.copy(parentId = chosen)
            }
        }
    }

    /**
     * Changes a group between Tab and Folder. A new folder gets a parent tab (the first other
     * tab, or a new Other tab when it is the only tab). Child folders of a tab that becomes a
     * folder move up to that same parent tab, so folders stay one level deep.
     */
    fun setStyle(groups: List<DrawerGroup>, id: String, style: AppGroupStyle): List<DrawerGroup> {
        val target = groups.firstOrNull { it.id == id } ?: return groups
        if (target.kind == GroupKind.PROFILE || target.kind == GroupKind.ALL_APPS) return groups
        if (target.style == style) return groups
        if (style == AppGroupStyle.TAB) {
            return normalize(groups.map { if (it.id == id) it.copy(style = AppGroupStyle.TAB, parentId = null) else it })
        }
        var next = groups.toList()
        val otherTabs = next.filter { it.style == AppGroupStyle.TAB && it.id != id }
        val parent = if (otherTabs.isNotEmpty()) {
            otherTabs.first().id
        } else {
            val other = otherTab(next)
            next = next + other
            other.id
        }
        next = next.map { group ->
            when {
                group.id == id -> group.copy(style = AppGroupStyle.FOLDER, parentId = parent)
                group.style == AppGroupStyle.FOLDER && group.parentId == id -> group.copy(parentId = parent)
                else -> group
            }
        }
        return normalize(next)
    }

    fun setParent(groups: List<DrawerGroup>, folderId: String, tabId: String): List<DrawerGroup> {
        val folder = groups.firstOrNull { it.id == folderId } ?: return groups
        if (folder.style != AppGroupStyle.FOLDER) return groups
        val tab = groups.firstOrNull { it.id == tabId } ?: return groups
        if (tab.style != AppGroupStyle.TAB || tab.id == folderId) return groups
        if (folder.parentId == tab.id) return groups
        return groups.map { if (it.id == folderId) it.copy(parentId = tab.id) else it }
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

    /** Finds where an app sits in the custom tab/folder tree. */
    fun placementFor(groups: List<DrawerGroup>, appKey: String): AppPlacement? {
        if (appKey.isEmpty()) return null
        val tab = groups.firstOrNull { it.style == AppGroupStyle.TAB && it.kind == GroupKind.CUSTOM && appKey in it.appKeys }
        if (tab != null) return AppPlacement(tabId = tab.id, folderId = null)
        val folder = groups.firstOrNull { it.style == AppGroupStyle.FOLDER && it.kind == GroupKind.CUSTOM && appKey in it.appKeys }
        if (folder != null) return AppPlacement(tabId = folder.parentId, folderId = folder.id)
        return null
    }

    /**
     * Places an app into one tab, or into one folder inside that tab. The app leaves every
     * other custom tab and folder first, so one app has one placement. Choosing a default or
     * category tab removes the app from custom groups and leaves it in the normal app list.
     */
    fun placeApp(
        groups: List<DrawerGroup>,
        appKey: String,
        tabId: String,
        folderId: String?,
    ): List<DrawerGroup> {
        if (appKey.isEmpty()) return groups
        val tab = groups.firstOrNull { it.id == tabId && it.style == AppGroupStyle.TAB } ?: return groups
        val folder = if (folderId != null) {
            groups.firstOrNull {
                it.id == folderId &&
                    it.style == AppGroupStyle.FOLDER &&
                    it.kind == GroupKind.CUSTOM &&
                    it.parentId == tab.id
            } ?: return groups
        } else {
            null
        }
        val next = groups.map { group ->
            if (group.kind == GroupKind.CUSTOM && (group.style == AppGroupStyle.TAB || group.style == AppGroupStyle.FOLDER)) {
                if (appKey in group.appKeys) group.copy(appKeys = group.appKeys - appKey) else group
            } else {
                group
            }
        }
        if (folder != null) {
            return next.map { group ->
                if (group.id == folder.id) group.copy(appKeys = group.appKeys + appKey) else group
            }
        }
        if (tab.kind != GroupKind.CUSTOM) return next
        return next.map { group ->
            if (group.id == tab.id) group.copy(appKeys = group.appKeys + appKey) else group
        }
    }

    /** Tabs that can take a manual app placement. The Work profile tab is not a pick target. */
    fun placementTabs(groups: List<DrawerGroup>): List<DrawerGroup> =
        groups.filter { it.style == AppGroupStyle.TAB && it.kind != GroupKind.PROFILE }

    /** Custom folders inside one tab that can hold an app. */
    fun placementFolders(groups: List<DrawerGroup>, tabId: String): List<DrawerGroup> =
        foldersInTab(groups, tabId).filter { it.kind == GroupKind.CUSTOM }

    /**
     * The radio state for the Placement screen: a custom tab/folder placement, else a chosen
     * category tab, else the Default tab.
     */
    fun selectedPlacement(
        groups: List<DrawerGroup>,
        appKey: String,
        categoryOverride: String? = null,
    ): AppPlacement {
        val placement = placementFor(groups, appKey)
        if (placement != null) return placement
        val category = categoryOverride?.takeIf { id ->
            groups.any { it.id == id && it.style == AppGroupStyle.TAB && it.kind == GroupKind.CATEGORY }
        }
        return AppPlacement(tabId = category ?: ALL, folderId = null)
    }

    /** Per-app override: the app stays in the default tab even when its group hides apps there. */
    fun setAlsoShowInDefault(keys: Set<String>, appKey: String, show: Boolean): Set<String> {
        if (appKey.isEmpty()) return keys
        return if (show) keys + appKey else keys - appKey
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

    private fun reorderSlots(
        groups: List<DrawerGroup>,
        slots: List<Int>,
        from: Int,
        to: Int,
    ): List<DrawerGroup> {
        if (from !in slots.indices || to !in slots.indices || from == to) return groups
        val items = slots.map { groups[it] }.toMutableList()
        val moved = items.removeAt(from)
        items.add(to, moved)
        val copy = groups.toMutableList()
        slots.forEachIndexed { index, slot -> copy[slot] = items[index] }
        return copy
    }

    /** Tabs are the top level. Reorder one tab among the tabs, keeping folder positions. */
    fun moveTabAt(groups: List<DrawerGroup>, id: String, targetIndex: Int): List<DrawerGroup> {
        val slots = groups.indices.filter { groups[it].style == AppGroupStyle.TAB }
        val from = slots.indexOfFirst { groups[it].id == id }
        if (from < 0 || slots.isEmpty()) return groups
        return reorderSlots(groups, slots, from, targetIndex.coerceIn(0, slots.lastIndex))
    }

    fun moveTabTop(groups: List<DrawerGroup>, id: String): List<DrawerGroup> = moveTabAt(groups, id, 0)

    fun moveTabBottom(groups: List<DrawerGroup>, id: String): List<DrawerGroup> {
        val lastTab = groups.count { it.style == AppGroupStyle.TAB } - 1
        return moveTabAt(groups, id, lastTab.coerceAtLeast(0))
    }

    fun moveTabTo(groups: List<DrawerGroup>, fromId: String, toId: String): List<DrawerGroup> {
        val tabs = groups.filter { it.style == AppGroupStyle.TAB }
        val to = tabs.indexOfFirst { it.id == toId }
        if (to < 0) return groups
        return moveTabAt(groups, fromId, to)
    }

    /** Reorders one folder among the folders of its parent tab. */
    fun moveFolderAt(groups: List<DrawerGroup>, folderId: String, targetIndex: Int): List<DrawerGroup> {
        val folder = groups.firstOrNull { it.id == folderId } ?: return groups
        if (folder.style != AppGroupStyle.FOLDER) return groups
        val parentId = folder.parentId
        val slots = groups.indices.filter {
            groups[it].style == AppGroupStyle.FOLDER && groups[it].parentId == parentId
        }
        val from = slots.indexOfFirst { groups[it].id == folderId }
        if (from < 0 || slots.isEmpty()) return groups
        return reorderSlots(groups, slots, from, targetIndex.coerceIn(0, slots.lastIndex))
    }

    fun moveFolderTop(groups: List<DrawerGroup>, folderId: String): List<DrawerGroup> =
        moveFolderAt(groups, folderId, 0)

    fun moveFolderBottom(groups: List<DrawerGroup>, folderId: String): List<DrawerGroup> {
        val folder = groups.firstOrNull { it.id == folderId } ?: return groups
        val count = groups.count { it.style == AppGroupStyle.FOLDER && it.parentId == folder.parentId }
        return moveFolderAt(groups, folderId, (count - 1).coerceAtLeast(0))
    }

    fun moveFolderTo(groups: List<DrawerGroup>, fromId: String, toId: String): List<DrawerGroup> {
        val from = groups.firstOrNull { it.id == fromId } ?: return groups
        val to = groups.firstOrNull { it.id == toId } ?: return groups
        if (from.style != AppGroupStyle.FOLDER || to.style != AppGroupStyle.FOLDER) return groups
        if (from.parentId != to.parentId) return groups
        val siblings = groups.filter { it.style == AppGroupStyle.FOLDER && it.parentId == from.parentId }
        val toIndex = siblings.indexOfFirst { it.id == toId }
        if (toIndex < 0) return groups
        return moveFolderAt(groups, fromId, toIndex)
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

    /**
     * Component keys hidden from the main list by custom tabs and folders that turn that off.
     * A per-app flag in [alsoShowInDefault] keeps that app visible in the default tab.
     */
    fun hiddenFromMainList(
        groups: List<DrawerGroup>,
        alsoShowInDefault: Set<String> = emptySet(),
    ): Set<String> =
        groups.filter { !it.showInMainList && it.kind == GroupKind.CUSTOM }
            .flatMap { it.appKeys }
            .filterNot { it in alsoShowInDefault }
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

    fun foldersInTab(groups: List<DrawerGroup>, tabId: String): List<DrawerGroup> =
        groups.filter { it.style == AppGroupStyle.FOLDER && it.parentId == tabId }

    /** Result of migrating the old category and app-group stores to the unified model. */
    data class MigrationResult(
        val groups: List<DrawerGroup>,
        val overrides: Map<String, String>,
        val sort: CategorySort,
    )

    /**
     * Pure migration of 2.0.42 settings: old tab order, custom app groups (tabs and folders),
     * user categories, category overrides and sort. User categories become normal custom
     * groups with their old overridden apps as members. Folders without a parent move into
     * the first tab, or a new Other tab when there is no tab. No app assignment is lost.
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
            // 2.0.45: the old Personal tab is now Default. Keeping its slot keeps Default first.
            DrawerTabOrder.migrateLegacyOrder(oldOrder)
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
                id == PERSONAL -> Unit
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
        val merged = normalize(merge(groups, defaultGroups()))
        return MigrationResult(
            groups = merged,
            overrides = oldOverrides.filterValues { it in categoryIds },
            sort = sort,
        )
    }

    /** A new app placeholder used by the placement health screen. */
    data class PlacementHealth(
        val onlyDefault: List<String>,
        val emptyTabs: List<String>,
        val emptyFolders: List<String>,
        val hiddenApps: List<String>,
        val missingKeys: List<String>,
        val folderCount: Int,
        val flaggedApps: List<String>,
    )

    /**
     * Pure summary of a drawer layout against the installed app keys. Default profile and
     * All apps tabs are never treated as empty because they always carry a fixed meaning.
     */
    fun placementHealth(
        groups: List<DrawerGroup>,
        installedKeys: Set<String>,
        alsoShow: Set<String> = emptySet(),
        categoryOf: (String) -> String = { OTHER },
    ): PlacementHealth {
        fun resolved(group: DrawerGroup): Set<String> = when (group.kind) {
            GroupKind.CUSTOM -> group.appKeys.filter { it in installedKeys }.toSet()
            GroupKind.CATEGORY -> installedKeys.filter { categoryOf(it) == group.id }.toSet()
            GroupKind.ALL_APPS, GroupKind.PROFILE -> installedKeys
        }
        val folderKeysByParent = groups.filter { it.style == AppGroupStyle.FOLDER }
            .groupBy { it.parentId }
            .mapValues { (_, folders) -> folders.flatMap { resolved(it) }.toSet() }
        val emptyTabs = groups.filter { it.style == AppGroupStyle.TAB }
            .filter { it.kind != GroupKind.PROFILE && it.kind != GroupKind.ALL_APPS }
            .filter { resolved(it).isEmpty() && folderKeysByParent[it.id].isNullOrEmpty() }
            .map { it.id }
        val emptyFolders = groups.filter { it.style == AppGroupStyle.FOLDER && it.kind == GroupKind.CUSTOM }
            .filter { resolved(it).isEmpty() }
            .map { it.id }
        val customMembers = groups.filter { it.kind == GroupKind.CUSTOM }
            .flatMap { it.appKeys }.toSet()
        val onlyDefault = installedKeys.filterNot { it in customMembers }.sorted()
        val missingKeys = groups.filter { it.kind == GroupKind.CUSTOM }
            .flatMap { it.appKeys }.distinct().filterNot { it in installedKeys }.sorted()
        val hidden = hiddenFromMainList(groups, alsoShow)
            .filter { it in installedKeys }.sorted()
        return PlacementHealth(
            onlyDefault = onlyDefault,
            emptyTabs = emptyTabs,
            emptyFolders = emptyFolders,
            hiddenApps = hidden,
            missingKeys = missingKeys,
            folderCount = groups.count { it.style == AppGroupStyle.FOLDER },
            flaggedApps = alsoShow.filter { it in installedKeys }.sorted(),
        )
    }

    /** Places several apps with one layout change, used by bulk move and imports. */
    fun placeApps(
        groups: List<DrawerGroup>,
        appKeys: Collection<String>,
        tabId: String,
        folderId: String? = null,
    ): List<DrawerGroup> {
        var next = groups
        appKeys.forEach { key -> next = placeApp(next, key, tabId, folderId) }
        return next
    }

    /**
     * Applies an auto-place rule: the new app goes directly into a custom tab, or into a folder
     * inside its parent tab. Default tabs leave the app in the normal drawer list.
     */
    fun autoPlace(
        groups: List<DrawerGroup>,
        appKey: String,
        ruleGroupId: String?,
    ): List<DrawerGroup> {
        if (appKey.isEmpty() || ruleGroupId.isNullOrEmpty()) return groups
        val target = groups.firstOrNull { it.id == ruleGroupId && it.kind == GroupKind.CUSTOM } ?: return groups
        return when (target.style) {
            AppGroupStyle.TAB -> placeApp(groups, appKey, target.id, null)
            AppGroupStyle.FOLDER -> target.parentId?.let { placeApp(groups, appKey, it, target.id) } ?: groups
        }
    }

    /** One imported drawer tab or drawer folder from another launcher, for example Nova. */
    data class ImportedGroup(
        val name: String,
        val folder: Boolean,
        val appKeys: List<String> = emptyList(),
    )

    /**
     * Adds imported tabs and folders to the current layout. Imported tabs become custom tabs;
     * imported folders become folders inside the first imported tab (or a new Folders tab).
     * Existing groups with the same name are reused so an import can run twice safely.
     */
    fun importGroups(groups: List<DrawerGroup>, imported: List<ImportedGroup>): List<DrawerGroup> {
        if (imported.isEmpty()) return groups
        var next = groups
        val tabIds = LinkedHashMap<String, String>()
        fun ensureTab(rawName: String): String? {
            val name = cleanName(rawName).ifEmpty { "Imported" }
            next.firstOrNull { it.kind == GroupKind.CUSTOM && it.style == AppGroupStyle.TAB && it.name.equals(name, ignoreCase = true) }
                ?.let { return it.id }
            val added = addTab(next, name)
            if (added.size == next.size) return null
            next = added
            return added.last().id
        }
        imported.filterNot { it.folder }.forEach { item ->
            val tabId = ensureTab(item.name) ?: return@forEach
            tabIds[item.name] = tabId
            next = placeApps(next, item.appKeys, tabId, null)
        }
        val folders = imported.filter { it.folder }
        if (folders.isNotEmpty()) {
            val firstTab = tabIds.values.firstOrNull()
                ?: next.firstOrNull { it.kind == GroupKind.CUSTOM && it.style == AppGroupStyle.TAB }?.id
                ?: ensureTab("Folders")
                ?: return next
            folders.forEach { item ->
                val name = cleanName(item.name).ifEmpty { "Folder" }
                val existing = next.firstOrNull {
                    it.kind == GroupKind.CUSTOM && it.style == AppGroupStyle.FOLDER &&
                        it.parentId == firstTab && it.name.equals(name, ignoreCase = true)
                }
                val folderId = existing?.id ?: run {
                    val added = addFolder(next, firstTab, name)
                    if (added.size == next.size) return@run null
                    next = added
                    added.last().id
                }
                if (folderId != null) {
                    next = placeApps(next, item.appKeys, firstTab, folderId)
                }
            }
        }
        return next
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
                    b64(group.parentId.orEmpty()),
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
            val lockedTab = default != null && (default.kind == GroupKind.PROFILE || default.kind == GroupKind.ALL_APPS)
            val parent = unb64(parts.getOrNull(6).orEmpty())?.takeIf { it.isNotBlank() }
            groups += DrawerGroup(
                id = id,
                name = name,
                appKeys = if (kind == GroupKind.CATEGORY) emptyList() else keys,
                style = if (lockedTab) AppGroupStyle.TAB else style,
                showInMainList = if (lockedTab) true else show,
                kind = default?.kind ?: kind,
                parentId = if (lockedTab) null else parent,
            )
        }
        // 2.0.45: old saved data may still have the Personal tab; merge it into Default.
        val migrated = migrateLegacyPersonal(groups)
        // Normalise stored folders first: a folder-only saved list gets an Other tab.
        val normalized = normalize(migrated)
        return normalize(merge(normalized, defaultGroups())).take(MAX_GROUPS)
    }
}

/**
 * One store for all groups, their order, category overrides, sort, selected tab and the
 * per-app default-tab flag. Old category and app-group settings are migrated once into
 * `slingshot_groups.xml`; a backup of the old files still migrates too.
 */
object GroupStore {
    const val PREFS_NAME = "slingshot_groups"
    private const val KEY_GROUPS = "groups_data"
    private const val KEY_OVERRIDES = "category_overrides"
    private const val KEY_SORT = "sort"
    private const val KEY_SELECTED = "selected_tab"
    private const val KEY_MIGRATED = "migrated_from_old_stores"
    private const val KEY_ALSO_SHOW = "apps_also_show_default"
    private const val KEY_SCHEMA = "schema_version"
    private const val SCHEMA_VERSION = 3
    private const val KEY_DELETED_DEFAULTS = "deleted_default_tabs"
    private const val KEY_AUTO_ENABLED = "auto_place_enabled"
    private const val KEY_AUTO_RULES = "auto_place_rules"
    private const val KEY_AUTO_SEEN = "auto_place_seen_apps"
    private const val MAX_HISTORY = 25

    private data class Snapshot(
        val groups: String?,
        val overrides: String?,
        val alsoShow: String?,
        val sort: String?,
        val deletedDefaults: String?,
        val autoEnabled: Boolean,
        val autoRules: String?,
    )

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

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
        if (!p.getBoolean(KEY_MIGRATED, false) && !p.contains(KEY_GROUPS)) {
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
                .putInt(KEY_SCHEMA, SCHEMA_VERSION)
            runCatching { DrawerTabOrderStore.selectedTab(context) }.getOrNull()?.let {
                edit.putString(
                    KEY_SELECTED,
                    if (it == DrawerGroups.PERSONAL) DrawerGroups.ALL else it,
                )
            }
            edit.apply()
            return
        }
        if (p.getInt(KEY_SCHEMA, 1) < SCHEMA_VERSION && p.contains(KEY_GROUPS)) {
            // 2.0.43 build 57 stored folders without a parent tab. 2.0.45 merges the old
            // Personal tab into Default. Normalise and migrate once, then save.
            val saved = DrawerGroups.decode(p.getString(KEY_GROUPS, null))
            val edit = p.edit()
                .putString(KEY_GROUPS, DrawerGroups.encode(saved))
                .putInt(KEY_SCHEMA, SCHEMA_VERSION)
                .putBoolean(KEY_MIGRATED, true)
            if (p.getString(KEY_SELECTED, null) == DrawerGroups.PERSONAL) {
                edit.putString(KEY_SELECTED, DrawerGroups.ALL)
            }
            val rules = decodeOverrides(p.getString(KEY_AUTO_RULES, null))
            if (rules.values.any { it == DrawerGroups.PERSONAL }) {
                edit.putString(
                    KEY_AUTO_RULES,
                    encodeOverrides(
                        rules.mapValues { if (it.value == DrawerGroups.PERSONAL) DrawerGroups.ALL else it.value },
                    ),
                )
            }
            edit.apply()
        }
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

    private fun encodeSet(values: Set<String>): String =
        values.filter { it.isNotEmpty() }.joinToString("\n")

    private fun decodeSet(raw: String?): Set<String> =
        raw.orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    private fun deletedDefaults(context: Context): Set<String> =
        decodeSet(prefs(context).getString(KEY_DELETED_DEFAULTS, null))

    private fun load(context: Context): List<DrawerGroup> {
        migrate(context)
        val decoded = DrawerGroups.decode(prefs(context).getString(KEY_GROUPS, null))
        val deleted = deletedDefaults(context)
        return DrawerGroups.normalize(DrawerGroups.merge(decoded, DrawerGroups.defaultGroups()))
            .filterNot { it.id in deleted }
    }

    private fun snapshot(context: Context): Snapshot {
        migrate(context)
        val p = prefs(context)
        return Snapshot(
            groups = p.getString(KEY_GROUPS, null),
            overrides = p.getString(KEY_OVERRIDES, null),
            alsoShow = p.getString(KEY_ALSO_SHOW, null),
            sort = p.getString(KEY_SORT, null),
            deletedDefaults = p.getString(KEY_DELETED_DEFAULTS, null),
            autoEnabled = p.getBoolean(KEY_AUTO_ENABLED, false),
            autoRules = p.getString(KEY_AUTO_RULES, null),
        )
    }

    private fun pushUndo(context: Context) {
        undoStack.addLast(snapshot(context))
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun writeSnapshot(context: Context, snapshot: Snapshot) {
        val edit = prefs(context).edit()
        fun putOrRemove(key: String, value: String?) {
            if (value == null) edit.remove(key) else edit.putString(key, value)
        }
        putOrRemove(KEY_GROUPS, snapshot.groups)
        putOrRemove(KEY_OVERRIDES, snapshot.overrides)
        putOrRemove(KEY_ALSO_SHOW, snapshot.alsoShow)
        putOrRemove(KEY_SORT, snapshot.sort)
        putOrRemove(KEY_DELETED_DEFAULTS, snapshot.deletedDefaults)
        edit.putBoolean(KEY_AUTO_ENABLED, snapshot.autoEnabled)
        putOrRemove(KEY_AUTO_RULES, snapshot.autoRules)
        edit.putInt(KEY_SCHEMA, SCHEMA_VERSION)
        edit.apply()
        notifyChanged()
    }

    /** True when there is a layout change that can be undone. */
    fun canUndo(): Boolean = undoStack.isNotEmpty()

    /** True when an undone layout change can be reapplied. */
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undo(context: Context): Boolean {
        if (undoStack.isEmpty()) return false
        val current = snapshot(context)
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        writeSnapshot(context, previous)
        return true
    }

    fun redo(context: Context): Boolean {
        if (redoStack.isEmpty()) return false
        val current = snapshot(context)
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        writeSnapshot(context, next)
        return true
    }

    private fun save(context: Context, groups: List<DrawerGroup>) {
        pushUndo(context)
        prefs(context).edit().putString(KEY_GROUPS, DrawerGroups.encode(groups)).apply()
        notifyChanged()
    }

    fun groups(context: Context): List<DrawerGroup> = load(context)

    fun group(context: Context, id: String): DrawerGroup? = load(context).firstOrNull { it.id == id }

    fun label(context: Context, group: DrawerGroup): String {
        if (group.name.isNotBlank()) return group.name
        return when (group.id) {
            DrawerGroups.PERSONAL -> context.getString(R.string.slingshot_tab_default)
            DrawerGroups.WORK -> context.getString(R.string.slingshot_groups_work_profile)
            DrawerGroups.ALL -> context.getString(R.string.slingshot_tab_default)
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

    fun addTab(context: Context, rawName: String): DrawerGroup? {
        val current = load(context)
        val next = DrawerGroups.addTab(current, rawName)
        if (next.size == current.size) return null
        save(context, next)
        return next.last()
    }

    fun addFolder(context: Context, parentTabId: String, rawName: String): DrawerGroup? {
        val current = load(context)
        val next = DrawerGroups.addFolder(current, parentTabId, rawName)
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
        val target = group(context, id) ?: return
        if (DrawerGroups.isLocked(target)) {
            // Built-in category tabs are default groups, but the user may still remove one.
            if (target.kind != GroupKind.CATEGORY) return
            pushUndo(context)
            val hidden = deletedDefaults(context) + id
            prefs(context).edit()
                .putString(KEY_DELETED_DEFAULTS, encodeSet(hidden))
                .putString(KEY_GROUPS, DrawerGroups.encode(load(context).filterNot { it.id == id }))
                .apply()
            notifyChanged()
            return
        }
        val current = load(context)
        val next = DrawerGroups.remove(current, id)
        if (next == current) return
        pushUndo(context)
        val overrides = decodeOverrides(prefs(context).getString(KEY_OVERRIDES, null))
        val edit = prefs(context).edit()
            .putString(KEY_GROUPS, DrawerGroups.encode(next))
        if (overrides.values.any { it == id }) {
            edit.putString(KEY_OVERRIDES, encodeOverrides(overrides.filterValues { it != id }))
        }
        edit.apply()
        notifyChanged()
    }

    /** Restores built-in category tabs that were removed from the drawer. */
    fun restoreHiddenDefaults(context: Context) {
        if (deletedDefaults(context).isEmpty()) return
        pushUndo(context)
        prefs(context).edit().remove(KEY_DELETED_DEFAULTS).apply()
        notifyChanged()
    }

    fun hiddenDefaults(context: Context): Set<String> = deletedDefaults(context)

    fun setGroupStyle(context: Context, id: String, style: AppGroupStyle) {
        val current = load(context)
        val next = DrawerGroups.setStyle(current, id, style)
        if (next != current) save(context, next)
    }

    fun setFolderParent(context: Context, folderId: String, tabId: String) {
        val current = load(context)
        val next = DrawerGroups.setParent(current, folderId, tabId)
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

    fun moveTabAt(context: Context, id: String, targetIndex: Int) {
        val current = load(context)
        val next = DrawerGroups.moveTabAt(current, id, targetIndex)
        if (next != current) save(context, next)
    }

    fun moveTabTo(context: Context, fromId: String, toId: String) {
        val current = load(context)
        val next = DrawerGroups.moveTabTo(current, fromId, toId)
        if (next != current) save(context, next)
    }

    fun moveTabTop(context: Context, id: String) {
        val current = load(context)
        val next = DrawerGroups.moveTabTop(current, id)
        if (next != current) save(context, next)
    }

    fun moveTabBottom(context: Context, id: String) {
        val current = load(context)
        val next = DrawerGroups.moveTabBottom(current, id)
        if (next != current) save(context, next)
    }

    fun moveFolderAt(context: Context, folderId: String, targetIndex: Int) {
        val current = load(context)
        val next = DrawerGroups.moveFolderAt(current, folderId, targetIndex)
        if (next != current) save(context, next)
    }

    fun moveFolderTo(context: Context, fromId: String, toId: String) {
        val current = load(context)
        val next = DrawerGroups.moveFolderTo(current, fromId, toId)
        if (next != current) save(context, next)
    }

    fun moveFolderTop(context: Context, folderId: String) {
        val current = load(context)
        val next = DrawerGroups.moveFolderTop(current, folderId)
        if (next != current) save(context, next)
    }

    fun moveFolderBottom(context: Context, folderId: String) {
        val current = load(context)
        val next = DrawerGroups.moveFolderBottom(current, folderId)
        if (next != current) save(context, next)
    }

    fun placement(context: Context, appKey: String): AppPlacement? =
        DrawerGroups.placementFor(load(context), appKey)

    fun placeApp(context: Context, appKey: String, tabId: String, folderId: String? = null) {
        placeApps(context, listOf(appKey), tabId, folderId)
    }

    /**
     * Places one or more apps. A custom tab or folder saves the app keys. A category tab
     * saves the category override, and the Default tab clears both the custom placement and
     * the override. All changes share one Undo entry.
     */
    fun placeApps(context: Context, appKeys: Collection<String>, tabId: String, folderId: String? = null) {
        val keys = appKeys.filter { it.isNotEmpty() }.distinct()
        if (keys.isEmpty()) return
        val current = load(context)
        val tab = current.firstOrNull { it.id == tabId && it.style == AppGroupStyle.TAB } ?: return
        val folder = if (folderId != null) {
            current.firstOrNull {
                it.id == folderId && it.style == AppGroupStyle.FOLDER &&
                    it.kind == GroupKind.CUSTOM && it.parentId == tab.id
            } ?: return
        } else {
            null
        }
        val originalOverrides = overrides(context)
        val nextOverrides = HashMap(originalOverrides)
        var next = current
        keys.forEach { key ->
            val updated = DrawerGroups.placeApp(next, key, tab.id, folder?.id)
            if (updated != next) next = updated
            when {
                folder != null -> nextOverrides.remove(key)
                tab.kind == GroupKind.CATEGORY -> nextOverrides[key] = tab.id
                else -> nextOverrides.remove(key)
            }
        }
        val groupsChanged = next != current
        val overridesChanged = nextOverrides != originalOverrides
        if (!groupsChanged && !overridesChanged) return
        pushUndo(context)
        val edit = prefs(context).edit()
        if (groupsChanged) edit.putString(KEY_GROUPS, DrawerGroups.encode(next))
        if (overridesChanged) {
            if (nextOverrides.isEmpty()) {
                edit.remove(KEY_OVERRIDES)
            } else {
                edit.putString(KEY_OVERRIDES, encodeOverrides(nextOverrides))
            }
        }
        edit.apply()
        notifyChanged()
    }

    fun importGroups(context: Context, imported: List<DrawerGroups.ImportedGroup>) {
        if (imported.isEmpty()) return
        val current = load(context)
        val next = DrawerGroups.importGroups(current, imported)
        if (next != current) save(context, next)
    }

    /** Restores the complete readable drawer layout snapshot from a backup file. */
    fun restoreSnapshot(context: Context, snapshot: DrawerGroupsCodec.Snapshot) {
        migrate(context)
        // 2.0.45: backups from older versions may still contain the Personal tab.
        val groups = DrawerGroups.normalize(DrawerGroups.migrateLegacyPersonal(snapshot.groups))
        val rules = snapshot.autoPlaceRules.mapValues { (_, value) ->
            if (value == DrawerGroups.PERSONAL) DrawerGroups.ALL else value
        }
        val hiddenDefaults = snapshot.hiddenDefaults.filterNot { it == DrawerGroups.PERSONAL }.toSet()
        val edit = prefs(context).edit()
            .putString(KEY_GROUPS, DrawerGroups.encode(groups))
            .putString(KEY_OVERRIDES, encodeOverrides(snapshot.categoryOverrides))
            .putString(KEY_SORT, snapshot.sort.id)
            .putString(KEY_ALSO_SHOW, encodeSet(snapshot.alsoShowInDefault))
            .putBoolean(KEY_AUTO_ENABLED, snapshot.autoPlaceEnabled)
        if (hiddenDefaults.isEmpty()) {
            edit.remove(KEY_DELETED_DEFAULTS)
        } else {
            edit.putString(KEY_DELETED_DEFAULTS, encodeSet(hiddenDefaults))
        }
        if (rules.isEmpty()) {
            edit.remove(KEY_AUTO_RULES)
        } else {
            edit.putString(KEY_AUTO_RULES, encodeOverrides(rules))
        }
        edit.putInt(KEY_SCHEMA, SCHEMA_VERSION)
        edit.apply()
        notifyChanged()
    }

    fun autoPlaceEnabled(context: Context): Boolean {
        migrate(context)
        return prefs(context).getBoolean(KEY_AUTO_ENABLED, false)
    }

    fun setAutoPlaceEnabled(context: Context, enabled: Boolean) {
        migrate(context)
        if (autoPlaceEnabled(context) == enabled) return
        pushUndo(context)
        prefs(context).edit().putBoolean(KEY_AUTO_ENABLED, enabled).apply()
        notifyChanged()
    }

    /** Maps a built-in app category id (Games, News, ...) to a custom tab or folder id. */
    fun autoPlaceRules(context: Context): Map<String, String> {
        migrate(context)
        return decodeOverrides(prefs(context).getString(KEY_AUTO_RULES, null))
    }

    /** App keys seen at the last auto-place check. Null before the first check. */
    fun autoPlaceSeenApps(context: Context): Set<String>? {
        migrate(context)
        val prefs = prefs(context)
        if (!prefs.contains(KEY_AUTO_SEEN)) return null
        return decodeSet(prefs.getString(KEY_AUTO_SEEN, null))
    }

    fun setAutoPlaceSeenApps(context: Context, appKeys: Set<String>) {
        migrate(context)
        prefs(context).edit().putString(KEY_AUTO_SEEN, encodeSet(appKeys)).apply()
    }

    fun setAutoPlaceRule(context: Context, categoryId: String, groupId: String?) {
        if (categoryId.isEmpty()) return
        val current = HashMap(autoPlaceRules(context))
        if (groupId.isNullOrEmpty()) {
            if (current.remove(categoryId) == null) return
        } else {
            if (current[categoryId] == groupId) return
            current[categoryId] = groupId
        }
        pushUndo(context)
        prefs(context).edit().putString(KEY_AUTO_RULES, encodeOverrides(current)).apply()
        notifyChanged()
    }

    /**
     * Places a new app using the saved auto-place rules and returns the target label, or null
     * when auto-place is off or no valid tab or folder rule matches.
     */
    fun autoPlaceNewApp(context: Context, appKey: String, categoryId: String): String? {
        if (appKey.isEmpty() || !autoPlaceEnabled(context)) return null
        val targetId = autoPlaceRules(context)[categoryId] ?: return null
        val current = load(context)
        val target = current.firstOrNull { it.id == targetId && it.kind == GroupKind.CUSTOM } ?: return null
        if (target.style == AppGroupStyle.FOLDER && target.parentId == null) return null
        val next = DrawerGroups.autoPlace(current, appKey, targetId)
        if (next != current) save(context, next)
        return label(context, target)
    }

    fun alsoShowInDefault(context: Context): Set<String> {
        migrate(context)
        return decodeSet(prefs(context).getString(KEY_ALSO_SHOW, null))
    }

    fun isAlsoShowInDefault(context: Context, appKey: String): Boolean =
        appKey in alsoShowInDefault(context)

    fun setAlsoShowInDefault(context: Context, appKey: String, show: Boolean) {
        if (appKey.isEmpty()) return
        val current = alsoShowInDefault(context)
        val next = DrawerGroups.setAlsoShowInDefault(current, appKey, show)
        if (next == current) return
        pushUndo(context)
        prefs(context).edit().putString(KEY_ALSO_SHOW, encodeSet(next)).apply()
        notifyChanged()
    }

    fun resetGroupOrder(context: Context) {
        val current = load(context)
        val saved = DrawerGroups.decode(prefs(context).getString(KEY_GROUPS, null))
        val custom = saved.filter { it.kind == GroupKind.CUSTOM }
        // Built-ins go back to the default order; custom groups keep their settings and follow.
        val next = DrawerGroups.normalize(DrawerGroups.merge(DrawerGroups.defaultGroups() + custom, DrawerGroups.defaultGroups()))
        if (next != current) save(context, next)
    }

    fun sort(context: Context): CategorySort {
        migrate(context)
        return CategorySort.fromId(prefs(context).getString(KEY_SORT, null))
    }

    fun setSort(context: Context, sort: CategorySort) {
        migrate(context)
        if (GroupStore.sort(context) == sort) return
        pushUndo(context)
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
        if (map[componentKey] == groupId) return
        pushUndo(context)
        map[componentKey] = groupId
        prefs(context).edit().putString(KEY_OVERRIDES, encodeOverrides(map)).apply()
        notifyChanged()
    }

    fun clearOverride(context: Context, componentKey: String) {
        val map = HashMap(overrides(context))
        if (map.remove(componentKey) != null) {
            pushUndo(context)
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
        val saved = prefs(context).getString(KEY_SELECTED, null)?.takeIf { it.isNotEmpty() } ?: return null
        // 2.0.45: the Personal tab no longer exists; open the drawer on Default instead.
        return if (saved == DrawerGroups.PERSONAL) DrawerGroups.ALL else saved
    }

    fun setSelectedTab(context: Context, tabId: String): Boolean {
        migrate(context)
        val target = if (tabId == DrawerGroups.PERSONAL) DrawerGroups.ALL else tabId
        if (target.isEmpty() || selectedTab(context) == target) return false
        prefs(context).edit().putString(KEY_SELECTED, target).apply()
        notifyChanged()
        return true
    }
}
