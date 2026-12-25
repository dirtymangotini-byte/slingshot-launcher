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

/**
 * Feed addresses used by the news panel. Google News public RSS is the UK edition
 * (`hl=en-GB&gl=GB&ceid=GB:en`). Every address is a plain public feed: no key, no account.
 */
object NewsSources {

    const val GOOGLE_TOP = "https://news.google.com/rss?hl=en-GB&gl=GB&ceid=GB:en"
    private const val GOOGLE_RSS_BASE = "https://news.google.com/rss"
    private const val EDITION = "hl=en-GB&gl=GB&ceid=GB:en"

    private val topics = listOf(
        "WORLD" to "World",
        "NATION" to "UK",
        "BUSINESS" to "Business",
        "TECHNOLOGY" to "Technology",
        "ENTERTAINMENT" to "Entertainment",
        "SPORTS" to "Sport",
        "SCIENCE" to "Science",
        "HEALTH" to "Health",
    )

    /** Google News top stories. */
    val topStories = NewsSource(id = "google:top", name = "Top stories", url = GOOGLE_TOP, builtIn = true)

    /** Google News topic pages, UK edition. */
    val topicSources: List<NewsSource> = topics.map { (topic, name) ->
        NewsSource(
            id = "google:topic:${topic.lowercase(Locale.US)}",
            name = name,
            url = topicUrl(topic),
            builtIn = true,
        )
    }

    /** Short built-in list of public feeds from news sites. */
    val siteSources: List<NewsSource> = listOf(
        NewsSource(id = "site:bbc", name = "BBC News", url = "https://feeds.bbci.co.uk/news/rss.xml", builtIn = true),
        NewsSource(id = "site:guardian", name = "The Guardian", url = "https://www.theguardian.com/uk/rss", builtIn = true),
        NewsSource(id = "site:sky", name = "Sky News", url = "https://feeds.skynews.com/feeds/rss/uk.xml", builtIn = true),
        NewsSource(
            id = "site:reuters",
            name = "Reuters (via Google News)",
            url = googleNewsSearchUrl("when:1d allinurl:reuters.com"),
            builtIn = true,
        ),
    )

    val builtInSources: List<NewsSource> = listOf(topStories) + topicSources + siteSources

    fun topicUrl(topic: String): String =
        "$GOOGLE_RSS_BASE/headlines/section/topic/${topic.uppercase(Locale.US)}?$EDITION"

    /** Google News keyword search, UK edition. */
    fun googleNewsSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return "$GOOGLE_RSS_BASE/search?q=$encoded&$EDITION"
    }

    fun searchSource(query: String): NewsSource {
        val clean = query.trim()
        return NewsSource(
            id = "google:search:${clean.lowercase(Locale.US)}",
            name = "Search: $clean",
            url = googleNewsSearchUrl(clean),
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
}
