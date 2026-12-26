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

import java.io.StringReader
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource

/** Thrown when a feed body is not valid XML or is not RSS or Atom. */
class BrokenFeedException(message: String) : Exception(message)

/**
 * Reads RSS 2.0 and Atom feeds into [NewsItem]s. This is pure Java/Kotlin so the same code runs
 * on the phone and in the unit tests.
 */
object FeedParser {

    private const val MAX_SUMMARY = 280
    private const val MAX_CONTENT = 40_000

    fun parse(xml: String, fallbackSource: String = ""): List<NewsItem> {
        if (xml.isBlank()) throw BrokenFeedException("Empty feed")
        val document = try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                try {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                } catch (_: Exception) {
                }
                try {
                    setFeature("http://xml.org/sax/features/external-general-entities", false)
                    setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                } catch (_: Exception) {
                }
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (e: Exception) {
            throw BrokenFeedException(e.message ?: "Invalid XML")
        }

        val root = document.documentElement ?: throw BrokenFeedException("Missing root")
        val rootName = localName(root)
        val feedTitle = clean(child(root, "title")?.textContent ?: "")
        val entries: List<Element> = when (rootName) {
            // RSS 2.0 puts <item> under <channel>; RSS 1.0 (rdf) puts them under the root.
            "rss" -> child(root, "channel")?.let { channel ->
                childElements(channel).filter { localName(it) == "item" }
            } ?: emptyList()
            "rdf" -> childElements(root).filter { localName(it) == "item" }
            "feed" -> childElements(root).filter { localName(it) == "entry" }
            "channel" -> childElements(root).filter { localName(it) == "item" }
            else -> {
                // Some feeds put <channel> under <rss>: handled above. Anything else is broken.
                val allItems = root.getElementsByTagName("item")
                if (allItems.length > 0 && rootName != "html") {
                    (0 until allItems.length).map { allItems.item(it) as Element }
                } else {
                    throw BrokenFeedException("Not an RSS or Atom feed")
                }
            }
        }

        if (entries.isEmpty()) throw BrokenFeedException("Feed has no items")
        // One bad item must not lose the others. Duplicate links are dropped because the panel
        // uses the link as the list key; a duplicate key would crash the list.
        val items = entries.mapNotNull { entry ->
            try {
                parseEntry(entry, fallbackSource.ifBlank { feedTitle })
            } catch (_: Exception) {
                null
            }
        }
        val unique = uniqueStories(items)
        if (unique.isEmpty()) throw BrokenFeedException("Feed has no usable items")
        return unique
    }

    private fun parseEntry(entry: Element, fallbackSource: String): NewsItem? {
        val isAtom = localName(entry) == "entry"
        val title = clean(child(entry, "title")?.textContent ?: "")
        if (title.isBlank()) return null

        val link = if (isAtom) atomLink(entry) else rssLink(entry)
        if (link.isBlank() || !isHttpUrl(link)) return null

        val source = clean(
            child(entry, "source")?.let { src ->
                if (isAtom || child(src, "title") != null) {
                    child(src, "title")?.textContent ?: src.textContent
                } else {
                    src.textContent
                }
            } ?: "",
        ).ifBlank { fallbackSource }

        val dateText = (child(entry, "pubDate") ?: child(entry, "published") ?: child(entry, "updated") ?: child(entry, "date"))
            ?.textContent?.trim().orEmpty()
        val publishedAt = parseDate(dateText)

        val descriptionRaw = (child(entry, "description") ?: child(entry, "summary") ?: child(entry, "encoded") ?: child(entry, "content"))
            ?.textContent.orEmpty()
        val contentRaw = child(entry, "encoded")?.textContent ?: child(entry, "content")?.textContent ?: descriptionRaw
        val summary = clean(descriptionRaw).let { text ->
            if (text.length > MAX_SUMMARY) text.take(MAX_SUMMARY).trimEnd() + "…" else text
        }

        // Exact order: media:content, media:thumbnail, enclosure, item image, then HTML img.
        val rawImageUrl = imageFromMediaContent(entry)
            ?: imageFromMediaThumbnail(entry)
            ?: imageFromEnclosure(entry, isAtom)
            ?: imageFromItemImage(entry)
            ?: imageFromHtml(contentRaw)
            ?: imageFromHtml(descriptionRaw)
        val imageUrl = normalizeImageUrl(rawImageUrl, link)

        return NewsItem(
            title = title,
            link = link.trim(),
            source = source,
            publishedAt = publishedAt,
            imageUrl = imageUrl,
            summary = summary,
            contentHtml = contentRaw.trim().take(MAX_CONTENT),
        )
    }

    private fun rssLink(entry: Element): String {
        val link = child(entry, "link")?.textContent?.trim().orEmpty()
        if (link.isNotBlank()) return link
        val guid = child(entry, "guid")
        if (guid != null && guid.getAttribute("isPermaLink") != "false") {
            return guid.textContent?.trim().orEmpty()
        }
        return ""
    }

    private fun atomLink(entry: Element): String {
        var alternate = ""
        for (el in childElements(entry)) {
            if (localName(el) != "link") continue
            val href = el.getAttribute("href").trim()
            if (href.isBlank()) continue
            val rel = el.getAttribute("rel").trim().lowercase(Locale.US)
            if (rel == "alternate" || rel.isBlank()) return href
            if (alternate.isBlank()) alternate = href
        }
        return alternate
    }

    private fun imageFromMediaContent(entry: Element): String? {
        for (el in childElements(entry)) {
            if (localName(el) != "content") continue
            val url = el.getAttribute("url").trim()
            if (url.isBlank() || !isImageUrlCandidate(url)) continue
            val medium = el.getAttribute("medium").trim().lowercase(Locale.US)
            val type = el.getAttribute("type").trim().lowercase(Locale.US)
            val isMedia = el.prefix == "media" || el.nodeName.startsWith("media:")
            val imageType = medium == "image" || type.startsWith("image/")
            // Atom <content> has no url, so reaching this line means a media element.
            if (isMedia || imageType) return url
        }
        return null
    }

    private fun imageFromMediaThumbnail(entry: Element): String? {
        for (el in childElements(entry)) {
            if (localName(el) != "thumbnail") continue
            val url = el.getAttribute("url").trim()
            if (url.isNotBlank() && isImageUrlCandidate(url)) return url
        }
        return null
    }

    private fun imageFromItemImage(entry: Element): String? {
        for (el in childElements(entry)) {
            if (localName(el) != "image") continue
            val direct = el.getAttribute("url").trim().ifBlank { el.getAttribute("href").trim() }
            if (direct.isNotBlank() && isImageUrlCandidate(direct)) return direct
            val nested = child(el, "url")?.textContent?.trim().orEmpty()
            if (nested.isNotBlank() && isImageUrlCandidate(nested)) return nested
            val text = el.textContent?.trim().orEmpty()
            if (text.isNotBlank() && isImageUrlCandidate(text)) return text
        }
        return null
    }

    private fun imageFromEnclosure(entry: Element, isAtom: Boolean): String? {
        for (el in childElements(entry)) {
            val name = localName(el)
            val url: String
            val type: String
            if (name == "enclosure") {
                url = el.getAttribute("url").trim()
                type = el.getAttribute("type").trim().lowercase(Locale.US)
            } else if (name == "link" && isAtom && el.getAttribute("rel").trim().lowercase(Locale.US) == "enclosure") {
                url = el.getAttribute("href").trim()
                type = el.getAttribute("type").trim().lowercase(Locale.US)
            } else {
                continue
            }
            if (url.isNotBlank() && isImageUrlCandidate(url) && type.startsWith("image/")) return url
        }
        return null
    }

    private val imgTag = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val imgAttr = Regex("""([a-zA-Z:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")

    private fun imageFromHtml(html: String): String? {
        // Lazy load attributes and srcset often hold the real image in feed excerpts.
        val order = listOf("data-src", "data-lazy-src", "data-original", "data-srcset", "srcset", "src")
        for (tag in imgTag.findAll(html)) {
            val attrs = HashMap<String, String>()
            for (a in imgAttr.findAll(tag.value)) {
                val key = a.groupValues[1].lowercase(Locale.US)
                attrs[key] = a.groupValues[2].ifEmpty { a.groupValues[3].ifEmpty { a.groupValues[4] } }
            }
            for (name in order) {
                val raw = attrs[name]?.trim().orEmpty()
                if (raw.isEmpty()) continue
                val first = if (name.endsWith("srcset")) raw.substringBefore(',').trim().substringBefore(' ').trim() else raw
                if (first.startsWith("data:", ignoreCase = true)) continue
                if (isImageUrlCandidate(first)) return first
            }
        }
        return null
    }

    private fun parseDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        // ISO 8601 (Atom): 2026-12-25T10:15:30Z or with an offset.
        try {
            return OffsetDateTime.parse(raw).toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        try {
            return Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
        }
        // RFC 822 / RFC 1123 (RSS): Fri, 25 Dec 2026 10:15:30 GMT
        val patterns = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm zzz",
            "dd MMM yyyy HH:mm:ss zzz",
            "EEE, d MMM yyyy HH:mm:ss zzz",
        )
        val normalized = raw.replace(Regex("\\s+"), " ").trim()
        for (pattern in patterns) {
            try {
                val format = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("GMT")
                    isLenient = true
                }
                val date = format.parse(normalized)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun clean(text: String): String {
        var out = text
            .replace(Regex("(?s)<script[^>]*>.*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?s)<style[^>]*>.*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
        out = unescape(out)
        return out.replace(Regex("\\s+"), " ").trim()
    }

    private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")

    private fun unescape(text: String): String = entity.replace(text) { match ->
        val token = match.groupValues[1]
        when {
            token.equals("amp", true) -> "&"
            token.equals("lt", true) -> "<"
            token.equals("gt", true) -> ">"
            token.equals("quot", true) -> "\""
            token.equals("apos", true) -> "'"
            token.equals("nbsp", true) -> " "
            token.startsWith("#x", true) -> {
                token.drop(2).toIntOrNull(16)?.let { codePoint(it) } ?: match.value
            }
            token.startsWith("#") -> {
                token.drop(1).toIntOrNull()?.let { codePoint(it) } ?: match.value
            }
            else -> match.value
        }
    }

    private fun codePoint(value: Int): String =
        if (value > 0 && value <= Character.MAX_CODE_POINT) String(Character.toChars(value)) else ""

    /**
     * Makes a feed image URL usable: absolute http(s) stays, a protocol-relative address gets
     * https, and a relative address is resolved against the story link. Anything else is null.
     */
    private fun normalizeImageUrl(raw: String?, baseUrl: String): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        if (text.startsWith("//")) return "https:$text"
        if (baseUrl.isBlank()) return null
        return try {
            val resolved = java.net.URI(baseUrl).resolve(text.replace(" ", "%20")).toString()
            if (isHttpUrl(resolved)) resolved else null
        } catch (_: Exception) {
            null
        }
    }

    /** Absolute http(s) or a site-relative address, resolved later against the story link. */
    private fun isImageUrlCandidate(url: String): Boolean {
        val text = url.trim()
        return isHttpUrl(text) || text.startsWith("//") || text.startsWith("/")
    }

    private fun isHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    private fun localName(element: Element): String =
        element.localName ?: element.nodeName.substringAfter(':')

    private fun childElements(parent: Element): List<Element> {
        val out = ArrayList<Element>()
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) out.add(node as Element)
        }
        return out
    }

    private fun child(parent: Element, name: String): Element? =
        childElements(parent).firstOrNull { localName(it) == name }
}
