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
package app.lawnchair.slingshot.feedback

import app.lawnchair.backup.BackupPreview
import java.io.File
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {

    private val env = FeedbackEnvironment(
        versionName = "2.0.21",
        versionCode = 35,
        device = "Samsung SM-S918B",
    )

    private val crash = "Slingshot crash report\ntime: 2026-12-26 12:00:00.000 +0000\nsample trace"

    private fun draft(message: String = "The launcher crashes when I open settings on my phone today") =
        FeedbackDraft(
            message = message,
            category = FeedbackCategory.BUG,
            replyNote = "my GitHub name is mango",
            includeDevice = true,
            includeCrash = true,
            crashText = crash,
        )

    @Test
    fun `issue title is short and starts with the feedback prefix and category`() {
        val title = FeedbackComposer.title(FeedbackCategory.BUG, "The launcher crashes when I open settings on my phone today")
        assertEquals("[Feedback] Bug: The launcher crashes when I open", title)
        assertTrue(title.length <= 80)

        assertEquals("[Feedback] Idea: Add a dark clock", FeedbackComposer.title(FeedbackCategory.IDEA, "Add a dark clock"))
        assertEquals("[Feedback] Other: Hello", FeedbackComposer.title(FeedbackCategory.OTHER, "  Hello  "))
        assertEquals("[Feedback] Idea: One two three four five six", FeedbackComposer.title(FeedbackCategory.IDEA, "One two three four five six seven"))
    }

    @Test
    fun `issue body has the message category reply note app version phone and crash text`() {
        val body = FeedbackComposer.issueBody(draft(), env)
        assertTrue(body.startsWith("The launcher crashes when I open settings on my phone today"))
        assertTrue(body.contains("Category: Bug"))
        assertTrue(body.contains("Reply note: my GitHub name is mango"))
        assertTrue(body.contains("App: Slingshot 2.0.21 (versionCode 35)"))
        assertTrue(body.contains("Phone: Samsung SM-S918B"))
        assertTrue(body.contains("Last crash log:\n$crash"))
        assertTrue(body.contains("---"))

        val noteOff = FeedbackComposer.issueBody(draft().copy(replyNote = "  "), env)
        assertFalse(noteOff.contains("Reply note:"))
    }

    @Test
    fun `issue URL pre-fills the right repository title and body`() {
        val url = FeedbackComposer.issueUrl(draft(), env)
        assertNotNull(url)
        val prefix = "https://github.com/dirtymangotini-byte/slingshot-launcher/issues/new?title="
        assertTrue(url!!.startsWith(prefix))
        assertTrue(url.contains("title=%5BFeedback%5D%20Bug%3A%20The%20launcher%20crashes%20when%20I%20open"))
        assertTrue(url.contains("&body="))
        assertFalse(url.contains(" "))
        assertFalse(url.contains("\n"))
        val titleParam = url.substringAfter("?title=").substringBefore("&body=")
        val bodyParam = url.substringAfter("&body=")
        assertEquals(
            "[Feedback] Bug: The launcher crashes when I open",
            URLDecoder.decode(titleParam, "UTF-8"),
        )
        assertEquals(
            FeedbackComposer.issueBody(draft(), env),
            URLDecoder.decode(bodyParam, "UTF-8"),
        )
    }

    @Test
    fun `include checkboxes control app version phone model and crash log`() {
        val allOff = FeedbackComposer.issueBody(draft().copy(includeDevice = false, includeCrash = false), env)
        assertFalse(allOff.contains("App: Slingshot"))
        assertFalse(allOff.contains("2.0.21"))
        assertFalse(allOff.contains("versionCode"))
        assertFalse(allOff.contains("Phone:"))
        assertFalse(allOff.contains("Samsung SM-S918B"))
        assertFalse(allOff.contains("Last crash log:"))
        assertFalse(allOff.contains("sample trace"))
        // The message, category and reply note still go in when both optional boxes are off.
        assertTrue(allOff.contains("The launcher crashes"))
        assertTrue(allOff.contains("Category: Bug"))
        assertTrue(allOff.contains("Reply note:"))

        val deviceOnly = FeedbackComposer.issueBody(draft().copy(includeCrash = false), env)
        assertTrue(deviceOnly.contains("App: Slingshot 2.0.21 (versionCode 35)"))
        assertTrue(deviceOnly.contains("Phone: Samsung SM-S918B"))
        assertFalse(deviceOnly.contains("Last crash log:"))
        assertFalse(deviceOnly.contains("sample trace"))

        val crashOnly = FeedbackComposer.issueBody(draft().copy(includeDevice = false), env)
        assertFalse(crashOnly.contains("App: Slingshot"))
        assertFalse(crashOnly.contains("Phone:"))
        assertTrue(crashOnly.contains("Last crash log:\n$crash"))

        val noCrashFile = FeedbackComposer.issueBody(draft().copy(crashText = null), env)
        assertFalse(noCrashFile.contains("Last crash log:"))
        assertTrue(noCrashFile.contains("App: Slingshot 2.0.21"))

        val preview = FeedbackComposer.preview(draft(), env)
        assertTrue(preview.startsWith("Title: [Feedback] Bug: The launcher crashes when I open"))
        assertTrue(preview.contains("Last crash log:\n$crash"))
        assertFalse(FeedbackComposer.preview(draft().copy(includeCrash = false), env).contains("sample trace"))
    }

    @Test
    fun `payload has no personal data fields`() {
        val body = FeedbackComposer.issueBody(draft(), env)
        val lower = body.lowercase()
        listOf(
            "installed app",
            "app list",
            "whatsapp",
            "telegram",
            "sms",
            "message from",
            "wifi",
            "wi-fi",
            "bluetooth",
            "location",
            "latitude",
            "longitude",
            "ssid",
        ).forEach { term -> assertFalse("Payload must not contain $term", lower.contains(term)) }

        // The composer is pure and the screen reads only the crash file, device model and version.
        val core = File("lawnchair/src/app/lawnchair/slingshot/feedback/Feedback.kt").readText()
        listOf("WifiManager", "BluetoothAdapter", "LocationManager", "packageManager", "MessageStore").forEach {
            assertFalse("Core feedback code must not read $it", core.contains(it))
        }
        val screen = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotFeedbackSettings.kt").readText()
        listOf("WifiManager", "BluetoothAdapter", "LocationManager", "packageManager", "MessageStore").forEach {
            assertFalse("Feedback screen must not read $it", screen.contains(it))
        }
    }

    @Test
    fun `empty or blank message cannot be sent`() {
        assertFalse(FeedbackComposer.canSend(""))
        assertFalse(FeedbackComposer.canSend("   \n\t  "))
        assertTrue(FeedbackComposer.canSend("x"))
        assertNull(FeedbackComposer.issueUrl(draft(""), env))
        assertNull(FeedbackComposer.issueUrl(draft("   "), env))
        assertEquals("", FeedbackComposer.title(FeedbackCategory.BUG, ""))
        assertEquals("", FeedbackComposer.preview(draft(""), env))
        assertEquals("", FeedbackComposer.uploadText(draft("  "), env))
    }

    @Test
    fun `debug upload text includes the issue title and body`() {
        val text = FeedbackComposer.uploadText(draft(), env)
        assertTrue(text.startsWith("[Feedback] Bug: The launcher crashes when I open"))
        assertTrue(text.contains(FeedbackComposer.issueBody(draft(), env)))
        assertTrue(FeedbackComposer.issueBody(draft(), env).contains("Last crash log:"))
    }

    @Test
    fun `typing in the note field works key by key and the preview never lays out a huge crash log`() {
        var note = ""
        for (ch in "my GitHub name is mango") {
            note = FeedbackInput.typeReplyNote(note, note + ch)
        }
        assertEquals("my GitHub name is mango", note)
        assertEquals(FeedbackInput.MAX_NOTE_LENGTH, FeedbackInput.typeReplyNote("", "x".repeat(999)).length)
        assertEquals("", FeedbackInput.clearNote())

        val hugeCrash = "crash line\n".repeat(20_000)
        val typed = FeedbackDraft(message = "Bug", replyNote = note, crashText = hugeCrash)
        val preview = FeedbackComposer.preview(FeedbackPreviewPolicy.forDisplay(typed), env)
        assertTrue(preview.length < FeedbackPreviewPolicy.MAX_CRASH_PREVIEW_CHARS + 1000)
        assertTrue(preview.contains(FeedbackPreviewPolicy.TRUNCATED_MARKER))
        assertTrue(preview.contains("Reply note: $note"))
        // The full crash log still goes into the issue text.
        assertTrue(FeedbackComposer.issueBody(typed, env).length > hugeCrash.length)

        val screen = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotFeedbackSettings.kt").readText()
        assertTrue(screen.contains("onValueChange = { replyNote = FeedbackInput.typeReplyNote(replyNote, it) }"))
        assertTrue(screen.contains("FeedbackPreviewPolicy.forDisplay(draft)"))
        assertTrue(screen.contains("remember(message, categoryName, replyNote, includeDevice, includeCrash, crashText, env)"))
        assertFalse(screen.contains("val preview = FeedbackComposer.preview(draft, env)"))
    }

    @Test
    fun `history keeps the last ten items with date category sent flag and text`() {
        val item = FeedbackHistoryItem(
            timeMillis = 1_790_000_000_000L,
            category = FeedbackCategory.IDEA,
            sent = true,
            detail = "https://example.test/abc",
            message = "Add a | special\nmessage",
        )
        val encoded = FeedbackHistory.encode(listOf(item))
        val decoded = FeedbackHistory.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(item, decoded[0])
        assertTrue(encoded.contains("|IDEA|1|"))
        assertFalse(encoded.contains("Add a | special"))

        var items = emptyList<FeedbackHistoryItem>()
        repeat(FeedbackHistory.MAX_ITEMS + 3) { index ->
            items = FeedbackHistory.add(
                items,
                FeedbackHistoryItem(index.toLong(), FeedbackCategory.OTHER, index % 2 == 0, "", "item $index"),
            )
        }
        assertEquals(FeedbackHistory.MAX_ITEMS, items.size)
        assertEquals("item ${FeedbackHistory.MAX_ITEMS + 2}", items.first().message)
        assertFalse(items.any { it.message == "item 0" })
        assertEquals(FeedbackHistory.MAX_ITEMS, FeedbackHistory.decode(FeedbackHistory.encode(items)).size)

        assertEquals(emptyList<FeedbackHistoryItem>(), FeedbackHistory.decode(null))
        assertEquals(emptyList<FeedbackHistoryItem>(), FeedbackHistory.decode("not a feedback item"))
        assertEquals(emptyList<FeedbackHistoryItem>(), FeedbackHistory.clear())
        assertTrue(FeedbackHistory.dateLabel(item.timeMillis).matches(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""")))
    }

    @Test
    fun `screen entry route strings and debug guard are wired`() {
        val screen = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotFeedbackSettings.kt").readText()
        assertTrue(screen.contains("R.string.slingshot_feedback_intro"))
        assertTrue(screen.contains("SlingshotCrashCapture.readCrashText(context)"))
        assertTrue(screen.contains("FeedbackComposer.issueUrl(draft, env)"))
        assertTrue(screen.contains("FeedbackFile.save(context, savedText)"))
        assertTrue(screen.contains("FeedbackStore.clear(context)"))
        assertTrue(screen.contains("mutableStateOf(true)"))
        assertTrue(screen.contains("R.string.slingshot_feedback_include_device"))
        assertTrue(screen.contains("R.string.slingshot_feedback_include_crash"))
        assertTrue(screen.contains("R.string.slingshot_feedback_privacy"))
        assertTrue(screen.contains("R.string.slingshot_feedback_preview_heading"))
        // Debug upload switch uses the same style, and returns before drawing in release builds.
        val debugUi = screen.substringAfter("@Composable\nfun DebugFeedbackUploadPreference()")
        assertTrue(debugUi.contains("if (!BuildConfig.DEBUG) return"))
        assertTrue(debugUi.contains("SwitchPreference("))
        assertTrue(screen.contains("if (BuildConfig.DEBUG)"))
        assertTrue(screen.contains("DebugFeedbackUploader.isEnabled(context)"))

        val store = File("lawnchair/src/app/lawnchair/slingshot/feedback/FeedbackStore.kt").readText()
        assertTrue(store.contains("DebugCrashUploader.uploadBlocking(text)"))
        assertTrue(store.contains("if (!BuildConfig.DEBUG) return null"))
        assertTrue(store.indexOf("if (!BuildConfig.DEBUG) return false") < store.indexOf("getBoolean(KEY_ENABLED"))
        assertTrue(store.contains("FILE_NAME = \"slingshot-feedback.txt\""))
        assertTrue(store.contains("DOWNLOADS_PATH_LABEL = \"Downloads/\$FILE_NAME\""))

        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("Tell me what is wrong or what you want. Nothing is sent until you press Send."))
        assertTrue(strings.contains("Slingshot does not include your app list, your messages, Wi-Fi or Bluetooth names, or your location."))
        assertTrue(strings.contains("Include app version and phone model"))
        assertTrue(strings.contains("Include my last crash log if there is one"))

        val areas = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettingsAreas.kt").readText()
        assertTrue(areas.contains("destination = SlingshotFeedback"))
        val routes = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceRoutes.kt").readText()
        assertTrue(routes.contains("slingshot-feedback"))
        val nav = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt").readText()
        assertTrue(nav.contains("SlingshotFeedbackPreference()"))
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("SettingDestination.FEEDBACK"))
        assertTrue(search.contains("R.string.slingshot_feedback_title"))

        // History and the debug switch are on-phone data, not launcher settings.
        assertTrue(BackupPreview.isSettingsEntry("slingshot_integrations.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_feedback.xml"))
        assertTrue(BackupPreview.EXCLUDED_PREFS_NAMES.contains("slingshot_feedback.xml"))
    }
}
