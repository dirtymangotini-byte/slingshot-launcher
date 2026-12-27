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
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsImageRecoveryTest {

    private fun storeSource() =
        File("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt").readText()

    @Test
    fun `google hosts never get the simple consent cookie and other hosts do`() {
        assertTrue(NewsStore.isGoogleHost("https://news.google.com/rss/articles/X"))
        assertTrue(NewsStore.isGoogleHost("https://consent.google.com/c/o?continue=x"))
        assertTrue(NewsStore.isGoogleHost("https://www.google.com/"))
        assertFalse(NewsStore.isGoogleHost("https://www.bbc.com/news"))
        assertFalse(NewsStore.isGoogleHost("https://notgoogle.com.example/"))
        assertFalse(NewsStore.isGoogleHost("not a url"))

        val store = storeSource()
        assertTrue(store.contains("if (!isGoogleHost(current))"))
        assertTrue(store.contains("setRequestProperty(\"Cookie\", parts.joinToString(\"; \"))"))
        // The normal page call still keeps the simple consent cookie for other sites.
        assertTrue(store.contains("httpGet(url, headers = pageRequestHeaders(), collectCookies = true)"))
        assertTrue(store.contains("\"Cookie\" to \"cookieconsent=accepted; consent=accepted\""))
    }

    @Test
    fun `consent page is detected and not read as article parameters`() {
        assertTrue(GoogleNews.isConsentPage("<html><head><title>Before you continue to Google</title></head></html>"))
        assertTrue(GoogleNews.isConsentPage("<html><body><a href=\"https://consent.google.com/c/o\">x</a></body></html>"))
        assertFalse(
            GoogleNews.isConsentPage(
                """<c-wiz data-n-a-id="CBMi" data-n-a-sg="Acrg" data-n-a-ts="1798318248"></c-wiz>""",
            ),
        )
        assertFalse(GoogleNews.isConsentPage(""))
        val store = storeSource()
        assertTrue(store.contains("GoogleNews.isConsentPage(html)"))
        assertTrue(store.contains("reason=google-consent-wall"))
    }

    @Test
    fun `blocked publisher pages retry with the app user agent`() {
        assertTrue(NewsStore.shouldRetryPageWithAppAgent(BrokenFeedException("HTTP 403")))
        assertTrue(NewsStore.shouldRetryPageWithAppAgent(BrokenFeedException("HTTP 429")))
        assertFalse(NewsStore.shouldRetryPageWithAppAgent(BrokenFeedException("HTTP 404")))
        assertFalse(NewsStore.shouldRetryPageWithAppAgent(IOException("offline")))
        assertFalse(NewsStore.shouldRetryPageWithAppAgent(null))

        val store = storeSource()
        assertTrue(store.contains("internal fun downloadArticlePageForImage(url: String): String"))
        assertTrue(store.contains("headers = pageRequestHeaders(userAgent = USER_AGENT)"))
        assertTrue(store.contains("loadPage = if (enrichImages)"))
    }

    @Test
    fun `image failure reasons separate blocked pages from missing tags`() {
        assertEquals("timeout", NewsStore.imageFailureReason(SocketTimeoutException("slow")))
        assertEquals("offline", NewsStore.imageFailureReason(UnknownHostException("no host")))
        assertEquals("blocked (HTTP 403)", NewsStore.imageFailureReason(BrokenFeedException("HTTP 403")))
        assertEquals("rate-limited (HTTP 429)", NewsStore.imageFailureReason(BrokenFeedException("HTTP 429")))
        assertEquals("http-error (HTTP 500)", NewsStore.imageFailureReason(BrokenFeedException("HTTP 500")))
        assertEquals("error (IllegalStateException)", NewsStore.imageFailureReason(IllegalStateException("x")))

        val store = storeSource()
        assertTrue(store.contains("if (BuildConfig.DEBUG) Log.d(TAG, \"Image missing: \$message\")"))
        assertTrue(store.contains("reason=no-image-tag"))
        assertTrue(store.contains("reason=empty-page"))
        val images = File("lawnchair/src/app/lawnchair/slingshot/news/NewsImages.kt").readText()
        assertTrue(images.contains("if (BuildConfig.DEBUG) Log.d(TAG, \"Image missing: reason=\$reason url=\$url\")"))
        assertTrue(images.contains("blocked (HTTP \$code)"))
        assertTrue(images.contains("decode-failed"))
    }

    @Test
    fun `real feeds fill images for the first stories in parallel and keep story order`() {
        val items = (1..14).map {
            NewsItem(title = "Story $it", link = "https://example.org/$it", source = "Test")
        }
        val calls = AtomicInteger()
        val result = NewsStore.enrichImages(items, maxFetches = 8) { link ->
            calls.incrementAndGet()
            """<meta property="og:image" content="$link.jpg">"""
        }
        assertEquals(8, calls.get())
        assertEquals((1..14).map { "Story $it" }, result.map { it.title })
        assertEquals("https://example.org/1.jpg", result[0].imageUrl)
        assertEquals("https://example.org/8.jpg", result[7].imageUrl)
        assertNull(result[8].imageUrl)
        assertEquals(8, NewsStore.DEFAULT_IMAGE_LOOKUPS)
    }

    @Test
    fun `background feed save without images lets the panel fill them when opened`() {
        val source = NewsSource(id = "google:top", name = "Top stories", url = "https://example.org/rss")
        val now = 10_000_000L
        val rss = """
            <rss version="2.0"><channel><title>Top</title>
              <item><title>A</title><link>https://news.google.com/rss/articles/X</link></item>
            </channel></rss>
        """.trimIndent()
        val background = NewsStore.fetchOutcome(
            source = source,
            cached = null,
            force = false,
            now = now,
            intervalMinutes = 15,
            checkImages = false,
        ) { rss }
        assertTrue(background.error == null)
        assertFalse(background.feed.imagesChecked)
        assertEquals(0, background.feed.imagesVersion)

        var loads = 0
        val opened = NewsStore.fetchOutcome(
            source = source,
            cached = background.feed,
            force = false,
            now = now + 1_000L,
            intervalMinutes = 15,
            resolveLink = { "https://example.org/a" },
            loadPage = { """<meta property="og:image" content="https://cdn.example/a.jpg">""" },
        ) {
            loads++
            rss
        }
        assertEquals(1, loads)
        assertTrue(opened.feed.imagesChecked)
        assertEquals(NewsStore.IMAGE_RESOLVER_VERSION, opened.feed.imagesVersion)
        assertEquals("https://cdn.example/a.jpg", opened.items.single().imageUrl)

        val store = storeSource()
        assertTrue(store.contains("fetch(app, source, force = force, enrichImages = false)"))
        assertEquals(3, NewsStore.IMAGE_RESOLVER_VERSION)
    }

    @Test
    fun `feed-only save with all images from the feed is ready for the panel`() {
        val source = NewsSource(id = "site:bbc", name = "BBC News", url = "https://example.org/rss")
        val now = 10_000_000L
        val rss = """
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel><title>BBC</title>
              <item><title>A</title><link>https://www.bbc.com/news/a</link>
                <media:thumbnail url="https://ichef.bbci.co.uk/a.jpg"/></item>
            </channel></rss>
        """.trimIndent()
        val background = NewsStore.fetchOutcome(
            source = source,
            cached = null,
            force = false,
            now = now,
            intervalMinutes = 15,
            checkImages = false,
        ) { rss }
        assertEquals("https://ichef.bbci.co.uk/a.jpg", background.items.single().imageUrl)
        assertTrue(background.feed.imagesChecked)
        assertEquals(NewsStore.IMAGE_RESOLVER_VERSION, background.feed.imagesVersion)
    }
}
