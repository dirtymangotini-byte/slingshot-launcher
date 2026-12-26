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

import app.lawnchair.slingshot.backup.ZipBudget
import app.lawnchair.slingshot.backup.ZipEntryInfo
import app.lawnchair.slingshot.backup.ZipLimits
import app.lawnchair.slingshot.backup.ZipSafety
import app.lawnchair.slingshot.backup.ZipSafetyException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** What the first bytes of a picked file say about it. */
enum class NovaBackupKind {
    ZIP,
    SQLITE,
    XML,
    EMPTY,
    UNKNOWN,
}

/** One central directory record of a ZIP archive. */
data class NovaArchiveEntry(
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val method: String,
    val encrypted: Boolean,
    val directory: Boolean,
    val symlink: Boolean = false,
)

/** Result of choosing the database and preferences entries from a Nova archive. */
data class NovaArchiveSelection(
    val dbEntry: String?,
    val prefsEntry: String?,
    val notes: List<String>,
)

/**
 * Reads a `.novabackup` file as a plain file, without Android APIs, so the format handling can be
 * unit tested on the JVM.
 *
 * A Nova backup is a ZIP archive. Nova 8 writes `backup.db` and
 * `shared_prefs/com.teslacoilsw.launcher_preferences.xml`; newer Nova 8.9 builds write `nova.db`,
 * `nova.xml` and a second `com.teslacoilsw.launcher_preferences.xml` that holds consent flags only.
 * Nova 9 and backup editors can also write `launcher.db`. Entry selection is by known name first,
 * then by extension, and is independent of the order of entries in the archive.
 */
object NovaBackupArchive {

    private val DB_NAMES = listOf(
        "nova.db",
        "launcher.db",
        "backup.db",
        "databases/nova.db",
        "databases/launcher.db",
        "databases/backup.db",
    )

    /** Order matters: `nova.xml` holds the real settings in a current Nova 8 backup. */
    private val PREFS_NAMES = listOf(
        "nova.xml",
        "databases/nova.xml",
        "shared_prefs/com.teslacoilsw.launcher_preferences.xml",
        "shared_prefs/nova.xml",
        "com.teslacoilsw.launcher_preferences.xml",
    )

    private val DB_SUFFIXES = listOf(".db", ".sqlite", ".sqlite3")
    private val NON_DB_ENDINGS = listOf("-journal", "-wal", "-shm")

    private val ZIP_LIMITS = ZipLimits(
        maxEntries = ZipSafety.MAX_ENTRIES,
        maxEntryBytes = ZipSafety.MAX_PAYLOAD_BYTES,
        maxTotalBytes = ZipSafety.MAX_PAYLOAD_BYTES,
    )

    fun readFirstBytes(file: File, count: Int = 16): ByteArray {
        val buffer = ByteArray(count)
        val read = file.inputStream().use { it.read(buffer) }
        return if (read <= 0) ByteArray(0) else buffer.copyOf(read)
    }

    fun detectKind(first: ByteArray): NovaBackupKind {
        if (first.isEmpty()) return NovaBackupKind.EMPTY
        if (first.size >= 4 && first[0] == 'P'.code.toByte() && first[1] == 'K'.code.toByte() &&
            (first[2].toInt() == 3 || first[2].toInt() == 5 || first[2].toInt() == 7)
        ) {
            return NovaBackupKind.ZIP
        }
        val sqlite = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        if (first.size >= sqlite.size && sqlite.indices.all { first[it] == sqlite[it] }) {
            return NovaBackupKind.SQLITE
        }
        val text = String(first, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (text.startsWith("<")) return NovaBackupKind.XML
        return NovaBackupKind.UNKNOWN
    }

    fun kindLabel(kind: NovaBackupKind): String = when (kind) {
        NovaBackupKind.ZIP -> "ZIP archive (.novabackup)"
        NovaBackupKind.SQLITE -> "SQLite database (raw, not zipped)"
        NovaBackupKind.XML -> "XML file (not a ZIP archive)"
        NovaBackupKind.EMPTY -> "empty file"
        NovaBackupKind.UNKNOWN -> "unknown file type"
    }

    fun isEncryptedLocalHeader(first: ByteArray): Boolean {
        if (first.size < 8) return false
        if (first[0] != 'P'.code.toByte() || first[1] != 'K'.code.toByte() || first[2].toInt() != 3 || first[3].toInt() != 4) {
            return false
        }
        val flags = (first[6].toInt() and 0xFF) or ((first[7].toInt() and 0xFF) shl 8)
        return (flags and 1) != 0
    }

    /**
     * Lists the entries of a ZIP archive. The central directory is read directly so that the
     * compression method, encryption flag and Unix symlink mode are known as well. Falls back to
     * [ZipFile] when the central directory cannot be parsed.
     *
     * Throws [ZipSafetyException] when the archive has an unsafe path, a symlink, too many
     * entries or an oversized unpacked total.
     */
    fun listEntries(file: File): List<NovaArchiveEntry> {
        val entries = readCentralDirectory(file) ?: ZipFile(file).use { zip ->
            val all = zip.entries()
            val out = ArrayList<NovaArchiveEntry>()
            while (all.hasMoreElements()) {
                val entry = all.nextElement()
                val isDir = entry.isDirectory || entry.name.endsWith("/")
                out += NovaArchiveEntry(
                    name = entry.name,
                    size = if (entry.size < 0) 0 else entry.size,
                    compressedSize = if (entry.compressedSize < 0) 0 else entry.compressedSize,
                    method = "STORED/DEFLATED",
                    encrypted = false,
                    directory = isDir,
                )
            }
            out
        }
        // An empty list can be a real empty ZIP or a failed parse. Validate either way: an empty
        // archive passes and entry selection later reports the missing database.
        ZipSafety.validateEntries(
            entries.map {
                ZipEntryInfo(
                    name = it.name,
                    size = it.size,
                    compressedSize = it.compressedSize,
                    directory = it.directory,
                    symlink = it.symlink,
                    encrypted = it.encrypted,
                )
            },
            ZIP_LIMITS,
        )
        return entries
    }

    /**
     * Picks the database and preferences entries. Known names win over extension matches; within
     * one group the priority is the order of [DB_NAMES] / [PREFS_NAMES], not archive order.
     */
    fun select(entries: List<NovaArchiveEntry>): NovaArchiveSelection {
        val notes = ArrayList<String>()
        val files = entries.filter { !it.directory && it.name.endsWith("/").not() && it.name.endsWith("\\").not() }
        val dbEntry = pickByName(files, DB_NAMES)
            ?: files.filter { isDatabaseCandidate(it.name) }
                .maxByOrNull { it.size }
                ?.also { notes += "No standard database name found; using \"${it.name}\" by extension" }
                ?.name
        val prefsEntry = pickByName(files, PREFS_NAMES)
            ?: files.filter { isPrefsCandidate(it.name) }
                .sortedWith(compareBy({ if (it.name.contains("nova", true) || it.name.contains("launcher", true)) 0 else 1 }, { -it.size }))
                .firstOrNull()
                ?.also { notes += "No standard preferences name found; using \"${it.name}\" by extension" }
                ?.name
        val nsPrefs = files.firstOrNull { it.name == "com.teslacoilsw.launcher_preferences.xml" }
        if (prefsEntry != null && nsPrefs != null && prefsEntry != nsPrefs.name) {
            notes += "\"${nsPrefs.name}\" holds Nova consent flags only; \"$prefsEntry\" is used for settings"
        }
        return NovaArchiveSelection(dbEntry, prefsEntry, notes)
    }

    private fun pickByName(files: List<NovaArchiveEntry>, names: List<String>): String? {
        for (name in names) {
            val hit = files.firstOrNull { it.name == name }
            if (hit != null) return hit.name
        }
        return null
    }

    private fun isDatabaseCandidate(name: String): Boolean {
        val lower = name.lowercase()
        if (NON_DB_ENDINGS.any { lower.endsWith(it) }) return false
        return DB_SUFFIXES.any { lower.endsWith(it) }
    }

    private fun isPrefsCandidate(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".xml") && !lower.contains("support")
    }

    /**
     * Extracts one entry into [destDir] under a safe flat name. Throws [ZipException] when the
     * entry cannot be read (encrypted or damaged), and [ZipSafetyException] for an unsafe archive
     * or an entry that unpacks past the size limit. The caller logs the exception.
     */
    fun extract(
        file: File,
        entryName: String,
        destDir: File,
        budget: ZipBudget = ZipBudget(ZipSafety.MAX_PAYLOAD_BYTES),
    ): File {
        if (!ZipSafety.isSafeEntryName(entryName)) {
            throw ZipSafetyException("Backup archive contains an unsafe path: $entryName")
        }
        val entries = listEntries(file)
        val meta = entries.firstOrNull { it.name == entryName }
            ?: throw IOException("Entry not found in archive: $entryName")
        if (meta.symlink) throw ZipSafetyException("Backup archive contains a symbolic link: $entryName")
        val safeName = safeFileName(entryName)
        val dest = File(destDir, safeName)
        val destCanonical = destDir.canonicalPath
        require(dest.canonicalPath.startsWith(destCanonical + File.separator)) {
            "Entry path outside target directory: $entryName"
        }
        try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(entryName) ?: throw IOException("Entry not found in archive: $entryName")
                zip.getInputStream(entry).use { input ->
                    dest.outputStream().use { output ->
                        ZipSafety.copyLimited(input, output, ZipSafety.MAX_PAYLOAD_BYTES, budget)
                    }
                }
            }
        } catch (t: Throwable) {
            dest.delete()
            throw t
        }
        return dest
    }

    fun safeFileName(entryName: String): String {
        val base = entryName.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '_'
        }.joinToString("")
        return cleaned.ifBlank { "entry" }
    }

    private fun readCentralDirectory(file: File): List<NovaArchiveEntry>? {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            if (length < 22) return emptyList()
            val scan = minOf(length, 65_557L).toInt()
            val tail = ByteArray(scan)
            raf.seek(length - scan)
            raf.readFully(tail)
            var eocd = -1
            for (i in tail.size - 22 downTo 0) {
                if (u32(tail, i) == 0x06054B50L) {
                    eocd = i
                    break
                }
            }
            if (eocd < 0) return null
            val count = u16(tail, eocd + 10)
            val cdSize = u32(tail, eocd + 12)
            val cdOffset = u32(tail, eocd + 16)
            if (count == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
                throw ZipSafetyException("Backup archive uses ZIP64 or has too many entries")
            }
            if (count > ZIP_LIMITS.maxEntries) {
                throw ZipSafetyException("Backup archive has too many entries (limit ${ZIP_LIMITS.maxEntries})")
            }
            if (cdOffset + cdSize > length) return null
            val cd = ByteArray(cdSize.toInt())
            raf.seek(cdOffset)
            raf.readFully(cd)
            val entries = ArrayList<NovaArchiveEntry>(count)
            var p = 0
            repeat(count) {
                if (p + 46 > cd.size || u32(cd, p) != 0x02014B50L) return entries
                val versionMadeBy = u16(cd, p + 4)
                val flags = u16(cd, p + 8)
                val method = u16(cd, p + 10)
                val compressedSize = u32(cd, p + 20)
                val size = u32(cd, p + 24)
                val nameLen = u16(cd, p + 28)
                val extraLen = u16(cd, p + 30)
                val commentLen = u16(cd, p + 32)
                val externalAttrs = u32(cd, p + 38)
                if (p + 46 + nameLen > cd.size) return entries
                val name = String(cd, p + 46, nameLen, Charsets.UTF_8)
                val unixMode = ((externalAttrs ushr 16) and 0xFFFFL).toInt()
                val madeOnUnix = (versionMadeBy ushr 8) == 3
                val symlink = (unixMode and 0xF000) == 0xA000 && (madeOnUnix || unixMode != 0)
                entries += NovaArchiveEntry(
                    name = name,
                    size = size,
                    compressedSize = compressedSize,
                    method = methodName(method),
                    encrypted = (flags and 1) != 0,
                    directory = name.endsWith("/"),
                    symlink = symlink,
                )
                p += 46 + nameLen + extraLen + commentLen
            }
            return entries
        }
    }

    private fun methodName(method: Int): String = when (method) {
        0 -> "STORED"
        8 -> "DEFLATED"
        9 -> "DEFLATE64"
        12 -> "BZIP2"
        14 -> "LZMA"
        93 -> "ZSTD"
        99 -> "AES"
        else -> "method $method"
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
}
