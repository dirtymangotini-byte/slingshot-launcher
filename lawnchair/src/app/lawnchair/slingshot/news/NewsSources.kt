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
import java.net.URLEncoder
import java.util.Locale

/** Editor for the bundled news sources: the topic groups used by the panel and the source picker. */
object NewsTopics {
    const val NEWS = "news"
    const val TECHNOLOGY = "technology"
    const val GAMES = "games"
    const val ENTERTAINMENT = "entertainment"
    const val SPORTS = "sports"
    const val SCIENCE = "science"
    const val BUSINESS = "business"
    const val HEALTH = "health"

    /** Topic order shown in the Add news source page and the settings list. */
    val ORDER: List<String> = listOf(
        TECHNOLOGY,
        GAMES,
        ENTERTAINMENT,
        NEWS,
        SPORTS,
        SCIENCE,
        BUSINESS,
        HEALTH,
    )

    fun name(topic: String): String = when (topic) {
        TECHNOLOGY -> "Technology"
        GAMES -> "Games"
        ENTERTAINMENT -> "Entertainment"
        NEWS -> "News"
        SPORTS -> "Sports"
        SCIENCE -> "Science"
        BUSINESS -> "Business"
        HEALTH -> "Health"
        else -> "News"
    }

    fun valid(topic: String): Boolean = topic in ORDER
}

/** Language of the Google News search and the Most popular order. All bundled feeds are English. */
enum class NewsLanguage(val key: String, val edition: String, val shortLabel: String) {
    EN_GB("EN-GB", "hl=en-GB&gl=GB&ceid=GB:en", "English (UK)"),
    EN_US("EN-US", "hl=en-US&gl=US&ceid=US:en", "English (US)");

    companion object {
        val DEFAULT = EN_GB

        fun fromKey(raw: String?): NewsLanguage =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Feed addresses used by the news panel. Every bundled address was checked on 2026-12-26: it
 * returned HTTP 200 and at least one RSS or Atom item with the app user agent. Sites without a
 * public feed are read through their Google News site search and the name says "via Google News".
 * Google News public RSS uses the UK edition by default (`hl=en-GB&gl=GB&ceid=GB:en`).
 * Every address is a plain public feed: no key, no account.
 */
object NewsSources {

    const val GOOGLE_TOP = "https://news.google.com/rss?hl=en-GB&gl=GB&ceid=GB:en"
    private const val GOOGLE_RSS_BASE = "https://news.google.com/rss"

    private val topics = listOf(
        "WORLD" to ("World" to NewsTopics.NEWS),
        "NATION" to ("UK" to NewsTopics.NEWS),
        "BUSINESS" to ("Business" to NewsTopics.BUSINESS),
        "TECHNOLOGY" to ("Technology" to NewsTopics.TECHNOLOGY),
        "ENTERTAINMENT" to ("Entertainment" to NewsTopics.ENTERTAINMENT),
        "SPORTS" to ("Sport" to NewsTopics.SPORTS),
        "SCIENCE" to ("Science" to NewsTopics.SCIENCE),
        "HEALTH" to ("Health" to NewsTopics.HEALTH),
    )

    private const val BBC = 0xFFBB1919
    private const val GUARDIAN = 0xFF052962
    private const val SKY = 0xFF0072CE
    private const val INDEPENDENT = 0xFFE60000
    private const val FT = 0xFF990F3D
    private const val TELEGRAPH = 0xFF1B3A5B
    private const val MAIL = 0xFF1E3A8A
    private const val NYT = 0xFF1A1A1A
    private const val WAPO = 0xFF1A1A1A
    private const val NPR = 0xFF1A7F8E
    private const val CNN = 0xFFCC0000
    private const val REUTERS = 0xFFF26522
    private const val AP = 0xFFD71920
    private const val ALJAZEERA = 0xFFD4A017
    private const val DW = 0xFF0B3A82
    private const val BBC_SPORT = 0xFFF2C800
    private const val VERGE = 0xFF5B2BE0
    private const val ARS = 0xFFFF4E00
    private const val WIRED = 0xFF1A1A1A
    private const val TECHCRUNCH = 0xFF0A9E01
    private const val ENGADGET = 0xFF0066CC
    private const val HN = 0xFFFF6600
    private const val EUROGAMER = 0xFF0F7DC2
    private const val PCGAMER = 0xFF6B4EFF
    private const val IGN = 0xFFBF1313
    private const val POLYGON = 0xFFE4004B
    private const val VARIETY = 0xFF1E3A8A
    private const val ROLLINGSTONE = 0xFFD71920
    private const val BLOOMBERG = 0xFF1A1A1A
    private const val CNBC = 0xFF005594
    private const val NATURE = 0xFF006699
    private const val NEWSCIENTIST = 0xFF005A8C
    private const val NASA = 0xFF0B3D91

    private fun google(query: String): String = googleNewsSearchUrl(query)

    /** Google News top stories. */
    val topStories = NewsSource(
        id = "google:top",
        name = "Top stories",
        url = GOOGLE_TOP,
        builtIn = true,
        topic = NewsTopics.NEWS,
        mark = "GN",
        color = 0xFF1A73E8,
    )

    /** Google News topic pages, UK edition. */
    val topicSources: List<NewsSource> = topics.map { (topic, info) ->
        val (name, group) = info
        NewsSource(
            id = "google:topic:${topic.lowercase(Locale.US)}",
            name = name,
            url = topicUrl(topic),
            builtIn = true,
            topic = group,
            mark = name.take(2).uppercase(Locale.US),
            color = 0xFF1A73E8,
        )
    }

    private fun s(
        id: String,
        name: String,
        url: String,
        topic: String,
        mark: String = "",
        color: Long = 0L,
    ) = NewsSource(
        id = id,
        name = name,
        url = url,
        builtIn = true,
        topic = topic,
        mark = mark.ifBlank { markFor(name) },
        color = color,
    )

    /**
     * Built-in public feeds. The first four are the older Slingshot sources: they stay on by
     * default, along with Google News top stories and topics. All the other built-in feeds are
     * off until Mango adds them in Add news source.
     */
    val siteSources: List<NewsSource> = listOf(
        // Starter sources from earlier Slingshot versions.
        s("site:bbc", "BBC News", "https://feeds.bbci.co.uk/news/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:guardian", "The Guardian", "https://www.theguardian.com/uk-news/rss", NewsTopics.NEWS, "G", GUARDIAN),
        s("site:sky", "Sky News", "https://feeds.skynews.com/feeds/rss/uk.xml", NewsTopics.NEWS, "SKY", SKY),
        s("site:reuters", "Reuters (via Google News)", google("site:reuters.com when:2d"), NewsTopics.NEWS, "R", REUTERS),

        // BBC News and BBC Sport.
        s("site:bbc-uk", "BBC News UK", "https://feeds.bbci.co.uk/news/uk/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-world", "BBC News World", "https://feeds.bbci.co.uk/news/world/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-business", "BBC News Business", "https://feeds.bbci.co.uk/news/business/rss.xml", NewsTopics.BUSINESS, "BBC", BBC),
        s("site:bbc-technology", "BBC News Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml", NewsTopics.TECHNOLOGY, "BBC", BBC),
        s("site:bbc-politics", "BBC News Politics", "https://feeds.bbci.co.uk/news/politics/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-health", "BBC News Health", "https://feeds.bbci.co.uk/news/health/rss.xml", NewsTopics.HEALTH, "BBC", BBC),
        s("site:bbc-science", "BBC News Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml", NewsTopics.SCIENCE, "BBC", BBC),
        s("site:bbc-sport", "BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml", NewsTopics.SPORTS, "BBC", BBC_SPORT),

        // The Guardian.
        s("site:guardian-world", "The Guardian World", "https://www.theguardian.com/world/rss", NewsTopics.NEWS, "G", GUARDIAN),
        s("site:guardian-business", "The Guardian Business", "https://www.theguardian.com/uk/business/rss", NewsTopics.BUSINESS, "G", GUARDIAN),
        s("site:guardian-tech", "The Guardian Tech", "https://www.theguardian.com/uk/technology/rss", NewsTopics.TECHNOLOGY, "G", GUARDIAN),
        s("site:guardian-science", "The Guardian Science", "https://www.theguardian.com/science/rss", NewsTopics.SCIENCE, "G", GUARDIAN),
        s("site:guardian-sport", "The Guardian Sport", "https://www.theguardian.com/uk/sport/rss", NewsTopics.SPORTS, "G", GUARDIAN),
        s("site:guardian-culture", "The Guardian Culture", "https://www.theguardian.com/uk/culture/rss", NewsTopics.ENTERTAINMENT, "G", GUARDIAN),

        // Sky News and Sky Sports.
        s("site:sky-world", "Sky News World", "https://feeds.skynews.com/feeds/rss/world.xml", NewsTopics.NEWS, "SKY", SKY),
        s("site:sky-business", "Sky News Business", "https://feeds.skynews.com/feeds/rss/business.xml", NewsTopics.BUSINESS, "SKY", SKY),
        s("site:sky-tech", "Sky News Tech", "https://feeds.skynews.com/feeds/rss/technology.xml", NewsTopics.TECHNOLOGY, "SKY", SKY),
        s("site:sky-sports", "Sky Sports", "https://feeds.skynews.com/feeds/rss/sports.xml", NewsTopics.SPORTS, "SKY", SKY),
        s("site:sky-cricket", "Sky Sports Cricket", "https://www.skysports.com/rss/12171", NewsTopics.SPORTS, "SKY", SKY),
        s("site:sky-football", "Sky Sports Football", "https://www.skysports.com/rss/12040", NewsTopics.SPORTS, "SKY", SKY),
        s("site:sky-f1", "Sky Sports F1", "https://www.skysports.com/rss/12433", NewsTopics.SPORTS, "SKY", SKY),

        // The Independent (feeds are gzip compressed).
        s("site:independent", "The Independent", "https://www.independent.co.uk/rss", NewsTopics.NEWS, "I", INDEPENDENT),
        s("site:independent-uk", "The Independent UK", "https://www.independent.co.uk/news/uk/rss", NewsTopics.NEWS, "I", INDEPENDENT),
        s("site:independent-world", "The Independent World", "https://www.independent.co.uk/news/world/rss", NewsTopics.NEWS, "I", INDEPENDENT),
        s("site:independent-sport", "The Independent Sport", "https://www.independent.co.uk/sport/rss", NewsTopics.SPORTS, "I", INDEPENDENT),
        s("site:independent-culture", "The Independent Culture", "https://www.independent.co.uk/arts-entertainment/rss", NewsTopics.ENTERTAINMENT, "I", INDEPENDENT),

        // Financial Times, Telegraph, Times, Daily Mail.
        s("site:ft", "Financial Times", "https://www.ft.com/?format=rss", NewsTopics.BUSINESS, "FT", FT),
        s("site:ft-world", "Financial Times World", "https://www.ft.com/world?format=rss", NewsTopics.NEWS, "FT", FT),
        s("site:ft-companies", "FT Companies", "https://www.ft.com/companies?format=rss", NewsTopics.BUSINESS, "FT", FT),
        s("site:ft-tech", "FT Tech", "https://www.ft.com/technology?format=rss", NewsTopics.TECHNOLOGY, "FT", FT),
        s("site:telegraph", "The Telegraph", "https://www.telegraph.co.uk/rss.xml", NewsTopics.NEWS, "TT", TELEGRAPH),
        s("site:telegraph-news", "Telegraph News", "https://www.telegraph.co.uk/news/rss.xml", NewsTopics.NEWS, "TT", TELEGRAPH),
        s("site:telegraph-business", "Telegraph Business", "https://www.telegraph.co.uk/business/rss.xml", NewsTopics.BUSINESS, "TT", TELEGRAPH),
        s("site:telegraph-tech", "Telegraph Tech", "https://www.telegraph.co.uk/technology/rss.xml", NewsTopics.TECHNOLOGY, "TT", TELEGRAPH),
        s("site:telegraph-sport", "Telegraph Sport", "https://www.telegraph.co.uk/sport/rss.xml", NewsTopics.SPORTS, "TT", TELEGRAPH),
        s("site:times", "The Times (via Google News)", google("site:thetimes.com"), NewsTopics.NEWS, "T", 0xFF1A1A1A),
        s("site:dailymail", "Daily Mail News", "https://www.dailymail.co.uk/news/index.rss", NewsTopics.NEWS, "DM", MAIL),
        s("site:dailymail-home", "Daily Mail Home", "https://www.dailymail.co.uk/home/index.rss", NewsTopics.NEWS, "DM", MAIL),
        s("site:dailymail-sport", "Daily Mail Sport", "https://www.dailymail.co.uk/sport/index.rss", NewsTopics.SPORTS, "DM", MAIL),
        s("site:dailymail-science", "Daily Mail Science and Tech", "https://www.dailymail.co.uk/sciencetech/index.rss", NewsTopics.SCIENCE, "DM", MAIL),

        // iNews, Metro, Evening Standard, The Economist.
        s("site:inews", "iNews", "https://inews.co.uk/feed/", NewsTopics.NEWS, "i", 0xFFB00020),
        s("site:metro", "Metro", "https://metro.co.uk/feed/", NewsTopics.NEWS, "M", 0xFF1A73E8),
        s("site:metro-news", "Metro News", "https://metro.co.uk/news/feed/", NewsTopics.NEWS, "M", 0xFF1A73E8),
        s("site:metro-sport", "Metro Sport", "https://metro.co.uk/sport/feed/", NewsTopics.SPORTS, "M", 0xFF1A73E8),
        s("site:standard", "Evening Standard", "https://www.standard.co.uk/rss", NewsTopics.NEWS, "ES", 0xFFC8102E),
        s("site:economist", "The Economist (via Google News)", google("site:economist.com"), NewsTopics.BUSINESS, "E", 0xFFE3120B),
        s("site:economist-business", "The Economist Business", "https://www.economist.com/business/rss.xml", NewsTopics.BUSINESS, "E", 0xFFE3120B),
        s("site:economist-science", "The Economist Science (via Google News)", google("site:economist.com science OR technology"), NewsTopics.SCIENCE, "E", 0xFFE3120B),

        // World news.
        s("site:ap", "Associated Press (via Google News)", google("site:apnews.com"), NewsTopics.NEWS, "AP", AP),
        s("site:aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", NewsTopics.NEWS, "AJ", ALJAZEERA),
        s("site:cnn", "CNN (via Google News)", google("site:cnn.com"), NewsTopics.NEWS, "CNN", CNN),
        s("site:nytimes", "The New York Times", "https://rss.nytimes.com/services/xml/rss/nyt/HomePage.xml", NewsTopics.NEWS, "NYT", NYT),
        s("site:nytimes-world", "NYT World", "https://rss.nytimes.com/services/xml/rss/nyt/World.xml", NewsTopics.NEWS, "NYT", NYT),
        s("site:nytimes-business", "NYT Business", "https://rss.nytimes.com/services/xml/rss/nyt/Business.xml", NewsTopics.BUSINESS, "NYT", NYT),
        s("site:nytimes-tech", "NYT Technology", "https://rss.nytimes.com/services/xml/rss/nyt/Technology.xml", NewsTopics.TECHNOLOGY, "NYT", NYT),
        s("site:nytimes-science", "NYT Science", "https://rss.nytimes.com/services/xml/rss/nyt/Science.xml", NewsTopics.SCIENCE, "NYT", NYT),
        s("site:nytimes-health", "NYT Health", "https://rss.nytimes.com/services/xml/rss/nyt/Health.xml", NewsTopics.HEALTH, "NYT", NYT),
        s("site:nytimes-arts", "NYT Arts", "https://rss.nytimes.com/services/xml/rss/nyt/Arts.xml", NewsTopics.ENTERTAINMENT, "NYT", NYT),
        s("site:wapo", "The Washington Post", "https://feeds.washingtonpost.com/rss/world", NewsTopics.NEWS, "WP", WAPO),
        s("site:wapo-national", "Washington Post National", "https://feeds.washingtonpost.com/rss/national", NewsTopics.NEWS, "WP", WAPO),
        s("site:wapo-business", "Washington Post Business", "https://feeds.washingtonpost.com/rss/business", NewsTopics.BUSINESS, "WP", WAPO),
        s("site:npr", "NPR", "https://feeds.npr.org/1001/rss.xml", NewsTopics.NEWS, "NPR", NPR),
        s("site:npr-world", "NPR World", "https://feeds.npr.org/1004/rss.xml", NewsTopics.NEWS, "NPR", NPR),
        s("site:npr-business", "NPR Business", "https://feeds.npr.org/1006/rss.xml", NewsTopics.BUSINESS, "NPR", NPR),
        s("site:npr-tech", "NPR Technology", "https://feeds.npr.org/1019/rss.xml", NewsTopics.TECHNOLOGY, "NPR", NPR),
        s("site:npr-science", "NPR Science", "https://feeds.npr.org/1007/rss.xml", NewsTopics.SCIENCE, "NPR", NPR),
        s("site:npr-health", "NPR Health", "https://feeds.npr.org/1128/rss.xml", NewsTopics.HEALTH, "NPR", NPR),
        s("site:dw", "Deutsche Welle", "https://rss.dw.com/rdf/rss-en-all", NewsTopics.NEWS, "DW", DW),
        s("site:dw-world", "DW World", "https://rss.dw.com/rdf/rss-en-world", NewsTopics.NEWS, "DW", DW),
        s("site:dw-business", "DW Business", "https://rss.dw.com/rdf/rss-en-bus", NewsTopics.BUSINESS, "DW", DW),
        s("site:dw-science", "DW Science", "https://rss.dw.com/rdf/rss-en-science", NewsTopics.SCIENCE, "DW", DW),
        s("site:dw-sports", "DW Sports", "https://rss.dw.com/rdf/rss-en-sports", NewsTopics.SPORTS, "DW", DW),
        s("site:france24", "France 24", "https://www.france24.com/en/rss", NewsTopics.NEWS, "F24", 0xFF0F4C81),
        s("site:france24-europe", "France 24 Europe", "https://www.france24.com/en/europe/rss", NewsTopics.NEWS, "F24", 0xFF0F4C81),
        s("site:euronews", "Euronews", "https://www.euronews.com/rss", NewsTopics.NEWS, "EN", 0xFF003399),
        s("site:abc-au", "ABC News Australia", "https://www.abc.net.au/news/feed/51120/rss.xml", NewsTopics.NEWS, "ABC", 0xFF1A1A1A),

        // Technology.
        s("site:verge", "The Verge", "https://www.theverge.com/rss/index.xml", NewsTopics.TECHNOLOGY, "V", VERGE),
        s("site:arstechnica", "Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", NewsTopics.TECHNOLOGY, "A", ARS),
        s("site:arstechnica-techlab", "Ars Technica Tech Lab", "https://feeds.arstechnica.com/arstechnica/technology-lab", NewsTopics.TECHNOLOGY, "A", ARS),
        s("site:wired", "Wired", "https://www.wired.com/feed/rss", NewsTopics.TECHNOLOGY, "W", WIRED),
        s("site:techcrunch", "TechCrunch", "https://techcrunch.com/feed/", NewsTopics.TECHNOLOGY, "TC", TECHCRUNCH),
        s("site:engadget", "Engadget", "https://www.engadget.com/rss.xml", NewsTopics.TECHNOLOGY, "E", ENGADGET),
        s("site:hackernews", "Hacker News", "https://hnrss.org/frontpage", NewsTopics.TECHNOLOGY, "Y", HN),
        s("site:9to5google", "9to5Google", "https://9to5google.com/feed/", NewsTopics.TECHNOLOGY, "9", 0xFF1A73E8),
        s("site:androidauthority", "Android Authority", "https://www.androidauthority.com/feed/", NewsTopics.TECHNOLOGY, "AA", 0xFF00897B),
        s("site:androidpolice", "Android Police", "https://www.androidpolice.com/feed/", NewsTopics.TECHNOLOGY, "AP", 0xFFEF5350),
        s("site:xda", "XDA Developers", "https://www.xda-developers.com/feed/", NewsTopics.TECHNOLOGY, "XDA", 0xFFF57C00),
        s("site:tomshardware", "Tom's Hardware", "https://www.tomshardware.com/feeds/all", NewsTopics.TECHNOLOGY, "TH", 0xFFC62828),
        s("site:register", "The Register", "https://www.theregister.com/headlines.atom", NewsTopics.TECHNOLOGY, "R", 0xFF00695C),
        s("site:mittr", "MIT Technology Review", "https://www.technologyreview.com/feed/", NewsTopics.TECHNOLOGY, "MIT", 0xFF1A1A1A),

        // Gaming.
        s("site:eurogamer", "Eurogamer", "https://www.eurogamer.net/feed", NewsTopics.GAMES, "EG", EUROGAMER),
        s("site:rps", "Rock Paper Shotgun", "https://www.rockpapershotgun.com/feed", NewsTopics.GAMES, "RPS", 0xFF1A1A1A),
        s("site:pcgamer", "PC Gamer", "https://www.pcgamer.com/rss/", NewsTopics.GAMES, "PCG", PCGAMER),
        s("site:ign", "IGN", "https://feeds.ign.com/ign/all", NewsTopics.GAMES, "IGN", IGN),
        s("site:polygon", "Polygon", "https://www.polygon.com/rss/index.xml", NewsTopics.GAMES, "P", POLYGON),
        s("site:kotaku", "Kotaku", "https://kotaku.com/rss", NewsTopics.GAMES, "K", 0xFFD71920),
        s("site:gamesradar", "GamesRadar+", "https://www.gamesradar.com/feeds/all", NewsTopics.GAMES, "GR", 0xFFE4004B),
        s("site:vgc", "Video Games Chronicle", "https://www.videogameschronicle.com/feed/", NewsTopics.GAMES, "VGC", 0xFF1A1A1A),
        s("site:nintendolife", "Nintendo Life (via Google News)", google("site:nintendolife.com"), NewsTopics.GAMES, "NL", 0xFFE60012),
        s("site:pushsquare", "Push Square (via Google News)", google("site:pushsquare.com"), NewsTopics.GAMES, "PS", 0xFF003791),

        // Sport.
        s("site:espn", "ESPN (via Google News)", google("site:espn.com"), NewsTopics.SPORTS, "ESPN", 0xFFCC0000),
        s("site:espncricinfo", "ESPNcricinfo", "https://www.espncricinfo.com/rss/content/story/feeds/0.xml", NewsTopics.SPORTS, "CI", 0xFF00843D),
        s("site:athletic", "The Athletic (via Google News)", google("site:theathletic.com"), NewsTopics.SPORTS, "TA", 0xFF1A1A1A),
        s("site:autosport", "Autosport", "https://www.autosport.com/rss/feed/all", NewsTopics.SPORTS, "AS", 0xFFE10600),
        s("site:motorsport", "Motorsport.com (via Google News)", google("site:motorsport.com"), NewsTopics.SPORTS, "MS", 0xFFE10600),
        s("site:f1", "Formula 1", "https://www.formula1.com/en/latest/all.xml", NewsTopics.SPORTS, "F1", 0xFFE10600),

        // Business and money.
        s("site:bloomberg-markets", "Bloomberg Markets", "https://feeds.bloomberg.com/markets/news.rss", NewsTopics.BUSINESS, "BB", BLOOMBERG),
        s("site:bloomberg-tech", "Bloomberg Technology", "https://feeds.bloomberg.com/technology/news.rss", NewsTopics.TECHNOLOGY, "BB", BLOOMBERG),
        s("site:bloomberg-politics", "Bloomberg Politics", "https://feeds.bloomberg.com/politics/news.rss", NewsTopics.NEWS, "BB", BLOOMBERG),
        s("site:cnbc", "CNBC", "https://www.cnbc.com/id/100003114/device/rss/rss.html", NewsTopics.BUSINESS, "CNBC", CNBC),
        s("site:cnbc-world", "CNBC World", "https://www.cnbc.com/id/100727362/device/rss/rss.html", NewsTopics.NEWS, "CNBC", CNBC),
        s("site:cnbc-tech", "CNBC Tech", "https://www.cnbc.com/id/19854910/device/rss/rss.html", NewsTopics.TECHNOLOGY, "CNBC", CNBC),
        s("site:marketwatch", "MarketWatch", "https://feeds.content.dowjones.io/public/rss/mw_topstories", NewsTopics.BUSINESS, "MW", 0xFF00843D),
        s("site:bankofengland", "Bank of England", "https://www.bankofengland.co.uk/rss/news", NewsTopics.BUSINESS, "BoE", 0xFF1A3A5C),
        s("site:thisismoney", "This is Money", "https://www.thisismoney.co.uk/money/index.rss", NewsTopics.BUSINESS, "TiM", 0xFF1E3A8A),
        s("site:moneysavingexpert", "MoneySavingExpert (via Google News)", google("site:moneysavingexpert.com"), NewsTopics.BUSINESS, "MSE", 0xFF0B5FFF),

        // Science and health.
        s("site:nature", "Nature (via Google News)", google("site:nature.com"), NewsTopics.SCIENCE, "N", NATURE),
        s("site:newscientist", "New Scientist", "https://www.newscientist.com/feed/home/", NewsTopics.SCIENCE, "NS", NEWSCIENTIST),
        s("site:sciencedaily", "ScienceDaily", "https://www.sciencedaily.com/rss/all.xml", NewsTopics.SCIENCE, "SD", 0xFF1565C0),
        s("site:sciencefocus", "BBC Science Focus (via Google News)", google("site:sciencefocus.com"), NewsTopics.SCIENCE, "SF", 0xFF1565C0),
        s("site:nhs", "NHS England", "https://www.england.nhs.uk/feed/", NewsTopics.HEALTH, "NHS", 0xFF005EB8),
        s("site:medicalxpress", "Medical Xpress", "https://medicalxpress.com/rss-feed/", NewsTopics.HEALTH, "MX", 0xFF00838F),
        s("site:space", "Space.com", "https://www.space.com/feeds/all", NewsTopics.SCIENCE, "SC", 0xFF283593),
        s("site:nasa", "NASA", "https://www.nasa.gov/feed/", NewsTopics.SCIENCE, "NASA", NASA),
        s("site:nasa-breaking", "NASA Breaking News", "https://www.nasa.gov/rss/dyn/breaking_news.rss", NewsTopics.SCIENCE, "NASA", NASA),

        // Entertainment and culture.
        s("site:variety", "Variety", "https://variety.com/feed/", NewsTopics.ENTERTAINMENT, "V", VARIETY),
        s("site:hollywoodreporter", "The Hollywood Reporter", "https://www.hollywoodreporter.com/feed/", NewsTopics.ENTERTAINMENT, "THR", 0xFF1A1A1A),
        s("site:deadline", "Deadline", "https://deadline.com/feed/", NewsTopics.ENTERTAINMENT, "D", 0xFFD71920),
        s("site:rollingstone", "Rolling Stone", "https://www.rollingstone.com/feed/", NewsTopics.ENTERTAINMENT, "RS", ROLLINGSTONE),
        s("site:pitchfork", "Pitchfork", "https://pitchfork.com/rss/news/", NewsTopics.ENTERTAINMENT, "P", 0xFF1A1A1A),
        s("site:empire", "Empire (via Google News)", google("site:empireonline.com"), NewsTopics.ENTERTAINMENT, "E", 0xFFD71920),
        s("site:nme", "NME", "https://www.nme.com/feed", NewsTopics.ENTERTAINMENT, "NME", 0xFFE4004B),

        // Local news and UK football clubs.
        s("site:londonist", "Londonist", "https://londonist.com/feed", NewsTopics.NEWS, "L", 0xFFE4004B),
        s("site:mylondon", "MyLondon", "https://www.mylondon.news/rss.xml", NewsTopics.NEWS, "ML", 0xFFE4004B),
        s("site:bbc-london", "BBC London", "https://feeds.bbci.co.uk/news/england/london/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-manchester", "BBC Manchester", "https://feeds.bbci.co.uk/news/england/manchester/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-birmingham", "BBC Birmingham", "https://feeds.bbci.co.uk/news/england/birmingham_and_black_country/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-leeds", "BBC Leeds", "https://feeds.bbci.co.uk/news/england/leeds_and_west_yorkshire/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-liverpool", "BBC Liverpool", "https://feeds.bbci.co.uk/news/england/merseyside/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-scotland", "BBC Scotland", "https://feeds.bbci.co.uk/news/scotland/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-wales", "BBC Wales", "https://feeds.bbci.co.uk/news/wales/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:bbc-ni", "BBC Northern Ireland", "https://feeds.bbci.co.uk/news/northern_ireland/rss.xml", NewsTopics.NEWS, "BBC", BBC),
        s("site:liverpoolfc", "Liverpool FC (via Google News)", google("site:liverpoolfc.com"), NewsTopics.SPORTS, "LFC", 0xFFC8102E),
        s("site:arsenal", "Arsenal (via Google News)", google("site:arsenal.com"), NewsTopics.SPORTS, "AFC", 0xFFEF0107),
        s("site:manutd", "Manchester United (via Google News)", google("site:manutd.com"), NewsTopics.SPORTS, "MU", 0xFFDA291C),
        s("site:chelsea", "Chelsea (via Google News)", google("site:chelseafc.com"), NewsTopics.SPORTS, "CFC", 0xFF034694),
        s("site:tottenham", "Tottenham Hotspur", "https://www.tottenhamhotspur.com/rss", NewsTopics.SPORTS, "THFC", 0xFF132257),
    )

    /** Sources on by default: Google News plus the first four news sites from older versions. */
    val starterIds: Set<String> = setOf(
        topStories.id,
        "site:bbc",
        "site:guardian",
        "site:sky",
        "site:reuters",
    ) + topicSources.map { it.id }

    /** Source ids in the Most popular row, in UK order. */
    val popularIds: List<String> = listOf(
        "site:bbc",
        "site:guardian",
        "site:sky",
        "site:independent",
        "site:reuters",
        "site:telegraph",
        "site:times",
        "site:ft",
        "site:economist",
        "site:ap",
        "site:aljazeera",
        "site:cnn",
        "site:nytimes",
        "site:wapo",
        "site:npr",
        "site:bbc-sport",
        "site:sky-sports",
        "site:espn",
        "site:autosport",
        "site:verge",
        "site:arstechnica",
        "site:wired",
        "site:techcrunch",
        "site:engadget",
        "site:hackernews",
        "site:eurogamer",
        "site:pcgamer",
        "site:ign",
        "site:variety",
        "site:rollingstone",
        "site:bloomberg-markets",
        "site:cnbc",
        "site:marketwatch",
        "site:nature",
        "site:newscientist",
        "site:nhs",
        "site:space",
        "site:nasa",
        "site:bbc-london",
        "site:liverpoolfc",
    )

    /** US and global sources moved to the front of Most popular when English (US) is picked. */
    private val usFirstIds: List<String> = listOf(
        "site:ap",
        "site:cnn",
        "site:nytimes",
        "site:wapo",
        "site:npr",
        "site:reuters",
        "site:espn",
        "site:verge",
        "site:arstechnica",
        "site:wired",
        "site:techcrunch",
        "site:engadget",
        "site:hackernews",
        "site:ign",
        "site:variety",
        "site:rollingstone",
        "site:bloomberg-markets",
        "site:cnbc",
        "site:marketwatch",
        "site:nature",
        "site:nasa",
        "site:space",
    )

    val builtInSources: List<NewsSource> = listOf(topStories) + topicSources + siteSources

    fun isStarter(id: String): Boolean = id in starterIds

    fun topicUrl(topic: String): String =
        "$GOOGLE_RSS_BASE/headlines/section/topic/${topic.uppercase(Locale.US)}?${NewsLanguage.DEFAULT.edition}"

    /** Google News keyword search, UK edition unless another language is picked. */
    fun googleNewsSearchUrl(query: String, language: NewsLanguage = NewsLanguage.DEFAULT): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return "$GOOGLE_RSS_BASE/search?q=$encoded&${language.edition}"
    }

    fun searchSource(query: String, language: NewsLanguage = NewsLanguage.DEFAULT): NewsSource {
        val clean = query.trim()
        return NewsSource(
            id = "google:search:${clean.lowercase(Locale.US)}",
            name = "Search: $clean",
            url = googleNewsSearchUrl(clean, language),
            topic = NewsTopics.NEWS,
            mark = "S",
            color = 0xFF1A73E8,
        )
    }

    /** Returns the trimmed http/https URL, or null when it is not a usable feed address. */
    fun validateUrl(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return null
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.US)
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            url
        } catch (_: Exception) {
            null
        }
    }

    fun nameForUrl(url: String): String {
        val host = try {
            URI(url).host?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }
        return host.ifBlank { "News source" }
    }

    /** Stable id for a user URL, so its cache file and on/off switch survive restarts. */
    fun userSourceId(url: String): String {
        val clean = url.trim().lowercase(Locale.US)
        var hash = 0x811c9dc5.toInt()
        for (ch in clean) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return "user:" + Integer.toHexString(hash)
    }

    /** User sources are stored as lines of "name|url". */
    fun parseUserSources(raw: String): List<NewsSource> = raw.split('\n').mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        val sep = trimmed.indexOf('|')
        if (sep <= 0) return@mapNotNull null
        val name = trimmed.substring(0, sep).trim()
        val url = validateUrl(trimmed.substring(sep + 1)) ?: return@mapNotNull null
        NewsSource(
            id = userSourceId(url),
            name = name.ifBlank { nameForUrl(url) },
            url = url,
            userAdded = true,
            topic = NewsTopics.NEWS,
            mark = markFor(name.ifBlank { nameForUrl(url) }),
            color = 0xFF546E7A,
        )
    }.distinctBy { it.url }

    fun encodeUserSources(sources: List<NewsSource>): String =
        sources.filter { it.userAdded }.joinToString("\n") { "${it.name.replace("|", " ")}|${it.url}" }

    /** Merges built-in and user sources; a URL repeated by the user keeps the built-in entry. */
    fun allSources(userSources: List<NewsSource>): List<NewsSource> {
        val known = builtInSources.map { it.url.trim().lowercase(Locale.US) }.toSet()
        val extra = userSources.filter { it.url.trim().lowercase(Locale.US) !in known }
            .distinctBy { it.url.trim().lowercase(Locale.US) }
        return builtInSources + extra
    }

    /** Sources in one topic group, in bundled list order. */
    fun sourcesInTopic(sources: List<NewsSource>, topic: String): List<NewsSource> =
        sources.filter { it.topic == topic }

    /** Most popular sources for the picked language, in a stable order. */
    fun popularSources(sources: List<NewsSource>, language: NewsLanguage): List<NewsSource> {
        val byId = sources.associateBy { it.id }
        val ids = if (language == NewsLanguage.EN_US) {
            usFirstIds + popularIds.filterNot { it in usFirstIds }
        } else {
            popularIds
        }
        return ids.mapNotNull { byId[it] }
    }

    /** Offline search across the bundled and user source list. Matches name, topic, mark and host. */
    fun searchSources(sources: List<NewsSource>, query: String): List<NewsSource> {
        val words = query.trim().lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return sources.filter { source ->
            val text = buildString {
                append(source.name.lowercase(Locale.US)).append(' ')
                append(NewsTopics.name(source.topic).lowercase(Locale.US)).append(' ')
                append(source.mark.lowercase(Locale.US)).append(' ')
                append(nameForUrl(source.url).lowercase(Locale.US))
            }
            words.all { it in text }
        }
    }

    /** Short monogram name for a source tile when the source has no explicit mark. */
    fun markFor(name: String): String {
        val cleaned = name.replace(Regex("\\([^)]*\\)"), " ").removePrefix("The ").trim()
        val words = cleaned.split(Regex("[\\s'’.-]+")).filter { it.isNotBlank() }
        val raw = if (words.size >= 2) {
            words.take(3).joinToString("") { it.first().uppercaseChar().toString() }
        } else {
            cleaned.take(1).uppercase(Locale.US)
        }
        return raw.ifBlank { "N" }
    }

    /** Brand tile colour: the source's own colour, or a stable topic colour. */
    fun colorOf(source: NewsSource): Long {
        if (source.color != 0L) return source.color
        return when (source.topic) {
            NewsTopics.TECHNOLOGY -> 0xFF00695C
            NewsTopics.GAMES -> 0xFF6A1B9A
            NewsTopics.ENTERTAINMENT -> 0xFFAD1457
            NewsTopics.NEWS -> 0xFF1565C0
            NewsTopics.SPORTS -> 0xFF2E7D32
            NewsTopics.SCIENCE -> 0xFF283593
            NewsTopics.BUSINESS -> 0xFFB26A00
            NewsTopics.HEALTH -> 0xFFC62828
            else -> 0xFF1565C0
        }
    }

    /** Black or white text for a tile colour, whichever has the higher WCAG contrast. */
    fun markTextColor(background: Long): Long {
        val r = ((background shr 16) and 0xFF) / 255.0
        val g = ((background shr 8) and 0xFF) / 255.0
        val b = (background and 0xFF) / 255.0
        fun channel(v: Double): Double = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        val luminance = 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
        val white = 1.05 / (luminance + 0.05)
        val black = (luminance + 0.05) / 0.05
        return if (white >= black) 0xFFFFFFFF else 0xFF000000
    }

    fun contrastRatio(a: Long, b: Long): Double {
        fun lum(c: Long): Double {
            val r = ((c shr 16) and 0xFF) / 255.0
            val g = ((c shr 8) and 0xFF) / 255.0
            val bl = (c and 0xFF) / 255.0
            fun ch(v: Double): Double = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(bl)
        }
        val l1 = lum(a)
        val l2 = lum(b)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}
