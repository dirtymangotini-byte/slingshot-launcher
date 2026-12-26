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

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.livecards.SlingshotLiveCardsWidgetProvider
import java.util.concurrent.atomic.AtomicInteger

/** A parsed messaging notification plus the Android objects needed to open or reply to it. */
data class ParsedMessage(
    val record: NotificationRecord,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val replyTarget: ReplyTarget?,
)

/** Conversation row with the latest notification's open and reply handles. */
data class ConversationRow(
    val conversation: Conversation,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val replyTarget: ReplyTarget?,
)

/** Parses one Android notification into the pure record used by [MessageGrouper]. */
object MessageParser {

    fun parse(context: Context, sbn: StatusBarNotification): ParsedMessage? {
        val notification = sbn.notification
        val extras = notification.extras ?: return null
        val packageName = sbn.packageName
        if (packageName == context.packageName) return null
        if (!MessagingApps.isMessaging(packageName, notification.category)) return null

        val appLabel = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

        val groupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationName = rawTitle.ifBlank { appLabel }
        val text = messageText(notification, extras)
        val groupKey = sbn.groupKey?.takeIf { it.isNotBlank() }
        val id = sbn.key ?: (packageName + ":" + "${notification.`when`}" + ":" + conversationName)
        val number = notification.number.takeIf { it > 0 }

        val actions = notification.actions ?: emptyArray()
        val pureActions = actions.map { action ->
            val inputs = action.remoteInputs ?: emptyArray()
            val input = inputs.firstOrNull { it.resultKey?.isNotBlank() == true && it.allowFreeFormInput }
                ?: inputs.firstOrNull { it.resultKey?.isNotBlank() == true }
            ReplyAction(
                title = action.title?.toString().orEmpty(),
                resultKey = input?.resultKey,
                allowsFreeForm = input?.allowFreeFormInput == true,
                hasRemoteInput = inputs.isNotEmpty(),
                isReplySemantic = action.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY,
            )
        }
        val target = ReplyPlanner.pickReplyAction(pureActions)
        val replyAction = target?.let { actions.getOrNull(it.actionIndex) }

        val record = NotificationRecord(
            id = id,
            packageName = packageName,
            appLabel = appLabel,
            category = notification.category,
            groupKey = groupKey,
            conversationName = conversationName,
            text = text,
            time = notification.`when`.takeIf { it > 0 } ?: System.currentTimeMillis(),
            isGroupSummary = groupSummary,
            unreadCount = number,
            canReply = target != null,
        )
        return ParsedMessage(record, notification.contentIntent, replyAction, target)
    }

    private fun messageText(notification: Notification, extras: Bundle): String {
        val direct = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (direct.isNotBlank()) return direct
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        if (big.isNotBlank()) return big
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        lines?.lastOrNull()?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        // MessagingStyle stores messages as Parcelable Bundles; take the newest message text.
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        val last = messages?.lastOrNull() as? Bundle
        val lastText = last?.getCharSequence("text")?.toString()?.trim().orEmpty()
        return lastText.ifBlank { extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty() }
    }
}

/**
 * In-memory holder for the conversation list. Nothing here is written to disk or backups, so a
 * launcher restart clears the list. Only the per-app mute choices live in preferences.
 */
object MessageStore {

    private val entries = LinkedHashMap<String, ParsedMessage>()
    val revision = AtomicInteger(0)

    @Volatile
    var lastRemovedWasMessaging: Boolean = false

    @Synchronized
    fun onPosted(context: Context, sbn: StatusBarNotification): Boolean {
        if (!IntegrationPrefs.messagesEnabled(context)) return false
        val parsed = MessageParser.parse(context, sbn) ?: return false
        entries[parsed.record.id] = parsed
        changed(context)
        return true
    }

    @Synchronized
    fun onRemoved(context: Context, sbn: StatusBarNotification): Boolean {
        val id = sbn.key
        val wasSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val messaging = id != null && (entries.containsKey(id) ||
            MessagingApps.isMessaging(sbn.packageName, sbn.notification.category))
        if (id != null) entries.remove(id)
        lastRemovedWasMessaging = messaging && !wasSummary
        if (messaging) changed(context)
        return messaging
    }

    @Synchronized
    fun clearAll(context: Context) {
        if (entries.isEmpty()) return
        entries.clear()
        changed(context)
    }

    @Synchronized
    fun conversations(context: Context): List<ConversationRow> {
        val muted = IntegrationPrefs.mutedPackages(context)
        val grouped = MessageGrouper.group(entries.values.map { it.record }, muted)
        return grouped.map { conversation ->
            val latest = entries[conversation.latestId]
            ConversationRow(
                conversation = conversation,
                contentIntent = latest?.contentIntent,
                replyAction = latest?.replyAction,
                replyTarget = latest?.replyTarget,
            )
        }
    }

    /** Packages with active conversations, and labels, for the mute switches in settings. */
    @Synchronized
    fun activeApps(): List<Pair<String, String>> {
        val result = LinkedHashMap<String, String>()
        for (entry in entries.values) {
            if (entry.record.isGroupSummary) continue
            result.putIfAbsent(entry.record.packageName, entry.record.appLabel)
        }
        return result.map { it.key to it.value }.sortedBy { it.second.lowercase() }
    }

    /** Rebuild the widgets after a mute change or a settings toggle, without storing text. */
    fun refresh(context: Context) {
        changed(context.applicationContext)
    }

    private fun changed(context: Context) {
        revision.incrementAndGet()
        val appContext = context.applicationContext
        SlingshotMessagesWidgetProvider.notifyWidgets(appContext)
        SlingshotLiveCardsWidgetProvider.notifyWidgets(appContext)
    }
}

/** Builds and sends a RemoteInput reply through the notification's own action. */
object MessageReplySender {

    /**
     * Finds the RemoteInput that matches [target], adds the typed text with
     * RemoteInput.addResultsToIntent and fires the notification's own PendingIntent.
     */
    fun sendReply(
        context: Context,
        action: Notification.Action,
        target: ReplyTarget,
        text: String,
    ): Boolean {
        val replyText = text.trim()
        if (replyText.isEmpty()) return false
        val inputs = action.remoteInputs ?: return false
        val input: RemoteInput = inputs.firstOrNull { it.resultKey == target.resultKey }
            ?: inputs.firstOrNull { it.resultKey?.isNotBlank() == true }
            ?: return false
        val intent = Intent()
        val results = Bundle()
        for ((key, value) in ReplyPlanner.replyResult(input.resultKey, replyText)) {
            results.putCharSequence(key, value)
        }
        RemoteInput.addResultsToIntent(arrayOf(input), intent, results)
        return try {
            action.actionIntent.send(context, 0, intent)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
