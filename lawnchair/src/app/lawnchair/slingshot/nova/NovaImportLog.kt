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

import java.io.PrintWriter
import java.io.StringWriter

/** One column of a table found in a Nova database. */
data class NovaDbColumn(val name: String, val type: String)

/**
 * Read-only view of a SQLite database. The importer provides an Android implementation and the
 * unit tests provide a JDBC one, so the database log text is the same on both.
 */
interface NovaDbInspector {
    fun sqliteVersion(): String?
    fun schemaVersion(): Int?
    fun tableNames(): List<String>
    fun columns(table: String): List<NovaDbColumn>
    fun rowCount(table: String): Int
}

/**
 * Text log of one Nova import.
 *
 * It records the backup structure and settings only: file name and size, entry names and sizes,
 * SQLite version, table and column names, counts, setting keys and raw setting values, and
 * exceptions. It never records app names, icons, titles or other personal layout content.
 */
class NovaImportLog {

    private val out = StringBuilder()

    fun clear() {
        out.setLength(0)
    }

    fun text(): String = out.toString()

    fun line(text: String) {
        out.append(text).append('\n')
    }

    fun section(title: String) {
        if (out.isNotEmpty()) out.append('\n')
        out.append("== ").append(title).append(" ==\n")
    }

    fun step(text: String) {
        line("- $text")
    }

    fun warning(text: String) {
        line("! $text")
    }

    fun failure(stage: String, message: String) {
        line("!! FAILED in $stage: $message")
    }

    fun exception(stage: String, t: Throwable) {
        line("!! Exception in $stage: ${t.javaClass.name}: ${t.message ?: "(no message)"}")
        val writer = StringWriter()
        t.printStackTrace(PrintWriter(writer))
        writer.toString().trimEnd().lineSequence().forEach { line("   $it") }
    }

    fun entry(name: String, size: Long, compressedSize: Long, method: String, encrypted: Boolean, directory: Boolean) {
        val kind = when {
            directory -> "directory"
            encrypted -> "encrypted"
            else -> "$method entry"
        }
        line("  entry \"$name\": $size bytes, compressed $compressedSize bytes, $kind")
    }

    /**
     * Logs the SQLite version, schema version, all tables and columns with row counts. Columns of
     * a table listed in [mappedColumns] that are not in that set are marked `[not mapped]`.
     */
    fun database(db: NovaDbInspector, mappedColumns: Map<String, Set<String>> = emptyMap()) {
        step("SQLite version: ${db.sqliteVersion() ?: "unknown"}")
        step("Database schema version (PRAGMA user_version): ${db.schemaVersion() ?: "unknown"}")
        val tables = db.tableNames()
        step("Tables (${tables.size}): ${tables.joinToString(", ")}")
        for (table in tables) {
            val cols = db.columns(table)
            val count = runCatching { db.rowCount(table) }.getOrElse { "unknown" }
            line("  table \"$table\": ${cols.size} columns, $count rows")
            val mapped = mappedColumns[table]
            val columnText = cols.joinToString(", ") { col ->
                val flag = if (mapped != null && col.name !in mapped) " [not mapped]" else ""
                val type = if (col.type.isBlank()) "" else " ${col.type}"
                "${col.name}$type$flag"
            }
            line("    columns: $columnText")
        }
    }

    companion object {

        /** Hex bytes for the start of a file, at most [max] bytes. */
        fun hex(bytes: ByteArray, max: Int = 16): String =
            bytes.take(max).joinToString(" ") { String.format("%02X", it) }

        /**
         * Makes a raw setting value safe for one log line: line breaks become spaces and long
         * values are shortened. The full length stays visible.
         */
        fun shortValue(value: String, max: Int = 160): String {
            val oneLine = value.replace("\r", " ").replace("\n", " ")
            if (oneLine.length <= max) return "\"$oneLine\""
            return "\"${oneLine.take(max)}…\" (length ${value.length})"
        }
    }
}
