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

import java.util.Locale
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Slingshot 2.0.38: pure helpers for the news follow-ups. They stay free of Android classes so
 * the JVM unit tests cover them.
 */
object NewsFilters {

    private val nonWord = Regex("[^a-z0-9]+")

    /** Lowercase headline key used to group the same story from more than one feed. */
    fun headlineKey(title: String): String =
        title.lowercase(Locale.US).replace(nonWord, " ").trim()

    /** True when a blocked word is in the headline or summary, or the source is muted. */
    fun isBlocked(item: NewsItem, blockedWords: List<String>, blockedSources: List<String>): Boolean {
        val source = item.source.trim().lowercase(Locale.US)
        if (blockedSources.any { it.trim().lowercase(Locale.US) == source && source.isNotEmpty() }) {
            return true
        }
        val text = (item.title + " " + item.summary).lowercase(Locale.US)
        return blockedWords.any { word ->
            val clean = word.trim().lowercase(Locale.US)
            clean.isNotEmpty() && text.contains(clean)
        }
    }

    /**
     * Feed stories: one story per link, one story per headline, then drop muted sources and
     * muted words, then hide read stories when the user turned that on. All stories stay,
     * with or without an image.
     */
    fun visibleFeed(
        items: List<NewsItem>,
        readLinks: Set<String>,
        hideRead: Boolean,
        blockedWords: List<String>,
        blockedSources: List<String>,
    ): List<NewsItem> =
        uniqueStories(items)
            .distinctBy { headlineKey(it.title) }
            .filterNot { isBlocked(it, blockedWords, blockedSources) }
            .filterNot { hideRead && it.link in readLinks }

    /** Finds stories in the current feed and Saved by word in the title, summary or source. */
    fun search(items: List<NewsItem>, query: String): List<NewsItem> {
        val words = query.trim().lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return uniqueStories(items).filter { item ->
            val text = (item.title + " " + item.summary + " " + item.source).lowercase(Locale.US)
            words.all { text.contains(it) }
        }
    }
}

/** Saved story folders: a list of folder names and one folder for each saved story link. */
object SavedFolders {

    private val json = Json { ignoreUnknownKeys = true }

    fun decodeNames(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<String>>(raw).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeNames(names: List<String>): String =
        json.encodeToString(names.map { it.trim() }.filter { it.isNotEmpty() }.distinct())

    fun decodeMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            json.decodeFromString<Map<String, String>>(raw)
                .filterValues { it.isNotBlank() }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun encodeMap(map: Map<String, String>): String =
        json.encodeToString(map.filterValues { it.isNotBlank() })

    fun assign(map: Map<String, String>, link: String, folder: String?): Map<String, String> {
        val next = map.toMutableMap()
        if (folder.isNullOrBlank()) next.remove(link) else next[link] = folder.trim()
        return next
    }

    /** Removes a folder name and takes its stories out of that folder. */
    fun removeFolder(
        names: List<String>,
        map: Map<String, String>,
        folder: String,
    ): Pair<List<String>, Map<String, String>> {
        val nextNames = names.filterNot { it == folder }
        val nextMap = map.filterValues { it != folder }
        return nextNames to nextMap
    }
}
