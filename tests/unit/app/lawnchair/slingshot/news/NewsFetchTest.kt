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

import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFetchTest {

    private val source = NewsSource(id = "site:bbc", name = "BBC News", url = "https://example.org/rss")
    private val now = 10_000_000L
    private val saved = CachedFeed(
        sourceId = source.id,
        fetchedAt = now - 60 * 60_000L,
        items = listOf(
            NewsItem(
                title = "Saved headline",
                link = "https://example.org/saved",
                source = "BBC News",
            ),
        ),
    )

    private val rss = """
        <rss version="2.0"><channel><title>BBC News</title>
          <item><title>Fresh story</title><link>https://example.org/fresh</link><description>Hello</description></item>
          <item><title>Fresh story again</title><link>https://example.org/fresh</link><description>Duplicate link</description></item>
          <item><title>Second story</title><link>https://example.org/second</link></item>
        </channel></rss>
    """.trimIndent()

    @Test
    fun successfulFetchParsesItemsAndDropsDuplicateLinks() {
        val result = NewsStore.fetchOutcome(source, null, force = false, now = now, intervalMinutes = 15) { rss }
        assertNull(result.error)
        assertEquals(2, result.items.size)
        assertEquals(
            listOf("https://example.org/fresh", "https://example.org/second"),
            result.items.map { it.link },
        )
        assertEquals(result.items.size, result.items.map { it.link }.toSet().size)
        assertFalse(result.fromCache)
        assertEquals(now, result.feed.fetchedAt)
    }

    @Test
    fun freshCacheIsShownWithoutALoad() {
        val fresh = saved.copy(
            fetchedAt = now - 60_000L,
            imagesChecked = true,
            imagesVersion = NewsStore.IMAGE_RESOLVER_VERSION,
        )
        var loads = 0
        val result = NewsStore.fetchOutcome(source, fresh, force = false, now = now, intervalMinutes = 15) {
            loads++
            rss
        }
        assertEquals(0, loads)
        assertTrue(result.fromCache)
        assertNull(result.error)
        assertEquals(fresh.items, result.feed.items)
    }

    @Test
    fun freshCacheFromAnOldVersionWithoutImageCheckIsFetchedAgain() {
        // 2.0.27: cache files from older versions have imagesChecked = false and no story images.
        val old = saved.copy(fetchedAt = now - 60_000L, imagesChecked = false)
        var loads = 0
        val result = NewsStore.fetchOutcome(source, old, force = false, now = now, intervalMinutes = 15) {
            loads++
            rss
        }
        assertEquals(1, loads)
        assertFalse(result.fromCache)
        assertTrue(result.feed.imagesChecked)
    }

    @Test
    fun checkedImagesInANewCacheAreSaved() {
        val checked = saved.copy(fetchedAt = now - 60 * 60_000L, imagesChecked = true)
        val result = NewsStore.fetchOutcome(source, checked, force = true, now = now, intervalMinutes = 15) {
            """<rss version="2.0"><channel><title>T</title><item><title>A</title><link>https://example.org/a</link></item></channel></rss>"""
        }
        assertNull(result.error)
        assertTrue(result.feed.imagesChecked)
    }

    @Test
    fun forceSkipsAFreshCache() {
        val fresh = saved.copy(
            fetchedAt = now - 60_000L,
            imagesChecked = true,
            imagesVersion = NewsStore.IMAGE_RESOLVER_VERSION,
        )
        val result = NewsStore.fetchOutcome(source, fresh, force = true, now = now, intervalMinutes = 15) { rss }
        assertFalse(result.fromCache)
        assertNull(result.error)
        assertEquals(2, result.items.size)
    }

    @Test
    fun failedFeedResponseWithNoCacheShowsErrorAndEmptyFeed() {
        val result = NewsStore.fetchOutcome(source, null, force = false, now = now, intervalMinutes = 15) {
            throw IOException("HTTP 503")
        }
        assertEquals(FeedError.NO_NETWORK, result.error)
        assertTrue(result.feed.items.isEmpty())
        assertEquals(0L, result.feed.fetchedAt)
        assertEquals(source.id, result.feed.sourceId)
    }

    @Test
    fun failedFeedResponseKeepsSavedHeadlines() {
        val result = NewsStore.fetchOutcome(source, saved, force = false, now = now, intervalMinutes = 15) {
            throw BrokenFeedException("HTTP 503")
        }
        assertEquals(FeedError.BROKEN_FEED, result.error)
        assertTrue(result.fromCache)
        assertEquals(saved.items, result.feed.items)
    }

    @Test
    fun brokenFeedBodyAndTimeoutHaveClearErrors() {
        val broken = NewsStore.fetchOutcome(source, null, false, now, 15) { "<html>not a feed</html>" }
        assertEquals(FeedError.BROKEN_FEED, broken.error)
        assertTrue(broken.feed.items.isEmpty())

        val timeout = NewsStore.fetchOutcome(source, null, false, now, 15) {
            throw SocketTimeoutException("slow")
        }
        assertEquals(FeedError.SLOW, timeout.error)
    }

    @Test
    fun oneBadItemDoesNotDropTheGoodItems() {
        val feed = """
            <rss version="2.0"><channel><title>Test</title>
              <item><title></title><link>https://example.org/no-title</link></item>
              <item><title>No link</title><description>bad</description></item>
              <item><title>Good story</title><link>https://example.org/good</link></item>
            </channel></rss>
        """.trimIndent()
        val result = NewsStore.fetchOutcome(source, null, false, now, 15) { feed }
        assertNull(result.error)
        assertEquals(1, result.items.size)
        assertEquals("Good story", result.items[0].title)
    }

    @Test
    fun brokenFixtureAndHttpErrorNameTheFailure() {
        val brokenXml = java.io.File("tests/fixtures/news/broken.xml").readText()
        val broken = NewsStore.fetchOutcome(source, null, false, now, 15) { brokenXml }
        assertEquals(FeedError.BROKEN_FEED, broken.error)
        assertTrue(!broken.errorDetail.isNullOrBlank())

        val http = NewsStore.fetchOutcome(source, null, false, now, 15) {
            throw BrokenFeedException("HTTP 403")
        }
        assertEquals(FeedError.BROKEN_FEED, http.error)
        assertEquals("HTTP 403", http.errorDetail)
    }

    @Test
    fun liveBbcFixtureParsesThroughFetchOutcome() {
        val xml = java.io.File("tests/fixtures/news/bbc_live_2026-12-25.xml").readText()
        val result = NewsStore.fetchOutcome(source, null, false, now, 15) { xml }
        assertNull(result.error)
        assertNull(result.errorDetail)
        assertTrue(result.items.size >= 5)
        assertEquals("BBC News", result.items[0].source)
    }

    @Test
    fun requestUsesSlingshotUserAgent() {
        val store = java.io.File("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt").readText()
        assertTrue("Slingshot user agent must be set", store.contains("USER_AGENT") && store.contains("slingshot/2.0.12", ignoreCase = true))
        assertTrue("Fetch failure must be logged under a Slingshot tag", store.contains("const val TAG = \"SlingshotNews\"") && store.contains("Log.w("))
    }

    @Test
    fun duplicateStoriesNeverMakeDuplicateListKeys() {
        val link = "https://example.org/dup"
        val items = listOf(
            NewsItem(title = "First", link = link),
            NewsItem(title = "Second", link = link),
            NewsItem(title = "Other", link = "https://example.org/other"),
        )
        val shown = uniqueStories(items)
        assertEquals(2, shown.size)
        assertEquals(shown.size, shown.map { it.link }.toSet().size)
        assertEquals("First", shown[0].title)
    }
}
