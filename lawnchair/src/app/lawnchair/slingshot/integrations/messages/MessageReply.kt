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

/** Pure view of a notification action, without Android classes, for the reply tests. */
data class ReplyAction(
    val title: String,
    val resultKey: String?,
    val allowsFreeForm: Boolean,
    val hasRemoteInput: Boolean,
    val isReplySemantic: Boolean,
    val isMarkAsRead: Boolean = false,
)

/** What Slingshot needs to build a RemoteInput reply for a notification. */
data class ReplyTarget(
    val resultKey: String,
    val label: String,
    val actionIndex: Int,
)

/**
 * Rules for picking a reply action and building its result. Replies always go through the
 * notification's own RemoteInput action; Slingshot never types into another app's screen.
 */
object ReplyPlanner {

    /** Index of the first action that can take a free-form direct reply, or null when none can. */
    fun pickReplyAction(actions: List<ReplyAction>): ReplyTarget? {
        val index = actions.indexOfFirst { action ->
            action.hasRemoteInput &&
                action.allowsFreeForm &&
                !action.resultKey.isNullOrBlank()
        }
        if (index >= 0) {
            val action = actions[index]
            return ReplyTarget(
                resultKey = action.resultKey!!,
                label = action.title.ifBlank { "Reply" },
                actionIndex = index,
            )
        }
        return null
    }

    /** True when a notification gives an app-supplied free-form reply action. */
    fun canReply(actions: List<ReplyAction>): Boolean = pickReplyAction(actions) != null

    /** Index of the app's own "mark as read" action, or null when the app has none. */
    fun pickMarkAsReadAction(actions: List<ReplyAction>): Int? =
        actions.indexOfFirst { it.isMarkAsRead }.takeIf { it >= 0 }

    /**
     * Result values that go into the Intent passed to the notification action. Android's
     * RemoteInput.addResultsToIntent reads the same key from the results Bundle.
     */
    fun replyResult(resultKey: String, text: String): Map<String, CharSequence> =
        mapOf(resultKey to text)
}
