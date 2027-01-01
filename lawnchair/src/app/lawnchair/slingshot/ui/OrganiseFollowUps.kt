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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.categories.AppCategories
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.DrawerGroup
import app.lawnchair.slingshot.categories.DrawerGroups
import app.lawnchair.slingshot.categories.GroupKind
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupHeading
import app.lawnchair.ui.preferences.components.layout.PreferenceLayoutLazyColumn
import app.lawnchair.ui.preferences.navigation.SlingshotAppPlacement
import app.lawnchair.ui.preferences.navigation.SlingshotGroupEdit
import com.android.launcher3.R

/** Bottom bar with Undo and Redo for every layout change on this screen. */
@Composable
fun OrganiseUndoBar(context: Context) {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val canUndo = remember(version) { GroupStore.canUndo() }
    val canRedo = remember(version) { GroupStore.canRedo() }
    if (!canUndo && !canRedo) return
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.slingshot_groups_change_saved),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(
                onClick = { GroupStore.undo(context) },
                enabled = canUndo,
            ) {
                Text(stringResource(R.string.slingshot_groups_undo))
            }
            TextButton(
                onClick = { GroupStore.redo(context) },
                enabled = canRedo,
            ) {
                Text(stringResource(R.string.slingshot_groups_redo))
            }
        }
    }
}

/** Auto-place rules: choose a custom tab or folder for new apps of each built-in category. */
@Composable
fun SlingshotAutoPlacePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val enabled = remember(version) { GroupStore.autoPlaceEnabled(context) }
    val rules = remember(version) { GroupStore.autoPlaceRules(context) }
    val groups = remember(version) { GroupStore.groups(context) }
    val destinations = remember(version, groups) {
        groups.filter {
            it.kind == GroupKind.CUSTOM && (it.style == AppGroupStyle.TAB || it.style == AppGroupStyle.FOLDER)
        }
    }
    var pickCategory by remember { mutableStateOf<String?>(null) }

    PreferenceLayoutLazyColumn(
        label = stringResource(R.string.slingshot_groups_auto_place),
        modifier = modifier,
        bottomBar = { OrganiseUndoBar(context) },
    ) {
        item(key = "explanation") {
            Text(
                text = stringResource(R.string.slingshot_groups_auto_place_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        item(key = "enabled") {
            PreferenceGroup {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Switch(
                        checked = enabled,
                        onCheckedChange = { GroupStore.setAutoPlaceEnabled(context, it) },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 16.dp),
                    )
                    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 72.dp, top = 12.dp, bottom = 12.dp)) {
                        Text(
                            text = stringResource(R.string.slingshot_groups_auto_place),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(if (enabled) R.string.slingshot_groups_auto_place_on else R.string.slingshot_groups_auto_place_off),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (destinations.isEmpty()) {
            item(key = "no_destinations") {
                Text(
                    text = stringResource(R.string.slingshot_groups_auto_place_no_groups),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        items(AppCategories.BUILT_IN_ORDER, key = { "cat:$it" }) { category ->
            val categoryLabel = context.getString(AppCategoryStore.builtInLabelRes(category))
            val destination = rules[category]?.let { id ->
                groups.firstOrNull { it.id == id }?.let { GroupStore.label(context, it) }
            } ?: stringResource(R.string.slingshot_groups_auto_place_off)
            PreferenceGroup {
                ClickablePreference(
                    label = categoryLabel,
                    subtitle = destination,
                    onClick = { pickCategory = category },
                )
            }
        }
        item(key = "bottom_space") {
            Spacer(Modifier.padding(bottom = 24.dp))
        }
    }

    val category = pickCategory
    if (category != null) {
        val categoryLabel = context.getString(AppCategoryStore.builtInLabelRes(category))
        val selectedId = rules[category]
        AlertDialog(
            onDismissRequest = { pickCategory = null },
            title = { Text(stringResource(R.string.slingshot_groups_auto_place_category_title, categoryLabel)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                GroupStore.setAutoPlaceRule(context, category, null)
                                pickCategory = null
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedId == null, onClick = null)
                        Text(
                            text = stringResource(R.string.slingshot_groups_auto_place_off),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    destinations.forEach { group ->
                        val isFolder = group.style == AppGroupStyle.FOLDER
                        val parentLabel = if (isFolder) {
                            group.parentId?.let { id -> groups.firstOrNull { it.id == id } }
                                ?.let { GroupStore.label(context, it) }
                        } else {
                            null
                        }
                        val label = if (isFolder && parentLabel != null) {
                            context.getString(
                                R.string.slingshot_groups_location_folder,
                                parentLabel,
                                GroupStore.label(context, group),
                            )
                        } else {
                            GroupStore.label(context, group)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    GroupStore.setAutoPlaceRule(context, category, group.id)
                                    pickCategory = null
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selectedId == group.id, onClick = null)
                            Text(
                                text = label,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickCategory = null }) {
                    Text(stringResource(R.string.slingshot_groups_cancel))
                }
            },
        )
    }
}

@Composable
private fun HealthCountRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (value.isNotEmpty()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun locationFor(
    context: Context,
    groups: List<DrawerGroup>,
    app: GroupApp,
    overrides: Map<String, String>,
    alsoShow: Set<String>,
): String {
    val placement = DrawerGroups.placementFor(groups, app.key)
    if (placement != null) {
        val tab = groups.firstOrNull { it.id == placement.tabId }
        val folder = placement.folderId?.let { id -> groups.firstOrNull { it.id == id } }
        val base = if (tab != null && folder != null) {
            context.getString(
                R.string.slingshot_groups_location_folder,
                GroupStore.label(context, tab),
                GroupStore.label(context, folder),
            )
        } else if (tab != null) {
            context.getString(R.string.slingshot_groups_location_tab, GroupStore.label(context, tab))
        } else {
            context.getString(R.string.slingshot_groups_location_default)
        }
        return if (app.key in alsoShow) {
            context.getString(R.string.slingshot_groups_location_flagged, base)
        } else {
            base
        }
    }
    val categoryId = categoryOf(app, overrides)
    val categoryGroup = groups.firstOrNull { it.id == categoryId && it.kind == GroupKind.CATEGORY }
    return if (categoryGroup != null) {
        context.getString(R.string.slingshot_groups_location_tab, GroupStore.label(context, categoryGroup))
    } else {
        context.getString(R.string.slingshot_groups_location_default)
    }
}

/**
 * Search every installed app, show where it sits in the tab and folder tree, and open its
 * placement screen. With no search text it shows the placement health summary and lists.
 */
@Composable
fun SlingshotPlacementHealthPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val listener: () -> Unit = { version++ }
        GroupStore.addListener(listener)
        onDispose { GroupStore.removeListener(listener) }
    }
    val groups = remember(version) { GroupStore.groups(context) }
    val overrides = remember(version) { GroupStore.overrides(context) }
    val alsoShow = remember(version) { GroupStore.alsoShowInDefault(context) }
    val apps = remember { loadGroupApps(context) }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val health = remember(version, groups, apps, overrides, alsoShow) {
        DrawerGroups.placementHealth(
            groups = groups,
            installedKeys = byKey.keys,
            alsoShow = alsoShow,
            categoryOf = { key -> byKey[key]?.let { categoryOf(it, overrides) } ?: AppCategories.OTHER },
        )
    }
    var query by remember { mutableStateOf("") }
    val matches = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList() else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    val groupLabels = remember(version, groups) { groups.associate { it.id to GroupStore.label(context, it) } }

    PreferenceLayoutLazyColumn(
        label = stringResource(R.string.slingshot_groups_health_title),
        modifier = modifier,
        bottomBar = { OrganiseUndoBar(context) },
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(stringResource(R.string.slingshot_groups_health_search)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        if (query.isNotBlank()) {
            item(key = "match_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health_title))
            }
            if (matches.isEmpty()) {
                item(key = "no_matches") {
                    Text(
                        text = stringResource(R.string.slingshot_groups_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
            }
            items(matches, key = { "match:${it.key}" }) { app ->
                PreferenceGroup {
                    ClickablePreference(
                        label = app.label,
                        subtitle = locationFor(context, groups, app, overrides, alsoShow),
                        onClick = { navController.navigate(SlingshotAppPlacement(app.key, app.label)) },
                    )
                }
            }
        } else {
            item(key = "summary_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health))
            }
            item(key = "summary") {
                PreferenceGroup {
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_only_default), health.onlyDefault.size.toString())
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_empty_tabs), health.emptyTabs.size.toString())
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_empty_folders), health.emptyFolders.size.toString())
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_hidden), health.hiddenApps.size.toString())
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_flagged), health.flaggedApps.size.toString())
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_folders, health.folderCount), "")
                    HealthCountRow(stringResource(R.string.slingshot_groups_health_missing), health.missingKeys.size.toString())
                }
            }
            item(key = "empty_tabs_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health_empty_tabs))
            }
            if (health.emptyTabs.isEmpty() && health.emptyFolders.isEmpty()) {
                item(key = "empty_none") {
                    Text(
                        text = stringResource(R.string.slingshot_groups_health_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }
            items(health.emptyTabs, key = { "empty_tab:$it" }) { id ->
                val group = groups.firstOrNull { it.id == id }
                if (group != null) {
                    PreferenceGroup {
                        ClickablePreference(
                            label = groupLabels[id] ?: id,
                            subtitle = stringResource(
                                if (group.style == AppGroupStyle.FOLDER) R.string.slingshot_groups_folder
                                else R.string.slingshot_groups_tab,
                            ),
                            onClick = { navController.navigate(SlingshotGroupEdit(id)) },
                        )
                    }
                }
            }
            items(health.emptyFolders, key = { "empty_folder:$it" }) { id ->
                val group = groups.firstOrNull { it.id == id }
                if (group != null) {
                    PreferenceGroup {
                        ClickablePreference(
                            label = groupLabels[id] ?: id,
                            subtitle = stringResource(R.string.slingshot_groups_folder),
                            onClick = { navController.navigate(SlingshotGroupEdit(id)) },
                        )
                    }
                }
            }
            if (health.hiddenApps.isNotEmpty()) {
                item(key = "hidden_heading") {
                    PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health_hidden))
                }
                items(health.hiddenApps, key = { "hidden:$it" }) { key ->
                    val app = byKey[key]
                    PreferenceGroup {
                        ClickablePreference(
                            label = app?.label ?: key,
                            subtitle = if (app != null) locationFor(context, groups, app, overrides, alsoShow) else key,
                            onClick = { if (app != null) navController.navigate(SlingshotAppPlacement(app.key, app.label)) },
                        )
                    }
                }
            }
            if (health.missingKeys.isNotEmpty()) {
                item(key = "missing_heading") {
                    PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health_missing))
                }
                items(health.missingKeys, key = { "missing:$it" }) { key ->
                    Text(
                        text = key,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                }
            }
            item(key = "only_default_heading") {
                PreferenceGroupHeading(stringResource(R.string.slingshot_groups_health_only_default))
            }
            items(health.onlyDefault, key = { "default:$it" }) { key ->
                val app = byKey[key] ?: return@items
                PreferenceGroup {
                    ClickablePreference(
                        label = app.label,
                        subtitle = locationFor(context, groups, app, overrides, alsoShow),
                        onClick = { navController.navigate(SlingshotAppPlacement(app.key, app.label)) },
                    )
                }
            }
        }
        item(key = "bottom_space") {
            Spacer(Modifier.padding(bottom = 24.dp))
        }
    }
}
