package app.lawnchair.ui.preferences.navigation

import app.lawnchair.ui.preferences.components.search.SearchProviderId
import app.lawnchair.ui.preferences.destinations.SearchRoute
import app.lawnchair.ui.preferences.destinations.ShapeRoute
import kotlinx.serialization.Serializable

private const val URI = "lawnchair://settings"

/**
 * Represents a route in the Lawnchair preferences navigation graph.
 *
 * This sealed interface is the base for all navigation destinations within the preferences.
 * Each implementing object or data class defines a specific screen or action.
 *
 * The `@Serializable` annotation indicates that this interface and its implementations
 * can be serialized, which is useful for state saving and deep linking.
 */
@Serializable
sealed interface PreferenceRoute

/**
 * determines whether this is one of the root routes shown in the preference dashboard
 */
@Serializable
sealed interface PreferenceRootRoute : PreferenceRoute

@Serializable
sealed interface PreferenceDeepLink {
    val deepLink: String
}

// Misc routes

@Serializable
data object Root : PreferenceRootRoute

@Serializable
data object Dummy : PreferenceRootRoute

// Top-level destinations
@Serializable
data object General : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/general"
}

@Serializable
data object HomeScreen : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/home-screen"
}

@Serializable
data object Dock : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/dock"
}

@Serializable
data object AppDrawer : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/app-drawer"
}

// technically the search screen, selectedId selects the default tab inside this
@Serializable
data class Search(val selectedId: SearchRoute = SearchRoute.DOCK_SEARCH) :
    PreferenceRootRoute,
    PreferenceDeepLink {
    override val deepLink = "$URI/search"
}

@Serializable
data object Folders : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/folders"
}

@Serializable
data object Quickstep : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/quickstep"
}

@Serializable
data object BackupAndRestore : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/backup-restore"
}

@Serializable
data object Gestures : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/gestures"
}

@Serializable
data object Smartspace : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/smartspace"
}

@Serializable
data object About : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/about"
}

@Serializable
data object SlingshotSettings : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot"
}

@Serializable
data object SlingshotWhatsNew : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-whats-new"
}

@Serializable
data object SlingshotUpdate : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-update"
}

@Serializable
data object SlingshotIconStyle : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-icon-style"
}

@Serializable
data object SlingshotPageEffects : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-page-effects"
}

@Serializable
data object SlingshotNews : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-news"
}

@Serializable
data object SlingshotIntegrations : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-integrations"
}

@Serializable
data object SlingshotMessageCentre : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-message-centre"
}

@Serializable
data object SlingshotCategories : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-categories"
}

@Serializable
data object SlingshotDrawerTabs : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-drawer-tabs"
}

@Serializable
data object SlingshotTabOrder : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-tab-order"
}

@Serializable
data object SlingshotOrganiseDrawer : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-organise-drawer"
}

@Serializable
data object SlingshotAutoPlace : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-auto-place"
}

@Serializable
data object SlingshotPlacementHealth : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-placement-health"
}

@Serializable
data class SlingshotGroupEdit(val groupId: String) : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-group-edit"
}

@Serializable
data class SlingshotAppPlacement(
    val appKey: String,
    val label: String? = null,
) : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-app-placement"
}

@Serializable
data object SlingshotSimpleMode : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-simple-mode"
}

@Serializable
data object SlingshotNovaHelp : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-nova-help"
}

@Serializable
data object SlingshotYourData : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-your-data"
}

@Serializable
data object SlingshotExtras : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-extras"
}

@Serializable
data object SlingshotOemGestures : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-oem-gestures"
}

@Serializable
data object SlingshotPredictionData : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-predictions"
}

@Serializable
data object SlingshotPredictionRules : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-rules"
}

@Serializable
data object SlingshotPredictionPlaces : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-places"
}

@Serializable
data object SlingshotDockSearch : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-dock-search"
}

@Serializable
data object SlingshotBackup : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-backup"
}

// 2.0.18 settings area sub-screens.
@Serializable
data object SlingshotAppearanceArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-appearance"
}

@Serializable
data object SlingshotDockDrawerArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-dock-drawer"
}

@Serializable
data object SlingshotWidgetsArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-widgets"
}

@Serializable
data object SlingshotIntegrationsArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-integrations-predictions"
}

@Serializable
data object SlingshotBackupArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-backup-data"
}

@Serializable
data object SlingshotAdvancedArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-advanced"
}

@Serializable
data object SlingshotAboutArea : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-about-area"
}

@Serializable
data object SlingshotFeedback : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-feedback"
}

@Serializable
data object SlingshotBugCaptures : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/slingshot-bug-captures"
}

@Serializable
data object ExperimentalFeatures : PreferenceRootRoute, PreferenceDeepLink {
    override val deepLink = "$URI/experimental-features"
}

@Serializable
data object Predictions : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/predictions"
}


@Serializable
data object DebugMenu : PreferenceRootRoute

@Serializable
data object FeatureFlags : PreferenceRoute

// General section routes
@Serializable
data class GeneralFontSelection(val prefKey: String) : PreferenceRoute

@Serializable
data object GeneralIconPack : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/general-iconpack"
}

@Serializable
data object GeneralThemedIcons : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/general-themedicons"
}

@Serializable
data object GeneralAdvancedIcons : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/general-advanced-icons"
}

@Serializable
data class GeneralIconShape(val selectedId: ShapeRoute = ShapeRoute.APP_SHAPE) : PreferenceRoute

@Serializable
data class GeneralCustomIconShapeCreator(val selectedId: ShapeRoute = ShapeRoute.APP_SHAPE) :
    PreferenceRoute,
    PreferenceDeepLink {
    override val deepLink = "$URI/general-icon-shape-creator"
}

// Home Screen section routes
@Serializable
data object HomeScreenGrid : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/home-screen-grid"
}

@Serializable
data object HomeScreenPopupEditor : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/home-screen-popup-editor"
}

// Dock section routes
@Serializable
data object DockSearchProvider : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/dock-search-provider"
}

// App Drawer section routes
@Serializable
data object AppDrawerHiddenApps : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/app-drawer-hidden-apps"
}

@Serializable
data object AppDrawerFolder : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/app-drawer-folder"
}

@Serializable
data class AppDrawerAppListToFolder(val id: Int) : PreferenceRoute

// Search section routes
@Serializable
data class SearchProviderPreference(val id: SearchProviderId) :
    PreferenceRoute,
    PreferenceDeepLink {
    override val deepLink = "$URI/search-provider"
}

// Smartspace section routes
@Serializable
data object SmartspaceWidget : PreferenceRoute

// Gestures section routes
@Serializable
data object GesturesPickApp : PreferenceRoute

@Serializable
data object GesturesSideDrawer : PreferenceRoute

// About section routes
@Serializable
data object AboutLicenses : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/about-licenses"
}

// Data/Action oriented routes (might be used across sections or are specific actions)
// These are intentionally not prefixed as per your instruction,
// as they might be used across different sections or are standalone actions.
@Serializable
data class SelectIcon(
    // assuming componentKey is a ComponentKey.toString()
    val componentKey: String,
) : PreferenceRoute

// default to empty
@Serializable
data class IconPicker(val packageName: String = "") : PreferenceRoute

@Serializable
data class ColorSelection(val prefKey: String) : PreferenceRoute

@Serializable
data object CreateBackup : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "$URI/create-backup"
}

@Serializable
data class RestoreBackup(val base64Uri: String) : PreferenceRoute

@Serializable
data class RestoreNovaBackup(val base64Uri: String) : PreferenceRoute
