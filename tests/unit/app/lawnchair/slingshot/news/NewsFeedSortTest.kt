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
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFeedSortTest {

    private fun text(path: String) = File(path).readText()

    private fun story(title: String, link: String, image: String? = null) = NewsItem(
        title = title,
        link = link,
        imageUrl = image,
    )

    @Test
    fun `feed stories keep text only stories and group the same headline`() {
        val items = listOf(
            story("No image", "https://example.org/1"),
            story("Blank image", "https://example.org/2", "  "),
            story("Has image", "https://example.org/3", "https://example.org/3.jpg"),
            story("Duplicate", "https://example.org/3", "https://example.org/3.jpg"),
            story("Has image!", "https://example.org/4", "https://example.org/4.jpg"),
            story("Second image", "https://example.org/5", "https://example.org/5.jpg"),
        )
        val shown = feedStories(items)
        assertEquals(listOf("No image", "Blank image", "Has image", "Second image"), shown.map { it.title })
        assertEquals(6, items.size)
    }

    @Test
    fun `saved order wins and new sources stay at the end`() {
        val sources = listOf(
            NewsSource(id = "a", name = "A", url = "https://a.example/rss"),
            NewsSource(id = "b", name = "B", url = "https://b.example/rss"),
            NewsSource(id = "c", name = "C", url = "https://c.example/rss"),
            NewsSource(id = "d", name = "D", url = "https://d.example/rss"),
        )
        val ordered = NewsStore.orderSources(sources, listOf("c", "missing", "a", "c"))
        assertEquals(listOf("c", "a", "b", "d"), ordered.map { it.id })
        assertEquals(listOf("a", "b", "c", "d"), NewsStore.orderSources(sources, emptyList()).map { it.id })
    }

    @Test
    fun `news panel shows all stories and has a sort feeds page`() {
        val panel = text("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        assertTrue(panel.contains("NewsFilters.visibleFeed(allFeedItems, readLinks, hideRead, blockedWords, blockedSources)"))
        assertTrue(panel.contains("uniqueStories(savedStories)"))
        assertTrue(panel.contains("slingshot_news_sort_feeds"))
        assertTrue(panel.contains("NewsSourceSort("))
        assertTrue(panel.contains("showSortSources = true"))

        val sort = text("lawnchair/src/app/lawnchair/slingshot/news/NewsSourceSort.kt")
        assertTrue(sort.contains("NewsStore.allSourcesOrdered(context)"))
        assertTrue(sort.contains("NewsStore.setSourceOrder(context"))
        assertTrue(sort.contains("NewsStore.resetSourceOrder(context)"))
        assertTrue(sort.contains("NewsStore.cached(context, source.id)"))
        assertTrue(sort.contains("Icons.Filled.KeyboardArrowUp"))
        assertTrue(sort.contains("Icons.Filled.KeyboardArrowDown"))

        val store = text("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt")
        assertTrue(store.contains("KEY_SOURCE_ORDER = \"news_source_order\""))
        assertTrue(store.contains("orderSources("))
        assertTrue(store.contains("sourceOrder(context)"))

        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        assertTrue(strings.contains("name=\"slingshot_news_sort_feeds\">Sort feeds</string>"))
        assertTrue(strings.contains("name=\"slingshot_news_sort_reset\">Reset order</string>"))

        val schema = text("docs/slingshot-extra-settings.schema.json")
        assertTrue(schema.contains("slingshot_news.news_source_order"))
    }

    @Test
    fun `version 2 0 38 is set in the build and release workflow`() {
        val gradle = text("build.gradle")
        assertTrue(gradle.contains("version = \"2.0.38\""))
        assertTrue(gradle.contains("versionCode 52"))
        val workflow = text(".github/workflows/slingshot-build-release.yml")
        assertTrue(workflow.contains("VERSION: 2.0.38"))
        assertTrue(workflow.contains("BUILD_NUMBER: 52"))
        assertTrue(workflow.contains("out/slingshot-2.0.38-debug.apk"))
    }
}
