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
package app.lawnchair.slingshot.integrations.messages

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/** How long the on-phone message archive keeps a seen message. */
enum class StashRetention(val key: String, val days: Int?) {
    SEVEN_DAYS("7", 7),
    THIRTY_DAYS("30", 30),
    NINETY_DAYS("90", 90),
    KEEP_ALL("all", null),
    ;

    companion object {
        fun fromKey(key: String?): StashRetention =
            entries.firstOrNull { it.key == key } ?: THIRTY_DAYS
    }
}

/** One message the message centre has seen, kept only on this phone. */
data class StashMessage(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val conversationName: String,
    val text: String,
    val time: Long,
)

/** Pure archive rules: keep, dedupe, prune, search, export text and encode/decode. */
object MessageStash {
    const val MAX_MESSAGES = 2000
    const val HEADER = "Slingshot message archive (on-phone)"
    const val NO_MESSAGES = "(no messages)"

    /** Keeps a new seen message newest first, drops duplicates and messages older than retention. */
    fun add(
        existing: List<StashMessage>,
        record: NotificationRecord,
        retention: StashRetention,
        nowMillis: Long,
    ): List<StashMessage> {
        if (record.isGroupSummary) return prune(existing, retention, nowMillis)
        val text = record.text.trim()
        if (text.isEmpty()) return prune(existing, retention, nowMillis)
        val item = StashMessage(
            id = record.id,
            packageName = record.packageName,
            appLabel = record.appLabel,
            conversationName = record.conversationName,
            text = text,
            time = record.time,
        )
        val same = existing.indexOfFirst {
            it.id == item.id && it.time == item.time && it.text == item.text
        }
        val merged = ArrayList<StashMessage>(existing.size + 1)
        merged.add(item)
        existing.forEachIndexed { index, old ->
            if (index != same && !(old.id == item.id && old.time == item.time)) merged.add(old)
        }
        return prune(merged, retention, nowMillis).take(MAX_MESSAGES)
    }

    fun prune(
        messages: List<StashMessage>,
        retention: StashRetention,
        nowMillis: Long,
    ): List<StashMessage> {
        val days = retention.days ?: return messages.sortedByDescending { it.time }
        val cutoff = nowMillis - days * 24L * 60L * 60L * 1000L
        return messages.filter { it.time >= cutoff }.sortedByDescending { it.time }
    }

    fun search(messages: List<StashMessage>, query: String): List<StashMessage> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return messages
        return messages.filter { message ->
            message.conversationName.lowercase().contains(needle) ||
                message.appLabel.lowercase().contains(needle) ||
                message.text.lowercase().contains(needle)
        }
    }

    fun dateLabel(timeMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timeMillis))

    /** Plain text export. Nothing is written until the user presses Export. */
    fun exportText(messages: List<StashMessage>): String = buildString {
        appendLine(HEADER)
        appendLine("Messages: ${messages.size}")
        appendLine()
        if (messages.isEmpty()) {
            appendLine(NO_MESSAGES)
        } else {
            messages.forEach { message ->
                append("[${dateLabel(message.time)}] ")
                append(message.appLabel.ifBlank { message.packageName })
                append(" - ")
                append(message.conversationName.ifBlank { "Unknown sender" })
                append(": ")
                appendLine(message.text.replace("\n", " "))
            }
        }
    }

    private fun b64(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()

    fun encode(messages: List<StashMessage>): String = messages.take(MAX_MESSAGES).joinToString("\n") { m ->
        listOf(
            m.time.toString(),
            b64(m.id),
            b64(m.packageName),
            b64(m.appLabel),
            b64(m.conversationName),
            b64(m.text),
        ).joinToString("|")
    }

    fun decode(text: String?): List<StashMessage> {
        if (text.isNullOrBlank()) return emptyList()
        val result = ArrayList<StashMessage>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('|', limit = 6)
            if (parts.size != 6) continue
            val time = parts[0].toLongOrNull() ?: continue
            val id = unb64(parts[1]) ?: continue
            val pkg = unb64(parts[2]) ?: continue
            val app = unb64(parts[3]) ?: continue
            val name = unb64(parts[4]) ?: continue
            val body = unb64(parts[5]) ?: continue
            result += StashMessage(id, pkg, app, name, body, time)
        }
        return result.sortedByDescending { it.time }.take(MAX_MESSAGES)
    }
}

/**
 * On-phone message archive in `slingshot_message_stash.xml`. This file is not part of launcher
 * backups and there is no network code on this path, so messages never leave the phone on their own.
 */
object MessageStashStore {
    const val PREFS_NAME = "slingshot_message_stash"
    private const val KEY_MESSAGES = "stash_messages"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun raw(context: Context): List<StashMessage> =
        runCatching { MessageStash.decode(prefs(context).getString(KEY_MESSAGES, null)) }
            .getOrDefault(emptyList())

    fun messages(context: Context, nowMillis: Long = System.currentTimeMillis()): List<StashMessage> {
        val loaded = raw(context)
        val retention = IntegrationPrefs.stashRetention(context)
        val kept = MessageStash.prune(loaded, retention, nowMillis)
        if (kept.size != loaded.size || kept != loaded) {
            prefs(context).edit().putString(KEY_MESSAGES, MessageStash.encode(kept)).apply()
        }
        return kept
    }

    fun add(context: Context, record: NotificationRecord, nowMillis: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val retention = IntegrationPrefs.stashRetention(app)
        val next = MessageStash.add(raw(app), record, retention, nowMillis)
        prefs(app).edit().putString(KEY_MESSAGES, MessageStash.encode(next)).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_MESSAGES).apply()
    }

    fun exportText(context: Context): String = MessageStash.exportText(messages(context))
}

/** Writes the archive to Downloads only when the user presses Export. */
object MessageStashFile {
    const val FILE_NAME = "slingshot-message-archive.txt"
    const val MIME_TYPE = "text/plain"
    const val DOWNLOADS_RELATIVE_PATH = "Download/"
    const val DOWNLOADS_PATH_LABEL = "Downloads/$FILE_NAME"

    fun save(context: Context, text: String): String? {
        val app = context.applicationContext ?: context
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val saved = saveDownloadsMediaStore(app, text)
                if (saved != null) return saved
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val file = File(dir, FILE_NAME)
                file.writeText(text, Charsets.UTF_8)
                return file.absolutePath
            }
            null
        }.getOrNull() ?: saveAppFiles(app, text)
    }

    private fun saveDownloadsMediaStore(context: Context, text: String): String? = runCatching {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val existing = runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(FILE_NAME),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    Uri.withAppendedPath(collection, cursor.getLong(0).toString())
                } else {
                    null
                }
            }
        }.getOrNull()
        val uri = existing ?: resolver.insert(
            collection,
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.Downloads.MIME_TYPE, MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, DOWNLOADS_RELATIVE_PATH)
                put(MediaStore.Downloads.IS_PENDING, 1)
            },
        )
        if (uri == null) return null
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: return null
        if (existing == null) {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null,
            )
        }
        DOWNLOADS_PATH_LABEL
    }.getOrNull()

    private fun saveAppFiles(context: Context, text: String): String? = runCatching {
        val dir = File(context.filesDir, "messages")
        dir.mkdirs()
        val file = File(dir, FILE_NAME)
        file.writeText(text, Charsets.UTF_8)
        file.absolutePath
    }.getOrNull()
}
