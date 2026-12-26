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
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageStashTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun record(id: String, name: String, text: String, time: Long, summary: Boolean = false) =
        NotificationRecord(
            id = id,
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = "msg",
            groupKey = "g1",
            conversationName = name,
            text = text,
            time = time,
            isGroupSummary = summary,
            unreadCount = null,
            canReply = true,
        )

    @Test
    fun `every seen message is kept newest first and duplicates are replaced`() {
        var stash = MessageStash.add(emptyList(), record("a", "Alex", "Dinner at 8?", now - hour), StashRetention.THIRTY_DAYS, now)
        stash = MessageStash.add(stash, record("b", "Sam", "See you soon", now), StashRetention.THIRTY_DAYS, now)
        assertEquals(listOf("b", "a"), stash.map { it.id })
        // Same id and time with new text replaces the old text, not a second row.
        stash = MessageStash.add(stash, record("b", "Sam", "See you at 9", now), StashRetention.THIRTY_DAYS, now)
        assertEquals(2, stash.size)
        assertEquals("See you at 9", stash.first { it.id == "b" }.text)
        // Group summaries and blank messages never enter the stash.
        val unchanged = MessageStash.add(stash, record("s", "Group", "summary", now, summary = true), StashRetention.THIRTY_DAYS, now)
        assertEquals(stash, unchanged)
        assertEquals(stash, MessageStash.add(stash, record("e", "Empty", "  ", now), StashRetention.THIRTY_DAYS, now))
    }

    @Test
    fun `retention period prunes old messages and keep all keeps them`() {
        val old = record("old", "Alex", "Old message", now - 40 * day)
        val fresh = record("new", "Alex", "New message", now - 2 * day)
        var stash = MessageStash.add(emptyList(), old, StashRetention.KEEP_ALL, now)
        stash = MessageStash.add(stash, fresh, StashRetention.KEEP_ALL, now)
        assertEquals(2, stash.size)
        assertEquals(listOf("new"), MessageStash.prune(stash, StashRetention.SEVEN_DAYS, now).map { it.id })
        assertEquals(listOf("new"), MessageStash.prune(stash, StashRetention.THIRTY_DAYS, now).map { it.id })
        assertEquals(listOf("new", "old"), MessageStash.prune(stash, StashRetention.NINETY_DAYS, now).map { it.id })
        assertEquals(2, MessageStash.prune(stash, StashRetention.KEEP_ALL, now).size)
        assertEquals(StashRetention.THIRTY_DAYS, StashRetention.fromKey(null))
        assertEquals(StashRetention.KEEP_ALL, StashRetention.fromKey("all"))
    }

    @Test
    fun `search looks at sender app and text and export text is local plain text`() {
        var stash = MessageStash.add(emptyList(), record("a", "Alex", "Dinner at 8?", now - hour), StashRetention.THIRTY_DAYS, now)
        stash = MessageStash.add(stash, record("b", "Sam", "Meeting notes", now), StashRetention.THIRTY_DAYS, now)
        assertEquals(listOf("a"), MessageStash.search(stash, "dinner").map { it.id })
        assertEquals(listOf("b"), MessageStash.search(stash, "  SAM ").map { it.id })
        assertEquals(stash, MessageStash.search(stash, "   "))
        assertTrue(MessageStash.search(stash, "nobody").isEmpty())
        val exported = MessageStash.exportText(stash)
        assertTrue(exported.startsWith(MessageStash.HEADER))
        assertTrue(exported.contains("WhatsApp - Alex: Dinner at 8?"))
        assertTrue(exported.contains("WhatsApp - Sam: Meeting notes"))
        assertTrue(MessageStash.exportText(emptyList()).contains(MessageStash.NO_MESSAGES))
    }

    @Test
    fun `stash encode decode round trip keeps all fields`() {
        var stash = MessageStash.add(emptyList(), record("a", "Alex", "Line1\nLine2 | pipe", now), StashRetention.THIRTY_DAYS, now)
        stash = MessageStash.add(stash, record("b", "Sam", "Hello", now - hour), StashRetention.THIRTY_DAYS, now)
        val decoded = MessageStash.decode(MessageStash.encode(stash))
        assertEquals(stash, decoded)
        assertTrue(MessageStash.decode(null).isEmpty())
        assertTrue(MessageStash.decode("broken").isEmpty())
    }

    @Test
    fun `archive is on-phone only hooked to seen messages and excluded from backup`() {
        val store = File("lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt").readText()
        assertTrue(store.contains("MessageStashStore.add(context.applicationContext, parsed.record)"))
        assertTrue(store.contains("MessageStashStore.add(app, parsed.record)"))
        val stash = File("lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStash.kt").readText()
        listOf("HttpURLConnection", "okhttp", "Socket", "URL(").forEach { term ->
            assertFalse("Message stash must not use network: $term", stash.contains(term))
        }
        assertTrue(stash.contains("const val PREFS_NAME = \"slingshot_message_stash\""))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_message_stash.xml"))
        assertTrue(BackupPreview.EXCLUDED_PREFS_NAMES.contains("slingshot_message_stash.xml"))
        val backup = File("lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt").readText()
        assertFalse(backup.contains("\"slingshot_message_stash.xml\""))
        val ui = File("lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt").readText()
        listOf("MessageStashStore.messages", "MessageStash.search", "MessageStashStore.clear", "MessageStashFile.save", "MessageStash.exportText", "StashRetention.entries").forEach {
            assertTrue("Missing archive action $it", ui.contains(it))
        }
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt").readText()
        assertTrue(settings.contains("SlingshotMessagesActivity.openArchive(context)"))
        assertTrue(settings.contains("IntegrationPrefs.stashRetention(context)"))
    }
}
