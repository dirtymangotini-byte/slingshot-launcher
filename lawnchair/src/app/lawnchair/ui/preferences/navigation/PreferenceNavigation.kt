package app.lawnchair.ui.preferences.navigation

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import app.lawnchair.backup.ui.CreateBackupScreen
import app.lawnchair.backup.ui.restoreBackupGraph
import app.lawnchair.backup.ui.restoreNovaBackupGraph
import app.lawnchair.preferences.BasePreferenceManager
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.about.About
import app.lawnchair.ui.preferences.about.acknowledgements.Acknowledgements
import app.lawnchair.ui.preferences.components.colorpreference.ColorPreferenceModelList
import app.lawnchair.ui.preferences.components.colorpreference.ColorSelection
import app.lawnchair.ui.preferences.components.search.SearchProviderId
import app.lawnchair.ui.preferences.components.search.SearchProviderPreferenceScreen
import app.lawnchair.ui.preferences.destinations.AppDrawerFoldersPreference
import app.lawnchair.ui.preferences.destinations.AppDrawerPreferences
import app.lawnchair.ui.preferences.destinations.BackupAndRestorePreference
import app.lawnchair.ui.preferences.destinations.CustomIconShapePreference
import app.lawnchair.ui.preferences.destinations.DebugMenuPreferences
import app.lawnchair.ui.preferences.destinations.DockPreferences
import app.lawnchair.ui.preferences.destinations.DummyPreference
import app.lawnchair.ui.preferences.destinations.ExperimentalFeaturesPreferences
import app.lawnchair.ui.preferences.destinations.FeatureFlagsPreference
import app.lawnchair.ui.preferences.destinations.FolderPreferences
import app.lawnchair.ui.preferences.destinations.FontSelection
import app.lawnchair.ui.preferences.destinations.GeneralPreferences
import app.lawnchair.ui.preferences.destinations.GesturePreferences
import app.lawnchair.ui.preferences.destinations.HiddenAppsPreferences
import app.lawnchair.ui.preferences.destinations.HomeScreenGridPreferences
import app.lawnchair.ui.preferences.destinations.HomeScreenPreferences
import app.lawnchair.ui.preferences.destinations.IconPickerPreference
import app.lawnchair.ui.preferences.destinations.LauncherPopupPreference
import app.lawnchair.ui.preferences.destinations.PickAppForGesture
import app.lawnchair.ui.preferences.destinations.PredictionsPreferences
import app.lawnchair.ui.preferences.destinations.PreferencesDashboard
import app.lawnchair.ui.preferences.destinations.QuickstepPreferences
import app.lawnchair.ui.preferences.destinations.SearchPreferences
import app.lawnchair.ui.preferences.destinations.SearchProviderPreferences
import app.lawnchair.ui.preferences.destinations.SelectAppsForDrawerFolder
import app.lawnchair.ui.preferences.destinations.SelectIconPreference
import app.lawnchair.ui.preferences.destinations.ShapePreference
import app.lawnchair.ui.preferences.destinations.SideDrawerPreferences
import app.lawnchair.ui.preferences.destinations.SmartspacePreferences
import app.lawnchair.ui.preferences.destinations.icons.AdvancedIconPreferences
import app.lawnchair.ui.preferences.destinations.icons.IconPackPreferences
import app.lawnchair.ui.preferences.destinations.icons.ThemedIconsPreferences
import app.lawnchair.slingshot.ui.SlingshotAboutAreaPreference
import app.lawnchair.slingshot.ui.SlingshotAdvancedAreaPreference
import app.lawnchair.slingshot.ui.SlingshotAppearanceAreaPreference
import app.lawnchair.slingshot.ui.SlingshotBackupAreaPreference
import app.lawnchair.slingshot.ui.SlingshotBackupPreference
import app.lawnchair.slingshot.ui.SlingshotDockDrawerAreaPreference
import app.lawnchair.slingshot.bugcapture.SlingshotBugCapturesPreference
import app.lawnchair.slingshot.ui.SlingshotFeedbackPreference
import app.lawnchair.slingshot.ui.SlingshotIntegrationsAreaPreference
import app.lawnchair.slingshot.ui.SlingshotWidgetsAreaPreference
import app.lawnchair.slingshot.ui.SlingshotIconStylePreference
import app.lawnchair.slingshot.ui.SlingshotCategoriesPreference
import app.lawnchair.slingshot.ui.SlingshotDrawerTabsPreference
import app.lawnchair.slingshot.ui.SlingshotTabOrderPreference
import app.lawnchair.slingshot.ui.SlingshotOrganiseDrawerPreference
import app.lawnchair.slingshot.ui.SlingshotAutoPlacePreference
import app.lawnchair.slingshot.ui.SlingshotPlacementHealthPreference
import app.lawnchair.slingshot.ui.SlingshotGroupEditPreference
import app.lawnchair.slingshot.ui.SlingshotAppPlacementPreference
import app.lawnchair.slingshot.ui.SlingshotIntegrationsPreference
import app.lawnchair.slingshot.ui.SlingshotMessageCentrePreference
import app.lawnchair.slingshot.ui.SlingshotPlacesPreference
import app.lawnchair.slingshot.ui.SlingshotPredictionDataPreference
import app.lawnchair.slingshot.ui.SlingshotPredictionRulesPreference
import app.lawnchair.slingshot.ui.SlingshotNewsPreference
import app.lawnchair.slingshot.ui.SlingshotDockSearchPreference
import app.lawnchair.slingshot.ui.SlingshotNovaHelpPreference
import app.lawnchair.slingshot.ui.SlingshotExtrasPreference
import app.lawnchair.slingshot.ui.SlingshotOemGesturesPreference
import app.lawnchair.slingshot.ui.SlingshotPageEffectsPreference
import app.lawnchair.slingshot.ui.SlingshotSettingsPreference
import app.lawnchair.slingshot.ui.SlingshotSimpleModePreference
import app.lawnchair.slingshot.ui.SlingshotYourDataPreference
import app.lawnchair.slingshot.ui.SlingshotUpdatePreference
import app.lawnchair.slingshot.ui.SlingshotWhatsNewPreference
import com.android.launcher3.util.ComponentKey
import soup.compose.material.motion.animation.materialSharedAxisXIn
import soup.compose.material.motion.animation.materialSharedAxisXOut
import soup.compose.material.motion.animation.rememberSlideDistance

inline fun <reified T> getDeepLink(route: T) where T : PreferenceRoute, T : PreferenceDeepLink = listOf(navDeepLink<T>(basePath = route.deepLink))

@Composable
fun PreferenceNavigation(
    navController: NavHostController,
    startDestination: PreferenceRoute,
    intent: Intent? = null,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slideDistance = rememberSlideDistance()

    LaunchedEffect(intent) {
        intent?.let { navController.handleDeepLink(it) }
    }

    // TODO: navigate to nav3: https://developer.android.com/guide/navigation/navigation-3
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { materialSharedAxisXIn(!isRtl, slideDistance) },
        exitTransition = { materialSharedAxisXOut(!isRtl, slideDistance) },
        popEnterTransition = { materialSharedAxisXIn(isRtl, slideDistance) },
        popExitTransition = { materialSharedAxisXOut(isRtl, slideDistance) },
        predictivePopEnterTransition = { materialSharedAxisXIn(isRtl, slideDistance) },
        predictivePopExitTransition = { materialSharedAxisXOut(isRtl, slideDistance) },
    ) {
        composable<Root> {
            val isExpandedScreen = LocalIsExpandedScreen.current

            PreferencesDashboard(
                onNavigate = {
                    navController.navigate(it)
                },
            )

            LaunchedEffect(isExpandedScreen) {
                if (isExpandedScreen) {
                    navController.navigate(HomeScreen) {
                        launchSingleTop = true
                        popUpTo(navController.graph.id)
                    }
                }
            }
        }
        composable<Dummy> {
            DummyPreference()
        }

        composable<General>(
            deepLinks = getDeepLink(General),
        ) { RedirectTo(SlingshotSettings) }
        composable<GeneralFontSelection> { backStackEntry ->
            val route: GeneralFontSelection = backStackEntry.toRoute()
            val pref = preferenceManager().prefsMap[route.prefKey]
                as? BasePreferenceManager.FontPref ?: return@composable
            FontSelection(pref)
        }
        composable<GeneralIconPack>(
            deepLinks = getDeepLink(GeneralIconPack),
        ) { IconPackPreferences() }
        composable<GeneralThemedIcons>(
            deepLinks = getDeepLink(GeneralThemedIcons),
        ) { ThemedIconsPreferences() }
        composable<GeneralAdvancedIcons>(
            deepLinks = getDeepLink(GeneralAdvancedIcons),
        ) { AdvancedIconPreferences() }
        composable<GeneralIconShape> { backStackEntry ->
            val route: GeneralIconShape = backStackEntry.toRoute()
            ShapePreference(currentTab = route.selectedId)
        }
        composable<GeneralCustomIconShapeCreator>(
            deepLinks = getDeepLink(GeneralCustomIconShapeCreator()),
        ) { backStackEntry ->
            val route: GeneralCustomIconShapeCreator = backStackEntry.toRoute()
            CustomIconShapePreference(currentTab = route.selectedId)
        }

        composable<HomeScreen>(
            deepLinks = getDeepLink(HomeScreen),
        ) { HomeScreenPreferences() }
        composable<HomeScreenGrid>(
            deepLinks = getDeepLink(HomeScreenGrid),
        ) { HomeScreenGridPreferences() }
        composable<HomeScreenPopupEditor>(
            deepLinks = getDeepLink(HomeScreenPopupEditor),
        ) { LauncherPopupPreference() }

        composable<Dock>(
            deepLinks = getDeepLink(Dock),
        ) { DockPreferences() }
        composable<DockSearchProvider>(
            deepLinks = getDeepLink(DockSearchProvider),
        ) { SearchProviderPreferences() }

        composable<Smartspace>(
            deepLinks = getDeepLink(Smartspace),
        ) { RedirectTo(HomeScreen) }
        composable<SmartspaceWidget> { SmartspacePreferences(fromWidget = true) }

        composable<AppDrawer>(
            deepLinks = getDeepLink(AppDrawer),
        ) { AppDrawerPreferences() }
        composable<AppDrawerHiddenApps>(
            deepLinks = getDeepLink(AppDrawerHiddenApps),
        ) { HiddenAppsPreferences() }
        composable<AppDrawerAppListToFolder> { backStackEntry ->
            val args = backStackEntry.arguments!!
            val folderInfoId = args.getInt("id")
            SelectAppsForDrawerFolder(folderInfoId)
        }
        composable<AppDrawerFolder>(
            deepLinks = getDeepLink(AppDrawerFolder),
        ) { AppDrawerFoldersPreference() }

        composable<Search>(
            deepLinks = getDeepLink(Search()),
        ) { backStackEntry ->
            val route: Search = backStackEntry.toRoute()
            SearchPreferences(currentTab = route.selectedId)
        }
        composable<SearchProviderPreference>(
            deepLinks = getDeepLink(SearchProviderPreference(SearchProviderId.entries.first())),
        ) { backStackEntry ->
            val route: SearchProviderPreference = backStackEntry.toRoute()
            SearchProviderPreferenceScreen(route.id)
        }

        composable<Folders>(
            deepLinks = getDeepLink(Folders),
        ) { FolderPreferences() }

        composable<Gestures>(
            deepLinks = getDeepLink(Gestures),
        ) { GesturePreferences() }
        composable<GesturesPickApp> { PickAppForGesture() }
        composable<GesturesSideDrawer> { SideDrawerPreferences() }

        composable<Quickstep>(
            deepLinks = getDeepLink(Quickstep),
        ) { QuickstepPreferences() }
        composable<BackupAndRestore>(
            deepLinks = getDeepLink(BackupAndRestore),
        ) { BackupAndRestorePreference() }

        composable<SlingshotSettings>(
            deepLinks = getDeepLink(SlingshotSettings),
        ) { SlingshotSettingsPreference() }
        composable<SlingshotWhatsNew>(
            deepLinks = getDeepLink(SlingshotWhatsNew),
        ) { SlingshotWhatsNewPreference() }
        composable<SlingshotUpdate>(
            deepLinks = getDeepLink(SlingshotUpdate),
        ) { SlingshotUpdatePreference() }
        composable<SlingshotIconStyle>(
            deepLinks = getDeepLink(SlingshotIconStyle),
        ) { SlingshotIconStylePreference() }
        composable<SlingshotPageEffects>(
            deepLinks = getDeepLink(SlingshotPageEffects),
        ) { SlingshotPageEffectsPreference() }
        composable<SlingshotNews>(
            deepLinks = getDeepLink(SlingshotNews),
        ) { SlingshotNewsPreference() }
        composable<SlingshotIntegrations>(
            deepLinks = getDeepLink(SlingshotIntegrations),
        ) { SlingshotIntegrationsPreference() }
        composable<SlingshotMessageCentre>(
            deepLinks = getDeepLink(SlingshotMessageCentre),
        ) { SlingshotMessageCentrePreference() }
        composable<SlingshotCategories>(
            deepLinks = getDeepLink(SlingshotCategories),
        ) { SlingshotCategoriesPreference() }
        composable<SlingshotDrawerTabs>(
            deepLinks = getDeepLink(SlingshotDrawerTabs),
        ) { SlingshotDrawerTabsPreference() }
        composable<SlingshotTabOrder>(
            deepLinks = getDeepLink(SlingshotTabOrder),
        ) { SlingshotTabOrderPreference() }
        composable<SlingshotOrganiseDrawer>(
            deepLinks = getDeepLink(SlingshotOrganiseDrawer),
        ) { SlingshotOrganiseDrawerPreference() }
        composable<SlingshotAutoPlace>(
            deepLinks = getDeepLink(SlingshotAutoPlace),
        ) { SlingshotAutoPlacePreference() }
        composable<SlingshotPlacementHealth>(
            deepLinks = getDeepLink(SlingshotPlacementHealth),
        ) { SlingshotPlacementHealthPreference() }
        composable<SlingshotGroupEdit> { backStackEntry ->
            val route: SlingshotGroupEdit = backStackEntry.toRoute()
            SlingshotGroupEditPreference(route.groupId)
        }
        composable<SlingshotAppPlacement> { backStackEntry ->
            val route: SlingshotAppPlacement = backStackEntry.toRoute()
            SlingshotAppPlacementPreference(route.appKey, route.label.orEmpty())
        }
        composable<SlingshotSimpleMode>(
            deepLinks = getDeepLink(SlingshotSimpleMode),
        ) { SlingshotSimpleModePreference() }
        composable<SlingshotNovaHelp>(
            deepLinks = getDeepLink(SlingshotNovaHelp),
        ) { SlingshotNovaHelpPreference() }
        composable<SlingshotYourData>(
            deepLinks = getDeepLink(SlingshotYourData),
        ) { SlingshotYourDataPreference() }
        composable<SlingshotOemGestures>(
            deepLinks = getDeepLink(SlingshotOemGestures),
        ) { SlingshotOemGesturesPreference() }
        composable<SlingshotExtras>(
            deepLinks = getDeepLink(SlingshotExtras),
        ) { SlingshotExtrasPreference() }
        composable<SlingshotPredictionData>(
            deepLinks = getDeepLink(SlingshotPredictionData),
        ) { SlingshotPredictionDataPreference() }
        composable<SlingshotPredictionRules>(
            deepLinks = getDeepLink(SlingshotPredictionRules),
        ) { SlingshotPredictionRulesPreference() }
        composable<SlingshotPredictionPlaces>(
            deepLinks = getDeepLink(SlingshotPredictionPlaces),
        ) { SlingshotPlacesPreference() }
        composable<SlingshotDockSearch>(
            deepLinks = getDeepLink(SlingshotDockSearch),
        ) { SlingshotDockSearchPreference() }
        composable<SlingshotBackup>(
            deepLinks = getDeepLink(SlingshotBackup),
        ) { SlingshotBackupPreference() }
        composable<SlingshotAppearanceArea>(
            deepLinks = getDeepLink(SlingshotAppearanceArea),
        ) { SlingshotAppearanceAreaPreference() }
        composable<SlingshotDockDrawerArea>(
            deepLinks = getDeepLink(SlingshotDockDrawerArea),
        ) { SlingshotDockDrawerAreaPreference() }
        composable<SlingshotWidgetsArea>(
            deepLinks = getDeepLink(SlingshotWidgetsArea),
        ) { SlingshotWidgetsAreaPreference() }
        composable<SlingshotIntegrationsArea>(
            deepLinks = getDeepLink(SlingshotIntegrationsArea),
        ) { SlingshotIntegrationsAreaPreference() }
        composable<SlingshotBackupArea>(
            deepLinks = getDeepLink(SlingshotBackupArea),
        ) { SlingshotBackupAreaPreference() }
        composable<SlingshotAdvancedArea>(
            deepLinks = getDeepLink(SlingshotAdvancedArea),
        ) { SlingshotAdvancedAreaPreference() }
        composable<SlingshotAboutArea>(
            deepLinks = getDeepLink(SlingshotAboutArea),
        ) { SlingshotAboutAreaPreference() }
        composable<SlingshotFeedback>(
            deepLinks = getDeepLink(SlingshotFeedback),
        ) { SlingshotFeedbackPreference() }
        composable<SlingshotBugCaptures>(
            deepLinks = getDeepLink(SlingshotBugCaptures),
        ) { SlingshotBugCapturesPreference() }

        composable<About>(
            deepLinks = getDeepLink(About),
        ) { About() }
        composable<AboutLicenses>(
            deepLinks = getDeepLink(AboutLicenses),
        ) { Acknowledgements() }

        composable<DebugMenu> { DebugMenuPreferences() }
        composable<FeatureFlags> { FeatureFlagsPreference() }

        composable<SelectIcon> { backStackEntry ->
            val args: SelectIcon = backStackEntry.toRoute()
            val componentKey = args.componentKey
            val key = ComponentKey.fromString(componentKey)!!
            SelectIconPreference(key)
        }
        composable<IconPicker> { backStackEntry ->
            val args: IconPicker = backStackEntry.toRoute()
            IconPickerPreference(packageName = args.packageName)
        }

        composable<ExperimentalFeatures>(
            deepLinks = getDeepLink(ExperimentalFeatures),
        ) { ExperimentalFeaturesPreferences() }
        composable<Predictions>(
            deepLinks = getDeepLink(Predictions),
        ) { PredictionsPreferences() }
        composable<ColorSelection> { backStackEntry ->
            val screen: ColorSelection = backStackEntry.toRoute()
            val modelList = ColorPreferenceModelList.INSTANCE.get(LocalContext.current)
            val model = modelList[screen.prefKey]
            ColorSelection(
                label = stringResource(id = model.labelRes),
                preference = model.prefObject,
                dynamicEntries = model.dynamicEntries,
            )
        }

        composable<CreateBackup>(
            deepLinks = getDeepLink(CreateBackup),
        ) { CreateBackupScreen(viewModel()) }

        restoreBackupGraph()
        restoreNovaBackupGraph()
    }
}

/** Old Lawnchair setting screens now open their Slingshot screen. */
@Composable
private fun RedirectTo(destination: PreferenceRootRoute) {
    val navController = LocalNavController.current
    LaunchedEffect(destination) {
        navController.navigate(destination) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}
