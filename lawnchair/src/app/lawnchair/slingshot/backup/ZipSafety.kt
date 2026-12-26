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
package app.lawnchair.slingshot.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** A ZIP entry failed a safety check. The message is shown to the user as it is. */
class ZipSafetyException(message: String) : Exception(message)

/** One entry read from a ZIP central directory. */
data class ZipEntryInfo(
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val directory: Boolean,
    val symlink: Boolean,
    val encrypted: Boolean,
)

/** Limits for one archive and for all decompressed bytes together. */
data class ZipLimits(
    val maxEntries: Int = 512,
    val maxEntryBytes: Long = 256L * 1024 * 1024,
    val maxTotalBytes: Long = 256L * 1024 * 1024,
)

/** Tracks all decompressed bytes across entries so a ZIP bomb cannot fill memory or cache. */
class ZipBudget(val maxTotalBytes: Long = 256L * 1024 * 1024) {
    var usedBytes: Long = 0L
        private set

    fun take(count: Long) {
        if (count < 0L) throw ZipSafetyException("Backup archive gave an invalid entry size")
        if (count > maxTotalBytes - usedBytes) {
            throw ZipSafetyException(
                "Backup archive is too large after unpacking (limit ${maxTotalBytes / (1024 * 1024)} MB)",
            )
        }
        usedBytes += count
    }
}

/**
 * Pure JVM ZIP safety rules shared by Slingshot backup restore and Nova import.
 *
 * It rejects absolute paths, `..` path components, symlink entries, too many entries and
 * archives whose declared or actual unpacked size is over the limit. All copy loops stop as
 * soon as the limit is reached, so a lying size field cannot cause an out-of-memory crash.
 */
object ZipSafety {

    const val MAX_MANIFEST_BYTES = 1L * 1024 * 1024
    const val MAX_JSON_BYTES = 16L * 1024 * 1024
    const val MAX_PAYLOAD_BYTES = 256L * 1024 * 1024
    const val MAX_ARCHIVE_BYTES = 256L * 1024 * 1024
    const val MAX_ENTRIES = 512

    private const val BUFFER_BYTES = 64 * 1024

    /**
     * Returns true when an entry name is relative and has no `..` component. Both slash
     * directions are checked because a ZIP name can contain either one.
     */
    fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty() || name.indexOf('\u0000') >= 0) return false
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith("/")) return false
        if (normalized.length >= 2 && normalized[1] == ':' &&
            normalized[0].isLetter()
        ) return false
        val parts = normalized.split('/')
        return parts.none { it == ".." }
    }

    /** Rejects entries with unsafe names, symlinks, too many entries or an oversized total. */
    fun validateEntries(entries: List<ZipEntryInfo>, limits: ZipLimits = ZipLimits()) {
        if (entries.size > limits.maxEntries) {
            throw ZipSafetyException("Backup archive has too many entries (limit ${limits.maxEntries})")
        }
        var declaredTotal = 0L
        for (entry in entries) {
            if (!isSafeEntryName(entry.name)) {
                throw ZipSafetyException("Backup archive contains an unsafe path: ${entry.name}")
            }
            if (entry.symlink) {
                throw ZipSafetyException("Backup archive contains a symbolic link: ${entry.name}")
            }
            if (entry.encrypted) {
                throw ZipSafetyException("Backup archive contains an encrypted entry: ${entry.name}")
            }
            val size = if (entry.directory) 0L else entry.size.coerceAtLeast(0L)
            if (size > limits.maxEntryBytes) {
                throw ZipSafetyException("Backup archive entry is too large: ${entry.name}")
            }
            declaredTotal += size
            if (declaredTotal > limits.maxTotalBytes) {
                throw ZipSafetyException(
                    "Backup archive is too large after unpacking (limit ${limits.maxTotalBytes / (1024 * 1024)} MB)",
                )
            }
        }
    }

    /**
     * Reads the central directory directly so the Unix file mode is visible. Returns null when
     * the directory cannot be read; callers then fall back to [ZipFile], which has no mode data.
     */
    fun inspect(file: File): List<ZipEntryInfo>? = runCatching { readCentralDirectory(file) }.getOrNull()

    /** Lists entries and runs [validateEntries]. Throws [ZipSafetyException] on an unsafe archive. */
    fun validateArchive(file: File, limits: ZipLimits = ZipLimits()): List<ZipEntryInfo> {
        val entries = inspect(file) ?: ZipFile(file).use { zip ->
            val all = zip.entries()
            val out = ArrayList<ZipEntryInfo>()
            while (all.hasMoreElements()) {
                val entry = all.nextElement()
                val dir = entry.isDirectory || entry.name.endsWith("/")
                out += ZipEntryInfo(
                    name = entry.name,
                    size = if (entry.size < 0) 0L else entry.size,
                    compressedSize = if (entry.compressedSize < 0) 0L else entry.compressedSize,
                    directory = dir,
                    symlink = false,
                    encrypted = false,
                )
            }
            out
        }
        validateEntries(entries, limits)
        return entries
    }

    /**
     * Copies at most [perEntryLimit] bytes and never more than the remaining [budget]. Throws
     * [ZipSafetyException] as soon as a limit is crossed. The caller must close the streams.
     */
    fun copyLimited(
        input: InputStream,
        output: OutputStream,
        perEntryLimit: Long,
        budget: ZipBudget,
    ): Long {
        val buffer = ByteArray(BUFFER_BYTES)
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            if (read > perEntryLimit - copied) {
                throw ZipSafetyException(
                    "Backup archive entry is larger than ${perEntryLimit / (1024 * 1024)} MB after unpacking",
                )
            }
            budget.take(read.toLong())
            output.write(buffer, 0, read)
            copied += read
        }
        return copied
    }

    /** Reads one entry into a byte array with the same limits as [copyLimited]. */
    fun readLimited(
        input: InputStream,
        perEntryLimit: Long,
        budget: ZipBudget,
    ): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        copyLimited(input, output, perEntryLimit, budget)
        return output.toByteArray()
    }

    /** Returns a plain reason when [entry] is an unsafe extraction target, or null when it is fine. */
    fun entryProblem(entry: ZipEntry): String? {
        if (!isSafeEntryName(entry.name)) return "Backup archive contains an unsafe path: ${entry.name}"
        if (entry.isDirectory) return null
        if (entry.size > 0 && entry.size > MAX_PAYLOAD_BYTES) {
            return "Backup archive entry is too large: ${entry.name}"
        }
        return null
    }

    private fun readCentralDirectory(file: File): List<ZipEntryInfo>? {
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
            if (count > MAX_ENTRIES) {
                throw ZipSafetyException("Backup archive has too many entries (limit $MAX_ENTRIES)")
            }
            if (cdOffset + cdSize > length) return null
            val cd = ByteArray(cdSize.toInt())
            raf.seek(cdOffset)
            raf.readFully(cd)
            val entries = ArrayList<ZipEntryInfo>(count)
            var p = 0
            repeat(count) {
                if (p + 46 > cd.size || u32(cd, p) != 0x02014B50L) return entries
                val versionMadeBy = u16(cd, p + 4)
                val flags = u16(cd, p + 8)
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
                entries += ZipEntryInfo(
                    name = name,
                    size = size,
                    compressedSize = compressedSize,
                    directory = name.endsWith("/"),
                    symlink = symlink,
                    encrypted = (flags and 1) != 0,
                )
                p += 46 + nameLen + extraLen + commentLen
            }
            return entries
        }
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
}
