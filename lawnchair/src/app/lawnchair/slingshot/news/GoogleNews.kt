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
 * Pure helpers for Google News RSS links. Google News items have no image field in the feed
 * and their links point to a Google News page, not to the publisher. The page holds the
 * article parameters. A POST to the public batchexecute endpoint returns the publisher URL.
 * That is the URL whose og:image the news panel needs. No JavaScript runs and no account is used.
 */
object GoogleNews {

    const val BATCHEXECUTE_URL =
        "https://news.google.com/_/DotsSplashUi/data/batchexecute"

    data class ArticleParams(
        val id: String,
        val signature: String,
        val timestamp: String,
    )

    /** True for a Google News article link, for example https://news.google.com/rss/articles/CBMi... */
    fun isArticleLink(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (host != "news.google.com" && !host.endsWith(".news.google.com")) return false
        val path = uri.path.orEmpty()
        return path.startsWith("/rss/articles/") || path.startsWith("/articles/")
    }

    /**
     * 2.0.31: true when Google answered with its consent wall ("Before you continue to
     * Google") instead of the article page. That page has no article parameters and no image.
     */
    fun isConsentPage(html: String): Boolean {
        if (html.isBlank() || parseParams(html) != null) return false
        val lower = html.lowercase(Locale.US)
        return lower.contains("before you continue to google") || lower.contains("consent.google.com")
    }

    /** Reads the id, signature and timestamp that the Google News article page carries. */
    fun parseParams(html: String): ArticleParams? {
        if (html.isBlank()) return null
        val id = attribute(html, "data-n-a-id") ?: return null
        val signature = attribute(html, "data-n-a-sg") ?: return null
        val timestamp = attribute(html, "data-n-a-ts") ?: return null
        if (!timestamp.all { it.isDigit() }) return null
        return ArticleParams(id, signature, timestamp)
    }

    private fun attribute(html: String, name: String): String? {
        val pattern = Regex("""$name\s*=\s*"([^"]+)"""")
        return pattern.find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }

    /** Form body ("f.req=" plus URL-encoded JSON) for the batchexecute request. */
    fun batchRequestBody(params: ArticleParams): String {
        val inner = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"GB:en\",null,1,null,null,null,null,null,0,1],\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],${jsonString(params.id)},${params.timestamp},${jsonString(params.signature)}]"
        val outer = "[[[\"Fbv4je\",${jsonString(inner)},null,\"generic\"]]]"
        return "f.req=" + URLEncoder.encode(outer, "UTF-8")
    }

    private fun jsonString(text: String): String =
        "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    /** Reads the publisher URL from the batchexecute response. Null when it has none. */
    fun parseBatchResponse(body: String): String? {
        val marker = body.indexOf("garturlres")
        if (marker < 0) return null
        val rest = body.substring(marker + "garturlres".length)
        val start = rest.indexOf("http")
        if (start < 0) return null
        var end = start
        while (end < rest.length && rest[end] != '\\' && rest[end] != '"' && rest[end] != ']' && rest[end] != ',') {
            end++
        }
        val url = rest.substring(start, end)
            .replace("\\/", "/")
            .replace("\\u003d", "=")
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        if (isArticleLink(url)) return null
        return url
    }
}
