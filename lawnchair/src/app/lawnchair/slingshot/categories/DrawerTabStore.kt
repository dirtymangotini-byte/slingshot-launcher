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
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** How an app group is shown in the app drawer. */
enum class AppGroupStyle(val id: String) {
    FOLDER("folder"),
    TAB("tab"),
    ;

    companion object {
        fun fromId(id: String?): AppGroupStyle =
            entries.firstOrNull { it.id == id } ?: TAB
    }
}

/**
 * One app group, shown as a folder or as a tab in the app drawer. [appKeys] holds component
 * keys of apps assigned to it. [showInMainList] keeps those apps in the normal app list too.
 * The name DrawerTab is kept so old `slingshot_drawer_tabs.xml` data loads without a migration.
 */
data class DrawerTab(
    val id: String,
    val name: String,
    val appKeys: Set<String> = emptySet(),
    val style: AppGroupStyle = AppGroupStyle.TAB,
    val showInMainList: Boolean = true,
)

/** Pure rules for app groups: add, rename, reorder, delete, style, main list and app assignment. */
object DrawerTabs {
    const val ALL = "all"
    const val MAX_NAME_LENGTH = 32
    const val MAX_TABS = 12

    private fun cleanName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME_LENGTH)

    private fun slug(name: String): String {
        val sb = StringBuilder()
        for (ch in name.lowercase()) {
            if (ch.isLetterOrDigit()) sb.append(ch) else if (sb.isNotEmpty() && sb.last() != '-') sb.append('-')
        }
        return sb.toString().trim('-').ifEmpty { "group" }
    }

    /** Returns the group list with the new group at the end, or the same list when the name is bad. */
    fun add(tabs: List<DrawerTab>, rawName: String): List<DrawerTab> {
        if (tabs.size >= MAX_TABS) return tabs
        val name = cleanName(rawName)
        if (name.isEmpty()) return tabs
        if (tabs.any { it.name.equals(name, ignoreCase = true) }) return tabs
        val base = "tab:" + slug(name)
        var id = base
        var suffix = 2
        while (tabs.any { it.id == id }) {
            id = "$base-$suffix"
            suffix++
        }
        return tabs + DrawerTab(id, name)
    }

    fun rename(tabs: List<DrawerTab>, id: String, rawName: String): List<DrawerTab> {
        val name = cleanName(rawName)
        if (name.isEmpty()) return tabs
        if (tabs.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return tabs
        return tabs.map { if (it.id == id) it.copy(name = name) else it }
    }

    fun move(tabs: List<DrawerTab>, id: String, delta: Int): List<DrawerTab> {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return tabs
        val target = (index + delta).coerceIn(0, tabs.size - 1)
        if (target == index) return tabs
        val copy = tabs.toMutableList()
        val item = copy.removeAt(index)
        copy.add(target, item)
        return copy
    }

    fun remove(tabs: List<DrawerTab>, id: String): List<DrawerTab> = tabs.filterNot { it.id == id }

    /** Chooses Folder or Tab for one group. */
    fun setStyle(tabs: List<DrawerTab>, id: String, style: AppGroupStyle): List<DrawerTab> =
        tabs.map { if (it.id == id) it.copy(style = style) else it }

    /** Chooses whether the apps of one group also show in the main app list. */
    fun setShowInMainList(tabs: List<DrawerTab>, id: String, show: Boolean): List<DrawerTab> =
        tabs.map { if (it.id == id) it.copy(showInMainList = show) else it }

    /** Assigns or removes one app on one group. The same app can be in more than one group. */
    fun setApp(tabs: List<DrawerTab>, tabId: String, appKey: String, assigned: Boolean): List<DrawerTab> {
        if (appKey.isEmpty()) return tabs
        return tabs.map { tab ->
            if (tab.id != tabId) {
                tab
            } else if (assigned) {
                tab.copy(appKeys = tab.appKeys + appKey)
            } else {
                tab.copy(appKeys = tab.appKeys - appKey)
            }
        }
    }

    /** Tab ids plus the All entry. Folder groups do not have a tab page. */
    fun ids(tabs: List<DrawerTab>): Set<String> =
        setOf(ALL) + tabs.filter { it.style == AppGroupStyle.TAB }.map { it.id }

    fun safeDefault(defaultId: String, tabs: List<DrawerTab>): String =
        if (defaultId in ids(tabs)) defaultId else ALL

    /** Component keys that are hidden from the main app list by groups that turn that off. */
    fun hiddenFromMainList(tabs: List<DrawerTab>): Set<String> =
        tabs.filterNot { it.showInMainList }.flatMap { it.appKeys }.toSet()

    private fun b64(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()

    /** Text form for SharedPreferences. Every line is one group. */
    fun encode(tabs: List<DrawerTab>, defaultId: String): String = buildString {
        appendLine("default\t" + safeDefault(defaultId, tabs))
        for (tab in tabs.take(MAX_TABS)) {
            val keys = tab.appKeys.joinToString(",") { b64(it) }
            appendLine("${tab.id}\t${b64(tab.name)}\t$keys\t${tab.style.id}\t${if (tab.showInMainList) "1" else "0"}")
        }
    }.trimEnd()

    fun decode(text: String?): Pair<List<DrawerTab>, String> {
        if (text.isNullOrBlank()) return emptyList<DrawerTab>() to ALL
        val tabs = ArrayList<DrawerTab>()
        var defaultId = ALL
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size >= 2 && parts[0] == "default") {
                defaultId = parts[1]
                continue
            }
            if (parts.size < 2) continue
            val id = parts[0]
            if (!id.startsWith("tab:")) continue
            val name = unb64(parts[1]) ?: continue
            if (name.isBlank()) continue
            val keys = parts.getOrNull(2).orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .mapNotNull { unb64(it) }
                .toSet()
            // Old rows have no style or main list columns: behave as a tab that keeps apps in All.
            val style = AppGroupStyle.fromId(parts.getOrNull(3))
            val showInMainList = parts.getOrNull(4)?.let { it != "0" } ?: true
            if (tabs.none { it.id == id }) {
                tabs += DrawerTab(id, name, keys, style, showInMainList)
            }
        }
        val limited = tabs.take(MAX_TABS)
        return limited to safeDefault(defaultId, limited)
    }
}

/**
 * App groups kept in `slingshot_drawer_tabs.xml`. The file is a setting, so it goes into
 * launcher backups and restores with the other Slingshot preferences.
 */
object DrawerTabStore {
    const val PREFS_NAME = "slingshot_drawer_tabs"
    private const val KEY_DATA = "tabs_data"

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

    private fun load(context: Context): Pair<List<DrawerTab>, String> =
        DrawerTabs.decode(prefs(context).getString(KEY_DATA, null))

    private fun save(context: Context, tabs: List<DrawerTab>, defaultId: String) {
        val safeDefault = DrawerTabs.safeDefault(defaultId, tabs)
        prefs(context).edit().putString(KEY_DATA, DrawerTabs.encode(tabs, safeDefault)).apply()
        notifyChanged()
    }

    fun tabs(context: Context): List<DrawerTab> = load(context).first

    fun defaultTabId(context: Context): String = load(context).second

    fun addTab(context: Context, rawName: String): DrawerTab? {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.add(tabs, rawName)
        if (next.size == tabs.size) return null
        save(context, next, defaultId)
        return next.last()
    }

    fun renameTab(context: Context, id: String, rawName: String) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.rename(tabs, id, rawName)
        if (next != tabs) save(context, next, defaultId)
    }

    fun moveTab(context: Context, id: String, delta: Int) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.move(tabs, id, delta)
        if (next != tabs) save(context, next, defaultId)
    }

    fun deleteTab(context: Context, id: String) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.remove(tabs, id)
        if (next.size != tabs.size) save(context, next, defaultId)
    }

    fun setDefaultTab(context: Context, id: String) {
        val (tabs, _) = load(context)
        save(context, tabs, DrawerTabs.safeDefault(id, tabs))
    }

    fun setAppTab(context: Context, tabId: String, appKey: String, assigned: Boolean) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.setApp(tabs, tabId, appKey, assigned)
        if (next != tabs) save(context, next, defaultId)
    }

    fun setGroupStyle(context: Context, id: String, style: AppGroupStyle) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.setStyle(tabs, id, style)
        if (next != tabs) save(context, next, defaultId)
    }

    fun setShowInMainList(context: Context, id: String, show: Boolean) {
        val (tabs, defaultId) = load(context)
        val next = DrawerTabs.setShowInMainList(tabs, id, show)
        if (next != tabs) save(context, next, defaultId)
    }
}
