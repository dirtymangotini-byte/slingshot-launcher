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
import android.content.SharedPreferences
import android.util.Log
import com.android.launcher3.BuildConfig
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.io.ByteArrayInputStream
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Settings and cache for the news panel. Everything stays on the phone:
 * settings in one SharedPreferences file, one small cache file per source in filesDir.
 * Slingshot 2.0.30: feeds are also loaded and refreshed in the background (JobScheduler) and
 * saved here, so the panel shows the cached stories at once and updates when the fetch ends.
 */
object NewsStore {

    const val PREFS_NAME = "slingshot_news"
    const val KEY_ENABLED = "news_enabled"
    const val KEY_REFRESH_MINUTES = "news_refresh_minutes"
    const val KEY_DISABLED_SOURCES = "news_disabled_sources"
    const val KEY_ADDED_SOURCES = "news_added_sources"
    const val KEY_SOURCE_PICKER_SEEN = "news_source_picker_seen"
    const val KEY_LANGUAGE = "news_language"
    const val KEY_USER_SOURCES = "news_user_sources"
    const val KEY_LAST_HEADLINE = "news_last_headline"
    const val KEY_LAST_HEADLINE_SOURCE = "news_last_headline_source"
    const val KEY_SAVED = "news_saved_stories"
    const val KEY_OPEN_STORIES_IN_SLINGSHOT = "news_open_stories_in_slingshot"
    const val KEY_READER_FONT_SIZE = "news_reader_font_size"
    const val KEY_OPEN_GESTURE = "news_open_gesture"
    const val KEY_SOURCE_ORDER = "news_source_order"
    const val KEY_READ_LINKS = "news_read_links"
    const val KEY_HIDE_READ = "news_hide_read"
    const val KEY_BLOCKED_WORDS = "news_blocked_words"
    const val KEY_BLOCKED_SOURCES = "news_blocked_sources"
    const val KEY_FEED_ERRORS = "news_feed_errors"
    const val KEY_SAVED_FOLDERS = "news_saved_folders"
    const val KEY_SAVED_FOLDER_MAP = "news_saved_folder_map"

    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 9_000
    private const val USER_AGENT = "Slingshot/2.0.12 (Android; news panel)"
    // Article pages use a normal phone browser identity. Some sites (BBC News, The Guardian)
    // send a script-only or blocked page to an unknown app user agent.
    internal const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 17; SM-S918B) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    internal const val PAGE_ACCEPT =
        "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
    internal const val FEED_ACCEPT =
        "application/rss+xml, application/atom+xml, application/xml, text/xml, */*"
    internal const val TAG = "SlingshotNews"
    /**
     * Version of the story image resolver. Bump when image coverage improves so old caches refetch.
     * 2.0.31 bumps this to 3: the Google consent cookie fix and the image lookup changes below
     * make 2.0.30 caches without images fetch again.
     */
    internal const val IMAGE_RESOLVER_VERSION = 3
    private const val MAX_REDIRECTS = 4
    /** Story image lookups per feed fetch. Google News links cost a page fetch each. */
    internal const val DEFAULT_IMAGE_LOOKUPS = 8
    /** Image lookups run in parallel for a real feed, so ten stories do not wait in a row. */
    private const val IMAGE_LOOKUP_WORKERS = 3
    private val fetchLock = Mutex()

    data class NewsFetch(
        val feed: CachedFeed,
        val error: FeedError?,
        val fromCache: Boolean,
        val items: List<NewsItem> = feed.items,
        /** Plain detail for the error text and logcat, for example "HTTP 403" or "HTTP 503". */
        val errorDetail: String? = null,
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, "news_cache").apply { mkdirs() }

    /** Saved stories (bookmarks), newest first. Kept when the cache is cleared. */
    fun savedStories(context: Context): List<NewsItem> =
        SavedStories.decode(prefs(context).getString(KEY_SAVED, "") ?: "")

    /** Saves or unsaves one story and returns the new saved list. */
    fun toggleSaved(context: Context, item: NewsItem): List<NewsItem> {
        val (updated, saved) = SavedStories.toggle(savedStories(context), item)
        prefs(context).edit().putString(KEY_SAVED, SavedStories.encode(updated)).apply()
        if (!saved) {
            SavedArticles.remove(context, item.link)
            clearSavedFolder(context, item.link)
        }
        return updated
    }

    /** Slingshot 2.0.38: read story links, saved as a string set on the phone. */
    fun readLinks(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_READ_LINKS, emptySet())?.toSet() ?: emptySet()

    fun markRead(context: Context, link: String): Set<String> {
        val current = readLinks(context).toMutableSet()
        if (current.add(link)) {
            prefs(context).edit().putStringSet(KEY_READ_LINKS, current).apply()
        }
        return current
    }

    fun markAllRead(context: Context, links: Collection<String>): Set<String> {
        val current = readLinks(context).toMutableSet()
        current.addAll(links)
        prefs(context).edit().putStringSet(KEY_READ_LINKS, current).apply()
        return current
    }

    fun hideRead(context: Context): Boolean = prefs(context).getBoolean(KEY_HIDE_READ, false)

    fun setHideRead(context: Context, hide: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_READ, hide).apply()
    }

    /** Slingshot 2.0.38: muted words (one per line) and muted source names. */
    fun blockedWords(context: Context): List<String> =
        splitLines(prefs(context).getString(KEY_BLOCKED_WORDS, "") ?: "")

    fun setBlockedWords(context: Context, words: List<String>) {
        prefs(context).edit().putString(KEY_BLOCKED_WORDS, splitLines(words.joinToString("\n")).joinToString("\n")).apply()
    }

    fun blockedSources(context: Context): List<String> =
        splitLines(prefs(context).getString(KEY_BLOCKED_SOURCES, "") ?: "")

    fun addBlockedSource(context: Context, sourceName: String) {
        val name = sourceName.trim()
        if (name.isEmpty()) return
        val next = (blockedSources(context) + name).distinctBy { it.lowercase(Locale.US) }
        prefs(context).edit().putString(KEY_BLOCKED_SOURCES, next.joinToString("\n")).apply()
    }

    fun clearBlockedSources(context: Context) {
        prefs(context).edit().remove(KEY_BLOCKED_SOURCES).apply()
    }

    fun clearBlockedWords(context: Context) {
        prefs(context).edit().remove(KEY_BLOCKED_WORDS).apply()
    }

    private fun splitLines(raw: String): List<String> =
        raw.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }

    /** Slingshot 2.0.38: saved story folders. */
    fun savedFolderNames(context: Context): List<String> =
        SavedFolders.decodeNames(prefs(context).getString(KEY_SAVED_FOLDERS, "") ?: "")

    fun savedFolderMap(context: Context): Map<String, String> =
        SavedFolders.decodeMap(prefs(context).getString(KEY_SAVED_FOLDER_MAP, "") ?: "")

    fun addSavedFolder(context: Context, name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val names = (savedFolderNames(context) + clean).distinctBy { it.lowercase(Locale.US) }
        prefs(context).edit().putString(KEY_SAVED_FOLDERS, SavedFolders.encodeNames(names)).apply()
        return clean
    }

    fun moveSavedToFolder(context: Context, link: String, folder: String?) {
        val map = SavedFolders.assign(savedFolderMap(context), link, folder)
        prefs(context).edit().putString(KEY_SAVED_FOLDER_MAP, SavedFolders.encodeMap(map)).apply()
    }

    fun clearSavedFolder(context: Context, link: String) {
        moveSavedToFolder(context, link, null)
    }

    /** Slingshot 2.0.38: last error for each feed, for the Feed status page. */
    fun feedErrors(context: Context): Map<String, Pair<FeedError, String?>> =
        decodeFeedErrors(prefs(context).getString(KEY_FEED_ERRORS, "") ?: "")

    internal fun decodeFeedErrors(raw: String): Map<String, Pair<FeedError, String?>> {
        val out = LinkedHashMap<String, Pair<FeedError, String?>>()
        raw.split('\n').forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split('\t')
            if (parts.size < 2) return@forEach
            val id = parts[0].trim()
            if (id.isEmpty()) return@forEach
            val error = runCatching { FeedError.valueOf(parts[1].trim()) }.getOrNull() ?: return@forEach
            out[id] = error to parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
        }
        return out
    }

    fun recordFeedResult(context: Context, sourceId: String, error: FeedError?, detail: String?) {
        val current = feedErrors(context).toMutableMap()
        if (error == null) {
            current.remove(sourceId)
        } else {
            val cleanDetail = detail.orEmpty().replace('\t', ' ').replace('\n', ' ').trim()
            current[sourceId] = error to cleanDetail.takeIf { it.isNotEmpty() }
        }
        val encoded = current.entries.joinToString("\n") { (id, value) ->
            "$id\t${value.first.name}\t${value.second.orEmpty()}"
        }
        prefs(context).edit().putString(KEY_FEED_ERRORS, encoded).apply()
    }

    /** Open stories inside the Slingshot news panel. On by default. */
    fun openStoriesInSlingshot(context: Context): Boolean =
        NewsReading.openInSlingshot(prefs(context).getBoolean(KEY_OPEN_STORIES_IN_SLINGSHOT, NewsReading.DEFAULT_OPEN_IN_SLINGSHOT))

    fun setOpenStoriesInSlingshot(context: Context, open: Boolean) {
        prefs(context).edit().putBoolean(KEY_OPEN_STORIES_IN_SLINGSHOT, open).apply()
    }

    fun storyOpenTarget(context: Context): StoryOpenTarget = NewsReading.target(openStoriesInSlingshot(context))

    fun readerFontSize(context: Context): ReaderFontSize =
        ReaderFontSize.fromKey(prefs(context).getString(KEY_READER_FONT_SIZE, ReaderFontSize.NORMAL.key))

    fun setReaderFontSize(context: Context, size: ReaderFontSize) {
        prefs(context).edit().putString(KEY_READER_FONT_SIZE, size.key).apply()
    }

    /** How the news panel opens. Older settings files without the key use the default. */
    fun openGesture(context: Context): NewsOpenGesture =
        NewsOpenGesture.fromKey(prefs(context).getString(KEY_OPEN_GESTURE, NewsOpenGesture.DEFAULT.key))

    fun setOpenGesture(context: Context, gesture: NewsOpenGesture) {
        prefs(context).edit().putString(KEY_OPEN_GESTURE, gesture.key).apply()
    }

    /** Saves the reader extract only when the story is in the saved list. */
    fun saveArticleText(context: Context, link: String, article: ReaderArticle) {
        if (SavedStories.isSaved(savedStories(context), link)) {
            SavedArticles.save(context, link, article)
        }
    }

    fun savedArticleText(context: Context, link: String): ReaderArticle? = SavedArticles.get(context, link)

    fun savedArticleCount(context: Context): Int = SavedArticles.count(context)

    fun clearSavedArticleText(context: Context) {
        SavedArticles.clear(context)
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean(KEY_ENABLED, enabled).apply()
        // 2.0.30: keep the background cache fresh while News is on; stop it when off.
        NewsBackgroundRefresh.schedule(app)
        if (enabled) NewsBackgroundRefresh.refreshNow(app)
    }

    fun refreshMinutes(context: Context): Int {
        val value = prefs(context).getInt(KEY_REFRESH_MINUTES, NewsCache.DEFAULT_REFRESH_MINUTES)
        return if (value in NewsCache.REFRESH_CHOICES) value else NewsCache.DEFAULT_REFRESH_MINUTES
    }

    fun setRefreshMinutes(context: Context, minutes: Int) {
        if (minutes !in NewsCache.REFRESH_CHOICES) return
        val app = context.applicationContext
        prefs(app).edit().putInt(KEY_REFRESH_MINUTES, minutes).apply()
        NewsBackgroundRefresh.schedule(app)
    }

    fun allSources(context: Context): List<NewsSource> =
        NewsSources.allSources(NewsSources.parseUserSources(prefs(context).getString(KEY_USER_SOURCES, "") ?: ""))

    fun userSources(context: Context): List<NewsSource> =
        NewsSources.parseUserSources(prefs(context).getString(KEY_USER_SOURCES, "") ?: "")

    /**
     * True when a source shows in the panel. Starter sources (Google News and the older four
     * sites) and user sources are on unless switched off; other built-in sources are off until
     * added in Add news source. Older settings files without the added set keep the old
     * starter behaviour, so they upgrade cleanly and older builds ignore the new key.
     */
    fun isSourceEnabled(context: Context, id: String): Boolean {
        val p = prefs(context)
        val disabled = p.getStringSet(KEY_DISABLED_SOURCES, emptySet()) ?: emptySet()
        if (id in disabled) return false
        if (NewsSources.isStarter(id) || id.startsWith("user:")) return true
        val added = p.getStringSet(KEY_ADDED_SOURCES, emptySet()) ?: emptySet()
        return id in added
    }

    fun setSourceEnabled(context: Context, id: String, enabled: Boolean) {
        val p = prefs(context)
        val editor = p.edit()
        if (NewsSources.isStarter(id) || id.startsWith("user:")) {
            val disabled = (p.getStringSet(KEY_DISABLED_SOURCES, emptySet()) ?: emptySet()).toMutableSet()
            if (enabled) disabled.remove(id) else disabled.add(id)
            editor.putStringSet(KEY_DISABLED_SOURCES, disabled)
        } else {
            val added = (p.getStringSet(KEY_ADDED_SOURCES, emptySet()) ?: emptySet()).toMutableSet()
            if (enabled) added.add(id) else added.remove(id)
            editor.putStringSet(KEY_ADDED_SOURCES, added)
        }
        editor.apply()
    }

    /** Adds a built-in source if it is off, or removes it if it is on. User URLs are removed. */
    fun toggleSourceInPicker(context: Context, source: NewsSource) {
        if (source.userAdded) {
            if (isSourceEnabled(context, source.id)) {
                removeUserSource(context, source.id)
            } else {
                setSourceEnabled(context, source.id, true)
            }
        } else {
            setSourceEnabled(context, source.id, !isSourceEnabled(context, source.id))
        }
    }

    /** True after the first Add news source page is finished or closed. */
    fun hasSeenSourcePicker(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SOURCE_PICKER_SEEN, false)

    fun setSourcePickerSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_SOURCE_PICKER_SEEN, true).apply()
    }

    fun language(context: Context): NewsLanguage =
        NewsLanguage.fromKey(prefs(context).getString(KEY_LANGUAGE, NewsLanguage.DEFAULT.key))

    fun setLanguage(context: Context, language: NewsLanguage) {
        prefs(context).edit().putString(KEY_LANGUAGE, language.key).apply()
    }

    /**
     * Adds a user source. Returns the new source, or null when the URL is not http/https or is
     * already in the list (built-in or user).
     */
    fun addUserSource(context: Context, name: String, rawUrl: String): NewsSource? {
        val url = NewsSources.validateUrl(rawUrl) ?: return null
        val existingUrls = allSources(context).map { it.url.trim().lowercase() }.toSet()
        if (url.lowercase() in existingUrls) return null
        val source = NewsSource(
            id = NewsSources.userSourceId(url),
            name = name.trim().ifBlank { NewsSources.nameForUrl(url) },
            url = url,
            userAdded = true,
        )
        val current = userSources(context) + source
        prefs(context).edit().putString(KEY_USER_SOURCES, NewsSources.encodeUserSources(current)).apply()
        return source
    }

    fun removeUserSource(context: Context, id: String) {
        val remaining = userSources(context).filterNot { it.id == id }
        prefs(context).edit()
            .putString(KEY_USER_SOURCES, NewsSources.encodeUserSources(remaining))
            .apply()
        setSourceEnabled(context, id, true)
        deleteCache(context, id)
    }

    /** Slingshot 2.0.38: renames one custom feed. Returns false when the name is empty. */
    fun renameUserSource(context: Context, id: String, newName: String): Boolean {
        val name = newName.trim()
        if (name.isEmpty()) return false
        val current = userSources(context)
        if (current.none { it.id == id }) return false
        val updated = current.map { if (it.id == id) it.copy(name = name) else it }
        prefs(context).edit().putString(KEY_USER_SOURCES, NewsSources.encodeUserSources(updated)).apply()
        return true
    }

    /** Source shown when the panel opens: top stories, or the first source that is on. */
    fun defaultSource(context: Context): NewsSource {
        val sources = enabledSources(context)
        return sources.firstOrNull { it.id == NewsSources.topStories.id }
            ?: sources.firstOrNull()
            ?: NewsSources.topStories
    }

    /** Slingshot 2.0.37: feed ids in the user's own chip order. Empty means the default order. */
    fun sourceOrder(context: Context): List<String> =
        prefs(context).getString(KEY_SOURCE_ORDER, "").orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun setSourceOrder(context: Context, ids: List<String>) {
        prefs(context).edit()
            .putString(KEY_SOURCE_ORDER, ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(","))
            .apply()
    }

    fun resetSourceOrder(context: Context) {
        prefs(context).edit().remove(KEY_SOURCE_ORDER).apply()
    }

    /**
     * Applies the saved feed order. Feeds in the saved order come first; a new feed that is
     * not in the saved order yet stays at the end in the default order.
     */
    internal fun orderSources(sources: List<NewsSource>, order: List<String>): List<NewsSource> {
        val byId = sources.associateBy { it.id }
        val ordered = order.mapNotNull { byId[it] }.distinctBy { it.id }
        val seen = ordered.map { it.id }.toSet()
        return ordered + sources.filterNot { it.id in seen }
    }

    fun enabledSources(context: Context): List<NewsSource> =
        orderSources(
            allSources(context).filter { isSourceEnabled(context, it.id) },
            sourceOrder(context),
        )

    /** Slingshot 2.0.38: every feed, on or off, in the saved Sort feeds order. */
    fun allSourcesOrdered(context: Context): List<NewsSource> =
        orderSources(allSources(context), sourceOrder(context))

    /** First headlines from one feed's cache, for the home screen widget. */
    fun headlinesFor(context: Context, sourceId: String, limit: Int = 2): List<NewsItem> {
        val id = sourceId.ifBlank { NewsSources.topStories.id }
        val feed = cached(context, id) ?: cached(context, NewsSources.topStories.id)
        return feedStories(feed?.items.orEmpty()).take(limit)
    }

    fun lastHeadline(context: Context): Pair<String, String>? {
        val p = prefs(context)
        val title = p.getString(KEY_LAST_HEADLINE, null) ?: return null
        if (title.isBlank()) return null
        return title to (p.getString(KEY_LAST_HEADLINE_SOURCE, "") ?: "")
    }

    private fun cacheFile(context: Context, sourceId: String): File =
        File(cacheDir(context), NewsCache.cacheKey(sourceId) + ".json")

    fun cached(context: Context, sourceId: String): CachedFeed? {
        val file = cacheFile(context, sourceId)
        if (!file.exists()) return null
        return try {
            NewsCache.decode(file.readText())
        } catch (_: Exception) {
            null
        }
    }

    fun save(context: Context, feed: CachedFeed) {
        try {
            cacheFile(context, feed.sourceId).writeText(NewsCache.encode(feed))
        } catch (_: Exception) {
        }
        if (feed.sourceId == NewsSources.topStories.id) {
            val first = feed.items.firstOrNull()
            if (first != null) {
                prefs(context).edit()
                    .putString(KEY_LAST_HEADLINE, first.title)
                    .putString(KEY_LAST_HEADLINE_SOURCE, first.source)
                    .apply()
                app.lawnchair.slingshot.combo.SlingshotComboWidgetProvider.notifyWidgets(context)
            }
        }
    }

    /** Number of sources that have a saved copy, and the total cache size in bytes. */
    fun cacheSummary(context: Context): Pair<Int, Long> {
        val files = cacheDir(context).listFiles() ?: return 0 to 0L
        val data = files.filter { it.isFile && it.name.endsWith(".json") }
        return data.size to data.sumOf { it.length() }
    }

    fun clearCache(context: Context) {
        val dir = cacheDir(context)
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        NewsImageStore.clear(context)
        prefs(context).edit().remove(KEY_LAST_HEADLINE).remove(KEY_LAST_HEADLINE_SOURCE).apply()
        app.lawnchair.slingshot.combo.SlingshotComboWidgetProvider.notifyWidgets(context)
    }

    private fun deleteCache(context: Context, sourceId: String) {
        runCatching { cacheFile(context, sourceId).delete() }
    }

    /**
     * Gets a feed for the panel. Returns the saved copy when it is still fresh or when the
     * fetch fails (with a plain reason in [NewsFetch.error]). Never throws.
     *
     * 2.0.31: [enrichImages] is false for the background refresh. The background only keeps the
     * feeds fresh (small files). Story page lookups for missing images run when the panel shows
     * the source, so Google News pages are not fetched for every source in the background.
     * One fetch per call runs at a time, so the panel and the background job never race on a cache.
     */
    suspend fun fetch(
        context: Context,
        source: NewsSource,
        force: Boolean = false,
        enrichImages: Boolean = true,
    ): NewsFetch = withContext(Dispatchers.IO) {
        fetchLock.withLock {
            val now = System.currentTimeMillis()
            val cached = cached(context, source.id)
            val result = fetchOutcome(
                source = source,
                cached = cached,
                force = force,
                now = now,
                intervalMinutes = refreshMinutes(context),
                checkImages = enrichImages,
                resolveLink = if (enrichImages) {
                    { link -> resolveArticleLink(link) }
                } else {
                    null
                },
                loadPage = if (enrichImages) {
                    { link -> downloadArticlePageForImage(link) }
                } else {
                    null
                },
            ) { httpGet(source.url) }
            if (result.error == null && !result.fromCache) save(context, result.feed)
            recordFeedResult(context, source.id, result.error, result.errorDetail)
            if (result.error != null) {
                Log.w(
                    TAG,
                    "Feed ${source.id} failed: ${result.error} ${result.errorDetail ?: ""} (${source.url})",
                )
            } else {
                Log.i(
                    TAG,
                    "Feed ${source.id} loaded: ${result.items.size} items, fromCache=${result.fromCache}",
                )
            }
            result
        }
    }

    /**
     * Slingshot 2.0.30: loads every enabled source in the background. Fresh cache is kept; a
     * source older than the chosen refresh interval is fetched again and saved. Never throws.
     * Returns how many sources were fetched again.
     */
    suspend fun refreshAll(context: Context, force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        var fetched = 0
        for (source in enabledSources(app)) {
            // Background refresh keeps feeds fresh only. The panel fills missing story images
            // for the source it shows, so the heavy article page fetches stay out of the job.
            val result = runCatching { fetch(app, source, force = force, enrichImages = false) }.getOrNull()
                ?: continue
            if (result.error == null && !result.fromCache) fetched++
        }
        Log.i(TAG, "Background refresh done: $fetched source(s) updated")
        fetched
    }

    /**
     * Works out what the panel shows for one source without touching Android storage or the
     * network. [load] returns the raw feed body. A fresh cache is used as is; a failed load
     * returns the saved copy (or an empty feed) with the reason, and never throws.
     */
    internal fun fetchOutcome(
        source: NewsSource,
        cached: CachedFeed?,
        force: Boolean,
        now: Long,
        intervalMinutes: Int,
        resolveLink: ((String) -> String?)? = null,
        loadPage: ((String) -> String?)? = null,
        checkImages: Boolean = true,
        load: () -> String,
    ): NewsFetch {
        if (!force && cached != null && cached.imagesChecked &&
            cached.imagesVersion >= IMAGE_RESOLVER_VERSION &&
            !NewsCache.isStale(cached.fetchedAt, now, intervalMinutes)
        ) {
            return NewsFetch(feed = cached, error = null, fromCache = true)
        }
        return try {
            val parsed = FeedParser.parse(load(), fallbackSource = source.name)
            val items = if (!checkImages || loadPage == null) parsed else enrichImages(
                items = parsed,
                resolveLink = { link -> if (resolveLink == null) link else resolveLink(link) },
                loadPage = loadPage,
            )
            // A feed-only save keeps imagesChecked false when stories still lack an image, so
            // the panel fetches the story pages as soon as the user opens that source.
            val missingImages = items.any { it.imageUrl.isNullOrBlank() }
            val imagesDone = checkImages || !missingImages
            NewsFetch(
                feed = CachedFeed(
                    sourceId = source.id,
                    fetchedAt = now,
                    items = items,
                    imagesChecked = imagesDone,
                    imagesVersion = if (imagesDone) IMAGE_RESOLVER_VERSION else 0,
                ),
                error = null,
                fromCache = false,
            )
        } catch (e: Exception) {
            val reason = when (e) {
                is SocketTimeoutException -> FeedError.SLOW
                is BrokenFeedException -> FeedError.BROKEN_FEED
                is UnknownHostException, is ConnectException, is NoRouteToHostException -> FeedError.NO_NETWORK
                is IOException -> FeedError.NO_NETWORK
                else -> FeedError.UNKNOWN
            }
            val detail = (e.message ?: e.javaClass.simpleName).trim().takeIf { it.isNotBlank() }
            fallback(cached, reason, detail, source)
        }
    }

    /**
     * Fills a missing story image from the story page: og:image, twitter:image, then JSON-LD.
     * A failed page fetch or a page without an image leaves the item cleanly without one.
     * [resolveLink] turns a Google News article link into the publisher article URL first; a
     * null result from it skips that story instead of using the Google News page image.
     * 2.0.31: real feeds run the lookups on a few worker threads, keep story order, and log a
     * short failure reason in debug builds (consent wall, blocked HTTP 403, timeout, no tag).
     */
    internal fun enrichImages(
        items: List<NewsItem>,
        maxFetches: Int = DEFAULT_IMAGE_LOOKUPS,
        resolveLink: (String) -> String? = { it },
        loadPage: (String) -> String?,
    ): List<NewsItem> {
        val targets = items.withIndex()
            .filter { it.value.imageUrl.isNullOrBlank() }
            .take(maxFetches)
        if (targets.isEmpty()) return items
        val out = items.toMutableList()
        val lookup: (Int, NewsItem) -> Unit = { slot, item ->
            val image = runCatching { lookupStoryImage(item, resolveLink, loadPage) }.getOrNull()
            if (!image.isNullOrBlank()) out[slot] = item.copy(imageUrl = image)
        }
        if (targets.size < 6) {
            // Small lists stay sequential so the unit tests and lookup order stay simple.
            targets.forEach { (slot, item) -> lookup(slot, item) }
        } else {
            val pool = Executors.newFixedThreadPool(IMAGE_LOOKUP_WORKERS)
            try {
                val jobs = targets.map { (slot, item) -> pool.submit { lookup(slot, item) } }
                jobs.forEach { runCatching { it.get() } }
            } finally {
                pool.shutdownNow()
            }
        }
        return out
    }

    /** One story image lookup. Returns null with a debug reason when no image is found. */
    private fun lookupStoryImage(
        item: NewsItem,
        resolveLink: (String) -> String?,
        loadPage: (String) -> String?,
    ): String? {
        val target = try {
            resolveLink(item.link)
        } catch (e: Exception) {
            debugImageLog("reason=unresolved (${imageFailureReason(e)}) link=${item.link}")
            return null
        }
        if (target.isNullOrBlank()) {
            val reason = if (GoogleNews.isArticleLink(item.link)) "google-news-unresolved" else "no-link"
            debugImageLog("reason=$reason link=${item.link}")
            return null
        }
        val html = try {
            loadPage(target)
        } catch (e: Exception) {
            debugImageLog("reason=${imageFailureReason(e)} page=$target")
            Log.w(TAG, "Page fetch failed for $target: ${e.javaClass.simpleName} ${e.message ?: ""}")
            return null
        }
        if (html.isNullOrBlank()) {
            debugImageLog("reason=empty-page page=$target")
            return null
        }
        val image = PageImageParser.extract(html, target)
        if (image.isNullOrBlank()) {
            debugImageLog("reason=no-image-tag page=$target")
            return null
        }
        return image
    }

    /** Short plain reason for a failed image lookup. Debug builds log it under SlingshotNews. */
    internal fun imageFailureReason(error: Throwable?): String {
        val message = error?.message.orEmpty()
        return when {
            error == null -> "unknown"
            error is SocketTimeoutException -> "timeout"
            error is UnknownHostException || error is ConnectException || error is NoRouteToHostException -> "offline"
            message.contains("HTTP 401") || message.contains("HTTP 403") ||
                message.contains("HTTP 406") || message.contains("HTTP 451") ->
                "blocked (${message.trim()})"
            message.contains("HTTP 429") -> "rate-limited (HTTP 429)"
            message.startsWith("HTTP ") -> "http-error (${message.trim()})"
            else -> "error (${error.javaClass.simpleName})"
        }
    }

    /** True when a blocked article page may answer a second try with the app user agent. */
    internal fun shouldRetryPageWithAppAgent(error: Throwable?): Boolean {
        val message = error?.message.orEmpty()
        return message.contains("HTTP 403") || message.contains("HTTP 406") ||
            message.contains("HTTP 429")
    }

    private fun debugImageLog(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "Image missing: $message")
    }

    /**
     * Returns the publisher article URL for a Google News RSS link, or the same URL for any
     * other link. Google News links point at a Google News page; that page carries the article
     * parameters and the batchexecute endpoint returns the real publisher URL.
     */
    internal fun resolveArticleLink(link: String): String? {
        if (!GoogleNews.isArticleLink(link)) return link
        val html = downloadPage(link)
        if (GoogleNews.isConsentPage(html)) {
            // 2.0.31: the Google consent wall is not the article page. It has no article
            // parameters, so this story cannot resolve to a publisher link on this try.
            debugImageLog("reason=google-consent-wall link=$link")
            Log.w(TAG, "Google News consent wall instead of article page: $link")
            return null
        }
        val params = GoogleNews.parseParams(html)
        if (params == null) {
            debugImageLog("reason=google-no-article-params link=$link")
            Log.w(TAG, "Google News page has no article parameters: $link")
            return null
        }
        val body = httpPostForm(GoogleNews.BATCHEXECUTE_URL, GoogleNews.batchRequestBody(params))
        val resolved = GoogleNews.parseBatchResponse(body)
        if (resolved.isNullOrBlank()) {
            debugImageLog("reason=google-batch-empty link=$link")
            Log.w(TAG, "Google News batchexecute gave no publisher link for: $link")
            return null
        }
        return resolved
    }

    private fun fallback(
        cached: CachedFeed?,
        error: FeedError,
        detail: String?,
        source: NewsSource,
    ): NewsFetch {
        val feed = NewsCache.fallbackFeed(cached, source.id)
        return NewsFetch(
            feed = feed,
            error = error,
            fromCache = cached != null,
            errorDetail = detail,
        )
    }

    /**
     * Opens the URL with a Slingshot user agent and follows redirects by hand up to
     * [MAX_REDIRECTS]. Manual redirects also work for 307/308 and cross-scheme redirects, which
     * HttpURLConnection does not always follow on Android.
     */
    /**
     * Headers for an article page. This is a normal browser request: browser user agent,
     * HTML accept list, language and fetch hints, plus a simple consent cookie for sites whose
     * cookie wall only needs a header. Redirect cookies are added by [httpGet] as well.
     * 2.0.31: [httpGet] does not send the simple consent cookie to Google hosts. The Google
     * consent page answers 200 and hides the article parameters, so Google News links could
     * not resolve to the publisher while that cookie was sent.
     */
    internal fun pageRequestHeaders(userAgent: String = BROWSER_USER_AGENT): Map<String, String> = linkedMapOf(
        "User-Agent" to userAgent,
        "Accept" to PAGE_ACCEPT,
        "Accept-Language" to "en-GB,en;q=0.9",
        "Accept-Encoding" to "gzip, deflate",
        "Cache-Control" to "no-cache",
        "Upgrade-Insecure-Requests" to "1",
        "Sec-Fetch-Dest" to "document",
        "Sec-Fetch-Mode" to "navigate",
        "Sec-Fetch-Site" to "none",
        "Cookie" to "cookieconsent=accepted; consent=accepted",
    )

    /** Downloads one page (for the in-panel article view and reader mode). Throws on failure. */
    fun downloadPage(url: String): String {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            throw BrokenFeedException("Not an http or https address")
        }
        return httpGet(url, headers = pageRequestHeaders(), collectCookies = true)
    }

    /**
     * 2.0.31: downloads a story page for an image lookup. Some sites (Sky News) block the
     * browser user agent with HTTP 403 but answer the app user agent, so a blocked page is
     * tried once more with the app user agent.
     */
    internal fun downloadArticlePageForImage(url: String): String {
        return try {
            httpGet(url, headers = pageRequestHeaders(), collectCookies = true)
        } catch (e: Exception) {
            if (!shouldRetryPageWithAppAgent(e)) throw e
            Log.w(TAG, "Image page blocked (${e.message}); retrying with app user agent: $url")
            httpGet(url, headers = pageRequestHeaders(userAgent = USER_AGENT), collectCookies = true)
        }
    }

    /** True for google.com and its subdomains (news.google.com, consent.google.com, ...). */
    internal fun isGoogleHost(url: String): Boolean {
        val host = try {
            URL(url).host?.lowercase(Locale.US)
        } catch (_: Exception) {
            null
        } ?: return false
        return host == "google.com" || host.endsWith(".google.com")
    }

    /** Decompresses a gzip or deflate feed body. Some sites (for example The Independent) always send gzip. */
    internal fun decodeBody(body: ByteArray, contentEncoding: String?): String {
        val encoding = contentEncoding.orEmpty().lowercase()
        val bytes = when {
            body.size >= 2 && body[0] == 0x1f.toByte() && body[1] == 0x8b.toByte() ->
                GZIPInputStream(ByteArrayInputStream(body)).use { it.readBytes() }
            encoding.contains("gzip") ->
                GZIPInputStream(ByteArrayInputStream(body)).use { it.readBytes() }
            encoding.contains("deflate") -> {
                val inflater = java.util.zip.InflaterInputStream(ByteArrayInputStream(body))
                inflater.use { it.readBytes() }
            }
            else -> body
        }
        return bytes.toString(Charsets.UTF_8)
    }

    private fun httpPostForm(url: String, formBody: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", BROWSER_USER_AGENT)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Language", "en-GB,en;q=0.9")
        }
        try {
            conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw BrokenFeedException("HTTP $code")
            val bytes = conn.inputStream.use { it.readBytes() }
            return decodeBody(bytes, conn.contentEncoding)
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGet(
        url: String,
        headers: Map<String, String> = linkedMapOf(
            "User-Agent" to USER_AGENT,
            "Accept" to FEED_ACCEPT,
            "Accept-Encoding" to "gzip, deflate",
        ),
        collectCookies: Boolean = false,
    ): String {
        var current = url
        val cookieJar = LinkedHashMap<String, String>()
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                headers.forEach { (name, value) ->
                    if (!name.equals("Cookie", ignoreCase = true)) setRequestProperty(name, value)
                }
                if (collectCookies) {
                    // 2.0.31: never send our simple consent cookie to Google. With it, Google
                    // keeps the request on consent.google.com (HTTP 200) and the article
                    // parameters are missing, so Google News links never resolve.
                    val parts = ArrayList<String>()
                    if (!isGoogleHost(current)) {
                        headers["Cookie"]?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                    }
                    if (cookieJar.isNotEmpty()) {
                        parts.add(cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" })
                    }
                    if (parts.isNotEmpty()) setRequestProperty("Cookie", parts.joinToString("; "))
                }
            }
            try {
                conn.connect()
                val code = conn.responseCode
                if (collectCookies) {
                    conn.headerFields?.forEach { (name, values) ->
                        if (name.equals("Set-Cookie", ignoreCase = true)) {
                            values.orEmpty().forEach { raw ->
                                val pair = raw.substringBefore(';').trim()
                                val key = pair.substringBefore('=').trim()
                                if (key.isNotEmpty() && pair.contains('=')) cookieJar[key] = pair.substringAfter('=').trim()
                            }
                        }
                    }
                }
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        throw BrokenFeedException("HTTP $code without a Location header")
                    }
                    if (redirectCount >= MAX_REDIRECTS) {
                        throw BrokenFeedException("Too many redirects (last HTTP $code)")
                    }
                    current = URL(URL(current), location).toString()
                } else {
                    if (code !in 200..299) throw BrokenFeedException("HTTP $code")
                    val bytes = conn.inputStream.use { it.readBytes() }
                    return decodeBody(bytes, conn.contentEncoding)
                }
            } finally {
                conn.disconnect()
            }
        }
        throw BrokenFeedException("Too many redirects")
    }
}
