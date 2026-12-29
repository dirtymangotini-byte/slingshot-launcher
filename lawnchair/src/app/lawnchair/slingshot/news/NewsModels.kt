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

import kotlinx.serialization.Serializable

/** One headline from an RSS or Atom feed. All fields stay on the phone. */
@Serializable
data class NewsItem(
    val title: String,
    val link: String,
    val source: String = "",
    val publishedAt: Long = 0L,
    val imageUrl: String? = null,
    val summary: String = "",
    /**
     * Full story content from the feed when the feed provides it (2.0.16). Empty when the feed
     * has only a short summary. Older cache files and backups without this field load with "".
     */
    val contentHtml: String = "",
)

/** A saved copy of one feed, kept in the app's files folder. */
@Serializable
data class CachedFeed(
    val sourceId: String,
    val fetchedAt: Long,
    val items: List<NewsItem> = emptyList(),
    /**
     * True after a fetch tried to fill missing story images from the article pages. Old cache
     * files do not have this field and load as false, so the next open refreshes their images.
     */
    val imagesChecked: Boolean = false,
    /**
     * Version of the story image resolver that filled the images. 2.0.29 bumps this to 2 so
     * feeds cached by older builds are checked again for missing images. Older cache files
     * without this field load as 0.
     */
    val imagesVersion: Int = 0,
)

/**
 * A feed the news panel can show: a Google News page, a built-in news site or a user URL.
 * [topic] groups the source in Add news source (see [NewsTopics]). [mark] and [color] make the
 * offline source tile. All new fields have defaults, so older cache and backup data still loads.
 */
@Serializable
data class NewsSource(
    val id: String,
    val name: String,
    val url: String,
    val builtIn: Boolean = false,
    val userAdded: Boolean = false,
    val topic: String = NewsTopics.NEWS,
    val mark: String = "",
    val color: Long = 0L,
)

/**
 * One story per link, in the same order. The news list uses the link as its item key, so the same
 * story must never appear twice.
 */
fun uniqueStories(items: List<NewsItem>): List<NewsItem> = items.distinctBy { it.link }

/**
 * Slingshot 2.0.38: stories shown in the news feeds. All stories stay, with or without an
 * image. The same headline from more than one feed is grouped so it shows once.
 */
fun feedStories(items: List<NewsItem>): List<NewsItem> =
    uniqueStories(items).distinctBy { NewsFilters.headlineKey(it.title) }

/** Why a feed fetch failed. The panel shows a plain reason and the saved headlines. */
enum class FeedError {
    NO_NETWORK,
    SLOW,
    BROKEN_FEED,
    UNKNOWN,
}
