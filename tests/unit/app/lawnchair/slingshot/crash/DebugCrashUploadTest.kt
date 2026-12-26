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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugCrashUploadTest {

    @Test
    fun `upload policy is debug only, respects the switch, network and saved report`() {
        assertTrue(DebugCrashUploadPolicy.shouldUpload(true, true, true, "Slingshot crash report", null))
        // Release builds never upload.
        assertFalse(DebugCrashUploadPolicy.shouldUpload(false, true, true, "Slingshot crash report", null))
        // Switch off sends nothing.
        assertFalse(DebugCrashUploadPolicy.shouldUpload(true, false, true, "Slingshot crash report", null))
        // No network waits for the next start.
        assertFalse(DebugCrashUploadPolicy.shouldUpload(true, true, false, "Slingshot crash report", null))
        // No crash file means nothing to send.
        assertFalse(DebugCrashUploadPolicy.shouldUpload(true, true, true, null, null))
        assertFalse(DebugCrashUploadPolicy.shouldUpload(true, true, true, "  ", null))
        // The same crash file is not sent again on every start.
        val hash = DebugCrashUploadPolicy.contentHash("Slingshot crash report")
        assertFalse(DebugCrashUploadPolicy.shouldUpload(true, true, true, "Slingshot crash report", hash))
        // A new crash file is sent once.
        assertTrue(DebugCrashUploadPolicy.shouldUpload(true, true, true, "new crash report", hash))
    }

    @Test
    fun `upload sends the existing crash text and nothing else`() {
        val text = "Slingshot crash report\ntime: 2026-12-26 10:22:45.329 +0000\ndevice: Samsung SM-S918B\n"
        assertEquals(text, DebugCrashUploadPolicy.body(text))
        assertEquals("https://paste.rs/abc123", DebugCrashUploadPolicy.parseUploadUrl("https://paste.rs/abc123\r\n"))
        assertEquals("https://paste.rs/abc123", DebugCrashUploadPolicy.parseUploadUrl("  https://paste.rs/abc123  "))
        assertEquals(null, DebugCrashUploadPolicy.parseUploadUrl("error"))
    }

    @Test
    fun `upload code, startup hook and UI are guarded by BuildConfig DEBUG`() {
        val upload = File("lawnchair/src/app/lawnchair/slingshot/crash/DebugCrashUpload.kt").readText()
        assertTrue(upload.contains("object DebugCrashUploader"))
        assertTrue(upload.contains("if (!BuildConfig.DEBUG) return"))
        assertTrue(upload.contains("DebugCrashUploadPolicy.shouldUpload(BuildConfig.DEBUG"))
        assertTrue(upload.contains("SlingshotCrashCapture.readCrashText(app)"))
        assertTrue(upload.contains("putString(KEY_LAST_HASH"))
        // The crash file is never deleted after upload.
        assertFalse(upload.contains("crashFile(app).delete"))
        assertFalse(upload.contains("delete()"))
        // The UI returns before rendering in release builds.
        val ui = upload.substringAfter("@Composable\nfun DebugCrashUploadPreference()")
        assertTrue(ui.contains("if (!BuildConfig.DEBUG) return"))
        assertTrue(upload.contains("stringResource(R.string.slingshot_debug_crash_upload)"))
        assertTrue(upload.contains("stringResource(R.string.slingshot_debug_crash_upload_desc)"))

        val app = File("lawnchair/src/app/lawnchair/LawnchairApp.kt").readText()
        assertTrue(app.contains("DebugCrashUploader.uploadOnStart(this)"))
        assertTrue(app.contains("if (isMainProcess)"))

        val area = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        assertTrue(area.contains("if (BuildConfig.DEBUG)"))
        assertTrue(area.contains("DebugCrashUploadPreference()"))
        assertTrue(area.contains("stringResource(R.string.slingshot_debug_section)"))

        // The release Your data help page does not mention or show the debug upload switch.
        val help = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotHelpScreens.kt").readText()
        assertFalse(help.contains("DebugCrashUploadPreference"))
        assertFalse(help.contains("slingshot_debug_crash_upload"))
        assertFalse(help.contains("debug_crash_upload"))

        // Switch default is on, in the existing perf preferences file (backup compatible).
        assertTrue(upload.contains("getBoolean(KEY_ENABLED, true)"))
        assertTrue(upload.contains("const val PREFS_NAME = SlingshotPerf.PREFS_NAME"))
    }
}
