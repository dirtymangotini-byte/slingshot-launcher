/*
 * Copyright 2026 Slingshot contributors
 * Based on Lawnchair's NovaBackupConverter (Apache License 2.0).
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
package app.lawnchair.slingshot.nova

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Process
import android.util.Log
import app.lawnchair.DeviceProfileOverrides
import app.lawnchair.data.Converters
import app.lawnchair.data.folder.service.FolderService
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.type.GestureType
import app.lawnchair.theme.color.ColorOption
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.slingshot.effects.SlingshotEffectPrefs
import com.android.launcher3.GridType
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.model.DatabaseHelper
import com.android.launcher3.model.DeviceGridState
import com.android.launcher3.model.ModelDbController
import com.android.launcher3.pm.UserCache
import com.android.launcher3.provider.RestoreDbTask
import com.android.launcher3.shortcuts.ShortcutKey
import com.android.launcher3.shortcuts.ShortcutRequest
import com.android.launcher3.util.ComponentKey
import com.patrykmichalik.opto.core.setBlocking
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Imports a Nova Launcher `.novabackup` file into Slingshot.
 *
 * A `.novabackup` is a ZIP file. Public references describe `nova.db` (SQLite, Launcher3
 * `favorites` schema) and `nova.xml` (Android SharedPreferences XML). Older or synthetic
 * backups may name the database `backup.db` and the preferences file
 * `com.teslacoilsw.launcher_preferences.xml`; both names are accepted.
 */
class NovaBackupConverter(
    private val context: Context,
    private val uri: Uri,
) {

    companion object {
        private const val TAG = "NovaBackupConverter"
        private val NOVA_XML_NAMES = listOf(
            "nova.xml",
            "com.teslacoilsw.launcher_preferences.xml",
            "shared_prefs/com.teslacoilsw.launcher_preferences.xml",
        )
        private val NOVA_DB_NAMES = listOf("nova.db", "backup.db", "databases/nova.db")
        private const val NOVA_TEMP_DIR_PREFIX = "nova_"
        private const val NOVA_WORKSPACE_DB = "nova_workspace.db"
        private const val NOVA_TABLE_FAVORITES = "favorites"
        private const val KEY_FOLDER_ROWS = "pref_folderRows"
    }

    data class NovaBackupInfo(
        val columns: Int?,
        val rows: Int?,
        val hotseatCount: Int?,
        val appCount: Int,
        val widgetCount: Int,
        val folderCount: Int,
        val shortcutCount: Int,
        val deepShortcutCount: Int = 0,
        val skippedNovaOwn: Int = 0,
        val skippedUnknown: Int = 0,
        val skippedDrawerGroup: Int = 0,
        val pageCount: Int = 0,
        val iconPackPackage: String? = null,
        val iconPackLabel: String? = null,
        val mappedNovaShortcuts: Int = 0,
        val swipeActionCount: Int = 0,
        val drawerTabCount: Int = 0,
        val drawerTabAppCount: Int = 0,
        /** Apps Nova hid from the app drawer. */
        val hiddenAppCount: Int = 0,
        /** Human readable list of Nova settings that will be applied. */
        val mapped: List<String> = emptyList(),
        /** Human readable list of Nova settings that are not decoded yet. */
        val notDecoded: List<String> = emptyList(),
    ) {
        /** Kept for compatibility with Lawnchair callers. */
        val hotseatCountOrNull: Int? get() = hotseatCount
    }

    private data class ExtractedBackup(val xmlFile: File?, val dbFile: File?)

    suspend fun parseInfo(): NovaBackupInfo = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "$NOVA_TEMP_DIR_PREFIX${UUID.randomUUID()}")
        tempDir.mkdirs()
        try {
            val extracted = extractFromZip(uri, tempDir, NOVA_XML_NAMES + NOVA_DB_NAMES)
            val dbFile = extracted.dbFile ?: error("Nova backup has no nova.db")
            val prefs = extracted.xmlFile?.inputStream()?.use { NovaPrefsParser.parse(it) }
                ?: NovaPrefs(emptyMap())
            val plan = NovaSettingsMapper.build(prefs)
            val rows = readNovaRows(dbFile)
            val layout = NovaLayoutMapper.map(rows)
            val pages = readScreenCount(dbFile, layout)
            val tabs = readDrawerTabs(dbFile, rows)
            val hiddenApps = readHiddenApps(dbFile)
            val mapped = plan.mapped + buildList {
                if (layout.mappedNovaShortcuts > 0) {
                    add("Nova Settings and Nova Actions shortcuts: ${layout.mappedNovaShortcuts} mapped to Slingshot")
                }
                if (layout.swipeActions.isNotEmpty()) {
                    add("Icon swipe actions: ${layout.swipeActions.size}")
                }
                if (tabs.isNotEmpty()) {
                    add("Drawer tabs and drawer folders: ${tabs.size} folders, ${tabs.sumOf { it.components.size }} apps")
                }
                if (hiddenApps.isNotEmpty()) {
                    add("Hidden apps: ${hiddenApps.size}")
                }
                if (plan.homeEffect != null) {
                    add("Home page effect: ${app.lawnchair.slingshot.effects.SlingshotEffects.homeEffectName(plan.homeEffect)}")
                }
                if (plan.drawerEffect != null) {
                    add("App drawer scroll effect: ${app.lawnchair.slingshot.effects.SlingshotEffects.drawerEffectName(plan.drawerEffect)}")
                }
            }
            val notDecoded = plan.notDecoded

            val iconPack = NovaSettingsMapper.parseIconPack(prefs.string("theme_icon_pack"))

            NovaBackupInfo(
                columns = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_WORKSPACE_COLUMNS }?.second,
                rows = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_WORKSPACE_ROWS }?.second,
                hotseatCount = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_HOTSEAT_COLUMNS }?.second,
                appCount = layout.appCount,
                widgetCount = layout.widgetCount,
                folderCount = layout.folderCount,
                shortcutCount = layout.shortcutCount,
                deepShortcutCount = layout.deepShortcutCount,
                skippedNovaOwn = layout.skippedNovaOwn,
                skippedUnknown = layout.skippedUnknown,
                skippedDrawerGroup = layout.skippedDrawerGroup,
                pageCount = pages,
                iconPackPackage = iconPack,
                iconPackLabel = iconPack?.let { resolveIconPackLabel(it) },
                mappedNovaShortcuts = layout.mappedNovaShortcuts,
                swipeActionCount = layout.swipeActions.size,
                drawerTabCount = tabs.size,
                drawerTabAppCount = tabs.sumOf { it.components.size },
                hiddenAppCount = hiddenApps.size,
                mapped = mapped,
                notDecoded = notDecoded,
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    suspend fun convertAndRestore(info: NovaBackupInfo) = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "$NOVA_TEMP_DIR_PREFIX${UUID.randomUUID()}")
        tempDir.mkdirs()
        try {
            val extracted = extractFromZip(uri, tempDir, NOVA_XML_NAMES + NOVA_DB_NAMES)
            val novaDbFile = extracted.dbFile ?: error("Nova backup has no nova.db")
            val prefs = extracted.xmlFile?.inputStream()?.use { NovaPrefsParser.parse(it) }
                ?: NovaPrefs(emptyMap())
            val plan = NovaSettingsMapper.build(prefs)
            val rows = readNovaRows(novaDbFile)
            val layout = NovaLayoutMapper.map(rows)
            val tabs = readDrawerTabs(novaDbFile, rows)

            val stagedDbFile = File(tempDir, NOVA_WORKSPACE_DB)
            val importedDeepShortcuts = createRestoredDb(layout, stagedDbFile)

            writeGridAndPrefs(info, plan)
            applySwipeActions(layout.swipeActions)
            importDrawerTabs(tabs)
            applyHiddenApps(readHiddenApps(novaDbFile))
            plan.homeEffect?.let { SlingshotEffectPrefs.setHomeEffect(context, it) }
            plan.drawerEffect?.let { SlingshotEffectPrefs.setDrawerEffect(context, it) }

            val restoredDbFile = context.getDatabasePath(LawnchairBackupCompat.RESTORED_DB_FILE_NAME)
            restoredDbFile.parentFile?.mkdirs()
            stagedDbFile.copyTo(restoredDbFile, overwrite = true)

            val dbController = ModelDbController(context)
            RestoreDbTask.performRestore(context, dbController)
            pinImportedDeepShortcuts(importedDeepShortcuts)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun writeGridAndPrefs(info: NovaBackupInfo, plan: NovaSettingsPlan) {
        val columns = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_WORKSPACE_COLUMNS }?.second
            ?: info.columns
        val rows = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_WORKSPACE_ROWS }?.second
            ?: info.rows
        val hotseat = plan.intPrefs.firstOrNull { it.first == NovaSettingsMapper.KEY_HOTSEAT_COLUMNS }?.second
            ?: info.hotseatCount
        if (columns != null && rows != null && hotseat != null) {
            val gridInfo = DeviceProfileOverrides.DBGridInfo(
                numHotseatColumns = hotseat,
                numRows = rows,
                numColumns = columns,
            )
            val gridState = DeviceGridState(
                columns,
                rows,
                hotseat,
                InvariantDeviceProfile.TYPE_PHONE,
                gridInfo.dbFile,
                GridType.GRID_TYPE_ANY,
            )
            gridState.writeToPrefs(context, true)
            gridState.writeToPrefs(context)
            InvariantDeviceProfile.INSTANCE.get(context).dbFile = gridInfo.dbFile
        }

        val legacy = PreferenceManager.getInstance(context)
        legacy.sp.edit().apply {
            plan.intPrefs.forEach { (key, value) -> putInt(key, value) }
            plan.stringPrefs.forEach { (key, value) -> putString(key, value) }
            plan.boolPrefs.forEach { (key, value) -> putBoolean(key, value) }
        }.commit()

        val prefs2 = PreferenceManager2.getInstance(context)
        plan.gesturePrefs.forEach { (key, json) ->
            val config = GestureHandlerConfig.fromString(json)
            when (key) {
                NovaSettingsMapper.GESTURE_DOUBLE_TAP -> prefs2.doubleTapGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_SWIPE_UP -> prefs2.swipeUpGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_SWIPE_DOWN -> prefs2.swipeDownGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_TWO_FINGER_UP -> prefs2.twoFingerSwipeUpGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_TWO_FINGER_DOWN -> prefs2.twoFingerSwipeDownGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_HOME_PRESS -> prefs2.homePressGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_BACK_PRESS -> prefs2.backPressGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_PINCH_IN -> prefs2.pinchInGestureHandler.setBlocking(config)
                NovaSettingsMapper.GESTURE_PINCH_OUT -> prefs2.pinchOutGestureHandler.setBlocking(config)
            }
        }
        plan.dataStoreBools.forEach { (key, value) ->
            when (key) {
                NovaSettingsMapper.KEY_SHOW_SCROLLBAR -> prefs2.showScrollbar.setBlocking(value)
                "show_icon_labels_on_home_screen" -> prefs2.showIconLabelsOnHomeScreen.setBlocking(value)
                "show_icon_labels_in_drawer" -> prefs2.showIconLabelsInDrawer.setBlocking(value)
                "hide_app_drawer_search_bar" -> prefs2.hideAppDrawerSearchBar.setBlocking(value)
            }
        }
        plan.dataStoreFloats.forEach { (key, value) ->
            when (key) {
                "home_icon_size_factor" -> prefs2.homeIconSizeFactor.setBlocking(value)
                "home_icon_label_size_factor" -> prefs2.homeIconLabelSizeFactor.setBlocking(value)
                "drawer_icon_size_factor" -> prefs2.drawerIconSizeFactor.setBlocking(value)
                "drawer_icon_label_size_factor" -> prefs2.drawerIconLabelSizeFactor.setBlocking(value)
                "home_icon_label_folder_size_factor" -> prefs2.homeIconLabelFolderSizeFactor.setBlocking(value)
                "workspace_padding_horizontal" -> prefs2.workspacePaddingHorizontalFactor.setBlocking(value)
            }
        }
        plan.dataStoreStrings.forEach { (key, value) ->
            if (key == "app_drawer_bg_color") {
                runCatching { prefs2.appDrawerBackgroundColor.setBlocking(ColorOption.fromString(value)) }
                    .onFailure { Log.w(TAG, "Failed to apply Nova drawer background", it) }
            }
        }
        runCatching {
            plan.dataStoreInts.firstOrNull { it.first == "drawer_columns" }?.let { (_, cols) ->
                val gridOption = InvariantDeviceProfile.INSTANCE.get(context).closestProfile
                if (gridOption != null) prefs2.drawerColumns.set(cols, gridOption)
            }
        }.onFailure { Log.w(TAG, "Failed to apply Nova drawer grid", it) }

        // Nova folder style: grid, background colour and opacity.
        plan.folderRows?.let { rows -> legacy.sp.edit().putInt(KEY_FOLDER_ROWS, rows).commit() }
        runCatching {
            if (plan.folderCols != null) {
                val gridOption = InvariantDeviceProfile.INSTANCE.get(context).closestProfile
                if (gridOption != null) prefs2.folderColumns.set(plan.folderCols, gridOption)
            }
            plan.folderBackgroundOpacity?.let { prefs2.folderBackgroundOpacity.setBlocking(it) }
            plan.folderBackgroundColor?.let { color ->
                prefs2.folderColor.setBlocking(ColorOption.CustomColor(color))
            }
        }.onFailure { Log.w(TAG, "Failed to apply Nova folder style", it) }
    }

    /** Applies Nova per-icon swipe actions (swipe up / swipe down) to Slingshot's icon gestures. */
    private suspend fun applySwipeActions(actions: List<NovaSwipeAction>) {
        if (actions.isEmpty()) return
        val prefs2 = PreferenceManager2.getInstance(context)
        val user = Process.myUserHandle()
        for (action in actions) {
            val componentName = ComponentName.unflattenFromString(action.component) ?: continue
            val key = ComponentKey(componentName, user)
            action.upHandler?.let { json ->
                GestureHandlerConfig.fromString(json)?.let { config ->
                    runCatching { prefs2.setGestureForApp(key, GestureType.SWIPE_UP, config) }
                        .onFailure { Log.w(TAG, "Failed to set swipe up action for ${action.component}", it) }
                }
            }
            action.downHandler?.let { json ->
                GestureHandlerConfig.fromString(json)?.let { config ->
                    runCatching { prefs2.setGestureForApp(key, GestureType.SWIPE_DOWN, config) }
                        .onFailure { Log.w(TAG, "Failed to set swipe down action for ${action.component}", it) }
                }
            }
        }
    }

    /** Applies Nova hidden apps (appgroups rows with groupId -1) to Slingshot's hidden apps. */
    private suspend fun applyHiddenApps(hiddenComponents: List<String>) {
        if (hiddenComponents.isEmpty()) return
        val prefs2 = PreferenceManager2.getInstance(context)
        val user = Process.myUserHandle()
        val keys = hiddenComponents.mapNotNull { flattened ->
            val cn = ComponentName.unflattenFromString(flattened) ?: return@mapNotNull null
            ComponentKey(cn, user).toString()
        }.toSet()
        if (keys.isEmpty()) return
        runCatching {
            val current = prefs2.hiddenApps.firstCached()
            prefs2.hiddenApps.setBlocking(current + keys)
        }.onFailure { Log.w(TAG, "Failed to apply Nova hidden apps", it) }
    }

    /** Reads Nova hidden apps: `appgroups` rows with `groupId = -1`. */
    private fun readHiddenApps(dbFile: File): List<String> {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use { src ->
            val tables = HashSet<String>()
            src.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }
            if ("appgroups" !in tables) return@use emptyList()
            val out = ArrayList<String>()
            src.rawQuery("SELECT component FROM appgroups WHERE groupId = -1", null).use { c ->
                while (c.moveToNext()) {
                    if (c.isNull(0)) continue
                    NovaLayoutMapper.normalizeComponent(c.getString(0))?.let { out += it }
                }
            }
            out.distinct()
        }
    }

    /** Creates Slingshot drawer folders from Nova drawer tabs and drawer folders. */
    private suspend fun importDrawerTabs(tabs: List<NovaDrawerTab>) {
        if (tabs.isEmpty()) return
        val service = FolderService.INSTANCE.get(context)
        val user = Process.myUserHandle()
        val converters = Converters()
        for (tab in tabs) {
            val keys = tab.components.mapNotNull { flattened ->
                val cn = ComponentName.unflattenFromString(flattened) ?: return@mapNotNull null
                converters.fromComponentKey(ComponentKey(cn, user))
            }
            if (keys.isEmpty()) continue
            runCatching { service.importFolder(tab.title, keys) }
                .onFailure { Log.w(TAG, "Failed to import drawer folder ${tab.title}", it) }
        }
    }

    /**
     * Reads Nova drawer tabs and drawer folders. Groups come from `drawer_groups`. Members come
     * from `appgroups` rows and from favorites rows that sit in a drawer group container
     * (`container = -200 - groupId`).
     */
    private fun readDrawerTabs(dbFile: File, rows: List<NovaFavoriteRow>): List<NovaDrawerTab> {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use dbUse@{ src ->
            val tables = HashSet<String>()
            src.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }
            if ("drawer_groups" !in tables) return@dbUse emptyList()
            val groups = ArrayList<NovaDrawerGroupRow>()
            src.rawQuery("SELECT * FROM drawer_groups", null).use { c ->
                val idIdx = c.getColumnIndex("_id")
                val titleIdx = c.getColumnIndex("title")
                val typeIdx = c.getColumnIndex("groupType")
                val hideIdx = c.getColumnIndex("hideApps")
                val flagsIdx = c.getColumnIndex("flags")
                if (idIdx < 0) return@dbUse emptyList()
                while (c.moveToNext()) {
                    groups += NovaDrawerGroupRow(
                        id = c.getInt(idIdx),
                        title = if (titleIdx >= 0 && !c.isNull(titleIdx)) c.getString(titleIdx) else "",
                        groupType = if (typeIdx >= 0 && !c.isNull(typeIdx)) c.getString(typeIdx) else "",
                        hideApps = hideIdx >= 0 && !c.isNull(hideIdx) && c.getInt(hideIdx) != 0,
                        flags = if (flagsIdx >= 0 && !c.isNull(flagsIdx)) c.getInt(flagsIdx) else 0,
                    )
                }
            }
            val members = HashMap<Int, MutableList<String>>()
            if ("appgroups" in tables) {
                src.rawQuery("SELECT * FROM appgroups", null).use { c ->
                    val groupIdx = c.getColumnIndex("groupId")
                    val compIdx = c.getColumnIndex("component")
                    if (groupIdx >= 0 && compIdx >= 0) {
                        while (c.moveToNext()) {
                            if (c.isNull(groupIdx) || c.isNull(compIdx)) continue
                            members.getOrPut(c.getInt(groupIdx)) { ArrayList() } += c.getString(compIdx)
                        }
                    }
                }
            }
            for (row in rows) {
                if (row.container <= -200) {
                    val groupId = -200 - row.container
                    NovaLayoutMapper.componentFromIntent(row.intent)?.let { component ->
                        members.getOrPut(groupId) { ArrayList() } += component
                    }
                }
            }
            return@dbUse NovaLayoutMapper.mapDrawerTabs(groups, members)
        }
    }

    private fun resolveIconPackLabel(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    private fun extractFromZip(uri: Uri, destDir: File, fileNames: List<String>): ExtractedBackup {
        var xmlFile: File? = null
        var dbFile: File? = null
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("Unable to open backup URI")
        val destCanonical = destDir.canonicalPath
        pfd.use {
            FileInputStream(it.fileDescriptor).use { fis ->
                ZipInputStream(fis).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory && name in fileNames) {
                            val outFile = File(destDir, name.replace('/', '_'))
                            require(outFile.canonicalPath.startsWith(destCanonical + File.separator)) {
                                "Zip entry outside target dir: $name"
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                            when {
                                name.endsWith(".xml") && xmlFile == null -> xmlFile = outFile
                                name.endsWith(".db") && dbFile == null -> dbFile = outFile
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
            }
        }
        return ExtractedBackup(xmlFile, dbFile)
    }

    private fun readNovaRows(dbFile: File): List<NovaFavoriteRow> {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use { src ->
            val rows = ArrayList<NovaFavoriteRow>()
            src.rawQuery("SELECT * FROM $NOVA_TABLE_FAVORITES", null).use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val titleIdx = cursor.getColumnIndex("title")
                val intentIdx = cursor.getColumnIndex("intent")
                val containerIdx = cursor.getColumnIndex("container")
                val screenIdx = cursor.getColumnIndex("screen")
                val cellXIdx = cursor.getColumnIndex("cellX")
                val cellYIdx = cursor.getColumnIndex("cellY")
                val spanXIdx = cursor.getColumnIndex("spanX")
                val spanYIdx = cursor.getColumnIndex("spanY")
                val itemTypeIdx = cursor.getColumnIndex("itemType")
                val providerIdx = cursor.getColumnIndex("appWidgetProvider")
                val iconIdx = cursor.getColumnIndex("icon")
                val appWidgetIdIdx = cursor.getColumnIndex("appWidgetId")
                val profileIdx = cursor.getColumnIndex("profileId")
                val rankIdx = cursor.getColumnIndex("rank")
                val optionsIdx = cursor.getColumnIndex("options")
                val flingUpIdx = cursor.getColumnIndex("flingUpIntent")
                val flingDownIdx = cursor.getColumnIndex("flingDownIntent")
                while (cursor.moveToNext()) {
                    if (containerIdx < 0 || itemTypeIdx < 0 || idIdx < 0) break
                    if (cursor.isNull(containerIdx) || cursor.isNull(itemTypeIdx)) continue
                    rows += NovaFavoriteRow(
                        id = cursor.getInt(idIdx),
                        title = if (titleIdx >= 0 && !cursor.isNull(titleIdx)) cursor.getString(titleIdx) else null,
                        intent = if (intentIdx >= 0 && !cursor.isNull(intentIdx)) cursor.getString(intentIdx) else null,
                        container = cursor.getInt(containerIdx),
                        screen = if (screenIdx >= 0 && !cursor.isNull(screenIdx)) cursor.getInt(screenIdx) else 0,
                        cellX = if (cellXIdx >= 0 && !cursor.isNull(cellXIdx)) cursor.getDouble(cellXIdx) else 0.0,
                        cellY = if (cellYIdx >= 0 && !cursor.isNull(cellYIdx)) cursor.getDouble(cellYIdx) else 0.0,
                        spanX = if (spanXIdx >= 0 && !cursor.isNull(spanXIdx)) cursor.getDouble(spanXIdx) else 1.0,
                        spanY = if (spanYIdx >= 0 && !cursor.isNull(spanYIdx)) cursor.getDouble(spanYIdx) else 1.0,
                        itemType = cursor.getInt(itemTypeIdx),
                        appWidgetProvider = if (providerIdx >= 0 && !cursor.isNull(providerIdx)) cursor.getString(providerIdx) else null,
                        icon = if (iconIdx >= 0 && !cursor.isNull(iconIdx)) cursor.getBlob(iconIdx) else null,
                        appWidgetId = if (appWidgetIdIdx >= 0 && !cursor.isNull(appWidgetIdIdx)) cursor.getInt(appWidgetIdIdx) else -1,
                        profileId = if (profileIdx >= 0 && !cursor.isNull(profileIdx)) cursor.getLong(profileIdx) else -1L,
                        rank = if (rankIdx >= 0 && !cursor.isNull(rankIdx)) cursor.getInt(rankIdx) else 0,
                        options = if (optionsIdx >= 0 && !cursor.isNull(optionsIdx)) cursor.getInt(optionsIdx) else 0,
                        flingUpIntent = if (flingUpIdx >= 0 && !cursor.isNull(flingUpIdx)) cursor.getString(flingUpIdx) else null,
                        flingDownIntent = if (flingDownIdx >= 0 && !cursor.isNull(flingDownIdx)) cursor.getString(flingDownIdx) else null,
                    )
                }
            }
            rows
        }
    }

    private fun readScreenCount(dbFile: File, layout: NovaLayoutResult): Int {
        val screens = layout.rows.filter { it.container == Favorites.CONTAINER_DESKTOP }.map { it.screen }.toSet()
        val maxScreen = (screens.maxOrNull() ?: -1) + 1
        return maxOf(maxScreen, 1)
    }

    private fun createRestoredDb(
        layout: NovaLayoutResult,
        targetDbFile: File,
    ): Map<String, Set<String>> {
        val profileId = UserCache.INSTANCE.get(context)
            .getSerialNumberForUser(Process.myUserHandle())
        val importedDeepShortcuts = mutableMapOf<String, MutableSet<String>>()

        val targetDb = SQLiteDatabase.openOrCreateDatabase(targetDbFile, null)
        targetDb.use { db ->
            db.version = DatabaseHelper.SCHEMA_VERSION
            Favorites.addTableToDb(db, profileId, false)
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                for (row in layout.rows) {
                    var intent = NovaLayoutMapper.applyPackage(row.intent, context.packageName)
                    if (row.deepShortcutPackage != null && row.deepShortcutId != null) {
                        importedDeepShortcuts.getOrPut(row.deepShortcutPackage) { mutableSetOf() }
                            .add(row.deepShortcutId)
                        intent = ShortcutKey.makeIntent(row.deepShortcutId, row.deepShortcutPackage).toUri(0)
                    }
                    db.execSQL(
                        """INSERT INTO favorites (
                            _id, title, intent, container, screen, cellX, cellY,
                            spanX, spanY, itemType, appWidgetId, icon,
                            appWidgetProvider, modified, restored, profileId,
                            rank, options, appWidgetSource
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, -1, ?, ?, ?, 0, ?, ?, 0, -1)""",
                        arrayOf(
                            row.id,
                            row.title,
                            intent,
                            row.container,
                            row.screen,
                            row.cellX,
                            row.cellY,
                            row.spanX,
                            row.spanY,
                            row.itemType,
                            row.icon,
                            row.appWidgetProvider,
                            now,
                            profileId,
                            row.rank,
                        ),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        return importedDeepShortcuts.mapValues { (_, ids) -> ids.toSet() }
    }

    private fun pinImportedDeepShortcuts(importedDeepShortcuts: Map<String, Set<String>>) {
        if (importedDeepShortcuts.isEmpty()) return
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return
        val user = Process.myUserHandle()
        importedDeepShortcuts.forEach { (packageName, shortcutIds) ->
            val pinnedShortcutIds = linkedSetOf<String>()
            val currentPinned = ShortcutRequest(context, user)
                .forPackage(packageName)
                .query(ShortcutRequest.PINNED or LauncherApps.ShortcutQuery.FLAG_GET_KEY_FIELDS_ONLY)
            if (currentPinned.wasSuccess()) currentPinned.mapTo(pinnedShortcutIds) { it.id }
            pinnedShortcutIds.addAll(shortcutIds)
            try {
                launcherApps.pinShortcuts(packageName, pinnedShortcutIds.toList(), user)
            } catch (e: SecurityException) {
                Log.w(TAG, "Failed to pin imported deep shortcuts for $packageName", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Failed to pin imported deep shortcuts for $packageName", e)
            }
        }
    }
}

/** Small indirection so this package does not depend on Lawnchair's backup package internals. */
internal object LawnchairBackupCompat {
    const val RESTORED_DB_FILE_NAME = "restored.db"
}
