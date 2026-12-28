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

import app.lawnchair.backup.BackupPreview
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.config.GestureHandlerOption
import app.lawnchair.gestures.config.gestureHandlerOptions
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageCentreTest {

    private val utc = ZoneId.of("UTC")

    private fun millis(text: String): Long =
        ZonedDateTime.of(
            text.substring(0, 4).toInt(),
            text.substring(5, 7).toInt(),
            text.substring(8, 10).toInt(),
            text.substring(11, 13).toInt(),
            text.substring(14, 16).toInt(),
            0,
            0,
            utc,
        ).toInstant().toEpochMilli()

    private fun conversation(
        key: String,
        pkg: String = "com.whatsapp",
        app: String = "WhatsApp",
        name: String = "Alex",
        text: String = "Hello",
        time: Long = 1000L,
        count: Int? = null,
    ) = Conversation(
        key = key,
        packageName = pkg,
        appLabel = app,
        conversationName = name,
        snippet = text,
        time = time,
        unreadCount = count,
        latestId = "id-$key",
        canReply = true,
    )

    @Test
    fun `snooze choices compute the right local time`() {
        val morning = millis("2026-12-26T10:00")
        assertEquals(morning + 15 * 60_000L, SnoozePlanner.until(SnoozeChoice.FIFTEEN_MINUTES, morning, utc))
        assertEquals(morning + 60 * 60_000L, SnoozePlanner.until(SnoozeChoice.ONE_HOUR, morning, utc))
        assertEquals(millis("2026-12-26T21:00"), SnoozePlanner.until(SnoozeChoice.TONIGHT, morning, utc))
        assertEquals(millis("2026-12-27T08:00"), SnoozePlanner.until(SnoozeChoice.TOMORROW_MORNING, morning, utc))

        val late = millis("2026-12-26T22:30")
        assertEquals(late + 60 * 60_000L, SnoozePlanner.until(SnoozeChoice.TONIGHT, late, utc))
        assertEquals(millis("2026-12-27T08:00"), SnoozePlanner.until(SnoozeChoice.TOMORROW_MORNING, late, utc))
    }

    @Test
    fun `chosen snooze time in the past moves to tomorrow and future stays`() {
        val now = millis("2026-12-26T10:00")
        val future = millis("2026-12-26T12:30")
        val past = millis("2026-12-26T08:15")
        assertEquals(future, SnoozePlanner.until(SnoozeChoice.CUSTOM, now, utc, future))
        assertEquals(millis("2026-12-27T08:15"), SnoozePlanner.until(SnoozeChoice.CUSTOM, now, utc, past))
        // Without a chosen time it falls back to one hour from now.
        assertEquals(now + 60 * 60_000L, SnoozePlanner.until(SnoozeChoice.CUSTOM, now, utc, null))
    }

    @Test
    fun `snoozed conversation leaves the list and returns when time is up`() {
        val now = millis("2026-12-26T10:00")
        val c = conversation("com.whatsapp\u0000Alex\u0000chat-1")
        val until = SnoozePlanner.until(SnoozeChoice.FIFTEEN_MINUTES, now, utc)
        val state = SnoozeState().withConversation(c.key, until)
        assertEquals(1, state.activeCount(now))
        assertTrue(MessageCentreRules.visible(listOf(c), state, now).isEmpty())
        assertTrue(MessageCentreRules.visible(listOf(c), state, until).contains(c))
        assertEquals(0, state.activeCount(until))
    }

    @Test
    fun `whole app snooze hides every conversation in that app only`() {
        val now = millis("2026-12-26T10:00")
        val wa = conversation("wa-1", pkg = "com.whatsapp", app = "WhatsApp")
        val tg = conversation("tg-1", pkg = "org.telegram.messenger", app = "Telegram")
        val until = SnoozePlanner.until(SnoozeChoice.ONE_HOUR, now, utc)
        val state = SnoozeState().withApp("com.whatsapp", until)
        val visible = MessageCentreRules.visible(listOf(wa, tg), state, now)
        assertEquals(listOf(tg), visible)
        assertTrue(MessageCentreRules.visible(listOf(wa, tg), state, until).size == 2)
    }

    @Test
    fun `mute hides a conversation or a whole app`() {
        val now = millis("2026-12-26T10:00")
        val first = conversation("thread-1", name = "Alex")
        val second = conversation("thread-2", name = "Sam")
        val third = conversation("thread-3", pkg = "org.telegram.messenger", app = "Telegram", name = "Jo")
        val mutedThread = MessageCentreRules.visible(
            listOf(first, second, third),
            SnoozeState(),
            now,
            mutedConversations = setOf("thread-1"),
        )
        assertEquals(listOf("thread-2", "thread-3"), mutedThread.map { it.key })
        val records = listOf(first, second, third).map { c ->
            NotificationRecord(
                id = c.latestId,
                packageName = c.packageName,
                appLabel = c.appLabel,
                category = "msg",
                groupKey = c.key,
                conversationName = c.conversationName,
                text = c.snippet,
                time = c.time,
                isGroupSummary = false,
                unreadCount = c.unreadCount,
                canReply = c.canReply,
            )
        }
        val afterAppMute = MessageGrouper.group(records, mutedPackages = setOf("org.telegram.messenger"))
        assertEquals(2, afterAppMute.size)
        assertTrue(afterAppMute.none { it.packageName == "org.telegram.messenger" })
    }

    @Test
    fun `snooze codec round trips keys with control characters and rejects junk`() {
        val key = "com.whatsapp\u0000Alex\u0000chat-1"
        val until = 1_800_000_000_000L
        val state = SnoozeState(
            conversations = mapOf(key to until),
            apps = mapOf("com.whatsapp" to until + 1000),
        )
        val (threadEntries, appEntries) = SnoozeCodec.encode(state)
        assertTrue(threadEntries.none { it.contains('\u0000') })
        val decoded = SnoozeCodec.decode(threadEntries + setOf("bad", "x|notanumber", "!!|123"), appEntries + "junk")
        assertEquals(until, decoded.conversations[key])
        assertEquals(until + 1000, decoded.apps["com.whatsapp"])
        assertEquals(1, decoded.conversations.size)
        assertEquals(1, decoded.apps.size)
        assertEquals(until + 1000, decoded.nextExpiry(until))
        val cleaned = decoded.withoutExpired(until + 1000)
        assertTrue(cleaned.conversations.isEmpty())
        assertTrue(cleaned.apps.isEmpty())
    }

    @Test
    fun `next expired snooze time drives the one alarm and null means cancel`() {
        val now = 1000L
        val state = SnoozeState(
            conversations = mapOf("a" to 5000L, "b" to 3000L),
            apps = mapOf("com.whatsapp" to 4000L, "old" to 900L),
        )
        assertEquals(3000L, state.nextExpiry(now))
        assertNull(SnoozeState().nextExpiry(now))
        assertNull(SnoozeState(apps = mapOf("old" to now)).nextExpiry(now))
    }

    @Test
    fun `message centre search filters sender and text and is kept local`() {
        val rows = listOf(
            conversation("1", name = "Alex", text = "Dinner at 8?"),
            conversation("2", name = "Sam", text = "See you soon"),
            conversation("3", pkg = "com.slack", app = "Slack", name = "Work", text = "Meeting notes"),
        )
        assertEquals(listOf("1"), MessageCentreRules.search(rows, "dinner").map { it.key })
        assertEquals(listOf("2"), MessageCentreRules.search(rows, "  SAM ").map { it.key })
        assertEquals(listOf("3"), MessageCentreRules.search(rows, "NOTES").map { it.key })
        assertEquals(rows, MessageCentreRules.search(rows, "   "))
        assertTrue(MessageCentreRules.search(rows, "nobody").isEmpty())
        assertEquals(listOf("3"), MessageCentreRules.filterApp(rows, "com.slack").map { it.key })
        assertEquals(rows, MessageCentreRules.filterApp(rows, null))
        assertEquals(3, MessageCentreRules.badgeCount(rows))
        assertEquals(8, MessageCentreRules.badgeCount(listOf(conversation("x", count = 5), conversation("y", count = 3))))
        assertEquals(
            listOf("Slack" to "com.slack", "WhatsApp" to "com.whatsapp"),
            MessageCentreRules.appChoices(rows).map { it.second to it.first },
        )
    }

    @Test
    fun `canned replies have defaults and can be added edited and removed`() {
        assertEquals(CannedReplies.DEFAULTS, CannedReplies.decode(null))
        assertEquals(CannedReplies.DEFAULTS, CannedReplies.decode(""))
        assertEquals(CannedReplies.DEFAULTS, CannedReplies.decode("not json"))
        assertEquals(CannedReplies.DEFAULTS, CannedReplies.decode("[]"))
        val base = listOf("OK", "On my way")
        val added = CannedReplies.add(base, "  On my way  ")
        assertEquals(base, added)
        val withNew = CannedReplies.add(base, "  Thanks!  ")
        assertEquals(listOf("OK", "On my way", "Thanks!"), withNew)
        assertEquals(listOf("OK", "On my way", "See you"), CannedReplies.update(withNew, "Thanks!", "See you"))
        assertEquals(listOf("OK", "Thanks!"), CannedReplies.remove(withNew, "On my way"))
        val encoded = CannedReplies.encode(withNew)
        assertEquals(withNew, CannedReplies.decode(encoded))
        val many = (1..20).map { "Reply $it" }
        assertEquals(CannedReplies.MAX_REPLIES, CannedReplies.add(many.dropLast(1), "Last").size)
        assertTrue(CannedReplies.add(listOf("OK"), "   ").size == 1)
        assertTrue(CannedReplies.add(listOf("OK"), "x".repeat(500)).last().length == CannedReplies.MAX_LENGTH)
    }

    @Test
    fun `permission states show what is off and what it means`() {
        assertEquals(CentreAccessState.OFF, MessagePermissionPlanner.centreState(false, false))
        assertEquals(CentreAccessState.OFF, MessagePermissionPlanner.centreState(false, true))
        assertEquals(
            CentreAccessState.NEEDS_NOTIFICATION_ACCESS,
            MessagePermissionPlanner.centreState(true, false),
        )
        assertEquals(CentreAccessState.READY, MessagePermissionPlanner.centreState(true, true))

        val notificationOff = MessagePermissionPlanner.notificationLine(false)
        val notificationOn = MessagePermissionPlanner.notificationLine(true)
        assertEquals(PermissionStatus.OFF, notificationOff.status)
        assertEquals(PermissionStatus.GRANTED, notificationOn.status)
        assertTrue(notificationOff.meaning.contains("cannot show any messages"))
        assertTrue(notificationOn.meaning.contains("can read"))
        assertNotEquals(notificationOff.meaning, notificationOn.meaning)

        val contactsOff = MessagePermissionPlanner.contactsLine(false)
        val contactsOn = MessagePermissionPlanner.contactsLine(true)
        assertEquals(PermissionStatus.OPTIONAL_OFF, contactsOff.status)
        assertEquals(PermissionStatus.GRANTED, contactsOn.status)
        assertTrue(contactsOff.title.contains("optional"))
        assertTrue(contactsOff.meaning.contains("Messages still show"))
        assertTrue(contactsOn.meaning.contains("name and picture"))
    }

    @Test
    fun `notification parse path builds records from title text lines and MessagingStyle`() {
        val direct = MessageRecordFactory.create(
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = "msg",
            groupKey = "g1",
            rawTitle = "Alex",
            contactName = null,
            groupSummary = false,
            directText = "  Dinner at 8?  ",
            bigText = "Ignored big text",
            textLines = listOf("old", "new"),
            styleLastText = "style text",
            subText = "sub",
            number = 2,
            whenMillis = 5000L,
            nowMillis = 9000L,
            key = "0|com.whatsapp|1|null|1000",
            canReply = true,
        )
        assertEquals("0|com.whatsapp|1|null|1000", direct.id)
        assertEquals("Alex", direct.conversationName)
        assertEquals("Dinner at 8?", direct.text)
        assertEquals(5000L, direct.time)
        assertEquals(2, direct.unreadCount)
        assertTrue(direct.canReply)
        assertFalse(direct.isGroupSummary)

        // MessagingStyle notifications often have no EXTRA_TEXT: the newest style message text is used.
        val style = MessageRecordFactory.create(
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            category = "msg",
            groupKey = null,
            rawTitle = "+44 7700 900123",
            contactName = "Alex",
            groupSummary = false,
            directText = null,
            bigText = null,
            textLines = null,
            styleLastText = "See you soon",
            subText = null,
            number = 0,
            whenMillis = 0L,
            nowMillis = 9000L,
            key = null,
            canReply = false,
        )
        assertEquals("Alex", style.conversationName)
        assertEquals("See you soon", style.text)
        assertEquals(9000L, style.time)
        assertNull(style.unreadCount)
        assertTrue(style.id.startsWith("com.google.android.apps.messaging:"))

        assertEquals(
            "Big text",
            MessageRecordFactory.messageText(null, "Big text", listOf("old", "new"), "style", "sub"),
        )
        assertEquals(
            "new",
            MessageRecordFactory.messageText(null, null, listOf("old", "new"), "style", "sub"),
        )
        assertEquals("style", MessageRecordFactory.messageText(null, null, null, "style", "sub"))
        assertEquals("sub", MessageRecordFactory.messageText("  ", null, null, null, "sub"))

        val summary = MessageRecordFactory.create(
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = "msg",
            groupKey = "g1",
            rawTitle = "WhatsApp",
            contactName = "Alex",
            groupSummary = true,
            directText = "2 new messages",
            bigText = null,
            textLines = null,
            styleLastText = null,
            subText = null,
            number = 2,
            whenMillis = 6000L,
            nowMillis = 9000L,
            key = "summary",
            canReply = false,
        )
        assertEquals("WhatsApp", summary.conversationName)
        assertTrue(summary.isGroupSummary)
        assertTrue(MessageRecordFactory.groupSummary(0x00000200))
        assertFalse(MessageRecordFactory.groupSummary(0x00000010))

        val grouped = MessageGrouper.group(listOf(direct, summary))
        assertEquals(1, grouped.size)
        assertEquals("Dinner at 8?", grouped[0].snippet)
        assertEquals("Alex", grouped[0].conversationName)
        assertEquals(2, grouped[0].unreadCount)
    }

    @Test
    fun `message app rows merge by label so two Messages apps show once`() {
        val merged = mergeMessageAppChoices(
            listOf(
                "com.samsung.android.messaging" to "Messages",
                "com.google.android.apps.messaging" to "Messages",
                "com.whatsapp" to "WhatsApp",
                "com.whatsapp" to "WhatsApp",
            ),
        )
        assertEquals(2, merged.size)
        assertEquals("Messages", merged[0].label)
        assertEquals(
            listOf("com.samsung.android.messaging", "com.google.android.apps.messaging"),
            merged[0].packages,
        )
        assertEquals("WhatsApp", merged[1].label)
        assertEquals(listOf("com.whatsapp"), merged[1].packages)
        // A blank label falls back to the package name and is not merged with a real app.
        val fallback = mergeMessageAppChoices(listOf("com.a" to "", "com.b" to "  "))
        assertEquals(2, fallback.size)
    }

    @Test
    fun `message centre has one switch, picks up existing messages and explains when it is off`() {
        val settings = File(
            "lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt",
        ).readText()
        assertFalse(settings.contains("slingshot_page_show_messages"))
        assertFalse(settings.contains("showHomePage"))
        assertTrue(settings.contains("mergeMessageAppChoices"))
        assertTrue(settings.contains("SlingshotHomePages.setVisible(context, news = null, messages = checked)"))
        val activity = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt",
        ).readText()
        assertTrue(activity.contains("slingshot_mc_disabled_help"))
        assertTrue(activity.contains("slingshot_mc_turn_on"))
        assertTrue(activity.contains("slingshot_mc_grant_access"))
        assertTrue(activity.contains("MessageStore.reloadFromActive(context)"))
        val store = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        assertTrue(store.contains("MessageStashStore.messages(app)"))
        assertTrue(store.contains("ARCHIVE_LIST_AGE_MS"))
        assertTrue(store.contains("activeNotificationsSafely"))
        val integrations = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/Integrations.kt",
        ).readText()
        assertTrue(integrations.contains("requestRebind"))
        assertTrue(integrations.contains("onMessagesEnabledChanged"))
        val pages = File(
            "lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt",
        ).readText()
        assertTrue(pages.contains("IntegrationPrefs.messagesEnabled(context)"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertFalse(strings.contains("name=\"slingshot_page_show_messages\""))
        assertTrue(strings.contains("name=\"slingshot_mc_disabled\""))
        assertTrue(strings.contains("name=\"slingshot_mc_turn_on\""))
    }

    @Test
    fun `message parsing recognizes all named apps and extra apps but not ordinary apps`() {
        listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.thunderdog.challegram",
            "org.thoughtcrime.securesms",
            "com.facebook.orca",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.viber.voip",
            "com.discord",
            "com.slack",
        ).forEach { pkg ->
            assertTrue("Expected messaging app $pkg", MessagingApps.isMessaging(pkg, null))
        }
        assertTrue(MessagingApps.isMessaging("com.example.chat", MessagingApps.CATEGORY_MESSAGE))
        assertTrue(MessagingApps.isMessaging("com.mango.custom", null, setOf("com.mango.custom")))
        assertFalse(MessagingApps.isMessaging("com.mango.custom", null))
        assertFalse(MessagingApps.isMessaging("com.example.shop", "promo", setOf("com.mango.custom")))
        assertTrue(ContactLookup.looksLikePhoneNumber("+44 7700 900123"))
        assertTrue(ContactLookup.looksLikePhoneNumber("12345"))
        assertFalse(ContactLookup.looksLikePhoneNumber("Alex"))
        assertFalse(ContactLookup.looksLikePhoneNumber("12"))
    }

    @Test
    fun `parser picks the mark as read action and never invents a reply action`() {
        val actions = listOf(
            ReplyAction("Reply", "reply_key", true, true, true),
            ReplyAction("Mark as read", null, false, false, false, isMarkAsRead = true),
        )
        assertEquals(1, ReplyPlanner.pickMarkAsReadAction(actions))
        assertNull(ReplyPlanner.pickMarkAsReadAction(actions.take(1)))
        assertEquals("reply_key", ReplyPlanner.pickReplyAction(actions)?.resultKey)
        assertNull(ReplyPlanner.pickReplyAction(emptyList()))
        val parser = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        listOf(
            "SEMANTIC_ACTION_MARK_AS_READ",
            "ContactLookup.resolve",
            "getLargeIcon",
            "FLAG_ONGOING_EVENT",
            "FLAG_NO_CLEAR",
            "clearAll",
        ).forEach { piece -> assertTrue("Missing parser part $piece", parser.contains(piece)) }
    }

    @Test
    fun `gesture, shortcut and settings routes are added without removing old slots`() {
        val config = GestureHandlerConfig.OpenMessageCentre
        assertEquals(com.android.launcher3.R.string.gesture_handler_open_message_centre, config.labelRes)
        assertEquals(com.android.launcher3.R.drawable.ic_message, config.iconRes)
        assertTrue(config.isExternallyInvokable())
        val configSource = File(
            "lawnchair/src/app/lawnchair/gestures/config/GestureHandlerConfig.kt",
        ).readText()
        assertTrue(configSource.contains("@SerialName(\"openMessageCentre\")"))
        assertTrue(gestureHandlerOptions.contains(GestureHandlerOption.OpenMessageCentre))
        assertTrue(gestureHandlerOptions.contains(GestureHandlerOption.OpenNewsPanel))
        assertTrue(gestureHandlerOptions.contains(GestureHandlerOption.OpenAppDrawer))
        val routes = File(
            "lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceRoutes.kt",
        ).readText()
        assertTrue(routes.contains("slingshot-message-centre"))
        val popup = File(
            "lawnchair/src/app/lawnchair/ui/popup/LauncherOptionsPopup.kt",
        ).readText()
        assertTrue(popup.contains("message_shortcut"))
        assertTrue(popup.contains("MessageCentreShortcut.place"))
        val gesturePrefs = File(
            "lawnchair/src/app/lawnchair/ui/preferences/destinations/GesturePreferences.kt",
        ).readText()
        assertTrue(gesturePrefs.contains("slingshot_gesture_message_centre_help"))
        val manifest = File("lawnchair/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("MessageCentrePermissionActivity"))
        assertTrue(manifest.contains("MessageCentreAlarmReceiver"))
        assertTrue(manifest.contains("READ_CONTACTS"))
    }

    @Test
    fun `message centre stays low power from the listener with one alarm and no polling`() {
        val listener = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesListenerService.kt",
        ).readText()
        assertTrue(listener.contains("activeNotifications"))
        assertFalse(listener.contains("postDelayed"))
        assertFalse(listener.contains("while ("))
        val alarm = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageCentreAlarm.kt",
        ).readText()
        assertTrue(alarm.contains("setAndAllowWhileIdle"))
        assertTrue(alarm.contains("REQUEST_CODE"))
        assertFalse(alarm.contains("WakeLock"))
        assertFalse(alarm.contains("newWakeLock"))
        val activity = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt",
        ).readText()
        assertFalse(activity.contains("while (true)"))
        assertFalse(activity.contains("delay("))
        // The store listener must not bump resumeTick, or the page reloads in a loop.
        val storeListener = activity.substringAfter("MessageStoreListener {")
            .substringBefore("MessageStore.addListener")
        assertFalse(storeListener.contains("resumeTick"))
        // Returning from Android settings refreshes the home page through the launcher resume.
        val launcher = File("lawnchair/src/app/lawnchair/LawnchairLauncher.kt").readText()
        assertTrue(launcher.contains("MessageStore.refresh(this)"))
        // The listener only keeps rows while enabled; the store is memory only.
        val store = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        assertTrue(store.contains("if (!IntegrationPrefs.messagesEnabled(context)) return false"))
        assertFalse(store.contains("getSharedPreferences"))
        assertFalse(store.contains("FileOutputStream"))
    }

    @Test
    fun `mute snooze canned replies and included apps are backed up with integrations settings`() {
        val prefs = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/Integrations.kt",
        ).readText()
        listOf(
            "message_muted_threads",
            "message_snoozed_threads",
            "message_snoozed_apps",
            "message_canned_replies",
            "message_extra_apps",
            "message_excluded_apps",
            "message_home_badge",
            "message_default_snooze",
        ).forEach { key -> assertTrue("Missing setting key $key", prefs.contains(key)) }
        // No message text or sender is saved in preferences.
        listOf("conversationName", "snippet", "notification.text", "slingshot_messages").forEach {
            assertFalse("Prefs must not store $it", prefs.contains(it))
        }
        assertTrue(BackupPreview.isSettingsEntry("slingshot_integrations.xml"))
        val backup = File("lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt").readText()
        assertTrue(backup.contains("slingshot_integrations.xml"))
        val preview = File("lawnchair/src/app/lawnchair/backup/BackupPreview.kt").readText()
        assertTrue(preview.contains("slingshot_integrations.xml"))
    }

    @Test
    fun `settings area has on off include apps canned replies snooze mute and permission link`() {
        val settings = File(
            "lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt",
        ).readText()
        listOf(
            "slingshot_mc_settings_switch",
            "slingshot_mc_settings_apps",
            "slingshot_mc_settings_add_app",
            "slingshot_mc_settings_canned",
            "slingshot_mc_settings_snooze_default",
            "slingshot_mc_settings_badge",
            "slingshot_mc_settings_mute_list",
            "slingshot_mc_settings_privacy",
            "IntegrationPrefs.setMessagesEnabled",
            "IntegrationPrefs.setCannedReplies",
            "IntegrationPrefs.setDefaultSnooze",
            "IntegrationPrefs.setHomeBadgeEnabled",
            "MessageCentrePermissionActivity.open",
        ).forEach { piece -> assertTrue("Missing settings piece $piece", settings.contains(piece)) }
        val permission = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageCentrePermissionActivity.kt",
        ).readText()
        listOf(
            "openNotificationAccess",
            "RequestPermission()",
            "ContactLookup.permissionGranted",
            "slingshot_mc_permissions_privacy_body",
            "ON_RESUME",
        ).forEach { piece -> assertTrue("Missing permission page piece $piece", permission.contains(piece)) }
        val activity = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt",
        ).readText()
        listOf(
            "MessageCentreRules.search",
            "MessageCentreRules.filterApp",
            "MessageReplySender.sendReply",
            "MessageStore.markRead",
            "slingshot_mc_no_reply",
            "SnoozeDialog",
            "applyMute",
            "SnackbarDuration",
            "cannedReplies",
        ).forEach { piece -> assertTrue("Missing message centre piece $piece", activity.contains(piece)) }
        val home = File(
            "lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomeBadge.kt",
        ).readText()
        assertTrue(home.contains("homeBadgeEnabled"))
        assertTrue(home.contains("unreadCount"))
    }

    @Test
    fun `message centre has a send test notification button and reads only our test notification`() {
        val test = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageTestNotification.kt",
        ).readText()
        listOf(
            "fun post(context: Context): Boolean",
            "NotificationManager.IMPORTANCE_DEFAULT",
            "Notification.CATEGORY_MESSAGE",
            "EXTRA_IS_TEST",
            "Manifest.permission.POST_NOTIFICATIONS",
            "slingshot_mc_test_title",
            "slingshot_mc_test_text",
        ).forEach { piece -> assertTrue("Missing test notification part $piece", test.contains(piece)) }
        val store = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        listOf(
            "MessageTestNotification.EXTRA_IS_TEST",
            "if (packageName == context.packageName && !ownTest) return null",
            "if (!ownTest && !MessagingApps.isMessaging",
            "if (parsed.record.packageName != context.packageName)",
        ).forEach { piece -> assertTrue("Missing own test notification rule $piece", store.contains(piece)) }
        val activity = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt",
        ).readText()
        listOf(
            "slingshot_mc_send_test",
            "MessageTestNotification.post(context)",
            "ActivityResultContracts.RequestPermission()",
            "Manifest.permission.POST_NOTIFICATIONS",
            "sendTestNotification()",
            "postTestNotification()",
            "slingshot_mc_grant_access",
            "IntegrationPrefs.openNotificationAccess(context)",
        ).forEach { piece -> assertTrue("Missing message centre test button part $piece", activity.contains(piece)) }
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        listOf(
            "name=\"slingshot_mc_send_test\">Send test notification<",
            "name=\"slingshot_mc_needs_access_title\">Notification access is off<",
            "name=\"slingshot_mc_needs_access\">Notification access is off.",
            "name=\"slingshot_mc_grant_access\">Open notification access settings<",
        ).forEach { piece -> assertTrue("Missing test notification string $piece", strings.contains(piece)) }
        val manifest = File("lawnchair/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"))
    }
}
