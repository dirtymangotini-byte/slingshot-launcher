/*
 * Copyright 2021, Lawnchair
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

package app.lawnchair.ui.preferences.destinations

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.slingshot.help.SimpleMode
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGrouping
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.AppDrawerHapticFeedbackPreference
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.colorpreference.ColorPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreferenceWithPreview
import app.lawnchair.ui.preferences.components.controls.WarningPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.AppDrawerHiddenApps
import app.lawnchair.ui.preferences.navigation.Predictions
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionData
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionRules
import app.lawnchair.ui.preferences.navigation.SlingshotCategories
import app.lawnchair.ui.preferences.navigation.SlingshotDrawerTabs
import app.lawnchair.ui.preferences.navigation.SlingshotTabOrder
import app.lawnchair.usage.UsageStore
import app.lawnchair.util.lifecycleState
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.R

object AppDrawerRoutes {
    const val HIDDEN_APPS = "hiddenApps"
}

@Composable
fun AppDrawerPreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    val context = LocalContext.current
    val resources = context.resources
    val isFoldable = InvariantDeviceProfile.deviceType == InvariantDeviceProfile.TYPE_MULTI_DISPLAY
    var categoriesVersion by remember { mutableIntStateOf(0) }
    val categoriesEnabled = remember(categoriesVersion) { AppCategoryStore.isEnabled(context) }
    val grouping = remember(categoriesVersion) { AppCategoryStore.grouping(context) }
    val sort = remember(categoriesVersion) { AppCategoryStore.sort(context) }
    var showGrouping by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var smallWins by remember { mutableStateOf(SmallWinsSettings.values(context)) }

    PreferenceLayout(
        label = stringResource(id = R.string.app_drawer_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        val drawerListAdapter = prefs.drawerList.getAdapter()
        Column {
            DrawerLayoutPreference(drawerListAdapter)
        }
        PreferenceGroup(heading = stringResource(id = R.string.slingshot_categories_heading)) {
            SwitchPreference(
                checked = categoriesEnabled,
                onCheckedChange = { checked ->
                    AppCategoryStore.setEnabled(context, checked)
                    categoriesVersion++
                },
                label = stringResource(id = R.string.slingshot_categories_on),
                description = stringResource(id = R.string.slingshot_categories_on_desc),
            )
            ClickablePreference(
                label = stringResource(id = R.string.slingshot_grouping),
                subtitle = stringResource(
                    id = R.string.slingshot_grouping_current,
                    when (grouping) {
                        DrawerGrouping.FLAT -> stringResource(id = R.string.slingshot_grouping_flat)
                        DrawerGrouping.SECTIONS -> stringResource(id = R.string.slingshot_grouping_sections)
                        DrawerGrouping.PAGES -> stringResource(id = R.string.slingshot_grouping_pages)
                    },
                ),
                onClick = { showGrouping = true },
            )
            ClickablePreference(
                label = stringResource(id = R.string.slingshot_category_sort),
                subtitle = stringResource(
                    id = R.string.slingshot_grouping_current,
                    when (sort) {
                        CategorySort.NAME -> stringResource(id = R.string.slingshot_category_sort_name)
                        CategorySort.MOST_USED -> stringResource(id = R.string.slingshot_category_sort_most_used)
                        CategorySort.RECENTLY_INSTALLED -> stringResource(id = R.string.slingshot_category_sort_recently_installed)
                        CategorySort.RECENTLY_USED -> stringResource(id = R.string.slingshot_category_sort_recently_used)
                        CategorySort.CUSTOM -> stringResource(id = R.string.slingshot_category_sort_custom)
                    },
                ),
                onClick = { showSort = true },
            )
            NavigationActionPreference(
                label = stringResource(id = R.string.slingshot_edit_categories),
                subtitle = stringResource(id = R.string.slingshot_edit_categories_desc),
                destination = SlingshotCategories,
            )
            NavigationActionPreference(
                label = stringResource(id = R.string.slingshot_drawer_tabs_title),
                subtitle = stringResource(id = R.string.slingshot_drawer_tabs_desc),
                destination = SlingshotDrawerTabs,
            )
            NavigationActionPreference(
                label = stringResource(id = R.string.slingshot_tab_order_title),
                subtitle = stringResource(id = R.string.slingshot_tab_order_desc),
                destination = SlingshotTabOrder,
            )
            val flowerAdapter = prefs.flowerGrid.getAdapter()
            SwitchPreference(
                adapter = flowerAdapter,
                label = stringResource(id = R.string.slingshot_flower_grid),
                description = stringResource(id = R.string.slingshot_flower_grid_desc),
            )
            ExpandAndShrink(visible = flowerAdapter.state.value) {
                SliderPreference(
                    adapter = prefs.flowerGridRows.getAdapter(),
                    label = stringResource(id = R.string.slingshot_flower_rows),
                    valueRange = 3..10,
                    step = 1,
                )
            }
        }
        val hiddenApps = prefs2.hiddenApps.getAdapter().state.value
        PreferenceGroup(heading = stringResource(id = R.string.general_label)) {
            NavigationActionPreference(
                label = stringResource(id = R.string.hidden_apps_label),
                destination = AppDrawerHiddenApps,
                subtitle = resources.getQuantityString(R.plurals.apps_count, hiddenApps.size, hiddenApps.size),
            )
            SearchBarPreference(SearchRoute.DRAWER_SEARCH, showLabel = false)
            NavigationActionPreference(
                label = stringResource(R.string.suggestion_pref_screen_title),
                destination = Predictions,
            )
            AppDrawerHapticFeedbackPreference()
        }
        PreferenceGroup(heading = stringResource(id = R.string.slingshot_drawer_usage_group)) {
            val showMostUsedAdapter = prefs.showMostUsedApps.getAdapter()
            val showPredictedAdapter = prefs.showPredictedApps.getAdapter()
            val locationAdapter = prefs.usageLocationEnabled.getAdapter()
            var hasLocationPermission by remember {
                mutableStateOf(
                    context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED,
                )
            }
            val resumed = lifecycleState().isAtLeast(Lifecycle.State.RESUMED)
            if (resumed) {
                DisposableEffect(context) {
                    hasLocationPermission = context.checkSelfPermission(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    onDispose {}
                }
            }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { granted ->
                hasLocationPermission = granted
                locationAdapter.onChange(granted)
                if (!granted) {
                    UsageStore.getInstance(context).stripLocations()
                }
            }
            SwitchPreference(
                adapter = showMostUsedAdapter,
                label = stringResource(id = R.string.slingshot_show_most_used),
                description = stringResource(id = R.string.slingshot_show_most_used_desc),
            )
            SliderPreference(
                label = stringResource(id = R.string.slingshot_most_used_count),
                adapter = prefs.mostUsedAppCount.getAdapter(),
                valueRange = 1..8,
                step = 1,
                enabled = showMostUsedAdapter.state.value,
            )
            SwitchPreference(
                adapter = showPredictedAdapter,
                label = stringResource(id = R.string.slingshot_show_predicted),
                description = stringResource(id = R.string.slingshot_show_predicted_desc),
            )
            SliderPreference(
                label = stringResource(id = R.string.slingshot_predicted_count),
                adapter = prefs.predictedAppCount.getAdapter(),
                valueRange = 1..8,
                step = 1,
                enabled = showPredictedAdapter.state.value,
            )
            SwitchPreference(
                checked = locationAdapter.state.value && hasLocationPermission,
                onCheckedChange = { checked ->
                    if (!checked) {
                        locationAdapter.onChange(false)
                        UsageStore.getInstance(context).stripLocations()
                    } else if (hasLocationPermission) {
                        locationAdapter.onChange(true)
                    } else {
                        permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                },
                label = stringResource(id = R.string.slingshot_usage_location),
                description = stringResource(id = R.string.slingshot_usage_location_desc),
            )
            ClickablePreference(
                label = stringResource(id = R.string.slingshot_reset_usage),
                subtitle = stringResource(id = R.string.slingshot_reset_usage_desc),
                onClick = { UsageStore.getInstance(context).reset() },
            )
            if (!SimpleMode.isEnabled(context)) {
                NavigationActionPreference(
                    label = stringResource(id = R.string.slingshot_prediction_data_title),
                    subtitle = stringResource(id = R.string.slingshot_prediction_data_desc),
                    destination = SlingshotPredictionData,
                )
                NavigationActionPreference(
                    label = stringResource(id = R.string.slingshot_app_rules_title),
                    subtitle = stringResource(id = R.string.slingshot_app_rules_desc),
                    destination = SlingshotPredictionRules,
                )
            }
        }
        PreferenceGroup(heading = stringResource(R.string.style)) {
            ColorPreference(preference = prefs2.appDrawerBackgroundColor)
            SliderPreference(
                label = stringResource(id = R.string.background_opacity),
                adapter = prefs.drawerOpacity.getAdapter(),
                step = 0.1f,
                valueRange = 0F..1F,
                showAsPercentage = true,
            )
            ColorPreference(preference = prefs2.workProfileTabBackgroundColor)
            SwitchPreference(
                label = stringResource(id = R.string.work_profile_tab_container_background_label),
                adapter = prefs2.workProfileTabContainerBackground.getAdapter(),
            )
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_search_bar_background),
                adapter = prefs2.appDrawerSearchBarBackground.getAdapter(),
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.grid)) {
            val drawerColumnsAdapter = prefs2.drawerColumns.getAdapter()
            val drawerColumnsUnfoldedAdapter = prefs2.drawerColumnsUnfolded.getAdapter()
            if (isFoldable) {
                SliderPreference(
                    label = stringResource(id = R.string.state_folded, stringResource(id = R.string.app_drawer_columns)),
                    adapter = drawerColumnsAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
                SliderPreference(
                    label = stringResource(id = R.string.state_unfolded, stringResource(id = R.string.app_drawer_columns)),
                    adapter = drawerColumnsUnfoldedAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
                ExpandAndShrink(
                    visible = drawerColumnsAdapter.state.value > drawerColumnsUnfoldedAdapter.state.value,
                ) {
                    WarningPreference(
                        text = stringResource(id = R.string.foldable_columns_error),
                    )
                }
            } else {
                SliderPreference(
                    label = stringResource(id = R.string.app_drawer_columns),
                    adapter = drawerColumnsAdapter,
                    step = 1,
                    valueRange = 3..10,
                )
            }
            SliderPreference(
                adapter = preferenceManager().drawerGridRows.getAdapter(),
                label = stringResource(id = R.string.slingshot_drawer_rows),
                valueRange = 3..8,
                step = 1,
            )
            SwitchPreference(
                adapter = preferenceManager().drawerFoldersBeforeApps.getAdapter(),
                label = stringResource(id = R.string.slingshot_drawer_folders_first),
            )
            SliderPreference(
                adapter = prefs2.drawerLeftRightMarginFactor.getAdapter(),
                label = stringResource(id = R.string.app_drawer_indent_label),
                valueRange = 0.0F..1.5F,
                step = 0.05F,
                showAsPercentage = true,
            )
            SliderPreference(
                adapter = prefs2.drawerPaddingTopFactor.getAdapter(),
                label = stringResource(id = R.string.top_padding_label),
                valueRange = 1.0F..2.0F,
                step = 0.05F,
                showAsPercentage = true,
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.advanced)) {
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_remember_position_title),
                description = stringResource(id = R.string.pref_all_apps_remember_position_description),
                adapter = prefs2.rememberPosition.getAdapter(),
            )
            SwitchPreference(
                label = stringResource(id = R.string.pref_all_apps_show_scrollbar_title),
                adapter = prefs2.showScrollbar.getAdapter(),
            )
            SwitchPreference(
                checked = smallWins.drawerLetterIndex,
                onCheckedChange = {
                    smallWins = smallWins.copy(drawerLetterIndex = it)
                    SmallWinsSettings.setValues(context, smallWins)
                },
                label = stringResource(R.string.slingshot_letter_index_title),
                description = stringResource(R.string.slingshot_letter_index_desc),
            )
        }
    }

    if (showGrouping) {
        CategoryRadioDialog(
            title = stringResource(id = R.string.slingshot_grouping),
            options = DrawerGrouping.entries.map { it to groupingName(it) },
            selected = grouping,
            onPick = {
                AppCategoryStore.setGrouping(context, it)
                categoriesVersion++
                showGrouping = false
            },
            onDismiss = { showGrouping = false },
        )
    }
    if (showSort) {
        CategoryRadioDialog(
            title = stringResource(id = R.string.slingshot_category_sort),
            options = CategorySort.entries.map { it to sortName(it) },
            selected = sort,
            onPick = {
                AppCategoryStore.setSort(context, it)
                categoriesVersion++
                showSort = false
            },
            onDismiss = { showSort = false },
        )
    }
}

@Composable
private fun groupingName(grouping: DrawerGrouping): String = when (grouping) {
    DrawerGrouping.FLAT -> stringResource(id = R.string.slingshot_grouping_flat)
    DrawerGrouping.SECTIONS -> stringResource(id = R.string.slingshot_grouping_sections)
    DrawerGrouping.PAGES -> stringResource(id = R.string.slingshot_grouping_pages)
}

@Composable
private fun sortName(sort: CategorySort): String = when (sort) {
    CategorySort.NAME -> stringResource(id = R.string.slingshot_category_sort_name)
    CategorySort.MOST_USED -> stringResource(id = R.string.slingshot_category_sort_most_used)
    CategorySort.RECENTLY_INSTALLED -> stringResource(id = R.string.slingshot_category_sort_recently_installed)
    CategorySort.RECENTLY_USED -> stringResource(id = R.string.slingshot_category_sort_recently_used)
    CategorySort.CUSTOM -> stringResource(id = R.string.slingshot_category_sort_custom)
}

@Composable
private fun <T> CategoryRadioDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(value) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(text = label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.slingshot_categories_cancel))
            }
        },
    )
}

@Composable
private fun DrawerLayoutPreference(drawerListAdapter: PreferenceAdapter<Boolean>) {
    SwitchPreferenceWithPreview(
        label = stringResource(id = R.string.layout),
        checked = !drawerListAdapter.state.value,
        onCheckedChange = { drawerListAdapter.onChange(!it) },
        disabledLabel = stringResource(id = R.string.feed_default),
        disabledContent = {
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .fillMaxWidth(0.8f)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(16.dp),
                    ),
            )

            Column(modifier = Modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    CircleShape,
                                ),
                        )
                    }
                }
            }
        },
        enabledLabel = stringResource(id = R.string.caddy_beta),
        enabledContent = {
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .fillMaxWidth(0.8f)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(16.dp),
                    ),
            )
            Row(modifier = Modifier, horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(2) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier) {
                        repeat(2) {
                            Row(
                                modifier = Modifier,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                repeat(2) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                CircleShape,
                                            ),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
            }
        },
    )
}
