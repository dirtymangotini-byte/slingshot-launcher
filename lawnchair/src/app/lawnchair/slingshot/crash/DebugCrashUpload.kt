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
package app.lawnchair.slingshot.crash

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.slingshot.perf.SlingshotPerf
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Pure rules for the debug-only crash upload. No Android classes so the JVM tests can check
 * the guards, the switch and the exact report text.
 */
object DebugCrashUploadPolicy {
    const val ENDPOINT = "https://paste.rs/"

    /** Upload only in debug builds, with the switch on, a network and a saved report. */
    fun shouldUpload(
        debugBuild: Boolean,
        switchOn: Boolean,
        hasNetwork: Boolean,
        crashText: String?,
        lastUploadedHash: String?,
    ): Boolean {
        if (!debugBuild || !switchOn || !hasNetwork) return false
        if (crashText.isNullOrBlank()) return false
        return contentHash(crashText) != lastUploadedHash
    }

    /** The request body is the existing crash report text and nothing else. */
    fun body(crashText: String): String = crashText

    /** Reads the URL returned by the paste server, or null when the reply is not a link. */
    fun parseUploadUrl(response: String?): String? =
        response?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("https://") || it.startsWith("http://") }

    fun contentHash(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Debug-build only: after a crash, on the next app start with a network, send the saved crash
 * report text once. Nothing is sent when the switch is off, and nothing here runs in a release
 * build because every entry point checks BuildConfig.DEBUG. The on-device crash file is kept.
 */
object DebugCrashUploader {
    private const val TAG = "SlingshotCrashUpload"
    const val PREFS_NAME = SlingshotPerf.PREFS_NAME
    const val KEY_ENABLED = "debug_crash_upload"
    const val KEY_LAST_HASH = "debug_crash_uploaded_hash"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean {
        if (!BuildConfig.DEBUG) return false
        return prefs(context).getBoolean(KEY_ENABLED, true)
    }

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Called from LawnchairApp.onCreate in the main process. Safe in release builds. */
    @JvmStatic
    fun uploadOnStart(context: Context) {
        if (!BuildConfig.DEBUG) return
        val app = context.applicationContext ?: context
        val crashText = SlingshotCrashCapture.readCrashText(app) ?: return
        val hasNetwork = hasNetwork(app)
        val p = prefs(app)
        val lastHash = p.getString(KEY_LAST_HASH, null)
        if (!DebugCrashUploadPolicy.shouldUpload(BuildConfig.DEBUG, isEnabled(app), hasNetwork, crashText, lastHash)) {
            return
        }
        Thread({
            try {
                val url = uploadBlocking(crashText)
                if (url != null) {
                    p.edit().putString(KEY_LAST_HASH, DebugCrashUploadPolicy.contentHash(crashText)).apply()
                    Log.i(TAG, "Debug crash report uploaded: $url")
                } else {
                    Log.w(TAG, "Debug crash upload got no URL")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Debug crash upload failed; will try on the next start", t)
            }
        }, "SlingshotCrashUpload").start()
    }

    private fun hasNetwork(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = manager.activeNetwork ?: return false
                val caps = manager.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                @Suppress("DEPRECATION")
                manager.activeNetworkInfo?.isConnected == true
            }
        } catch (t: Throwable) {
            false
        }
    }

    /** Sends the report text as a plain text body and returns the public link. */
    @JvmStatic
    fun uploadBlocking(crashText: String): String? {
        val conn = (URL(DebugCrashUploadPolicy.ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            setRequestProperty("User-Agent", "Slingshot-Debug-Crash/${BuildConfig.VERSION_NAME}")
        }
        try {
            val bytes = DebugCrashUploadPolicy.body(crashText).toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            if (code !in 200..299) return null
            val reply = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return DebugCrashUploadPolicy.parseUploadUrl(reply)
        } finally {
            conn.disconnect()
        }
    }
}

/** Advanced → Debug: debug-build only switch. Release builds render nothing. */
@Composable
fun DebugCrashUploadPreference() {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DebugCrashUploader.isEnabled(context)) }
    SwitchPreference(
        checked = enabled,
        onCheckedChange = {
            enabled = it
            DebugCrashUploader.setEnabled(context, it)
        },
        label = stringResource(R.string.slingshot_debug_crash_upload),
        description = stringResource(R.string.slingshot_debug_crash_upload_desc),
    )
}
