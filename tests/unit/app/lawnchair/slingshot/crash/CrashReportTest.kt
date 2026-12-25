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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportTest {

    private class SampleException(message: String, cause: Throwable? = null) :
        RuntimeException(message, cause)

    private fun report(throwable: Throwable): String = CrashReportText.build(
        time = "2026-12-25 12:47:05.123 +0000",
        device = "samsung SM-S918B",
        androidRelease = "17",
        sdkInt = 37,
        appName = "Slingshot",
        versionName = "2.0.2",
        versionCode = 16,
        processName = "com.android.launcher3",
        threadName = "main",
        throwable = throwable,
    )

    @Test
    fun `crash file name and Downloads path`() {
        assertEquals("slingshot-crash.txt", CrashReportText.FILE_NAME)
        assertEquals("Download/", CrashReportText.DOWNLOADS_RELATIVE_PATH)
        assertEquals("text/plain", CrashReportText.MIME_TYPE)
    }

    @Test
    fun `report has timestamp device android version app version process thread and full trace`() {
        val cause = IllegalStateException("root cause")
        val text = report(SampleException("boom", cause))

        assertTrue(text.startsWith(CrashReportText.HEADER))
        assertTrue(text.contains("time: 2026-12-25 12:47:05.123 +0000"))
        assertTrue(text.contains("device: samsung SM-S918B"))
        assertTrue(text.contains("android: 17 (SDK 37)"))
        assertTrue(text.contains("app: Slingshot 2.0.2 (versionCode 16)"))
        assertTrue(text.contains("process: com.android.launcher3"))
        assertTrue(text.contains("thread: main"))
        assertTrue(text.contains("SampleException: boom"))
        assertTrue(text.contains("Caused by: java.lang.IllegalStateException: root cause"))
        assertTrue(text.contains("at app.lawnchair.slingshot.crash.CrashReportTest"))
    }

    @Test
    fun `full stack trace is included without cutting it short`() {
        val text = CrashReportText.stackTrace(SampleException("x"))
        assertTrue(text.contains("SampleException: x"))
        assertTrue(text.contains("at app.lawnchair.slingshot.crash.CrashReportTest"))
    }

    @Test
    fun `timestamp is a full date and time with zone`() {
        val stamp = CrashReportText.timestamp(0L)
        assertTrue(
            Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3} [+-]\d{4}""").matches(stamp),
        )
    }
}
