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

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.backup.ui.restoreNovaBackupOpener
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.slingshot.backup.SlingshotBackup
import app.lawnchair.slingshot.backup.SlingshotBackupRestoreDialog
import app.lawnchair.slingshot.effects.SlingshotEffectPrefs
import app.lawnchair.slingshot.effects.SlingshotEffects
import app.lawnchair.slingshot.help.SimpleMode
import app.lawnchair.slingshot.news.NewsOpenGesture
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.perf.PerfModePreference
import app.lawnchair.slingshot.perf.SlingshotPerfDebugRow
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.slingshot.update.SlingshotUpdater
import app.lawnchair.slingshot.update.UpdateAutoCheck
import app.lawnchair.slingshot.update.UpdateBannerPolicy
import app.lawnchair.slingshot.update.UpdateCheckInterval
import app.lawnchair.slingshot.whatsnew.ReleaseNotes
import app.lawnchair.slingshot.whatsnew.WhatsNewParser
import app.lawnchair.theme.color.ColorOption
import app.lawnchair.theme.color.ColorStyle
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.LocalPreferenceInteractor
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.NotificationDotsPreference
import app.lawnchair.ui.preferences.components.ThemePreference
import app.lawnchair.ui.preferences.components.colorpreference.ColorContrastWarning
import app.lawnchair.ui.preferences.components.colorpreference.ColorPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.controls.WarningPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.notificationDotsEnabled
import app.lawnchair.ui.preferences.components.notificationServiceEnabled
import app.lawnchair.ui.preferences.destinations.iconShapeEntries
import app.lawnchair.ui.preferences.navigation.About
import app.lawnchair.ui.preferences.navigation.AppDrawer
import app.lawnchair.ui.preferences.navigation.Dock
import app.lawnchair.ui.preferences.navigation.Folders
import app.lawnchair.ui.preferences.navigation.GeneralAdvancedIcons
import app.lawnchair.ui.preferences.navigation.GeneralIconPack
import app.lawnchair.ui.preferences.navigation.GeneralIconShape
import app.lawnchair.ui.preferences.navigation.GeneralThemedIcons
import app.lawnchair.ui.preferences.navigation.Gestures
import app.lawnchair.ui.preferences.navigation.HomeScreen
import app.lawnchair.ui.preferences.navigation.PreferenceRootRoute
import app.lawnchair.ui.preferences.navigation.SlingshotAboutArea
import app.lawnchair.ui.preferences.navigation.SlingshotAdvancedArea
import app.lawnchair.ui.preferences.navigation.SlingshotAppearanceArea
import app.lawnchair.ui.preferences.navigation.SlingshotBackup as SlingshotBackupRoute
import app.lawnchair.ui.preferences.navigation.SlingshotBackupArea
import app.lawnchair.ui.preferences.navigation.SlingshotCategories as SlingshotCategoriesRoute
import app.lawnchair.ui.preferences.navigation.SlingshotDockSearch as SlingshotDockSearchRoute
import app.lawnchair.ui.preferences.navigation.SlingshotFeedback
import app.lawnchair.ui.preferences.navigation.SlingshotIconStyle
import app.lawnchair.ui.preferences.navigation.SlingshotDockDrawerArea
import app.lawnchair.ui.preferences.navigation.SlingshotIntegrations as SlingshotIntegrationsRoute
import app.lawnchair.ui.preferences.navigation.SlingshotIntegrationsArea
import app.lawnchair.ui.preferences.navigation.SlingshotNews as SlingshotNewsRoute
import app.lawnchair.ui.preferences.navigation.SlingshotNovaHelp
import app.lawnchair.ui.preferences.navigation.SlingshotOemGestures
import app.lawnchair.ui.preferences.navigation.SlingshotPageEffects
import app.lawnchair.ui.preferences.navigation.SlingshotSettings as SlingshotSettingsRoute
import app.lawnchair.ui.preferences.navigation.SlingshotExtras
import app.lawnchair.ui.preferences.navigation.SlingshotSimpleMode
import app.lawnchair.ui.preferences.navigation.SlingshotUpdate
import app.lawnchair.ui.preferences.navigation.SlingshotWhatsNew
import app.lawnchair.ui.preferences.navigation.SlingshotWidgetsArea
import app.lawnchair.ui.preferences.navigation.SlingshotYourData
import app.lawnchair.util.restartLauncher
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import com.android.launcher3.Utilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Slingshot settings menu in its stable 2.0.16 order: Icon style, Home screen and Page effects
 * first, then Dock, App drawer, Folders, Gestures and inputs, News, Integrations, Backup and
 * your data, Help, Simple mode / Performance, and About last. Each row opens its screen.
 */
@Composable
fun SlingshotSettingsPreference(modifier: Modifier = Modifier) {
    val navController = LocalNavController.current
    PreferenceLayout(
        label = stringResource(R.string.slingshot_settings_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        SlingshotSettingsList(onNavigate = { navController.navigate(it) })
    }
}

/** The one Slingshot settings list. Used by the settings root screen and the Slingshot deep link. */
@Composable
fun ColumnScope.SlingshotSettingsList(onNavigate: (PreferenceRootRoute) -> Unit) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val novaImport = restoreNovaBackupOpener()
    val homeEffect = SlingshotEffectPrefs.homeEffect(context)
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var simpleMode by remember { mutableStateOf(SimpleMode.isEnabled(context)) }
    DisposableEffect(context) {
        val prefs = context.applicationContext.getSharedPreferences(SimpleMode.PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SimpleMode.KEY_SIMPLE_MODE) simpleMode = SimpleMode.isEnabled(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // Search box at the top of the list. An empty query shows the normal list below.
    val searchHint = stringResource(R.string.slingshot_settings_search_hint)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 4.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = searchHint },
            singleLine = true,
            placeholder = { Text(text = searchHint) },
        )
    }

    if (query.isNotBlank()) {
        SlingshotSettingsSearchResults(
            query = query,
            simpleMode = simpleMode,
            onOpen = { destination ->
                when (destination) {
                    SettingDestination.HOME_SCREEN -> navController.navigate(HomeScreen)
                    SettingDestination.APP_DRAWER -> navController.navigate(AppDrawer)
                    SettingDestination.FOLDERS -> navController.navigate(Folders)
                    SettingDestination.DOCK -> navController.navigate(Dock)
                    SettingDestination.DOCK_SEARCH -> navController.navigate(SlingshotDockSearchRoute)
                    SettingDestination.ICON_STYLE -> navController.navigate(SlingshotIconStyle)
                    SettingDestination.GESTURES -> navController.navigate(Gestures)
                    SettingDestination.PAGE_EFFECTS -> navController.navigate(SlingshotPageEffects)
                    SettingDestination.NEWS -> navController.navigate(SlingshotNewsRoute)
                    SettingDestination.INTEGRATIONS -> navController.navigate(SlingshotIntegrationsRoute)
                    SettingDestination.CATEGORIES -> navController.navigate(SlingshotCategoriesRoute)
                    SettingDestination.BACKUP -> navController.navigate(SlingshotBackupRoute)
                    SettingDestination.NOVA_IMPORT -> novaImport()
                    SettingDestination.SIMPLE_MODE -> navController.navigate(SlingshotSimpleMode)
                    SettingDestination.NOVA_HELP -> navController.navigate(SlingshotNovaHelp)
                    SettingDestination.YOUR_DATA -> navController.navigate(SlingshotYourData)
                    SettingDestination.OEM_GESTURES -> navController.navigate(SlingshotOemGestures)
                    SettingDestination.PERF_MODE -> navController.navigate(SlingshotSettingsRoute)
                    SettingDestination.WHATS_NEW -> navController.navigate(SlingshotWhatsNew)
                    SettingDestination.UPDATE -> navController.navigate(SlingshotUpdate)
                    SettingDestination.FEEDBACK -> navController.navigate(SlingshotFeedback)
                    SettingDestination.ABOUT -> navController.navigate(About)
                    SettingDestination.EXTRAS -> navController.navigate(SlingshotExtras)
                }
            },
        )
        return
    }

    // 2.0.28: update banner at the top of the main settings page, under the search box and
    // above Appearance and home screen. It is not shown when this build is current.
    SlingshotUpdateBanner(onOpenUpdate = { navController.navigate(SlingshotUpdate) })

    // 2.0.18: one short row per settings area. Each row opens a small sub-screen, while the
    // area order keeps the old top-level order. Search still finds every setting.
    val openGesture = NewsStore.openGesture(context)
    val stateOn = stringResource(R.string.slingshot_state_on)
    val stateOff = stringResource(R.string.slingshot_state_off)
    PreferenceGroup {
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_appearance),
            subtitle = stringResource(
                R.string.slingshot_area_appearance_summary,
                SlingshotEffects.homeEffectName(homeEffect),
            ) + " · " + stringResource(R.string.slingshot_area_appearance_desc),
            iconResource = R.drawable.ic_palette,
            destination = SlingshotAppearanceArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_dock_drawer),
            subtitle = stringResource(R.string.slingshot_area_dock_drawer_desc),
            iconResource = R.drawable.ic_dock,
            destination = SlingshotDockDrawerArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_folders),
            subtitle = stringResource(R.string.slingshot_area_folders_desc),
            iconResource = R.drawable.ic_folder,
            destination = Folders,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_widgets),
            subtitle = stringResource(R.string.slingshot_area_widgets_desc),
            iconResource = R.drawable.ic_home_screen,
            destination = SlingshotWidgetsArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_gestures),
            subtitle = stringResource(R.string.slingshot_area_gestures_summary, stringResource(newsGestureLabel(openGesture))) +
                " · " + stringResource(R.string.slingshot_area_gestures_desc),
            iconResource = R.drawable.ic_gestures,
            destination = Gestures,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_integrations),
            subtitle = stringResource(R.string.slingshot_area_integrations_desc),
            iconResource = R.drawable.ic_integrations,
            destination = SlingshotIntegrationsArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_backup),
            subtitle = stringResource(R.string.slingshot_area_backup_desc),
            iconResource = R.drawable.backup_restore,
            destination = SlingshotBackupArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_advanced),
            subtitle = stringResource(R.string.slingshot_area_advanced_summary, if (simpleMode) stateOn else stateOff) +
                " · " + stringResource(R.string.slingshot_area_advanced_desc),
            iconResource = R.drawable.ic_tune,
            destination = SlingshotAdvancedArea,
        )
        NavigationActionPreference(
            label = stringResource(R.string.slingshot_area_about),
            subtitle = stringResource(
                R.string.slingshot_area_about_summary,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            ) + " · " + stringResource(R.string.slingshot_area_about_desc),
            iconResource = R.drawable.ic_about,
            destination = SlingshotAboutArea,
        )
    }
}

/** Search results grouped by the settings screen they open. Each result names its group. */
@Composable
private fun ColumnScope.SlingshotSettingsSearchResults(
    query: String,
    simpleMode: Boolean,
    onOpen: (SettingDestination) -> Unit,
) {
    val context = LocalContext.current
    val all = remember(simpleMode) {
        buildSearchableSettings(SimpleMode.filterSearchEntries(SlingshotSearchRegistry.entries, simpleMode)) { id ->
            context.getString(id)
        }
    }
    val results = remember(query, all) { filterSettings(all, query) }
    if (results.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.slingshot_settings_search_empty, query.trim()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    for ((group, items) in results.groupBy { it.group }) {
        PreferenceGroup(heading = group) {
            items.forEach { setting ->
                ClickablePreference(
                    label = setting.title,
                    subtitle = setting.description.takeIf { it.isNotBlank() },
                    onClick = { onOpen(setting.destination) },
                )
            }
        }
    }
}

/** Nova-style Icon style screen: icon theme, shape, adaptive options and icon/label size. */
@Composable
fun SlingshotIconStylePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    val iconPacks by LocalPreferenceInteractor.current.iconPacks.collectAsStateWithLifecycle()
    val currentIconPackName = iconPacks
        .find { it.packageName == prefs.iconPackPackage.get() }
        ?.name
    val iconShapeAdapter = prefs2.iconShape.getAdapter()
    val iconShapeSubtitle = iconShapeEntries(context)
        .firstOrNull { it.value == iconShapeAdapter.state.value }
        ?.label?.invoke()
        ?: stringResource(id = R.string.custom)
    val homeLabels = prefs2.showIconLabelsOnHomeScreen.getAdapter()
    val drawerLabels = prefs2.showIconLabelsInDrawer.getAdapter()
    val accentColorAdapter = prefs2.accentColor.getAdapter()
    val showColorStyle = !(Utilities.ATLEAST_S && accentColorAdapter.state.value == ColorOption.SystemAccent) || !Utilities.ATLEAST_S
    val notificationEnabled by remember { notificationDotsEnabled(context) }.collectAsStateWithLifecycle(initialValue = false)
    val serviceEnabled = notificationServiceEnabled()
    val showNotificationCountAdapter = prefs2.showNotificationCount.getAdapter()
    val showNotificationCount = showNotificationCountAdapter.state.value
    val dotColor = prefs2.notificationDotColor.getAdapter().state.value
    val dotTextColor = prefs2.notificationDotTextColor.getAdapter().state.value
    var smallWins by remember { mutableStateOf(SmallWinsSettings.values(context)) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_icon_style),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_theme_group)) {
            ThemePreference()
            SwitchPreference(
                checked = smallWins.pureBlackDark,
                onCheckedChange = {
                    smallWins = smallWins.copy(pureBlackDark = it)
                    SmallWinsSettings.setValues(context, smallWins)
                },
                label = stringResource(R.string.slingshot_pure_black_title),
                description = stringResource(R.string.slingshot_pure_black_desc),
            )
            DarkThemeSchedulePreference()
            ColorPreference(preference = prefs2.accentColor)
            ExpandAndShrink(visible = showColorStyle) {
                ColorStylePreference(accentColorAdapter = prefs2.colorStyle.getAdapter())
            }
        }
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_icon_theme),
                subtitle = currentIconPackName ?: stringResource(R.string.slingshot_icon_theme_desc),
                iconResource = R.drawable.ic_palette,
                destination = GeneralIconPack,
            )
            NavigationActionPreference(
                label = stringResource(R.string.icon_shape_label),
                subtitle = iconShapeSubtitle,
                iconResource = R.drawable.ic_launcher_home_monochrome,
                destination = GeneralIconShape(),
            )
            NavigationActionPreference(
                label = stringResource(R.string.themed_icon_title),
                subtitle = stringResource(R.string.slingshot_themed_icons_desc),
                iconResource = R.drawable.themed_icon_static_clock,
                destination = GeneralThemedIcons,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_adaptive_icons),
                subtitle = stringResource(R.string.slingshot_adaptive_icons_desc),
                iconResource = R.drawable.ic_apps,
                destination = GeneralAdvancedIcons,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_home_screen_group)) {
            SliderPreference(
                label = stringResource(R.string.slingshot_icon_size),
                adapter = prefs2.homeIconSizeFactor.getAdapter(),
                step = 0.1f,
                valueRange = 0.5F..1.5F,
                showAsPercentage = true,
            )
            SwitchPreference(
                adapter = homeLabels,
                label = stringResource(R.string.slingshot_label),
            )
            SliderPreference(
                label = stringResource(R.string.slingshot_label_size),
                adapter = prefs2.homeIconLabelSizeFactor.getAdapter(),
                step = 0.1f,
                valueRange = 0.5F..1.5F,
                showAsPercentage = true,
                enabled = homeLabels.state.value,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_app_drawer_group)) {
            SliderPreference(
                label = stringResource(R.string.slingshot_icon_size),
                adapter = prefs2.drawerIconSizeFactor.getAdapter(),
                step = 0.1f,
                valueRange = 0.5F..1.5F,
                showAsPercentage = true,
            )
            SwitchPreference(
                adapter = drawerLabels,
                label = stringResource(R.string.slingshot_label),
            )
            SliderPreference(
                label = stringResource(R.string.slingshot_label_size),
                adapter = prefs2.drawerIconLabelSizeFactor.getAdapter(),
                step = 0.1f,
                valueRange = 0.5F..1.5F,
                showAsPercentage = true,
                enabled = drawerLabels.state.value,
            )
            ExpandAndShrink(visible = drawerLabels.state.value) {
                SwitchPreference(
                    adapter = prefs2.twoLineAllApps.getAdapter(),
                    label = stringResource(R.string.twoline_label),
                )
            }
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_notification_badges)) {
            NotificationDotsPreference(enabled = notificationEnabled, serviceEnabled = serviceEnabled)
            val canDisplayNotificationDot = notificationEnabled && serviceEnabled
            ExpandAndShrink(visible = canDisplayNotificationDot) {
                ColorPreference(preference = prefs2.notificationDotColor)
            }
            ExpandAndShrink(visible = canDisplayNotificationDot) {
                SwitchPreference(
                    adapter = showNotificationCountAdapter,
                    label = stringResource(id = R.string.show_notification_count),
                )
            }
            ExpandAndShrink(visible = canDisplayNotificationDot && showNotificationCount) {
                ColorPreference(preference = prefs2.notificationDotTextColor)
            }
            ExpandAndShrink(visible = canDisplayNotificationDot && showNotificationCount) {
                NotificationDotColorContrastWarnings(
                    dotColor = dotColor,
                    dotTextColor = dotTextColor,
                )
            }
        }
    }
}

@Composable
private fun ColorStylePreference(
    accentColorAdapter: PreferenceAdapter<ColorStyle>,
    modifier: Modifier = Modifier,
) {
    val entries = remember {
        ColorStyle.values().map { mode ->
            ListPreferenceEntry(
                value = mode,
                label = { stringResource(id = mode.nameResourceId) },
            )
        }
    }

    ListPreference(
        adapter = accentColorAdapter,
        entries = entries,
        label = stringResource(id = R.string.color_style_label),
        modifier = modifier,
    )
}

@Composable
private fun NotificationDotColorContrastWarnings(
    dotColor: ColorOption,
    dotTextColor: ColorOption,
    modifier: Modifier = Modifier,
) {
    val dotColorIsDynamic = when (dotColor) {
        is ColorOption.SystemAccent,
        is ColorOption.WallpaperPrimary,
        is ColorOption.Default,
        -> true

        else -> false
    }

    if (dotColorIsDynamic && dotTextColor !is ColorOption.Default) {
        WarningPreference(
            text = stringResource(id = R.string.notification_dots_color_contrast_warning_sometimes),
            modifier = modifier,
        )
    } else {
        ColorContrastWarning(
            foregroundColor = dotTextColor,
            backgroundColor = dotColor,
            text = stringResource(id = R.string.notification_dots_color_contrast_warning_always),
            modifier = modifier,
        )
    }
}

/** Nova-style Page effects screen with a picker for the home transition and drawer scroll effect. */
@Composable
fun SlingshotPageEffectsPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var homeEffect by remember { mutableStateOf(SlingshotEffectPrefs.homeEffect(context)) }
    var drawerEffect by remember { mutableStateOf(SlingshotEffectPrefs.drawerEffect(context)) }
    var pickHome by remember { mutableStateOf(false) }
    var pickDrawer by remember { mutableStateOf(false) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_page_effects),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.slingshot_home_effect),
                subtitle = stringResource(
                    R.string.slingshot_effect_current,
                    SlingshotEffects.homeEffectName(homeEffect),
                ),
                onClick = { pickHome = true },
            )
            if (!SimpleMode.isEnabled(context)) {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_drawer_effect),
                    subtitle = stringResource(
                        R.string.slingshot_effect_current,
                        SlingshotEffects.drawerEffectName(drawerEffect),
                    ),
                    onClick = { pickDrawer = true },
                )
            }
        }
    }

    if (pickHome) {
        EffectPickerDialog(
            title = stringResource(R.string.slingshot_effect_pick_home),
            effects = SlingshotEffects.HOME_EFFECTS,
            current = homeEffect,
            nameFor = { SlingshotEffects.homeEffectName(it) },
            onPick = {
                SlingshotEffectPrefs.setHomeEffect(context, it)
                homeEffect = it
                pickHome = false
            },
            onDismiss = { pickHome = false },
        )
    }
    if (pickDrawer) {
        EffectPickerDialog(
            title = stringResource(R.string.slingshot_effect_pick_drawer),
            effects = SlingshotEffects.DRAWER_EFFECTS,
            current = drawerEffect,
            nameFor = { SlingshotEffects.drawerEffectName(it) },
            onPick = {
                SlingshotEffectPrefs.setDrawerEffect(context, it)
                drawerEffect = it
                pickDrawer = false
            },
            onDismiss = { pickDrawer = false },
        )
    }
}

@Composable
private fun EffectPickerDialog(
    title: String,
    effects: List<String>,
    current: String,
    nameFor: (String) -> String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                effects.forEach { effect ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(effect) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = effect == current, onClick = null)
                        Text(text = nameFor(effect), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.slingshot_effect_cancel))
            }
        },
    )
}

/** Nova-style Backup screen: back up and restore the Slingshot backup file. */
@Composable
fun SlingshotBackupPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val restoreOwnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri == null) return@rememberLauncherForActivityResult
        // Show the backup contents and what will be replaced before restoring.
        pendingRestoreUri = uri
    }
    val createOwnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            val contents = LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS or LawnchairBackup.INCLUDE_WALLPAPER
            val outcome = SlingshotBackup.create(context, uri, contents, bitmap)
            Toast.makeText(
                context,
                if (outcome.isSuccess) R.string.slingshot_backup_success else R.string.backup_restore_error,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_backup),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.slingshot_backup_create),
                subtitle = stringResource(R.string.slingshot_backup_create_desc),
                onClick = {
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = SlingshotBackup.MIME_TYPE
                        putExtra(Intent.EXTRA_TITLE, SlingshotBackup.generateFileName())
                    }
                    createOwnLauncher.launch(intent)
                },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_backup_restore),
                subtitle = stringResource(R.string.slingshot_backup_restore_desc),
                onClick = {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    restoreOwnLauncher.launch(intent)
                },
            )
        }
        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.slingshot_backup_notes_heading),
                subtitle = stringResource(R.string.slingshot_backup_notes_prediction),
                onClick = {},
            )
        }
    }

    SlingshotBackupRestoreDialog(
        uri = pendingRestoreUri,
        onDismiss = { pendingRestoreUri = null },
        onRestored = { ok ->
            pendingRestoreUri = null
            Toast.makeText(
                context,
                if (ok) R.string.backup_restore_success else R.string.slingshot_backup_invalid,
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) restartLauncher(context)
        },
    )
}

@Composable
fun SlingshotWhatsNewPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var releases by remember { mutableStateOf<List<ReleaseNotes>?>(null) }
    LaunchedEffect(Unit) {
        releases = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
            }.map { WhatsNewParser.parse(it) }.getOrDefault(emptyList())
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_whats_new),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        val list = releases
        if (list == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (list.isEmpty()) {
            Text(
                text = stringResource(R.string.slingshot_whats_new),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            PreferenceGroup {
                list.forEach { release ->
                    Text(
                        text = "v${release.version}" + if (release.date.isNotEmpty()) " — ${release.date}" else "",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    release.entries.forEach { entry ->
                        Text(
                            text = "• $entry",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}


/**
 * Slingshot 2.0.28: update banner for the main settings page. It shows the same update check
 * and download/install flow as the update page, uses the saved check result when it is fresh,
 * and opens the update page when the card is tapped.
 */
@Composable
private fun SlingshotUpdateBanner(onOpenUpdate: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(SlingshotUpdater.cached(context)) }
    var downloaded by remember { mutableStateOf<java.io.File?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var downloading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Reuses the saved result while it is fresh, so opening settings does not wake the
        // network every time. It refreshes only when the saved result is old, missing, or
        // was saved for another build.
        SlingshotUpdater.checkCached(context, force = false).onSuccess { status = it }
    }

    val current = status ?: return
    val release = UpdateBannerPolicy.releaseFor(current) ?: return
    val install: (java.io.File) -> Unit = { file ->
        if (SlingshotUpdater.canInstallPackages(context)) {
            SlingshotUpdater.install(context, file)
        } else {
            Toast.makeText(
                context,
                R.string.slingshot_update_install_permission,
                Toast.LENGTH_LONG,
            ).show()
            SlingshotUpdater.openInstallPermissionSettings(context)
        }
    }

    Surface(
        onClick = onOpenUpdate,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_new_releases),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.slingshot_update_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.slingshot_update_banner_desc,
                        release.version,
                        release.versionCode,
                        current.currentVersionCode,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val file = downloaded
                    if (file != null) {
                        install(file)
                    } else if (!downloading) {
                        scope.launch {
                            downloading = true
                            progress = 0
                            val result = SlingshotUpdater.download(context, release) { progress = it }
                            downloading = false
                            result.onSuccess { saved ->
                                progress = null
                                downloaded = saved
                                install(saved)
                            }.onFailure { err ->
                                progress = null
                                Toast.makeText(
                                    context,
                                    err.message ?: context.getString(R.string.slingshot_update_failed),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    }
                },
                enabled = !downloading,
            ) {
                Text(
                    text = when {
                        downloading -> stringResource(R.string.slingshot_update_downloading, progress ?: 0)
                        downloaded != null -> stringResource(R.string.slingshot_update_install)
                        else -> stringResource(R.string.slingshot_update_download)
                    },
                )
            }
        }
    }
}

@Composable
fun SlingshotUpdatePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<SlingshotUpdater.UpdateStatus?>(null) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var downloaded by remember { mutableStateOf<java.io.File?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // The update page always asks GitHub when it opens and saves the result, so the
        // settings banner can reuse it without another network check.
        val result = SlingshotUpdater.checkCached(context, force = true)
        checking = false
        failed = result.isFailure
        result.onSuccess { status = it }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_check_updates),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            when {
                checking -> Text(
                    text = stringResource(R.string.slingshot_update_checking),
                    modifier = Modifier.padding(16.dp),
                )
                failed -> Text(
                    text = downloadError ?: stringResource(R.string.slingshot_update_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
                status?.release == null -> Text(
                    text = stringResource(R.string.slingshot_update_not_available),
                    modifier = Modifier.padding(16.dp),
                )
                else -> {
                    val current = status!!
                    val release = current.release!!
                    Text(
                        text = if (current.isNewer) {
                            stringResource(
                                R.string.slingshot_update_available,
                                release.version,
                                release.versionCode,
                                current.currentVersionCode,
                            )
                        } else {
                            stringResource(R.string.slingshot_update_up_to_date, current.currentVersionCode)
                        },
                        modifier = Modifier.padding(16.dp),
                    )
                    val p = progress
                    val file = downloaded
                    when {
                        p != null -> Text(
                            text = stringResource(R.string.slingshot_update_downloading, p),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        file != null -> {
                            Text(
                                text = stringResource(R.string.slingshot_update_downloaded),
                                modifier = Modifier.padding(16.dp),
                            )
                            Button(
                                onClick = {
                                    if (SlingshotUpdater.canInstallPackages(context)) {
                                        SlingshotUpdater.install(context, file)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            R.string.slingshot_update_install_permission,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        SlingshotUpdater.openInstallPermissionSettings(context)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Text(stringResource(R.string.slingshot_update_install))
                            }
                        }
                        current.isNewer -> Button(
                            onClick = {
                                scope.launch {
                                    progress = 0
                                    downloadError = null
                                    val result = SlingshotUpdater.download(context, release) { progress = it }
                                    progress = null
                                    result.onSuccess { downloaded = it }.onFailure {
                                        failed = true
                                        // Show the exact reason, for example a digest mismatch or
                                        // a download link outside this app's GitHub releases.
                                        downloadError = it.message ?: context.getString(R.string.slingshot_update_failed)
                                        Toast.makeText(
                                            context,
                                            downloadError,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Text(stringResource(R.string.slingshot_update_download))
                        }
                    }
                }
            }
        }
        // 2.0.29: automatic update checks (off by default). The periodic alarm only saves the
        // result and posts a notification; it never downloads or installs an update.
        val autoInterval = remember { mutableStateOf(UpdateAutoCheck.interval(context)) }
        PreferenceGroup(heading = stringResource(R.string.slingshot_update_auto_group)) {
            ListPreference(
                entries = listOf(
                    ListPreferenceEntry(
                        value = UpdateCheckInterval.OFF,
                        label = { stringResource(R.string.slingshot_update_auto_off) },
                    ),
                    ListPreferenceEntry(
                        value = UpdateCheckInterval.DAILY,
                        label = { stringResource(R.string.slingshot_update_auto_daily) },
                    ),
                    ListPreferenceEntry(
                        value = UpdateCheckInterval.WEEKLY,
                        label = { stringResource(R.string.slingshot_update_auto_weekly) },
                    ),
                    ListPreferenceEntry(
                        value = UpdateCheckInterval.MONTHLY,
                        label = { stringResource(R.string.slingshot_update_auto_monthly) },
                    ),
                ),
                value = autoInterval.value,
                onValueChange = { picked ->
                    UpdateAutoCheck.setInterval(context, picked)
                    autoInterval.value = picked
                },
                label = stringResource(R.string.slingshot_update_auto_label),
                description = stringResource(R.string.slingshot_update_auto_desc),
                iconResource = R.drawable.ic_auto_update,
            )
        }
    }
}
