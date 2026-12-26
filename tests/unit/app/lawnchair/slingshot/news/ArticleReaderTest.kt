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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleReaderTest {

    private val baseUrl = "https://news.example/story/1"

    private val normalArticle = """
        <!doctype html>
        <html><head>
          <title>Fallback title - News</title>
          <meta property="og:title" content="Council approves new river bridge &amp; park">
          <meta name="author" content="Jane Doe">
          <meta property="article:published_time" content="2026-12-26T08:00:00Z">
          <style>.ad { display: block; }</style>
          <script>window.tracker = function() { return "ad"; };</script>
        </head><body>
          <header><nav><a href="/">Home</a><a href="/world">World</a></nav></header>
          <aside class="sidebar"><h2>Most read</h2><p>Sidebar story one with enough words to be long.</p></aside>
          <main>
            <article>
              <h1>Council approves new river bridge &amp; park</h1>
              <p class="byline">By Jane Doe</p>
              <time datetime="2026-12-26T08:00:00Z">26 December 2026</time>
              <figure><img src="/img/bridge.jpg" alt="The bridge"></figure>
              <h2>What happens next</h2>
              <p>The council voted on Thursday to approve the new bridge and a public park along the river.</p>
              <p>Work on the bridge is expected to start in the spring and will take about eighteen months to finish.</p>
              <img src="https://cdn.example/plan.jpg" alt="Plan">
              <h3>Costs</h3>
              <p>Officials said the total cost will be published next month, with most of the money coming from the county budget.</p>
              <nav>Share this story on social media</nav>
              <script>document.write("This script text must never appear");</script>
            </article>
          </main>
          <footer><p>Copyright 2026 News Example. All rights reserved worldwide.</p></footer>
        </body></html>
    """.trimIndent()

    private val scriptOnlyPage = """
        <!doctype html><html><head><title>Loading</title>
        <script src="/app.js"></script></head>
        <body><div id="root"></div><noscript>You need JavaScript to run this app.</noscript>
        <script>window.__DATA__ = {"story": "This text lives in a script."};</script></body></html>
    """.trimIndent()

    private val noArticlePage = """
        <!doctype html><html><head><title>Section page</title></head>
        <body><nav><a href="/">Home</a><a href="/news">News</a><a href="/sport">Sport</a></nav>
        <main><h2>Sections</h2><p>Choose a section.</p><p>More links.</p></main>
        <aside><p>Follow us on social media for the latest updates.</p></aside></body></html>
    """.trimIndent()

    @Test
    fun `normal article keeps title byline date body and images and strips menus scripts and sidebars`() {
        val article = ArticleReader.extract(normalArticle, baseUrl)
        assertNotNull(article)
        article!!
        assertEquals("Council approves new river bridge & park", article.title)
        assertEquals("Jane Doe", article.byline)
        assertTrue(article.date.startsWith("2026-12-26"))
        val paragraphs = article.blocks.filter { it.kind == ReaderBlock.PARAGRAPH }.map { it.text }
        assertTrue(paragraphs.any { it.contains("The council voted on Thursday") })
        assertTrue(paragraphs.any { it.contains("eighteen months") })
        assertTrue(paragraphs.any { it.contains("county budget") })
        assertFalse(paragraphs.any { it.contains("Sidebar story") })
        assertFalse(paragraphs.any { it.contains("Share this story") })
        assertFalse(paragraphs.any { it.contains("script text must never appear") })
        assertFalse(paragraphs.any { it.contains("Copyright") })
        val headings = article.blocks.filter { it.kind == ReaderBlock.HEADING }.map { it.text }
        assertEquals(listOf("What happens next", "Costs"), headings)
        val images = article.blocks.filter { it.kind == ReaderBlock.IMAGE }.map { it.url }
        assertTrue(images.contains("https://news.example/img/bridge.jpg"))
        assertTrue(images.contains("https://cdn.example/plan.jpg"))
        assertTrue(article.textLength >= ArticleReader.MIN_TEXT_LENGTH)
        // No script or style text survived into the reader text.
        val allText = article.blocks.joinToString(" ") { it.text }
        assertFalse(allText.contains("window.tracker"))
        assertFalse(allText.contains(".ad"))
    }

    @Test
    fun `script only page has no reader extract and is marked as needing JavaScript`() {
        assertNull(ArticleReader.extract(scriptOnlyPage, baseUrl))
        assertTrue(ArticleReader.pageHasLittleText(scriptOnlyPage))
        assertEquals(
            "This page needs JavaScript to show text. JavaScript is off in Slingshot.",
            NewsReading.readerUnavailableMessage(articleAvailable = false, pageNeedsJavaScript = true),
        )
    }

    @Test
    fun `page with no article returns no reader extract and says reader mode is not available`() {
        assertNull(ArticleReader.extract(noArticlePage, baseUrl))
        assertEquals(
            "Reader mode is not available for this page",
            NewsReading.readerUnavailableMessage(articleAvailable = false, pageNeedsJavaScript = false),
        )
        assertNull(NewsReading.readerUnavailableMessage(articleAvailable = true, pageNeedsJavaScript = false))
    }

    @Test
    fun `short or empty pages are not offered in reader mode`() {
        assertNull(ArticleReader.extract("", baseUrl))
        assertNull(ArticleReader.extract("<html><body><p>Too short.</p></body></html>", baseUrl))
    }

    @Test
    fun `saved reader extract round trips through JSON`() {
        val article = ArticleReader.extract(normalArticle, baseUrl)!!
        val json = ArticleReader.encode(article)
        assertEquals(article, ArticleReader.decode(json))
        assertNull(ArticleReader.decode("not json"))
        assertNull(ArticleReader.decode(null))
    }

    @Test
    fun `reader font size defaults to normal and cycles small normal large`() {
        assertEquals(ReaderFontSize.NORMAL, ReaderFontSize.fromKey(null))
        assertEquals(ReaderFontSize.NORMAL, ReaderFontSize.fromKey("unknown"))
        assertEquals(ReaderFontSize.SMALL, ReaderFontSize.fromKey("small"))
        assertEquals(ReaderFontSize.LARGE, ReaderFontSize.fromKey("large"))
        assertEquals(ReaderFontSize.NORMAL, ReaderFontSize.SMALL.next())
        assertEquals(ReaderFontSize.LARGE, ReaderFontSize.NORMAL.next())
        assertEquals(ReaderFontSize.SMALL, ReaderFontSize.LARGE.next())
        assertTrue(ReaderFontSize.SMALL.bodySp < ReaderFontSize.NORMAL.bodySp)
        assertTrue(ReaderFontSize.NORMAL.bodySp < ReaderFontSize.LARGE.bodySp)
    }

    @Test
    fun `open stories in Slingshot is on by default and off opens the browser path`() {
        assertTrue(NewsReading.DEFAULT_OPEN_IN_SLINGSHOT)
        assertTrue(NewsReading.openInSlingshot(null))
        assertEquals(StoryOpenTarget.SLINGSHOT, NewsReading.target(null))
        assertEquals(StoryOpenTarget.SLINGSHOT, NewsReading.target(true))
        assertFalse(NewsReading.openInSlingshot(false))
        assertEquals(StoryOpenTarget.BROWSER, NewsReading.target(false))
    }

    @Test
    fun `article failure keeps the reason and retry goes back to loading`() {
        val loading = ArticleStates.loading()
        assertEquals(ArticleLoadStatus.LOADING, loading.status)
        val failed = ArticleStates.failed("No internet connection.")
        assertEquals(ArticleLoadStatus.FAILED, failed.status)
        assertEquals("No internet connection.", failed.error)
        assertFalse(failed.fromSavedCopy)
        val retried = ArticleStates.retry(failed)
        assertEquals(ArticleLoadStatus.LOADING, retried.status)
        assertNull(retried.error)
        assertEquals(1, retried.retryCount)
        val loaded = ArticleStates.loaded(retried.retryCount)
        assertEquals(ArticleLoadStatus.LOADED, loaded.status)
        assertNull(loaded.error)
        assertEquals(1, loaded.retryCount)
        val secondRetry = ArticleStates.retry(ArticleStates.failed("Slow.", 1, fromSavedCopy = true))
        assertEquals(2, secondRetry.retryCount)
        assertTrue(secondRetry.fromSavedCopy)
    }
}
