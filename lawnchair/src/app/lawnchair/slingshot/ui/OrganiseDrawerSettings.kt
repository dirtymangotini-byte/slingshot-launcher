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
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import app.lawnchair.ui.preferences.navigation.SlingshotGroupEdit
import app.lawnchair.ui.theme.preferenceGroupColor
import app.lawnchair.usage.UsageStore
import com.android.launcher3.R
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.ComponentKey
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private data class GroupApp(
    val key: String,
    val label: String,
    val packageName: String,
    val androidCategory: String?,
    val isWork: Boolean,
    val installTime: Long,
)

private fun loadGroupApps(context: Context): List<GroupApp> {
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
                0,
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

private fun categoryOf(app: GroupApp, overrides: Map<String, String>): String {
    val chosen = AppCategories.categoryFor(app.packageName, app.androidCategory, overrides[app.key])
    return if (chosen in AppCategories.BUILT_IN_ORDER) chosen else AppCategories.OTHER
}

private fun memberApps(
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

private fun orderGroupApps(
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
 * Slingshot 2.0.43: one screen for every group in the app drawer. The order here is the order
 * of the tabs and folders in the drawer. Drag a row, or use Move to top / Move to bottom.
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
    val sort = remember(version) { GroupStore.sort(context) }
    val apps = remember { loadGroupApps(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val listState = rememberLazyListState()
    var showSort by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = from.key as? String
        val toId = to.key as? String
        if (fromId != null && toId != null) {
            GroupStore.moveGroupTo(context, fromId, toId)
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
    ) {
        item(key = "explanation") {
            Text(
                text = stringResource(R.string.slingshot_groups_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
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
        itemsIndexed(
            items = groups,
            key = { _, group -> group.id },
        ) { index, group ->
            ReorderableItem(state = reorderState, key = group.id) {
                val scope = this
                val interactionSource = remember { MutableInteractionSource() }
                val count = remember(group, apps, overrides) {
                    memberApps(group, apps, overrides).size
                }
                val name = GroupStore.label(context, group)
                GroupOrganiseRow(
                    name = name,
                    count = count,
                    style = group.style,
                    canTop = index > 0,
                    canBottom = index < groups.lastIndex,
                    onClick = { navController.navigate(SlingshotGroupEdit(group.id)) },
                    onTop = { GroupStore.moveGroupTop(context, group.id) },
                    onBottom = { GroupStore.moveGroupBottom(context, group.id) },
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
        item(key = "add_group") {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_groups_add),
                    subtitle = stringResource(R.string.slingshot_groups_add_desc),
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
            title = { Text(stringResource(R.string.slingshot_groups_add)) },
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
                        val created = GroupStore.addGroup(context, newName, AppGroupStyle.TAB)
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
    dragHandle: @Composable () -> Unit,
) {
    Surface(
        color = preferenceGroupColor(),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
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
                        text = androidx.compose.ui.platform.LocalContext.current.resources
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
        }
    }
}

/**
 * Edit one group: its name, Tab or Folder, keep apps in the main list, delete, and its app list
 * with drag reorder and Move to top / Move to bottom.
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
    val sort = remember(version) { GroupStore.sort(context) }
    val apps = remember { loadGroupApps(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val listState = rememberLazyListState()
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showDelete by remember { mutableStateOf(false) }

    if (group == null) {
        PreferenceLayoutLazyColumn(label = stringResource(R.string.slingshot_organise_drawer), modifier = modifier) {
            item { Text(stringResource(R.string.slingshot_groups_no_apps), modifier = Modifier.padding(20.dp)) }
        }
        return
    }
    val name = GroupStore.label(context, group)
    val locked = DrawerGroups.isLocked(group)
    val canStyle = group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY
    val members = remember(version, group, apps, overrides) {
        memberApps(group, apps, overrides)
    }
    val ordered = remember(version, group, members, sort) {
        orderGroupApps(context, group, members)
    }
    val displayedKeys = ordered.map { it.key }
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
        if (fromKey != null && toKey != null) applyDrag(fromKey, toKey)
    }

    PreferenceLayoutLazyColumn(
        label = name,
        modifier = modifier,
        state = listState,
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
        if (group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY) {
            item(key = "keep_main") {
                PreferenceGroup {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Switch(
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
        if (!locked) {
            item(key = "delete") {
                PreferenceGroup {
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_groups_delete),
                        subtitle = stringResource(R.string.slingshot_groups_delete_body),
                        onClick = { showDelete = true },
                    )
                }
            }
        }
        item(key = "apps_heading") {
            PreferenceGroupHeading(stringResource(R.string.slingshot_groups_app_list))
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
                    text = stringResource(R.string.slingshot_groups_no_apps),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(
            items = ordered,
            key = { _, app -> app.key },
        ) { index, app ->
            ReorderableItem(state = reorderState, key = app.key) {
                val scope = this
                val interactionSource = remember { MutableInteractionSource() }
                val canRemove = group.kind == GroupKind.CUSTOM || group.kind == GroupKind.CATEGORY
                AppOrderRow(
                    label = app.label,
                    canTop = index > 0,
                    canBottom = index < ordered.lastIndex,
                    canRemove = canRemove,
                    onTop = { applyMove(app.key, 0) },
                    onBottom = { applyMove(app.key, ordered.lastIndex) },
                    onRemove = {
                        GroupStore.setGroupApp(context, groupId, app.key, false)
                        version++
                    },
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
                                contentDescription = stringResource(R.string.slingshot_groups_drag_app, app.label),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                                    GroupStore.setGroupApp(context, groupId, app.key, true)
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

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.slingshot_groups_delete_title, name)) },
            text = { Text(stringResource(R.string.slingshot_groups_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        GroupStore.deleteGroup(context, groupId)
                        navController.popBackStack()
                    },
                ) {
                    Text(stringResource(R.string.slingshot_groups_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }
}

@Composable
private fun AppOrderRow(
    label: String,
    canTop: Boolean,
    canBottom: Boolean,
    canRemove: Boolean,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onRemove: () -> Unit,
    dragHandle: @Composable () -> Unit,
) {
    Surface(
        color = preferenceGroupColor(),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
