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

import app.lawnchair.slingshot.home.SlingshotHomePages
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsGuardianImageTest {

    private val guardianUrl =
        "https://www.theguardian.com/uk-news/2026/dec/26/police-investigate-nine-new-allegations"

    @Test
    fun `Guardian story page gives its og image after width meta and decoded query`() {
        val html = """
            <html><head>
              <meta property="og:image:width" content="1200">
              <meta property="og:image:height" content="630">
              <meta property="og:image" content="https://i.guim.co.uk/img/media/fe72/595.jpg?width=1200&amp;quality=85&amp;s=abc">
              <meta name="twitter:image" content="https://i.guim.co.uk/img/media/fe72/595.jpg?width=1200&amp;quality=85&amp;s=abc">
            </head><body><img src="/static/logo.png"></body></html>
        """.trimIndent()
        val image = PageImageParser.extract(html, guardianUrl)
        assertEquals(
            "https://i.guim.co.uk/img/media/fe72/595.jpg?width=1200&quality=85&s=abc",
            image,
        )
    }

    @Test
    fun `saved Guardian sample page has an og image`() {
        val fixture = File("tests/fixtures/guardian-2026-12-26.html")
        assertTrue("Guardian fixture must exist", fixture.isFile)
        val image = PageImageParser.extract(fixture.readText(), guardianUrl)
        assertNotNull(image)
        assertTrue(image!!.startsWith("https://i.guim.co.uk/"))
    }

    @Test
    fun `resolver handles twitter image itemprop relative and protocol relative addresses`() {
        val twitter = """<meta content="//cdn.example/tw.jpg" name="twitter:image:src">"""
        assertEquals("https://cdn.example/tw.jpg", PageImageParser.extract(twitter, guardianUrl))

        val itemprop = """<meta itemprop="image" content="../img/lead.jpg">"""
        assertEquals(
            "https://www.theguardian.com/uk-news/2026/dec/img/lead.jpg",
            PageImageParser.extract(itemprop, "https://www.theguardian.com/uk-news/2026/dec/26/story"),
        )

        val relative = """<meta property="og:image" content="img/lead.jpg">"""
        assertEquals(
            "https://news.example/a/img/lead.jpg",
            PageImageParser.extract(relative, "https://news.example/a/story"),
        )
    }

    @Test
    fun `resolver reads srcset data-src and lazy images when no metadata image exists`() {
        val lazy = """
            <html><body>
              <img class="logo" src="/logo.png">
              <img src="data:image/gif;base64,R0lGOD" data-src="/img/lazy-lead.jpg" alt="Lead">
            </body></html>
        """.trimIndent()
        assertEquals(
            "https://news.example/img/lazy-lead.jpg",
            PageImageParser.extract(lazy, "https://news.example/story"),
        )

        val srcset = """
            <html><body>
              <picture>
                <source srcset="/img/small.jpg 400w, /img/large.jpg 1200w">
                <img src="/img/small.jpg">
              </picture>
            </body></html>
        """.trimIndent()
        assertEquals(
            "https://news.example/img/large.jpg",
            PageImageParser.extract(srcset, "https://news.example/story"),
        )

        val dataSrcset = """<img data-srcset="https://cdn.example/a.jpg 1x, https://cdn.example/b.jpg 2x">"""
        assertEquals(
            "https://cdn.example/b.jpg",
            PageImageParser.extract(dataSrcset, "https://news.example/story"),
        )

        // Data URIs and SVG placeholders never count as a story image.
        assertNull(PageImageParser.extract("""<img src="data:image/png;base64,AAAA">""", "https://news.example/a"))
        assertNull(PageImageParser.extract("""<img src="/logo.svg">""", "https://news.example/a"))
    }

    @Test
    fun `feed excerpt with data-src or srcset gives the story image`() {
        val feed = """
            <rss version="2.0"><channel><title>Feed</title>
              <item><title>Lazy story</title><link>https://example.org/lazy</link>
                <description><![CDATA[<p><img src="/pixel.gif" data-src="https://cdn.example/lazy.jpg"></p>]]></description>
              </item>
              <item><title>Srcset story</title><link>https://example.org/srcset</link>
                <description><![CDATA[<img srcset="https://cdn.example/small.jpg 400w, https://cdn.example/big.jpg 1200w">]]></description>
              </item>
              <item><title>Data URI only</title><link>https://example.org/data</link>
                <description><![CDATA[<img src="data:image/gif;base64,R0lGOD">]]></description>
              </item>
            </channel></rss>
        """.trimIndent()
        val items = FeedParser.parse(feed, fallbackSource = "Feed")
        assertEquals("https://cdn.example/lazy.jpg", items[0].imageUrl)
        assertEquals("https://cdn.example/small.jpg", items[1].imageUrl)
        assertNull(items[2].imageUrl)
    }

    @Test
    fun `Guardian style Google News story resolves to the publisher page and gets the image`() {
        val items = listOf(
            NewsItem(
                title = "Police investigate nine new allegations against rapist and murderer Simon Levy - The Guardian",
                link = "https://news.google.com/rss/articles/CBMiR3VrLXVrLW5ld3M",
                source = "Google News",
            ),
        )
        val visited = mutableListOf<String>()
        val result = NewsStore.enrichImages(
            items = items,
            resolveLink = { link ->
                if (link.startsWith("https://news.google.com/")) guardianUrl else null
            },
        ) { link ->
            visited.add(link)
            if (link == guardianUrl) {
                """<html><head>
                    <meta property="og:image:width" content="1200">
                    <meta property="og:image" content="https://i.guim.co.uk/img/media/fe72/595.jpg?width=1200&amp;s=abc">
                </head></html>"""
            } else {
                null
            }
        }
        assertEquals(listOf(guardianUrl), visited)
        assertEquals("https://i.guim.co.uk/img/media/fe72/595.jpg?width=1200&s=abc", result.single().imageUrl)
    }

    @Test
    fun `failed image lookups keep the story text and never throw`() {
        val items = listOf(
            NewsItem(title = "No link", link = "https://news.google.com/rss/articles/X", source = "G"),
            NewsItem(title = "Empty page", link = "https://example.org/empty", source = "G"),
            NewsItem(title = "Bad page", link = "https://example.org/bad", source = "G"),
        )
        val result = NewsStore.enrichImages(
            items = items,
            resolveLink = { link -> if (link.contains("/X")) null else link },
        ) { link ->
            if (link.endsWith("/bad")) throw java.io.IOException("offline") else ""
        }
        assertEquals(3, result.size)
        assertEquals(listOf("No link", "Empty page", "Bad page"), result.map { it.title })
        assertTrue(result.all { it.imageUrl == null })
    }

    @Test
    fun `feed cache from 2_0_28 with images checked is fetched again by the new resolver`() {
        val source = NewsSource(id = "google:topic:uk", name = "UK", url = "https://example.org/rss")
        val now = 10_000_000L
        val old = CachedFeed(
            sourceId = source.id,
            fetchedAt = now - 60_000L,
            items = listOf(NewsItem(title = "Old", link = "https://example.org/old", source = "UK")),
            imagesChecked = true,
            imagesVersion = 0,
        )
        var loads = 0
        val result = NewsStore.fetchOutcome(source, old, force = false, now = now, intervalMinutes = 15) {
            loads++
            """<rss version="2.0"><channel><title>UK</title><item><title>New</title><link>https://example.org/new</link></item></channel></rss>"""
        }
        assertEquals(1, loads)
        assertFalse(result.fromCache)
        assertEquals(NewsStore.IMAGE_RESOLVER_VERSION, result.feed.imagesVersion)
        assertEquals("New", result.items.single().title)
    }

    @Test
    fun `news search has its own page and the chip row owns its horizontal drags`() {
        val panel = File("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt").readText()
        // 2.0.38: Search news is a separate page, opened from its chip.
        assertTrue(panel.contains("NewsSearchScreen("))
        assertTrue(panel.contains("showSearch = true"))
        val search = File("lawnchair/src/app/lawnchair/slingshot/news/NewsSearch.kt").readText()
        assertTrue(search.contains("OutlinedTextField"))
        assertTrue(search.contains("NewsFilters.search(all, query)"))
        assertTrue(search.contains("uniqueStories(feedItems + savedStories)"))
        assertFalse(search.contains("Icons.Rounded.Search"))
        // Kept: chips, Saved, Refresh, feed loading and reading view.
        assertTrue(panel.contains("slingshot_news_saved"))
        assertTrue(panel.contains("slingshot_news_refresh"))
        assertTrue(panel.contains("NewsSourcePicker("))
        assertTrue(panel.contains("ArticleScreen("))
        val sources = File("lawnchair/src/app/lawnchair/slingshot/news/NewsSources.kt").readText()
        assertFalse(sources.contains("fun searchSource("))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("name=\"slingshot_news_search_hint\""))
        assertTrue(strings.contains("name=\"slingshot_news_search_title\""))
        assertFalse(strings.contains("name=\"slingshot_news_no_image\""))
        // The chip row is a list item and registers its window bounds for the workspace touch lock.
        assertTrue(panel.contains("stickyHeader(key = \"chips\")"))
        assertTrue(panel.contains("setNewsChipBarBounds("))
        assertTrue(SlingshotHomePages.isInsideChipBar(100f, 500f, 0f, 450f, 1080f, 560f))
        assertTrue(SlingshotHomePages.isInsideChipBar(0f, 450f, 0f, 450f, 1080f, 560f))
        assertFalse(SlingshotHomePages.isInsideChipBar(100f, 600f, 0f, 450f, 1080f, 560f))
        assertFalse(SlingshotHomePages.isInsideChipBar(100f, 500f, 0f, 450f, 0f, 560f))
    }
}
