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
package app.lawnchair.slingshot.integrations.messages

import java.util.Locale

/** One messaging notification, without any Android intent objects, so grouping is testable. */
data class NotificationRecord(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val category: String?,
    val groupKey: String?,
    val conversationName: String,
    val text: String,
    val time: Long,
    val isGroupSummary: Boolean,
    val unreadCount: Int?,
    val canReply: Boolean,
)

/** One unread conversation row shown in the Messages card and panel. */
data class Conversation(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val conversationName: String,
    val snippet: String,
    val time: Long,
    val unreadCount: Int?,
    val latestId: String,
    val canReply: Boolean,
) {
    val initial: String
        get() = conversationName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
}

/** Which apps count as messaging apps: known chat/SMS apps plus the message category. */
object MessagingApps {
    const val CATEGORY_MESSAGE = "msg"

    val KNOWN_PACKAGES: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.plus",
        "org.thunderdog.challegram",
        "org.thoughtcrime.securesms",
        "org.telegram.messenger.web",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.microsoft.teams",
        "com.facebook.orca",
        "com.instagram.android",
        "com.viber.voip",
        "com.discord",
        "com.slack",
        "com.snapchat.android",
        "com.google.android.apps.dynamite",
    )

    fun isMessaging(
        packageName: String,
        category: String?,
        extraPackages: Set<String> = emptySet(),
    ): Boolean = category == CATEGORY_MESSAGE || packageName in KNOWN_PACKAGES || packageName in extraPackages
}

/**
 * Pure grouping of notification records into unread conversations.
 *
 * Rules:
 * - A message notification counts once per notification id. Posting the same id again replaces it.
 * - Group summary notifications never make a row and never add another conversation. A summary count
 *   is used only for a matching conversation and only when it is higher than the child count.
 * - A conversation is removed when its last child notification is cancelled.
 * - Muted packages are left out completely.
 */
object MessageGrouper {

    fun group(
        records: List<NotificationRecord>,
        mutedPackages: Set<String> = emptySet(),
    ): List<Conversation> {
        // Same notification id posted again replaces the earlier record, so it is not counted twice.
        val unique = LinkedHashMap<String, NotificationRecord>()
        for (record in records) unique[record.id] = record

        val children = unique.values.filter {
            !it.isGroupSummary && it.packageName !in mutedPackages
        }
        val summaries = unique.values.filter {
            it.isGroupSummary && it.packageName !in mutedPackages
        }

        data class MutableConversation(
            val key: String,
            val packageName: String,
            var appLabel: String,
            var conversationName: String,
            var snippet: String,
            var time: Long,
            var unreadCount: Int?,
            var latestId: String,
            var canReply: Boolean,
            val groupKeys: MutableSet<String>,
        )

        val grouped = LinkedHashMap<String, MutableConversation>()
        for (record in children) {
            val name = record.conversationName.ifBlank { record.appLabel.ifBlank { record.packageName } }
            val group = record.groupKey?.takeIf { it.isNotBlank() }
            val key = record.packageName + "\u0000" + name + "\u0000" + (group ?: "")
            val existing = grouped[key]
            if (existing == null) {
                grouped[key] = MutableConversation(
                    key = key,
                    packageName = record.packageName,
                    appLabel = record.appLabel,
                    conversationName = name,
                    snippet = record.text,
                    time = record.time,
                    unreadCount = record.unreadCount?.takeIf { it > 0 },
                    latestId = record.id,
                    canReply = record.canReply,
                    groupKeys = mutableSetOf(group ?: "").also { if (group == null) it.remove("") },
                )
            } else {
                val isNewer = record.time >= existing.time
                if (isNewer) {
                    existing.appLabel = record.appLabel.ifBlank { existing.appLabel }
                    existing.conversationName = name
                    existing.snippet = record.text.ifBlank { existing.snippet }
                    existing.time = record.time
                    existing.latestId = record.id
                    existing.canReply = record.canReply || existing.canReply
                }
                val newCount = record.unreadCount?.takeIf { it > 0 }
                if (newCount != null) {
                    existing.unreadCount = maxOf(existing.unreadCount ?: 0, newCount)
                }
                if (group != null) existing.groupKeys.add(group)
            }
        }

        // Summary notifications update a matching conversation's count but never add a row.
        for (summary in summaries) {
            val summaryCount = summary.unreadCount?.takeIf { it > 0 } ?: continue
            val inApp = grouped.values.filter { it.packageName == summary.packageName }
            val matching = if (summary.groupKey.isNullOrBlank()) {
                inApp
            } else {
                inApp.filter { summary.groupKey in it.groupKeys }
            }.ifEmpty { inApp }
            // Only assign the summary total when it clearly belongs to one conversation.
            if (matching.size == 1) {
                val target = matching.first()
                target.unreadCount = maxOf(target.unreadCount ?: 0, summaryCount)
            }
        }

        return grouped.values
            .map {
                Conversation(
                    key = it.key,
                    packageName = it.packageName,
                    appLabel = it.appLabel,
                    conversationName = it.conversationName,
                    snippet = it.snippet,
                    time = it.time,
                    unreadCount = it.unreadCount,
                    latestId = it.latestId,
                    canReply = it.canReply,
                )
            }
            .sortedWith(compareByDescending<Conversation> { it.time }.thenBy { it.key.lowercase(Locale.US) })
    }

    /** Plain one-letter initial, for the row avatar. */
    fun initialFor(name: String): String =
        name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
}

/**
 * Pure part of the notification parse path: turns notification fields into a
 * [NotificationRecord]. The Android side reads the extras, flags and actions and passes the
 * plain values here, so the unit tests can cover the parse results without Android objects.
 */
object MessageRecordFactory {

    fun groupSummary(flags: Int): Boolean = (flags and 0x00000200) != 0 // Notification.FLAG_GROUP_SUMMARY

    fun conversationName(
        rawTitle: String,
        contactName: String?,
        appLabel: String,
        groupSummary: Boolean,
    ): String {
        val title = rawTitle.trim()
        if (groupSummary) return title.ifBlank { appLabel }
        return contactName?.trim()?.takeIf { it.isNotBlank() } ?: title.ifBlank { appLabel }
    }

    /** Text order: EXTRA_TEXT, EXTRA_BIG_TEXT, last of EXTRA_TEXT_LINES, newest MessagingStyle text, sub text. */
    fun messageText(
        direct: String?,
        big: String?,
        lines: List<String>?,
        styleLast: String?,
        subText: String?,
    ): String {
        direct?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        big?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        lines?.lastOrNull { it.isNotBlank() }?.trim()?.let { return it }
        styleLast?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        return subText?.trim().orEmpty()
    }

    fun create(
        packageName: String,
        appLabel: String,
        category: String?,
        groupKey: String?,
        rawTitle: String,
        contactName: String?,
        groupSummary: Boolean,
        directText: String?,
        bigText: String?,
        textLines: List<String>?,
        styleLastText: String?,
        subText: String?,
        number: Int?,
        whenMillis: Long,
        nowMillis: Long,
        key: String?,
        canReply: Boolean,
    ): NotificationRecord {
        val name = conversationName(rawTitle, contactName, appLabel, groupSummary)
        val text = if (groupSummary) {
            messageText(directText, bigText, textLines, styleLastText, subText)
        } else {
            messageText(directText, bigText, textLines, styleLastText, subText)
        }
        val time = whenMillis.takeIf { it > 0 } ?: nowMillis
        val id = key?.takeIf { it.isNotBlank() } ?: (packageName + ":" + time + ":" + name)
        return NotificationRecord(
            id = id,
            packageName = packageName,
            appLabel = appLabel,
            category = category,
            groupKey = groupKey,
            conversationName = name,
            text = text,
            time = time,
            isGroupSummary = groupSummary,
            unreadCount = number?.takeIf { it > 0 },
            canReply = canReply,
        )
    }
}

/** One row in "Which apps to include": packages with the same visible app name share one row. */
data class MessageAppChoice(val packages: List<String>, val label: String) {
    val primary: String get() = packages.first()
}

/**
 * Merges app rows by visible label. Samsung and Google both call their SMS app "Messages";
 * that must be one row, and the switch then includes or excludes both packages.
 */
fun mergeMessageAppChoices(apps: List<Pair<String, String>>): List<MessageAppChoice> {
    val byLabel = LinkedHashMap<String, Pair<String, MutableList<String>>>()
    for ((pkg, rawLabel) in apps) {
        val label = rawLabel.trim().ifBlank { pkg }
        val key = label.lowercase(Locale.US)
        val entry = byLabel.getOrPut(key) { label to ArrayList() }
        if (pkg !in entry.second) entry.second.add(pkg)
    }
    return byLabel.values
        .map { (label, packages) -> MessageAppChoice(packages.toList(), label) }
        .sortedBy { it.label.lowercase(Locale.US) }
}
