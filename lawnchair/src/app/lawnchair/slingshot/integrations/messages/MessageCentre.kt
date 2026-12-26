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

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64

/** Snooze choices shown in the message centre. */
enum class SnoozeChoice(val key: String) {
    FIFTEEN_MINUTES("15m"),
    ONE_HOUR("1h"),
    TONIGHT("tonight"),
    TOMORROW_MORNING("tomorrow"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): SnoozeChoice =
            entries.firstOrNull { it.key == key } ?: FIFTEEN_MINUTES
    }
}

/** Pure snooze time math. All times are local wall-clock times on this phone. */
object SnoozePlanner {

    const val TONIGHT_HOUR = 21
    const val MORNING_HOUR = 8

    fun until(
        choice: SnoozeChoice,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        customMillis: Long? = null,
    ): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return when (choice) {
            SnoozeChoice.FIFTEEN_MINUTES -> nowMillis + 15 * 60_000L
            SnoozeChoice.ONE_HOUR -> nowMillis + 60 * 60_000L
            SnoozeChoice.TONIGHT -> {
                val tonight = now.toLocalDate().atTime(LocalTime.of(TONIGHT_HOUR, 0)).atZone(zone)
                if (tonight.toInstant().toEpochMilli() > nowMillis) {
                    tonight.toInstant().toEpochMilli()
                } else {
                    // After 21:00, "tonight" means one hour from now.
                    nowMillis + 60 * 60_000L
                }
            }
            SnoozeChoice.TOMORROW_MORNING -> {
                val tomorrow = now.toLocalDate().plusDays(1)
                    .atTime(LocalTime.of(MORNING_HOUR, 0)).atZone(zone)
                tomorrow.toInstant().toEpochMilli()
            }
            SnoozeChoice.CUSTOM -> {
                val wanted = customMillis ?: (nowMillis + 60 * 60_000L)
                // A chosen time already past means the next day at that time.
                if (wanted > nowMillis) {
                    wanted
                } else {
                    val chosen = Instant.ofEpochMilli(wanted).atZone(zone)
                    var next = chosen.toLocalDate().plusDays(1)
                        .atTime(chosen.toLocalTime()).atZone(zone)
                    if (next.toInstant().toEpochMilli() <= nowMillis) {
                        next = chosen.toLocalDate().plusDays(2)
                            .atTime(chosen.toLocalTime()).atZone(zone)
                    }
                    next.toInstant().toEpochMilli()
                }
            }
        }
    }

    /** Friendly list of all standard choices, used by the picker and settings. */
    fun defaultChoices(): List<SnoozeChoice> = listOf(
        SnoozeChoice.FIFTEEN_MINUTES,
        SnoozeChoice.ONE_HOUR,
        SnoozeChoice.TONIGHT,
        SnoozeChoice.TOMORROW_MORNING,
    )
}

/** Conversation keys contain control characters; store them in preferences as URL-safe Base64. */
object ConversationKeys {
    fun storageKey(conversationKey: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(conversationKey.toByteArray(Charsets.UTF_8))

    fun fromStorage(storage: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(storage), Charsets.UTF_8)
    }.getOrNull()
}

/** Active snooze times: raw conversation key to end time, and package name to end time. */
data class SnoozeState(
    val conversations: Map<String, Long> = emptyMap(),
    val apps: Map<String, Long> = emptyMap(),
) {
    fun isConversationSnoozed(conversationKey: String, nowMillis: Long): Boolean =
        (conversations[conversationKey] ?: 0L) > nowMillis

    fun isAppSnoozed(packageName: String, nowMillis: Long): Boolean =
        (apps[packageName] ?: 0L) > nowMillis

    fun isSnoozed(conversation: Conversation, nowMillis: Long): Boolean =
        isConversationSnoozed(conversation.key, nowMillis) ||
            isAppSnoozed(conversation.packageName, nowMillis)

    /** Count of snoozes that have not ended yet. Apps with several chats count once. */
    fun activeCount(nowMillis: Long): Int =
        conversations.values.count { it > nowMillis } + apps.values.count { it > nowMillis }

    /** Removes ended snoozes. */
    fun withoutExpired(nowMillis: Long): SnoozeState = SnoozeState(
        conversations = conversations.filterValues { it > nowMillis },
        apps = apps.filterValues { it > nowMillis },
    )

    /** Time of the next snooze end, or null when nothing is snoozed. */
    fun nextExpiry(nowMillis: Long): Long? =
        (conversations.values + apps.values).filter { it > nowMillis }.minOrNull()

    fun withConversation(conversationKey: String, until: Long?): SnoozeState {
        val next = conversations.toMutableMap()
        if (until == null || until <= 0L) next.remove(conversationKey) else next[conversationKey] = until
        return copy(conversations = next)
    }

    fun withApp(packageName: String, until: Long?): SnoozeState {
        val next = apps.toMutableMap()
        if (until == null || until <= 0L) next.remove(packageName) else next[packageName] = until
        return copy(apps = next)
    }
}

/** Reads and writes the snooze sets kept in preferences. One alarm uses the same state. */
object SnoozeCodec {

    fun encode(state: SnoozeState): Pair<Set<String>, Set<String>> {
        val conversations = state.conversations.entries.map { (key, until) ->
            ConversationKeys.storageKey(key) + "|" + until
        }.toSet()
        val apps = state.apps.entries.map { (packageName, until) ->
            packageName + "|" + until
        }.toSet()
        return conversations to apps
    }

    fun decode(conversationEntries: Set<String>?, appEntries: Set<String>?): SnoozeState {
        val conversations = LinkedHashMap<String, Long>()
        conversationEntries.orEmpty().forEach { entry ->
            val split = entry.lastIndexOf('|')
            if (split <= 0) return@forEach
            val until = entry.substring(split + 1).toLongOrNull() ?: return@forEach
            val key = ConversationKeys.fromStorage(entry.substring(0, split)) ?: return@forEach
            if (until > 0L) conversations[key] = until
        }
        val apps = LinkedHashMap<String, Long>()
        appEntries.orEmpty().forEach { entry ->
            val split = entry.lastIndexOf('|')
            if (split <= 0) return@forEach
            val until = entry.substring(split + 1).toLongOrNull() ?: return@forEach
            val packageName = entry.substring(0, split)
            if (packageName.isNotBlank() && until > 0L) apps[packageName] = until
        }
        return SnoozeState(conversations, apps)
    }
}

/** Pure rules for which conversations the message centre shows. */
object MessageCentreRules {

    fun visible(
        conversations: List<Conversation>,
        snoozes: SnoozeState,
        nowMillis: Long,
        mutedConversations: Set<String> = emptySet(),
    ): List<Conversation> = conversations.filterNot {
        snoozes.isSnoozed(it, nowMillis) || it.key in mutedConversations
    }

    fun filterApp(conversations: List<Conversation>, packageName: String?): List<Conversation> =
        if (packageName.isNullOrBlank()) conversations
        else conversations.filter { it.packageName == packageName }

    /** Search sender name or message text. Case does not matter and the query is trimmed. */
    fun search(conversations: List<Conversation>, query: String): List<Conversation> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return conversations
        return conversations.filter { c ->
            c.conversationName.lowercase().contains(needle) ||
                c.snippet.lowercase().contains(needle)
        }
    }

    fun appChoices(conversations: List<Conversation>): List<Pair<String, String>> =
        conversations.map { it.packageName to it.appLabel }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }

    /** Count shown in the small home screen badge. One chat counts at least once. */
    fun badgeCount(conversations: List<Conversation>): Int =
        conversations.sumOf { it.unreadCount?.coerceAtLeast(1) ?: 1 }
}

/** Canned quick replies kept on the phone and included in launcher backups. */
object CannedReplies {

    val DEFAULTS: List<String> = listOf(
        "OK",
        "On my way",
        "Call you later",
        "Thanks!",
    )

    const val MAX_REPLIES = 12
    const val MAX_LENGTH = 200

    fun normalize(replies: List<String>): List<String> =
        replies.map { it.trim().take(MAX_LENGTH) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_REPLIES)

    fun add(replies: List<String>, reply: String): List<String> =
        normalize(replies + reply)

    fun remove(replies: List<String>, reply: String): List<String> =
        normalize(replies.filterNot { it == reply })

    fun update(replies: List<String>, old: String, new: String): List<String> =
        normalize(replies.map { if (it == old) new else it })

    /** URL-safe Base64 for each reply, joined by a bar. No JSON library is needed on this path. */
    fun encode(replies: List<String>): String = normalize(replies).joinToString("|") { reply ->
        Base64.getUrlEncoder().withoutPadding().encodeToString(reply.toByteArray(Charsets.UTF_8))
    }

    fun decode(text: String?): List<String> {
        if (text.isNullOrBlank()) return DEFAULTS
        val parts = text.split('|')
        val decoded = ArrayList<String>(parts.size)
        for (part in parts) {
            val value = runCatching {
                String(Base64.getUrlDecoder().decode(part), Charsets.UTF_8)
            }.getOrNull() ?: return DEFAULTS
            decoded.add(value)
        }
        val normalized = normalize(decoded)
        return if (normalized.isEmpty()) DEFAULTS else normalized
    }
}

/** What the message centre needs and what each state means, shown on the permission page. */
enum class CentreAccessState {
    /** The feature switch is off. Nothing is read. */
    OFF,

    /** The switch is on, but Android notification access is off. No messages show. */
    NEEDS_NOTIFICATION_ACCESS,

    /** Both are on. Messages can show. */
    READY,
}

enum class PermissionStatus { GRANTED, OFF, OPTIONAL_OFF }

data class PermissionLine(
    val status: PermissionStatus,
    val title: String,
    val why: String,
    val meaning: String,
)

object MessagePermissionPlanner {

    fun centreState(enabled: Boolean, notificationAccess: Boolean): CentreAccessState = when {
        !enabled -> CentreAccessState.OFF
        !notificationAccess -> CentreAccessState.NEEDS_NOTIFICATION_ACCESS
        else -> CentreAccessState.READY
    }

    fun notificationLine(granted: Boolean): PermissionLine = PermissionLine(
        status = if (granted) PermissionStatus.GRANTED else PermissionStatus.OFF,
        title = "Notification access",
        why = "Lets Slingshot read new message notifications from WhatsApp, Telegram, SMS and the other apps you include.",
        meaning = if (granted) {
            "On. The message centre can read message notifications."
        } else {
            "Off. The message centre cannot show any messages and the home badge stays empty."
        },
    )

    fun contactsLine(granted: Boolean): PermissionLine = PermissionLine(
        status = if (granted) PermissionStatus.GRANTED else PermissionStatus.OPTIONAL_OFF,
        title = "Contacts (optional)",
        why = "Used only to show the name and picture for a phone number in a message.",
        meaning = if (granted) {
            "On. Phone numbers can show the saved contact name and picture."
        } else {
            "Off. Messages still show. A phone number stays as a number, and the notification picture is used when one is there."
        },
    )
}
