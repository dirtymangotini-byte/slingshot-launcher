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
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.slingshot.extras.ManualOrderStore
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGrouping
import app.lawnchair.slingshot.categories.DrawerTabStore
import app.lawnchair.slingshot.categories.DrawerTabs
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
    DefaultLifecycleObserver,
    SlingshotAllAppsAdapter.CategoryPager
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

    private val categoryListener: () -> Unit = { onAppsUpdated() }
    private val drawerTabListener: () -> Unit = {
        val tabs = DrawerTabStore.tabs(context)
        if (tabs.isNotEmpty()) {
            selectedCategoryId = DrawerTabs.safeDefault(selectedCategoryId, tabs)
        }
        updateAdapterItems()
    }
    private var selectedCategoryId: String = DrawerTabStore.defaultTabId(context)
    private val installTimeCache = HashMap<String, Long>()
    private val androidCategoryCache = HashMap<String, String?>()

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
            AppCategoryStore.addListener(categoryListener)
            DrawerTabStore.addListener(drawerTabListener)
        }
        observeFolders()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
        if (isMainList) {
            usageStore.removeListener(usageListener)
            usagePrefs.forEach { it.removeListener(usagePrefsListener) }
            AppCategoryStore.removeListener(categoryListener)
            DrawerTabStore.removeListener(drawerTabListener)
        }
    }

    override fun selectCategory(categoryId: String) {
        if (selectedCategoryId == categoryId) return
        selectedCategoryId = categoryId
        updateAdapterItems()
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
        val sort = AppCategoryStore.sort(context)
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

        val validApps = appList.mapNotNull { it }
        val catsEnabled = isMainList && !hasSearchResults() && AppCategoryStore.isEnabled(context)
        val grouping = if (catsEnabled) AppCategoryStore.grouping(context) else DrawerGrouping.FLAT
        val orderedApps = sortedApps(validApps)

        // Slingshot 2.0.35: app groups (folders or tabs) and categories work together. An app in
        // a group that turns off "show in main list" leaves the main list, but still shows in its
        // folder or tab. Categories still filter the main list when they are turned on. 2.0.23
        // let custom tabs replace the whole list, so categories did nothing while a tab existed.
        val groups = if (isMainList && !hasSearchResults()) DrawerTabStore.tabs(context) else emptyList()
        val hiddenKeys = DrawerTabs.hiddenFromMainList(groups)
        val mainApps = orderedApps.filterNot { keyOf(it) in hiddenKeys }
        val tabGroups = groups.filter { it.style == app.lawnchair.slingshot.categories.AppGroupStyle.TAB }
        val groupFolders = resolveGroupFolders(groups, orderedApps)
        val foldersFirst = prefs.drawerFoldersBeforeApps.get()

        if (catsEnabled && grouping != DrawerGrouping.FLAT) {
            val (existingFolders, categoryApps) = resolveDrawerFolders(mainApps)
            val allFolders = existingFolders.map { it.first } + groupFolders
            var pos = position
            if (foldersFirst) {
                pos = addFolderTiles(allFolders, pos)
            }
            pos = when {
                grouping == DrawerGrouping.PAGES ->
                    addCategoryPages(categoryApps, orderedApps, pos, tabGroups)
                tabGroups.isNotEmpty() ->
                    addGroupTabsWithSections(categoryApps, orderedApps, pos, tabGroups)
                else -> addCategorySections(categoryApps, pos)
            }
            if (!foldersFirst) {
                pos = addFolderTiles(allFolders, pos)
            }
            return pos
        }

        // Flat list or categories off: custom groups still work. Tabs filter the list; folder
        // groups show as folder tiles and hide their apps when show-in-main-list is off.
        if (tabGroups.isNotEmpty()) {
            val (existingFolders, remainingApps) = resolveDrawerFolders(mainApps)
            val allFolders = existingFolders.map { it.first } + groupFolders
            return addGroupTabPages(remainingApps, orderedApps, position, tabGroups, allFolders, foldersFirst)
        }

        if (!drawerListDefault) {
            var pos = position
            if (foldersFirst) pos = addFolderTiles(groupFolders, pos)
            val finalCategorizedApps = categorizeAppsWithSystemAndGoogle(mainApps, context)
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
                pos++
            }
            if (!foldersFirst) pos = addFolderTiles(groupFolders, pos)
            return pos
        }

        val (existingFolders, remainingApps) = resolveDrawerFolders(mainApps)
        val allFolders = existingFolders.map { it.first } + groupFolders
        var pos = position
        if (foldersFirst) {
            pos = addFolderTiles(allFolders, pos)
            pos = super.addAppsWithSections(remainingApps, pos)
        } else {
            pos = super.addAppsWithSections(remainingApps, pos)
            pos = addFolderTiles(allFolders, pos)
        }
        return pos
    }

    /** Folder tiles for custom folder groups, using apps in display order. */
    private fun resolveGroupFolders(
        groups: List<app.lawnchair.slingshot.categories.DrawerTab>,
        orderedApps: List<AppInfo>,
    ): List<FolderInfo> {
        val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
        val result = ArrayList<FolderInfo>()
        groups.filter { it.style == app.lawnchair.slingshot.categories.AppGroupStyle.FOLDER }.forEach { group ->
            val resolvedApps = orderedApps.filter { keyOf(it) in group.appKeys }
            if (resolvedApps.size >= minFolderSize) {
                result += FolderInfo().apply {
                    title = group.name
                    resolvedApps.forEach { add(it) }
                }
            }
        }
        return result
    }

    private fun addFolderTiles(folders: List<FolderInfo>, startPosition: Int): Int {
        var pos = startPosition
        folders.forEach { folderInfo ->
            mAdapterItems.add(AdapterItem.asFolder(folderInfo))
            pos++
        }
        return pos
    }

    /** Drawer folders resolved to apps in display order and the apps left outside folders. */
    private fun resolveDrawerFolders(orderedApps: List<AppInfo>): Pair<List<Pair<FolderInfo, List<AppInfo>>>, List<AppInfo>> {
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
        val remainingApps = orderedApps.filterNot { app -> folderMembers.contains(app) && prefs.folderApps.get() }
        return pendingFolders to remainingApps
    }

    private fun addCategorySections(apps: List<AppInfo>, startPosition: Int): Int {
        if (apps.isEmpty()) return startPosition
        var position = startPosition
        val order = AppCategoryStore.order(context)
        val labels = AppCategoryStore.labels(context)
        val sections = AppCategories.groupAppsByCategory(
            apps = apps,
            categoryOrder = order,
            keyOf = ::keyOf,
            packageOf = { it.targetPackage ?: "" },
            androidCategoryOf = ::androidCategoryOf,
            overrides = AppCategoryStore.overrides(context),
        )
        sections.forEach { section ->
            mAdapterItems.add(
                SlingshotAllAppsAdapter.CategoryHeaderAdapterItem(
                    categoryId = section.categoryId,
                    title = labels[section.categoryId] ?: section.categoryId,
                ),
            )
            position++
            section.apps.forEach { app ->
                mAdapterItems.add(AdapterItem.asApp(app))
                position++
            }
        }
        return position
    }

    private fun categoryMap(apps: List<AppInfo>): HashMap<AppInfo, String> {
        val order = AppCategoryStore.order(context)
        val overrides = AppCategoryStore.overrides(context)
        val catOf = HashMap<AppInfo, String>()
        apps.forEach { app ->
            val chosen = AppCategories.categoryFor(
                app.targetPackage ?: "",
                androidCategoryOf(app),
                overrides[keyOf(app)],
            )
            catOf[app] = if (chosen in order) chosen else AppCategories.OTHER
        }
        return catOf
    }

    private fun addGroupTabEntries(
        entries: ArrayList<Pair<String, String>>,
        tabs: List<app.lawnchair.slingshot.categories.DrawerTab>,
    ) {
        tabs.forEach { tab -> entries.add(tab.id to tab.name) }
    }

    /** Group tab apps show all assigned apps, even when they are hidden from the main list. */
    private fun addGroupApps(
        orderedApps: List<AppInfo>,
        tab: app.lawnchair.slingshot.categories.DrawerTab,
        startPosition: Int,
    ): Int {
        var pos = startPosition
        orderedApps.filter { keyOf(it) in tab.appKeys }.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            pos++
        }
        return pos
    }

    private fun addCategoryPages(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<app.lawnchair.slingshot.categories.DrawerTab>,
    ): Int {
        if (apps.isEmpty() && tabs.isEmpty()) return startPosition
        var position = startPosition
        val order = AppCategoryStore.order(context)
        val labels = AppCategoryStore.labels(context)
        val catOf = categoryMap(apps)
        val entries = ArrayList<Pair<String, String>>()
        entries.add(AppCategories.ALL to AppCategoryStore.label(context, AppCategories.ALL))
        order.forEach { id ->
            if (apps.any { catOf[it] == id }) {
                entries.add(id to (labels[id] ?: id))
            }
        }
        addGroupTabEntries(entries, tabs)
        if (entries.none { it.first == selectedCategoryId }) {
            selectedCategoryId = AppCategories.ALL
        }
        mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))
        position++
        val selectedTab = tabs.firstOrNull { it.id == selectedCategoryId }
        if (selectedTab != null) {
            return addGroupApps(allApps, selectedTab, position)
        }
        val shown = if (selectedCategoryId == AppCategories.ALL) {
            apps
        } else {
            apps.filter { catOf[it] == selectedCategoryId }
        }
        shown.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            position++
        }
        return position
    }

    /** Custom tabs above category sections. The All tab shows the category sections. */
    private fun addGroupTabsWithSections(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<app.lawnchair.slingshot.categories.DrawerTab>,
    ): Int {
        var position = startPosition
        val entries = ArrayList<Pair<String, String>>()
        entries.add(DrawerTabs.ALL to context.getString(R.string.slingshot_drawer_tab_all))
        addGroupTabEntries(entries, tabs)
        selectedCategoryId = DrawerTabs.safeDefault(selectedCategoryId, tabs)
        mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))
        position++
        val selectedTab = tabs.firstOrNull { it.id == selectedCategoryId }
        if (selectedTab != null) {
            return addGroupApps(allApps, selectedTab, position)
        }
        return addCategorySections(apps, position)
    }

    /** Group tabs in a flat drawer: All keeps the main list and folder tiles. */
    private fun addGroupTabPages(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<app.lawnchair.slingshot.categories.DrawerTab>,
        folders: List<FolderInfo>,
        foldersFirst: Boolean,
    ): Int {
        var position = startPosition
        val entries = ArrayList<Pair<String, String>>()
        entries.add(DrawerTabs.ALL to context.getString(R.string.slingshot_drawer_tab_all))
        addGroupTabEntries(entries, tabs)
        selectedCategoryId = DrawerTabs.safeDefault(selectedCategoryId, tabs)
        mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))
        position++
        val selectedTab = tabs.firstOrNull { it.id == selectedCategoryId }
        if (selectedTab != null) {
            return addGroupApps(allApps, selectedTab, position)
        }
        if (foldersFirst) position = addFolderTiles(folders, position)
        apps.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            position++
        }
        if (!foldersFirst) position = addFolderTiles(folders, position)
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
            val items = usageStore.getPredictedItems(
                visibleKeys = visibleKeys,
                limit = limit,
                nowMillis = System.currentTimeMillis(),
                location = location,
            )
            val shown = items.mapNotNull { item -> keyToApp[item.key]?.let { item to it } }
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
