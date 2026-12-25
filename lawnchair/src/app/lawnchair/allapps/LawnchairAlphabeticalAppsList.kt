package app.lawnchair.allapps

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.lawnchair.data.folder.FolderEntry
import app.lawnchair.data.folder.model.FolderViewModel
import app.lawnchair.preferences.PrefEntry
import app.lawnchair.preferences.PreferenceChangeListener
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.usage.LocationSignal
import app.lawnchair.usage.UsageStore
import app.lawnchair.util.categorizeAppsWithSystemAndGoogle
import app.lawnchair.util.observeOnce
import com.android.launcher3.InvariantDeviceProfile.OnIDPChangeListener
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsStore
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.PrivateProfileManager
import com.android.launcher3.allapps.WorkProfileManager
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.views.ActivityContext
import com.patrykmichalik.opto.core.onEach
import java.util.function.Predicate

@Suppress("SYNTHETIC_PROPERTY_WITHOUT_JAVA_ORIGIN")
class LawnchairAlphabeticalAppsList<T>(
    private val context: T,
    private val appsStore: AllAppsStore<T>,
    workProfileManager: WorkProfileManager?,
    privateProfileManager: PrivateProfileManager?,
    private val isMainList: Boolean,
) : AlphabeticalAppsList<T>(context, appsStore, workProfileManager, privateProfileManager),
    OnIDPChangeListener,
    DefaultLifecycleObserver
    where T : Context, T : ActivityContext {

    private var hiddenApps: Set<String> = setOf()
    private val prefs2 = PreferenceManager2.getInstance(context)
    private val prefs = PreferenceManager.getInstance(context)
    private val usageStore = UsageStore.getInstance(context)
    private val usageListener: () -> Unit = { updateAdapterItems() }
    private val usagePrefsListener = PreferenceChangeListener { updateAdapterItems() }
    private val usagePrefs: List<PrefEntry<*>> = listOf(
        prefs.showMostUsedApps,
        prefs.showPredictedApps,
        prefs.mostUsedAppCount,
        prefs.predictedAppCount,
        prefs.usageLocationEnabled,
    )

    private val viewModel = FolderViewModel(context.applicationContext as Application)
    private val folderList = mutableListOf<FolderEntry>()
    private val filteredList = mutableListOf<AppInfo>()

    init {
        context.deviceProfile.inv.addOnChangeListener(this)
        context.lifecycle.addObserver(this)
        try {
            prefs2.hiddenApps.onEach(launchIn = context.lifecycleScope) {
                hiddenApps = it
                onAppsUpdated()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to initialize hidden apps", t)
        }
        if (isMainList) {
            usageStore.addListener(usageListener)
            usagePrefs.forEach { it.addListener(usagePrefsListener) }
        }
        observeFolders()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
        if (isMainList) {
            usageStore.removeListener(usageListener)
            usagePrefs.forEach { it.removeListener(usagePrefsListener) }
        }
    }

    private fun observeFolders() {
        viewModel.folders.observeOnce(context) { folders ->
            if (folders != null) {
                folderList.clear()
                folderList.addAll(folders)
                updateAdapterItems()
            }
        }
    }

    override fun updateItemFilter(itemFilter: Predicate<ItemInfo>?) {
        mItemFilter = Predicate { info ->
            require(info is AppInfo) { "`info` must be an instance of `AppInfo`." }
            val componentKey = info.toComponentKey().toString()
            (itemFilter?.test(info) != false) && !hiddenApps.contains(componentKey)
        }
        onAppsUpdated()
    }

    override fun addAppsWithSections(appList: List<AppInfo?>?, startPosition: Int): Int {
        if (appList.isNullOrEmpty()) return startPosition
        val drawerListDefault = prefs.drawerList.get()
        filteredList.clear()
        var position = startPosition

        // Show app drawer folders only on main profile, to prevent state complexity
        if (isWorkOrPrivateSpace(appList)) return super.addAppsWithSections(appList, position)

        // Slingshot: most used and predicted rows at the top of the main drawer list.
        // appList is already filtered for hidden apps and this is the main drawer tab only.
        if (isMainList && position == 0 && !hasSearchResults()) {
            position = addUsageRows(appList, position)
        }

        if (!drawerListDefault) {
            val validApps = appList.mapNotNull { it }
            val finalCategorizedApps = categorizeAppsWithSystemAndGoogle(validApps, context)

            finalCategorizedApps.forEach { (category, apps) ->
                if (apps.size == 1) {
                    mAdapterItems.add(AdapterItem.asApp(apps.first()))
                } else {
                    val folderInfo = FolderInfo().apply {
                        title = category
                        apps.forEach { add(it) }
                    }
                    mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                }
                position++
            }
        } else {
            val pendingFolders = ArrayList<Pair<FolderInfo, List<AppInfo>>>()
            val folderMembers = ArrayList<AppInfo>()
            folderList.forEach { folderEntry ->
                val resolvedApps = folderEntry.itemComponentKeys.mapNotNull { keyString ->
                    val componentKey = ComponentKey.fromString(keyString) ?: return@mapNotNull null
                    appsStore.getApp(componentKey) as? AppInfo
                }

                val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
                if (resolvedApps.size >= minFolderSize) {
                    val folderInfo = FolderInfo().apply {
                        id = folderEntry.id
                        title = folderEntry.title
                        resolvedApps.forEach { add(it) }
                    }
                    pendingFolders += folderInfo to resolvedApps
                    folderMembers.addAll(resolvedApps)
                }
            }
            val remainingApps = appList.filterNot { app -> folderMembers.contains(app) && prefs.folderApps.get() }
            val addFolders = {
                pendingFolders.forEach { (folderInfo, resolvedApps) ->
                    mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                    position++
                    if (prefs.folderApps.get()) {
                        filteredList.addAll(resolvedApps)
                    }
                }
            }
            // Slingshot: Drawer folder order setting. Folders before apps is the default.
            if (prefs.drawerFoldersBeforeApps.get()) {
                addFolders()
                position = super.addAppsWithSections(remainingApps, position)
            } else {
                position = super.addAppsWithSections(remainingApps, position)
                addFolders()
            }
        }

        return position
    }

    private fun addUsageRows(appList: List<AppInfo?>, startPosition: Int): Int {
        var position = startPosition
        val visibleApps = appList.filterNotNull()
        if (visibleApps.isEmpty()) return position
        val keyToApp = visibleApps.associateBy { it.toComponentKey().toString() }
        val visibleKeys = keyToApp.keys

        if (prefs.showMostUsedApps.get()) {
            val limit = prefs.mostUsedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val keys = usageStore.getMostUsed(visibleKeys, limit)
            val apps = keys.mapNotNull { keyToApp[it] }
            if (apps.isNotEmpty()) {
                mAdapterItems.add(
                    SlingshotAllAppsAdapter.SlingshotRowAdapterItem(
                        context.getString(R.string.slingshot_drawer_most_used),
                        apps,
                    ),
                )
                position++
            }
        }

        if (prefs.showPredictedApps.get()) {
            val limit = prefs.predictedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val location = if (prefs.usageLocationEnabled.get()) {
                LocationSignal.currentLocation(context)
            } else {
                null
            }
            val keys = usageStore.getPredicted(
                visibleKeys = visibleKeys,
                limit = limit,
                nowMillis = System.currentTimeMillis(),
                location = location,
            )
            val apps = keys.mapNotNull { keyToApp[it] }
            if (apps.isNotEmpty()) {
                mAdapterItems.add(
                    SlingshotAllAppsAdapter.SlingshotRowAdapterItem(
                        context.getString(R.string.slingshot_drawer_predicted),
                        apps,
                    ),
                )
                position++
            }
        }
        return position
    }

    override fun onIdpChanged(modelPropertiesChanged: Boolean) {
        onAppsUpdated()
    }

    companion object {
        private const val MAX_ROW_APPS = 8
    }
}
