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
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGrouping
import app.lawnchair.slingshot.categories.DrawerTab
import app.lawnchair.slingshot.categories.DrawerTabOrder
import app.lawnchair.slingshot.categories.DrawerTabOrderStore
import app.lawnchair.slingshot.categories.DrawerTabStore
import app.lawnchair.slingshot.categories.DrawerTabs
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

    private val categoryListener: () -> Unit = { onAppsUpdated() }
    private val drawerTabListener: () -> Unit = {
        syncSelectedTab()
        updateAdapterItems()
    }
    private val tabOrderListener: () -> Unit = {
        syncSelectedTab()
        updateAdapterItems()
    }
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
            AppCategoryStore.addListener(categoryListener)
            DrawerTabStore.addListener(drawerTabListener)
            DrawerTabOrderStore.addListener(tabOrderListener)
        }
        observeFolders()
    }

    /** Called by the app drawer container so the tab row can switch the Personal/Work page. */
    fun setDrawerHost(host: DrawerTabHost?) {
        drawerHost = host
    }

    override fun onDestroy(owner: LifecycleOwner) {
        context.deviceProfile.inv.removeOnChangeListener(this)
        if (isMainList || isWorkList) {
            usageStore.removeListener(usageListener)
            usagePrefs.forEach { it.removeListener(usagePrefsListener) }
            AppCategoryStore.removeListener(categoryListener)
            DrawerTabStore.removeListener(drawerTabListener)
            DrawerTabOrderStore.removeListener(tabOrderListener)
        }
    }

    /** True when the shared tab row shows the Work main tab. */
    private fun hasWorkTab(): Boolean =
        if (isWorkList) true else drawerHost?.hasWorkTab() ?: DrawerTabOrderStore.hasWorkTab(context)

    private fun validTabIds(): Set<String> {
        val ids = HashSet<String>()
        ids.add(DrawerTabOrder.PERSONAL)
        if (hasWorkTab()) ids.add(DrawerTabOrder.WORK)
        ids.add(AppCategories.ALL)
        ids.addAll(AppCategoryStore.order(context))
        DrawerTabStore.tabs(context)
            .filter { it.style == AppGroupStyle.TAB }
            .forEach { ids.add(it.id) }
        return ids
    }

    private fun initialSelectedTab(): String {
        val valid = validTabIds()
        DrawerTabOrderStore.selectedTab(context)?.let { saved ->
            if (saved in valid) return saved
        }
        val defaultTab = DrawerTabStore.defaultTabId(context)
        if (defaultTab != DrawerTabs.ALL && defaultTab in valid) return defaultTab
        return DrawerTabOrder.PERSONAL
    }

    private fun syncSelectedTab() {
        val valid = validTabIds()
        val saved = DrawerTabOrderStore.selectedTab(context)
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
        drawerHost?.showDrawerTab(categoryId)
        if (!DrawerTabOrderStore.setSelectedTab(context, categoryId)) {
            updateAdapterItems()
        }
    }

    /** Moves to the tab next to the selected tab when the user swipes sideways in the drawer. */
    fun swipeTab(step: Int): Boolean {
        val target = DrawerTabOrder.adjacent(visibleTabIds, selectedCategoryId, step) ?: return false
        selectCategory(target)
        return true
    }

    /** Page to show when the drawer opens: the Work page when the Work tab is remembered. */
    fun getStartDrawerPage(hasPager: Boolean): Int =
        if (hasPager && selectedCategoryId == DrawerTabOrder.WORK) 1 else 0

    /** Keeps the remembered tab in step when the user swipes between the Personal and Work pages. */
    fun onProfilePageChanged(isWorkPage: Boolean, hasPager: Boolean) {
        if (!hasPager) return
        val target = when {
            isWorkPage -> DrawerTabOrder.WORK
            selectedCategoryId == DrawerTabOrder.WORK -> DrawerTabOrder.PERSONAL
            else -> return
        }
        if (selectedCategoryId == target) return
        selectedCategoryId = target
        if (!DrawerTabOrderStore.setSelectedTab(context, target)) {
            updateAdapterItems()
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

        // Private space apps keep the stock list. The Work page uses the shared drawer tabs.
        if (isWorkOrPrivateSpace(appList) && !isWorkList) return super.addAppsWithSections(appList, position)

        // Slingshot: most used and predicted rows sit above the drawer tab row.
        // appList is already filtered for hidden apps and this is the main drawer tab only.
        if (position == 0 && !hasSearchResults()) {
            position = addUsageRows(appList, position)
        }

        val validApps = appList.mapNotNull { it }
        val catsEnabled = !hasSearchResults() && AppCategoryStore.isEnabled(context)
        val grouping = if (catsEnabled) AppCategoryStore.grouping(context) else DrawerGrouping.FLAT
        val orderedApps = sortedApps(validApps)

        // Slingshot 2.0.39: app groups (folders or tabs) and categories share one tab row.
        val groups = if (!hasSearchResults()) DrawerTabStore.tabs(context) else emptyList()
        val hiddenKeys = DrawerTabs.hiddenFromMainList(groups)
        val mainApps = orderedApps.filterNot { keyOf(it) in hiddenKeys }
        val tabGroups = groups.filter { it.style == AppGroupStyle.TAB }
        val foldersFirst = prefs.drawerFoldersBeforeApps.get()

        if (catsEnabled && grouping != DrawerGrouping.FLAT) {
            val (_, categoryApps) = resolveDrawerFolders(mainApps)
            val pos = position
            return when {
                grouping == DrawerGrouping.PAGES ->
                    addCategoryPages(categoryApps, orderedApps, pos, tabGroups)
                tabGroups.isNotEmpty() ->
                    addGroupTabsWithSections(categoryApps, orderedApps, pos, tabGroups)
                else -> addCategorySections(categoryApps, pos)
            }
        }

        // Flat list or categories off: the same tab row filters the list.
        val (_, remainingApps) = resolveDrawerFolders(mainApps)
        return addGroupTabPages(
            apps = remainingApps,
            allApps = orderedApps,
            startPosition = position,
            tabs = tabGroups,
            foldersFirst = foldersFirst,
            autoFolders = !drawerListDefault,
        )
    }

    /** Folder tiles for custom folder groups, with the main tab that owns each folder. */
    private fun resolveGroupFolders(
        groups: List<DrawerTab>,
        orderedApps: List<AppInfo>,
    ): List<OwnedFolder> {
        val minFolderSize = if (prefs.hideSingleAppFolders.get()) 2 else 1
        val result = ArrayList<OwnedFolder>()
        groups.filter { it.style == AppGroupStyle.FOLDER }.forEach { group ->
            val resolvedApps = orderedApps.filter { keyOf(it) in group.appKeys }
            if (resolvedApps.size >= minFolderSize) {
                val folderInfo = FolderInfo().apply {
                    title = group.name
                    resolvedApps.forEach { add(it) }
                }
                result += OwnedFolder(
                    folder = folderInfo,
                    apps = resolvedApps,
                    owner = DrawerTabOrder.folderOwner(resolvedApps.map { isWorkUser(it) }),
                )
            }
        }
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

    /** Drawer folders resolved to apps in display order, with the tab that owns each folder. */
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

    /** Adds the category headers and each category's apps (sections grouping). */
    private fun addCategorySectionItems(apps: List<AppInfo>, startPosition: Int): Int {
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
        tabs: List<DrawerTab>,
    ) {
        tabs.forEach { tab -> entries.add(tab.id to tab.name) }
    }

    /** Group tab apps show all assigned apps, even when they are hidden from the main list. */
    private fun addGroupApps(
        orderedApps: List<AppInfo>,
        tab: DrawerTab,
        startPosition: Int,
    ): Int {
        var pos = startPosition
        orderedApps.filter { keyOf(it) in tab.appKeys }.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            pos++
        }
        return pos
    }

    /** One tab row: main tabs (Personal, Work and app groups) and category tabs in the shared order. */
    private fun buildTabEntries(
        categoryIds: List<String>?,
        tabs: List<DrawerTab>,
    ): ArrayList<Pair<String, String>> {
        val labels = AppCategoryStore.labels(context)
        val entries = ArrayList<Pair<String, String>>()
        entries.add(DrawerTabOrder.PERSONAL to context.getString(R.string.all_apps_personal_tab))
        if (hasWorkTab()) {
            entries.add(DrawerTabOrder.WORK to context.getString(R.string.all_apps_work_tab))
        }
        entries.add(AppCategories.ALL to AppCategoryStore.label(context, AppCategories.ALL))
        if (categoryIds != null) {
            AppCategoryStore.order(context).forEach { id ->
                if (id in categoryIds) entries.add(id to (labels[id] ?: id))
            }
        }
        addGroupTabEntries(entries, tabs)
        val fullOrder = DrawerTabOrderStore.order(context, hasWork = hasWorkTab(), groupTabs = tabs)
        val result = ArrayList<Pair<String, String>>()
        fullOrder.forEach { id ->
            val found = entries.firstOrNull { it.first == id }
            if (found != null) result.add(found)
        }
        entries.forEach { entry ->
            if (result.none { it.first == entry.first }) result.add(entry)
        }
        return result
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

    /** Adds the selected tab's folders (only inside Personal or Work) and apps. */
    private fun addForSelectedTab(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<DrawerTab>,
        existingFolders: List<OwnedFolder>,
        groupFolders: List<OwnedFolder>,
        foldersFirst: Boolean,
        sections: Boolean = false,
    ): Int {
        var position = startPosition
        val selectedGroup = tabs.firstOrNull { it.id == selectedCategoryId }
        if (selectedGroup != null) {
            return addGroupApps(allApps, selectedGroup, position)
        }
        val selected = selectedCategoryId
        if (selected == DrawerTabOrder.PERSONAL || selected == DrawerTabOrder.WORK) {
            val owned = (existingFolders + groupFolders).filter { it.owner == selected }
            if (foldersFirst) position = addFolderTiles(owned, position)
            position = if (sections) addCategorySectionItems(apps, position) else addAppIcons(apps, position)
            if (!foldersFirst) position = addFolderTiles(owned, position)
            return position
        }
        if (selected == AppCategories.ALL) {
            return if (sections) addCategorySectionItems(apps, position) else addAppIcons(apps, position)
        }
        val catOf = categoryMap(apps)
        return addAppIcons(apps.filter { catOf[it] == selected }, position)
    }

    private fun addAppIcons(apps: List<AppInfo>, startPosition: Int): Int {
        var position = startPosition
        apps.forEach { app ->
            mAdapterItems.add(AdapterItem.asApp(app))
            position++
        }
        return position
    }

    /** Pages grouping: one category (or All apps) at a time in the shared tab row. */
    private fun addCategoryPages(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<DrawerTab>,
    ): Int {
        if (apps.isEmpty() && tabs.isEmpty()) return startPosition
        var position = startPosition
        val order = AppCategoryStore.order(context)
        val catOf = categoryMap(apps)
        val categoryIds = order.filter { id -> apps.any { catOf[it] == id } }
        val entries = buildTabEntries(categoryIds, tabs)
        position += addTabRow(entries)
        val (existingFolders, categoryApps) = resolveDrawerFolders(apps)
        val groupFolders = resolveGroupFolders(DrawerTabStore.tabs(context), allApps)
        return addForSelectedTab(
            apps = categoryApps,
            allApps = allApps,
            startPosition = position,
            tabs = tabs,
            existingFolders = existingFolders,
            groupFolders = groupFolders,
            foldersFirst = prefs.drawerFoldersBeforeApps.get(),
        )
    }

    /** Sections grouping with app group tabs in the same shared tab row. */
    private fun addGroupTabsWithSections(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<DrawerTab>,
    ): Int {
        var position = startPosition
        val entries = buildTabEntries(null, tabs)
        position += addTabRow(entries)
        val (existingFolders, sectionApps) = resolveDrawerFolders(apps)
        val groupFolders = resolveGroupFolders(DrawerTabStore.tabs(context), allApps)
        return addForSelectedTab(
            apps = sectionApps,
            allApps = allApps,
            startPosition = position,
            tabs = tabs,
            existingFolders = existingFolders,
            groupFolders = groupFolders,
            foldersFirst = prefs.drawerFoldersBeforeApps.get(),
            sections = true,
        )
    }

    /** Sections grouping without app group tabs: the shared tab row still filters the drawer. */
    private fun addCategorySections(apps: List<AppInfo>, startPosition: Int): Int {
        var position = startPosition
        val tabs = emptyList<DrawerTab>()
        val entries = buildTabEntries(null, tabs)
        position += addTabRow(entries)
        val (existingFolders, sectionApps) = resolveDrawerFolders(apps)
        val groupFolders = resolveGroupFolders(DrawerTabStore.tabs(context), apps)
        return addForSelectedTab(
            apps = sectionApps,
            allApps = apps,
            startPosition = position,
            tabs = tabs,
            existingFolders = existingFolders,
            groupFolders = groupFolders,
            foldersFirst = prefs.drawerFoldersBeforeApps.get(),
            sections = true,
        )
    }

    /** Flat drawer: the shared tab row filters the list and folders stay inside Personal or Work. */
    private fun addGroupTabPages(
        apps: List<AppInfo>,
        allApps: List<AppInfo>,
        startPosition: Int,
        tabs: List<DrawerTab>,
        foldersFirst: Boolean,
        autoFolders: Boolean,
    ): Int {
        var position = startPosition
        val entries = buildTabEntries(null, tabs)
        position += addTabRow(entries)
        val groups = DrawerTabStore.tabs(context)
        val (existingFolders, flatApps) = resolveDrawerFolders(apps)
        val groupFolders = resolveGroupFolders(groups, allApps)
        val selected = selectedCategoryId
        if (autoFolders && !isWorkList && selected == DrawerTabOrder.PERSONAL) {
            // Old app-folder drawer layout: the automatic category folders sit inside Personal.
            if (foldersFirst) position = addFolderTiles(groupFolders, position)
            val finalCategorizedApps = categorizeAppsWithSystemAndGoogle(flatApps, context)
            finalCategorizedApps.forEach { (category, categoryApps) ->
                if (categoryApps.size == 1) {
                    mAdapterItems.add(AdapterItem.asApp(categoryApps.first()))
                } else {
                    val folderInfo = FolderInfo().apply {
                        title = category
                        categoryApps.forEach { add(it) }
                    }
                    mAdapterItems.add(AdapterItem.asFolder(folderInfo))
                }
                position++
            }
            if (!foldersFirst) position = addFolderTiles(groupFolders, position)
            return position
        }
        return addForSelectedTab(
            apps = flatApps,
            allApps = allApps,
            startPosition = position,
            tabs = tabs,
            existingFolders = existingFolders,
            groupFolders = groupFolders,
            foldersFirst = foldersFirst,
        )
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
