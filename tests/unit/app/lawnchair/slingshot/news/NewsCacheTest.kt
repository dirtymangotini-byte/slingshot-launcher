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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsCacheTest {

    private val sampleFeed = CachedFeed(
        sourceId = "google:top",
        fetchedAt = 1_000_000L,
        items = listOf(
            NewsItem(
                title = "Storm brings power cuts",
                link = "https://news.google.com/rss/articles/CBMiStorm?oc=5",
                source = "The Guardian",
                publishedAt = 500_000L,
                imageUrl = "https://i.guim.co.uk/img/media/storm.jpg",
                summary = "High winds & rain.",
            ),
            NewsItem(
                title = "Christmas travel in numbers",
                link = "https://news.google.com/rss/articles/CBMiTravel?oc=5",
                source = "Top stories",
            ),
        ),
    )

    @Test
    fun encodeDecodeRoundTrip() {
        val encoded = NewsCache.encode(sampleFeed)
        val decoded = NewsCache.decode(encoded)
        assertNotNull(decoded)
        assertEquals(sampleFeed, decoded)
        assertEquals(2, decoded!!.items.size)
        assertEquals(500_000L, decoded.items[0].publishedAt)
        assertEquals("https://i.guim.co.uk/img/media/storm.jpg", decoded.items[0].imageUrl)
        assertNull(decoded.items[1].imageUrl)
    }

    @Test
    fun decodeRejectsBadOrEmptyText() {
        assertNull(NewsCache.decode(null))
        assertNull(NewsCache.decode(""))
        assertNull(NewsCache.decode("not json"))
        assertNull(NewsCache.decode("{\"unexpected\":true}"))
    }

    @Test
    fun stalenessUsesRefreshInterval() {
        val now = 10_000_000L
        val interval = 15
        assertTrue(NewsCache.isStale(0L, now, interval))
        assertTrue(NewsCache.isStale(now - interval * 60_000L, now, interval))
        assertFalse(NewsCache.isStale(now - (interval * 60_000L - 1), now, interval))
        // A clock that moved back makes the cache look old, so it is refreshed.
        assertTrue(NewsCache.isStale(now + 60_000L, now, interval))
        assertTrue(NewsCache.isStale(now, now, 0))
    }

    @Test
    fun needsFetchOnlyWhenMissingOrOld() {
        val now = 10_000_000L
        val fresh = sampleFeed.copy(fetchedAt = now - 60_000L)
        val old = sampleFeed.copy(fetchedAt = now - 31 * 60_000L)
        assertTrue(NewsCache.needsFetch(null, now, 15))
        assertFalse(NewsCache.needsFetch(fresh, now, 15))
        assertTrue(NewsCache.needsFetch(fresh, now, 1))
        assertTrue(NewsCache.needsFetch(old, now, 15))
    }

    @Test
    fun cacheFallbackKeepsSavedHeadlinesWhenFetchFails() {
        val now = 50_000_000L
        val saved = sampleFeed.copy(fetchedAt = now - 90 * 60_000L)
        // Fetch fails on a stale saved copy: show the saved items with their real refresh time.
        assertTrue(NewsCache.needsFetch(saved, now, 15))
        val shown = NewsCache.fallbackFeed(saved, "google:top")
        assertEquals(saved.items, shown.items)
        assertEquals(saved.fetchedAt, shown.fetchedAt)
        assertEquals(2, shown.items.size)

        // Fetch fails with no saved copy: an empty feed marked as never fetched.
        val empty = NewsCache.fallbackFeed(null, "site:bbc")
        assertEquals("site:bbc", empty.sourceId)
        assertEquals(0L, empty.fetchedAt)
        assertTrue(empty.items.isEmpty())
    }

    @Test
    fun cacheKeyIsStableUniqueAndFileSafe() {
        val top = NewsCache.cacheKey("google:top")
        assertEquals(top, NewsCache.cacheKey("google:top"))
        assertNotEquals(top, NewsCache.cacheKey("google:topic:world"))
        assertNotEquals(top, NewsCache.cacheKey("user:abc123"))
        assertTrue(top.matches(Regex("[A-Za-z0-9_]+")))
    }

    @Test
    fun touchedKeepsItemsAndMovesTime() {
        val moved = NewsCache.touched(sampleFeed, 9_000_000L)
        assertEquals(sampleFeed.items, moved.items)
        assertEquals(9_000_000L, moved.fetchedAt)
    }
}
