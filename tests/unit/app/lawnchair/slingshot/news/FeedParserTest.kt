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

import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FeedParserTest {

    private fun fixture(name: String) = File("tests/fixtures/news/$name").readText()

    private fun gmt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = java.util.Calendar.getInstance(TimeZone.getTimeZone("GMT"), Locale.US).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun parsesGoogleNewsRssSample() {
        val items = FeedParser.parse(fixture("google_news_uk.xml"), fallbackSource = "Top stories")
        assertEquals(3, items.size)

        val first = items[0]
        assertEquals("UK rail strike talks resume before Christmas - BBC News", first.title)
        assertEquals("https://news.google.com/rss/articles/CBMiRailStrike?oc=5", first.link)
        assertEquals("BBC News", first.source)
        assertEquals(gmt(2026, 12, 25, 8, 30), first.publishedAt)
        assertEquals("https://ichef.bbci.co.uk/news/240/cpsprodpb/rail.jpg", first.imageUrl)
        assertTrue(first.summary.contains("UK rail strike talks resume"))
        assertTrue(!first.summary.contains("<a"))

        val second = items[1]
        assertEquals("The Guardian", second.source)
        assertEquals(gmt(2026, 12, 24, 21, 5), second.publishedAt)
        assertEquals("https://i.guim.co.uk/img/media/storm.jpg", second.imageUrl)
        assertEquals("High winds & rain are expected overnight.", second.summary)

        val third = items[2]
        // No <source> in the feed item: the fallback name is used.
        assertEquals("Top stories", third.source)
        assertEquals("https://news.google.com/rss/articles/travel.jpg", third.imageUrl)
        assertEquals("Roads and airports brace for the busiest day.", third.summary)
    }

    @Test
    fun parsesAtomSample() {
        val items = FeedParser.parse(fixture("atom_sample.xml"), fallbackSource = "Example News")
        assertEquals(2, items.size)

        val first = items[0]
        assertEquals("Local library opens on Christmas Day", first.title)
        assertEquals("https://example.org/news/library", first.link)
        assertEquals(gmt(2026, 12, 25, 7, 45), first.publishedAt)
        assertEquals("https://example.org/img/library.png", first.imageUrl)
        assertEquals("Doors open at 10:00 & entry is free.", first.summary)
        assertEquals("Example News", first.source)

        val second = items[1]
        assertEquals("Met Office", second.source)
        assertEquals("https://example.org/news/weather", second.link)
        assertEquals(gmt(2026, 12, 24, 22, 15), second.publishedAt)
        assertEquals(null, second.imageUrl)
    }

    @Test
    fun brokenXmlThrowsBrokenFeed() {
        try {
            FeedParser.parse(fixture("broken.xml"))
            fail("Expected BrokenFeedException")
        } catch (_: BrokenFeedException) {
            // expected
        }
    }

    @Test
    fun emptyBodyThrowsBrokenFeed() {
        try {
            FeedParser.parse("   ")
            fail("Expected BrokenFeedException")
        } catch (_: BrokenFeedException) {
            // expected
        }
    }

    @Test
    fun pageWithNoItemsThrowsBrokenFeed() {
        try {
            FeedParser.parse("<rss><channel><title>Empty</title></channel></rss>")
            fail("Expected BrokenFeedException")
        } catch (_: BrokenFeedException) {
            // expected
        }
    }

    @Test
    fun htmlPageIsNotAFeed() {
        try {
            FeedParser.parse("<html><body><h1>Not a feed</h1></body></html>")
            fail("Expected BrokenFeedException")
        } catch (_: BrokenFeedException) {
            // expected
        }
    }

    @Test
    fun skipsItemsWithoutTitleOrLinkAndUnescapesEntities() {
        val xml = """
            <rss version="2.0"><channel><title>Test</title>
              <item><title></title><link>https://example.org/a</link></item>
              <item><title>No link</title><description>text</description></item>
              <item><title>Fish &amp;amp; chips &#8211; £5</title><link>https://example.org/b</link>
                <pubDate>Fri, 25 Dec 2026 09:00:00 +0000</pubDate>
                <description>&lt;p&gt;Hot &amp;amp; fresh&lt;/p&gt;</description>
              </item>
            </channel></rss>
        """.trimIndent()
        val items = FeedParser.parse(xml, fallbackSource = "Test")
        assertEquals(1, items.size)
        assertEquals("Fish & chips – £5", items[0].title)
        assertEquals("Test", items[0].source)
        assertEquals("Hot & fresh", items[0].summary)
        assertEquals(gmt(2026, 12, 25, 9, 0), items[0].publishedAt)
    }

    @Test
    fun unknownDateFormatBecomesZero() {
        val xml = """
            <rss version="2.0"><channel><title>Test</title>
              <item><title>No date</title><link>https://example.org/c</link>
                <pubDate>sometime last week</pubDate>
              </item>
            </channel></rss>
        """.trimIndent()
        val items = FeedParser.parse(xml)
        assertEquals(1, items.size)
        assertEquals(0L, items[0].publishedAt)
    }

    @Test
    fun duplicateLinksKeepOnlyTheFirstStory() {
        val xml = """
            <rss version="2.0"><channel><title>Test</title>
              <item><title>First copy</title><link>https://example.org/same</link></item>
              <item><title>Second copy</title><link>https://example.org/same</link></item>
              <item><title>Other</title><link>https://example.org/other</link></item>
            </channel></rss>
        """.trimIndent()
        val items = FeedParser.parse(xml)
        assertEquals(listOf("https://example.org/same", "https://example.org/other"), items.map { it.link })
        assertEquals("First copy", items[0].title)
        assertEquals(items.size, items.map { it.link }.toSet().size)
    }

    @Test
    fun feedWithOnlyBadItemsThrowsBrokenFeed() {
        val xml = """
            <rss version="2.0"><channel><title>Test</title>
              <item><title></title><link>https://example.org/a</link></item>
              <item><title>No link</title></item>
            </channel></rss>
        """.trimIndent()
        try {
            FeedParser.parse(xml)
            fail("Expected BrokenFeedException")
        } catch (_: BrokenFeedException) {
            // expected
        }
    }

    @Test
    fun parsesLiveBbcFeedFixture() {
        val items = FeedParser.parse(fixture("bbc_live_2026-12-25.xml"), fallbackSource = "BBC News")
        assertTrue("Expected BBC headlines", items.size >= 5)
        val first = items[0]
        assertTrue(first.title.isNotBlank())
        assertTrue(first.link.startsWith("https://"))
        assertEquals("BBC News", first.source)
        assertTrue(first.publishedAt > 0L)
    }

    @Test
    fun brokenFixtureThrowsBrokenFeedWithDetail() {
        try {
            FeedParser.parse(fixture("broken.xml"))
            fail("Expected BrokenFeedException")
        } catch (e: BrokenFeedException) {
            assertTrue(!e.message.isNullOrBlank())
        }
    }

    @Test
    fun rfcDateFormatMatchesSimpleDateFormat() {
        val expected = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }.parse("Fri, 25 Dec 2026 08:30:00 GMT")!!.time
        assertEquals(expected, gmt(2026, 12, 25, 8, 30))
        assertNotNull(FeedParser.parse(fixture("google_news_uk.xml")).firstOrNull()?.link)
    }
}
