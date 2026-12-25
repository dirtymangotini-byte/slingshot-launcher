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
package app.lawnchair.slingshot.news

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedStoriesTest {

    private fun story(link: String, title: String = "Story") = NewsItem(
        title = title,
        link = link,
        source = "BBC News",
        publishedAt = 1_000L,
    )

    @Test
    fun toggleSavesNewestFirst() {
        val a = story("https://example.com/a", "A")
        val b = story("https://example.com/b", "B")
        val (one, addedOne) = SavedStories.toggle(emptyList(), a)
        assertTrue(addedOne)
        assertEquals(listOf(a), one)
        val (two, addedTwo) = SavedStories.toggle(one, b)
        assertTrue(addedTwo)
        assertEquals(listOf(b, a), two)
    }

    @Test
    fun toggleRemovesWhenSaved() {
        val a = story("https://example.com/a", "A")
        val b = story("https://example.com/b", "B")
        val saved = listOf(b, a)
        val (after, added) = SavedStories.toggle(saved, a)
        assertFalse(added)
        assertEquals(listOf(b), after)
    }

    @Test
    fun doesNotAddSameLinkTwice() {
        val a = story("https://example.com/a", "A")
        val saved = listOf(a)
        val (after, added) = SavedStories.toggle(saved, a.copy(title = "A again"))
        assertFalse(added)
        assertTrue(after.isEmpty())
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val items = listOf(story("https://example.com/a", "A"), story("https://example.com/b", "B"))
        val raw = SavedStories.encode(items)
        assertEquals(items, SavedStories.decode(raw))
    }

    @Test
    fun decodeBadOrEmptyInput() {
        assertTrue(SavedStories.decode(null).isEmpty())
        assertTrue(SavedStories.decode("").isEmpty())
        assertTrue(SavedStories.decode("not json").isEmpty())
    }

    @Test
    fun isSavedByLink() {
        val a = story("https://example.com/a")
        assertTrue(SavedStories.isSaved(listOf(a), "https://example.com/a"))
        assertFalse(SavedStories.isSaved(listOf(a), "https://example.com/z"))
    }

    @Test
    fun decodeRemovesDuplicateLinks() {
        val a = story("https://example.com/a", "A")
        val b = story("https://example.com/b", "B")
        val raw = SavedStories.encode(listOf(a, a.copy(title = "A again"), b))
        val decoded = SavedStories.decode(raw)
        assertEquals(2, decoded.size)
        assertEquals(decoded.size, decoded.map { it.link }.toSet().size)
        assertEquals("A", decoded[0].title)
    }

    @Test
    fun keepsAtMostMaxSaved() {
        var saved = emptyList<NewsItem>()
        for (i in 0 until SavedStories.MAX_SAVED + 5) {
            val (updated, added) = SavedStories.toggle(saved, story("https://example.com/$i", "S$i"))
            assertTrue(added)
            saved = updated
        }
        assertEquals(SavedStories.MAX_SAVED, saved.size)
        assertEquals("https://example.com/${SavedStories.MAX_SAVED + 4}", saved.first().link)
    }
}
