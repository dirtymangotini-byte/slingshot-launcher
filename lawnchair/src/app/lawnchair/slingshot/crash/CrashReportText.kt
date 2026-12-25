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

import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Plain text crash log for the public Downloads folder. Pure Kotlin: no Android classes, so the
 * tests run on the JVM.
 */
object CrashReportText {
    /** Name of the file in the public Downloads folder and in the app's own files. */
    const val FILE_NAME = "slingshot-crash.txt"

    /** Relative path inside the shared storage: the public Downloads folder. */
    const val DOWNLOADS_RELATIVE_PATH = "Download/"

    const val MIME_TYPE = "text/plain"

    const val HEADER = "Slingshot crash report"

    /** Full date and time with time zone, fixed format so the text reads the same in any locale. */
    fun timestamp(nowMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(nowMillis))

    /** Full stack trace, including causes and suppressed exceptions. */
    fun stackTrace(throwable: Throwable): String {
        val writer = StringWriter()
        PrintWriter(writer).use { throwable.printStackTrace(it) }
        return writer.toString().trimEnd()
    }

    /** Builds the crash text: time, device, Android version, app version, process, thread, trace. */
    fun build(
        time: String,
        device: String,
        androidRelease: String,
        sdkInt: Int,
        appName: String,
        versionName: String,
        versionCode: Int,
        processName: String,
        threadName: String,
        throwable: Throwable,
    ): String = buildString {
        appendLine(HEADER)
        appendLine("time: $time")
        appendLine("device: $device")
        appendLine("android: $androidRelease (SDK $sdkInt)")
        appendLine("app: $appName $versionName (versionCode $versionCode)")
        appendLine("process: $processName")
        appendLine("thread: $threadName")
        appendLine()
        appendLine("stack trace:")
        append(stackTrace(throwable))
        appendLine()
    }
}
