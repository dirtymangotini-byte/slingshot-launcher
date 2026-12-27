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
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.io.ByteArrayInputStream
import java.net.URL
import java.net.UnknownHostException
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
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
    /** Version of the story image resolver. Bump when image coverage improves so old caches refetch. */
    internal const val IMAGE_RESOLVER_VERSION = 2
    private const val MAX_REDIRECTS = 4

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
        if (!saved) SavedArticles.remove(context, item.link)
        return updated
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

    /** Source shown when the panel opens: top stories, or the first source that is on. */
    fun defaultSource(context: Context): NewsSource {
        val sources = enabledSources(context)
        return sources.firstOrNull { it.id == NewsSources.topStories.id }
            ?: sources.firstOrNull()
            ?: NewsSources.topStories
    }

    fun enabledSources(context: Context): List<NewsSource> =
        allSources(context).filter { isSourceEnabled(context, it.id) }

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
     */
    suspend fun fetch(
        context: Context,
        source: NewsSource,
        force: Boolean = false,
    ): NewsFetch = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cached(context, source.id)
        val result = fetchOutcome(
            source = source,
            cached = cached,
            force = force,
            now = now,
            intervalMinutes = refreshMinutes(context),
            resolveLink = { link -> runCatching { resolveArticleLink(link) }.getOrNull() },
            loadPage = { link -> runCatching { downloadPage(link) }.getOrNull() },
        ) { httpGet(source.url) }
        if (result.error == null && !result.fromCache) save(context, result.feed)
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

    /**
     * Slingshot 2.0.30: loads every enabled source in the background. Fresh cache is kept; a
     * source older than the chosen refresh interval is fetched again and saved. Never throws.
     * Returns how many sources were fetched again.
     */
    suspend fun refreshAll(context: Context, force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        var fetched = 0
        for (source in enabledSources(app)) {
            val result = runCatching { fetch(app, source, force = force) }.getOrNull() ?: continue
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
            val items = if (loadPage == null) parsed else enrichImages(
                items = parsed,
                resolveLink = { link -> if (resolveLink == null) link else resolveLink(link) },
                loadPage = loadPage,
            )
            NewsFetch(
                feed = CachedFeed(
                    sourceId = source.id,
                    fetchedAt = now,
                    items = items,
                    imagesChecked = true,
                    imagesVersion = IMAGE_RESOLVER_VERSION,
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
     */
    internal fun enrichImages(
        items: List<NewsItem>,
        maxFetches: Int = 12,
        resolveLink: (String) -> String? = { it },
        loadPage: (String) -> String?,
    ): List<NewsItem> {
        var fetched = 0
        return items.map { item ->
            if (!item.imageUrl.isNullOrBlank() || fetched >= maxFetches) {
                item
            } else {
                fetched++
                val image = runCatching {
                    val target = resolveLink(item.link)
                    if (target.isNullOrBlank()) {
                        Log.w(TAG, "No publisher link for ${item.link}; no image for: ${item.title}")
                        null
                    } else {
                        val html = runCatching { loadPage(target) }
                            .onFailure { Log.w(TAG, "Page fetch failed for $target: ${it.javaClass.simpleName} ${it.message ?: ""}") }
                            .getOrNull()
                        if (html.isNullOrBlank()) {
                            Log.w(TAG, "Empty page for $target; no image for: ${item.title}")
                            null
                        } else {
                            PageImageParser.extract(html, target).also { found ->
                                if (found.isNullOrBlank()) {
                                    Log.w(TAG, "No image found on page $target for: ${item.title}")
                                }
                            }
                        }
                    }
                }.onFailure {
                    Log.w(TAG, "Image lookup failed for ${item.link}: ${it.javaClass.simpleName} ${it.message ?: ""}")
                }.getOrNull()
                if (image.isNullOrBlank()) item else item.copy(imageUrl = image)
            }
        }
    }

    /**
     * Returns the publisher article URL for a Google News RSS link, or the same URL for any
     * other link. Google News links point at a Google News page; that page carries the article
     * parameters and the batchexecute endpoint returns the real publisher URL.
     */
    internal fun resolveArticleLink(link: String): String? {
        if (!GoogleNews.isArticleLink(link)) return link
        val html = downloadPage(link)
        val params = GoogleNews.parseParams(html)
        if (params == null) {
            Log.w(TAG, "Google News page has no article parameters: $link")
            return null
        }
        val body = httpPostForm(GoogleNews.BATCHEXECUTE_URL, GoogleNews.batchRequestBody(params))
        val resolved = GoogleNews.parseBatchResponse(body)
        if (resolved.isNullOrBlank()) {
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
     */
    internal fun pageRequestHeaders(): Map<String, String> = linkedMapOf(
        "User-Agent" to BROWSER_USER_AGENT,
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
                headers.forEach { (name, value) -> setRequestProperty(name, value) }
                if (collectCookies && cookieJar.isNotEmpty()) {
                    val extra = cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
                    setRequestProperty("Cookie", (headers["Cookie"]?.let { "$it; " } ?: "") + extra)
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
