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

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.backup.ui.restoreNovaBackupOpener
import app.lawnchair.slingshot.crash.DebugCrashUploadPreference
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.bugcapture.BugCapturePolicy
import app.lawnchair.slingshot.perf.PerfModePreference
import app.lawnchair.slingshot.perf.SlingshotPerfDebugRow
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.About
import app.lawnchair.ui.preferences.navigation.AppDrawer
import app.lawnchair.ui.preferences.navigation.Dock
import app.lawnchair.ui.preferences.navigation.HomeScreen
import app.lawnchair.ui.preferences.navigation.SlingshotBackup as SlingshotBackupRoute
import app.lawnchair.ui.preferences.navigation.SlingshotBugCaptures
import app.lawnchair.ui.preferences.navigation.SlingshotCategories as SlingshotCategoriesRoute
import app.lawnchair.ui.preferences.navigation.SlingshotDockSearch as SlingshotDockSearchRoute
import app.lawnchair.ui.preferences.navigation.SlingshotFeedback
import app.lawnchair.ui.preferences.navigation.SlingshotIconStyle
import app.lawnchair.ui.preferences.navigation.SlingshotIntegrations as SlingshotIntegrationsRoute
import app.lawnchair.ui.preferences.navigation.SlingshotMessageCentre as SlingshotMessageCentreRoute
import app.lawnchair.ui.preferences.navigation.SlingshotNews as SlingshotNewsRoute
import app.lawnchair.ui.preferences.navigation.SlingshotNovaHelp
import app.lawnchair.ui.preferences.navigation.SlingshotExtras
import app.lawnchair.ui.preferences.navigation.SlingshotOemGestures
import app.lawnchair.ui.preferences.navigation.SlingshotPageEffects
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionData
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionRules
import app.lawnchair.ui.preferences.navigation.SlingshotSimpleMode
import app.lawnchair.ui.preferences.navigation.SlingshotUpdate
import app.lawnchair.ui.preferences.navigation.SlingshotWhatsNew
import app.lawnchair.ui.preferences.navigation.SlingshotYourData
import app.lawnchair.util.restartLauncher
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Appearance and home screen area: icon style, home screen and page effects. */
@Composable
fun SlingshotAppearanceAreaPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_appearance),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_icon_style),
                subtitle = stringResource(R.string.slingshot_icon_style_desc),
                iconResource = R.drawable.ic_palette,
                destination = SlingshotIconStyle,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_home_screen),
                subtitle = stringResource(R.string.slingshot_home_screen_desc),
                iconResource = R.drawable.ic_home_screen,
                destination = HomeScreen,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_page_effects),
                subtitle = stringResource(R.string.slingshot_page_effects_desc),
                iconResource = R.drawable.ic_view_carousel,
                destination = SlingshotPageEffects,
            )
        }
    }
}

/** Dock and drawer area: dock, app drawer, categories and dock search bar. */
@Composable
fun SlingshotDockDrawerAreaPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_dock_drawer),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_dock),
                subtitle = stringResource(R.string.slingshot_dock_desc),
                iconResource = R.drawable.ic_dock,
                destination = Dock,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_app_drawer),
                subtitle = stringResource(R.string.slingshot_app_drawer_desc),
                iconResource = R.drawable.ic_apps,
                destination = AppDrawer,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_dock_search_title),
                subtitle = stringResource(R.string.slingshot_dock_search_row_desc),
                iconResource = R.drawable.ic_search,
                destination = SlingshotDockSearchRoute,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_categories_heading),
                subtitle = stringResource(R.string.slingshot_edit_categories_desc),
                iconResource = R.drawable.ic_apps,
                destination = SlingshotCategoriesRoute,
            )
        }
    }
}

/** Widgets area: widget options live with home screen settings; stacks are described there too. */
@Composable
fun SlingshotWidgetsAreaPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_widgets),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_area_widgets_options),
                subtitle = stringResource(R.string.slingshot_area_widgets_options_desc),
                iconResource = R.drawable.ic_home_screen,
                destination = HomeScreen,
            )
        }
    }
}

/** Integrations and predictions area. */
@Composable
fun SlingshotIntegrationsAreaPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val newsOn = NewsStore.isEnabled(context)
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_integrations),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_area_news),
                subtitle = stringResource(
                    R.string.slingshot_area_news_summary,
                    stringResource(if (newsOn) R.string.slingshot_state_on else R.string.slingshot_state_off),
                ) + " · " + stringResource(R.string.slingshot_area_news_desc),
                iconResource = R.drawable.ic_new_releases,
                destination = SlingshotNewsRoute,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_integrations),
                subtitle = stringResource(R.string.slingshot_integrations_desc),
                iconResource = R.drawable.ic_integrations,
                destination = SlingshotIntegrationsRoute,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_message_centre),
                subtitle = stringResource(R.string.slingshot_message_centre_desc),
                iconResource = R.drawable.ic_message,
                destination = SlingshotMessageCentreRoute,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_prediction_data_link),
                subtitle = stringResource(R.string.slingshot_prediction_data_desc),
                iconResource = R.drawable.ic_about,
                destination = SlingshotPredictionData,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_app_rules_title),
                subtitle = stringResource(R.string.slingshot_app_rules_desc),
                iconResource = R.drawable.ic_app_rules,
                destination = SlingshotPredictionRules,
            )
        }
    }
}

/** Backup and your data area: backup, Nova import, your data and reset layout. */
@Composable
fun SlingshotBackupAreaPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val novaImport = restoreNovaBackupOpener()
    val scope = rememberCoroutineScope()
    var showResetDialog by remember { mutableStateOf(false) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_backup),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_backup),
                subtitle = stringResource(R.string.slingshot_backup_desc),
                iconResource = R.drawable.backup_restore,
                destination = SlingshotBackupRoute,
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_import_nova),
                subtitle = stringResource(R.string.slingshot_import_nova_desc),
                iconResource = R.drawable.ic_upload,
                onClick = novaImport,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_your_data),
                subtitle = stringResource(R.string.slingshot_your_data_desc),
                iconResource = R.drawable.ic_about,
                destination = SlingshotYourData,
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_reset_layout),
                subtitle = stringResource(R.string.slingshot_reset_layout_desc),
                iconResource = R.drawable.ic_undo,
                onClick = { showResetDialog = true },
            )
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.slingshot_reset_layout_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.slingshot_reset_layout_removed))
                    Text(
                        text = stringResource(R.string.slingshot_reset_layout_kept),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { SlingshotResetLayout.reset(context) }.isSuccess
                            }
                            Toast.makeText(
                                context,
                                if (ok) R.string.slingshot_reset_layout_done else R.string.slingshot_reset_layout_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                            if (ok) restartLauncher(context)
                        }
                    },
                ) {
                    Text(stringResource(R.string.slingshot_reset_layout_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.slingshot_reset_layout_cancel))
                }
            },
        )
    }
}

/** Advanced area: help, Simple mode, performance and debug-only tools. */
@Composable
fun SlingshotAdvancedAreaPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_advanced),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_help_group)) {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_switching_nova),
                subtitle = stringResource(R.string.slingshot_switching_nova_desc),
                iconResource = R.drawable.ic_about,
                destination = SlingshotNovaHelp,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_oem_gestures),
                subtitle = stringResource(R.string.slingshot_oem_gestures_desc),
                iconResource = R.drawable.ic_gestures,
                destination = SlingshotOemGestures,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_simple_mode_group)) {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_simple_mode),
                subtitle = stringResource(R.string.slingshot_simple_mode_desc),
                iconResource = R.drawable.ic_simple_mode,
                destination = SlingshotSimpleMode,
            )
            PerfModePreference()
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_area_extras),
                subtitle = stringResource(R.string.slingshot_extras_desc),
                iconResource = R.drawable.ic_edit,
                destination = SlingshotExtras,
            )
        }
        if (BuildConfig.DEBUG) {
            PreferenceGroup(heading = stringResource(R.string.slingshot_debug_section)) {
                DebugCrashUploadPreference()
                if (BugCapturePolicy.available(BuildConfig.DEBUG)) {
                    NavigationActionPreference(
                        label = stringResource(R.string.slingshot_bug_title),
                        subtitle = stringResource(R.string.slingshot_bug_desc),
                        iconResource = R.drawable.ic_edit,
                        destination = SlingshotBugCaptures,
                    )
                }
                SlingshotPerfDebugRow()
            }
        }
    }
}

/** About area: About, What's new and Check for updates. */
@Composable
fun SlingshotAboutAreaPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_about),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_about_entry),
                subtitle = stringResource(R.string.slingshot_about_desc),
                iconResource = R.drawable.ic_about,
                destination = About,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_whats_new),
                subtitle = stringResource(R.string.slingshot_whats_new_desc),
                iconResource = R.drawable.ic_new_releases,
                destination = SlingshotWhatsNew,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_check_updates),
                subtitle = stringResource(R.string.slingshot_check_updates_desc),
                iconResource = R.drawable.ic_download,
                destination = SlingshotUpdate,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_feedback_title),
                subtitle = stringResource(R.string.slingshot_feedback_desc),
                iconResource = R.drawable.ic_edit,
                destination = SlingshotFeedback,
            )
        }
    }
}
