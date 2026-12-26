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
package app.lawnchair.slingshot.feedback

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import app.lawnchair.slingshot.crash.DebugCrashUploader
import com.android.launcher3.BuildConfig
import java.io.File

/**
 * On-phone feedback history and the debug-only direct upload switch.
 *
 * `slingshot_feedback.xml` is not a launcher setting: it is excluded from launcher backups, so
 * feedback text does not travel in a backup file. The history is only read and written on the
 * phone.
 */
object FeedbackStore {
    const val PREFS_NAME = "slingshot_feedback"
    const val KEY_HISTORY = "history"
    const val KEY_DEBUG_UPLOAD = "debug_feedback_upload"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<FeedbackHistoryItem> =
        runCatching { FeedbackHistory.decode(prefs(context).getString(KEY_HISTORY, null)) }
            .getOrDefault(emptyList())

    fun add(context: Context, item: FeedbackHistoryItem): List<FeedbackHistoryItem> {
        val next = FeedbackHistory.add(load(context), item)
        runCatching {
            prefs(context).edit().putString(KEY_HISTORY, FeedbackHistory.encode(next)).apply()
        }
        return next
    }

    fun clear(context: Context) {
        runCatching { prefs(context).edit().remove(KEY_HISTORY).apply() }
    }
}

/**
 * Debug-build only: the same direct upload path as crash reports. Release builds return false
 * and null before any preference or network use.
 */
object DebugFeedbackUploader {
    private const val TAG = "SlingshotFeedbackUpload"
    const val PREFS_NAME = FeedbackStore.PREFS_NAME
    const val KEY_ENABLED = FeedbackStore.KEY_DEBUG_UPLOAD

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean {
        if (!BuildConfig.DEBUG) return false
        return prefs(context).getBoolean(KEY_ENABLED, false)
    }

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Uploads the feedback text with the crash upload path and returns the link, or null. */
    @JvmStatic
    fun upload(text: String): String? {
        if (!BuildConfig.DEBUG) return null
        if (text.isBlank()) return null
        return runCatching { DebugCrashUploader.uploadBlocking(text) }
            .onFailure { Log.w(TAG, "Debug feedback upload failed", it) }
            .getOrNull()
    }
}

/**
 * Writes the feedback text when no browser can open. It uses the same Downloads folder and file
 * style as the crash log, then falls back to the app's own files. Returns where the file is.
 */
object FeedbackFile {
    const val FILE_NAME = "slingshot-feedback.txt"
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
                val dir = android.os.Environment
                    .getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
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
        val collection = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val existing = runCatching {
            resolver.query(
                collection,
                arrayOf(android.provider.MediaStore.Downloads._ID),
                "${android.provider.MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(FILE_NAME),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    android.net.Uri.withAppendedPath(collection, cursor.getLong(0).toString())
                } else {
                    null
                }
            }
        }.getOrNull()
        val uri = existing ?: resolver.insert(
            collection,
            android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, MIME_TYPE)
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, DOWNLOADS_RELATIVE_PATH)
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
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
                android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                },
                null,
                null,
            )
        }
        DOWNLOADS_PATH_LABEL
    }.getOrNull()

    private fun saveAppFiles(context: Context, text: String): String? = runCatching {
        val dir = File(context.filesDir, "feedback")
        dir.mkdirs()
        val file = File(dir, FILE_NAME)
        file.writeText(text, Charsets.UTF_8)
        file.absolutePath
    }.getOrNull()
}
