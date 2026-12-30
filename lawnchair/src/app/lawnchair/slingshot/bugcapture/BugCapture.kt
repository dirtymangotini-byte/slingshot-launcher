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

import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/**
 * One debug-only bug capture: short note, one or more screenshot paths, device info and time.
 * A multi-screen capture keeps its first path in [screenshotPath] and the rest in
 * [extraScreenshotPaths]. [screenshotPaths] gives all of them in capture order.
 */
data class BugCaptureItem(
    val id: String,
    val timeMillis: Long,
    val note: String,
    val device: String,
    val appVersion: String,
    val screenshotPath: String,
    val extraScreenshotPaths: List<String> = emptyList(),
    val uploaded: Boolean = false,
    val issueUrl: String = "",
) {
    val screenshotPaths: List<String>
        get() = (listOf(screenshotPath) + extraScreenshotPaths).filter { it.isNotBlank() }
}

/** Pure rules for the debug-only floating bug button. No Android classes. */
object BugCapturePolicy {
    const val BUG_REPORT_REPO = "dirtymangotini-byte/slingshot-bug-reports"
    const val TITLE_PREFIX = "[Bug capture] "
    const val MAX_NOTE_LENGTH = 280
    const val MAX_TITLE_LENGTH = 90
    const val DOWNLOADS_FILE_NAME = "slingshot-bug-report.txt"
    const val SCREENSHOT_MIME_TYPE = "image/png"
    const val USER_ASSET_UPLOAD_URL = "https://uploads.github.com/user-attachments/assets"

    /** The button and everything behind it exists only for a debug build. */
    fun available(debugBuild: Boolean): Boolean = debugBuild

    fun hasUploadToken(token: String?): Boolean = !token.isNullOrBlank()

    /** Upload needs both values. Repo must be in owner/name form. */
    fun hasUploadRepo(repo: String?): Boolean {
        if (repo.isNullOrBlank()) return false
        val parts = repo.trim().split("/")
        return parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()
    }

    fun canUpload(debugBuild: Boolean, token: String?, repo: String?): Boolean =
        debugBuild && hasUploadToken(token) && hasUploadRepo(repo)

    /** Saved tokens are shown as a fixed mask. The real value is never shown again. */
    const val TOKEN_MASK = "••••••••"

    fun maskedToken(saved: Boolean): String = if (saved) TOKEN_MASK else ""

    /** Query for the GitHub user-attachments upload endpoint used by gh --attach. */
    fun attachmentUploadQuery(fileName: String, repoId: Long): String =
        "name=" + fileName + "&content_type=image%2Fpng&repository_id=" + repoId

    fun note(value: String): String = value.replace(Regex("\\s+"), " ").trim().take(MAX_NOTE_LENGTH)

    fun deviceInfo(manufacturer: String, model: String, sdk: Int): String =
        "${manufacturer.trim()} ${model.trim()}".trim().ifEmpty { "Unknown phone" } + " (Android API $sdk)"

    fun title(note: String): String {
        val clean = note(note)
        val short = clean.take(MAX_TITLE_LENGTH).trim().ifEmpty { "Bug without a note" }
        return TITLE_PREFIX + short
    }

    fun dateLabel(timeMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timeMillis))

    /**
     * Issue body for the private bug report repo with one screenshot. When screenshotUrl is
     * set, the screenshot is shown inline in the issue. If upload failed, the body keeps the
     * on-phone path.
     */
    fun issueBody(item: BugCaptureItem, screenshotUrl: String = ""): String =
        issueBody(item, if (screenshotUrl.isBlank()) emptyList() else listOf(screenshotUrl))

    /**
     * Issue body for the private bug report repo with one or more screenshots. Screenshot URLs
     * line up with [BugCaptureItem.screenshotPaths] by index. Each uploaded screenshot is shown
     * inline in capture order. A path with a blank URL is marked as not uploaded.
     */
    fun issueBody(item: BugCaptureItem, screenshotUrls: List<String>): String = buildString {
        appendLine("Captured from the Slingshot debug floating bug button.")
        appendLine()
        val paths = item.screenshotPaths
        val urls = screenshotUrls.map { it.trim() }
        val single = paths.size <= 1 && urls.size <= 1
        if (single) {
            val url = urls.firstOrNull().orEmpty()
            if (url.isNotBlank()) {
                appendLine("![Screenshot](" + url + ")")
                appendLine()
            }
        } else {
            val count = maxOf(paths.size, urls.size)
            appendLine("Screenshots: " + count)
            appendLine()
            for (index in 0 until count) {
                val url = urls.getOrNull(index).orEmpty()
                if (url.isNotBlank()) {
                    appendLine("![Screenshot " + (index + 1) + "](" + url + ")")
                    appendLine()
                }
            }
        }
        appendLine("Note: " + item.note.ifBlank { "(no note)" })
        appendLine("Time: " + dateLabel(item.timeMillis))
        appendLine("Phone: " + item.device)
        appendLine("App: " + item.appVersion)
        if (single) {
            appendLine("Screenshot file on phone: " + item.screenshotPath)
        } else {
            appendLine("Screenshot files on phone:")
            paths.forEachIndexed { index, path ->
                val missing = urls.getOrNull(index).orEmpty().isBlank()
                appendLine("- " + path + (if (missing) " (not uploaded)" else ""))
            }
        }
    }.trimEnd()

    fun screenshotFileName(timeMillis: Long): String = "slingshot-bug-$timeMillis.png"

    fun exportText(items: List<BugCaptureItem>): String = buildString {
        appendLine("Slingshot debug bug captures")
        appendLine("Count: ${items.size}")
        appendLine()
        if (items.isEmpty()) {
            appendLine("(no captures)")
        } else {
            items.forEach { item ->
                appendLine("Time: " + dateLabel(item.timeMillis))
                appendLine("Note: " + item.note.ifBlank { "(no note)" })
                appendLine("Phone: " + item.device)
                appendLine("App: " + item.appVersion)
                val paths = item.screenshotPaths
                if (paths.size > 1) {
                    appendLine("Screenshots:")
                    paths.forEach { path -> appendLine("- " + path) }
                } else {
                    appendLine("Screenshot: " + item.screenshotPath)
                }
                appendLine("Sent to GitHub: " + if (item.uploaded) item.issueUrl else "no")
                appendLine()
            }
        }
    }
}

object BugCaptureCodec {
    private fun b64(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()

    fun encode(items: List<BugCaptureItem>): String = items.joinToString("\n") { item ->
        listOf(
            item.id,
            item.timeMillis.toString(),
            if (item.uploaded) "1" else "0",
            b64(item.issueUrl),
            b64(item.device),
            b64(item.appVersion),
            b64(item.screenshotPath),
            b64(item.note),
            b64(item.extraScreenshotPaths.joinToString("\n")),
        ).joinToString("|")
    }

    fun decode(text: String?): List<BugCaptureItem> {
        if (text.isNullOrBlank()) return emptyList()
        val result = ArrayList<BugCaptureItem>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('|', limit = 9)
            if (parts.size != 8 && parts.size != 9) continue
            val time = parts[1].toLongOrNull() ?: continue
            val issue = unb64(parts[3]) ?: continue
            val device = unb64(parts[4]) ?: continue
            val version = unb64(parts[5]) ?: continue
            val screenshot = unb64(parts[6]) ?: continue
            val note = unb64(parts[7]) ?: continue
            val extra = if (parts.size == 9) {
                (unb64(parts[8]) ?: "").split("\n").filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            result += BugCaptureItem(
                id = parts[0],
                timeMillis = time,
                note = note,
                device = device,
                appVersion = version,
                screenshotPath = screenshot,
                extraScreenshotPaths = extra,
                uploaded = parts[2] == "1",
                issueUrl = issue,
            )
        }
        return result.sortedByDescending { it.timeMillis }
    }
}
