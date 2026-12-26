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
 * then JSON-LD image. Pure Kotlin so the unit tests can cover saved real pages.
 */
object PageImageParser {

    private val metaTag = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val attr = Regex("""([a-zA-Z:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
    private val jsonLd = Regex(
        """<script\b[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val jsonImageString = Regex(
        """"image"\s*:\s*"([^"]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val jsonImageObject = Regex(
        """"image"\s*:\s*\{[^}]*?"url"\s*:\s*"([^"]+)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val jsonImageArray = Regex(
        """"image"\s*:\s*\[\s*(?:\{[^}]*?"url"\s*:\s*)?"([^"]+)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val contentUrl = Regex(""""contentUrl"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE)

    fun extract(html: String, baseUrl: String = ""): String? {
        if (html.isBlank()) return null
        var og: String? = null
        var twitter: String? = null
        for (match in metaTag.findAll(html)) {
            val attrs = LinkedHashMap<String, String>()
            for (a in attr.findAll(match.value)) {
                val key = a.groupValues[1].lowercase(Locale.US)
                val value = a.groupValues[2].ifEmpty { a.groupValues[3].ifEmpty { a.groupValues[4] } }
                attrs[key] = value
            }
            val key = (attrs["property"] ?: attrs["name"] ?: continue).lowercase(Locale.US)
            val content = attrs["content"] ?: continue
            val resolved = resolve(content, baseUrl) ?: continue
            when (key) {
                "og:image", "og:image:url", "og:image:secure_url" -> if (og == null) og = resolved
                "twitter:image", "twitter:image:src" -> if (twitter == null) twitter = resolved
            }
        }
        if (og != null) return og
        if (twitter != null) return twitter
        for (script in jsonLd.findAll(html)) {
            val raw = script.groupValues[1]
            listOf(jsonImageString, jsonImageObject, jsonImageArray, contentUrl).forEach { pattern ->
                pattern.find(raw)?.let { m ->
                    resolve(m.groupValues[1], baseUrl)?.let { return it }
                }
            }
        }
        return null
    }

    private fun resolve(raw: String, baseUrl: String): String? {
        val text = decode(raw).trim()
        if (text.isBlank()) return null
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
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
