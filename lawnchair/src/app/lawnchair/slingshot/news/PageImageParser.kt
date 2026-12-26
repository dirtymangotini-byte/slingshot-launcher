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
import java.util.Locale

/**
 * Finds the main story image in a story page. Order: Open Graph image, Twitter image,
 * itemprop image, JSON-LD image, then the best image tag (srcset, data-src, src).
 * Relative and protocol-relative addresses are resolved against the page URL.
 * Pure Kotlin so the unit tests can cover saved real pages.
 */
object PageImageParser {

    private val metaTag = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val imgTag = Regex("<(?:img|source)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val attr = Regex("""([a-zA-Z:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
    private val jsonLd = Regex(
        """<script\b[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val jsonImageString = Regex(
        """"image"\s*:\s*"([^"]+)"""",
        RegexOption.IGNORE_CASE,
    )
    private val jsonImageObject = Regex(
        """"image"\s*:\s*\{[^}]*?"url"\s*:\s*"([^"]+)"""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val jsonImageArray = Regex(
        """"image"\s*:\s*\[\s*(?:\{[^}]*?"url"\s*:\s*)?"([^"]+)"""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val contentUrl = Regex(""""contentUrl"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)

    fun extract(html: String, baseUrl: String = ""): String? {
        if (html.isBlank()) return null
        var og: String? = null
        var twitter: String? = null
        var itemprop: String? = null
        for (match in metaTag.findAll(html)) {
            val attrs = parseAttrs(match.value)
            val property = (attrs["property"] ?: attrs["name"] ?: "").lowercase(Locale.US)
            val itemPropValue = attrs["itemprop"]?.lowercase(Locale.US).orEmpty()
            val raw = attrs["content"] ?: attrs["href"] ?: continue
            val resolved = resolve(raw, baseUrl) ?: continue
            when {
                property == "og:image" || property == "og:image:url" ||
                    property == "og:image:secure_url" -> if (og == null) og = resolved
                property == "twitter:image" || property == "twitter:image:src" ->
                    if (twitter == null) twitter = resolved
                itemPropValue == "image" -> if (itemprop == null) itemprop = resolved
            }
        }
        if (og != null) return og
        if (twitter != null) return twitter
        if (itemprop != null) return itemprop
        for (script in jsonLd.findAll(html)) {
            val raw = script.groupValues[1]
            listOf(jsonImageString, jsonImageObject, jsonImageArray, contentUrl).forEach { pattern ->
                pattern.find(raw)?.let { m ->
                    resolve(m.groupValues[1], baseUrl)?.let { return it }
                }
            }
        }
        // No metadata image: use the best image tag (lazy data-src, srcset, then src).
        return bestImageTag(html, baseUrl)
    }

    /** Reads image candidates from img/source tags. Prefers larger srcset entries, never data: URLs. */
    private fun bestImageTag(html: String, baseUrl: String): String? {
        var fallback: String? = null
        for (tag in imgTag.findAll(html)) {
            val attrs = parseAttrs(tag.value)
            val candidates = listOfNotNull(
                srcsetUrl(attrs["srcset"], baseUrl),
                srcsetUrl(attrs["data-srcset"], baseUrl),
                resolve(attrs["data-src"] ?: "", baseUrl),
                resolve(attrs["data-lazy-src"] ?: "", baseUrl),
                srcsetUrl(attrs["src"], baseUrl),
            )
            val pick = candidates.firstOrNull { isUsableImage(it) } ?: continue
            // A real content image is usually at least 200 px wide; prefer the first one.
            if (fallback == null) fallback = pick
            if (pickerWidth(attrs["srcset"] ?: attrs["data-srcset"]) >= 200) return pick
            if (fallback != null && !looksLikeIcon(pick)) return pick
        }
        return fallback
    }

    private fun looksLikeIcon(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("logo") || lower.contains("icon") || lower.contains("avatar") ||
            lower.contains("sprite") || lower.contains("pixel") || lower.contains("1x1")
    }

    private fun pickerWidth(srcset: String?): Int {
        if (srcset.isNullOrBlank()) return 0
        var best = 0
        for (part in srcset.split(',')) {
            val width = Regex("""(\d+)w""").find(part)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (width > best) best = width
        }
        return best
    }

    /** Picks the largest address from a srcset (or a single URL). */
    private fun srcsetUrl(value: String?, baseUrl: String): String? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text.startsWith("data:", ignoreCase = true)) return null
        if (!text.contains(',') && !text.contains(' ')) return resolve(text, baseUrl)
        var bestUrl: String? = null
        var bestScore = -1
        for (part in text.split(',')) {
            val piece = part.trim()
            if (piece.isEmpty()) continue
            val url = piece.substringBefore(' ').trim()
            if (url.isEmpty()) continue
            val resolved = resolve(url, baseUrl) ?: continue
            // Width descriptors win; density descriptors (1x, 2x) pick the sharpest image.
            val width = Regex("""(\d+)[wW]""").find(piece)?.groupValues?.get(1)?.toIntOrNull()
            val density = Regex("""(\d+(?:\.\d+)?)[xX]""").find(piece)?.groupValues?.get(1)?.toDoubleOrNull()
            val score = when {
                width != null -> width
                density != null -> (density * 1000).toInt()
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = resolved
            }
        }
        return bestUrl
    }

    private fun parseAttrs(tag: String): Map<String, String> {
        val attrs = LinkedHashMap<String, String>()
        for (a in attr.findAll(tag)) {
            val key = a.groupValues[1].lowercase(Locale.US)
            val value = a.groupValues[2].ifEmpty { a.groupValues[3].ifEmpty { a.groupValues[4] } }
            attrs[key] = value
        }
        return attrs
    }

    private fun isUsableImage(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        if (lower.startsWith("data:")) return false
        if (lower.endsWith(".svg")) return false
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    internal fun resolve(raw: String, baseUrl: String): String? {
        val text = decode(raw).trim()
        if (text.isBlank()) return null
        val lowerText = text.lowercase(Locale.US)
        if (lowerText.startsWith("data:") || lowerText.startsWith("javascript") || lowerText.startsWith("blob:")) return null
        if (text.startsWith("//")) return "https:$text"
        val lower = text.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        if (baseUrl.isBlank()) return null
        return try {
            val resolved = URI(baseUrl).resolve(text.replace(" ", "%20")).toString()
            if (resolved.startsWith("http://", true) || resolved.startsWith("https://", true)) resolved else null
        } catch (_: Exception) {
            null
        }
    }

    private fun decode(text: String): String = text
        .replace("&amp;", "&")
        .replace("&#38;", "&")
        .replace("&quot;", "\"")
        .replace("&#x2F;", "/")
        .replace("&#47;", "/")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
