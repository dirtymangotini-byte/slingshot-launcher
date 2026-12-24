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
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-app update check for this app's own GitHub Releases.
 * Each release is tagged `v<version>` and holds one debug APK.
 */
object SlingshotUpdater {

    data class UpdateStatus(
        val release: ReleaseInfo?,
        val isNewer: Boolean,
        val currentVersionCode: Int,
        val currentVersionName: String,
    )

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
        runCatching {
            val url = release.apkUrl ?: error("Release has no APK asset")
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, release.apkName ?: ReleaseParser.apkAssetName(release.version))
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
            }
            conn.connect()
            if (conn.responseCode !in 200..299) error("Download failed: HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        copied += read
                        if (total > 0) onProgress(((copied * 100) / total).toInt().coerceIn(0, 100))
                    }
                }
            }
            conn.disconnect()
            onProgress(100)
            target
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
