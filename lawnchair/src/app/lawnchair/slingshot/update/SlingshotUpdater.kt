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
package app.lawnchair.slingshot.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.android.launcher3.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-app update check for this app's own GitHub Releases.
 * Each release is tagged `v<version>` and holds one debug APK.
 *
 * Downloads must start under this app's own GitHub releases path, stay on https and GitHub hosts
 * through redirects, fit the size cap, and match the SHA-256 asset digest published by GitHub.
 */
object SlingshotUpdater {

    data class UpdateStatus(
        val release: ReleaseInfo?,
        val isNewer: Boolean,
        val currentVersionCode: Int,
        val currentVersionName: String,
    )

    private const val CACHE_PREFS = "slingshot_update_cache"

    /** How long one GitHub Releases check is reused by the settings banner and the update page. */
    const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L

    /**
     * The last saved check result for this exact installed build, or null when there is none
     * or it was saved for a different build.
     */
    @JvmStatic
    fun cached(context: Context): UpdateStatus? {
        val p = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        if (!p.contains("checkedAt")) return null
        if (p.getInt("currentVersionCode", -1) != BuildConfig.VERSION_CODE) return null
        if (p.getString("currentVersionName", null) != BuildConfig.VERSION_NAME) return null
        val release = p.getString("version", null)?.takeIf { it.isNotBlank() }?.let { version ->
            ReleaseInfo(
                tag = p.getString("tag", "") ?: "",
                version = version,
                versionCode = p.getInt("versionCode", 0),
                apkUrl = p.getString("apkUrl", null),
                apkName = p.getString("apkName", null),
                body = p.getString("body", "") ?: "",
                htmlUrl = p.getString("htmlUrl", "") ?: "",
                apkDigest = p.getString("apkDigest", null),
            )
        }
        return UpdateStatus(
            release = release,
            isNewer = p.getBoolean("isNewer", false),
            currentVersionCode = p.getInt("currentVersionCode", 0),
            currentVersionName = p.getString("currentVersionName", "") ?: "",
        )
    }

    /** True when a saved check exists for this build and is younger than [CACHE_TTL_MS]. */
    @JvmStatic
    @JvmOverloads
    fun isCacheFresh(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val p = context.applicationContext.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        if (!p.contains("checkedAt")) return false
        if (cached(context) == null) return false
        return (now - p.getLong("checkedAt", 0L)) in 0 until CACHE_TTL_MS
    }

    /**
     * Shared update check with a saved result. A fresh saved result is returned without any
     * network use. [force] always asks GitHub, as the update page does when it opens.
     */
    suspend fun checkCached(
        context: Context,
        force: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): Result<UpdateStatus> {
        val saved = cached(context)
        if (!force && saved != null && isCacheFresh(context, now)) return Result.success(saved)
        val result = check()
        result.onSuccess { saveCache(context, it, now) }
        return result
    }

    private fun saveCache(context: Context, status: UpdateStatus, now: Long) {
        val release = status.release
        val editor = context.applicationContext
            .getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putLong("checkedAt", now)
            .putInt("currentVersionCode", status.currentVersionCode)
            .putString("currentVersionName", status.currentVersionName)
            .putBoolean("isNewer", status.isNewer)
        if (release != null) {
            editor
                .putString("tag", release.tag)
                .putString("version", release.version)
                .putInt("versionCode", release.versionCode)
                .putString("apkUrl", release.apkUrl)
                .putString("apkName", release.apkName)
                .putString("body", release.body)
                .putString("htmlUrl", release.htmlUrl)
                .putString("apkDigest", release.apkDigest)
        }
        editor.apply()
    }

    suspend fun check(): Result<UpdateStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val json = httpGet(ReleaseParser.RELEASES_API, "application/vnd.github+json")
            val release = ReleaseParser.parseReleaseJson(json)
            val newer = release != null && ReleaseParser.isNewer(
                remoteCode = release.versionCode,
                remoteVersion = release.version,
                currentCode = BuildConfig.VERSION_CODE,
                currentVersion = BuildConfig.VERSION_NAME,
            )
            UpdateStatus(
                release = release,
                isNewer = newer,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
            )
        }
    }

    suspend fun download(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Always use our own fixed local name. The remote asset file name is never a path.
        val target = File(dir, ReleaseParser.apkAssetName(release.version))
        try {
            val url = release.apkUrl ?: error("Release has no APK asset")
            ReleaseParser.downloadUrlProblem(url)?.let { error(it) }
            ReleaseParser.digestProblem(release.apkDigest)?.let { error(it) }

            target.delete()
            val conn = openFollowingRedirects(url)
            try {
                if (conn.responseCode !in 200..299) error("Download failed: HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong
                if (total > ReleaseParser.MAX_APK_BYTES) {
                    error("Update APK is larger than ${ReleaseParser.MAX_APK_BYTES / (1024 * 1024)} MB; download refused")
                }
                var lastPercent = -1
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            if (copied + read > ReleaseParser.MAX_APK_BYTES) {
                                error(
                                    "Update APK is larger than ${ReleaseParser.MAX_APK_BYTES / (1024 * 1024)} MB; download refused",
                                )
                            }
                            out.write(buffer, 0, read)
                            copied += read
                            val pct = UpdateProgress.percent(copied, total)
                            if (pct != null && pct != lastPercent) {
                                lastPercent = pct
                                // Runs on the main dispatcher; Compose state stays on the main thread.
                                UpdateProgress.deliver(onProgress, pct)
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            ReleaseParser.fileDigestProblem(target, release.apkDigest)?.let { error(it) }
            UpdateProgress.deliver(onProgress, 100)
            Result.success(target)
        } catch (c: CancellationException) {
            target.delete()
            throw c
        } catch (t: Throwable) {
            target.delete()
            Result.failure(t)
        }
    }

    /**
     * Opens [url] without automatic redirects, then follows each redirect only when it stays on
     * https and a GitHub release download host.
     */
    private fun openFollowingRedirects(url: String): HttpURLConnection {
        var current = url
        var redirects = 0
        while (true) {
            val conn = (URL(current).openConnection() as? HttpURLConnection)
                ?: error("Update download link is not an HTTP connection")
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/octet-stream")
            conn.setRequestProperty("User-Agent", "Slingshot/${BuildConfig.VERSION_NAME}")
            conn.connect()
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (redirects >= ReleaseParser.MAX_REDIRECTS) {
                    error("Too many redirects while downloading the update; download refused")
                }
                ReleaseParser.redirectProblem(current, location)?.let { error(it) }
                current = URI(current).resolve(location!!).toString()
                redirects++
                continue
            }
            return conn
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun httpGet(url: String, accept: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "Slingshot/${BuildConfig.VERSION_NAME}")
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) error("GitHub API returned HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
