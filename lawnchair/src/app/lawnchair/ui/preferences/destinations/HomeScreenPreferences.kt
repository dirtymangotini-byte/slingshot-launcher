/*
 * Copyright 2022, Lawnchair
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

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.LawnchairApp
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.nexuslauncher.OverlayCallbackImpl
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.asState
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.slingshot.help.SimpleMode
import app.lawnchair.slingshot.home.FreePlacementPrefs
import app.lawnchair.slingshot.home.SubgridPrefs
import app.lawnchair.theme.color.ColorMode
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.FeedPreference
import app.lawnchair.ui.preferences.components.FontPreference
import app.lawnchair.ui.preferences.components.GestureHandlerPreference
import app.lawnchair.ui.preferences.components.HomeLayoutSettings
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.OverlayHandlerPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceGroupHeading
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.HomeScreenGrid
import app.lawnchair.util.collectAsStateBlocking
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.celllayout.CellPosMapper
import kotlinx.coroutines.launch

object HomeScreenRoutes {
    const val GRID = "grid"
    const val POPUP_EDITOR = "popup_editor"
}

@Composable
fun HomeScreenPreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val hasMotionSensor = remember {
        context.getSystemService(SensorManager::class.java)
            ?.let { manager ->
                manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null ||
                    manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
            } == true
    }
    val panToMoveEnabledAdapter = prefs.panToMoveEnabled.getAdapter()
    var subgridVersion by remember { mutableIntStateOf(0) }
    PreferenceLayout(
        label = stringResource(id = R.string.home_screen_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        val lockHomeScreenAdapter = prefs2.lockHomeScreen.getAdapter()
        val showDeckLayout = prefs2.showDeckLayout.getAdapter().state.value

        if (showDeckLayout) {
            HomeLayoutSettings()
        }

        PreferenceGroup(heading = stringResource(id = R.string.general_label)) {
            ListPreference(
                adapter = prefs.homeSearchBar.getAdapter(),
                entries = listOf(
                    ListPreferenceEntry("off") { stringResource(id = R.string.slingshot_search_bar_off) },
                    ListPreferenceEntry("top") { stringResource(id = R.string.slingshot_search_bar_top) },
                    ListPreferenceEntry("bottom") { stringResource(id = R.string.slingshot_search_bar_bottom) },
                ),
                label = stringResource(id = R.string.slingshot_search_bar_position),
            )
            val addIconToHomeAdapter = prefs.addIconToHome.getAdapter()
            val isDeckLayoutAdapter = prefs2.deckLayout.getAdapter()
            ExpandAndShrink(visible = !isDeckLayoutAdapter.state.value) {
                SwitchPreference(
                    checked = (!lockHomeScreenAdapter.state.value && addIconToHomeAdapter.state.value) || isDeckLayoutAdapter.state.value,
                    onCheckedChange = addIconToHomeAdapter::onChange,
                    label = stringResource(id = R.string.auto_add_shortcuts_label),
                    description = if (lockHomeScreenAdapter.state.value) stringResource(id = R.string.home_screen_locked) else null,
                    enabled = lockHomeScreenAdapter.state.value.not(),
                )
            }
            GestureHandlerPreference(
                adapter = prefs2.doubleTapGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_double_tap),
            )
            SwitchPreference(
                prefs.infiniteScrolling.getAdapter(),
                label = stringResource(id = R.string.infinite_scrolling_label),
                description = stringResource(id = R.string.infinite_scrolling_description),
            )
            if (hasMotionSensor) {
                SwitchPreference(
                    adapter = panToMoveEnabledAdapter,
                    label = stringResource(id = R.string.pan_to_move_icon_label),
                    description = stringResource(id = R.string.pan_to_move_icon_description),
                )
                ExpandAndShrink(visible = panToMoveEnabledAdapter.state.value) {
                    SliderPreference(
                        adapter = prefs.panToMoveSensitivity.getAdapter(),
                        label = stringResource(id = R.string.pan_to_move_sensitivity_label),
                        valueRange = 0f..1f,
                        step = 0.05f,
                        showAsPercentage = true,
                    )
                }
            }
        }
        PreferenceGroup(heading = stringResource(id = R.string.home_screen_actions)) {
            ClickablePreference(
                label = stringResource(id = R.string.remove_all_views_from_home_screen),
                confirmationText = stringResource(id = R.string.remove_all_views_from_home_screen_desc),
                onClick = {
                    scope.launch {
                        clearAllViewsFromHomeScreen(context, LauncherSettings.Favorites.CONTAINER_DESKTOP)
                    }
                },
            )
        }
        val feedAvailable = OverlayCallbackImpl.minusOneAvailable(LocalContext.current)
        val enableFeedAdapter = prefs2.enableFeed.getAdapter()
        PreferenceGroup(heading = stringResource(id = R.string.minus_one)) {
            SwitchPreference(
                adapter = enableFeedAdapter,
                label = stringResource(id = R.string.minus_one_enable),
                description = if (feedAvailable) null else stringResource(id = R.string.minus_one_unavailable),
                enabled = feedAvailable,
            )
            ExpandAndShrink(visible = feedAvailable && enableFeedAdapter.state.value) {
                FeedPreference()
            }
        }
        PreferenceGroup(heading = stringResource(R.string.style)) {
            HomeScreenTextColorPreference()
            OverlayHandlerPreference(
                adapter = prefs2.closingAppOverlay.getAdapter(),
                label = stringResource(id = R.string.app_closing_animation),
            )
        }
        ExpandAndShrink(visible = prefs2.enableFontSelection.asState().value) {
            PreferenceGroup(heading = stringResource(id = R.string.font_label)) {
                FontPreference(
                    fontPref = prefs.fontWorkspace,
                    label = stringResource(R.string.fontWorkspace),
                )
                FontPreference(
                    fontPref = prefs.fontHeading,
                    label = stringResource(R.string.fontHeading),
                )
                FontPreference(
                    fontPref = prefs.fontHeadingMedium,
                    label = stringResource(R.string.fontHeadingMedium),
                )
                FontPreference(
                    fontPref = prefs.fontBody,
                    label = stringResource(R.string.fontBody),
                )
                FontPreference(
                    fontPref = prefs.fontBodyMedium,
                    label = stringResource(R.string.fontBodyMedium),
                )
            }
        }
        PreferenceGroup(heading = stringResource(id = R.string.wallpaper)) {
            SwitchPreference(
                prefs.wallpaperScrolling.getAdapter(),
                label = stringResource(id = R.string.wallpaper_scrolling_label),
            )
            ExpandAndShrink(visible = Utilities.ATLEAST_R) {
                SwitchPreference(
                    prefs2.wallpaperDepthEffect.getAdapter(),
                    label = stringResource(id = R.string.wallpaper_depth_effect_label),
                    description = stringResource(id = R.string.wallpaper_depth_effect_description),
                )
            }
            SwitchPreference(
                adapter = prefs2.showTopShadow.getAdapter(),
                label = stringResource(id = R.string.show_sys_ui_scrim),
            )
        }
        PreferenceGroupHeading(heading = stringResource(R.string.slingshot_at_a_glance))
        SmartspaceSettingsContent()
        val columns by prefs.workspaceColumns.getAdapter()
        val rows by prefs.workspaceRows.getAdapter()
        PreferenceGroup(heading = stringResource(id = R.string.layout)) {
            SwitchPreference(
                adapter = prefs.allowRotation.getAdapter(),
                label = stringResource(id = R.string.home_screen_rotation_label),
                description = stringResource(id = R.string.home_screen_rotation_description),
            )
            NavigationActionPreference(
                label = stringResource(id = R.string.home_screen_grid),
                destination = HomeScreenGrid,
                subtitle = stringResource(id = R.string.x_by_y, columns, rows),
            )
            SliderPreference(
                label = stringResource(id = R.string.horizontal_padding_label),
                adapter = prefs2.workspacePaddingHorizontalFactor.getAdapter(),
                step = 0.05f,
                valueRange = 0F..2F,
                showAsPercentage = true,
            )
            SliderPreference(
                label = stringResource(id = R.string.vertical_padding_label),
                adapter = prefs2.workspacePaddingVerticalFactor.getAdapter(),
                step = 0.05f,
                valueRange = 0F..2F,
                showAsPercentage = true,
            )
            SwitchPreference(
                adapter = lockHomeScreenAdapter,
                label = stringResource(id = R.string.home_screen_lock),
                description = stringResource(id = R.string.home_screen_lock_description),
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.popup_menu)) {
            LauncherPopupPreferenceItem()
        }
        val showStatusBarAdapter = prefs2.showStatusBar.getAdapter()
        PreferenceGroup(heading = stringResource(id = R.string.status_bar_label)) {
            SwitchPreference(
                adapter = showStatusBarAdapter,
                label = stringResource(id = R.string.show_status_bar),
            )
            ExpandAndShrink(visible = showStatusBarAdapter.state.value) {
                SwitchPreference(
                    adapter = prefs2.darkStatusBar.getAdapter(),
                    label = stringResource(id = R.string.dark_status_bar_label),
                )
            }
            ExpandAndShrink(visible = showStatusBarAdapter.state.value && LawnchairApp.isRecentsEnabled) {
                SwitchPreference(
                    adapter = prefs2.statusBarClock.getAdapter(),
                    label = stringResource(id = R.string.status_bar_clock_label),
                    description = stringResource(id = R.string.status_bar_clock_description),
                )
            }
        }
        val overrideRepo = IconOverrideRepository.INSTANCE.get(LocalContext.current)
        val customIconsCount by remember { overrideRepo.observeCount() }.collectAsStateBlocking()
        if (customIconsCount > 0) {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(id = R.string.reset_custom_icons),
                    confirmationText = stringResource(id = R.string.reset_custom_icons_confirmation),
                    onClick = { scope.launch { overrideRepo.deleteAll() } },
                )
            }
        }
        PreferenceGroup(heading = stringResource(id = R.string.widget_button_text)) {
            // Slingshot: half-cell placement for home screen icons and widgets.
            val subgridEnabled = remember(subgridVersion) { SubgridPrefs.isEnabled(context) }
            SwitchPreference(
                checked = subgridEnabled,
                onCheckedChange = { checked ->
                    SubgridPrefs.setEnabled(context, checked)
                    subgridVersion++
                },
                label = stringResource(id = R.string.slingshot_subgrid),
                description = stringResource(id = R.string.slingshot_subgrid_desc),
            )
            // Simple mode hides the advanced free placement rows.
            if (!SimpleMode.isEnabled(context)) {
                // Slingshot: optional free placement mode, off by default.
                val freePlacementEnabled = remember(subgridVersion) {
                    FreePlacementPrefs.isEnabled(context)
                }
                SwitchPreference(
                    checked = freePlacementEnabled,
                    onCheckedChange = { checked ->
                        FreePlacementPrefs.setEnabled(context, checked)
                        subgridVersion++
                    },
                    label = stringResource(id = R.string.slingshot_free_placement),
                    description = stringResource(id = R.string.slingshot_free_placement_desc),
                )
                val freeGuides = remember(subgridVersion) {
                    FreePlacementPrefs.guidesEnabled(context)
                }
                SwitchPreference(
                    checked = freePlacementEnabled && freeGuides,
                    onCheckedChange = { checked ->
                        FreePlacementPrefs.setGuidesEnabled(context, checked)
                        subgridVersion++
                    },
                    label = stringResource(id = R.string.slingshot_free_guides),
                    description = stringResource(id = R.string.slingshot_free_guides_desc),
                    enabled = freePlacementEnabled,
                )
            }
            SwitchPreference(
                adapter = prefs2.roundedWidgets.getAdapter(),
                label = stringResource(id = R.string.force_rounded_widgets),
            )
            SwitchPreference(
                adapter = prefs2.allowWidgetOverlap.getAdapter(),
                label = stringResource(id = R.string.allow_widget_overlap),
            )
            SwitchPreference(
                adapter = prefs2.widgetUnlimitedSize.getAdapter(),
                label = stringResource(id = R.string.widget_unlimited_size_label),
                description = stringResource(id = R.string.widget_unlimited_size_description),
            )
            SwitchPreference(
                adapter = prefs2.forceWidgetResize.getAdapter(),
                label = stringResource(id = R.string.force_widget_resize_label),
                description = stringResource(id = R.string.force_widget_resize_description),
            )
            SwitchPreference(
                adapter = prefs2.widgetStackHaptics.getAdapter(),
                label = stringResource(id = R.string.slingshot_stack_haptics),
                description = stringResource(id = R.string.slingshot_stack_haptics_desc),
            )
            SliderPreference(
                label = stringResource(id = R.string.widget_padding_label),
                adapter = prefs2.widgetPaddingFactor.getAdapter(),
                step = 0.05f,
                valueRange = 0F..2F,
                showAsPercentage = true,
            )
        }
    }
}

private fun clearAllViewsFromHomeScreen(context: Context, type: Int) {
    val launcherModel = LauncherAppState.getInstance(context).model
    val modelWriter = launcherModel.getWriter(
        verifyChanges = false,
        cellPosMapper = CellPosMapper.DEFAULT,
        owner = null,
    )
    val isViewsRemoved = modelWriter.clearAllHomeScreenViewsByType(type)
    if (isViewsRemoved) {
        launcherModel.forceReload()
        Toast.makeText(
            context,
            R.string.home_screen_all_views_removed_msg,
            Toast.LENGTH_SHORT,
        ).show()
    }
}

@Composable
fun HomeScreenTextColorPreference(
    modifier: Modifier = Modifier,
) {
    ListPreference(
        adapter = preferenceManager2().workspaceTextColor.getAdapter(),
        entries = ColorMode.entries(),
        label = stringResource(id = R.string.home_screen_text_color),
        modifier = modifier,
    )
}
