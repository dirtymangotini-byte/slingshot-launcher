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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageReplyTest {

    @Test
    fun `picks the app supplied remote input reply action`() {
        val actions = listOf(
            ReplyAction("Open", null, false, false, false),
            ReplyAction("Mark as read", null, false, false, false),
            ReplyAction("Reply", "reply_key", true, true, false),
        )
        val target = ReplyPlanner.pickReplyAction(actions)
        assertNotNull(target)
        assertEquals("reply_key", target!!.resultKey)
        assertEquals(2, target.actionIndex)
        assertEquals("Reply", target.label)
        assertTrue(ReplyPlanner.canReply(actions))
    }

    @Test
    fun `actions without remote input or free form input do not offer quick reply`() {
        assertNull(
            ReplyPlanner.pickReplyAction(
                listOf(ReplyAction("Reply", null, true, false, false)),
            ),
        )
        assertNull(
            ReplyPlanner.pickReplyAction(
                listOf(ReplyAction("Reply", "key", false, true, false)),
            ),
        )
        assertNull(
            ReplyPlanner.pickReplyAction(
                listOf(ReplyAction("Reply", "", true, true, false)),
            ),
        )
        assertFalse(ReplyPlanner.canReply(emptyList()))
    }

    @Test
    fun `reply result uses the action result key and typed text`() {
        val result = ReplyPlanner.replyResult("reply_key", "See you at 6")
        assertEquals(mapOf("reply_key" to "See you at 6"), result)
    }

    @Test
    fun `reply sender uses RemoteInput addResultsToIntent and the notification action`() {
        val source = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/MessageStore.kt",
        ).readText()
        assertTrue(source.contains("RemoteInput.addResultsToIntent(arrayOf(input), intent, results)"))
        assertTrue(source.contains("ReplyPlanner.replyResult(input.resultKey, replyText)"))
        assertTrue(source.contains("action.actionIntent.send(context, 0, intent)"))
        // Slingshot must never type into another app's UI.
        listOf("Instrumentation", "dispatchKeyEvent", "performGlobalAction", "input text").forEach {
            assertFalse("Reply code must not contain $it", source.contains(it))
        }
    }

    @Test
    fun `parser only picks an action whose RemoteInput has a result key and will not reply to summaries`() {
        val summary = NotificationRecord(
            id = "s",
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = "msg",
            groupKey = "g",
            conversationName = "WhatsApp",
            text = "2 messages",
            time = 1L,
            isGroupSummary = true,
            unreadCount = 2,
            canReply = false,
        )
        val child = summary.copy(id = "c", conversationName = "Alex", text = "Hi", isGroupSummary = false, canReply = true)
        val rows = MessageGrouper.group(listOf(summary, child))
        assertEquals(1, rows.size)
        assertTrue(rows[0].canReply)
        assertEquals("reply_key", ReplyPlanner.pickReplyAction(listOf(ReplyAction("Reply", "reply_key", true, true, true)))?.resultKey)
    }
}
