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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageGroupingTest {

    private fun record(
        id: String,
        pkg: String = "com.whatsapp",
        name: String = "Alex",
        text: String = "Hi",
        time: Long = 1000L,
        summary: Boolean = false,
        count: Int? = null,
        groupKey: String? = "chat-1",
        category: String? = "msg",
        app: String = "WhatsApp",
        canReply: Boolean = true,
    ) = NotificationRecord(
        id = id,
        packageName = pkg,
        appLabel = app,
        category = category,
        groupKey = groupKey,
        conversationName = name,
        text = text,
        time = time,
        isGroupSummary = summary,
        unreadCount = count,
        canReply = canReply,
    )

    @Test
    fun `group summary never adds a row or double counts its count`() {
        val records = listOf(
            record("child", count = 2, groupKey = "g1"),
            record("summary", name = "WhatsApp", summary = true, count = 2, groupKey = "g1"),
        )
        val rows = MessageGrouper.group(records)
        assertEquals(1, rows.size)
        assertEquals("Alex", rows[0].conversationName)
        assertEquals(2, rows[0].unreadCount)
    }

    @Test
    fun `summary count applies only when higher than the child count`() {
        val records = listOf(
            record("child", count = 1, groupKey = "g1"),
            record("summary", name = "WhatsApp", summary = true, count = 4, groupKey = "g1"),
        )
        val rows = MessageGrouper.group(records)
        assertEquals(1, rows.size)
        assertEquals(4, rows[0].unreadCount)
    }

    @Test
    fun `summary by itself does not make a conversation`() {
        val records = listOf(
            record("summary", name = "WhatsApp", summary = true, count = 3, groupKey = "g1"),
        )
        assertTrue(MessageGrouper.group(records).isEmpty())
    }

    @Test
    fun `the same notification id posted twice is counted once`() {
        val records = listOf(
            record("same", text = "first", time = 1000L),
            record("same", text = "second", time = 2000L),
        )
        val rows = MessageGrouper.group(records)
        assertEquals(1, rows.size)
        assertEquals("second", rows[0].snippet)
        assertEquals(2000L, rows[0].time)
    }

    @Test
    fun `cancelling the last notification removes the row`() {
        val first = record("a", name = "Alex")
        val second = record("b", name = "Sam", groupKey = "chat-2", time = 2000L)
        assertEquals(2, MessageGrouper.group(listOf(first, second)).size)
        val afterCancel = MessageGrouper.group(listOf(second))
        assertEquals(1, afterCancel.size)
        assertEquals("Sam", afterCancel[0].conversationName)
        assertTrue(MessageGrouper.group(emptyList()).isEmpty())
    }

    @Test
    fun `a summary left behind after cancellation does not keep the row`() {
        val child = record("a", groupKey = "g1")
        val summary = record("s", name = "WhatsApp", summary = true, count = 1, groupKey = "g1")
        // Cancel the child only; MessageStore removes by id, so the summary record remains.
        assertTrue(MessageGrouper.group(listOf(summary)).isEmpty())
        assertEquals(1, MessageGrouper.group(listOf(child, summary)).size)
    }

    @Test
    fun `muted package is left out of the conversation list`() {
        val records = listOf(
            record("a", pkg = "com.whatsapp", name = "Alex"),
            record("b", pkg = "org.telegram.messenger", name = "Telegram Sam", app = "Telegram"),
        )
        val rows = MessageGrouper.group(records, mutedPackages = setOf("com.whatsapp"))
        assertEquals(1, rows.size)
        assertEquals("org.telegram.messenger", rows[0].packageName)
    }

    @Test
    fun `unread count is only shown when the app gives one`() {
        val noCount = MessageGrouper.group(listOf(record("a", count = null)))
        assertNull(noCount[0].unreadCount)
        val withCount = MessageGrouper.group(listOf(record("a", count = 3)))
        assertEquals(3, withCount[0].unreadCount)
        val zero = MessageGrouper.group(listOf(record("a", count = 0)))
        assertNull(zero[0].unreadCount)
    }

    @Test
    fun `multiple messages from one conversation merge and sort by newest`() {
        val records = listOf(
            record("a", name = "Alex", text = "old", time = 1000L, groupKey = "g1"),
            record("b", name = "Sam", text = "newer", time = 3000L, groupKey = "g2"),
            record("c", name = "Alex", text = "latest", time = 2000L, groupKey = "g1"),
        )
        val rows = MessageGrouper.group(records)
        assertEquals(listOf("Sam", "Alex"), rows.map { it.conversationName })
        assertEquals("latest", rows[1].snippet)
        assertEquals("c", rows[1].latestId)
        assertEquals("A", rows[1].initial)
    }

    @Test
    fun `messaging detection uses known apps and the message category`() {
        assertTrue(MessagingApps.isMessaging("com.whatsapp", "social"))
        assertTrue(MessagingApps.isMessaging("org.telegram.messenger", null))
        assertTrue(MessagingApps.isMessaging("org.thoughtcrime.securesms", "msg"))
        assertTrue(MessagingApps.isMessaging("com.google.android.apps.messaging", null))
        assertTrue(MessagingApps.isMessaging("com.example.chat", MessagingApps.CATEGORY_MESSAGE))
        assertFalse(MessagingApps.isMessaging("com.example.news", "news"))
        assertFalse(MessagingApps.isMessaging("com.example.shop", "promo"))
    }

    @Test
    fun `pure records do not require the category when the package is a known chat app`() {
        val records = listOf(record("a", category = null))
        assertEquals(1, MessageGrouper.group(records).size)
    }
}
