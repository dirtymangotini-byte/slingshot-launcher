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
 * Pure cache helpers for the news panel: turn a saved feed into text and back, decide when it is
 * old, and name its file. The phone stores one small file per source in its own app folder.
 */
object NewsCache {

    /** Refresh choices in minutes for the news panel. */
    val REFRESH_CHOICES = listOf(5, 15, 30, 60)
    const val DEFAULT_REFRESH_MINUTES = 15

    // Own Json instance: keeps this object free of Android-dependent helpers so it runs in
    // plain JVM unit tests too.
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(feed: CachedFeed): String = json.encodeToString(feed)

    /** Returns null when the saved text is not a valid cache file. */
    fun decode(raw: String?): CachedFeed? {
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString<CachedFeed>(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun isStale(fetchedAt: Long, now: Long, intervalMinutes: Int): Boolean {
        if (fetchedAt <= 0L) return true
        if (intervalMinutes <= 0) return true
        val age = now - fetchedAt
        return age < 0 || age >= intervalMinutes * 60_000L
    }

    fun cacheKey(sourceId: String): String {
        val safe = sourceId.replace(Regex("[^A-Za-z0-9]"), "_").take(80)
        var hash = 0x811c9dc5.toInt()
        for (ch in sourceId) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return safe + "_" + Integer.toHexString(hash)
    }

    /** A fresh copy with a new refresh time; used when the fetch worked but had nothing new. */
    fun touched(feed: CachedFeed, now: Long): CachedFeed = feed.copy(fetchedAt = now)

    /** True when a fetch should run for this source: no saved copy, or the saved copy is old. */
    fun needsFetch(cached: CachedFeed?, now: Long, intervalMinutes: Int): Boolean =
        cached == null || isStale(cached.fetchedAt, now, intervalMinutes)

    /**
     * What the panel shows when a fetch fails: the saved copy as it is (so its refresh time
     * stays true), or an empty feed marked as never fetched when there is no saved copy.
     */
    fun fallbackFeed(cached: CachedFeed?, sourceId: String): CachedFeed =
        cached ?: CachedFeed(sourceId = sourceId, fetchedAt = 0L, items = emptyList())
}
