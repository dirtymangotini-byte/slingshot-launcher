package app.lawnchair.allapps

import android.app.Application
import android.content.Context
import android.content.Intent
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
import app.lawnchair.slingshot.categories.AppCategories
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGroup
import app.lawnchair.slingshot.categories.DrawerGroups
import app.lawnchair.slingshot.categories.DrawerTabOrder
import app.lawnchair.slingshot.categories.DrawerTabOrderStore
import app.lawnchair.slingshot.categories.GroupKind
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.slingshot.extras.ManualOrderStore
import app.lawnchair.usage.LocationSignal
import app.lawnchair.usage.SlingshotUsage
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
import com.android.launcher3.pm.UserCache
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
    DefaultLifecycleObserver,
    SlingshotAllAppsAdapter.CategoryPager
    where T : Context, T : ActivityContext {

    /** The Work page list. The main list is the Personal page list. */
    private val isWorkList: Boolean = workProfileManager != null
    private var drawerHost: DrawerTabHost? = null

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

    private val groupListener: () -> Unit = {
        syncSelectedTab()
        updateAdapterItems()
    }
    private var currentOverrides: Map<String, String> = emptyMap()
    private var selectedCategoryId: String = initialSelectedTab()
    private var visibleTabIds: List<String> = emptyList()
    private val installTimeCache = HashMap<String, Long>()
    private val androidCategoryCache = HashMap<String, String?>()

    private val viewModel = FolderViewModel(context.applicationContext as Application)
    private val folderList = mutableListOf<FolderEntry>()
    private val filteredList = mutableListOf<AppInfo>()

    /** A folder tile with the main tab (Personal or Work) that owns it. */
    private data class OwnedFolder(
        val folder: FolderInfo,
        val apps: List<AppInfo>,
        val owner: String,
    )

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
        if (isMainList || isWorkList) {
            usageStore.addListener(usageListener)
            usagePrefs.forEach { it.addListener(usagePrefsListener) }
            GroupStore.addListener(groupListener)
        }
        observeFolders()
    }

    /** Called by the app drawer container so the tab row can ask about the Work tab. */
    fun setDrawerHost(host: DrawerTabHost?) {
        drawerHost = host
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
        if (isMainList || isWorkList) {
            usageStore.removeListener(usageListener)
            usagePrefs.forEach { it.removeListener(usagePrefsListener) }
            GroupStore.removeListener(groupListener)
        }
    }

    /** True when the shared tab row shows the Work main tab. */
    private fun hasWorkTab(): Boolean =
        if (isWorkList) true else drawerHost?.hasWorkTab() ?: DrawerTabOrderStore.hasWorkTab(context)

    private fun validTabIds(): Set<String> =
        DrawerGroups.tabGroups(GroupStore.groups(context), hasWorkTab()).map { it.id }.toSet()

    private fun initialSelectedTab(): String {
        val valid = validTabIds()
        GroupStore.selectedTab(context)?.let { saved ->
            if (saved in valid) return saved
        }
        return DrawerTabOrder.PERSONAL
    }

    private fun syncSelectedTab() {
        val valid = validTabIds()
        val saved = GroupStore.selectedTab(context)
        if (saved != null && saved in valid && saved != selectedCategoryId) {
            selectedCategoryId = saved
            return
        }
        if (selectedCategoryId !in valid) {
            selectedCategoryId = DrawerTabOrder.PERSONAL
        }
    }

    override fun selectCategory(categoryId: String) {
        if (selectedCategoryId == categoryId) return
        selectedCategoryId = categoryId
        if (!GroupStore.setSelectedTab(context, categoryId)) {
            updateAdapterItems()
        }
    }

    /**
     * Moves to the next or previous tab in tab-row order when the user swipes sideways in the
     * drawer. A swipe at either end of the row stays on the current tab.
     */
    fun swipeTab(step: Int): Boolean {
        val next = DrawerTabOrder.swipe(visibleTabIds, selectedCategoryId, step)
        if (!next.changed) return false
        selectCategory(next.tabId)
        return true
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

    private fun keyOf(app: AppInfo): String = app.toComponentKey().toString()

    private fun isWorkUser(app: AppInfo): Boolean = runCatching {
        val userCache = UserCache.INSTANCE.get(context)
        userCache.getUserInfo(app.user).isWork
    }.getOrDefault(false)

    private fun androidCategoryOf(app: AppInfo): String? {
        val pkg = app.targetPackage ?: return null
        if (androidCategoryCache.containsKey(pkg)) return androidCategoryCache[pkg]
        // Read the Android app category from the launcher activity's intent filter, for example
        // android.intent.category.APP_GAMES. Done once per package and kept for this session.
        val value: String? = runCatching {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(pkg)
            val filter = context.packageManager.queryIntentActivities(intent, 0)
                .firstOrNull()?.filter
            filter?.categoriesIterator()?.asSequence()?.firstOrNull { category ->
                category != Intent.CATEGORY_LAUNCHER && category != Intent.CATEGORY_DEFAULT
            }
        }.getOrNull()
        androidCategoryCache[pkg] = value
        return value
    }

    private fun installTimeOf(app: AppInfo): Long {
        val pkg = app.targetPackage ?: return 0L
        return installTimeCache.getOrPut(pkg) {
            runCatching {
                context.packageManager.getPackageInfo(pkg, 0).firstInstallTime
            }.getOrDefault(0L)
        }
    }

    /** One sort setting for the whole drawer: A to Z, most used, recently installed or used. */
    private fun sortedApps(apps: List<AppInfo>): List<AppInfo> {
        val sort = GroupStore.sort(context)
        if (sort == CategorySort.NAME) return apps
        // Slingshot 2.0.33: Custom sort uses the manual order saved in launcher.db.
        if (sort == CategorySort.CUSTOM) {
            return ManualOrderStore.applyOrder(apps, ManualOrderStore.order(context), ::keyOf) { it.title?.toString() ?: "" }
        }
        return AppCategories.sortApps(
            apps = apps,
            sort = sort,
            keyOf = ::keyOf,
            labelOf = { it.title?.toString() ?: "" },
            installTimeOf = ::installTimeOf,
            usageCounts = usageStore.getCounts(),
            lastUsed = usageStore.getLastLaunch(),
        )
    }

    override fun addAppsWithSections(appList: List<AppInfo?>?, startPosition: Int): Int {
        if (appList.isNullOrEmpty()) return startPosition
        filteredList.clear()
        var position = startPosition
        val validApps = appList.mapNotNull { it }
        // 2.0.42: the Work tab is the normal drawer list filtered to work apps.
        val tabApps = if (isWorkList) {
            validApps
        } else {
            DrawerTabOrder.appsForTab(validApps, selectedCategoryId) { isWorkUser(it) }
        }
        if (position == 0 && !hasSearchResults()) {
            position = addUsageRows(tabApps, position)
        }
        val search = hasSearchResults()
        currentOverrides = if (search) emptyMap() else GroupStore.overrides(context)
        val groups = if (search) emptyList() else GroupStore.groups(context)
        val orderedApps = sortedApps(tabApps)
        if (search) {
            val hiddenKeys = emptySet<String>()
            return addAppIcons(orderedApps.filterNot { keyOf(it) in hiddenKeys }, position)
        }
        // 2.0.43: every group (default and custom) uses the same model. Tabs sit at the
        // top level; folders are tiles inside their parent tab.
        val alsoShowInDefault = GroupStore.alsoShowInDefault(context)
        val hiddenKeys = DrawerGroups.hiddenFromMainList(groups, alsoShowInDefault)
        val hiddenCategoryIds = DrawerGroups.hiddenIds(groups)
            .filter { id -> groups.firstOrNull { it.id == id }?.kind == GroupKind.CATEGORY }
            .toSet()
        val mainApps = orderedApps.filterNot {
            keyOf(it) in hiddenKeys ||
                (categoryOf(it) in hiddenCategoryIds && keyOf(it) !in alsoShowInDefault)
        }
        val (existingFolders, categoryApps) = resolveDrawerFolders(mainApps)
        val groupFolders = resolveGroupFolders(groups, orderedApps)
        val entries = buildTabEntries(groups)
        position += addTabRow(entries)
        return addForSelectedTab(
            apps = categoryApps,
            allApps = orderedApps,
            startPosition = position,
            groups = groups,
            existingFolders = existingFolders,
            groupFolders = groupFolders,
            foldersFirst = prefs.drawerFoldersBeforeApps.get(),
        )
    }

    /** Category id for one app using the unified group overrides. */
    private fun categoryOf(app: AppInfo): String {
        val chosen = AppCategories.categoryFor(
            app.targetPackage ?: "",
            androidCategoryOf(app),
            currentOverrides[keyOf(app)],
        )
        return if (chosen in AppCategories.BUILT_IN_ORDER) chosen else AppCategories.OTHER
    }

    /** Folder tiles for folder groups (custom and category groups), with the owning main tab. */
    private fun resolveGroupFolders(
        groups: List<DrawerGroup>,
        orderedApps: List<AppInfo>,
    ): List<OwnedFolder> {
        val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
        val byKey = orderedApps.associateBy { keyOf(it) }
        val firstTab = groups.firstOrNull { it.style == AppGroupStyle.TAB }?.id ?: DrawerTabOrder.PERSONAL
        val customOrder = GroupStore.sort(context) == CategorySort.CUSTOM
        val result = ArrayList<OwnedFolder>()
        groups.filter { it.style == AppGroupStyle.FOLDER }.forEach { group ->
            val resolvedApps = when (group.kind) {
                GroupKind.CUSTOM -> if (customOrder) {
                    group.appKeys.mapNotNull { byKey[it] }
                } else {
                    orderedApps.filter { keyOf(it) in group.appKeys }
                }
                GroupKind.CATEGORY -> orderedApps.filter { categoryOf(it) == group.id }
                else -> emptyList()
            }
            if (resolvedApps.size >= minFolderSize) {
                val folderInfo = FolderInfo().apply {
                    title = GroupStore.label(context, group)
                    resolvedApps.forEach { add(it) }
                }
                result += OwnedFolder(
                    folder = folderInfo,
                    apps = resolvedApps,
                    owner = group.parentId ?: firstTab,
                )
            }
        }
        Log.d(
            "SlingshotTabs",
            "groupFolders firstTab=" + firstTab + " groups=" + groups.filter { it.style == AppGroupStyle.FOLDER }
                .joinToString { it.id + ":" + it.parentId + ":" + it.appKeys.size } +
                " result=" + result.joinToString { it.owner + ":" + it.folder.title },
        )
        return result
    }

    private fun addFolderTiles(folders: List<OwnedFolder>, startPosition: Int): Int {
        var pos = startPosition
        folders.forEach { owned ->
            mAdapterItems.add(AdapterItem.asFolder(owned.folder))
            pos++
        }
        return pos
    }

    /** Launcher folder files resolved to apps in display order, with the owning main tab. */
    private fun resolveDrawerFolders(orderedApps: List<AppInfo>): Pair<List<OwnedFolder>, List<AppInfo>> {
        val pendingFolders = ArrayList<OwnedFolder>()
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
                pendingFolders += OwnedFolder(
                    folder = folderInfo,
                    apps = resolvedApps,
                    owner = DrawerTabOrder.folderOwner(resolvedApps.map { isWorkUser(it) }),
                )
                folderMembers.addAll(resolvedApps)
            }
        }
        val remainingApps = orderedApps.filterNot { app -> folderMembers.contains(app) && prefs.folderApps.get() }
        return pendingFolders to remainingApps
    }

    /** One tab row: every Tab group in the shared group order. */
    private fun buildTabEntries(groups: List<DrawerGroup>): ArrayList<Pair<String, String>> {
        val entries = ArrayList<Pair<String, String>>()
        DrawerGroups.tabGroups(groups, hasWorkTab()).forEach { group ->
            entries.add(group.id to GroupStore.label(context, group))
        }
        return entries
    }

    /** Keeps the selected tab valid, falling back to the Personal tab when it is gone. */
    private fun ensureSelectedTab(entries: List<Pair<String, String>>): String {
        if (entries.any { it.first == selectedCategoryId }) return selectedCategoryId
        selectedCategoryId = DrawerTabOrder.PERSONAL
        return selectedCategoryId
    }

    private fun addTabRow(entries: ArrayList<Pair<String, String>>): Int {
        ensureSelectedTab(entries)
        visibleTabIds = entries.map { it.first }
        mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))
        return 1
    }

    /** Adds the selected tab's folders as tiles and its apps as a grid. */
    private fun addForSelectedTab(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        groups: List<DrawerGroup>,
        existingFolders: List<OwnedFolder>,
        groupFolders: List<OwnedFolder>,
        foldersFirst: Boolean,
    ): Int {
        var position = startPosition
        val selected = selectedCategoryId
        val selectedGroup = groups.firstOrNull { it.id == selected }
        val owned = (existingFolders + groupFolders).filter { it.owner == selected }
        Log.d(
            "SlingshotTabs",
            "addForSelectedTab selected=" + selected + " owned=" + owned.joinToString { it.owner + ":" + it.folder.title } +
                " dirs=" + allApps.size,
        )
        val directApps = when {
            selectedGroup != null && selectedGroup.kind == GroupKind.CUSTOM && selectedGroup.style == AppGroupStyle.TAB -> {
                if (GroupStore.sort(context) == CategorySort.CUSTOM) {
                    val byKey = allApps.associateBy { keyOf(it) }
                    selectedGroup.appKeys.mapNotNull { byKey[it] }
                } else {
                    allApps.filter { keyOf(it) in selectedGroup.appKeys }
                }
            }
            selectedGroup != null && selectedGroup.kind == GroupKind.CATEGORY ->
                allApps.filter { categoryOf(it) == selectedGroup.id }
            else -> apps
        }
        if (foldersFirst) position = addFolderTiles(owned, position)
        position = addAppIcons(directApps, position)
        if (!foldersFirst) position = addFolderTiles(owned, position)
        return position
    }

    private fun addAppIcons(apps: List<AppInfo>, startPosition: Int): Int {
        var position = startPosition
        apps.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            position++
        }
        return position
    }

    private fun addUsageRows(appList: List<AppInfo?>, startPosition: Int): Int {
        var position = startPosition
        val visibleApps = appList.filterNotNull()
        if (visibleApps.isEmpty()) return position
        val keyToApp = visibleApps.associateBy { it.toComponentKey().toString() }
        val visibleKeys = keyToApp.keys

        var mostUsedKeys = emptySet<String>()
        if (prefs.showMostUsedApps.get()) {
            val limit = prefs.mostUsedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val keys = usageStore.getMostUsed(visibleKeys, limit)
            val apps = keys.mapNotNull { keyToApp[it] }
            if (apps.isNotEmpty()) {
                mostUsedKeys = keys.toSet()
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
            // 2.0.42: display-time only. When Most used is shown too, Predicted leaves those
            // apps out and asks for enough ranked candidates to fill the same number of slots.
            val excludedKeys = if (prefs.showMostUsedApps.get()) mostUsedKeys else emptySet()
            val location = if (prefs.usageLocationEnabled.get()) {
                LocationSignal.currentLocation(context)
            } else {
                null
            }
            val items = usageStore.getPredictedItems(
                visibleKeys = visibleKeys,
                limit = limit + excludedKeys.size,
                nowMillis = System.currentTimeMillis(),
                location = location,
            )
            val itemByKey = items.associateBy { it.key }
            val rankedKeys = SlingshotUsage.predictedWithoutOverlap(
                candidates = items.map { it.key },
                excluded = excludedKeys,
                limit = limit,
            )
            val shown = rankedKeys.mapNotNull { key ->
                itemByKey[key]?.let { item -> keyToApp[key]?.let { item to it } }
            }
            val apps = shown.map { it.second }
            if (apps.isNotEmpty()) {
                mAdapterItems.add(
                    SlingshotAllAppsAdapter.SlingshotRowAdapterItem(
                        rowTitle = context.getString(R.string.slingshot_drawer_predicted),
                        apps = apps,
                        actionLabel = context.getString(R.string.slingshot_prediction_data_link),
                        onAction = { SlingshotAllAppsAdapter.openPredictionData(context) },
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
