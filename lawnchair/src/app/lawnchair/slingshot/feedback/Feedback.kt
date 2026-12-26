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

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/** The three feedback categories shown in the category picker. */
enum class FeedbackCategory(val label: String) {
    BUG("Bug"),
    IDEA("Idea"),
    OTHER("Other");

    companion object {
        fun fromName(name: String?): FeedbackCategory =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/** Values from the phone that can go in a feedback issue when the user leaves the box on. */
data class FeedbackEnvironment(
    val versionName: String,
    val versionCode: Int,
    val device: String,
)

/**
 * The feedback form state. Only these fields can go into the issue text. There is no field for
 * the app list, messages, Wi-Fi or Bluetooth names, or location, so they cannot leak into it.
 */
data class FeedbackDraft(
    val message: String,
    val category: FeedbackCategory = FeedbackCategory.BUG,
    val replyNote: String = "",
    val includeDevice: Boolean = true,
    val includeCrash: Boolean = true,
    val crashText: String? = null,
)

/**
 * Pure rules for the feedback screen: issue title, issue body, GitHub URL, preview and the
 * debug upload text. No Android classes, so the JVM tests can check every rule.
 */
/** 2.0.23: the note and message field limits, kept pure so typing can be unit tested. */
object FeedbackInput {
    const val MAX_MESSAGE_LENGTH = 4000
    const val MAX_NOTE_LENGTH = 200

    fun typeMessage(current: String, value: String): String = value.take(MAX_MESSAGE_LENGTH)
    fun typeReplyNote(current: String, value: String): String = value.take(MAX_NOTE_LENGTH)
    fun clearNote(): String = ""
}

/**
 * 2.0.23: the preview must never lay out a huge crash log on every keystroke. The full crash
 * text still goes into the issue; this short copy is only for the live preview block.
 */
object FeedbackPreviewPolicy {
    const val MAX_CRASH_PREVIEW_CHARS = 1200
    const val TRUNCATED_MARKER = "\n… crash log shortened in the preview. The full crash log is included when you send.…"

    fun forDisplay(draft: FeedbackDraft): FeedbackDraft {
        val crash = draft.crashText ?: return draft
        if (crash.length <= MAX_CRASH_PREVIEW_CHARS) return draft
        return draft.copy(
            crashText = crash.take(MAX_CRASH_PREVIEW_CHARS) + TRUNCATED_MARKER,
        )
    }
}

object FeedbackComposer {
    const val GITHUB_REPO = "dirtymangotini-byte/slingshot-launcher"
    const val ISSUE_BASE = "https://github.com/$GITHUB_REPO/issues/new"
    const val TITLE_PREFIX = "[Feedback] "
    const val MAX_TITLE_WORDS = 6
    const val MAX_TITLE_LENGTH = 80

    /** Send is enabled only when the message has text other than spaces. */
    fun canSend(message: String): Boolean = message.isNotBlank()

    /** "[Feedback] " plus the category and the first few words of the message. */
    fun title(category: FeedbackCategory, message: String): String {
        if (!canSend(message)) return ""
        val words = message.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val short = words.take(MAX_TITLE_WORDS).joinToString(" ").take(MAX_TITLE_LENGTH).trim()
        return TITLE_PREFIX + category.label + ": " + short
    }

    /**
     * The details block. It adds the category, an optional reply note, and only the checked
     * optional parts: app version, phone model and the last crash log if one exists.
     */
    fun details(draft: FeedbackDraft, env: FeedbackEnvironment): String = buildString {
        appendLine("Category: ${draft.category.label}")
        val note = draft.replyNote.trim()
        if (note.isNotEmpty()) appendLine("Reply note: $note")
        if (draft.includeDevice) {
            appendLine("App: Slingshot ${env.versionName} (versionCode ${env.versionCode})")
            appendLine("Phone: ${env.device.trim().ifEmpty { "Unknown phone" }}")
        }
        val crash = draft.crashText?.trim().orEmpty()
        if (draft.includeCrash && crash.isNotEmpty()) {
            appendLine()
            appendLine("Last crash log:")
            append(crash)
        }
    }

    /** The full GitHub issue body: the message, a divider, then the details block. */
    fun issueBody(draft: FeedbackDraft, env: FeedbackEnvironment): String {
        val text = draft.message.trim()
        val details = details(draft, env).trimEnd()
        return if (details.isBlank()) text else "$text\n\n---\n$details"
    }

    /** The GitHub new-issue URL with title and body pre-filled. Null when the message is empty. */
    fun issueUrl(draft: FeedbackDraft, env: FeedbackEnvironment): String? {
        if (!canSend(draft.message)) return null
        val title = encode(title(draft.category, draft.message))
        val body = encode(issueBody(draft, env))
        return "$ISSUE_BASE?title=$title&body=$body"
    }

    /** Exact text shown in the preview block: issue title, then issue body. */
    fun preview(draft: FeedbackDraft, env: FeedbackEnvironment): String {
        if (!canSend(draft.message)) return ""
        return "Title: ${title(draft.category, draft.message)}\n\n${issueBody(draft, env)}"
    }

    /** Text used by the debug-only direct upload path. */
    fun uploadText(draft: FeedbackDraft, env: FeedbackEnvironment): String =
        if (!canSend(draft.message)) "" else "${title(draft.category, draft.message)}\n\n${issueBody(draft, env)}"

    /** URL-safe query value: spaces become %20 so the URL reads the same in every browser. */
    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")
}

/** One feedback item kept on the phone for the history list. */
data class FeedbackHistoryItem(
    val timeMillis: Long,
    val category: FeedbackCategory,
    val sent: Boolean,
    val detail: String = "",
    val message: String = "",
)

/**
 * History rules and storage text. The last few items are kept as Base64 lines in one preference
 * string, so no JSON library is needed on this path and old history decodes safely.
 */
object FeedbackHistory {
    const val MAX_ITEMS = 10
    const val MAX_MESSAGE_LENGTH = 2000
    const val MAX_DETAIL_LENGTH = 500

    fun add(existing: List<FeedbackHistoryItem>, item: FeedbackHistoryItem): List<FeedbackHistoryItem> =
        (listOf(item) + existing).take(MAX_ITEMS)

    fun clear(): List<FeedbackHistoryItem> = emptyList()

    fun dateLabel(timeMillis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timeMillis))

    fun encode(items: List<FeedbackHistoryItem>): String = items.take(MAX_ITEMS).joinToString("\n") { item ->
        val time = item.timeMillis.toString()
        val category = item.category.name
        val sent = if (item.sent) "1" else "0"
        val detail = b64(item.detail.take(MAX_DETAIL_LENGTH))
        val message = b64(item.message.take(MAX_MESSAGE_LENGTH))
        "$time|$category|$sent|$detail|$message"
    }

    fun decode(text: String?): List<FeedbackHistoryItem> {
        if (text.isNullOrBlank()) return emptyList()
        val items = ArrayList<FeedbackHistoryItem>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('|', limit = 5)
            if (parts.size != 5) continue
            val time = parts[0].toLongOrNull() ?: continue
            val detail = unb64(parts[3]) ?: continue
            val message = unb64(parts[4]) ?: continue
            items += FeedbackHistoryItem(
                timeMillis = time,
                category = FeedbackCategory.fromName(parts[1]),
                sent = parts[2] == "1",
                detail = detail,
                message = message,
            )
        }
        return items.take(MAX_ITEMS)
    }

    private fun b64(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun unb64(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()
}
