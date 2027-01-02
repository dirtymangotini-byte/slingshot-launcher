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
package app.lawnchair.slingshot.ui

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.categories.AppCategories
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGroup
import app.lawnchair.slingshot.categories.DrawerGroups
import app.lawnchair.slingshot.categories.GroupKind
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.slingshot.extras.ManualOrderStore
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupHeading
import app.lawnchair.ui.preferences.components.layout.PreferenceLayoutLazyColumn
import app.lawnchair.ui.preferences.navigation.SlingshotAppPlacement
import app.lawnchair.ui.preferences.navigation.SlingshotAutoPlace
import app.lawnchair.ui.preferences.navigation.SlingshotGroupEdit
import app.lawnchair.ui.preferences.navigation.SlingshotPlacementHealth
import app.lawnchair.ui.theme.preferenceGroupColor
import app.lawnchair.usage.UsageStore
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.ComponentKey
import sh.calvin.reorderable.ReorderableItem
import kotlinx.coroutines.launch
import sh.calvin.reorderable.rememberReorderableLazyListState

private fun deleteBodyRes(group: DrawerGroup): Int = when {
    group.kind == GroupKind.CATEGORY -> R.string.slingshot_groups_delete_default_body
    group.style == AppGroupStyle.FOLDER -> R.string.slingshot_groups_delete_folder_body
    group.style == AppGroupStyle.TAB -> R.string.slingshot_groups_delete_tab_body
    else -> R.string.slingshot_groups_delete_body
}

internal data class GroupApp(
    val key: String,
    val label: String,
    val packageName: String,
    val androidCategory: String?,
    val isWork: Boolean,
    val installTime: Long,
)

internal fun loadGroupApps(context: Context): List<GroupApp> {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        ?: return emptyList()
    val userCache = runCatching { UserCache.INSTANCE.get(context) }.getOrNull()
    val profiles = runCatching { userCache?.userProfiles }.getOrNull()
        ?.takeIf { it.isNotEmpty() }
        ?: listOf(Process.myUserHandle())
    val pm = context.packageManager
    val categoryCache = HashMap<String, String?>()
    fun androidCategoryOf(pkg: String): String? = categoryCache.getOrPut(pkg) {
        runCatching {
            val filter = pm.queryIntentActivities(
                android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                    .setPackage(pkg),
                PackageManager.GET_RESOLVED_FILTER,
            ).firstOrNull()?.filter
            filter?.categoriesIterator()?.asSequence()?.firstOrNull { category ->
                category != android.content.Intent.CATEGORY_LAUNCHER &&
                    category != android.content.Intent.CATEGORY_DEFAULT
            }
        }.getOrNull()
    }
    val result = ArrayList<GroupApp>()
    profiles.forEach { user ->
        val activities = runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
        val isWork = runCatching { userCache?.getUserInfo(user)?.isWork ?: false }.getOrDefault(false)
        activities.forEach { info ->
            val cn = info.componentName ?: return@forEach
            if (cn.packageName == context.packageName) return@forEach
            val label = runCatching { info.label?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: cn.className
            val installTime = runCatching { pm.getPackageInfo(cn.packageName, 0).firstInstallTime }.getOrDefault(0L)
            result += GroupApp(
                key = ComponentKey(cn, user).toString(),
                label = label,
                packageName = cn.packageName,
                androidCategory = androidCategoryOf(cn.packageName),
                isWork = isWork,
                installTime = installTime,
            )
        }
    }
    return result.distinctBy { it.key }.sortedBy { it.label.lowercase() }
}

internal fun categoryOf(app: GroupApp, overrides: Map<String, String>): String {
    val chosen = AppCategories.categoryFor(app.packageName, app.androidCategory, overrides[app.key])
    return if (chosen in AppCategories.BUILT_IN_ORDER) chosen else AppCategories.OTHER
}

internal fun memberApps(
    group: DrawerGroup,
    apps: List<GroupApp>,
    overrides: Map<String, String>,
): List<GroupApp> = when (group.kind) {
    GroupKind.CUSTOM -> {
        val byKey = apps.associateBy { it.key }
        group.appKeys.mapNotNull { byKey[it] }
    }
    GroupKind.CATEGORY -> apps.filter { categoryOf(it, overrides) == group.id }
    GroupKind.ALL_APPS -> apps
    GroupKind.PROFILE -> apps.filter { it.isWork == (group.id == DrawerGroups.WORK) }
}

internal fun countForGroup(
    group: DrawerGroup,
    groups: List<DrawerGroup>,
    apps: List<GroupApp>,
    overrides: Map<String, String>,
): Int {
    if (group.kind != GroupKind.CUSTOM) return memberApps(group, apps, overrides).size
    val keys = if (group.style == AppGroupStyle.TAB) {
        group.appKeys + groups.filter { it.style == AppGroupStyle.FOLDER && it.parentId == group.id }
            .flatMap { it.appKeys }
    } else {
        group.appKeys
    }
    val available = apps.map { it.key }.toSet()
    return keys.distinct().count { it in available }
}

internal fun orderGroupApps(
    context: Context,
    group: DrawerGroup,
    apps: List<GroupApp>,
): List<GroupApp> {
    val sort = GroupStore.sort(context)
    if (sort == CategorySort.CUSTOM) {
        return if (group.kind == GroupKind.CUSTOM) {
            val index = group.appKeys.withIndex().associate { it.value to it.index }
            apps.sortedWith(
                compareBy<GroupApp>(
                    { index[it.key] ?: Int.MAX_VALUE },
                    { it.label.lowercase() },
                    { it.key },
                ),
            )
        } else {
            ManualOrderStore.applyOrder(apps, ManualOrderStore.order(context), { it.key }, { it.label })
        }
    }
    return AppCategories.sortApps(
        apps = apps,
        sort = sort,
        keyOf = { it.key },
        labelOf = { it.label },
        installTimeOf = { it.installTime },
        usageCounts = UsageStore.getInstance(context).getCounts(),
        lastUsed = UsageStore.getInstance(context).getLastLaunch(),
    )
}

@Composable
private fun sortName(sort: CategorySort): String = when (sort) {
    CategorySort.NAME -> stringResource(R.string.slingshot_category_sort_name)
    CategorySort.MOST_USED -> stringResource(R.string.slingshot_category_sort_most_used)
    CategorySort.RECENTLY_INSTALLED -> stringResource(R.string.slingshot_category_sort_recently_installed)
    CategorySort.RECENTLY_USED -> stringResource(R.string.slingshot_category_sort_recently_used)
    CategorySort.CUSTOM -> stringResource(R.string.slingshot_category_sort_custom)
}

/**
 * Slingshot 2.0.43: Organise drawer shows the top-level tabs in drawer order. Add a tab here,
 * drag it, or open a tab to edit its folders and apps. Folders sit inside one tab only.
 */
@Composable
fun SlingshotOrganiseDrawerPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val groups = remember(version) { GroupStore.groups(context) }
    val tabs = remember(version, groups) { groups.filter { it.style == AppGroupStyle.TAB } }
    val sort = remember(version) { GroupStore.sort(context) }
    val apps = remember { loadGroupApps(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val listState = rememberLazyListState()
    var showSort by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var showEmpty by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DrawerGroup?>(null) }
    val hiddenDefaults = remember(version) { GroupStore.hiddenDefaults(context) }
    val autoPlaceOn = remember(version) { GroupStore.autoPlaceEnabled(context) }
    val autoPlaceCount = remember(version) { GroupStore.autoPlaceRules(context).size }
    val health = remember(version, groups, apps, overrides) {
        val byKey = apps.associateBy { it.key }
        DrawerGroups.placementHealth(
            groups = groups,
            installedKeys = byKey.keys,
            alsoShow = GroupStore.alsoShowInDefault(context),
        ) { key -> byKey[key]?.let { categoryOf(it, overrides) } ?: AppCategories.OTHER }
    }
    val visibleTabs = remember(tabs, groups, apps, overrides, search, showEmpty) {
        val q = search.trim().lowercase()
        tabs.filter { group ->
            val count = countForGroup(group, groups, apps, overrides)
            if (!showEmpty && group.kind == GroupKind.CATEGORY && count == 0) return@filter false
            if (q.isEmpty()) return@filter true
            val name = GroupStore.label(context, group).lowercase()
            val folderMatch = groups.any {
                it.style == AppGroupStyle.FOLDER && it.parentId == group.id &&
                    GroupStore.label(context, it).lowercase().contains(q)
            }
            name.contains(q) || folderMatch
        }
    }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = from.key as? String
        val toId = to.key as? String
        if (fromId != null && toId != null) {
            GroupStore.moveTabTo(context, fromId, toId)
        }
    }

    PreferenceLayoutLazyColumn(
        label = stringResource(R.string.slingshot_organise_drawer),
        modifier = modifier,
        state = listState,
        actions = {
            TextButton(onClick = { GroupStore.resetGroupOrder(context) }) {
                Text(stringResource(R.string.slingshot_groups_reset_order))
            }
        },
        bottomBar = { OrganiseUndoBar(context) },
    ) {
        item(key = "explanation") {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    text = stringResource(R.string.slingshot_groups_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.slingshot_groups_tabs_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item(key = "sort") {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_category_sort),
                    subtitle = stringResource(R.string.slingshot_groups_sort_now, sortName(sort)),
                    onClick = { showSort = true },
                )
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                label = { Text(stringResource(R.string.slingshot_groups_search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item(key = "show_empty") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showEmpty = !showEmpty }
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = showEmpty, onCheckedChange = { showEmpty = it })
                Text(
                    text = stringResource(R.string.slingshot_groups_show_empty),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        item(key = "tools_section") {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_groups_health),
                    subtitle = stringResource(
                        R.string.slingshot_groups_health_desc,
                        health.onlyDefault.size,
                        health.emptyTabs.size,
                    ),
                    onClick = { navController.navigate(SlingshotPlacementHealth) },
                )
                ClickablePreference(
                    label = stringResource(R.string.slingshot_groups_auto_place),
                    subtitle = stringResource(
                        if (autoPlaceOn) R.string.slingshot_groups_auto_place_on
                        else R.string.slingshot_groups_auto_place_off,
                    ) + " · " + if (autoPlaceCount == 1) {
                        stringResource(R.string.slingshot_groups_auto_place_rules_one)
                    } else {
                        stringResource(R.string.slingshot_groups_auto_place_rules, autoPlaceCount)
                    },
                    onClick = { navController.navigate(SlingshotAutoPlace) },
                )
                if (hiddenDefaults.isNotEmpty()) {
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_groups_restore_hidden),
                        subtitle = hiddenDefaults.joinToString { key ->
                            AppCategories.BUILT_IN_ORDER.firstOrNull { it == key }
                                ?.let { context.getString(app.lawnchair.slingshot.categories.AppCategoryStore.builtInLabelRes(it)) }
                                ?: key
                        },
                        onClick = {
                            GroupStore.restoreHiddenDefaults(context)
                            Toast.makeText(context, R.string.slingshot_groups_hidden_restored, Toast.LENGTH_SHORT).show()
                            version++
                        },
                    )
                }
            }
        }
        item(key = "tabs_heading") {
            PreferenceGroupHeading(stringResource(R.string.slingshot_groups_tabs_heading))
        }
        if (visibleTabs.isEmpty() && search.isNotBlank()) {
            item(key = "no_tab_matches") {
                Text(
                    text = stringResource(R.string.slingshot_groups_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(
            items = visibleTabs,
            key = { _, group -> "tab_row:${group.id}" },
        ) { index, group ->
            ReorderableItem(state = reorderState, key = group.id) {
                val scope = this
                val interactionSource = remember { MutableInteractionSource() }
                val count = remember(group, groups, apps, overrides) {
                    countForGroup(group, groups, apps, overrides)
                }
                val name = GroupStore.label(context, group)
                val fullIndex = tabs.indexOfFirst { it.id == group.id }
                GroupOrganiseRow(
                    name = name,
                    count = count,
                    style = AppGroupStyle.TAB,
                    canTop = fullIndex > 0,
                    canBottom = fullIndex < tabs.lastIndex,
                    canDelete = !DrawerGroups.isLocked(group) || group.kind == GroupKind.CATEGORY,
                    onDelete = { pendingDelete = group },
                    onClick = { navController.navigate(SlingshotGroupEdit(group.id)) },
                    onTop = { GroupStore.moveTabTop(context, group.id) },
                    onBottom = { GroupStore.moveTabBottom(context, group.id) },
                    dragHandle = {
                        IconButton(
                            modifier = with(scope) {
                                Modifier.longPressDraggableHandle(
                                    interactionSource = interactionSource,
                                    onDragStarted = {},
                                    onDragStopped = {},
                                )
                            },
                            onClick = {},
                            interactionSource = interactionSource,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = stringResource(R.string.slingshot_groups_drag_group, name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            }
        }
        item(key = "add_tab") {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_groups_add_tab),
                    subtitle = stringResource(R.string.slingshot_groups_add_tab_desc),
                    onClick = {
                        newName = ""
                        showAdd = true
                    },
                )
            }
        }
        item(key = "bottom_space") {
            Spacer(Modifier.padding(bottom = 24.dp))
        }
    }

    if (showSort) {
        AlertDialog(
            onDismissRequest = { showSort = false },
            title = { Text(stringResource(R.string.slingshot_category_sort)) },
            text = {
                Column {
                    CategorySort.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    GroupStore.setSort(context, option)
                                    showSort = false
                                    version++
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = option == sort, onClick = null)
                            Text(text = sortName(option), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSort = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.slingshot_groups_add_tab_title)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_groups_add_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val created = GroupStore.addTab(context, newName)
                        if (created != null) {
                            showAdd = false
                            version++
                        }
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.slingshot_groups_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.slingshot_groups_delete_title, GroupStore.label(context, target))) },
            text = { Text(stringResource(deleteBodyRes(target))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        GroupStore.deleteGroup(context, target.id)
                        pendingDelete = null
                        version++
                    },
                ) {
                    Text(
                        stringResource(
                            if (target.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_delete_folder
                            else R.string.slingshot_groups_delete,
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }
}

@Composable
private fun GroupOrganiseRow(
    name: String,
    count: Int,
    style: AppGroupStyle,
    canTop: Boolean,
    canBottom: Boolean,
    onClick: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    modifier: Modifier = Modifier,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    dragHandle: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val actions = buildList {
        if (canTop) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_move_top)) { onTop(); true })
        if (canBottom) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_move_bottom)) { onBottom(); true })
        if (canDelete) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_delete_title, name)) { onDelete(); true })
    }
    Surface(
        color = preferenceGroupColor(),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .semantics { customActions = actions }
            .then(modifier)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dragHandle()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = stringResource(
                                if (style == AppGroupStyle.FOLDER) R.string.slingshot_groups_folder
                                else R.string.slingshot_groups_tab,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = LocalContext.current.resources
                            .getQuantityString(R.plurals.apps_count, count, count),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onTop, enabled = canTop) {
                Icon(
                    imageVector = Icons.Filled.VerticalAlignTop,
                    contentDescription = stringResource(R.string.slingshot_groups_move_top),
                )
            }
            IconButton(onClick = onBottom, enabled = canBottom) {
                Icon(
                    imageVector = Icons.Filled.VerticalAlignBottom,
                    contentDescription = stringResource(R.string.slingshot_groups_move_bottom),
                )
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.slingshot_groups_delete_title, name),
                    )
                }
            }
        }
    }
}

/**
 * Edit one tab or folder: name, Tab/Folder type, parent tab for folders, keep apps in main
 * list, delete, folders inside a tab, and apps inside the tab or folder with drag reorder and
 * Move to top / Move to bottom. Tap an app to open its placement.
 */
@Composable
fun SlingshotGroupEditPreference(groupId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val group = remember(version) { GroupStore.group(context, groupId) }
    val groups = remember(version) { GroupStore.groups(context) }
    val sort = remember(version) { GroupStore.sort(context) }
    val apps = remember { loadGroupApps(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val listState = rememberLazyListState()
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showDelete by remember { mutableStateOf(false) }
    var showAddFolder by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var showWhichTab by remember { mutableStateOf(false) }
    var appQuery by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var showMoveSelected by remember { mutableStateOf(false) }
    var pendingFolderDelete by remember { mutableStateOf<DrawerGroup?>(null) }
    val dragState = remember { DragToTabState() }
    val localView = LocalView.current
    val scope = rememberCoroutineScope()
    val edgePx = with(LocalDensity.current) { 72.dp.toPx() }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }

    if (group == null) {
        PreferenceLayoutLazyColumn(label = stringResource(R.string.slingshot_organise_drawer), modifier = modifier) {
            item { Text(stringResource(R.string.slingshot_groups_no_apps), modifier = Modifier.padding(20.dp)) }
        }
        return
    }
    val name = GroupStore.label(context, group)
    val locked = DrawerGroups.isLocked(group)
    val canStyle = group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY
    val allTabs = remember(version, groups) { groups.filter { it.style == AppGroupStyle.TAB } }
    val parentTab = if (group.style == AppGroupStyle.FOLDER) {
        groups.firstOrNull { it.id == group.parentId && it.style == AppGroupStyle.TAB }
    } else {
        null
    }
    val childFolders = if (group.style == AppGroupStyle.TAB) {
        DrawerGroups.foldersInTab(groups, group.id)
    } else {
        emptyList()
    }
    val members = remember(version, group, apps, overrides) {
        memberApps(group, apps, overrides)
    }
    val ordered = remember(version, group, members, sort) {
        orderGroupApps(context, group, members)
    }
    val displayedKeys = ordered.map { it.key }
    val visibleOrdered = remember(ordered, appQuery) {
        val q = appQuery.trim().lowercase()
        if (q.isEmpty()) ordered else ordered.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    val canDelete = !locked || group.kind == GroupKind.CATEGORY
    val addable = remember(version, group, apps, overrides) {
        when (group.kind) {
            GroupKind.CUSTOM -> apps.filter { it.key !in group.appKeys }
            GroupKind.CATEGORY -> apps.filter { categoryOf(it, overrides) != group.id }
            else -> emptyList()
        }
    }

    fun applyMove(appKey: String, targetIndex: Int) {
        val currentGroup = GroupStore.group(context, groupId) ?: return
        val previousSort = GroupStore.sort(context)
        if (currentGroup.kind == GroupKind.CUSTOM) {
            val baseKeys = if (previousSort == CategorySort.CUSTOM) {
                currentGroup.appKeys.ifEmpty { displayedKeys }
            } else {
                displayedKeys + currentGroup.appKeys.filterNot { it in displayedKeys }
            }
            val nextKeys = DrawerGroups.moveKey(baseKeys, appKey, targetIndex) +
                baseKeys.filterNot { it in displayedKeys }
            GroupStore.setGroupAppKeys(context, groupId, nextKeys.distinct())
        } else {
            val currentGlobal = ManualOrderStore.order(context)
            val base = if (previousSort == CategorySort.CUSTOM && currentGlobal.isNotEmpty()) {
                currentGlobal + displayedKeys.filterNot { it in currentGlobal }
            } else {
                displayedKeys + currentGlobal.filterNot { it in displayedKeys }
            }
            val movedDisplayed = DrawerGroups.moveKey(displayedKeys, appKey, targetIndex)
            val nextGlobal = movedDisplayed + base.filterNot { it in movedDisplayed }
            ManualOrderStore.saveOrder(context, nextGlobal)
        }
        if (previousSort != CategorySort.CUSTOM) {
            GroupStore.setSort(context, CategorySort.CUSTOM)
            Toast.makeText(context, R.string.slingshot_groups_switched_custom, Toast.LENGTH_SHORT).show()
        }
        version++
    }

    fun applyDrag(fromKey: String, toKey: String) {
        val toIndex = displayedKeys.indexOf(toKey)
        if (toIndex >= 0) applyMove(fromKey, toIndex)
    }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromKey = from.key as? String
        val toKey = to.key as? String
        if (fromKey != null && toKey != null) {
            when {
                fromKey.startsWith("f:") && toKey.startsWith("f:") ->
                    GroupStore.moveFolderTo(context, fromKey.removePrefix("f:"), toKey.removePrefix("f:"))
                fromKey.startsWith("a:") && toKey.startsWith("a:") ->
                    applyDrag(fromKey.removePrefix("a:"), toKey.removePrefix("a:"))
            }
        }
    }

    fun openPlacement(app: GroupApp) {
        navController.navigate(SlingshotAppPlacement(app.key, app.label))
    }

    fun handleDrop(payload: DragPayload, targetKey: String?) {
        if (targetKey == null) return
        if (targetKey.startsWith("tab:")) {
            val tabId = targetKey.removePrefix("tab:")
            if (payload.kind == DragKind.FOLDER) {
                val dragged = GroupStore.group(context, payload.id)
                if (dragged?.style == AppGroupStyle.FOLDER) {
                    GroupStore.setFolderParent(context, payload.id, tabId)
                    version++
                    localView.announceForAccessibility(context.getString(R.string.slingshot_groups_change_saved))
                }
            } else {
                GroupStore.placeApp(context, payload.id, tabId, null)
                version++
                localView.announceForAccessibility(context.getString(R.string.slingshot_groups_change_saved))
            }
        } else if (targetKey.startsWith("folder:") && payload.kind == DragKind.APP) {
            val folderId = targetKey.removePrefix("folder:")
            val folder = GroupStore.group(context, folderId)
            val tabId = folder?.parentId
            if (folder?.style == AppGroupStyle.FOLDER && tabId != null) {
                GroupStore.placeApp(context, payload.id, tabId, folderId)
                version++
                localView.announceForAccessibility(context.getString(R.string.slingshot_groups_change_saved))
            }
        }
    }

    fun edgeScroll(position: Offset) {
        val bounds = rootBounds
        if (bounds == Rect.Zero) return
        val dy = when {
            position.y < bounds.top + edgePx -> -36f
            position.y > bounds.bottom - edgePx -> 36f
            else -> 0f
        }
        if (dy != 0f) {
            scope.launch { listState.scrollBy(dy) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInRoot() },
    ) {
    PreferenceLayoutLazyColumn(
        label = name,
        modifier = Modifier.fillMaxSize(),
        state = listState,
        actions = {
            TextButton(
                onClick = {
                    selectMode = !selectMode
                    selectedKeys = emptySet()
                },
            ) {
                Text(
                    stringResource(
                        if (selectMode) R.string.slingshot_groups_done_selecting
                        else R.string.slingshot_groups_select_apps,
                    ),
                )
            }
        },
        bottomBar = {
            Column {
                if (selectMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.slingshot_groups_selected_count, selectedKeys.size),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp),
                            )
                            TextButton(
                                onClick = { showMoveSelected = true },
                                enabled = selectedKeys.isNotEmpty(),
                            ) {
                                Text(stringResource(R.string.slingshot_groups_move_selected))
                            }
                            TextButton(
                                onClick = {
                                    if (group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY) {
                                        selectedKeys.forEach {
                                            GroupStore.setGroupApp(context, groupId, it, false)
                                        }
                                        selectedKeys = emptySet()
                                        version++
                                    }
                                },
                                enabled = selectedKeys.isNotEmpty() &&
                                    (group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY),
                            ) {
                                Text(stringResource(R.string.slingshot_groups_remove_selected))
                            }
                        }
                    }
                }
                OrganiseUndoBar(context)
            }
        },
    ) {
        item(key = "explanation") {
            Text(
                text = stringResource(R.string.slingshot_groups_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        item(key = "settings") {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_groups_rename),
                    subtitle = name,
                    onClick = {
                        if (!locked) {
                            renameText = group.name.ifBlank { name }
                            showRename = true
                        }
                    },
                )
            }
        }
        item(key = "shown_as") {
            PreferenceGroup(heading = stringResource(R.string.slingshot_groups_shown_as)) {
                Surface(color = preferenceGroupColor(), shape = MaterialTheme.shapes.medium) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        listOf(
                            AppGroupStyle.TAB to R.string.slingshot_groups_tab,
                            AppGroupStyle.FOLDER to R.string.slingshot_groups_folder,
                        ).forEach { (style, labelRes) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = canStyle) {
                                        GroupStore.setGroupStyle(context, groupId, style)
                                        version++
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = group.style == style,
                                    enabled = canStyle,
                                    onClick = null,
                                )
                                Text(
                                    text = stringResource(labelRes),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (group.style == AppGroupStyle.FOLDER) {
            item(key = "which_tab") {
                PreferenceGroup {
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_groups_which_tab),
                        subtitle = parentTab?.let { GroupStore.label(context, it) } ?: "",
                        onClick = { showWhichTab = true },
                    )
                }
            }
        }
        if (group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY) {
            item(key = "keep_main") {
                PreferenceGroup {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Switch(
                            checked = group.showInMainList,
                            onCheckedChange = {
                                GroupStore.setShowInMainList(context, groupId, it)
                                version++
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp),
                        )
                        Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 72.dp, top = 12.dp, bottom = 12.dp)) {
                            Text(
                                text = stringResource(R.string.slingshot_groups_keep_main),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.slingshot_groups_keep_main_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "locked") {
                Text(
                    text = stringResource(R.string.slingshot_groups_locked),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        }
        if (canDelete) {
            item(key = "delete") {
                PreferenceGroup {
                    ClickablePreference(
                        label = stringResource(
                            if (group.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_delete_folder
                            else R.string.slingshot_groups_delete,
                        ),
                        subtitle = stringResource(deleteBodyRes(group)),
                        onClick = { showDelete = true },
                    )
                }
            }
        }
        if (group.style == AppGroupStyle.TAB) {
            item(key = "folders_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_folders_in_tab))
            }
            if (childFolders.isEmpty()) {
                item(key = "no_folders") {
                    Text(
                        text = stringResource(R.string.slingshot_groups_no_folders),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            itemsIndexed(
                items = childFolders,
                key = { _, folder -> "folder:${folder.id}" },
            ) { index, folder ->
                ReorderableItem(state = reorderState, key = "f:${folder.id}") {
                    val scope = this
                    val interactionSource = remember { MutableInteractionSource() }
                    val folderCount = remember(folder, apps, overrides) {
                        countForGroup(folder, groups, apps, overrides)
                    }
                    val folderLabel = GroupStore.label(context, folder)
                    val folderPayload = DragPayload(DragKind.FOLDER, folder.id, folderLabel)
                    val folderDrag = Modifier.dragToTab(
                        state = dragState,
                        payload = folderPayload,
                        onDropped = { target -> handleDrop(folderPayload, target) },
                    )
                    GroupOrganiseRow(
                        name = folderLabel,
                        count = folderCount,
                        style = AppGroupStyle.FOLDER,
                        canTop = index > 0,
                        canBottom = index < childFolders.lastIndex,
                        modifier = folderDrag,
                        canDelete = true,
                        onDelete = { pendingFolderDelete = folder },
                        onClick = { navController.navigate(SlingshotGroupEdit(folder.id)) },
                        onTop = { GroupStore.moveFolderTop(context, folder.id) },
                        onBottom = { GroupStore.moveFolderBottom(context, folder.id) },
                        dragHandle = {
                            IconButton(
                                modifier = with(scope) {
                                    Modifier.longPressDraggableHandle(
                                        interactionSource = interactionSource,
                                        onDragStarted = {},
                                        onDragStopped = {},
                                    )
                                },
                                onClick = {},
                                interactionSource = interactionSource,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.slingshot_groups_drag_folder, folderLabel),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
            item(key = "add_folder") {
                PreferenceGroup {
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_groups_add_folder),
                        subtitle = stringResource(R.string.slingshot_groups_add_folder_desc),
                        onClick = {
                            folderName = ""
                            showAddFolder = true
                        },
                    )
                }
            }
        }
        item(key = "apps_heading") {
            PreferenceGroupHeading(
                stringResource(
                    if (group.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_folder_apps
                    else R.string.slingshot_groups_tab_apps,
                ),
            )
        }
        item(key = "sort_now") {
            Text(
                text = stringResource(R.string.slingshot_groups_sort_now, sortName(sort)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        if (ordered.isEmpty()) {
            item(key = "empty_apps") {
                Text(
                    text = stringResource(
                        if (group.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_no_folder_apps
                        else R.string.slingshot_groups_no_tab_apps,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        item(key = "app_search") {
            OutlinedTextField(
                value = appQuery,
                onValueChange = { appQuery = it },
                singleLine = true,
                label = { Text(stringResource(R.string.slingshot_groups_search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (visibleOrdered.isEmpty() && appQuery.isNotBlank()) {
            item(key = "no_app_matches") {
                Text(
                    text = stringResource(R.string.slingshot_groups_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(
            items = visibleOrdered,
            key = { _, app -> "app:${app.key}" },
        ) { index, app ->
            ReorderableItem(state = reorderState, key = "a:${app.key}") {
                val scope = this
                val interactionSource = remember { MutableInteractionSource() }
                val canRemove = group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY
                val appPayload = DragPayload(DragKind.APP, app.key, app.label)
                val appDrag = Modifier.dragToTab(
                    state = dragState,
                    payload = appPayload,
                    onMove = { position, _ -> edgeScroll(position) },
                    onDropped = { target -> handleDrop(appPayload, target) },
                )
                AppOrderRow(
                    label = app.label,
                    canTop = index > 0,
                    canBottom = index < visibleOrdered.lastIndex,
                    canRemove = canRemove,
                    modifier = appDrag,
                    selected = if (selectMode) app.key in selectedKeys else null,
                    onClick = {
                        if (selectMode) {
                            selectedKeys = if (app.key in selectedKeys) selectedKeys - app.key else selectedKeys + app.key
                        } else {
                            openPlacement(app)
                        }
                    },
                    onTop = { applyMove(app.key, 0) },
                    onBottom = { applyMove(app.key, ordered.lastIndex) },
                    onRemove = {
                        GroupStore.setGroupApp(context, groupId, app.key, false)
                        version++
                    },
                    dragHandle = {
                        if (appQuery.isBlank()) {
                            IconButton(
                                modifier = with(scope) {
                                    Modifier.longPressDraggableHandle(
                                        interactionSource = interactionSource,
                                        onDragStarted = {},
                                        onDragStopped = {},
                                    )
                                },
                                onClick = {},
                                interactionSource = interactionSource,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.slingshot_groups_drag_app, app.label),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Spacer(Modifier.width(48.dp))
                        }
                    },
                )
            }
        }
        if (addable.isNotEmpty()) {
            item(key = "add_apps_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_add_apps_heading))
            }
            items(
                items = addable,
                key = { "add:${it.key}" },
            ) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = preferenceGroupColor(),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    if (group.kind == GroupKind.CUSTOM) {
                                        if (group.style == AppGroupStyle.FOLDER) {
                                            val tabId = group.parentId ?: allTabs.firstOrNull()?.id
                                            if (tabId != null) {
                                                GroupStore.placeApp(context, app.key, tabId, group.id)
                                            }
                                        } else {
                                            GroupStore.placeApp(context, app.key, group.id, null)
                                        }
                                    } else {
                                        GroupStore.setGroupApp(context, groupId, app.key, true)
                                    }
                                    version++
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = context.getString(
                                        R.string.slingshot_groups_add_app,
                                        app.label,
                                    )
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "bottom_space") {
            Spacer(Modifier.padding(bottom = 24.dp))
        }
    }

    DragDropOverlay(
        state = dragState,
        groups = groups,
        modifier = Modifier.align(Alignment.TopCenter),
    )
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(R.string.slingshot_groups_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_groups_name_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        GroupStore.renameGroup(context, groupId, renameText)
                        showRename = false
                        version++
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text(stringResource(R.string.slingshot_groups_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    if (showWhichTab) {
        AlertDialog(
            onDismissRequest = { showWhichTab = false },
            title = { Text(stringResource(R.string.slingshot_groups_which_tab)) },
            text = {
                Column {
                    allTabs.forEach { tab ->
                        val selected = tab.id == group.parentId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    GroupStore.setFolderParent(context, groupId, tab.id)
                                    showWhichTab = false
                                    version++
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(
                                text = GroupStore.label(context, tab),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showWhichTab = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    if (showAddFolder) {
        AlertDialog(
            onDismissRequest = { showAddFolder = false },
            title = { Text(stringResource(R.string.slingshot_groups_add_folder_title)) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_groups_folder_name_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val created = GroupStore.addFolder(context, groupId, folderName)
                        if (created != null) {
                            showAddFolder = false
                            version++
                        }
                    },
                    enabled = folderName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.slingshot_groups_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolder = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.slingshot_groups_delete_title, name)) },
            text = { Text(stringResource(deleteBodyRes(group))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        GroupStore.deleteGroup(context, groupId)
                        navController.popBackStack()
                    },
                ) {
                    Text(
                        stringResource(
                            if (group.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_delete_folder
                            else R.string.slingshot_groups_delete,
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    pendingFolderDelete?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingFolderDelete = null },
            title = { Text(stringResource(R.string.slingshot_groups_delete_title, GroupStore.label(context, folder))) },
            text = { Text(stringResource(R.string.slingshot_groups_delete_folder_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingFolderDelete = null
                        GroupStore.deleteGroup(context, folder.id)
                        version++
                    },
                ) {
                    Text(stringResource(R.string.slingshot_groups_delete_folder))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFolderDelete = null }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }

    if (showMoveSelected && selectedKeys.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showMoveSelected = false },
            title = { Text(stringResource(R.string.slingshot_groups_move_to_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    allTabs.forEach { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    GroupStore.placeApps(context, selectedKeys, tab.id, null)
                                    showMoveSelected = false
                                    selectMode = false
                                    selectedKeys = emptySet()
                                    version++
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = false, onClick = null)
                            Text(
                                text = GroupStore.label(context, tab),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                    groups.filter { it.style == AppGroupStyle.FOLDER }.forEach { folder ->
                        val tabId = folder.parentId ?: return@forEach
                        val parentName = groups.firstOrNull { it.id == tabId }?.let { GroupStore.label(context, it) } ?: ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    GroupStore.placeApps(context, selectedKeys, tabId, folder.id)
                                    showMoveSelected = false
                                    selectMode = false
                                    selectedKeys = emptySet()
                                    version++
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = false, onClick = null)
                            Text(
                                text = context.getString(
                                    R.string.slingshot_groups_location_folder,
                                    parentName,
                                    GroupStore.label(context, folder),
                                ),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveSelected = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }
}

/**
 * Per-app placement: choose the tab, the folder inside that tab (or no folder), and whether
 * the app also stays in the default tab.
 */
@Composable
fun SlingshotAppPlacementPreference(
    appKey: String,
    appLabel: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val groups = remember(version) { GroupStore.groups(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val tabs = remember(version, groups) { DrawerGroups.placementTabs(groups) }
    val selection = remember(version, groups, overrides) {
        DrawerGroups.selectedPlacement(groups, appKey, overrides[appKey])
    }
    val alsoShow = remember(version) { GroupStore.isAlsoShowInDefault(context, appKey) }
    val selectedTabId = selection.tabId
    val selectedFolderId = selection.folderId
    val folders = remember(version, groups, selectedTabId) {
        if (selectedTabId == null) emptyList() else DrawerGroups.placementFolders(groups, selectedTabId)
    }
    val label = appLabel.ifBlank { appKey }

    PreferenceLayoutLazyColumn(
        label = stringResource(R.string.slingshot_groups_placement_title),
        modifier = modifier,
        bottomBar = { OrganiseUndoBar(context) },
    ) {
        item(key = "explanation") {
            Text(
                text = stringResource(R.string.slingshot_groups_placement_desc, label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        item(key = "tab_heading") {
            PreferenceGroupHeading(stringResource(R.string.slingshot_groups_placement_tab))
        }
        items(
            items = tabs,
            key = { tab -> "ptab:${tab.id}" },
        ) { tab ->
            Surface(
                color = preferenceGroupColor(),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clickable {
                        GroupStore.placeApp(context, appKey, tab.id, null)
                        version++
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selectedTabId == tab.id, onClick = null)
                    Text(
                        text = GroupStore.label(context, tab),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        item(key = "folder_heading") {
            PreferenceGroupHeading(stringResource(R.string.slingshot_groups_placement_folder))
        }
        item(key = "no_folder") {
            Surface(
                color = preferenceGroupColor(),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clickable(enabled = selectedTabId != null) {
                        if (selectedTabId != null) {
                            GroupStore.placeApp(context, appKey, selectedTabId, null)
                            version++
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selectedTabId != null && selectedFolderId == null,
                        enabled = selectedTabId != null,
                        onClick = null,
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = stringResource(R.string.slingshot_groups_no_folder),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.slingshot_groups_no_folder_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        items(
            items = folders,
            key = { folder -> "pfolder:${folder.id}" },
        ) { folder ->
            Surface(
                color = preferenceGroupColor(),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clickable {
                        if (selectedTabId != null) {
                            GroupStore.placeApp(context, appKey, selectedTabId, folder.id)
                            version++
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selectedFolderId == folder.id, onClick = null)
                    Text(
                        text = GroupStore.label(context, folder),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        item(key = "also_default") {
            PreferenceGroup {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Switch(
                        checked = alsoShow,
                        onCheckedChange = {
                            GroupStore.setAlsoShowInDefault(context, appKey, it)
                            version++
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp),
                    )
                    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 72.dp, top = 12.dp, bottom = 12.dp)) {
                        Text(
                            text = stringResource(R.string.slingshot_groups_also_show_default),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.slingshot_groups_also_show_default_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item(key = "bottom_space") {
            Spacer(Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun AppOrderRow(
    label: String,
    canTop: Boolean,
    canBottom: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    dragHandle: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val actions = buildList {
        if (canTop) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_move_top)) { onTop(); true })
        if (canBottom) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_move_bottom)) { onBottom(); true })
        if (canRemove) add(CustomAccessibilityAction(context.getString(R.string.slingshot_groups_remove_app, label)) { onRemove(); true })
    }
    Surface(
        color = preferenceGroupColor(),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .semantics { customActions = actions }
            .then(modifier)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected != null) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            }
            dragHandle()
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 2,
            )
            IconButton(onClick = onTop, enabled = canTop) {
                Icon(
                    imageVector = Icons.Filled.VerticalAlignTop,
                    contentDescription = stringResource(R.string.slingshot_groups_move_top),
                )
            }
            IconButton(onClick = onBottom, enabled = canBottom) {
                Icon(
                    imageVector = Icons.Filled.VerticalAlignBottom,
                    contentDescription = stringResource(R.string.slingshot_groups_move_bottom),
                )
            }
            if (canRemove) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.semantics {
                        contentDescription = label
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.slingshot_groups_remove_app, label),
                    )
                }
            }
        }
    }
}
