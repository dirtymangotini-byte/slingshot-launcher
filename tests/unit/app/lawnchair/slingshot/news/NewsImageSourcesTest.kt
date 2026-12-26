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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsImageSourcesTest {

    private fun fixture(name: String) = File("tests/fixtures/news/$name").readText()

    private fun feed(itemBody: String): List<NewsItem> = FeedParser.parse(
        """<rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel><title>Test</title>
        <item><title>Story</title><link>https://example.org/story</link>$itemBody</item>
        </channel></rss>""".trimIndent(),
        fallbackSource = "Test",
    )

    @Test
    fun `live BBC sample gives an image for every parsed story from media thumbnail`() {
        val items = FeedParser.parse(fixture("bbc_live_2026-12-25.xml"), fallbackSource = "BBC News")
        assertTrue(items.isNotEmpty())
        items.forEach { item ->
            assertTrue("BBC story has no image: ${item.title}", item.imageUrl?.startsWith("https://ichef.bbci.co.uk/") == true)
        }
    }

    @Test
    fun `feed image fields use the exact order content thumbnail enclosure image`() {
        assertEquals(
            "https://cdn.example/content.jpg",
            feed(
                """<media:content url="https://cdn.example/content.jpg" medium="image"/>
                   <media:thumbnail url="https://cdn.example/thumb.jpg"/>
                   <enclosure url="https://cdn.example/enclosure.jpg" type="image/jpeg"/>
                   <image url="https://cdn.example/image.jpg"/>""",
            ).single().imageUrl,
        )
        assertEquals(
            "https://cdn.example/thumb.jpg",
            feed(
                """<media:thumbnail url="https://cdn.example/thumb.jpg"/>
                   <enclosure url="https://cdn.example/enclosure.jpg" type="image/jpeg"/>
                   <image url="https://cdn.example/image.jpg"/>""",
            ).single().imageUrl,
        )
        assertEquals(
            "https://cdn.example/enclosure.jpg",
            feed(
                """<enclosure url="https://cdn.example/enclosure.jpg" type="image/jpeg"/>
                   <image url="https://cdn.example/image.jpg"/>""",
            ).single().imageUrl,
        )
        assertEquals(
            "https://cdn.example/image.jpg",
            feed("""<image url="https://cdn.example/image.jpg"/>""").single().imageUrl,
        )
        assertEquals(
            "https://cdn.example/nested.jpg",
            feed("""<image><url>https://cdn.example/nested.jpg</url></image>""").single().imageUrl,
        )
    }

    @Test
    fun `Guardian style media content without medium still gives images`() {
        val xml = """
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel><title>Guardian</title>
              <item><title>Weather</title><link>https://www.theguardian.com/uk-news/story</link>
                <media:content width="460" url="https://i.guim.co.uk/img/media/weather.jpg?width=460"/>
                <media:content width="1200" url="https://i.guim.co.uk/img/media/weather.jpg?width=1200"/>
              </item>
            </channel></rss>
        """.trimIndent()
        val item = FeedParser.parse(xml).single()
        assertEquals("https://i.guim.co.uk/img/media/weather.jpg?width=460", item.imageUrl)
    }

    @Test
    fun `story page parser reads saved BBC and Guardian og image`() {
        val bbc = PageImageParser.extract(
            File("tests/fixtures/bbc-news-2026-12-26.html").readText(),
            "https://www.bbc.co.uk/news/articles/example",
        )
        assertNotNull(bbc)
        assertTrue(bbc!!.startsWith("https://ichef.bbci.co.uk/"))

        val guardian = PageImageParser.extract(
            File("tests/fixtures/guardian-2026-12-26.html").readText(),
            "https://www.theguardian.com/uk-news/example",
        )
        assertNotNull(guardian)
        assertTrue(guardian!!.startsWith("https://i.guim.co.uk/"))
    }

    @Test
    fun `story page parser falls back to twitter image then JSON-LD and resolves relative URLs`() {
        val twitter = """<html><head><meta content="https://cdn.example/tw.jpg" name="twitter:image"></head></html>"""
        assertEquals("https://cdn.example/tw.jpg", PageImageParser.extract(twitter, "https://news.example/a"))

        val jsonLd = """<html><head><script type="application/ld+json">
            {"@type":"NewsArticle","headline":"H","image":{"@type":"ImageObject","url":"https://cdn.example/ld.jpg"}}
            </script></head></html>"""
        assertEquals("https://cdn.example/ld.jpg", PageImageParser.extract(jsonLd, "https://news.example/a"))

        val relative = """<html><head><meta property="og:image" content="/img/lead.jpg"></head></html>"""
        assertEquals("https://news.example/img/lead.jpg", PageImageParser.extract(relative, "https://news.example/story"))

        assertNull(PageImageParser.extract("<html><head><title>No image</title></head></html>", "https://news.example/a"))
    }

    @Test
    fun `protocol relative and relative feed image addresses are made usable`() {
        assertEquals(
            "https://cdn.example/story.jpg",
            feed("""<media:thumbnail url="//cdn.example/story.jpg"/>""").single().imageUrl,
        )
        assertEquals(
            "https://example.org/img/story.jpg",
            feed("""<enclosure url="/img/story.jpg" type="image/jpeg"/>""").single().imageUrl,
        )
        assertNull(feed("""<enclosure url="javascript:alert(1)" type="image/jpeg"/>""").single().imageUrl)
    }

    @Test
    fun `Google News links are detected and their article parameters are read`() {
        assertTrue(GoogleNews.isArticleLink("https://news.google.com/rss/articles/CBMiaXN0b3J5?oc=5"))
        assertTrue(GoogleNews.isArticleLink("https://news.google.com/articles/CBMiaXN0b3J5?hl=en-GB"))
        assertTrue(!GoogleNews.isArticleLink("https://www.bbc.com/news/articles/cm7886yxy2qpo"))
        assertTrue(!GoogleNews.isArticleLink("not a url"))

        val html = """<html><body><c-wiz data-n-a-sg="AcrgZTBHKnKJXTIDu-mogGRkZ16F" data-n-a-ts="1798318248" data-n-a-id="CBMiaXN0b3J5NzR"></c-wiz></body></html>"""
        val params = GoogleNews.parseParams(html)
        assertNotNull(params)
        assertEquals("CBMiaXN0b3J5NzR", params!!.id)
        assertEquals("AcrgZTBHKnKJXTIDu-mogGRkZ16F", params.signature)
        assertEquals("1798318248", params.timestamp)
        assertNull(GoogleNews.parseParams("<html><body>No parameters</body></html>"))
        assertNull(GoogleNews.parseParams("""<c-wiz data-n-a-id="x" data-n-a-sg="y" data-n-a-ts="not-a-number"></c-wiz>"""))
    }

    @Test
    fun `Google News batchexecute request and response give the publisher link`() {
        val params = GoogleNews.ArticleParams("CBMiaXN0b3J5NzR", "AcrgZTBHKnKJXTIDu-mogGRkZ16F", "1798318248")
        val body = GoogleNews.batchRequestBody(params)
        assertTrue(body.startsWith("f.req="))
        val decoded = java.net.URLDecoder.decode(body.removePrefix("f.req="), "UTF-8")
        assertTrue(decoded.contains("Fbv4je"))
        assertTrue(decoded.contains("garturlreq"))
        assertTrue(decoded.contains(params.id))
        assertTrue(decoded.contains(params.signature))
        assertTrue(decoded.contains(params.timestamp))

        val response = """[["wrb.fr","Fbv4je","[\"garturlres\",\"https://www.bbc.com/sport/football/articles/cm7886yxy2qpo\",1]",null,null,null,"generic"],["di",20],["af.httprm",20]]]"""
        assertEquals("https://www.bbc.com/sport/football/articles/cm7886yxy2qpo", GoogleNews.parseBatchResponse(response))
        assertNull(GoogleNews.parseBatchResponse("[[\"di\",20]]"))
        assertNull(GoogleNews.parseBatchResponse("""["garturlres","https://news.google.com/rss/articles/X",1]"""))
    }

    @Test
    fun `Google News stories resolve to the publisher page before the image is read`() {
        val items = listOf(
            NewsItem(title = "Google story", link = "https://news.google.com/rss/articles/CBMiaXN0b3J5", source = "Top stories"),
            NewsItem(title = "Unresolved story", link = "https://news.google.com/rss/articles/CBMiYmFk", source = "Top stories"),
        )
        val visited = mutableListOf<String>()
        val result = NewsStore.enrichImages(
            items = items,
            resolveLink = { link ->
                if (link.endsWith("CBMiaXN0b3J5")) "https://www.bbc.com/news/articles/cm7886yxy2qpo" else null
            },
        ) { link ->
            visited.add(link)
            """<html><head><meta property="og:image" content="https://ichef.bbci.co.uk/news/1024/branded.jpg"></head></html>"""
        }
        assertEquals(listOf("https://www.bbc.com/news/articles/cm7886yxy2qpo"), visited)
        assertEquals("https://ichef.bbci.co.uk/news/1024/branded.jpg", result[0].imageUrl)
        assertNull(result[1].imageUrl)
    }

    @Test
    fun `missing images are enriched from the story page and failures keep the story`() {
        val items = listOf(
            NewsItem(title = "Has image", link = "https://example.org/a", source = "A", imageUrl = "https://cdn.example/a.jpg"),
            NewsItem(title = "Needs image", link = "https://example.org/b", source = "B"),
            NewsItem(title = "Page fails", link = "https://example.org/c", source = "C"),
        )
        var calls = 0
        val result = NewsStore.enrichImages(items) { link ->
            calls++
            when (link) {
                "https://example.org/b" -> """<meta property="og:image" content="https://cdn.example/b.jpg">"""
                "https://example.org/a" -> error("already has an image, must not fetch")
                else -> throw java.io.IOException("offline")
            }
        }
        assertEquals(2, calls)
        assertEquals("https://cdn.example/a.jpg", result[0].imageUrl)
        assertEquals("https://cdn.example/b.jpg", result[1].imageUrl)
        assertNull(result[2].imageUrl)
        assertEquals("Page fails", result[2].title)
    }
}
