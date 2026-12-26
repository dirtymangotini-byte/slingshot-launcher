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

import app.lawnchair.backup.BackupPreview
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BugCaptureTest {

    private fun item() = BugCaptureItem(
        id = "bug-100",
        timeMillis = 1_790_000_000_000L,
        note = "Drawer froze on swipe",
        device = "Google Pixel 8 (Android API 35)",
        appVersion = "Slingshot 2.0.23 (37)",
        screenshotPath = "/data/user/0/com.mangotini.slingshot.debug/files/bug_captures/slingshot-bug-100.png",
    )

    @Test
    fun `debug guard and token rule`() {
        assertTrue(BugCapturePolicy.available(true))
        assertFalse(BugCapturePolicy.available(false))
        assertTrue(BugCapturePolicy.hasUploadToken("ghp_example"))
        assertFalse(BugCapturePolicy.hasUploadToken(""))
        assertFalse(BugCapturePolicy.hasUploadToken(null))
        assertEquals(280, BugCapturePolicy.note("x".repeat(500)).length)
        assertEquals("Drawer froze", BugCapturePolicy.note("  Drawer\n froze  "))
    }

    @Test
    fun `title device info and issue body include note time and phone`() {
        val item = item()
        assertEquals("[Bug capture] Drawer froze on swipe", BugCapturePolicy.title(item.note))
        assertEquals("[Bug capture] Bug without a note", BugCapturePolicy.title("  "))
        assertEquals("Google Pixel 8 (Android API 35)", BugCapturePolicy.deviceInfo("Google", "Pixel 8", 35))
        assertTrue(BugCapturePolicy.deviceInfo("", "", 35).startsWith("Unknown phone"))
        val body = BugCapturePolicy.issueBody(item)
        assertTrue(body.contains("Note: Drawer froze on swipe"))
        assertTrue(body.contains("Time: "))
        assertTrue(body.contains("Phone: Google Pixel 8 (Android API 35)"))
        assertTrue(body.contains("App: Slingshot 2.0.23 (37)"))
        assertTrue(body.contains(item.screenshotPath))
        assertEquals("slingshot-bug-100.png", BugCapturePolicy.screenshotFileName(100))
    }

    @Test
    fun `capture list round trip and export contain sent and local items`() {
        val local = item()
        val sent = item().copy(id = "bug-200", timeMillis = 1_790_100_000_000L, uploaded = true, issueUrl = "https://github.com/example/repo/issues/1")
        val list = listOf(sent, local)
        val decoded = BugCaptureCodec.decode(BugCaptureCodec.encode(list))
        assertEquals(list, decoded)
        assertTrue(BugCaptureCodec.decode(null).isEmpty())
        assertTrue(BugCaptureCodec.decode("broken").isEmpty())
        val text = BugCapturePolicy.exportText(list)
        assertTrue(text.contains("Drawer froze on swipe"))
        assertTrue(text.contains("Sent to GitHub: https://github.com/example/repo/issues/1"))
        assertTrue(text.contains("Sent to GitHub: no"))
        assertTrue(BugCapturePolicy.exportText(emptyList()).contains("(no captures)"))
    }

    @Test
    fun `release builds cannot show or save debug bug captures`() {
        val service = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/DebugBugAccessibilityService.kt").readText()
        assertTrue(service.contains("if (!BuildConfig.DEBUG)"))
        assertTrue(service.contains("WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY"))
        assertTrue(service.contains("takeScreenshot("))
        assertTrue(service.contains("BugCaptureActivity::class.java"))
        val activity = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/BugCaptureActivity.kt").readText()
        assertTrue(activity.contains("if (!BuildConfig.DEBUG)"))
        assertTrue(activity.contains("finish()"))
        val store = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/BugCaptureStore.kt").readText()
        assertTrue(store.contains("if (!BuildConfig.DEBUG) return emptyList()"))
        assertTrue(store.contains("if (!canUpload()) return null"))
        assertTrue(store.contains("https://api.github.com/repos/\$repo/issues"))
        assertTrue(store.contains("BugCaptureFile.saveDownloads(app, BugCapturePolicy.exportText(BugCaptureStore.items(app)))"))
        assertTrue(store.contains("TYPE_ACCESSIBILITY_OVERLAY").not())
        val settings = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/SlingshotBugCaptureSettings.kt").readText()
        assertTrue(settings.contains("if (!BuildConfig.DEBUG) return"))
        val manifest = File("lawnchair/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("DebugBugAccessibilityService"))
        assertTrue(manifest.contains("android.permission.BIND_ACCESSIBILITY_SERVICE"))
        assertTrue(manifest.contains("BugCaptureActivity"))
        assertTrue(File("lawnchair/res/xml/slingshot_debug_bug_service.xml").exists())
        val gradle = File("build.gradle").readText()
        assertTrue(gradle.contains("buildConfigField \"String\", \"SLINGSHOT_BUG_REPORT_TOKEN\""))
        assertTrue(gradle.contains("buildConfigField \"String\", \"SLINGSHOT_BUG_REPORT_REPO\""))
        val workflow = File(".github/workflows/slingshot-build-release.yml").readText()
        assertTrue(workflow.contains("SLINGSHOT_BUG_REPORT_TOKEN: \${{ secrets.SLINGSHOT_BUG_REPORT_TOKEN }}"))
        assertTrue(workflow.contains("SLINGSHOT_BUG_REPORT_REPO: \${{ secrets.SLINGSHOT_BUG_REPORT_REPO }}"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_bug_captures.xml"))
        val areas = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        assertTrue(areas.contains("BugCapturePolicy.available(BuildConfig.DEBUG)"))
        assertTrue(areas.contains("destination = SlingshotBugCaptures"))
    }
}
