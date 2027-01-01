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
import android.os.Build
import android.os.Process
import android.provider.OpenableColumns
import android.util.Log
import app.lawnchair.DeviceProfileOverrides
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.type.GestureType
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.slingshot.backup.ZipBudget
import app.lawnchair.slingshot.backup.ZipSafety
import app.lawnchair.slingshot.categories.DrawerGroups
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.slingshot.effects.SlingshotEffectPrefs
import app.lawnchair.theme.color.ColorOption
import com.android.launcher3.BuildConfig
import com.android.launcher3.GridType
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherPrefs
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
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Imports a Nova Launcher `.novabackup` file into Slingshot.
 *
 * A `.novabackup` is a ZIP file. Nova 8 writes `backup.db` and
 * `shared_prefs/com.teslacoilsw.launcher_preferences.xml`; Nova 8.9 writes `nova.db`, `nova.xml`
 * and a consent-only `com.teslacoilsw.launcher_preferences.xml`; Nova 9 and backup editors can
 * write `launcher.db`. The database uses the Launcher3 `favorites` schema.
 *
 * Every run writes a [NovaImportLog] that holds the backup structure and settings only. A failure
 * never throws out of [parseInfo] or [convertAndRestore]: it returns a message and the log, and
 * leaves the existing setup untouched.
 */
class NovaBackupConverter(
    private val context: Context,
    private val uri: Uri,
) {

    companion object {
        private const val TAG = "NovaBackupConverter"
        private const val NOVA_TEMP_DIR_PREFIX = "nova_"
        private const val NOVA_WORKSPACE_DB = "nova_workspace.db"
        private const val NOVA_BACKUP_FILE = "backup.novabackup"
        private const val NOVA_TABLE_FAVORITES = "favorites"
        private const val MAX_BACKUP_BYTES = 256L * 1024 * 1024
        private const val KEY_FOLDER_ROWS = "pref_folderRows"

        /** Columns the importer reads; any other `favorites` column is reported as not mapped. */
        private val MAPPED_FAVORITES_COLUMNS = setOf(
            "_id", "title", "intent", "container", "screen", "cellX", "cellY", "spanX", "spanY",
            "itemType", "appWidgetId", "appWidgetProvider", "icon", "modified", "restored",
            "profileId", "rank", "options", "appWidgetSource", "flingUpIntent", "flingDownIntent",
        )

        private val OPTIONAL_FAVORITE_COLUMNS = listOf(
            "title", "intent", "screen", "cellX", "cellY", "spanX", "spanY", "appWidgetProvider",
            "icon", "appWidgetId", "profileId", "rank", "options", "flingUpIntent", "flingDownIntent",
        )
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

    /** Result of reading and checking a backup. Exactly one of [info] and [error] is set. */
    data class ParseResult(val info: NovaBackupInfo?, val error: String?, val log: String)

    /** Result of restoring a prepared backup. [log] always holds the full import log. */
    data class RestoreResult(val success: Boolean, val error: String?, val log: String)

    private class NovaImportFailure(message: String) : Exception(message)

    private data class Prepared(
        val prefs: NovaPrefs,
        val plan: NovaSettingsPlan,
        val layout: NovaLayoutResult,
        val tabs: List<NovaDrawerTab>,
        val hiddenApps: List<String>,
        val pages: Int,
    )

    private val log = NovaImportLog()
    private var tempDir: File? = null
    private var prepared: Prepared? = null

    /** Deletes temporary files. Safe to call at any time. */
    fun cleanup() {
        runCatching { tempDir?.deleteRecursively() }
        tempDir = null
        prepared = null
    }

    /**
     * Reads the backup, builds the summary for the import screen and returns the import log.
     * Never throws: a bad or unreadable file comes back as [ParseResult.error] plus the log.
     */
    suspend fun parseInfo(): ParseResult = withContext(Dispatchers.IO) {
        cleanup()
        log.clear()
        logHeader()
        try {
            val p = prepare()
            prepared = p
            val info = buildInfo(p)
            log.section("Result")
            log.step("Backup can be imported")
            ParseResult(info = info, error = null, log = log.text())
        } catch (t: Throwable) {
            recordFailure("Import", t)
            cleanup()
            ParseResult(info = null, error = t.message ?: describe(t), log = log.text())
        }
    }

    /**
     * Converts the prepared backup and makes it the launcher layout. Never throws: on any failure
     * the grid preferences and database files touched so far are put back, and the result carries
     * the reason and the full import log.
     */
    suspend fun convertAndRestore(info: NovaBackupInfo): RestoreResult = withContext(Dispatchers.IO) {
        log.section("5. Restore")
        var oldGrid: DeviceGridState? = null
        var oldIdpDbFile: String? = null
        var gridChanged = false
        var dbBackup: DbBackup? = null
        var restoredDbFile: File? = null
        try {
            val p = prepared ?: prepare().also { prepared = it }
            val dir = tempDir ?: error("Temporary directory is missing")
            val stagedDbFile = File(dir, NOVA_WORKSPACE_DB)
            val importedDeepShortcuts = createRestoredDb(p.layout, stagedDbFile)
            log.step("Built launcher database: ${p.layout.rows.size} items, ${importedDeepShortcuts.size} deep shortcut packages")
            checkRestoredDb(stagedDbFile, p.layout.rows.size)

            val idp = InvariantDeviceProfile.INSTANCE.get(context)
            oldGrid = DeviceGridState(context)
            oldIdpDbFile = idp.dbFile
            writeGridState(info, p.plan)
            gridChanged = true

            val prefs = LauncherPrefs.get(context)
            val targetName = prefs.get(LauncherPrefs.DB_FILE).ifEmpty { idp.dbFile }
            val targetDbFile = context.getDatabasePath(targetName)
            log.step("Target launcher database: $targetName")
            dbBackup = DbBackup.capture(targetDbFile, File(dir, "olddb"), log)

            restoredDbFile = context.getDatabasePath(LawnchairBackupCompat.RESTORED_DB_FILE_NAME)
            restoredDbFile.parentFile?.mkdirs()
            stagedDbFile.copyTo(restoredDbFile, overwrite = true)
            log.step("Staged ${restoredDbFile.name} (${restoredDbFile.length()} bytes)")

            val restored = try {
                RestoreDbTask.performRestore(context, ModelDbController(context))
            } catch (t: Throwable) {
                log.exception("RestoreDbTask", t)
                false
            }
            log.step("RestoreDbTask.performRestore: $restored")
            if (!restored) {
                fail(
                    "RestoreDbTask",
                    "The launcher could not verify the imported database (RestoreDbTask returned false). " +
                        "The previous setup was kept.",
                )
            }
            verifyActiveDb(targetDbFile, p.layout.rows.size)

            // Layout is in place: from here on a failed setting is logged and skipped, not fatal.
            log.section("6. Apply settings")
            applySettings(p.plan)
            applySwipeActions(p.layout.swipeActions)
            importDrawerTabs(p.tabs)
            applyHiddenApps(p.hiddenApps)
            runCatching { p.plan.homeEffect?.let { SlingshotEffectPrefs.setHomeEffect(context, it) } }
                .onFailure { log.warning("Could not apply home effect: ${describe(it)}") }
            runCatching { p.plan.drawerEffect?.let { SlingshotEffectPrefs.setDrawerEffect(context, it) } }
                .onFailure { log.warning("Could not apply drawer effect: ${describe(it)}") }
            pinImportedDeepShortcuts(importedDeepShortcuts)

            log.section("Result")
            log.step("Import finished: layout and settings restored")
            RestoreResult(success = true, error = null, log = log.text())
        } catch (t: Throwable) {
            recordFailure("Restore", t)
            if (gridChanged && oldGrid != null) {
                runCatching {
                    writeGridStateToPrefs(oldGrid)
                    InvariantDeviceProfile.INSTANCE.get(context).dbFile = oldIdpDbFile ?: ""
                }.onSuccess { log.step("Previous grid settings restored") }
                    .onFailure { log.warning("Could not restore previous grid settings: ${describe(it)}") }
            }
            dbBackup?.restore(log)
            restoredDbFile?.takeIf { it.exists() && it.name == LawnchairBackupCompat.RESTORED_DB_FILE_NAME }
                ?.let { runCatching { it.delete() } }
            RestoreResult(success = false, error = t.message ?: describe(t), log = log.text())
        } finally {
            cleanup()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Logging helpers
    // ---------------------------------------------------------------------------------------------

    private fun logHeader() {
        log.line("Slingshot Nova import log")
        log.step("App ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        log.step("Launcher database schema ${DatabaseHelper.SCHEMA_VERSION}")
        log.step("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        log.step("Time ${String.format(Locale.US, "%tF %tT %tZ", Date(), Date(), Date())}")
    }

    private fun describe(t: Throwable): String = "${t.javaClass.simpleName}: ${t.message ?: "no message"}"

    /** Logs the failure once and throws it as a [NovaImportFailure] carrying the user message. */
    private fun fail(stage: String, message: String, cause: Throwable? = null): Nothing {
        log.failure(stage, message)
        if (cause != null) log.exception(stage, cause)
        throw NovaImportFailure(message)
    }

    /** Logs a caught failure unless [fail] already logged it. */
    private fun recordFailure(stage: String, t: Throwable) {
        if (t is NovaImportFailure) {
            if (t.message.isNullOrBlank()) log.failure(stage, "Import failed")
            return
        }
        val message = "Import failed: ${describe(t)}"
        log.failure(stage, message)
        log.exception(stage, t)
    }

    // ---------------------------------------------------------------------------------------------
    // Reading the backup
    // ---------------------------------------------------------------------------------------------

    private fun prepare(): Prepared {
        log.section("1. Open backup file")
        val dir = File(context.cacheDir, "$NOVA_TEMP_DIR_PREFIX${UUID.randomUUID()}").apply { mkdirs() }
        tempDir = dir
        val file = File(dir, NOVA_BACKUP_FILE)
        copyUriToFile(uri, file)

        val first = NovaBackupArchive.readFirstBytes(file)
        val kind = NovaBackupArchive.detectKind(first)
        log.step("First bytes: ${NovaImportLog.hex(first)}")
        log.step("File type: ${NovaBackupArchive.kindLabel(kind)}")
        if (NovaBackupArchive.isEncryptedLocalHeader(first)) {
            fail(
                "Archive",
                "The file is an encrypted ZIP archive. Nova backups are not encrypted; pick the .novabackup file again.",
            )
        }

        var dbFile: File? = null
        var prefsFile: File? = null
        when (kind) {
            NovaBackupKind.ZIP -> {
                log.section("2. Read archive")
                val entries = try {
                    NovaBackupArchive.listEntries(file)
                } catch (t: Throwable) {
                    fail("Archive", "Could not read the ZIP archive: ${describe(t)}. The file may be damaged.", t)
                }
                log.step("Entries: ${entries.size}")
                entries.forEach {
                    log.entry(it.name, it.size, it.compressedSize, it.method, it.encrypted, it.directory)
                }
                val selection = NovaBackupArchive.select(entries)
                selection.notes.forEach { log.step(it) }
                log.step("Database entry: ${selection.dbEntry ?: "(none)"}")
                log.step("Preferences entry: ${selection.prefsEntry ?: "(none)"}")
                val unused = entries.filter {
                    !it.directory && it.name != selection.dbEntry && it.name != selection.prefsEntry
                }.map { it.name }
                if (unused.isNotEmpty()) log.step("Other entries not used: ${unused.joinToString(", ")}")
                if (selection.dbEntry == null) {
                    fail(
                        "Archive",
                        "No Nova database found in the archive. Expected nova.db, launcher.db, backup.db or " +
                            "another .db entry.",
                    )
                }
                val archiveBudget = ZipBudget(MAX_BACKUP_BYTES)
                val dbEntry = entries.first { it.name == selection.dbEntry }
                checkEntry(dbEntry)
                dbFile = try {
                    NovaBackupArchive.extract(file, dbEntry.name, dir, archiveBudget)
                } catch (t: Throwable) {
                    fail(
                        "Archive",
                        "Could not extract \"${dbEntry.name}\": ${describe(t)}. The entry may be encrypted or damaged.",
                        t,
                    )
                }
                log.step("Extracted ${dbEntry.name} (${dbFile.length()} bytes)")
                val prefsName = selection.prefsEntry
                if (prefsName != null) {
                    val prefsEntry = entries.first { it.name == prefsName }
                    checkEntry(prefsEntry)
                    prefsFile = try {
                        NovaBackupArchive.extract(file, prefsEntry.name, dir, archiveBudget)
                    } catch (t: Throwable) {
                        fail(
                            "Archive",
                            "Could not extract \"${prefsEntry.name}\": ${describe(t)}. The entry may be encrypted or damaged.",
                            t,
                        )
                    }
                    log.step("Extracted ${prefsEntry.name} (${prefsFile.length()} bytes)")
                }
            }

            NovaBackupKind.SQLITE -> {
                log.step("No ZIP archive: the picked file is a raw SQLite database. Using it as the layout database.")
                dbFile = file
            }

            NovaBackupKind.XML -> fail(
                "Open file",
                "The picked file is an XML file (nova.xml), not a .novabackup archive. Pick the .novabackup file that Nova saved.",
            )

            NovaBackupKind.EMPTY -> fail("Open file", "The picked file is empty.")

            NovaBackupKind.UNKNOWN -> fail(
                "Open file",
                "The picked file is not a Nova backup: it is not a ZIP archive and not a SQLite database. " +
                    "Pick the .novabackup file that Nova saved.",
            )
        }
        val layoutDbFile = dbFile ?: fail("Database", "No database file was found in the backup.")

        log.section("3. Read preferences")
        val prefs: NovaPrefs = if (prefsFile != null) {
            try {
                prefsFile.inputStream().use { NovaPrefsParser.parse(it) }.also {
                    log.step("Parsed ${prefsFile.name}: ${it.size} settings")
                }
            } catch (t: Throwable) {
                log.warning(
                    "Could not parse ${prefsFile.name}: ${describe(t)}. Nova settings will not be applied; " +
                        "the layout can still import.",
                )
                log.exception("Preferences", t)
                NovaPrefs(emptyMap())
            }
        } else {
            log.step("No preferences file found; Nova settings are not available (layout only)")
            NovaPrefs(emptyMap())
        }
        val plan = NovaSettingsMapper.build(prefs)
        logSettings(plan)

        log.section("4. Read database")
        log.step("Opening ${layoutDbFile.name} (${layoutDbFile.length()} bytes)")
        val db = try {
            SQLiteDatabase.openDatabase(layoutDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (t: Throwable) {
            fail("Database", "The Nova database could not be opened: ${describe(t)}. The file may be damaged.", t)
        }
        val layout: NovaLayoutResult
        val tabs: List<NovaDrawerTab>
        val hiddenApps: List<String>
        val pages: Int
        db.use { src ->
            val inspector = AndroidNovaDbInspector(src)
            log.database(inspector, mapOf(NOVA_TABLE_FAVORITES to MAPPED_FAVORITES_COLUMNS))
            val tables = inspector.tableNames()
            val favoritesTable = pickFavoritesTable(tables, inspector)
            if (favoritesTable == null) {
                fail(
                    "Database",
                    "The database has no favorites table with container and itemType columns, so it is not " +
                        "a Nova layout database. Tables: ${tables.joinToString(", ")}",
                )
            }
            log.step("Favorites table: $favoritesTable")
            val rows = readNovaRows(src, favoritesTable)
            layout = NovaLayoutMapper.map(rows)
            log.step(
                "Layout: apps ${layout.appCount}, shortcuts ${layout.shortcutCount}, " +
                    "deep shortcuts ${layout.deepShortcutCount}, folders ${layout.folderCount}, " +
                    "widgets ${layout.widgetCount}, swipe actions ${layout.swipeActions.size}, " +
                    "Nova shortcuts mapped ${layout.mappedNovaShortcuts}",
            )
            if (layout.skippedNovaOwn > 0) {
                log.step("Skipped Nova-only shortcuts without a Slingshot match: ${layout.skippedNovaOwn}")
            }
            if (layout.skippedUnknown > 0) {
                log.step("Skipped unknown or unreadable items: ${layout.skippedUnknown}")
            }
            if (layout.skippedDrawerGroup > 0) {
                log.step("Skipped drawer group items (not home screen items): ${layout.skippedDrawerGroup}")
            }
            pages = readScreenCount(layout)
            tabs = readDrawerTabs(src, tables, rows)
            hiddenApps = readHiddenApps(src, tables)
            log.step("Home pages: $pages, drawer tabs/folders: ${tabs.size}, hidden apps: ${hiddenApps.size}")
        }
        return Prepared(
            prefs = prefs,
            plan = plan,
            layout = layout,
            tabs = tabs,
            hiddenApps = hiddenApps,
            pages = pages,
        )
    }

    private fun checkEntry(entry: NovaArchiveEntry) {
        if (entry.encrypted) {
            fail(
                "Archive",
                "The entry \"${entry.name}\" is encrypted (ZIP encryption flag). Nova backups are not encrypted.",
            )
        }
        if (entry.method != "STORED" && entry.method != "DEFLATED") {
            fail(
                "Archive",
                "The entry \"${entry.name}\" uses compression \"${entry.method}\", which is not supported. " +
                    "Nova backups use stored or deflated entries.",
            )
        }
    }

    private fun logSettings(plan: NovaSettingsPlan) {
        val decoded = plan.keyAudit.count { it.status == "decoded" }
        val unmapped = plan.keyAudit.count { it.status == "unmapped" }
        val skipped = plan.keyAudit.count { it.status == "skipped" }
        log.step("Setting keys: $decoded decoded, $unmapped unmapped, $skipped skipped")
        for (a in plan.keyAudit) {
            val value = NovaImportLog.shortValue(a.rawValue)
            when (a.status) {
                "decoded" -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> decoded")
                "skipped" -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> skipped (${a.note ?: "not needed"})")
                else -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> unmapped (${a.note ?: "unknown Nova setting"})")
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        if (!fromProvider.isNullOrBlank()) return fromProvider
        val segment = uri.lastPathSegment?.substringAfterLast('/')
        return if (segment.isNullOrBlank()) "(unknown name)" else segment
    }

    private fun copyUriToFile(uri: Uri, dest: File) {
        log.step("URI scheme: ${uri.scheme}, authority: ${uri.authority}")
        log.step("Name: ${displayName(uri)}")
        var via = "ContentResolver.openInputStream"
        val streamed = runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("openInputStream returned null")
            input.use { src ->
                dest.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = src.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BACKUP_BYTES) error("Backup is larger than ${MAX_BACKUP_BYTES / (1024 * 1024)} MB")
                        out.write(buffer, 0, read)
                    }
                }
            }
        }.onFailure {
            log.warning("openInputStream failed: ${describe(it)}")
        }.isSuccess
        if (!streamed) {
            via = "openFileDescriptor"
            try {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("openFileDescriptor returned null")
                pfd.use { descriptor ->
                    FileInputStream(descriptor.fileDescriptor).use { input ->
                        dest.outputStream().use { output ->
                            ZipSafety.copyLimited(input, output, MAX_BACKUP_BYTES, ZipBudget(MAX_BACKUP_BYTES))
                        }
                    }
                }
            } catch (t: Throwable) {
                fail(
                    "Open file",
                    "The picked file could not be read (${describe(t)}). Pick the .novabackup file again " +
                        "from the file picker.",
                    t,
                )
            }
        }
        if (dest.length() == 0L) fail("Open file", "The picked file is empty.")
        log.step("Read via: $via")
        log.step("Size: ${dest.length()} bytes")
    }

    private fun pickFavoritesTable(tables: List<String>, inspector: NovaDbInspector): String? {
        if (NOVA_TABLE_FAVORITES in tables) {
            val columns = inspector.columns(NOVA_TABLE_FAVORITES).map { it.name }.toSet()
            if ("container" in columns && "itemType" in columns) return NOVA_TABLE_FAVORITES
        }
        for (table in tables) {
            val columns = inspector.columns(table).map { it.name }.toSet()
            if ("container" in columns && "itemType" in columns) return table
        }
        return null
    }

    private fun readNovaRows(db: SQLiteDatabase, table: String): List<NovaFavoriteRow> {
        val rows = ArrayList<NovaFavoriteRow>()
        var skippedRows = 0
        val quoted = "\"${table.replace("\"", "\"\"")}\""
        db.rawQuery("SELECT * FROM $quoted", null).use { cursor ->
            val idIdx = cursor.getColumnIndex("_id")
            val itemTypeIdx = cursor.getColumnIndex("itemType")
            val containerIdx = cursor.getColumnIndex("container")
            val titleIdx = cursor.getColumnIndex("title")
            val intentIdx = cursor.getColumnIndex("intent")
            val screenIdx = cursor.getColumnIndex("screen")
            val cellXIdx = cursor.getColumnIndex("cellX")
            val cellYIdx = cursor.getColumnIndex("cellY")
            val spanXIdx = cursor.getColumnIndex("spanX")
            val spanYIdx = cursor.getColumnIndex("spanY")
            val providerIdx = cursor.getColumnIndex("appWidgetProvider")
            val iconIdx = cursor.getColumnIndex("icon")
            val appWidgetIdIdx = cursor.getColumnIndex("appWidgetId")
            val profileIdx = cursor.getColumnIndex("profileId")
            val rankIdx = cursor.getColumnIndex("rank")
            val optionsIdx = cursor.getColumnIndex("options")
            val flingUpIdx = cursor.getColumnIndex("flingUpIntent")
            val flingDownIdx = cursor.getColumnIndex("flingDownIntent")
            if (containerIdx < 0 || itemTypeIdx < 0 || idIdx < 0) {
                log.warning("Table \"$table\" has no _id, container or itemType column; no layout items read")
                return emptyList()
            }
            val missing = OPTIONAL_FAVORITE_COLUMNS.filter { cursor.getColumnIndex(it) < 0 }
            if (missing.isNotEmpty()) {
                log.step("Columns missing in \"$table\" (defaults used): ${missing.joinToString(", ")}")
            }
            while (cursor.moveToNext()) {
                if (cursor.isNull(containerIdx) || cursor.isNull(itemTypeIdx)) {
                    skippedRows++
                    continue
                }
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
        log.step("Rows read from \"$table\": ${rows.size}" + if (skippedRows > 0) ", empty sentinel rows skipped: $skippedRows" else "")
        return rows
    }

    private fun buildInfo(p: Prepared): NovaBackupInfo {
        val plan = p.plan
        val layout = p.layout
        val mapped = plan.mapped + buildList {
            if (layout.mappedNovaShortcuts > 0) {
                add("Nova Settings and Nova Actions shortcuts: ${layout.mappedNovaShortcuts} mapped to Slingshot")
            }
            if (layout.swipeActions.isNotEmpty()) {
                add("Icon swipe actions: ${layout.swipeActions.size}")
            }
            if (p.tabs.isNotEmpty()) {
                add("Drawer tabs and drawer folders: ${p.tabs.size} folders, ${p.tabs.sumOf { it.components.size }} apps")
            }
            if (p.hiddenApps.isNotEmpty()) {
                add("Hidden apps: ${p.hiddenApps.size}")
            }
            if (plan.homeEffect != null) {
                add("Home page effect: ${app.lawnchair.slingshot.effects.SlingshotEffects.homeEffectName(plan.homeEffect)}")
            }
            if (plan.drawerEffect != null) {
                add("App drawer scroll effect: ${app.lawnchair.slingshot.effects.SlingshotEffects.drawerEffectName(plan.drawerEffect)}")
            }
        }
        val iconPack = NovaSettingsMapper.parseIconPack(p.prefs.string("theme_icon_pack"))

        return NovaBackupInfo(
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
            pageCount = p.pages,
            iconPackPackage = iconPack,
            iconPackLabel = iconPack?.let { resolveIconPackLabel(it) },
            mappedNovaShortcuts = layout.mappedNovaShortcuts,
            swipeActionCount = layout.swipeActions.size,
            drawerTabCount = p.tabs.size,
            drawerTabAppCount = p.tabs.sumOf { it.components.size },
            hiddenAppCount = p.hiddenApps.size,
            mapped = mapped,
            notDecoded = plan.notDecoded,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Applying the backup
    // ---------------------------------------------------------------------------------------------

    private fun checkRestoredDb(stagedDbFile: File, expectedRows: Int) {
        if (!stagedDbFile.exists()) fail("Restore", "The converted launcher database was not created.")
        val count = try {
            SQLiteDatabase.openDatabase(stagedDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT COUNT(*) FROM favorites", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else -1
                }
            }
        } catch (t: Throwable) {
            fail("Restore", "The converted launcher database could not be opened: ${describe(t)}", t)
        }
        if (count != expectedRows) {
            fail("Restore", "The converted launcher database has $count items, expected $expectedRows.")
        }
        log.step("Converted launcher database checked: $count items")
    }

    private fun verifyActiveDb(targetDbFile: File, expectedRows: Int) {
        if (!targetDbFile.exists()) {
            fail("Restore", "The restored launcher database file was not installed at ${targetDbFile.name}.")
        }
        val count = try {
            SQLiteDatabase.openDatabase(targetDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT COUNT(*) FROM favorites", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else -1
                }
            }
        } catch (t: Throwable) {
            fail("Restore", "The restored launcher database could not be verified: ${describe(t)}", t)
        }
        if (count != expectedRows) {
            fail("Restore", "The restored launcher database has $count items, expected $expectedRows.")
        }
        log.step("Restored launcher database verified: $count items")
    }

    /** Snapshots the launcher database file and its SQLite side files so a failure can put them back. */
    private class DbBackup(
        private val target: File,
        private val saved: List<Pair<File, File>>,
        private val existedBefore: Boolean,
    ) {
        fun restore(log: NovaImportLog) {
            runCatching {
                listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                    File(target.path + suffix).delete()
                }
                saved.forEach { (copy, original) ->
                    original.parentFile?.mkdirs()
                    copy.copyTo(original, overwrite = true)
                }
                if (!existedBefore) target.delete()
            }.onSuccess {
                log.step("Previous launcher database files restored (${saved.size} files, existed=$existedBefore)")
            }.onFailure {
                log.warning("Could not restore the previous launcher database: ${it.javaClass.simpleName}: ${it.message}")
            }
        }

        companion object {
            fun capture(target: File, backupDir: File, log: NovaImportLog): DbBackup {
                val existed = target.exists()
                val saved = ArrayList<Pair<File, File>>()
                val suffixes = listOf("", "-wal", "-shm", "-journal")
                if (existed) {
                    backupDir.mkdirs()
                    for (suffix in suffixes) {
                        val source = File(target.path + suffix)
                        if (!source.exists()) continue
                        val copy = File(backupDir, source.name)
                        runCatching { source.copyTo(copy, overwrite = true) }
                            .onSuccess { saved += copy to source }
                            .onFailure { log.warning("Could not back up ${source.name}: ${it.javaClass.simpleName}") }
                    }
                }
                log.step(
                    "Previous launcher database ${target.name}: " +
                        if (existed) "backed up ${saved.size} file(s) for rollback" else "not present (new file)",
                )
                // A stale side file from an older database must not be applied to the restored one.
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    val side = File(target.path + suffix)
                    if (side.exists() && runCatching { side.delete() }.getOrDefault(false)) {
                        log.step("Removed stale ${side.name}")
                    }
                }
                return DbBackup(target, saved, existed)
            }
        }
    }

    private fun writeGridState(info: NovaBackupInfo, plan: NovaSettingsPlan) {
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
            writeGridStateToPrefs(gridState)
            InvariantDeviceProfile.INSTANCE.get(context).dbFile = gridInfo.dbFile
            log.step("Grid ${columns}x$rows, dock $hotseat -> ${gridInfo.dbFile}")
        } else {
            log.step("Grid size not in the backup; the current grid is kept")
        }
    }

    private fun writeGridStateToPrefs(state: DeviceGridState) {
        state.writeToPrefs(context, true)
        LauncherPrefs.get(context).putSync(
            LauncherPrefs.DB_FILE to state.dbFile,
            LauncherPrefs.GRID_TYPE to state.gridType,
        )
    }

    private suspend fun applySettings(plan: NovaSettingsPlan) {
        val legacy = PreferenceManager.getInstance(context)
        runCatching {
            legacy.sp.edit().apply {
                plan.intPrefs.forEach { (key, value) -> putInt(key, value) }
                plan.stringPrefs.forEach { (key, value) -> putString(key, value) }
                plan.boolPrefs.forEach { (key, value) -> putBoolean(key, value) }
            }.commit()
        }.onSuccess {
            log.step("Applied legacy settings: ${plan.intPrefs.size} ints, ${plan.stringPrefs.size} strings, ${plan.boolPrefs.size} booleans")
        }.onFailure {
            log.warning("Could not apply legacy settings: ${describe(it)}")
        }

        val prefs2 = PreferenceManager2.getInstance(context)
        var gesturesApplied = 0
        plan.gesturePrefs.forEach { (key, json) ->
            runCatching {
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
                gesturesApplied++
            }.onFailure { log.warning("Could not apply gesture \"$key\": ${describe(it)}") }
        }
        log.step("Applied gestures: $gesturesApplied of ${plan.gesturePrefs.size}")

        var dataStoreApplied = 0
        plan.dataStoreBools.forEach { (key, value) ->
            runCatching {
                when (key) {
                    NovaSettingsMapper.KEY_SHOW_SCROLLBAR -> prefs2.showScrollbar.setBlocking(value)
                    "show_icon_labels_on_home_screen" -> prefs2.showIconLabelsOnHomeScreen.setBlocking(value)
                    "show_icon_labels_in_drawer" -> prefs2.showIconLabelsInDrawer.setBlocking(value)
                    "hide_app_drawer_search_bar" -> prefs2.hideAppDrawerSearchBar.setBlocking(value)
                }
                dataStoreApplied++
            }.onFailure { log.warning("Could not apply boolean \"$key\": ${describe(it)}") }
        }
        plan.dataStoreFloats.forEach { (key, value) ->
            runCatching {
                when (key) {
                    "home_icon_size_factor" -> prefs2.homeIconSizeFactor.setBlocking(value)
                    "home_icon_label_size_factor" -> prefs2.homeIconLabelSizeFactor.setBlocking(value)
                    "drawer_icon_size_factor" -> prefs2.drawerIconSizeFactor.setBlocking(value)
                    "drawer_icon_label_size_factor" -> prefs2.drawerIconLabelSizeFactor.setBlocking(value)
                    "home_icon_label_folder_size_factor" -> prefs2.homeIconLabelFolderSizeFactor.setBlocking(value)
                    "workspace_padding_horizontal" -> prefs2.workspacePaddingHorizontalFactor.setBlocking(value)
                }
                dataStoreApplied++
            }.onFailure { log.warning("Could not apply float \"$key\": ${describe(it)}") }
        }
        plan.dataStoreStrings.forEach { (key, value) ->
            if (key == "app_drawer_bg_color") {
                runCatching { prefs2.appDrawerBackgroundColor.setBlocking(ColorOption.fromString(value)) }
                    .onSuccess { dataStoreApplied++ }
                    .onFailure { log.warning("Could not apply drawer background: ${describe(it)}") }
            }
        }
        runCatching {
            plan.dataStoreInts.firstOrNull { it.first == "drawer_columns" }?.let { (_, cols) ->
                val gridOption = InvariantDeviceProfile.INSTANCE.get(context).closestProfile
                if (gridOption != null) prefs2.drawerColumns.set(cols, gridOption)
                dataStoreApplied++
            }
        }.onFailure { log.warning("Could not apply drawer grid: ${describe(it)}") }
        log.step("Applied DataStore settings: $dataStoreApplied")

        // Nova folder style: grid, background colour and opacity.
        runCatching {
            plan.folderRows?.let { rows -> legacy.sp.edit().putInt(KEY_FOLDER_ROWS, rows).commit() }
            if (plan.folderCols != null) {
                val gridOption = InvariantDeviceProfile.INSTANCE.get(context).closestProfile
                if (gridOption != null) prefs2.folderColumns.set(plan.folderCols, gridOption)
            }
            plan.folderBackgroundOpacity?.let { prefs2.folderBackgroundOpacity.setBlocking(it) }
            plan.folderBackgroundColor?.takeIf { it != 0 }?.let { color ->
                prefs2.folderColor.setBlocking(ColorOption.CustomColor(color))
            }
        }.onSuccess {
            log.step("Applied folder style: ${plan.folderStyle ?: "(none)"}")
        }.onFailure { log.warning("Could not apply folder style: ${describe(it)}") }
    }

    /** Applies Nova per-icon swipe actions (swipe up / swipe down) to Slingshot's icon gestures. */
    private suspend fun applySwipeActions(actions: List<NovaSwipeAction>) {
        if (actions.isEmpty()) return
        val prefs2 = PreferenceManager2.getInstance(context)
        val user = Process.myUserHandle()
        var applied = 0
        for (action in actions) {
            val componentName = ComponentName.unflattenFromString(action.component) ?: continue
            val key = ComponentKey(componentName, user)
            action.upHandler?.let { json ->
                GestureHandlerConfig.fromString(json)?.let { config ->
                    runCatching { prefs2.setGestureForApp(key, GestureType.SWIPE_UP, config) }
                        .onSuccess { applied++ }
                        .onFailure { log.warning("Could not set swipe up action for ${action.component}: ${describe(it)}") }
                }
            }
            action.downHandler?.let { json ->
                GestureHandlerConfig.fromString(json)?.let { config ->
                    runCatching { prefs2.setGestureForApp(key, GestureType.SWIPE_DOWN, config) }
                        .onSuccess { applied++ }
                        .onFailure { log.warning("Could not set swipe down action for ${action.component}: ${describe(it)}") }
                }
            }
        }
        log.step("Applied icon swipe actions: $applied")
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
        }.onSuccess {
            log.step("Applied hidden apps: ${keys.size}")
        }.onFailure { log.warning("Could not apply hidden apps: ${describe(it)}") }
    }

    /** Reads Nova hidden apps: `appgroups` rows with `groupId = -1`. */
    private fun readHiddenApps(db: SQLiteDatabase, tables: List<String>): List<String> {
        if ("appgroups" !in tables) return emptyList()
        val out = ArrayList<String>()
        db.rawQuery("SELECT component FROM appgroups WHERE groupId = -1", null).use { c ->
            while (c.moveToNext()) {
                if (c.isNull(0)) continue
                NovaLayoutMapper.normalizeComponent(c.getString(0))?.let { out += it }
            }
        }
        return out.distinct()
    }

    /**
     * Imports Nova drawer tabs and drawer folders into Slingshot's unified tab and folder
     * layout. Existing groups with the same name are reused, so a second import is safe.
     */
    private suspend fun importDrawerTabs(tabs: List<NovaDrawerTab>) {
        if (tabs.isEmpty()) return
        val user = Process.myUserHandle()
        val imported = ArrayList<DrawerGroups.ImportedGroup>()
        for (tab in tabs) {
            val keys = tab.components.mapNotNull { flattened ->
                val cn = ComponentName.unflattenFromString(flattened) ?: return@mapNotNull null
                ComponentKey(cn, user).toString()
            }.distinct()
            if (keys.isEmpty()) continue
            imported += DrawerGroups.ImportedGroup(
                name = tab.title,
                folder = tab.groupType.equals("FOLDER_APP_GROUP", ignoreCase = true),
                appKeys = keys,
            )
        }
        if (imported.isEmpty()) {
            log.step("Imported drawer tabs and folders: 0 of ${tabs.size}")
            return
        }
        runCatching { GroupStore.importGroups(context, imported) }
            .onSuccess {
                log.step("Imported drawer tabs and folders: ${imported.size} of ${tabs.size}")
            }
            .onFailure {
                log.warning("Could not import drawer tabs and folders: ${describe(it)}")
            }
    }

    /**
     * Reads Nova drawer tabs and drawer folders. Groups come from `drawer_groups`. Members come
     * from `appgroups` rows and from favorites rows that sit in a drawer group container
     * (`container = -200 - groupId`).
     */
    private fun readDrawerTabs(
        db: SQLiteDatabase,
        tables: List<String>,
        rows: List<NovaFavoriteRow>,
    ): List<NovaDrawerTab> {
        if ("drawer_groups" !in tables) return emptyList()
        val groups = ArrayList<NovaDrawerGroupRow>()
        db.rawQuery("SELECT * FROM drawer_groups", null).use { c ->
            val idIdx = c.getColumnIndex("_id")
            val titleIdx = c.getColumnIndex("title")
            val typeIdx = c.getColumnIndex("groupType")
            val hideIdx = c.getColumnIndex("hideApps")
            val flagsIdx = c.getColumnIndex("flags")
            if (idIdx < 0) return emptyList()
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
            db.rawQuery("SELECT * FROM appgroups", null).use { c ->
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
        return NovaLayoutMapper.mapDrawerTabs(groups, members)
    }

    private fun readScreenCount(layout: NovaLayoutResult): Int {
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

    private fun resolveIconPackLabel(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    /** Android SQLite view used for the database section of the import log. */
    private class AndroidNovaDbInspector(private val db: SQLiteDatabase) : NovaDbInspector {
        override fun sqliteVersion(): String? =
            db.rawQuery("SELECT sqlite_version()", null).use { c -> if (c.moveToFirst()) c.getString(0) else null }

        override fun schemaVersion(): Int? = db.version

        override fun tableNames(): List<String> {
            val tables = ArrayList<String>()
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
                null,
            ).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }
            return tables
        }

        override fun columns(table: String): List<NovaDbColumn> {
            val columns = ArrayList<NovaDbColumn>()
            db.rawQuery("PRAGMA table_info(${quote(table)})", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                val typeIdx = c.getColumnIndex("type")
                while (c.moveToNext()) {
                    columns += NovaDbColumn(
                        name = if (nameIdx >= 0) c.getString(nameIdx) else "",
                        type = if (typeIdx >= 0 && !c.isNull(typeIdx)) c.getString(typeIdx) else "",
                    )
                }
            }
            return columns
        }

        override fun rowCount(table: String): Int =
            db.rawQuery("SELECT COUNT(*) FROM ${quote(table)}", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        private fun quote(name: String): String = "\"${name.replace("\"", "\"\"")}\""
    }
}

/** Small indirection so this package does not depend on Lawnchair's backup package internals. */
internal object LawnchairBackupCompat {
    const val RESTORED_DB_FILE_NAME = "restored.db"
}
