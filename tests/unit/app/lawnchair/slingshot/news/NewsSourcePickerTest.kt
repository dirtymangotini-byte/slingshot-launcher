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

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsSourcePickerTest {

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun sourceText(path: String) = File("lawnchair/src/app/lawnchair/slingshot/$path").readText()

    @Test
    fun `gzip and plain feed bodies decode to text`() {
        val xml = "<rss><channel><item><title>Gzip story</title></item></channel></rss>"
        assertEquals(xml, NewsStore.decodeBody(gzip(xml), "gzip"))
        assertEquals(xml, NewsStore.decodeBody(gzip(xml), null))
        assertEquals(xml, NewsStore.decodeBody(xml.toByteArray(), null))
        assertEquals(xml, NewsStore.decodeBody(xml.toByteArray(), "identity"))
    }

    @Test
    fun `add news source page has language search popular cards collapsible topics and add or remove buttons`() {
        val picker = sourceText("news/NewsSourcePicker.kt")
        listOf(
            "slingshot_news_add_source_title",
            "slingshot_news_search_sources_hint",
            "slingshot_news_most_popular",
            "NewsLanguage.entries",
            "slingshot_news_language",
            "NewsSources.searchSources",
            "NewsSources.popularSources",
            "NewsTopics.ORDER",
            "expandedTopics",
            "Icons.Filled.Add",
            "Icons.Filled.Check",
            "NewsStore.toggleSourceInPicker",
            "slingshot_news_source_added",
            "surfaceContainerHigh",
            "Icons.Filled.KeyboardArrowDown",
        ).forEach { needle -> assertTrue("Missing $needle in NewsSourcePicker", picker.contains(needle)) }
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        listOf(
            "slingshot_news_add_source_title",
            "slingshot_news_search_sources_hint",
            "slingshot_news_most_popular",
            "slingshot_news_topic_news",
            "slingshot_news_topic_technology",
            "slingshot_news_topic_games",
            "slingshot_news_topic_entertainment",
            "slingshot_news_topic_sports",
            "slingshot_news_topic_science",
            "slingshot_news_topic_business",
            "slingshot_news_topic_health",
            "slingshot_news_source_add",
            "slingshot_news_source_remove",
        ).forEach { name -> assertTrue("Missing string $name", strings.contains("name=\"$name\"")) }
        assertTrue(strings.contains("name=\"slingshot_news_add_source\">Add news source<"))
        assertTrue(strings.contains("name=\"slingshot_news_add_custom_source\">Add a source by URL<"))
    }

    @Test
    fun `picker shows first on news open and from news settings`() {
        val panel = sourceText("news/NewsPanel.kt")
        assertTrue(panel.contains("startWithSourcePicker || !NewsStore.hasSeenSourcePicker(context)"))
        assertTrue(panel.contains("NewsSourcePicker(onDone"))
        assertTrue(panel.contains("NewsStore.setSourcePickerSeen(context)"))
        // 2.0.40: Add news source moved off the news chip row into News settings.
        assertTrue(panel.contains("NewsSettingsScreen("))
        val newsSettings = sourceText("news/NewsSettings.kt")
        assertTrue(newsSettings.contains("slingshot_news_add_source_title"))
        assertFalse(panel.contains("slingshot_news_add_source_chip"))
        val activity = sourceText("news/SlingshotNewsActivity.kt")
        assertTrue(activity.contains("EXTRA_ADD_SOURCE"))
        assertTrue(activity.contains("addSource: Boolean = false"))
        assertTrue(activity.contains("finishOnPickerDone = addSource"))
        val settings = sourceText("ui/SlingshotNewsSettings.kt")
        assertTrue(settings.contains("SlingshotNewsActivity.open(context, addSource = true)"))
        assertTrue(settings.contains("NewsStore.removeUserSource(context, source.id)"))
        assertTrue(settings.contains("NewsTopics.ORDER.forEach"))
        assertTrue(settings.contains("R.string.slingshot_news_add_custom_source"))
        val search = sourceText("ui/SettingsSearch.kt")
        assertTrue(search.contains("R.string.slingshot_news_add_custom_source"))
    }

    @Test
    fun `new settings keys keep old backups working and have downgrade defaults`() {
        val store = sourceText("news/NewsStore.kt")
        listOf(
            "KEY_ADDED_SOURCES = \"news_added_sources\"",
            "KEY_SOURCE_PICKER_SEEN = \"news_source_picker_seen\"",
            "KEY_LANGUAGE = \"news_language\"",
            "NewsSources.isStarter(id)",
            "toggleSourceInPicker",
            "hasSeenSourcePicker",
            "fun language(context: Context)",
            "decodeBody",
        ).forEach { needle -> assertTrue("Missing $needle in NewsStore", store.contains(needle)) }

        val schema = File("docs/slingshot-extra-settings.schema.json").readText()
        listOf(
            "slingshot_news.news_added_sources",
            "slingshot_news.news_source_picker_seen",
            "slingshot_news.news_language",
            "2.0.17",
        ).forEach { needle -> assertTrue("Schema is missing $needle", schema.contains(needle)) }
        assertTrue(schema.contains("EN-GB") && schema.contains("EN-US"))
    }

    @Test
    fun `old and new news source data load in both directions`() {
        val oldJson = """{"id":"site:bbc","name":"BBC News","url":"https://feeds.bbci.co.uk/news/rss.xml","builtIn":true}"""
        val old = Json { ignoreUnknownKeys = true }.decodeFromString(NewsSource.serializer(), oldJson)
        assertEquals("BBC News", old.name)
        assertEquals(NewsTopics.NEWS, old.topic)
        assertEquals("", old.mark)
        assertEquals(0L, old.color)

        val newSource = NewsSources.builtInSources.first { it.id == "site:bbc-sport" }
        val encoded = Json.encodeToString(NewsSource.serializer(), newSource)
        val oldReader = Json { ignoreUnknownKeys = true }.decodeFromString(NewsSource.serializer(), encoded)
        assertEquals("BBC Sport", oldReader.name)
        assertEquals(NewsTopics.SPORTS, oldReader.topic)
        assertEquals(newSource.mark, oldReader.mark)
        // Encoding ignores the fields an older build does not know.
        val plain = NewsSource(id = "user:x", name = "X", url = "https://example.org/x")
        val minimal = Json.encodeToString(NewsSource.serializer(), plain)
        assertFalse(minimal.contains("userAdded\":true"))
    }
}
