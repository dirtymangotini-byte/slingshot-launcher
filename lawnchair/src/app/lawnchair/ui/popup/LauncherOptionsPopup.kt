package app.lawnchair.ui.popup

import android.view.View
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.lawnchair.preferences2.PreferenceManager2.Companion.getInstance
import app.lawnchair.preferences2.firstCached
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.logging.StatsLogManager.LauncherEvent
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.views.OptionsPopupView.OptionItem
import com.patrykmichalik.opto.core.setBlocking
import kotlinx.coroutines.flow.first

object LauncherOptionsPopup {
    // "carousel" is an internal flag that keeps Slingshot's own popup in use (not shown).
    // The shown items follow Nova's home screen menu: Wallpapers, Widgets, Settings,
    // Add page and Edit pages.
    val DEFAULT_ORDER = listOf(
        LauncherOptionPopupItem("carousel", true),
        LauncherOptionPopupItem("wallpaper", true),
        LauncherOptionPopupItem("widgets", true),
        LauncherOptionPopupItem("icon_group", true),
        LauncherOptionPopupItem("home_settings", true),
        LauncherOptionPopupItem("settings_shortcut", true),
        LauncherOptionPopupItem("message_shortcut", true),
        LauncherOptionPopupItem("add_page", true),
        LauncherOptionPopupItem("edit_mode", true),
        LauncherOptionPopupItem("lock", false),
        LauncherOptionPopupItem("all_apps", false),
        LauncherOptionPopupItem("sys_settings", false),
        LauncherOptionPopupItem("default_page", false),
    )

    /** Order stored by Slingshot 1.0.0 and 1.1.0. It is replaced once by [DEFAULT_ORDER]. */
    private const val LEGACY_DEFAULT_ORDER =
        "+carousel|-lock|+edit_mode|+wallpaper|+widgets|+all_apps|+home_settings|-sys_settings|-default_page"

    suspend fun restoreMissingPopupOptions(
        launcher: Launcher,
    ) {
        val prefs2 = getInstance(launcher)

        var currentOrder = prefs2.launcherPopupOrder.get().first()
        if (currentOrder == LEGACY_DEFAULT_ORDER) {
            currentOrder = DEFAULT_ORDER.toOptionOrderString()
            prefs2.launcherPopupOrder.set(currentOrder)
        }
        val currentOptions = currentOrder.toLauncherOptions()
        val existingIds = currentOptions.mapTo(HashSet()) { it.identifier }

        // check for missing items in current options if so, add them
        val missingItems = DEFAULT_ORDER.filter { defaultItem ->
            defaultItem.identifier !in existingIds
        }

        if (missingItems.isNotEmpty()) {
            prefs2.launcherPopupOrder.set(
                (currentOptions + missingItems).toOptionOrderString(),
            )
        }

        // Older builds migrated "Edit pages" to off because the legacy default was false.
        // Turn it back on once so the home Edit screen can be opened from the long-press menu.
        if (!prefs2.popupEditPagesRestored.get().first()) {
            val options = prefs2.launcherPopupOrder.get().first().toLauncherOptions()
            options.firstOrNull { it.identifier == "edit_mode" }?.isEnabled = true
            prefs2.launcherPopupOrder.set(options.toOptionOrderString())
            prefs2.popupEditPagesRestored.set(true)
        }
    }

    /**
     * Returns the list of supported actions
     */
    fun getLauncherOptions(
        launcher: Launcher?,
        onLockToggle: (View) -> Boolean,
        onStartSystemSettings: (View) -> Boolean,
        onStartEditMode: (View) -> Boolean,
        onStartAllApps: (View) -> Boolean,
        onStartWallpaperPicker: (View) -> Boolean,
        onStartWidgetsMenu: (View) -> Boolean,
        onStartHomeSettings: (View) -> Boolean,
    ): ArrayList<OptionItem> {
        val prefs2 = getInstance(launcher!!)
        val lockHomeScreen = prefs2.lockHomeScreen.firstCached()
        val optionOrder = prefs2
            .launcherPopupOrder.firstCached().toLauncherOptions()

        val wallpaperResString =
            if (Utilities.existsStyleWallpapers(launcher)) R.string.styles_wallpaper_button_text else R.string.wallpapers
        val wallpaperResDrawable =
            if (Utilities.existsStyleWallpapers(launcher)) R.drawable.ic_palette else R.drawable.ic_wallpaper

        val optionsList = mapOf(
            "lock" to OptionItem(
                launcher,
                if (lockHomeScreen) R.string.home_screen_unlock else R.string.home_screen_lock,
                if (lockHomeScreen) R.drawable.ic_lock_open else R.drawable.ic_lock,
                LauncherEvent.IGNORE,
                onLockToggle,
            ),
            "sys_settings" to OptionItem(
                launcher,
                R.string.system_settings,
                R.drawable.ic_setting,
                LauncherEvent.IGNORE,
                onStartSystemSettings,
            ),
            "edit_mode" to OptionItem(
                launcher,
                R.string.slingshot_edit_pages,
                R.drawable.enter_home_gardening_icon,
                LauncherEvent.LAUNCHER_SETTINGS_BUTTON_TAP_OR_LONGPRESS,
                onStartEditMode,
            ),
            "add_page" to OptionItem(
                launcher,
                R.string.slingshot_add_page,
                R.drawable.ic_plus,
                LauncherEvent.IGNORE,
                ::addPage,
            ),
            "all_apps" to OptionItem(
                launcher,
                R.string.all_apps_button_label,
                R.drawable.ic_apps,
                LauncherEvent.LAUNCHER_ALL_APPS_TAP_OR_LONGPRESS,
                onStartAllApps,
            ),
            "wallpaper" to OptionItem(
                launcher,
                wallpaperResString,
                wallpaperResDrawable,
                LauncherEvent.IGNORE,
                onStartWallpaperPicker,
            ),
            "widgets" to OptionItem(
                launcher,
                R.string.widget_button_text,
                SystemShortcut.Widgets.getDrawableId(),
                LauncherEvent.LAUNCHER_WIDGETSTRAY_BUTTON_TAP_OR_LONGPRESS,
                onStartWidgetsMenu,
            ),
            "icon_group" to OptionItem(
                launcher,
                R.string.slingshot_icon_group_option,
                R.drawable.ic_apps,
                LauncherEvent.IGNORE,
                ::startIconGroupPicker,
            ),
            "enterAllApps" to OptionItem(
                launcher,
                R.string.all_apps_button_label,
                R.drawable.ic_apps,
                LauncherEvent.LAUNCHER_ALL_APPS_TAP_OR_LONGPRESS,
                onStartAllApps,
            ),
            "settings_shortcut" to OptionItem(
                launcher,
                R.string.slingshot_settings_shortcut_option,
                R.drawable.ic_setting,
                LauncherEvent.IGNORE,
                ::addSettingsShortcut,
            ),
            "message_shortcut" to OptionItem(
                launcher,
                R.string.slingshot_message_shortcut_option,
                R.drawable.ic_message,
                LauncherEvent.IGNORE,
                ::addMessageShortcut,
            ),
            "home_settings" to OptionItem(
                launcher,
                R.string.slingshot_settings_label,
                R.drawable.ic_setting,
                LauncherEvent.LAUNCHER_SETTINGS_BUTTON_TAP_OR_LONGPRESS,
                onStartHomeSettings,
            ),
            "default_page" to OptionItem(
                launcher,
                R.string.set_default_home_page,
                R.drawable.ic_home_pin,
                LauncherEvent.IGNORE,
                ::setAsDefaultHomePage,
            ),
        )

        val options = ArrayList<OptionItem>()
        optionOrder
            .filter {
                (it.isEnabled && it.identifier != "carousel")
            }
            .filter {
                if (lockHomeScreen) {
                    it.identifier != "edit_mode" && it.identifier != "widgets" &&
                        it.identifier != "icon_group" && it.identifier != "add_page"
                } else {
                    true
                }
            }
            .filter { it.identifier != "default_page" || !launcher.workspace.isCurrentPageDefault }
            .mapNotNull { optionsList[it.identifier] }
            .forEach { options.add(it) }

        return options
    }

    /** Opens the app picker in multi-select and places a new icon group on the home screen. */
    private fun startIconGroupPicker(v: View): Boolean {
        val launcher = Launcher.getLauncher(v.context)
        app.lawnchair.slingshot.home.IconGroupActions.pickAndCreate(launcher)
        return true
    }

    /** Places a 1x1 Slingshot settings shortcut on the home screen. */
    private fun addSettingsShortcut(v: View): Boolean {
        val launcher = Launcher.getLauncher(v.context)
        app.lawnchair.slingshot.home.SlingshotSettingsShortcut.place(launcher)
        return true
    }

    /** Places a 1x1 message centre shortcut on the home screen. */
    private fun addMessageShortcut(v: View): Boolean {
        val launcher = Launcher.getLauncher(v.context)
        app.lawnchair.slingshot.home.MessageCentreShortcut.place(launcher)
        return true
    }

    /** Adds one empty home screen page at the end and shows it. */
    private fun addPage(v: View): Boolean {
        val launcher = Launcher.getLauncher(v.context)
        val workspace = launcher.workspace
        workspace.addExtraEmptyScreens()
        val pages = workspace.commitExtraEmptyScreens()
        if (pages.isEmpty()) return true
        val screenId = pages.getArray().get(0)
        workspace.currentPage = workspace.getPageIndexForScreenId(screenId)
        return true
    }

    private fun setAsDefaultHomePage(v: View): Boolean {
        val launcher = Launcher.getLauncher(v.context)
        val currentPage = launcher.workspace.getNextPage()
        launcher.workspace.setDefaultPage(currentPage)
        Toast.makeText(launcher, R.string.default_home_page_set, Toast.LENGTH_SHORT).show()
        return true
    }

    fun getMetadataForOption(identifier: String): LauncherOptionMetadata {
        return when (identifier) {
            "carousel" -> LauncherOptionMetadata(
                label = R.string.wallpaper_quick_picker,
                icon = R.drawable.ic_wallpaper,
                isCarousel = true,
            )

            "lock" -> LauncherOptionMetadata(
                label = R.string.home_screen_lock,
                icon = R.drawable.ic_lock,
            )

            "sys_settings" -> LauncherOptionMetadata(
                label = R.string.system_settings,
                icon = R.drawable.ic_setting,
            )

            "edit_mode" -> LauncherOptionMetadata(
                label = R.string.slingshot_edit_pages,
                icon = R.drawable.enter_home_gardening_icon,
            )

            "add_page" -> LauncherOptionMetadata(
                label = R.string.slingshot_add_page,
                icon = R.drawable.ic_plus,
            )

            "wallpaper" -> LauncherOptionMetadata(
                label = R.string.styles_wallpaper_button_text,
                icon = R.drawable.ic_palette,
            )

            "widgets" -> LauncherOptionMetadata(
                label = R.string.widget_button_text,
                icon = SystemShortcut.Widgets.getDrawableId(),
            )

            "icon_group" -> LauncherOptionMetadata(
                label = R.string.slingshot_icon_group_option,
                icon = R.drawable.ic_apps,
            )

            "all_apps" -> LauncherOptionMetadata(
                label = R.string.all_apps_button_label,
                icon = R.drawable.ic_apps,
            )

            "settings_shortcut" -> LauncherOptionMetadata(
                label = R.string.slingshot_settings_shortcut_option,
                icon = R.drawable.ic_setting,
            )

            "message_shortcut" -> LauncherOptionMetadata(
                label = R.string.slingshot_message_shortcut_option,
                icon = R.drawable.ic_message,
            )

            "home_settings" -> LauncherOptionMetadata(
                label = R.string.slingshot_settings_label,
                icon = R.drawable.ic_setting,
            )

            "default_page" -> LauncherOptionMetadata(
                label = R.string.set_default_home_page,
                icon = R.drawable.ic_home_pin,
            )

            else -> throw IllegalArgumentException("invalid popup option")
        }
    }

    suspend fun migrateLegacyPreferences(
        launcher: Launcher,
    ) {
        val prefs2 = getInstance(launcher)

        if (!prefs2.legacyPopupOptionsMigrated.get().first()) {
            val lockHomeScreenButtonOnPopUp = prefs2.lockHomeScreenButtonOnPopUp.get().first()
            val editHomeScreenButtonOnPopUp = prefs2.editHomeScreenButtonOnPopUp.get().first()
            val showSystemSettingsEntryOnPopUp = prefs2.showSystemSettingsEntryOnPopUp.get().first()

            val optionOrder = prefs2.launcherPopupOrder
            val options = optionOrder.get().first().toLauncherOptions()

            options.forEach { item ->
                when (item.identifier) {
                    "lock" -> item.isEnabled = lockHomeScreenButtonOnPopUp
                    "edit_mode" -> item.isEnabled = editHomeScreenButtonOnPopUp
                    "sys_settings" -> item.isEnabled = showSystemSettingsEntryOnPopUp
                }
            }

            optionOrder.set(options.toOptionOrderString())
            prefs2.legacyPopupOptionsMigrated.set(true)
        }
    }
}

data class LauncherOptionPopupItem(
    val identifier: String,
    var isEnabled: Boolean,
)

data class LauncherOptionMetadata(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val isCarousel: Boolean = false,
)

fun String.toLauncherOptions(): List<LauncherOptionPopupItem> {
    return this.split("|").map { item ->
        val (identifier, isEnabled) = when {
            item.startsWith("+") -> item.drop(1) to true
            item.startsWith("-") -> item.drop(1) to false
            else -> item to true // Default to enabled if no prefix
        }
        LauncherOptionPopupItem(identifier, isEnabled)
    }
}

fun List<LauncherOptionPopupItem>.toOptionOrderString(): String {
    return this.joinToString("|") {
        if (it.isEnabled) "+${it.identifier}" else "-${it.identifier}"
    }
}
