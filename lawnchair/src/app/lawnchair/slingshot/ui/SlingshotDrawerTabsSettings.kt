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

import android.content.Intent
import android.os.Process
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.DrawerTabStore
import app.lawnchair.slingshot.categories.DrawerTabs
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R
import com.android.launcher3.util.ComponentKey

private data class TabLaunchableApp(val key: String, val label: String)

/**
 * 2.0.35: one App groups setting for folders and tabs, like Nova. Add, rename, reorder or
 * delete a group, choose Folder or Tab, choose if its apps also stay in the main list, pick the
 * default tab and assign apps. All of it is saved in `slingshot_drawer_tabs.xml` and backed up.
 */
@Composable
fun SlingshotDrawerTabsPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var appToEdit by remember { mutableStateOf<TabLaunchableApp?>(null) }

    val tabs = remember(version) { DrawerTabStore.tabs(context) }
    val defaultId = remember(version) { DrawerTabStore.defaultTabId(context) }
    val apps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
                val activity = ri.activityInfo ?: return@mapNotNull null
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrNull() ?: activity.name
                TabLaunchableApp(
                    key = ComponentKey(
                        android.content.ComponentName(activity.packageName, activity.name),
                        Process.myUserHandle(),
                    ).toString(),
                    label = label,
                )
            }.distinctBy { it.key }.sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }.filter { app -> !app.key.contains(context.packageName + "/") }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_drawer_tabs_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_drawer_tabs_title),
            description = stringResource(R.string.slingshot_drawer_tabs_desc),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { DrawerTabStore.setDefaultTab(context, DrawerTabs.ALL); version++ }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = defaultId == DrawerTabs.ALL, onClick = null)
                Text(
                    text = stringResource(R.string.slingshot_drawer_tab_all),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            tabs.forEachIndexed { index, tab ->
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = defaultId == tab.id,
                            enabled = tab.style == AppGroupStyle.TAB,
                            onClick = { DrawerTabStore.setDefaultTab(context, tab.id); version++ },
                        )
                        Text(
                            text = tab.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        if (index > 0) {
                            TextButton(onClick = { DrawerTabStore.moveTab(context, tab.id, -1); version++ }) {
                                Text(stringResource(R.string.slingshot_categories_move_up))
                            }
                        }
                        if (index < tabs.size - 1) {
                            TextButton(onClick = { DrawerTabStore.moveTab(context, tab.id, 1); version++ }) {
                                Text(stringResource(R.string.slingshot_categories_move_down))
                            }
                        }
                        TextButton(onClick = { renameTarget = tab.id to tab.name }) {
                            Text(stringResource(R.string.slingshot_drawer_tabs_rename))
                        }
                        TextButton(onClick = { DrawerTabStore.deleteTab(context, tab.id); version++ }) {
                            Text(stringResource(R.string.slingshot_categories_remove))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.slingshot_app_group_style),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            DrawerTabStore.setGroupStyle(context, tab.id, AppGroupStyle.FOLDER)
                            version++
                        }) {
                            Text(
                                text = stringResource(R.string.slingshot_app_group_folder),
                                color = if (tab.style == AppGroupStyle.FOLDER) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        TextButton(onClick = {
                            DrawerTabStore.setGroupStyle(context, tab.id, AppGroupStyle.TAB)
                            version++
                        }) {
                            Text(
                                text = stringResource(R.string.slingshot_app_group_tab),
                                color = if (tab.style == AppGroupStyle.TAB) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                DrawerTabStore.setShowInMainList(context, tab.id, !tab.showInMainList)
                                version++
                            }
                            .padding(start = 40.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = tab.showInMainList, onCheckedChange = null)
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = stringResource(R.string.slingshot_app_group_show_main),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.slingshot_app_group_show_main_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            ClickablePreference(
                label = stringResource(R.string.slingshot_drawer_tabs_add),
                subtitle = stringResource(R.string.slingshot_drawer_tabs_add_desc),
                onClick = { showAdd = true },
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_drawer_tabs_apps_heading)) {
            if (tabs.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_drawer_tabs_no_tabs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            } else {
                apps.forEach { app ->
                    val memberships = tabs.filter { app.key in it.appKeys }.map { it.name }
                    ClickablePreference(
                        label = app.label,
                        subtitle = if (memberships.isEmpty()) {
                            stringResource(R.string.slingshot_drawer_tabs_app_all_only)
                        } else {
                            memberships.joinToString(", ")
                        },
                        onClick = { appToEdit = app },
                    )
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.slingshot_drawer_tabs_add)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; failed = false },
                        singleLine = true,
                        label = { Text(stringResource(R.string.slingshot_drawer_tabs_name_hint)) },
                    )
                    if (failed) {
                        Text(
                            text = stringResource(R.string.slingshot_categories_add_exists),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (DrawerTabStore.addTab(context, name) == null) {
                        failed = true
                    } else {
                        version++
                        showAdd = false
                    }
                }) { Text(stringResource(R.string.slingshot_categories_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(R.string.slingshot_categories_cancel))
                }
            },
        )
    }

    renameTarget?.let { (id, currentName) ->
        var name by remember(id) { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.slingshot_drawer_tabs_rename)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_drawer_tabs_name_hint)) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    DrawerTabStore.renameTab(context, id, name)
                    version++
                    renameTarget = null
                }) { Text(stringResource(R.string.slingshot_mc_settings_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.slingshot_categories_cancel))
                }
            },
        )
    }

    appToEdit?.let { app ->
        val latest = DrawerTabStore.tabs(context)
        AlertDialog(
            onDismissRequest = { appToEdit = null },
            title = { Text(stringResource(R.string.slingshot_drawer_tabs_pick_title, app.label)) },
            text = {
                Column {
                    latest.forEach { tab ->
                        val checked = app.key in tab.appKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    DrawerTabStore.setAppTab(context, tab.id, app.key, !checked)
                                    version++
                                    appToEdit = null
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(text = tab.name, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { appToEdit = null }) {
                    Text(stringResource(R.string.slingshot_categories_ok))
                }
            },
        )
    }
}
