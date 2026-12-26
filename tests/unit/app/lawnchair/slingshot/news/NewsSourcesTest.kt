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

import java.net.URI
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsSourcesTest {

    private val sources = NewsSources.builtInSources

    @Test
    fun `bundled list is wide with unique ids and valid addresses`() {
        assertTrue("Expected a wide source list, got ${sources.size}", sources.size >= 100)
        assertEquals("Duplicate source id", sources.size, sources.map { it.id }.toSet().size)
        val urls = sources.map { it.url.trim().lowercase(Locale.US) }
        assertEquals("Duplicate source URL", urls.size, urls.toSet().size)
        sources.forEach { source ->
            assertEquals("Bad URL ${source.url}", source.url, NewsSources.validateUrl(source.url))
            assertTrue("Built-in source ${source.id} must be built in", source.builtIn)
            assertFalse("Built-in source ${source.id} must not be a user source", source.userAdded)
            assertTrue("Source ${source.id} has an unknown topic ${source.topic}", NewsTopics.valid(source.topic))
            assertTrue("Source ${source.id} has no mark", source.mark.isNotBlank())
            assertTrue("Source ${source.id} mark is too long", source.mark.length in 1..4)
            assertTrue("Source ${source.id} must use https", source.url.startsWith("https://"))
            assertNotNull(URI(source.url).host)
        }
    }

    @Test
    fun `every news topic group has sources in the panel order`() {
        assertEquals(
            listOf("Technology", "Games", "Entertainment", "News", "Sports", "Science", "Business", "Health"),
            NewsTopics.ORDER.map { NewsTopics.name(it) },
        )
        NewsTopics.ORDER.forEach { topic ->
            val inTopic = NewsSources.sourcesInTopic(sources, topic)
            assertTrue("Topic $topic is empty", inTopic.size >= 3)
            assertTrue("Topic $topic has a source in another group", inTopic.all { it.topic == topic })
        }
        val total = NewsTopics.ORDER.sumOf { NewsSources.sourcesInTopic(sources, it).size }
        assertEquals(sources.size, total)
    }

    @Test
    fun `requested outlets and topics are present`() {
        val names = sources.map { it.name }.toSet()
        val required = listOf(
            "BBC News", "BBC News UK", "BBC News World", "BBC News Business", "BBC News Technology",
            "BBC News Politics", "BBC News Health", "BBC News Science", "BBC Sport",
            "The Guardian", "The Guardian World", "The Guardian Business", "The Guardian Tech",
            "The Guardian Science", "The Guardian Sport", "The Guardian Culture",
            "Sky News", "Sky News World", "Sky News Business", "Sky News Tech", "Sky Sports",
            "Sky Sports Cricket", "The Independent", "Financial Times", "The Telegraph",
            "The Times (via Google News)", "Daily Mail News", "iNews", "Metro", "Evening Standard",
            "The Economist (via Google News)", "Reuters (via Google News)",
            "Associated Press (via Google News)", "Al Jazeera", "CNN (via Google News)",
            "The New York Times", "The Washington Post", "NPR", "Deutsche Welle", "France 24",
            "Euronews", "ABC News Australia",
            "The Verge", "Ars Technica", "Wired", "TechCrunch", "Engadget", "Hacker News",
            "9to5Google", "Android Authority", "Android Police", "XDA Developers", "Tom's Hardware",
            "The Register", "MIT Technology Review",
            "Eurogamer", "Rock Paper Shotgun", "PC Gamer", "IGN", "Polygon", "Kotaku",
            "GamesRadar+", "Video Games Chronicle", "Nintendo Life (via Google News)",
            "Push Square (via Google News)",
            "ESPN (via Google News)", "The Athletic (via Google News)", "Autosport",
            "Motorsport.com (via Google News)", "Formula 1", "ESPNcricinfo",
            "Bloomberg Markets", "CNBC", "MarketWatch", "Bank of England", "This is Money",
            "MoneySavingExpert (via Google News)",
            "Nature (via Google News)", "New Scientist", "ScienceDaily",
            "BBC Science Focus (via Google News)", "NHS England", "Medical Xpress", "Space.com",
            "NASA", "NASA Breaking News",
            "Variety", "The Hollywood Reporter", "Deadline", "Rolling Stone", "Pitchfork",
            "Empire (via Google News)", "NME",
            "Londonist", "MyLondon", "BBC London", "BBC Manchester", "BBC Scotland", "BBC Wales",
            "BBC Northern Ireland", "Liverpool FC (via Google News)", "Arsenal (via Google News)",
            "Manchester United (via Google News)", "Chelsea (via Google News)", "Tottenham Hotspur",
        )
        required.forEach { name -> assertTrue("Missing source: $name", name in names) }
        // Every Google News site feed says so in the name, so the user knows it is a proxy feed.
        sources.filter { it.url.contains("news.google.com/rss/search") && !it.id.startsWith("google:") }.forEach {
            assertTrue("Proxy source ${it.id} must say via Google News", it.name.contains("via Google News"))
        }
    }

    @Test
    fun `starter sources keep old defaults and all new sources start off`() {
        assertTrue(NewsSources.isStarter("google:top"))
        assertTrue(NewsSources.isStarter("site:bbc"))
        assertTrue(NewsSources.isStarter("site:guardian"))
        assertTrue(NewsSources.isStarter("site:sky"))
        assertTrue(NewsSources.isStarter("site:reuters"))
        assertTrue(NewsSources.isStarter("google:topic:business"))
        NewsSources.topicSources.forEach { assertTrue(NewsSources.isStarter(it.id)) }
        val nonStarter = sources.filter { !NewsSources.isStarter(it.id) }
        assertTrue("Expected many new opt-in sources", nonStarter.size >= 100)
        assertNotNull(sources.firstOrNull { it.id == "google:top" })
    }

    @Test
    fun `marks and colours stay readable in light and dark themes`() {
        sources.forEach { source ->
            val bg = NewsSources.colorOf(source)
            val fg = NewsSources.markTextColor(bg)
            val ratio = NewsSources.contrastRatio(bg, fg)
            assertTrue("Low mark contrast ${"%.2f".format(ratio)} for ${source.id}", ratio >= 4.5)
        }
        // Stable mark colours for the same source across calls.
        val bbc = sources.first { it.id == "site:bbc" }
        assertEquals(NewsSources.colorOf(bbc), NewsSources.colorOf(bbc))
        assertEquals("BBC", bbc.mark)
    }

    @Test
    fun `most popular has working sources and changes order with language`() {
        val ids = sources.map { it.id }.toSet()
        NewsSources.popularIds.forEach { assertTrue("Popular source $it missing", it in ids) }
        val uk = NewsSources.popularSources(sources, NewsLanguage.EN_GB)
        val us = NewsSources.popularSources(sources, NewsLanguage.EN_US)
        assertEquals(NewsSources.popularIds.size, uk.size)
        assertEquals(NewsSources.popularIds.size, us.size)
        assertEquals("site:bbc", uk.first().id)
        assertEquals("site:ap", us.first().id)
        assertTrue(uk.any { it.topic == NewsTopics.NEWS })
        assertTrue(uk.any { it.topic == NewsTopics.GAMES })
        assertTrue(uk.any { it.topic == NewsTopics.SPORTS })
        assertTrue(uk.any { it.topic == NewsTopics.SCIENCE })
        assertTrue(uk.any { it.topic == NewsTopics.BUSINESS })
        assertEquals("EN-GB", NewsLanguage.fromKey("en-gb").key)
        assertEquals("EN-US", NewsLanguage.fromKey("EN-US").key)
        assertEquals("EN-GB", NewsLanguage.fromKey("unknown").key)
        assertEquals("EN-GB", NewsLanguage.fromKey(null).key)
    }

    @Test
    fun `source search works offline across name topic mark and host`() {
        assertEquals("arsenal", NewsSources.searchSources(sources, "  ARSENAL ").first().id.removePrefix("site:"))
        val tech = NewsSources.searchSources(sources, "technology")
        assertTrue(tech.size >= 10)
        assertTrue(tech.any { it.id == "site:bbc-technology" })
        assertTrue(NewsSources.searchSources(sources, "bbc sport").any { it.id == "site:bbc-sport" })
        assertTrue(NewsSources.searchSources(sources, "independent.co.uk").any { it.id == "site:independent" })
        assertTrue(NewsSources.searchSources(sources, "").isEmpty())
        assertTrue(NewsSources.searchSources(sources, "   ").isEmpty())
        assertTrue(NewsSources.searchSources(sources, "no-such-outlet-xyz").isEmpty())
    }

    @Test
    fun `Google News search follows the picked language`() {
        val uk = NewsSources.googleNewsSearchUrl("site:thetimes.com", NewsLanguage.EN_GB)
        val us = NewsSources.googleNewsSearchUrl("site:thetimes.com", NewsLanguage.EN_US)
        assertTrue(uk.contains("hl=en-GB&gl=GB&ceid=GB:en"))
        assertTrue(us.contains("hl=en-US&gl=US&ceid=US:en"))
        assertTrue(uk.contains("q=site%3Athetimes.com"))
        assertTrue(uk != us)
        val search = NewsSources.searchSource("storm", NewsLanguage.EN_US)
        assertTrue(search.url.contains("ceid=US:en"))
        assertEquals(NewsTopics.NEWS, search.topic)
    }

    @Test
    fun `user sources keep their fields and merge without duplicate built-in URLs`() {
        val parsed = NewsSources.parseUserSources("My Feed|https://example.org/feed.xml\nBroken|not a url\n")
        assertEquals(1, parsed.size)
        assertEquals("My Feed", parsed[0].name)
        assertTrue(parsed[0].userAdded)
        assertEquals(NewsTopics.NEWS, parsed[0].topic)
        assertTrue(parsed[0].mark.isNotBlank())
        val duplicate = NewsSource(
            id = "user:dup",
            name = "BBC again",
            url = "https://feeds.bbci.co.uk/news/rss.xml",
            userAdded = true,
        )
        val merged = NewsSources.allSources(parsed + duplicate)
        assertEquals(sources.size + 1, merged.size)
        assertEquals(1, merged.count { it.url == "https://feeds.bbci.co.uk/news/rss.xml" })
        assertEquals("BBC News", merged.first { it.url == "https://feeds.bbci.co.uk/news/rss.xml" }.name)
    }

    @Test
    fun `monogram fallback names are short and readable`() {
        assertEquals("BN", NewsSources.markFor("BBC News"))
        assertEquals("G", NewsSources.markFor("The Guardian"))
        assertEquals("F1", NewsSources.markFor("Formula 1"))
        assertEquals("RPS", NewsSources.markFor("Rock Paper Shotgun"))
        assertEquals("X", NewsSources.markFor("X").take(1))
    }
}
