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
package app.lawnchair.slingshot.nova

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Pure mapping from Nova `favorites` rows to Lawnchair `favorites` rows.
 *
 * Nova uses the Launcher3 table layout, with these differences that are handled here:
 *  - hotseat slot is stored in `cellX`
 *  - `itemType` 1001 and other Nova-only types are not launcher items
 *  - Nova's own shortcuts (component `com.teslacoilsw.launcher/...`) now point at Slingshot:
 *    Nova Settings opens Slingshot settings and Nova Actions become Slingshot actions
 *  - smart folders are folders on the desktop with intent `FOLDER:-20X`; their children use
 *    container `-20X` and must point at the folder row
 *  - app drawer group children (container <= -200 without a smart folder header) are not
 *    home screen items; they are collected as drawer tabs / drawer folders instead
 *  - widgets are device-local: their ids cannot move, so they are placed unbound
 */
object NovaLayoutMapper {
    const val CONTAINER_DESKTOP = -100
    const val CONTAINER_HOTSEAT = -101
    const val ITEM_TYPE_APPLICATION = 0
    const val ITEM_TYPE_SHORTCUT = 1
    const val ITEM_TYPE_FOLDER = 2
    const val ITEM_TYPE_APPWIDGET = 4
    const val ITEM_TYPE_CUSTOM_APPWIDGET = 5
    const val ITEM_TYPE_DEEP_SHORTCUT = 6
    const val LAWNCHAIR_PROFILE_ID = 0L
    const val ITEM_TYPE_FOLDER_HEADER = 1001
    const val NOVA_PACKAGE = "com.teslacoilsw.launcher"
    const val SLINGSHOT_PACKAGE_TOKEN = "{SLINGSHOT_PACKAGE}"
    private const val FOLDER_MARKER = "FOLDER%3A"
    private const val FOLDER_PAGE_RANK_OFFSET = 1_000
    private const val FOLDER_ROW_RANK_OFFSET = 100
    private const val SLINGSHOT_SETTINGS_ACTIVITY = "app.lawnchair.ui.preferences.PreferenceActivity"
    private const val SLINGSHOT_RUN_HANDLER_ACTIVITY = "app.lawnchair.gestures.ui.RunHandlerActivity"
    private const val SLINGSHOT_START_ACTION = "app.lawnchair.START_ACTION"
    private const val SLINGSHOT_EXTRA_HANDLER = "app.lawnchair.EXTRA_HANDLER"

    fun map(rows: List<NovaFavoriteRow>, profileId: Long = LAWNCHAIR_PROFILE_ID): NovaLayoutResult {
        val items = rows.filter { it.itemType != -1 }
        val homeItems = items.filter { it.container == CONTAINER_DESKTOP || it.container == CONTAINER_HOTSEAT }

        val folderIds = homeItems.filter { it.itemType == ITEM_TYPE_FOLDER }.map { it.id }.toSet()
        val smartFolderMap = buildSmartFolderMap(homeItems)
        val folderChildren = items.filter { row ->
            row.itemType != ITEM_TYPE_FOLDER && row.itemType != ITEM_TYPE_FOLDER_HEADER &&
                (row.container in folderIds || row.container in smartFolderMap)
        }
        val skippedDrawerGroup = items.count { row ->
            row.container <= -200 && row.container !in smartFolderMap && row.itemType != ITEM_TYPE_FOLDER
        }

        var appCount = 0
        var widgetCount = 0
        var folderCount = 0
        var shortcutCount = 0
        var deepShortcutCount = 0
        var skippedNovaOwn = 0
        var skippedUnknown = 0
        var mappedNovaShortcuts = 0
        val result = ArrayList<LawnchairFavoriteRow>(homeItems.size + folderChildren.size)
        val swipeActions = ArrayList<NovaSwipeAction>()

        val entries = (homeItems + folderChildren)
            .sortedWith(compareBy({ it.container }, { it.screen }, { it.cellY }, { it.cellX }, { it.id }))

        for (row in entries) {
            if (row.itemType !in setOf(
                    ITEM_TYPE_APPLICATION,
                    ITEM_TYPE_SHORTCUT,
                    ITEM_TYPE_FOLDER,
                    ITEM_TYPE_APPWIDGET,
                    ITEM_TYPE_DEEP_SHORTCUT,
                )
            ) {
                skippedUnknown++
                continue
            }

            val isDesktop = row.container == CONTAINER_DESKTOP
            val isHotseat = row.container == CONTAINER_HOTSEAT
            val isFolderChild = row.container in folderIds || row.container in smartFolderMap

            var intent = cleanIntent(row.intent)
            if (isNovaOwnItem(row, intent)) {
                val mapped = mapNovaOwnShortcut(intent)
                if (mapped == null) {
                    skippedNovaOwn++
                    continue
                }
                intent = mapped
                mappedNovaShortcuts++
            }

            val container = when {
                isDesktop -> CONTAINER_DESKTOP
                isHotseat -> CONTAINER_HOTSEAT
                isFolderChild -> smartFolderMap[row.container] ?: row.container
                else -> continue
            }

            var deepShortcutPackage: String? = null
            var deepShortcutId: String? = null
            if (row.itemType == ITEM_TYPE_DEEP_SHORTCUT) {
                val shortcut = parseDeepShortcut(intent)
                if (shortcut == null) {
                    skippedUnknown++
                    continue
                }
                deepShortcutPackage = shortcut.first
                deepShortcutId = shortcut.second
                deepShortcutCount++
            }

            val spanX = row.spanX.toInt().coerceAtLeast(1)
            val spanY = row.spanY.toInt().coerceAtLeast(1)
            val cellX = row.cellX.toInt()
            val cellY = row.cellY.toInt()
            val screen = if (isHotseat) cellX else row.screen
            val rank = when {
                isFolderChild -> calculateFolderRank(screen, cellX, cellY)
                isHotseat -> screen
                else -> 0
            }

            when (row.itemType) {
                ITEM_TYPE_APPLICATION, ITEM_TYPE_SHORTCUT -> appCount++
                ITEM_TYPE_FOLDER -> folderCount++
                ITEM_TYPE_APPWIDGET -> widgetCount++
                ITEM_TYPE_DEEP_SHORTCUT -> shortcutCount++
            }
            if (row.itemType == ITEM_TYPE_SHORTCUT) shortcutCount++

            // Nova per-icon swipe actions (home screen icons and folders only).
            if ((row.itemType == ITEM_TYPE_APPLICATION || row.itemType == ITEM_TYPE_SHORTCUT ||
                    row.itemType == ITEM_TYPE_FOLDER) && isDesktop
            ) {
                val component = componentFromIntent(row.intent)
                if (component != null) {
                    val up = row.flingUpIntent?.takeIf { it.isNotBlank() }?.let { NovaSettingsMapper.resolveGesture(it) }
                    val down = row.flingDownIntent?.takeIf { it.isNotBlank() }?.let { NovaSettingsMapper.resolveGesture(it) }
                    if (!up.isNullOrEmpty() || !down.isNullOrEmpty()) {
                        swipeActions += NovaSwipeAction(
                            component = component,
                            upHandler = up?.takeIf { it.isNotEmpty() },
                            downHandler = down?.takeIf { it.isNotEmpty() },
                        )
                    }
                }
            }

            result += LawnchairFavoriteRow(
                id = row.id,
                title = row.title,
                intent = intent,
                container = container,
                screen = screen,
                cellX = cellX,
                cellY = if (isHotseat) 0 else cellY,
                spanX = spanX,
                spanY = spanY,
                itemType = row.itemType,
                appWidgetProvider = row.appWidgetProvider,
                icon = row.icon,
                rank = rank,
                options = row.options,
                deepShortcutPackage = deepShortcutPackage,
                deepShortcutId = deepShortcutId,
            )
        }

        return NovaLayoutResult(
            rows = result,
            appCount = appCount,
            widgetCount = widgetCount,
            folderCount = folderCount,
            shortcutCount = shortcutCount,
            deepShortcutCount = deepShortcutCount,
            skippedNovaOwn = skippedNovaOwn,
            skippedUnknown = skippedUnknown,
            skippedDrawerGroup = skippedDrawerGroup,
            mappedNovaShortcuts = mappedNovaShortcuts,
            swipeActions = swipeActions.distinctBy { it.component },
        )
    }

    /** Removes Nova-only extras that Launcher3's intent parser does not understand. */
    fun cleanIntent(intent: String?): String? {
        if (intent.isNullOrEmpty()) return intent
        return intent
            .replace(Regex("extendedLaunchFlags=0x[0-9a-fA-F]+;"), "")
            .replace(Regex("launchFlags=0x0*;"), "")
    }

    /** Nova's own shortcuts point at its settings or its actions. */
    fun isNovaOwnItem(row: NovaFavoriteRow, cleanedIntent: String?): Boolean {
        if (row.itemType == ITEM_TYPE_FOLDER || row.itemType == ITEM_TYPE_APPWIDGET) return false
        val intent = cleanedIntent ?: return false
        if (intent.contains("component=$NOVA_PACKAGE/")) return true
        if (intent.contains("package=$NOVA_PACKAGE")) return true
        return false
    }

    /**
     * Turns a Nova Settings or Nova Actions shortcut into an Slingshot intent.
     * Returns null when the Nova shortcut has no Slingshot match.
     */
    fun mapNovaOwnShortcut(cleanedIntent: String?): String? {
        val intent = cleanedIntent ?: return null
        if (!NovaSettingsMapper.isNovaOwnShortcut(intent)) return null
        if (intent.contains(".preferences.SettingsActivity")) {
            return slingshotSettingsIntentUri()
        }
        val action = intent.substringAfter("S.LAUNCHER_ACTION=", "").substringBefore(";").uppercase()
        val label = intent.substringBefore("$#Intent;").trim()
        val handler = NovaSettingsMapper.resolveNovaAction(action, label.lowercase(), intent) ?: return null
        if (handler.isEmpty()) return null
        return slingshotActionIntentUri(handler)
    }

    /** Intent URI that opens Slingshot settings through the launcher deep link. */
    fun slingshotSettingsIntentUri(): String =
        "#Intent;action=android.intent.action.VIEW;data=lawnchair://settings/slingshot;" +
            "component=$SLINGSHOT_PACKAGE_TOKEN/$SLINGSHOT_SETTINGS_ACTIVITY;end"

    /** Intent URI that runs an Slingshot gesture handler (drawer, search, recents, ...). */
    fun slingshotActionIntentUri(handlerJson: String): String {
        val encoded = URLEncoder.encode(handlerJson, "UTF-8").replace("+", "%20")
        return "#Intent;action=$SLINGSHOT_START_ACTION;" +
            "component=$SLINGSHOT_PACKAGE_TOKEN/$SLINGSHOT_RUN_HANDLER_ACTIVITY;" +
            "S.$SLINGSHOT_EXTRA_HANDLER=$encoded;end"
    }

    /** Replaces the Slingshot package placeholder in an imported intent with the real package. */
    fun applyPackage(intent: String?, packageName: String): String? =
        intent?.replace(SLINGSHOT_PACKAGE_TOKEN, packageName)

    /**
     * Builds a map from Nova smart-folder container (e.g. -208) to the folder row id on the
     * desktop. Smart folders have an intent with `component=com.teslacoilsw.launcher/FOLDER%3A-208`.
     */
    fun buildSmartFolderMap(homeItems: List<NovaFavoriteRow>): Map<Int, Int> {
        val map = LinkedHashMap<Int, Int>()
        for (row in homeItems) {
            if (row.itemType != ITEM_TYPE_FOLDER || row.container != CONTAINER_DESKTOP) continue
            val containerId = extractSmartFolderContainerId(row.intent ?: continue) ?: continue
            map[containerId] = row.id
        }
        return map
    }

    fun extractSmartFolderContainerId(intentUri: String): Int? {
        val marker = FOLDER_MARKER
        val idx = intentUri.indexOf(marker)
        if (idx < 0) return null
        val after = intentUri.substring(idx + marker.length)
        val number = after.takeWhile { it == '-' || it.isDigit() }
        return number.toIntOrNull()
    }

    /** Extracts the package and shortcut id from a Nova deep-shortcut intent URI. */
    fun parseDeepShortcut(intentUri: String?): Pair<String, String>? {
        if (intentUri.isNullOrEmpty()) return null
        val shortcutId = extractExtra(intentUri, "shortcut_id") ?: return null
        val component = extractExtra(intentUri, "component")
        val packageName = component?.substringBefore('/')?.takeIf { it.isNotBlank() }
            ?: extractExtra(intentUri, "package")
            ?: return null
        return packageName to shortcutId
    }

    /** Returns the flattened `pkg/cls` component of a Nova intent, with a full class name. */
    fun componentFromIntent(intentUri: String?): String? {
        val component = extractExtra(intentUri, "component") ?: return null
        if (!component.contains('/')) return null
        return normalizeComponent(component)
    }

    /**
     * Normalizes `pkg/.Cls`, `pkg/Cls` or `pkg/Cls#-1` (Nova appgroups form) to `pkg/full.Cls`.
     * Returns null when the value is not a component or points at Nova itself.
     */
    fun normalizeComponent(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val body = raw.substringBefore('#').trim()
        val slash = body.indexOf('/')
        if (slash <= 0 || slash == body.length - 1) return null
        val pkg = body.substring(0, slash).trim()
        var cls = body.substring(slash + 1).trim()
        if (pkg.isEmpty() || cls.isEmpty()) return null
        if (pkg == NOVA_PACKAGE) return null
        if (cls.startsWith(".")) cls = pkg + cls
        return "$pkg/$cls"
    }

    /**
     * Turns Nova drawer groups (tabs and drawer folders) into a list of drawer folders for
     * Slingshot. Members come from Nova's `appgroups` rows and from favorites rows that live in
     * a drawer group container (`container = -200 - groupId`).
     */
    fun mapDrawerTabs(
        groups: List<NovaDrawerGroupRow>,
        members: Map<Int, List<String>>,
    ): List<NovaDrawerTab> {
        return groups.mapNotNull { group ->
            if (group.groupType.uppercase() !in setOf("TAB_APP_GROUP", "FOLDER_APP_GROUP", "")) return@mapNotNull null
            // Smart folders that Nova generated itself (flags bit 128) are not imported.
            if (group.flags and NOVA_AUTO_FOLDER_FLAG != 0) return@mapNotNull null
            val components = (members[group.id] ?: emptyList())
                .mapNotNull { normalizeComponent(it) }
                .distinct()
            val title = group.title.trim().ifEmpty { "Tab ${group.id}" }
            NovaDrawerTab(title = title, groupType = group.groupType.uppercase(), components = components)
        }.filter { it.components.isNotEmpty() }
    }

    fun extractExtra(intentUri: String?, key: String): String? {
        if (intentUri == null) return null
        val body = intentUri.removePrefix("#Intent;").removeSuffix(";end")
        for (part in body.split(';')) {
            val idx = part.indexOf('=')
            if (idx <= 0) continue
            val name = part.substring(0, idx).removePrefix("S.")
            if (name == key) {
                val raw = part.substring(idx + 1)
                return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            }
        }
        return null
    }

    fun calculateFolderRank(screen: Int, cellX: Int, cellY: Int): Int =
        (screen * FOLDER_PAGE_RANK_OFFSET) + (cellY * FOLDER_ROW_RANK_OFFSET) + cellX
}
