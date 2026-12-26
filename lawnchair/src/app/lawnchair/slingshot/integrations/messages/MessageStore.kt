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
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.livecards.SlingshotLiveCardsWidgetProvider
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger

/** A parsed messaging notification plus the Android objects needed to open or reply to it. */
data class ParsedMessage(
    val record: NotificationRecord,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val replyTarget: ReplyTarget?,
    val photo: Bitmap? = null,
    val markAsReadAction: Notification.Action? = null,
    val canCancel: Boolean = false,
)

/** Conversation row with the latest notification's open and reply handles. */
data class ConversationRow(
    val conversation: Conversation,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val replyTarget: ReplyTarget?,
    val photo: Bitmap? = null,
)

/** Parses one Android notification into the pure record used by [MessageGrouper]. */
object MessageParser {

    fun parse(
        context: Context,
        sbn: StatusBarNotification,
        extraPackages: Set<String> = emptySet(),
    ): ParsedMessage? {
        val notification = sbn.notification
        val extras = notification.extras ?: return null
        val packageName = sbn.packageName
        if (packageName == context.packageName) return null
        if (!MessagingApps.isMessaging(packageName, notification.category, extraPackages)) return null

        val appLabel = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

        val groupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val contact = if (!groupSummary) ContactLookup.resolve(context, rawTitle) else null
        val conversationName = contact?.name?.takeIf { it.isNotBlank() }
            ?: rawTitle.ifBlank { appLabel }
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
                isMarkAsRead = action.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ,
            )
        }
        val target = ReplyPlanner.pickReplyAction(pureActions)
        val replyAction = target?.let { actions.getOrNull(it.actionIndex) }
        val markIndex = ReplyPlanner.pickMarkAsReadAction(pureActions)
        val markAction = markIndex?.let { actions.getOrNull(it) }
        val canCancel = !groupSummary &&
            (notification.flags and Notification.FLAG_ONGOING_EVENT) == 0 &&
            (notification.flags and Notification.FLAG_NO_CLEAR) == 0
        val iconBitmap = if (!groupSummary) {
            runCatching {
                notification.getLargeIcon()?.loadDrawable(context)?.toBitmap(96, 96)
            }.getOrNull()
        } else {
            null
        }
        val photo = contact?.photo ?: iconBitmap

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
        return ParsedMessage(
            record = record,
            contentIntent = notification.contentIntent,
            replyAction = replyAction,
            replyTarget = target,
            photo = photo,
            markAsReadAction = markAction,
            canCancel = canCancel,
        )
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

fun interface MessageStoreListener {
    fun onMessagesChanged()
}

/**
 * In-memory holder for the conversation list. Nothing here is written to disk or backups, so a
 * launcher restart clears the list. Snooze, mute, included apps and canned replies live in the
 * integration preferences and go with launcher backups.
 */
object MessageStore {

    private val entries = LinkedHashMap<String, ParsedMessage>()
    private val listeners = CopyOnWriteArraySet<MessageStoreListener>()
    private val mainHandler = Handler(Looper.getMainLooper())
    val revision = AtomicInteger(0)

    @Volatile
    var lastRemovedWasMessaging: Boolean = false

    fun addListener(listener: MessageStoreListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: MessageStoreListener) {
        listeners.remove(listener)
    }

    @Synchronized
    fun onPosted(context: Context, sbn: StatusBarNotification): Boolean {
        if (!IntegrationPrefs.messagesEnabled(context)) return false
        val parsed = MessageParser.parse(
            context,
            sbn,
            IntegrationPrefs.extraMessagePackages(context),
        ) ?: return false
        entries[parsed.record.id] = parsed
        // 2.0.23: keep every seen message in the on-phone archive before the notification goes.
        runCatching { MessageStashStore.add(context.applicationContext, parsed.record) }
        changed(context)
        return true
    }

    @Synchronized
    fun onRemoved(context: Context, sbn: StatusBarNotification): Boolean {
        val id = sbn.key
        val wasSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val messaging = id != null && (entries.containsKey(id) ||
            MessagingApps.isMessaging(
                sbn.packageName,
                sbn.notification.category,
                IntegrationPrefs.extraMessagePackages(context),
            ))
        if (id != null) entries.remove(id)
        lastRemovedWasMessaging = messaging && !wasSummary
        if (messaging) changed(context)
        return messaging
    }

    @Synchronized
    fun clearAll(context: Context) {
        entries.clear()
        changed(context)
    }

    /** Re-reads the active notifications after the user changes included apps or turns this on. */
    @Synchronized
    fun reloadFromActive(context: Context) {
        val app = context.applicationContext
        if (!IntegrationPrefs.messagesEnabled(app)) return
        val notifications = SlingshotMessagesListenerService.instance?.activeNotificationsSafely()
        if (notifications == null) return
        entries.clear()
        val extra = IntegrationPrefs.extraMessagePackages(app)
        for (sbn in notifications) {
            val parsed = MessageParser.parse(app, sbn, extra) ?: continue
            entries[parsed.record.id] = parsed
            runCatching { MessageStashStore.add(app, parsed.record) }
        }
        changed(app)
    }

    @Synchronized
    fun conversations(context: Context): List<ConversationRow> {
        val app = context.applicationContext
        val hidden = IntegrationPrefs.mutedPackages(app) +
            IntegrationPrefs.excludedMessagePackages(app)
        val grouped = MessageGrouper.group(entries.values.map { it.record }, hidden)
        val now = System.currentTimeMillis()
        val snoozes = IntegrationPrefs.snoozeState(app)
        val mutedThreads = IntegrationPrefs.mutedConversations(app)
        val visible = MessageCentreRules.visible(grouped, snoozes, now, mutedThreads)
        return visible.mapNotNull { conversation ->
            val latest = entries[conversation.latestId] ?: return@mapNotNull null
            ConversationRow(
                conversation = conversation,
                contentIntent = latest.contentIntent,
                replyAction = latest.replyAction,
                replyTarget = latest.replyTarget,
                photo = latest.photo,
            )
        }
    }

    /** All conversations before mute, snooze and app exclusion, used for labels and counts. */
    @Synchronized
    fun allConversations(context: Context): List<Conversation> =
        MessageGrouper.group(entries.values.map { it.record })

    @Synchronized
    fun unreadCount(context: Context): Int =
        MessageCentreRules.badgeCount(conversations(context).map { it.conversation })

    fun snoozedCount(context: Context): Int =
        IntegrationPrefs.snoozeState(context).activeCount(System.currentTimeMillis())

    /** Packages with active conversations, and labels, for the included apps and mute switches. */
    @Synchronized
    fun activeApps(): List<Pair<String, String>> {
        val result = LinkedHashMap<String, String>()
        for (entry in entries.values) {
            if (entry.record.isGroupSummary) continue
            result.putIfAbsent(entry.record.packageName, entry.record.appLabel)
        }
        return result.map { it.key to it.value }.sortedBy { it.second.lowercase() }
    }

    /** Labels for muted conversations in settings. */
    @Synchronized
    fun conversationLabels(context: Context): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (conversation in allConversations(context)) {
            result[conversation.key] = conversation.conversationName +
                " (" + conversation.appLabel + ")"
        }
        return result
    }

    /** Mark the latest notification as read after a reply, where the app allows it. */
    @Synchronized
    fun markRead(context: Context, latestId: String): Boolean {
        val parsed = entries[latestId] ?: return false
        val marked = MessageReadMarker.markRead(context, parsed)
        if (marked) {
            entries.remove(latestId)
            changed(context)
        }
        return marked
    }

    /** Rebuild the widgets, badge and open panel after a change, without storing text. */
    fun refresh(context: Context) {
        changed(context.applicationContext)
    }

    private fun changed(context: Context) {
        revision.incrementAndGet()
        val appContext = context.applicationContext
        SlingshotMessagesWidgetProvider.notifyWidgets(appContext)
        SlingshotLiveCardsWidgetProvider.notifyWidgets(appContext)
        mainHandler.post {
            for (listener in listeners) {
                runCatching { listener.onMessagesChanged() }
            }
        }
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

/**
 * Marks a message read after a reply. It first uses the app's own "mark as read" notification
 * action. When there is none, it cancels the notification if the app allows the user to dismiss
 * it (not ongoing and not no-clear). Some apps allow neither; then the message stays visible.
 */
object MessageReadMarker {
    fun markRead(context: Context, parsed: ParsedMessage): Boolean {
        val explicit = parsed.markAsReadAction
        if (explicit != null) {
            val sent = runCatching { explicit.actionIntent.send() }.isSuccess
            if (sent) return true
        }
        if (parsed.canCancel) {
            val service = SlingshotMessagesListenerService.instance ?: return false
            val canceled = runCatching { service.cancelNotification(parsed.record.id) }.isSuccess
            if (canceled) return true
        }
        return false
    }
}
