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
package app.lawnchair.slingshot.bugcapture

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.android.launcher3.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Debug-only on-phone list of bug captures. Never used in release builds. */
object BugCaptureStore {
    const val PREFS_NAME = "slingshot_bug_captures"
    private const val KEY_ITEMS = "bug_capture_items"
    private const val TAG = "SlingshotBugCapture"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun items(context: Context): List<BugCaptureItem> {
        if (!BuildConfig.DEBUG) return emptyList()
        return runCatching { BugCaptureCodec.decode(prefs(context).getString(KEY_ITEMS, null)) }
            .getOrDefault(emptyList())
    }

    private fun save(context: Context, items: List<BugCaptureItem>) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().putString(KEY_ITEMS, BugCaptureCodec.encode(items)).apply()
    }

    fun add(context: Context, item: BugCaptureItem): List<BugCaptureItem> {
        if (!BuildConfig.DEBUG) return emptyList()
        val next = (listOf(item) + items(context)).take(100)
        save(context, next)
        return next
    }

    fun markUploaded(context: Context, id: String, issueUrl: String): List<BugCaptureItem> {
        if (!BuildConfig.DEBUG) return emptyList()
        val next = items(context).map {
            if (it.id == id) it.copy(uploaded = true, issueUrl = issueUrl) else it
        }
        save(context, next)
        return next
    }

    fun clear(context: Context) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().remove(KEY_ITEMS).apply()
        screenshotsDir(context).listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun screenshotsDir(context: Context): File =
        File(context.applicationContext.filesDir, "bug_captures").apply { mkdirs() }

    fun screenshotFile(context: Context, timeMillis: Long): File =
        File(screenshotsDir(context), BugCapturePolicy.screenshotFileName(timeMillis))
}

/**
 * Debug-only pending capture session. The floating bug button adds one screenshot path per
 * tap. The note sheet shows them as thumbnails, lets the user remove screens, and sends all
 * kept screens in one issue. A session older than [STALE_AFTER_MS] is dropped on the next tap.
 */
object BugCapturePending {
    const val PREFS_NAME = "slingshot_bug_pending"
    private const val KEY_PATHS = "pending_screenshot_paths"
    private const val KEY_TIME = "pending_last_time"
    private const val KEY_NOTE = "pending_note"
    const val STALE_AFTER_MS = 10 * 60 * 1000L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun paths(context: Context): List<String> {
        if (!BuildConfig.DEBUG) return emptyList()
        val text = prefs(context).getString(KEY_PATHS, "").orEmpty()
        return text.split("\n").filter { it.isNotBlank() }
    }

    fun lastTime(context: Context): Long {
        if (!BuildConfig.DEBUG) return 0L
        return prefs(context).getLong(KEY_TIME, 0L)
    }

    /** The note typed before the user added another screen. It stays for the whole session. */
    fun note(context: Context): String {
        if (!BuildConfig.DEBUG) return ""
        return prefs(context).getString(KEY_NOTE, "").orEmpty()
    }

    fun setNote(context: Context, note: String) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().putString(KEY_NOTE, note).apply()
    }

    /** Starts a new session when the old one is stale, then adds one screenshot path. */
    fun add(context: Context, path: String, timeMillis: Long): List<String> {
        if (!BuildConfig.DEBUG) return emptyList()
        if (path.isBlank()) return paths(context)
        val current = paths(context)
        val stale = timeMillis - lastTime(context) > STALE_AFTER_MS
        val base = if (stale) {
            current.forEach { old -> runCatching { File(old).delete() } }
            prefs(context).edit().remove(KEY_NOTE).apply()
            emptyList()
        } else {
            current
        }
        val next = (base + path).distinct()
        save(context, next, timeMillis)
        return next
    }

    /** Drops one screenshot from the session and deletes its file. */
    fun remove(context: Context, path: String, timeMillis: Long = lastTime(context)): List<String> {
        if (!BuildConfig.DEBUG) return emptyList()
        runCatching { File(path).delete() }
        val next = paths(context).filter { it != path }
        save(context, next, timeMillis)
        return next
    }

    fun clear(context: Context, deleteFiles: Boolean = true) {
        if (!BuildConfig.DEBUG) return
        if (deleteFiles) paths(context).forEach { runCatching { File(it).delete() } }
        prefs(context).edit().remove(KEY_PATHS).remove(KEY_TIME).remove(KEY_NOTE).apply()
    }

    private fun save(context: Context, paths: List<String>, timeMillis: Long) {
        prefs(context).edit()
            .putString(KEY_PATHS, paths.joinToString("\n"))
            .putLong(KEY_TIME, timeMillis)
            .apply()
    }
}

/** Debug-only flag so the floating button does not screenshot its own open note sheet. */
object BugCaptureUiState {
    @Volatile
    var sheetVisible: Boolean = false
}

/**
 * Debug-only token typed by hand in the debug settings. It lives only in private
 * SharedPreferences on this phone, is excluded from backups and is never logged.
 */
object BugCaptureTokenStore {
    const val PREFS_NAME = "slingshot_bug_token"
    private const val KEY_TOKEN = "bug_report_token"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(context: Context): String {
        if (!BuildConfig.DEBUG) return ""
        return runCatching { prefs(context).getString(KEY_TOKEN, "").orEmpty().trim() }
            .getOrDefault("")
    }

    fun hasToken(context: Context): Boolean = BugCapturePolicy.hasUploadToken(get(context))

    fun save(context: Context, token: String) {
        if (!BuildConfig.DEBUG) return
        val clean = token.trim()
        if (clean.isEmpty()) {
            clear(context)
            return
        }
        prefs(context).edit().putString(KEY_TOKEN, clean).apply()
    }

    fun clear(context: Context) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().remove(KEY_TOKEN).apply()
    }
}

/**
 * Debug-only: sends a capture to the private bug report repo as a GitHub issue when a
 * token is saved in the debug settings. Every kept screenshot is attached to the issue
 * body in capture order. No token means no upload; any failure is caught and the capture
 * stays on the phone with the Downloads file.
 */
object DebugBugUploader {
    private const val TAG = "SlingshotBugUpload"

    private fun repo(): String = BugCapturePolicy.BUG_REPORT_REPO

    private fun token(context: Context): String = BugCaptureTokenStore.get(context)

    fun canUpload(context: Context): Boolean =
        BugCapturePolicy.canUpload(BuildConfig.DEBUG, token(context), repo())

    /** Runs on a worker thread. Returns the new issue URL, or null on any failure. */
    fun upload(
        context: Context,
        item: BugCaptureItem,
        screenshotPaths: List<String> = item.screenshotPaths,
    ): String? {
        if (!canUpload(context)) return null
        val auth = "Bearer " + token(context)
        val repo = repo()
        return try {
            val urls = screenshotPaths.map { path ->
                val screenshotFile = File(path)
                if (!screenshotFile.exists()) {
                    ""
                } else {
                    uploadAttachment(auth, repo, screenshotFile)
                        ?: uploadToRepoContents(auth, repo, screenshotFile).orEmpty()
                }
            }
            val body = BugCapturePolicy.issueBody(item, urls)
            val payload = org.json.JSONObject()
                .put("title", BugCapturePolicy.title(item.note))
                .put("body", body)
                .toString()
            val issue = request(
                method = "POST",
                url = "https://api.github.com/repos/$repo/issues",
                auth = auth,
                body = payload.toByteArray(Charsets.UTF_8),
                contentType = "application/json; charset=utf-8",
            )
            if (issue.first !in 200..299) {
                Log.w(TAG, "GitHub issue create failed: ${issue.first}")
                null
            } else {
                org.json.JSONObject(issue.second).optString("html_url").takeIf { it.isNotBlank() }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Bug capture upload failed; item stays on the phone", t)
            null
        }
    }

    /**
     * Uploads one screenshot with the same user-attachments endpoint that gh --attach uses.
     * Returns the asset URL, or null when the upload fails.
     */
    private fun uploadAttachment(auth: String, repo: String, file: File): String? {
        val repoInfo = request(
            method = "GET",
            url = "https://api.github.com/repos/$repo",
            auth = auth,
            body = null,
            contentType = null,
        )
        if (repoInfo.first !in 200..299) {
            Log.w(TAG, "Bug repo lookup failed: ${repoInfo.first}")
            return null
        }
        val repoId = org.json.JSONObject(repoInfo.second).optLong("id", 0L)
        if (repoId <= 0L) return null
        val response = request(
            method = "POST",
            url = BugCapturePolicy.USER_ASSET_UPLOAD_URL + "?" +
                BugCapturePolicy.attachmentUploadQuery(file.name, repoId),
            auth = auth,
            body = file.readBytes(),
            contentType = BugCapturePolicy.SCREENSHOT_MIME_TYPE,
        )
        if (response.first !in 200..299) {
            Log.w(TAG, "Screenshot attachment upload failed: ${response.first}")
            return null
        }
        return org.json.JSONObject(response.second).optString("url")
            .takeIf { it.startsWith("https://") }
    }

    /** Fallback: puts the screenshot in the bug repo when the token has contents write. */
    private fun uploadToRepoContents(auth: String, repo: String, file: File): String? {
        val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val path = "bug-captures/" + file.name
        val payload = org.json.JSONObject()
            .put("message", "Add bug capture screenshot ${file.name}")
            .put("content", encoded)
            .toString()
        val response = request(
            method = "PUT",
            url = "https://api.github.com/repos/$repo/contents/$path",
            auth = auth,
            body = payload.toByteArray(Charsets.UTF_8),
            contentType = "application/json; charset=utf-8",
        )
        if (response.first !in 200..299) {
            Log.w(TAG, "Screenshot repo upload failed: ${response.first}")
            return null
        }
        return "https://github.com/$repo/blob/main/$path?raw=true"
    }

    private fun request(
        method: String,
        url: String,
        auth: String,
        body: ByteArray?,
        contentType: String?,
    ): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Authorization", auth)
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (contentType != null) setRequestProperty("Content-Type", contentType)
            setRequestProperty("User-Agent", "Slingshot-Debug-Bug/${BuildConfig.VERSION_NAME}")
        }
        return try {
            if (body != null) {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun hasNetwork(context: Context): Boolean = try {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Throwable) {
        false
    }

    /** Saves one finished capture (one or more screenshots): always on the phone, uploaded when a token exists. */
    fun finishCapture(
        context: Context,
        note: String,
        screenshotPaths: List<String>,
        timeMillis: Long = System.currentTimeMillis(),
    ): BugCaptureItem {
        val app = context.applicationContext
        val paths = screenshotPaths.filter { it.isNotBlank() }
        val item = BugCaptureItem(
            id = "bug-$timeMillis",
            timeMillis = timeMillis,
            note = BugCapturePolicy.note(note),
            device = BugCapturePolicy.deviceInfo(Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT),
            appVersion = "Slingshot ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            screenshotPath = paths.firstOrNull().orEmpty(),
            extraScreenshotPaths = paths.drop(1),
        )
        var saved = item
        if (canUpload(app) && hasNetwork(app)) {
            val url = upload(app, item, paths)
            if (url != null) {
                saved = item.copy(uploaded = true, issueUrl = url)
            }
        }
        BugCaptureStore.add(app, saved)
        if (!saved.uploaded) {
            BugCaptureFile.saveDownloads(app, BugCapturePolicy.exportText(BugCaptureStore.items(app)))
        }
        return saved
    }

    /** Single-screenshot entry point kept for callers that capture one screen. */
    fun finishCapture(
        context: Context,
        note: String,
        screenshotPath: String,
        timeMillis: Long = System.currentTimeMillis(),
    ): BugCaptureItem = finishCapture(context, note, listOf(screenshotPath), timeMillis)
}

/** Writes the local capture list to Downloads, so a capture is never lost without a token. */
object BugCaptureFile {
    const val MIME_TYPE = "text/plain"
    const val DOWNLOADS_RELATIVE_PATH = "Download/"
    const val DOWNLOADS_PATH_LABEL = "Downloads/${BugCapturePolicy.DOWNLOADS_FILE_NAME}"

    fun saveDownloads(context: Context, text: String): String? {
        if (!BuildConfig.DEBUG) return null
        val app = context.applicationContext ?: context
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = app.contentResolver
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                val existing = runCatching {
                    resolver.query(
                        collection,
                        arrayOf(MediaStore.Downloads._ID),
                        "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                        arrayOf(BugCapturePolicy.DOWNLOADS_FILE_NAME),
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
                        put(MediaStore.Downloads.DISPLAY_NAME, BugCapturePolicy.DOWNLOADS_FILE_NAME)
                        put(MediaStore.Downloads.MIME_TYPE, MIME_TYPE)
                        put(MediaStore.Downloads.RELATIVE_PATH, DOWNLOADS_RELATIVE_PATH)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    },
                ) ?: return null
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
            } else {
                @Suppress("DEPRECATION")
                val dir = android.os.Environment
                    .getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val file = File(dir, BugCapturePolicy.DOWNLOADS_FILE_NAME)
                file.writeText(text, Charsets.UTF_8)
                file.absolutePath
            }
        }.getOrNull() ?: runCatching {
            val dir = File(app.filesDir, "bug_captures")
            dir.mkdirs()
            val file = File(dir, BugCapturePolicy.DOWNLOADS_FILE_NAME)
            file.writeText(text, Charsets.UTF_8)
            file.absolutePath
        }.getOrNull()
    }
}
