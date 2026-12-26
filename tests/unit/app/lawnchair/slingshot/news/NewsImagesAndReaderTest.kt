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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsImagesAndReaderTest {

    @Test
    fun `image cache names are stable safe and keep common extensions`() {
        val png = "https://cdn.example/img/story.png?w=600"
        val jpg = "https://cdn.example/img/photo.JPG"
        assertEquals(".png", NewsImageCache.extensionFor(png))
        assertEquals(".jpg", NewsImageCache.extensionFor(jpg))
        assertEquals(".img", NewsImageCache.extensionFor("https://cdn.example/image?id=7"))
        assertTrue(NewsImageCache.fileName(png).endsWith(".png"))
        assertEquals(NewsImageCache.fileName(png), NewsImageCache.fileName(png))
        assertFalse(NewsImageCache.fileName(png).contains("/"))
        assertFalse(NewsImageCache.fileName("https://a.example/x.png") == NewsImageCache.fileName("https://b.example/x.png"))
        assertTrue(NewsImageCache.isHttpUrl("https://cdn.example/a.jpg"))
        assertTrue(NewsImageCache.isHttpUrl("http://cdn.example/a.jpg"))
        assertFalse(NewsImageCache.isHttpUrl("file:///tmp/a.jpg"))
        assertFalse(NewsImageCache.isHttpUrl("javascript:alert(1)"))
        assertEquals("news_images", NewsImageCache.DIR_NAME)
    }

    @Test
    fun `story list and story view show images without a placeholder and use the cache`() {
        val panel = File("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt").readText()
        assertTrue(panel.contains("NewsImage("))
        // 2.0.29: no image box for a story without an image.
        assertTrue(panel.contains("if (!item.imageUrl.isNullOrBlank())"))
        assertFalse(panel.contains("slingshot_news_no_image"))
        val screen = File("lawnchair/src/app/lawnchair/slingshot/news/ArticleScreen.kt").readText()
        assertTrue(screen.contains("NewsImage("))
        assertTrue(screen.contains("item.imageUrl"))
        val images = File("lawnchair/src/app/lawnchair/slingshot/news/NewsImages.kt").readText()
        assertTrue(images.contains("news_images"))
        assertTrue(images.contains("cachedFile"))
        assertFalse(images.contains("slingshot_news_no_image"))
        assertTrue(images.contains("BitmapFactory.decodeByteArray"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertFalse(strings.contains("name=\"slingshot_news_no_image\""))
        val store = File("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt").readText()
        assertTrue(store.contains("NewsImageStore.clear(context)"))
    }

    @Test
    fun `feed keeps full content for stories that provide it`() {
        val xml = """
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel><title>Full feed</title>
                <item>
                  <title>Story with full text</title>
                  <link>https://example.org/story/1</link>
                  <description>Short summary only.</description>
                  <content:encoded><![CDATA[<p>The full story body explains what happened in enough detail for the reader to read it offline.</p><p>It also has a second paragraph with more facts and numbers from the report.</p>]]></content:encoded>
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val items = FeedParser.parse(xml, fallbackSource = "Full feed")
        assertEquals(1, items.size)
        val item = items[0]
        assertEquals("Short summary only.", item.summary)
        assertTrue(item.contentHtml.contains("full story body"))
        assertTrue(item.contentHtml.contains("second paragraph"))
        val article = ArticleReader.extractFeedContent(item.contentHtml, item.link)
        assertNotNull(article)
        assertTrue(article!!.textLength >= 80)
        assertTrue(article.blocks.any { it.kind == ReaderBlock.PARAGRAPH && it.text.contains("full story body") })
    }

    @Test
    fun `old saved stories and cache files without contentHtml still load`() {
        // A 2.0.15 cache/story entry has no contentHtml field (downgrade and upgrade safety).
        val oldJson = """{"title":"Old story","link":"https://example.org/old","source":"Example","publishedAt":1,"imageUrl":"https://example.org/a.jpg","summary":"Short"}"""
        val item = SavedStories.decode("[$oldJson]").single()
        assertEquals("Old story", item.title)
        assertEquals("", item.contentHtml)
        val feed = NewsCache.decode("""{"sourceId":"top","fetchedAt":1,"items":[$oldJson]}""")
        assertNotNull(feed)
        assertEquals("Old story", feed!!.items.single().title)
        // A new entry with contentHtml survives a round trip and older readers ignore unknown keys.
        val newItem = item.copy(contentHtml = "<p>Full text</p>")
        val roundTrip = SavedStories.decode(SavedStories.encode(listOf(newItem)))
        assertEquals("<p>Full text</p>", roundTrip.single().contentHtml)
        val oldReader = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val decoded = oldReader.decodeFromString(NewsItem.serializer(), """{"title":"New","link":"https://e.org/n","contentHtml":"<p>x</p>"}""")
        assertEquals("New", decoded.title)
    }

    @Test
    fun `native reader reads JSON-LD story text and the page social image without scripts`() {
        val page = """
            <!doctype html><html><head>
              <title>River plan approved</title>
              <meta property="og:title" content="River plan approved">
              <meta property="og:image" content="https://cdn.example/river.jpg">
              <script type="application/ld+json">
              {"@type":"NewsArticle","headline":"River plan approved",
               "articleBody":"The council approved the river plan on Friday after a long public meeting.\n\nWork will begin next spring and is expected to take about two years to finish.\n\nResidents can read the full plan online and send comments until the end of January."}
              </script>
            </head><body><div id="root"></div>
            <script>window.render = function() { document.getElementById('root').innerHTML = '<p>from script</p>'; };</script>
            </body></html>
        """.trimIndent()
        val article = ArticleReader.extract(page, "https://news.example/river")
        assertNotNull(article)
        article!!
        assertEquals("River plan approved", article.title)
        val text = article.blocks.filter { it.kind == ReaderBlock.PARAGRAPH }.joinToString(" ") { it.text }
        assertTrue(text.contains("council approved the river plan"))
        assertTrue(text.contains("send comments"))
        assertFalse(text.contains("from script"))
        assertTrue(article.blocks.any { it.kind == ReaderBlock.IMAGE && it.url == "https://cdn.example/river.jpg" })
        assertTrue(article.textLength >= ArticleReader.MIN_TEXT_LENGTH)
    }

    @Test
    fun `browser page requests send browser headers and handle redirect cookies`() {
        val headers = NewsStore.pageRequestHeaders()
        assertTrue(headers.getValue("User-Agent").startsWith("Mozilla/5.0"))
        assertTrue(headers.getValue("Accept").contains("text/html"))
        assertTrue(headers.getValue("Accept-Language").contains("en-GB"))
        assertTrue(headers.getValue("Cookie").contains("consent"))
        val store = File("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt").readText()
        assertTrue(store.contains("downloadPage(url: String)"))
        assertTrue(store.contains("httpGet(url, headers = pageRequestHeaders(), collectCookies = true)"))
        assertTrue(store.contains("Set-Cookie"))
        assertTrue(store.contains("MAX_REDIRECTS"))
        assertTrue(store.contains("if (code in 300..399)"))
    }

    @Test
    fun `real BBC saved sample and Guardian saved sample parse into article text`() {
        val bbcHtml = File("tests/fixtures/bbc-news-2026-12-26.html").readText()
        val bbc = ArticleReader.extract(bbcHtml, "https://www.bbc.co.uk/news/articles/cqlyyvv34eydo")
        assertNotNull("BBC saved sample did not parse", bbc)
        bbc!!
        assertEquals("Russia resumes strikes across Ukraine after ceasefire ends", bbc.title)
        val bbcText = bbc.blocks.filter { it.kind == ReaderBlock.PARAGRAPH }.joinToString(" ") { it.text }
        assertTrue(bbcText.contains("Russia has restarted strikes across Ukraine"))
        assertTrue(bbcText.contains("Ballistic missiles hit the capital"))
        assertTrue(bbcText.contains("Overnight strikes have also been recorded"))
        assertFalse(bbcText.contains("Related topics"))
        assertTrue(bbc.hasImages)

        val guardianHtml = File("tests/fixtures/guardian-2026-12-26.html").readText()
        val guardian = ArticleReader.extract(
            guardianHtml,
            "https://www.theguardian.com/uk-news/2026/dec/26/heavy-rain-forecast-weather-boxing-day-one-of-warmest-christmas-days-on-record",
        )
        assertNotNull("Guardian saved sample did not parse", guardian)
        guardian!!
        assertEquals("Heavy rain forecast after one of UK’s warmest Christmas Days on record", guardian.title)
        val guardianText = guardian.blocks.filter { it.kind == ReaderBlock.PARAGRAPH }.joinToString(" ") { it.text }
        assertTrue(guardianText.contains("Heavy rain is expected to follow"))
        assertTrue(guardianText.contains("The Met Office issued a yellow warning"))
        assertFalse(guardianText.contains("Most viewed"))
    }

    @Test
    fun `Open Graph description is used as stand-in when page body has no readable text`() {
        val description = "One person was killed and 13 others injured in a strike in Kyiv, with attacks also reported in Zaporizhzhia and Odessa."
        val page = """<!doctype html><html><head>
            <title>Russia resumes strikes across Ukraine after ceasefire ends</title>
            <meta property="og:title" content="Russia resumes strikes across Ukraine after ceasefire ends">
            <meta property="og:description" content="$description">
            </head><body><div id="root"></div><script>window.render = function() {};</script></body></html>""".trimIndent()
        val article = ArticleReader.extract(page, "https://www.bbc.co.uk/news/articles/example")
        assertNotNull(article)
        val text = article!!.blocks.joinToString(" ") { it.text }
        assertTrue(text.contains("One person was killed"))
        assertFalse(text.contains("window.render"))
    }

    @Test
    fun `story view defaults to extracted text states when full text is missing and offers browser`() {
        val screen = File("lawnchair/src/app/lawnchair/slingshot/news/ArticleScreen.kt").readText()
        assertTrue(screen.contains("ArticleReader.extractFeedContent"))
        assertTrue(screen.contains("readerMode = true"))
        assertTrue(screen.contains("R.string.slingshot_news_full_text_unavailable"))
        assertTrue(screen.contains("R.string.slingshot_news_open_in_browser"))
        assertTrue(screen.contains("val summaryArticle = item.summary"))
        assertTrue(screen.contains("summaryOnly"))
        assertTrue(screen.contains("readerMessage = summaryMessage"))
        assertTrue(screen.contains("val chosen = realArticle ?: summaryArticle"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("name=\"slingshot_news_full_text_unavailable\""))
        assertTrue(strings.contains("could not fetch the full text"))
        assertNull(ArticleReader.extractFeedContent("", "https://e.org"))
        assertNull(ArticleReader.extractFeedContent("   ", "https://e.org"))
    }
}
