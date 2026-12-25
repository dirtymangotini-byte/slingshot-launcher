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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockSearchTest {

    @Test
    fun `provider choice has four engines and falls back to Google`() {
        assertEquals(4, SlingshotWebEngine.entries.size)
        assertEquals(SlingshotWebEngine.GOOGLE, SlingshotWebEngine.fromId("google"))
        assertEquals(SlingshotWebEngine.DUCKDUCKGO, SlingshotWebEngine.fromId("duckduckgo"))
        assertEquals(SlingshotWebEngine.BING, SlingshotWebEngine.fromId("bing"))
        assertEquals(SlingshotWebEngine.PLAY_STORE, SlingshotWebEngine.fromId("playstore"))
        assertEquals(SlingshotWebEngine.PLAY_STORE, SlingshotWebEngine.fromId("play_store"))
        assertEquals(SlingshotWebEngine.GOOGLE, SlingshotWebEngine.fromId("startpage"))
        assertEquals(SlingshotWebEngine.GOOGLE, SlingshotWebEngine.fromId(null))
    }

    @Test
    fun `provider choice sets the matching web suggestion provider id`() {
        assertEquals("google", SlingshotWebEngine.GOOGLE.providerId())
        assertEquals("duckduckgo", SlingshotWebEngine.DUCKDUCKGO.providerId())
        assertEquals("bing", SlingshotWebEngine.BING.providerId())
        assertEquals("playstore", SlingshotWebEngine.PLAY_STORE.providerId())
    }

    @Test
    fun `search and suggestion URLs carry the typed words to the chosen engine`() {
        assertEquals("https://www.google.com/search?q=weather%20today", SlingshotWebEngine.GOOGLE.searchUrl("weather today"))
        assertEquals(
            "https://www.google.com/complete/search?client=firefox&q=weather%20today",
            SlingshotWebEngine.GOOGLE.suggestionUrl("weather today"),
        )
        assertEquals("https://duckduckgo.com/?q=weather%20today", SlingshotWebEngine.DUCKDUCKGO.searchUrl("weather today"))
        assertEquals(
            "https://ac.duckduckgo.com/ac/?type=json&q=weather%20today",
            SlingshotWebEngine.DUCKDUCKGO.suggestionUrl(" weather today "),
        )
        assertEquals("https://www.bing.com/search?q=weather%20today", SlingshotWebEngine.BING.searchUrl("weather today"))
        assertEquals(
            "https://api.bing.com/osjson.aspx?query=weather%20today",
            SlingshotWebEngine.BING.suggestionUrl("weather today"),
        )
        assertEquals(
            "https://play.google.com/store/search?q=weather%20today&c=apps",
            SlingshotWebEngine.PLAY_STORE.searchUrl("weather today"),
        )
    }

    @Test
    fun `play store suggestion URL only has the typed words`() {
        assertEquals(
            "https://market.android.com/suggest/SuggRequest?json=1&c=3&query=notes%20app",
            PlaySuggestions.suggestUrl("notes app"),
        )
    }

    @Test
    fun `play store suggestion parser reads object and plain string results`() {
        val objects = """["notes",[{"s":"Notes"},{"s":"Notes app"},{"s":"Keep notes"}]]"""
        assertEquals(listOf("Notes", "Notes app", "Keep notes"), PlaySuggestions.parse(objects))

        val plain = """["Notes","Notes app","  ","Notes"]"""
        assertEquals(listOf("Notes", "Notes app"), PlaySuggestions.parse(plain))

        assertEquals(emptyList<String>(), PlaySuggestions.parse(""))
        assertEquals(emptyList<String>(), PlaySuggestions.parse("not json"))
    }

    @Test
    fun `play store suggestion parser keeps at most five suggestions`() {
        val many = (1..8).joinToString(prefix = "[", postfix = "]") { "\"app $it\"" }
        val parsed = PlaySuggestions.parse(many)
        assertEquals(5, parsed.size)
        assertEquals("app 1", parsed.first())
        assertFalse(parsed.contains("app 6"))
    }

    @Test
    fun `suggestions are trimmed and deduplicated`() {
        val body = """{"items":[{"title":" Maps "},{"title":"Maps"},{"title":"Maps Go"}]}"""
        assertEquals(listOf("Maps", "Maps Go"), PlaySuggestions.parse(body))
        assertTrue(PlaySuggestions.parse(body).isNotEmpty())
    }
}
