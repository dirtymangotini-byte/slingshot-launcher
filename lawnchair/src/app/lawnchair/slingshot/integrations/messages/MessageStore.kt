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
        // Slingshot 2.0.32: the Message centre test notification comes from our own package.
        // Only a notification with the test flag and message category is read; all other
        // Slingshot notifications are still ignored.
        val ownTest = packageName == context.packageName
                && notification.category == MessagingApps.CATEGORY_MESSAGE
                && extras.getBoolean(MessageTestNotification.EXTRA_IS_TEST, false)
        if (packageName == context.packageName && !ownTest) return null
        if (!ownTest && !MessagingApps.isMessaging(packageName, notification.category, extraPackages)) {
            return null
        }

        val appLabel = runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

        val groupSummary = MessageRecordFactory.groupSummary(notification.flags)
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val contact = if (!groupSummary) ContactLookup.resolve(context, rawTitle) else null
        val groupKey = sbn.groupKey?.takeIf { it.isNotBlank() }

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

        val record = MessageRecordFactory.create(
            packageName = packageName,
            appLabel = appLabel,
            category = notification.category,
            groupKey = groupKey,
            rawTitle = rawTitle,
            contactName = contact?.name,
            groupSummary = groupSummary,
            directText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.map { it?.toString().orEmpty() },
            styleLastText = (extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle)
                ?.getCharSequence("text")?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            number = notification.number,
            whenMillis = notification.`when`,
            nowMillis = System.currentTimeMillis(),
            key = sbn.key,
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

    /** How far back archived messages show in the recent list when the message centre opens. */
    private const val ARCHIVE_LIST_AGE_MS = 7L * 24L * 60L * 60L * 1000L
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
        // 2.0.32: a test notification is not stored in the archive, so it does not stay behind.
        if (parsed.record.packageName != context.packageName) {
            runCatching { MessageStashStore.add(context.applicationContext, parsed.record) }
        }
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

    /**
     * Re-reads the message list after the user changes included apps or turns this on, and when
     * the message centre opens. Existing messages are picked up from two places where the
     * platform allows it: the on-phone archive (messages seen before) and the active
     * notifications the listener can read after it connects. Active notifications replace
     * their archived copy so reply and open actions stay available.
     */
    @Synchronized
    fun reloadFromActive(context: Context) {
        val app = context.applicationContext
        if (!IntegrationPrefs.messagesEnabled(app)) return
        entries.clear()
        val now = System.currentTimeMillis()
        val recentCutoff = now - ARCHIVE_LIST_AGE_MS
        // 1. Active notifications come first: they carry the open and reply actions.
        val activeThreads = HashSet<String>()
        val notifications = SlingshotMessagesListenerService.instance?.activeNotificationsSafely()
        if (notifications != null) {
            val extra = IntegrationPrefs.extraMessagePackages(app)
            for (sbn in notifications) {
                val parsed = MessageParser.parse(app, sbn, extra) ?: continue
                entries[parsed.record.id] = parsed
                if (!parsed.record.isGroupSummary) activeThreads.add(threadKey(parsed.record))
                if (parsed.record.packageName != app.packageName) {
                    runCatching { MessageStashStore.add(app, parsed.record) }
                }
            }
            entries.entries.removeAll { it.value.record.isGroupSummary }
        }
        // 2. Fill in threads that have no active notification from the on-phone archive.
        seedFromArchive(app, recentCutoff, activeThreads)
        changed(app)
    }

    /**
     * Loads archived messages into memory when nothing is loaded yet. The badge, the widgets
     * and the Message centre call this so rows show right after a launcher restart, before the
     * listener has connected again. Archive text stays only in memory here.
     */
    @Synchronized
    fun seedFromArchiveIfEmpty(context: Context) {
        if (entries.isNotEmpty()) return
        val app = context.applicationContext
        if (!IntegrationPrefs.messagesEnabled(app)) return
        seedFromArchive(app, System.currentTimeMillis() - ARCHIVE_LIST_AGE_MS, emptySet())
    }

    private fun seedFromArchive(
        app: Context,
        recentCutoff: Long,
        activeThreads: Set<String>,
    ) {
        for (saved in runCatching { MessageStashStore.messages(app) }.getOrDefault(emptyList())) {
            if (saved.time < recentCutoff) continue
            if (saved.text.isBlank()) continue
            val record = NotificationRecord(
                id = saved.id,
                packageName = saved.packageName,
                appLabel = saved.appLabel.ifBlank { saved.packageName },
                category = MessagingApps.CATEGORY_MESSAGE,
                groupKey = null,
                conversationName = saved.conversationName,
                text = saved.text,
                time = saved.time,
                isGroupSummary = false,
                unreadCount = null,
                canReply = false,
            )
            if (threadKey(record) in activeThreads || entries.containsKey(record.id)) continue
            entries[record.id] = ParsedMessage(
                record = record,
                contentIntent = null,
                replyAction = null,
                replyTarget = null,
            )
        }
    }

    private fun threadKey(record: NotificationRecord): String =
        record.packageName + "|" + record.conversationName.lowercase()

    @Synchronized
    fun conversations(context: Context): List<ConversationRow> {
        val app = context.applicationContext
        seedFromArchiveIfEmpty(app)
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
    fun allConversations(context: Context): List<Conversation> {
        seedFromArchiveIfEmpty(context.applicationContext)
        return MessageGrouper.group(entries.values.map { it.record })
    }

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
