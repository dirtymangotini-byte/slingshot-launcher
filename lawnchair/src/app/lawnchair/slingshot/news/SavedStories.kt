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

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pure helpers for saved news stories (bookmarks). Saved stories stay in the news settings file
 * on the phone, newest first, and are not removed by "Clear cache".
 */
object SavedStories {

    const val MAX_SAVED = 300

    // Own Json instance: keeps this object free of Android helpers so it runs in JVM tests.
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(items: List<NewsItem>): String = json.encodeToString(items)

    fun decode(raw: String?): List<NewsItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            uniqueStories(json.decodeFromString<List<NewsItem>>(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isSaved(items: List<NewsItem>, link: String): Boolean = items.any { it.link == link }

    /**
     * Adds the story at the top of the list, or removes it when it is already saved.
     * Returns the new list and true when the story is now saved.
     */
    fun toggle(items: List<NewsItem>, item: NewsItem): Pair<List<NewsItem>, Boolean> {
        if (isSaved(items, item.link)) {
            return items.filterNot { it.link == item.link } to false
        }
        val updated = (listOf(item) + items).distinctBy { it.link }.take(MAX_SAVED)
        return updated to true
    }
}
