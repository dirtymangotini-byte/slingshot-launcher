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

import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Slingshot 2.0.2: crash capture that works for startup crashes.
 *
 * [install] is called from LawnchairApp.attachBaseContext, before Application.onCreate and every
 * other part of the app, in every process. On an uncaught exception it:
 * 1. writes slingshot-crash.txt to the app's own files (files/crash/slingshot-crash.txt),
 * 2. writes slingshot-crash.txt to the public Downloads folder (MediaStore Downloads on Android
 *    10 and newer), so the user can open it from the phone's Files app with no root,
 * 3. posts the notification "Slingshot crashed, tap to view the error", which opens
 *    [SlingshotCrashActivity] with the text and a Copy button,
 * 4. hands the exception to the handler that was installed before this one (the 2.0.1 report
 *    handler, then the system default), so the process still ends as Android expects.
 */
object SlingshotCrashCapture {
    private const val TAG = "SlingshotCrash"

    const val CHANNEL_ID = "slingshot_crash"
    const val NOTIFICATION_ID = 0x51A5
    const val CRASH_DIR = "crash"

    // Text sent with the notification intent; above this size the screen reads the app file.
    private const val EXTRA_TEXT_LIMIT = 100_000

    private val installed = AtomicBoolean(false)
    private val handling = AtomicBoolean(false)
    private val channelCreated = AtomicBoolean(false)

    /** Installs the handler once per process. Safe to call from attachBaseContext. */
    @JvmStatic
    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                handle(context, thread, throwable)
            } catch (t: Throwable) {
                Log.e(TAG, "Crash capture failed", t)
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                Runtime.getRuntime().halt(10)
            }
        }
    }

    private fun handle(context: Context, thread: Thread, throwable: Throwable) {
        // A second crash while the first is being saved goes straight to the old handler.
        if (!handling.compareAndSet(false, true)) return
        val ctx = context.applicationContext ?: context
        val text = try {
            buildText(ctx, thread, throwable)
        } catch (t: Throwable) {
            "Slingshot crash report\nthread: ${thread.name}\n\n" + CrashReportText.stackTrace(throwable)
        }
        writeToAppFiles(ctx, text)
        writeToDownloads(ctx, text)
        postNotification(ctx, throwable, text)
    }

    private fun buildText(ctx: Context, thread: Thread, throwable: Throwable): String {
        val appName = runCatching { ctx.getString(R.string.derived_app_name) }.getOrDefault("Slingshot")
        return CrashReportText.build(
            time = CrashReportText.timestamp(System.currentTimeMillis()),
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidRelease = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            appName = appName,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            processName = processName(ctx),
            threadName = thread.name,
            throwable = throwable,
        )
    }

    private fun processName(ctx: Context): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            ctx.getSystemService(ActivityManager::class.java)?.runningAppProcesses
                ?.firstOrNull { it.pid == android.os.Process.myPid() }
                ?.processName
        } ?: ctx.packageName
    } catch (t: Throwable) {
        runCatching { ctx.packageName }.getOrDefault("unknown")
    }

    /** The copy in the app's own files, read by [SlingshotCrashActivity] after the process died. */
    fun crashFile(ctx: Context): File = File(File(ctx.filesDir, CRASH_DIR), CrashReportText.FILE_NAME)

    fun readCrashText(ctx: Context): String? = try {
        crashFile(ctx).takeIf { it.exists() }?.readText(Charsets.UTF_8)
    } catch (t: Throwable) {
        null
    }

    private fun writeToAppFiles(ctx: Context, text: String) {
        try {
            val dir = File(ctx.filesDir, CRASH_DIR)
            dir.mkdirs()
            crashFile(ctx).writeText(text, Charsets.UTF_8)
        } catch (t: Throwable) {
            Log.e(TAG, "Couldn't write crash text to the app files", t)
        }
    }

    /**
     * Writes the public Downloads copy. Android 10 and newer uses MediaStore Downloads (no
     * permission needed). Older versions write the public folder directly.
     */
    private fun writeToDownloads(ctx: Context, text: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeDownloadsMediaStore(ctx, text)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val file = File(dir, CrashReportText.FILE_NAME)
                file.writeText(text, Charsets.UTF_8)
                runCatching {
                    MediaScannerConnection.scanFile(
                        ctx,
                        arrayOf(file.absolutePath),
                        arrayOf(CrashReportText.MIME_TYPE),
                        null,
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Couldn't write crash text to Downloads", t)
        }
    }

    private fun writeDownloadsMediaStore(ctx: Context, text: String) {
        val resolver = ctx.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        // Replace our earlier crash file instead of letting the system rename it "(1)".
        val existing: Uri? = runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(CrashReportText.FILE_NAME),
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
                put(MediaStore.Downloads.DISPLAY_NAME, CrashReportText.FILE_NAME)
                put(MediaStore.Downloads.MIME_TYPE, CrashReportText.MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, CrashReportText.DOWNLOADS_RELATIVE_PATH)
                put(MediaStore.Downloads.IS_PENDING, 1)
            },
        )
        if (uri == null) {
            Log.e(TAG, "Couldn't create slingshot-crash.txt in Downloads")
            return
        }
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: Log.e(TAG, "Couldn't open slingshot-crash.txt in Downloads")
        if (existing == null) {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    private fun postNotification(ctx: Context, throwable: Throwable, text: String) {
        try {
            val manager = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (channelCreated.compareAndSet(false, true)) {
                val name = runCatching { ctx.getString(R.string.slingshot_crash_notification_channel) }
                    .getOrDefault("Slingshot crashes")
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_HIGH),
                )
            }
            val title = runCatching { ctx.getString(R.string.slingshot_crash_notification_title) }
                .getOrDefault("Slingshot crashed, tap to view the error")
            val shortText = "${throwable::class.java.name}: ${throwable.message ?: ""}".trim()
            val intent = Intent(ctx, SlingshotCrashActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (text.length <= EXTRA_TEXT_LIMIT) {
                intent.putExtra(SlingshotCrashActivity.EXTRA_TEXT, text)
            }
            val pending = PendingIntent.getActivity(
                ctx,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bug_notification)
                .setContentTitle(title)
                .setContentText(shortText)
                .setStyle(Notification.BigTextStyle().bigText(shortText))
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setCategory(Notification.CATEGORY_ERROR)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        } catch (t: Throwable) {
            Log.e(TAG, "Couldn't post the crash notification", t)
        }
    }
}
