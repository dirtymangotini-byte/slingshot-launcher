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
        appVersion = "Slingshot 2.0.29 (43)",
        screenshotPath = "/data/user/0/com.mangotini.slingshot.debug/files/bug_captures/slingshot-bug-100.png",
    )

    @Test
    fun `debug guard and token rule`() {
        assertTrue(BugCapturePolicy.available(true))
        assertFalse(BugCapturePolicy.available(false))
        assertTrue(BugCapturePolicy.hasUploadToken("ghp_example"))
        assertFalse(BugCapturePolicy.hasUploadToken(""))
        assertFalse(BugCapturePolicy.hasUploadToken(null))
        assertTrue(BugCapturePolicy.hasUploadRepo("dirtymangotini-byte/slingshot-bug-reports"))
        assertFalse(BugCapturePolicy.hasUploadRepo(""))
        assertFalse(BugCapturePolicy.hasUploadRepo("dirtymangotini-byte"))
        assertFalse(BugCapturePolicy.hasUploadRepo("dirtymangotini-byte/"))
        assertTrue(BugCapturePolicy.canUpload(true, "token", "owner/repo"))
        assertFalse(BugCapturePolicy.canUpload(false, "token", "owner/repo"))
        assertFalse(BugCapturePolicy.canUpload(true, "", "owner/repo"))
        assertFalse(BugCapturePolicy.canUpload(true, "token", ""))
        assertEquals(BugCapturePolicy.TOKEN_MASK, BugCapturePolicy.maskedToken(true))
        assertEquals("", BugCapturePolicy.maskedToken(false))
        assertEquals("slingshot-bug-report.txt", BugCapturePolicy.DOWNLOADS_FILE_NAME)
        assertEquals("slingshot-bug-reports", BugCapturePolicy.BUG_REPORT_REPO.substringAfter("/"))
        assertEquals(
            "name=slingshot-bug-1.png&content_type=image%2Fpng&repository_id=42",
            BugCapturePolicy.attachmentUploadQuery("slingshot-bug-1.png", 42L),
        )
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
        assertTrue(body.contains("App: Slingshot 2.0.29 (43)"))
        assertTrue(body.contains(item.screenshotPath))
        val attached = BugCapturePolicy.issueBody(item, "https://github.com/user-attachments/assets/abc")
        assertTrue(attached.contains("![Screenshot](https://github.com/user-attachments/assets/abc)"))
        assertEquals("slingshot-bug-100.png", BugCapturePolicy.screenshotFileName(100))
    }

    @Test
    fun `multiple screenshots go into one issue body in capture order`() {
        val multi = item().copy(
            extraScreenshotPaths = listOf("/data/two.png", "/data/three.png"),
        )
        assertEquals(3, multi.screenshotPaths.size)
        val urls = listOf(
            "https://github.com/user-attachments/assets/one",
            "https://github.com/user-attachments/assets/two",
            "https://github.com/user-attachments/assets/three",
        )
        val body = BugCapturePolicy.issueBody(multi, urls)
        assertTrue(body.contains("Screenshots: 3"))
        assertTrue(body.contains("![Screenshot 1](https://github.com/user-attachments/assets/one)"))
        assertTrue(body.contains("![Screenshot 2](https://github.com/user-attachments/assets/two)"))
        assertTrue(body.contains("![Screenshot 3](https://github.com/user-attachments/assets/three)"))
        assertTrue(body.indexOf("Screenshot 1]") < body.indexOf("Screenshot 2]"))
        assertTrue(body.indexOf("Screenshot 2]") < body.indexOf("Screenshot 3]"))
        assertTrue(body.contains("Note: Drawer froze on swipe"))
        assertTrue(body.contains("Screenshot files on phone:"))
        assertTrue(body.contains("- /data/three.png"))
        assertTrue(body.contains(item().screenshotPath))
        val partial = BugCapturePolicy.issueBody(multi, listOf(urls[0], "", urls[2]))
        assertTrue(partial.contains("![Screenshot 1]("))
        assertFalse(partial.contains("![Screenshot 2]("))
        assertTrue(partial.contains("![Screenshot 3]("))
        assertTrue(partial.contains("- /data/two.png (not uploaded)"))
        val none = BugCapturePolicy.issueBody(multi, emptyList())
        assertFalse(none.contains("!["))
        assertTrue(none.contains("Screenshots: 3"))
    }

    @Test
    fun `bug capture note survives adding more screenshots and goes into the issue body`() {
        val multi = item().copy(
            note = "Drawer swipe went to Work after I added screens",
            extraScreenshotPaths = listOf("/data/two.png", "/data/three.png"),
        )
        val body = BugCapturePolicy.issueBody(
            multi,
            listOf(
                "https://github.com/user-attachments/assets/one",
                "https://github.com/user-attachments/assets/two",
                "https://github.com/user-attachments/assets/three",
            ),
        )
        assertTrue(body.contains("Screenshots: 3"))
        assertTrue(body.contains("Note: Drawer swipe went to Work after I added screens"))
        assertFalse(body.contains("(no note)"))

        // The note sheet is recreated for each added screen, so the note must live in the
        // pending session and not only in Compose state.
        val store = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/BugCaptureStore.kt").readText()
        listOf(
            "private const val KEY_NOTE = \"pending_note\"",
            "fun note(context: Context): String",
            "fun setNote(context: Context, note: String)",
            ".putString(KEY_NOTE, note)",
            ".remove(KEY_NOTE)",
            ".remove(KEY_NOTE).apply()",
        ).forEach { assertTrue("Missing pending note code: $it", store.contains(it)) }
        val activity = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/BugCaptureActivity.kt").readText()
        listOf(
            "mutableStateOf(BugCapturePending.note(context))",
            "BugCapturePending.setNote(context, next)",
        ).forEach { assertTrue("Missing note restore code: $it", activity.contains(it)) }
    }

    @Test
    fun `capture codec keeps extra screenshot paths and reads old lines`() {
        val multi = item().copy(extraScreenshotPaths = listOf("/data/two.png", "/data/three.png"))
        assertEquals(listOf(multi), BugCaptureCodec.decode(BugCaptureCodec.encode(listOf(multi))))
        val old = BugCaptureCodec.encode(listOf(item())).split("|").take(8).joinToString("|")
        assertEquals(listOf(item()), BugCaptureCodec.decode(old))
        val text = BugCapturePolicy.exportText(listOf(multi))
        assertTrue(text.contains("Screenshots:"))
        assertTrue(text.contains("- /data/three.png"))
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
        assertTrue(store.contains("if (!canUpload(context)) return null"))
        assertTrue(store.contains("object BugCaptureTokenStore"))
        assertTrue(store.contains("const val PREFS_NAME = \"slingshot_bug_token\""))
        assertTrue(store.contains("Context.MODE_PRIVATE"))
        assertTrue(store.contains("BugCapturePolicy.BUG_REPORT_REPO"))
        assertFalse(store.contains("BuildConfig.SLINGSHOT_BUG_REPORT"))
        assertTrue(store.contains("https://api.github.com/repos/\$repo/issues"))
        assertTrue(store.contains("BugCapturePolicy.USER_ASSET_UPLOAD_URL"))
        assertTrue(store.contains("uploadAttachment("))
        assertTrue(store.contains("uploadToRepoContents("))
        assertTrue(store.contains("BugCapturePolicy.issueBody(item, urls)"))
        assertTrue(store.contains("object BugCapturePending"))
        assertTrue(store.contains("object BugCaptureUiState"))
        assertTrue(activity.contains("BugCapturePending.paths(context)"))
        assertTrue(activity.contains("slingshot_bug_sheet_add_another"))
        assertTrue(activity.contains("slingshot_bug_sheet_one_screen"))
        assertTrue(activity.contains("slingshot_bug_sheet_send"))
        assertTrue(activity.contains("ContentScale.Crop"))
        assertTrue(activity.contains("ScreenshotThumb"))
        assertTrue(service.contains("BugCapturePending.add("))
        assertTrue(service.contains("BugCaptureUiState.sheetVisible"))
        assertTrue(store.contains("BugCaptureFile.saveDownloads(app, BugCapturePolicy.exportText(BugCaptureStore.items(app)))"))
        assertTrue(store.contains("TYPE_ACCESSIBILITY_OVERLAY").not())
        val settings = File("lawnchair/src/app/lawnchair/slingshot/bugcapture/SlingshotBugCaptureSettings.kt").readText()
        assertTrue(settings.contains("if (!BuildConfig.DEBUG) return"))
        assertTrue(settings.contains("OutlinedTextField"))
        assertTrue(settings.contains("PasswordVisualTransformation"))
        assertTrue(settings.contains("BugCaptureTokenStore.save"))
        assertTrue(settings.contains("BugCaptureTokenStore.clear"))
        assertTrue(settings.contains("BugCapturePolicy.maskedToken(true)"))
        assertTrue(settings.contains("slingshot_bug_no_token"))
        assertTrue(activity.contains("slingshot_bug_sheet_no_token"))
        assertTrue(activity.contains("DebugBugUploader.canUpload(context)"))
        val manifest = File("lawnchair/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("DebugBugAccessibilityService"))
        assertTrue(manifest.contains("android.permission.BIND_ACCESSIBILITY_SERVICE"))
        assertTrue(manifest.contains("BugCaptureActivity"))
        assertTrue(File("lawnchair/res/xml/slingshot_debug_bug_service.xml").exists())
        assertTrue(File("lawnchair/res/values/slingshot_bug_capture_strings.xml").exists())
        val gradle = File("build.gradle").readText()
        assertFalse(gradle.contains("SLINGSHOT_BUG_REPORT_TOKEN"))
        assertFalse(gradle.contains("SLINGSHOT_BUG_REPORT_REPO"))
        assertFalse(gradle.contains("SLINGSHOT_REQUIRE_BUG_REPORT_CONFIG"))
        assertEquals("dirtymangotini-byte/slingshot-bug-reports", BugCapturePolicy.BUG_REPORT_REPO)
        val workflow = File(".github/workflows/slingshot-build-release.yml").readText()
        assertTrue(workflow.contains("SLINGSHOT_BUG_REPORT_TOKEN: \${{ secrets.SLINGSHOT_BUG_REPORT_TOKEN }}"))
        assertTrue(workflow.contains("SLINGSHOT_BUG_REPORT_REPO: \${{ secrets.SLINGSHOT_BUG_REPORT_REPO }}"))
        assertFalse(workflow.contains("SLINGSHOT_REQUIRE_BUG_REPORT_CONFIG"))
        assertTrue(workflow.contains("bash scripts/ci-bug-upload-check.sh"))
        assertTrue(workflow.contains("Confirm the bug report token is not in the debug APK"))
        assertTrue(workflow.contains("zipfile.ZipFile"))
        assertTrue(workflow.contains("if token in data:"))
        assertFalse(workflow.contains("b\"SLINGSHOT_BUG_REPORT_TOKEN\""))
        assertFalse(workflow.contains("Confirm bug report secrets reached debug BuildConfig"))
        assertTrue(File("scripts/ci-bug-upload-check.sh").readText().contains("uploads.github.com/user-attachments/assets"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_bug_captures.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_bug_token.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_bug_pending.xml"))
        assertTrue(BackupPreview.EXCLUDED_PREFS_NAMES.contains("slingshot_bug_token.xml"))
        assertTrue(BackupPreview.EXCLUDED_PREFS_NAMES.contains("slingshot_bug_pending.xml"))
        assertFalse(File("res/xml/backupscheme.xml").readText().contains("slingshot_bug_token"))
        val areas = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        assertTrue(areas.contains("BugCapturePolicy.available(BuildConfig.DEBUG)"))
        assertTrue(areas.contains("destination = SlingshotBugCaptures"))
    }

    @Test
    fun `release workflow keeps APKs out of git and android-latest text only`() {
        val workflow = File(".github/workflows/slingshot-build-release.yml").readText()
        assertTrue(workflow.contains("VERSION: 2.0.45"))
        assertTrue(workflow.contains("BUILD_NUMBER: 60"))
        assertTrue(workflow.contains("Upload emulator screenshots"))
        assertTrue(workflow.contains("name: slingshot-emulator-screenshots"))
        assertTrue(workflow.contains("Confirm no Slingshot APK is committed to git history"))
        assertTrue(workflow.contains("git rev-list HEAD --objects"))
        assertFalse(workflow.contains("git rev-list --all --objects"))
        assertTrue(workflow.contains("apkUrl=%s"))
        assertTrue(workflow.contains("releases/download/v\${VERSION}/\${APP_NAME}-\${VERSION}-\${BUILD_TYPE}.apk"))
        assertTrue(workflow.contains("git add version.txt"))
        assertTrue(workflow.contains("APK found in the android-latest work tree; refusing to commit"))
        assertTrue(workflow.contains("APK staged for android-latest; refusing to commit"))
        assertFalse(workflow.contains("cp \"\$GITHUB_WORKSPACE/"))
        assertFalse(workflow.contains("slingshot-latest-"))
        val updater = File("lawnchair/src/app/lawnchair/slingshot/update/UpdateParser.kt").readText()
        assertTrue(updater.contains("releases/latest"))
        assertTrue(updater.contains("releases/download/"))
    }

    @Test
    fun `manual token is masked and the build never reads it`() {
        val masked = BugCapturePolicy.maskedToken(true)
        assertEquals("••••••••", masked)
        assertFalse(masked.contains("example"))
        assertEquals("", BugCapturePolicy.maskedToken(false))
        val gradle = File("build.gradle").readText()
        assertFalse(gradle.contains("System.getenv(\"SLINGSHOT_BUG_REPORT"))
        assertFalse(gradle.contains("buildConfigField \"String\", \"SLINGSHOT_BUG_REPORT"))
        assertTrue(gradle.contains("version = \"2.0.45\""))
        assertTrue(gradle.contains("versionCode 60"))
        val workflow = File(".github/workflows/slingshot-build-release.yml").readText()
        assertTrue(workflow.contains("Confirm no Slingshot APK is committed to git history"))
        assertTrue(workflow.contains("Confirm the bug report token is not in the debug APK"))
        assertTrue(workflow.contains("SLINGSHOT_BUG_REPORT_TOKEN"))
    }
}
