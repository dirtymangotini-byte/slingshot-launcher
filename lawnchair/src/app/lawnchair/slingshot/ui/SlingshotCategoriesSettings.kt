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
import android.content.pm.PackageManager
import android.os.Process
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import app.lawnchair.slingshot.categories.AppCategories
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R
import com.android.launcher3.util.ComponentKey

private data class LaunchableApp(
    val key: String,
    val label: String,
    val packageName: String,
    val androidCategory: String?,
)

/**
 * Edit categories screen: set the category order (up/down), add or remove your own categories,
 * and change any app's category by hand. Everything is stored on the phone.
 */
@Composable
fun SlingshotCategoriesPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var appToEdit by remember { mutableStateOf<LaunchableApp?>(null) }

    val order = remember(version) { AppCategoryStore.order(context) }
    val labels = remember(version) { AppCategoryStore.labels(context) }
    val overrides = remember(version) { AppCategoryStore.overrides(context) }
    val apps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val androidCategories = HashMap<String, String?>()
        fun androidCategoryOf(pkg: String): String? = androidCategories.getOrPut(pkg) {
            runCatching {
                val filter = pm.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg),
                    0,
                ).firstOrNull()?.filter
                filter?.categoriesIterator()?.asSequence()?.firstOrNull { category ->
                    category != Intent.CATEGORY_LAUNCHER && category != Intent.CATEGORY_DEFAULT
                }
            }.getOrNull()
        }
        runCatching {
            pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
                val activity = ri.activityInfo ?: return@mapNotNull null
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrNull() ?: activity.name
                LaunchableApp(
                    key = ComponentKey(
                        android.content.ComponentName(activity.packageName, activity.name),
                        Process.myUserHandle(),
                    ).toString(),
                    label = label,
                    packageName = activity.packageName,
                    androidCategory = androidCategoryOf(activity.packageName),
                )
            }.distinctBy { it.key }.sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }.filter { app -> app.packageName != context.packageName }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_edit_categories),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_categories_heading),
            description = stringResource(R.string.slingshot_categories_desc_text),
        ) {
            order.forEachIndexed { index, id ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = labels[id] ?: id,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (index > 0) {
                        TextButton(onClick = {
                            AppCategoryStore.moveCategory(context, id, -1)
                            version++
                        }) {
                            Text(stringResource(R.string.slingshot_categories_move_up))
                        }
                    }
                    if (index < order.size - 1) {
                        TextButton(onClick = {
                            AppCategoryStore.moveCategory(context, id, 1)
                            version++
                        }) {
                            Text(stringResource(R.string.slingshot_categories_move_down))
                        }
                    }
                    if (!AppCategories.isBuiltIn(id)) {
                        TextButton(onClick = {
                            AppCategoryStore.removeUserCategory(context, id)
                            version++
                        }) {
                            Text(stringResource(R.string.slingshot_categories_remove))
                        }
                    }
                }
            }
            ClickablePreference(
                label = stringResource(R.string.slingshot_categories_add),
                subtitle = stringResource(R.string.slingshot_categories_add_desc),
                onClick = { showAdd = true },
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_categories_apps_heading)) {
            apps.forEach { app ->
                val categoryId = AppCategories.categoryFor(
                    app.packageName,
                    app.androidCategory,
                    overrides[app.key],
                )
                ClickablePreference(
                    label = app.label,
                    subtitle = stringResource(
                        R.string.slingshot_categories_app_category,
                        labels[categoryId] ?: stringResource(R.string.slingshot_category_other),
                    ),
                    onClick = { appToEdit = app },
                )
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.slingshot_categories_add)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            failed = false
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.slingshot_categories_add_hint)) },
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
                    if (AppCategoryStore.addUserCategory(context, name) == null) {
                        failed = true
                    } else {
                        version++
                        showAdd = false
                    }
                }) {
                    Text(stringResource(R.string.slingshot_categories_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(R.string.slingshot_categories_cancel))
                }
            },
        )
    }

    val editing = appToEdit
    if (editing != null) {
        val current = AppCategories.categoryFor(
            editing.packageName,
            editing.androidCategory,
            AppCategoryStore.overrides(context)[editing.key],
        )
        val suggested = AppCategories.suggest(editing.packageName, editing.androidCategory)
        AlertDialog(
            onDismissRequest = { appToEdit = null },
            title = { Text(stringResource(R.string.slingshot_categories_pick_title, editing.label)) },
            text = {
                Column {
                    AppCategoryStore.order(context).forEach { id ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    AppCategoryStore.setOverride(context, editing.key, id)
                                    version++
                                    appToEdit = null
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = id == current, onClick = null)
                            Text(
                                text = labels[id] ?: id,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                AppCategoryStore.clearOverride(context, editing.key)
                                version++
                                appToEdit = null
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.slingshot_categories_auto,
                                labels[suggested] ?: stringResource(R.string.slingshot_category_other),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { appToEdit = null }) {
                    Text(stringResource(R.string.slingshot_categories_cancel))
                }
            },
        )
    }
}
