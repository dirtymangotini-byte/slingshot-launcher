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
package app.lawnchair.slingshot.nova

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Builds fake Nova 8 and Nova 9 backups (ZIP + SQLite + nova.xml) and checks both the import
 * parsing and the text of the import log.
 */
class NovaImportLogTest {

    // ---------------------------------------------------------------------------------------------
    // Fake backups
    // ---------------------------------------------------------------------------------------------

    private val nova8Prefs = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="desktop_grid">6x5 subgrid</string>
    <int name="dock_grid_cols" value="5" />
    <string name="drawer_style">VERTICAL</string>
    <string name="wallpaper_scrolling">OFF</string>
    <string name="mystery_key">mystery value</string>
    <int name="theme_icon_pack_last_update_time" value="1700000000" />
</map>
"""

    private val nova9Prefs = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="desktop_grid">7x5</string>
    <int name="dock_grid_cols" value="4" />
    <string name="drawer_style">PAGED</string>
    <string name="new_nova_setting">on</string>
</map>
"""

    private val consentOnlyPrefs = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="analytics_opt_in" value="false" />
</map>
"""

    private fun createFavoritesDb(file: File, extraColumn: String? = null, includeWorkspaceScreens: Boolean) {
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.execute("PRAGMA user_version = 38")
                st.execute(
                    """
                    CREATE TABLE favorites (
                      _id INTEGER PRIMARY KEY, title TEXT, intent TEXT, container INTEGER, screen INTEGER,
                      cellX REAL, cellY REAL, spanX REAL, spanY REAL, itemType INTEGER,
                      appWidgetId INTEGER NOT NULL DEFAULT -1, iconType INTEGER, iconPackage TEXT,
                      iconResource TEXT, icon BLOB, appWidgetProvider TEXT, modified INTEGER NOT NULL DEFAULT 0,
                      restored INTEGER NOT NULL DEFAULT 0, profileId LONG DEFAULT -1, rank INTEGER DEFAULT 0,
                      options INTEGER DEFAULT 0, appWidgetSource TEXT, flingUpIntent TEXT, flingDownIntent TEXT
                      ${extraColumn?.let { ", $it INTEGER" } ?: ""}
                    )
                    """.trimIndent(),
                )
                st.execute(
                    "INSERT INTO favorites (_id, title, intent, container, screen, cellX, cellY, spanX, spanY, itemType) " +
                        "VALUES (1, 'Call Mum', 'intent:#Intent;component=com.example.chat/.Chat;end', -100, 0, 0.0, 0.0, 1.0, 1.0, 0)",
                )
                st.execute(
                    "INSERT INTO favorites (_id, title, intent, container, screen, cellX, cellY, spanX, spanY, itemType) " +
                        "VALUES (2, 'Notes', 'intent:#Intent;component=com.example.notes/.Main;end', -101, 0, 1.0, 0.0, 1.0, 1.0, 0)",
                )
                if (includeWorkspaceScreens) {
                    st.execute("CREATE TABLE workspaceScreens (_id INTEGER PRIMARY KEY, screenRank INTEGER NOT NULL DEFAULT -1)")
                    st.execute("INSERT INTO workspaceScreens (_id, screenRank) VALUES (0, 0)")
                }
                st.execute("CREATE TABLE allapps (_id INTEGER PRIMARY KEY, componentName TEXT NOT NULL)")
            }
        }
    }

    private fun createDbFile(dir: File, name: String, extraColumn: String? = null, includeWorkspaceScreens: Boolean): File {
        val dbFile = File(dir, name)
        createFavoritesDb(dbFile, extraColumn, includeWorkspaceScreens)
        return dbFile
    }

    private fun writeZip(target: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(target.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private class JdbcInspector(private val conn: Connection) : NovaDbInspector {
        override fun sqliteVersion(): String? = conn.createStatement().use { st ->
            st.executeQuery("SELECT sqlite_version()").use { rs -> if (rs.next()) rs.getString(1) else null }
        }

        override fun schemaVersion(): Int? = conn.createStatement().use { st ->
            st.executeQuery("PRAGMA user_version").use { rs -> if (rs.next()) rs.getInt(1) else null }
        }

        override fun tableNames(): List<String> {
            val out = ArrayList<String>()
            conn.createStatement().use { st ->
                st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name").use { rs ->
                    while (rs.next()) out += rs.getString(1)
                }
            }
            return out
        }

        override fun columns(table: String): List<NovaDbColumn> {
            val out = ArrayList<NovaDbColumn>()
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA table_info(\"$table\")").use { rs ->
                    while (rs.next()) out += NovaDbColumn(rs.getString("name"), rs.getString("type") ?: "")
                }
            }
            return out
        }

        override fun rowCount(table: String): Int = conn.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM \"$table\"").use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }
    }

    /** Runs the JVM-testable part of the importer over a backup file and returns the log. */
    private fun inspectBackup(file: File, log: NovaImportLog): Pair<NovaPrefs, NovaArchiveSelection> {
        val first = NovaBackupArchive.readFirstBytes(file)
        log.line("Slingshot Nova import log")
        log.step("First bytes: ${NovaImportLog.hex(first)}")
        val kind = NovaBackupArchive.detectKind(first)
        log.step("File type: ${NovaBackupArchive.kindLabel(kind)}")
        assertEquals(NovaBackupKind.ZIP, kind)
        val entries = NovaBackupArchive.listEntries(file)
        log.step("Entries: ${entries.size}")
        entries.forEach { log.entry(it.name, it.size, it.compressedSize, it.method, it.encrypted, it.directory) }
        val selection = NovaBackupArchive.select(entries)
        selection.notes.forEach { log.step(it) }
        log.step("Database entry: ${selection.dbEntry ?: "(none)"}")
        log.step("Preferences entry: ${selection.prefsEntry ?: "(none)"}")
        val unused = entries.filter {
            !it.directory && it.name != selection.dbEntry && it.name != selection.prefsEntry
        }.map { it.name }
        if (unused.isNotEmpty()) log.step("Other entries not used: ${unused.joinToString(", ")}")
        assertNotNull(selection.dbEntry)
        assertNotNull(selection.prefsEntry)

        val dir = kotlin.io.path.createTempDirectory("novalog").toFile()
        val dbFile = NovaBackupArchive.extract(file, selection.dbEntry!!, dir)
        val prefsFile = NovaBackupArchive.extract(file, selection.prefsEntry!!, dir)
        val prefs = prefsFile.inputStream().use { NovaPrefsParser.parse(it) }
        log.step("Parsed ${prefsFile.name}: ${prefs.size} settings")
        val plan = NovaSettingsMapper.build(prefs)
        for (a in plan.keyAudit) {
            val value = NovaImportLog.shortValue(a.rawValue)
            when (a.status) {
                "decoded" -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> decoded")
                "skipped" -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> skipped (${a.note ?: "not needed"})")
                else -> log.line("  setting \"${a.key}\" = $value [${a.type}] -> unmapped (${a.note ?: "unknown Nova setting"})")
            }
        }
        DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
            log.database(JdbcInspector(conn), mapOf("favorites" to KNOWN_MAPPED))
        }
        dir.deleteRecursively()
        return prefs to selection
    }

    private companion object {
        val KNOWN_MAPPED = setOf(
            "_id", "title", "intent", "container", "screen", "cellX", "cellY", "spanX", "spanY",
            "itemType", "appWidgetId", "appWidgetProvider", "icon", "modified", "restored",
            "profileId", "rank", "options", "appWidgetSource", "flingUpIntent", "flingDownIntent",
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Tests
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `nova 8 backup is imported and the log records structure and settings only`() {
        val dir = kotlin.io.path.createTempDirectory("nova8").toFile()
        val dbFile = createDbFile(dir, "backup.db", extraColumn = "novaFlags", includeWorkspaceScreens = true)
        val zip = File(dir, "nova8.novabackup")
        writeZip(
            zip,
            listOf(
                "backup.db" to dbFile.readBytes(),
                "shared_prefs/com.teslacoilsw.launcher_preferences.xml" to nova8Prefs.toByteArray(),
            ),
        )

        val log = NovaImportLog()
        val (prefs, selection) = inspectBackup(zip, log)

        // Nova 8 layout: backup.db + shared_prefs/com.teslacoilsw.launcher_preferences.xml.
        assertEquals("backup.db", selection.dbEntry)
        assertEquals("shared_prefs/com.teslacoilsw.launcher_preferences.xml", selection.prefsEntry)
        assertEquals("6x5 subgrid", prefs.string("desktop_grid"))

        // Mapping reads the Nova 8 grid, dock and drawer values.
        val plan = NovaSettingsMapper.build(prefs)
        assertEquals(5, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_WORKSPACE_COLUMNS])
        assertEquals(6, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_WORKSPACE_ROWS])
        assertEquals(5, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_HOTSEAT_COLUMNS])
        assertEquals(true, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_DRAWER_LIST])
        assertEquals(false, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_WALLPAPER_SCROLLING])

        val text = log.text()
        // File and archive structure.
        assertTrue(text.contains("First bytes: 50 4B 03 04"))
        assertTrue(text.contains("entry \"backup.db\""))
        assertTrue(text.contains("compressed"))
        assertTrue(text.contains("entry \"shared_prefs/com.teslacoilsw.launcher_preferences.xml\""))
        assertTrue(text.contains("Database entry: backup.db"))
        // Database structure: SQLite version, schema version, tables, columns and counts.
        assertTrue(text.contains("SQLite version: 3."))
        assertTrue(text.contains("Database schema version (PRAGMA user_version): 38"))
        assertTrue(text.contains("table \"favorites\""))
        assertTrue(text.contains("table \"workspaceScreens\""))
        assertTrue(text.contains("_id INTEGER"))
        assertTrue(text.contains("2 rows"))
        // Extra Nova column is reported as not mapped.
        assertTrue(text.contains("novaFlags INTEGER [not mapped]"))
        // Decoded, unmapped and skipped settings with raw key and value.
        assertTrue(text.contains("setting \"desktop_grid\" = \"6x5 subgrid\" [string] -> decoded"))
        assertTrue(text.contains("setting \"dock_grid_cols\" = \"5\" [int] -> decoded"))
        assertTrue(text.contains("setting \"mystery_key\" = \"mystery value\" [string] -> unmapped (unknown Nova setting)"))
        assertTrue(text.contains("setting \"theme_icon_pack_last_update_time\" = \"1700000000\" [int] -> skipped (Nova bookkeeping)"))
        // Personal layout content never goes into the log.
        assertFalse(text.contains("Call Mum"))
        assertFalse(text.contains("Notes"))
        assertFalse(text.contains("com.example.chat"))
        assertFalse(text.contains("com.example.notes"))
        dir.deleteRecursively()
    }

    @Test
    fun `nova 9 backup picks nova xml even when the consent xml comes first`() {
        val dir = kotlin.io.path.createTempDirectory("nova9").toFile()
        val dbFile = createDbFile(dir, "nova.db", extraColumn = null, includeWorkspaceScreens = false)
        val zip = File(dir, "nova9.novabackup")
        // Real Nova 8.9+/9 order: consent flags xml first, then supportDetails, then nova.db, then nova.xml.
        writeZip(
            zip,
            listOf(
                "com.teslacoilsw.launcher_preferences.xml" to consentOnlyPrefs.toByteArray(),
                "supportDetails.txt" to "Nova support details\n".toByteArray(),
                "nova.db" to dbFile.readBytes(),
                "cards.datastore" to ByteArray(16) { it.toByte() },
                "nova.xml" to nova9Prefs.toByteArray(),
            ),
        )

        val log = NovaImportLog()
        val (prefs, selection) = inspectBackup(zip, log)

        assertEquals("nova.db", selection.dbEntry)
        assertEquals("nova.xml", selection.prefsEntry)
        assertEquals("7x5", prefs.string("desktop_grid"))
        assertNull(prefs.string("analytics_opt_in"))

        val plan = NovaSettingsMapper.build(prefs)
        assertEquals(5, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_WORKSPACE_COLUMNS])
        assertEquals(7, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_WORKSPACE_ROWS])
        assertEquals(4, plan.intPrefs.toMap()[NovaSettingsMapper.KEY_HOTSEAT_COLUMNS])
        assertEquals(false, plan.boolPrefs.toMap()[NovaSettingsMapper.KEY_DRAWER_LIST])

        val text = log.text()
        assertTrue(text.contains("Preferences entry: nova.xml"))
        assertTrue(
            text.contains("\"com.teslacoilsw.launcher_preferences.xml\" holds Nova consent flags only; \"nova.xml\" is used for settings"),
        )
        assertTrue(text.contains("Other entries not used: com.teslacoilsw.launcher_preferences.xml, supportDetails.txt, cards.datastore"))
        assertTrue(text.contains("setting \"desktop_grid\" = \"7x5\" [string] -> decoded"))
        assertTrue(text.contains("setting \"new_nova_setting\" = \"on\" [string] -> unmapped (unknown Nova setting)"))
        assertFalse(text.contains("analytics_opt_in"))
        assertFalse(text.contains("Call Mum"))
        dir.deleteRecursively()
    }

    @Test
    fun `entry selection accepts launcher db and falls back by extension`() {
        fun file(name: String, size: Long = 100) = NovaArchiveEntry(name, size, size / 2, "DEFLATED", false, false)

        val launcher = NovaBackupArchive.select(
            listOf(file("nova.xml"), file("launcher.db", 5_000), file("nova.db", 1_000)),
        )
        assertEquals("nova.db", launcher.dbEntry)
        assertEquals("nova.xml", launcher.prefsEntry)

        val editors = NovaBackupArchive.select(
            listOf(file("launcher.db", 5_000), file("prefs.xml", 200), file("backup-info.json", 50)),
        )
        assertEquals("launcher.db", editors.dbEntry)
        assertEquals("prefs.xml", editors.prefsEntry)

        val fallback = NovaBackupArchive.select(
            listOf(file("layout.sqlite", 900), file("nova.db-journal", 9_999), file("other.xml", 300)),
        )
        assertEquals("layout.sqlite", fallback.dbEntry)
        assertEquals("other.xml", fallback.prefsEntry)

        val none = NovaBackupArchive.select(listOf(file("nova.xml"), file("supportDetails.txt")))
        assertNull(none.dbEntry)
        assertEquals("nova.xml", none.prefsEntry)
    }

    @Test
    fun `file kinds and encrypted flag are detected from first bytes`() {
        val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        val encryptedZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x01, 0x00)
        assertEquals(NovaBackupKind.ZIP, NovaBackupArchive.detectKind(zip))
        assertFalse(NovaBackupArchive.isEncryptedLocalHeader(zip))
        assertTrue(NovaBackupArchive.isEncryptedLocalHeader(encryptedZip))
        assertEquals(NovaBackupKind.SQLITE, NovaBackupArchive.detectKind("SQLite format 3\u0000rest".toByteArray()))
        assertEquals(NovaBackupKind.XML, NovaBackupArchive.detectKind("<?xml version='1.0'?><map/>".toByteArray()))
        assertEquals(NovaBackupKind.XML, NovaBackupArchive.detectKind("\uFEFF  <map/>".toByteArray()))
        assertEquals(NovaBackupKind.EMPTY, NovaBackupArchive.detectKind(ByteArray(0)))
        assertEquals(NovaBackupKind.UNKNOWN, NovaBackupArchive.detectKind("hello world".toByteArray()))
    }

    @Test
    fun `raw sqlite file is accepted and zip entry names are made safe`() {
        val dir = kotlin.io.path.createTempDirectory("rawdb").toFile()
        val dbFile = createDbFile(dir, "nova.db", extraColumn = null, includeWorkspaceScreens = false)
        val first = NovaBackupArchive.readFirstBytes(dbFile)
        assertEquals(NovaBackupKind.SQLITE, NovaBackupArchive.detectKind(first))
        assertEquals("nova.db", NovaBackupArchive.safeFileName("databases/nova.db"))
        assertEquals("com.teslacoilsw.launcher_preferences.xml", NovaBackupArchive.safeFileName("shared_prefs/com.teslacoilsw.launcher_preferences.xml"))
        assertEquals("entry", NovaBackupArchive.safeFileName("../"))
        dir.deleteRecursively()
    }

    @Test
    fun `log shortens long setting values but keeps their length`() {
        val long = "x".repeat(300)
        val line = NovaImportLog.shortValue(long)
        assertTrue(line.contains("length 300"))
        assertTrue(line.length < long.length)
        assertFalse(NovaImportLog.shortValue("a\nb").contains("\n"))
    }
}
