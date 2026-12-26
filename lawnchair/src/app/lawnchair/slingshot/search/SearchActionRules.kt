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
package app.lawnchair.slingshot.search

import app.lawnchair.search.algorithms.engine.SearchResult
import com.android.launcher3.R

/** The search action providers that can be switched on and off in Dock search settings. */
enum class SearchActionProvider(val id: String, val prefsKey: String) {
    MESSAGES("messages", "search_action_messages"),
    MUSIC("music", "search_action_music"),
    CALL("call", "search_action_call"),
}

/** One typed query that asks for an action instead of an app or web search. */
sealed interface ParsedActionQuery {
    data class Message(val contactQuery: String) : ParsedActionQuery
    data class Play(val query: String) : ParsedActionQuery
    data class Call(val contactQuery: String) : ParsedActionQuery
}

/**
 * Parses only the three plain action forms: "message <contact>", "play <query>" and
 * "call <contact>". The first word is matched without case. A missing argument is not an action.
 */
object SearchActionQueryParser {
    fun parse(raw: String): ParsedActionQuery? {
        val words = raw.trim().split(Regex("\\s+"), limit = 2)
        if (words.size < 2) return null
        val rest = words[1].trim()
        if (rest.isEmpty()) return null
        return when (words[0].lowercase()) {
            "message" -> ParsedActionQuery.Message(rest)
            "play" -> ParsedActionQuery.Play(rest)
            "call" -> ParsedActionQuery.Call(rest)
            else -> null
        }
    }
}

/** A contact matched only from the device contacts list. */
data class MatchedContact(val name: String, val number: String)

/**
 * A plain description of an intent, with no Android types, so unit tests can check the action,
 * data and extras without running a device.
 */
data class ActionIntentSpec(
    val action: String,
    val dataScheme: String? = null,
    val dataPart: String? = null,
    val extras: Map<String, String> = emptyMap(),
) {
    val data: String?
        get() = if (dataScheme == null) null else "$dataScheme:${dataPart.orEmpty()}"
}

object SearchActionIntents {
    const val ACTION_SENDTO = "android.intent.action.SENDTO"
    const val ACTION_DIAL = "android.intent.action.DIAL"
    const val ACTION_CALL = "android.intent.action.CALL"
    const val ACTION_MEDIA_PLAY_FROM_SEARCH = "android.intent.action.MEDIA_PLAY_FROM_SEARCH"
    const val EXTRA_MEDIA_FOCUS = "android.intent.extra.focus"
    const val EXTRA_QUERY = "query"
    const val EXTRA_SMS_BODY = "sms_body"
    const val MEDIA_FOCUS_ANY = "vnd.android.cursor.item/*"

    fun sms(number: String): ActionIntentSpec =
        ActionIntentSpec(ACTION_SENDTO, "smsto", number.trim())

    fun call(number: String, hasCallPermission: Boolean): ActionIntentSpec = ActionIntentSpec(
        action = if (hasCallPermission) ACTION_CALL else ACTION_DIAL,
        dataScheme = "tel",
        dataPart = number.trim(),
    )

    fun play(query: String): ActionIntentSpec = ActionIntentSpec(
        action = ACTION_MEDIA_PLAY_FROM_SEARCH,
        extras = mapOf(
            EXTRA_QUERY to query.trim(),
            EXTRA_MEDIA_FOCUS to MEDIA_FOCUS_ANY,
        ),
    )
}

/**
 * Pure action results. These never ask for a permission. A missing permission or a missing match
 * becomes a disabled row with a plain reason, so the normal app results stay below it.
 */
object SearchActionRules {

    fun message(
        query: String,
        contact: MatchedContact?,
        contactsPermission: Boolean,
        smsHandlerAvailable: Boolean,
    ): SearchResult.Action.ActionCommand {
        val id = "action:message:$query"
        if (!contactsPermission) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_contacts_off_title,
                descRes = R.string.slingshot_search_action_contacts_off_desc,
            )
        }
        if (contact == null) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_contact_title,
                titleArgs = listOf(query),
                descRes = R.string.slingshot_search_action_no_contact_desc,
            )
        }
        if (contact.number.isBlank()) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_number_title,
                titleArgs = listOf(contact.name),
                descRes = R.string.slingshot_search_action_no_number_desc,
            )
        }
        if (!smsHandlerAvailable) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_message_app_title,
                descRes = R.string.slingshot_search_action_no_message_app_desc,
            )
        }
        return ready(
            id = id,
            titleRes = R.string.slingshot_search_action_message_title,
            titleArgs = listOf(contact.name),
            descRes = R.string.slingshot_search_action_message_desc,
            descArgs = listOf(contact.name),
            intent = SearchActionIntents.sms(contact.number),
        )
    }

    fun call(
        query: String,
        contact: MatchedContact?,
        contactsPermission: Boolean,
        hasCallPermission: Boolean,
        dialerAvailable: Boolean,
    ): SearchResult.Action.ActionCommand {
        val id = "action:call:$query"
        if (!contactsPermission) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_contacts_off_title,
                descRes = R.string.slingshot_search_action_contacts_off_desc,
            )
        }
        if (contact == null) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_contact_title,
                titleArgs = listOf(query),
                descRes = R.string.slingshot_search_action_no_contact_desc,
            )
        }
        if (contact.number.isBlank()) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_number_title,
                titleArgs = listOf(contact.name),
                descRes = R.string.slingshot_search_action_no_number_desc,
            )
        }
        if (!dialerAvailable) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_phone_app_title,
                descRes = R.string.slingshot_search_action_no_phone_app_desc,
            )
        }
        return if (hasCallPermission) {
            ready(
                id = id,
                titleRes = R.string.slingshot_search_action_call_result_title,
                titleArgs = listOf(contact.name),
                descRes = R.string.slingshot_search_action_call_result_desc,
                descArgs = listOf(contact.name),
                intent = SearchActionIntents.call(contact.number, hasCallPermission = true),
            )
        } else {
            ready(
                id = id,
                titleRes = R.string.slingshot_search_action_dial_title,
                titleArgs = listOf(contact.name),
                descRes = R.string.slingshot_search_action_dial_desc,
                descArgs = listOf(contact.name),
                intent = SearchActionIntents.call(contact.number, hasCallPermission = false),
            )
        }
    }

    fun play(
        query: String,
        musicHandlerAvailable: Boolean,
    ): SearchResult.Action.ActionCommand {
        val id = "action:play:$query"
        if (!musicHandlerAvailable) {
            return unavailable(
                id = id,
                titleRes = R.string.slingshot_search_action_no_music_app_title,
                descRes = R.string.slingshot_search_action_no_music_app_desc,
            )
        }
        return ready(
            id = id,
            titleRes = R.string.slingshot_search_action_play_title,
            titleArgs = listOf(query),
            descRes = R.string.slingshot_search_action_play_desc,
            intent = SearchActionIntents.play(query),
        )
    }

    private fun ready(
        id: String,
        titleRes: Int,
        titleArgs: List<String>,
        descRes: Int,
        descArgs: List<String> = emptyList(),
        intent: ActionIntentSpec,
    ) = SearchResult.Action.ActionCommand(
        id = id,
        titleRes = titleRes,
        titleArgs = titleArgs,
        subtitleRes = descRes,
        subtitleArgs = descArgs,
        intent = intent,
        enabled = true,
        iconRes = R.drawable.ic_allapps_search,
    )

    private fun unavailable(
        id: String,
        titleRes: Int,
        titleArgs: List<String> = emptyList(),
        descRes: Int,
        descArgs: List<String> = emptyList(),
    ) = SearchResult.Action.ActionCommand(
        id = id,
        titleRes = titleRes,
        titleArgs = titleArgs,
        subtitleRes = descRes,
        subtitleArgs = descArgs,
        intent = null,
        enabled = false,
        iconRes = R.drawable.ic_allapps_search,
    )
}
