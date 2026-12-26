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

import android.content.Context
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Last good reader extract per saved story, on the phone only. Unsaved stories never get
 * their article text stored. "Clear saved article text" removes every stored extract.
 */
object SavedArticles {
    private const val PREFS_NAME = "slingshot_news_articles"
    private const val KEY_ARTICLES = "saved_articles"
    private const val MAX_ARTICLES = 100

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), ReaderArticle.serializer())

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun all(context: Context): Map<String, ReaderArticle> {
        val raw = prefs(context).getString(KEY_ARTICLES, null) ?: return emptyMap()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyMap())
    }

    fun get(context: Context, link: String): ReaderArticle? = all(context)[link]

    fun save(context: Context, link: String, article: ReaderArticle) {
        val current = all(context).toMutableMap()
        current.remove(link)
        current[link] = article.copy(blocks = article.blocks.take(80))
        while (current.size > MAX_ARTICLES) {
            current.remove(current.keys.first())
        }
        runCatching {
            prefs(context).edit().putString(KEY_ARTICLES, json.encodeToString(serializer, current)).apply()
        }
    }

    fun remove(context: Context, link: String) {
        val current = all(context).toMutableMap()
        if (current.remove(link) != null) {
            runCatching {
                prefs(context).edit().putString(KEY_ARTICLES, json.encodeToString(serializer, current)).apply()
            }
        }
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_ARTICLES).apply()
    }

    fun count(context: Context): Int = all(context).size
}
