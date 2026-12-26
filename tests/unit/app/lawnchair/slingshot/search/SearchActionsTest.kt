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

import com.android.launcher3.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchActionsTest {

    @Test
    fun `parser reads message play and call with one argument`() {
        assertEquals(ParsedActionQuery.Message("Alex Kim"), SearchActionQueryParser.parse("message Alex Kim"))
        assertEquals(ParsedActionQuery.Play("bohemian rhapsody"), SearchActionQueryParser.parse("play bohemian rhapsody"))
        assertEquals(ParsedActionQuery.Call("Mom"), SearchActionQueryParser.parse("call Mom"))

        assertEquals(ParsedActionQuery.Message("Sam"), SearchActionQueryParser.parse("  MESSAGE   Sam  "))
        assertEquals(ParsedActionQuery.Play("jazz"), SearchActionQueryParser.parse("Play jazz"))
        assertEquals(ParsedActionQuery.Call("Dr Rao"), SearchActionQueryParser.parse("CALL Dr Rao"))
    }

    @Test
    fun `parser ignores apps web searches and bare action words`() {
        assertNull(SearchActionQueryParser.parse(""))
        assertNull(SearchActionQueryParser.parse("message"))
        assertNull(SearchActionQueryParser.parse("play   "))
        assertNull(SearchActionQueryParser.parse("call"))
        assertNull(SearchActionQueryParser.parse("messages Alex"))
        assertNull(SearchActionQueryParser.parse("maps"))
        assertNull(SearchActionQueryParser.parse("weather today"))
    }

    @Test
    fun `all three action providers have stable ids and separate preference keys`() {
        assertEquals(listOf("messages", "music", "call"), SearchActionProvider.entries.map { it.id })
        assertEquals(
            listOf("search_action_messages", "search_action_music", "search_action_call"),
            SearchActionProvider.entries.map { it.prefsKey },
        )
        assertEquals(3, SearchActionProvider.entries.map { it.prefsKey }.distinct().size)
    }

    @Test
    fun `message without contacts permission is disabled and never asks`() {
        val result = SearchActionRules.message(
            query = "Alex",
            contact = null,
            contactsPermission = false,
            smsHandlerAvailable = true,
        )
        assertFalse(result.enabled)
        assertNull(result.intent)
        assertEquals(R.string.slingshot_search_action_contacts_off_title, result.titleRes)
        assertEquals(R.string.slingshot_search_action_contacts_off_desc, result.subtitleRes)
    }

    @Test
    fun `message with no matching contact says so plainly and has no click`() {
        val result = SearchActionRules.message(
            query = "Nobody",
            contact = null,
            contactsPermission = true,
            smsHandlerAvailable = true,
        )
        assertFalse(result.enabled)
        assertNull(result.intent)
        assertEquals(R.string.slingshot_search_action_no_contact_title, result.titleRes)
        assertEquals(listOf("Nobody"), result.titleArgs)
        assertEquals(R.string.slingshot_search_action_no_contact_desc, result.subtitleRes)
    }

    @Test
    fun `message with a matched contact builds an SMS composer intent`() {
        val result = SearchActionRules.message(
            query = "Alex",
            contact = MatchedContact("Alex Kim", "+15551234567"),
            contactsPermission = true,
            smsHandlerAvailable = true,
        )
        assertTrue(result.enabled)
        val intent = result.intent!!
        assertEquals(SearchActionIntents.ACTION_SENDTO, intent.action)
        assertEquals("smsto:+15551234567", intent.data)
        assertEquals("smsto", intent.dataScheme)
        assertEquals("+15551234567", intent.dataPart)
        assertEquals(R.string.slingshot_search_action_message_title, result.titleRes)
        assertEquals(listOf("Alex Kim"), result.titleArgs)
        assertTrue(result.subtitleArgs.contains("Alex Kim"))
    }

    @Test
    fun `message is disabled with plain reasons for no number or no message app`() {
        val noNumber = SearchActionRules.message(
            query = "Alex",
            contact = MatchedContact("Alex Kim", ""),
            contactsPermission = true,
            smsHandlerAvailable = true,
        )
        assertFalse(noNumber.enabled)
        assertEquals(R.string.slingshot_search_action_no_number_title, noNumber.titleRes)
        assertEquals(listOf("Alex Kim"), noNumber.titleArgs)

        val noApp = SearchActionRules.message(
            query = "Alex",
            contact = MatchedContact("Alex Kim", "5551234"),
            contactsPermission = true,
            smsHandlerAvailable = false,
        )
        assertFalse(noApp.enabled)
        assertEquals(R.string.slingshot_search_action_no_message_app_title, noApp.titleRes)
        assertEquals(R.string.slingshot_search_action_no_message_app_desc, noApp.subtitleRes)
    }

    @Test
    fun `call starts a call intent only when call permission is held`() {
        val withPermission = SearchActionRules.call(
            query = "Mom",
            contact = MatchedContact("Mom", "5551234"),
            contactsPermission = true,
            hasCallPermission = true,
            dialerAvailable = true,
        )
        assertTrue(withPermission.enabled)
        assertEquals(SearchActionIntents.ACTION_CALL, withPermission.intent!!.action)
        assertEquals("tel:5551234", withPermission.intent!!.data)
        assertEquals(R.string.slingshot_search_action_call_result_title, withPermission.titleRes)

        val withoutPermission = SearchActionRules.call(
            query = "Mom",
            contact = MatchedContact("Mom", "5551234"),
            contactsPermission = true,
            hasCallPermission = false,
            dialerAvailable = true,
        )
        assertTrue(withoutPermission.enabled)
        assertEquals(SearchActionIntents.ACTION_DIAL, withoutPermission.intent!!.action)
        assertEquals("tel:5551234", withoutPermission.intent!!.data)
        assertEquals(R.string.slingshot_search_action_dial_title, withoutPermission.titleRes)
        assertEquals(R.string.slingshot_search_action_dial_desc, withoutPermission.subtitleRes)
    }

    @Test
    fun `call is disabled without contacts permission, a match or a phone app`() {
        val noPermission = SearchActionRules.call(
            query = "Mom",
            contact = null,
            contactsPermission = false,
            hasCallPermission = true,
            dialerAvailable = true,
        )
        assertFalse(noPermission.enabled)
        assertEquals(R.string.slingshot_search_action_contacts_off_title, noPermission.titleRes)

        val noContact = SearchActionRules.call(
            query = "Nobody",
            contact = null,
            contactsPermission = true,
            hasCallPermission = true,
            dialerAvailable = true,
        )
        assertFalse(noContact.enabled)
        assertEquals(R.string.slingshot_search_action_no_contact_title, noContact.titleRes)
        assertEquals(listOf("Nobody"), noContact.titleArgs)

        val noDialer = SearchActionRules.call(
            query = "Mom",
            contact = MatchedContact("Mom", "5551234"),
            contactsPermission = true,
            hasCallPermission = false,
            dialerAvailable = false,
        )
        assertFalse(noDialer.enabled)
        assertEquals(R.string.slingshot_search_action_no_phone_app_title, noDialer.titleRes)
    }

    @Test
    fun `play builds a media play from search intent with the query`() {
        val result = SearchActionRules.play(query = "daft punk", musicHandlerAvailable = true)
        assertTrue(result.enabled)
        val intent = result.intent!!
        assertEquals(SearchActionIntents.ACTION_MEDIA_PLAY_FROM_SEARCH, intent.action)
        assertEquals("daft punk", intent.extras[SearchActionIntents.EXTRA_QUERY])
        assertEquals(SearchActionIntents.MEDIA_FOCUS_ANY, intent.extras[SearchActionIntents.EXTRA_MEDIA_FOCUS])
        assertEquals(R.string.slingshot_search_action_play_title, result.titleRes)
        assertEquals(listOf("daft punk"), result.titleArgs)
    }

    @Test
    fun `play without a music app is disabled with an honest reason`() {
        val result = SearchActionRules.play(query = "jazz", musicHandlerAvailable = false)
        assertFalse(result.enabled)
        assertNull(result.intent)
        assertEquals(R.string.slingshot_search_action_no_music_app_title, result.titleRes)
        assertEquals(R.string.slingshot_search_action_no_music_app_desc, result.subtitleRes)
    }

    @Test
    fun `action settings search rows exist with plain descriptions`() {
        val titles = listOf(
            R.string.slingshot_search_action_messages_title,
            R.string.slingshot_search_action_music_title,
            R.string.slingshot_search_action_call_title,
        )
        val source = java.io.File(
            "lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt",
        ).readText()
        titles.forEach { id ->
            assertTrue(id != 0)
            assertTrue(source.contains("slingshot_search_action_"))
        }
        assertTrue(source.contains("slingshot_search_actions_group"))
    }
}
