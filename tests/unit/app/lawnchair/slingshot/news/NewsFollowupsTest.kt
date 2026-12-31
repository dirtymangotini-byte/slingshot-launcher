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
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFollowupsTest {

    private fun text(path: String) = File(path).readText()

    private fun story(
        title: String,
        link: String,
        source: String = "BBC",
        image: String? = null,
        summary: String = "",
    ) = NewsItem(title = title, link = link, source = source, imageUrl = image, summary = summary)

    @Test
    fun `visible feed keeps text only stories and applies read muted word and source filters`() {
        val items = listOf(
            story("Text only", "https://e.org/1", "BBC"),
            story("Has image", "https://e.org/2", "Guardian", "https://e.org/2.jpg"),
            story("Football results", "https://e.org/3", "Sky"),
            story("Other", "https://e.org/4", "CNN", summary = "a story about football"),
        )
        val all = NewsFilters.visibleFeed(items, emptySet(), true, emptyList(), emptyList())
        assertEquals(listOf("Text only", "Has image", "Football results", "Other"), all.map { it.title })

        val unread = NewsFilters.visibleFeed(items, setOf("https://e.org/1"), true, emptyList(), emptyList())
        assertFalse(unread.any { it.link == "https://e.org/1" })

        val mutedWord = NewsFilters.visibleFeed(items, emptySet(), false, listOf("football"), emptyList())
        assertEquals(listOf("Text only", "Has image"), mutedWord.map { it.title })

        val mutedSource = NewsFilters.visibleFeed(items, emptySet(), false, emptyList(), listOf("sky"))
        assertEquals(listOf("Text only", "Has image", "Other"), mutedSource.map { it.title })
    }

    @Test
    fun `search finds stories in title summary and source without duplicates`() {
        val items = listOf(
            story("River plan approved", "https://e.org/1", "BBC"),
            story("Budget update", "https://e.org/2", "Guardian", summary = "The river plan costs more"),
            story("River plan approved", "https://e.org/1", "BBC"),
            story("Sports", "https://e.org/3", "Sky"),
        )
        assertEquals(
            listOf("https://e.org/1", "https://e.org/2"),
            NewsFilters.search(items, "river").map { it.link },
        )
        assertEquals(listOf("https://e.org/3"), NewsFilters.search(items, "sky").map { it.link })
        assertTrue(NewsFilters.search(items, "   ").isEmpty())
        assertTrue(NewsFilters.search(items, "missing").isEmpty())
    }

    @Test
    fun `saved folders encode assign and remove`() {
        val names = SavedFolders.decodeNames(SavedFolders.encodeNames(listOf("Read later", "Tech", "Read later")))
        assertEquals(listOf("Read later", "Tech"), names)
        var map = SavedFolders.assign(emptyMap(), "https://e.org/1", "Tech")
        map = SavedFolders.assign(map, "https://e.org/2", "Read later")
        assertEquals("Tech", map["https://e.org/1"])
        assertEquals(map, SavedFolders.decodeMap(SavedFolders.encodeMap(map)))
        map = SavedFolders.assign(map, "https://e.org/1", null)
        assertFalse(map.containsKey("https://e.org/1"))
        val (nextNames, nextMap) = SavedFolders.removeFolder(listOf("Read later", "Tech"), map, "Read later")
        assertEquals(listOf("Tech"), nextNames)
        assertTrue(nextMap.isEmpty())
    }

    @Test
    fun `feed errors decode from the phone format`() {
        val decoded = NewsStore.decodeFeedErrors(
            "site:bbc\tNO_NETWORK\ttimed out\nsite:sky\tBROKEN_FEED\tHTTP 503\nbad line\n",
        )
        assertEquals(FeedError.NO_NETWORK to "timed out", decoded["site:bbc"])
        assertEquals(FeedError.BROKEN_FEED to "HTTP 503", decoded["site:sky"])
        assertEquals(2, decoded.size)
    }

    @Test
    fun `news follow up screens and controls are wired`() {
        val panel = text("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        listOf(
            "NewsSearchScreen(",
            "NewsFeedStatusScreen(",
            "SavedFolderBar(",
            "NewFolderDialog(",
            "NewsStore.markRead(context, item.link)",
            "NewsStore.markAllRead(",
            "NewsStore.setHideRead(context, next)",
            "NewsStore.addBlockedSource(context, item.source)",
            "slingshot_news_hide_read",
            "slingshot_news_mark_all_read",
            "slingshot_news_feed_status",
            "StoryMenu(",
            "copyLink(context, item)",
            "shareStory(context, item)",
        ).forEach { needle -> assertTrue("Missing $needle in NewsPanel", panel.contains(needle)) }

        val search = text("lawnchair/src/app/lawnchair/slingshot/news/NewsSearch.kt")
        assertTrue(search.contains("NewsFilters.search(all, query)"))
        assertTrue(search.contains("uniqueStories(feedItems + savedStories)"))

        val status = text("lawnchair/src/app/lawnchair/slingshot/news/NewsFeedStatus.kt")
        assertTrue(status.contains("NewsStore.feedErrors(context)"))
        assertTrue(status.contains("NewsStore.refreshAll(context, force = true)"))
        assertTrue(status.contains("slingshot_news_feed_status_retry"))
        assertTrue(status.contains("slingshot_news_feed_updated"))
        assertTrue(status.contains("time_just_now"))

        val sort = text("lawnchair/src/app/lawnchair/slingshot/news/NewsSourceSort.kt")
        listOf(
            "NewsStore.enabledSources(context)",
            "NewsStore.renameUserSource",
            "NewsStore.removeUserSource",
            "rememberReorderableLazyListState",
            "ReorderableItem(",
            "longPressDraggableHandle(",
            "moveSourceToTop(",
            "moveSourceToBottom(",
            "reorderSources(",
            "slingshot_news_drag_feed",
            "slingshot_news_sort_top",
            "slingshot_news_sort_bottom",
            "feedUpdatedText(updatedAt)",
        ).forEach { needle -> assertTrue("Missing $needle in NewsSourceSort", sort.contains(needle)) }
        // 2.0.40: feeds that are off are not shown here, and the On/Off control is gone.
        assertFalse(sort.contains("allSourcesOrdered"))
        assertFalse(sort.contains("onToggleEnabled"))
        assertFalse(sort.contains("slingshot_news_feed_on"))

        val newsSettings = text("lawnchair/src/app/lawnchair/slingshot/news/NewsSettings.kt")
        listOf(
            "fun NewsSettingsScreen(",
            "slingshot_news_settings",
            "slingshot_news_sort_feeds",
            "slingshot_news_add_source_title",
        ).forEach { needle -> assertTrue("Missing $needle in NewsSettings", newsSettings.contains(needle)) }

        val settings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotNewsSettings.kt")
        assertTrue(settings.contains("NewsStore.setBlockedWords(context"))
        assertTrue(settings.contains("NewsStore.clearBlockedSources(context)"))
        assertTrue(settings.contains("slingshot_news_muted_words"))
        assertTrue(settings.contains("slingshot_news_muted_sources"))

        val widget = text("lawnchair/src/app/lawnchair/slingshot/combo/ComboWidgetRenderer.kt")
        assertTrue(widget.contains("NewsStore.headlinesFor(context, sourceId, 2)"))
        assertTrue(widget.contains("combo_news_second"))
        val layout = text("lawnchair/res/layout/slingshot_combo_card_news.xml")
        assertTrue(layout.contains("combo_news_second"))
        val config = text("lawnchair/src/app/lawnchair/slingshot/combo/ComboWidgetConfigureActivity.kt")
        assertTrue(config.contains("ComboWidgetStore.setNewsSource"))
        assertTrue(config.contains("newsSources.forEach"))
        val store = text("lawnchair/src/app/lawnchair/slingshot/combo/ComboWidgetStore.kt")
        assertTrue(store.contains("fun newsSourceId"))
        assertTrue(store.contains("fun setNewsSource"))

        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        listOf(
            "slingshot_news_all_hidden",
            "slingshot_news_search_title",
            "slingshot_news_hide_read",
            "slingshot_news_feed_status",
            "slingshot_news_saved_new_folder",
            "slingshot_news_muted_words",
            "slingshot_news_search_hint",
            "slingshot_news_settings",
            "slingshot_news_sort_top",
            "slingshot_news_sort_bottom",
            "slingshot_news_sort_feeds_desc",
        ).forEach { name -> assertTrue("Missing string $name", strings.contains("name=\"$name\"")) }
        assertFalse(strings.contains("slingshot_news_feed_no_images"))
    }
}
