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
import kotlinx.serialization.Serializable

/** One block in reader mode: a heading, a paragraph or an image. */
@Serializable
data class ReaderBlock(
    val kind: String,
    val text: String = "",
    val url: String = "",
) {
    companion object {
        const val HEADING = "heading"
        const val PARAGRAPH = "paragraph"
        const val IMAGE = "image"
    }
}

/** What reader mode keeps from a page: title, byline, date, body text and images. */
@Serializable
data class ReaderArticle(
    val title: String = "",
    val byline: String = "",
    val date: String = "",
    val blocks: List<ReaderBlock> = emptyList(),
) {
    val textLength: Int get() = blocks.filter { it.kind != ReaderBlock.IMAGE }.sumOf { it.text.length }
    val hasImages: Boolean get() = blocks.any { it.kind == ReaderBlock.IMAGE }
}

/**
 * Plain HTML reader extraction with no Android dependencies. It strips navigation, sidebars,
 * scripts and styles, then keeps headings, paragraphs and images from the article body.
 * It does not run JavaScript. A page that needs JavaScript to show text returns null.
 */
object ArticleReader {

    /** Minimum total paragraph text for reader mode to be available. */
    const val MIN_TEXT_LENGTH = 120

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    fun encode(article: ReaderArticle): String = json.encodeToString(article)

    fun decode(raw: String?): ReaderArticle? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ReaderArticle>(raw) }.getOrNull()
    }

    private fun removeBlocks(html: String, tags: List<String>): String {
        var out = html
        tags.forEach { tag ->
            out = Regex("(?is)<$tag\\b[^>]*>.*?</$tag\\s*>").replace(out, " ")
            out = Regex("(?is)<$tag\\b[^>]*/?>").replace(out, " ")
        }
        return out
    }

    private fun decodeEntities(text: String): String {
        var out = text
        val named = mapOf(
            "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
            "nbsp" to " ", "rsquo" to "'", "lsquo" to "'", "rdquo" to "\"", "ldquo" to "\"",
            "mdash" to "—", "ndash" to "–", "hellip" to "…",
        )
        named.forEach { (name, value) -> out = out.replace("&$name;", value, ignoreCase = true) }
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull(16)?.let { code -> String(Character.toChars(code)) } ?: match.value
        }
        out = Regex("&#([0-9]+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull()?.let { code -> String(Character.toChars(code)) } ?: match.value
        }
        return out
    }

    private fun cleanText(fragment: String): String =
        decodeEntities(Regex("(?is)<[^>]+>").replace(fragment, " "))
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun attr(tag: String, name: String): String? {
        val match = Regex("(?is)\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(tag)
        return (match?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() })
            ?.let { decodeEntities(it).trim() }
    }

    private fun metaContent(html: String, property: String): String? {
        val regex = Regex("(?is)<meta\\b[^>]*>")
        return regex.findAll(html).mapNotNull { match ->
            val tag = match.value
            val key = attr(tag, "property") ?: attr(tag, "name") ?: return@mapNotNull null
            if (key.equals(property, ignoreCase = true)) attr(tag, "content") else null
        }.firstOrNull { it.isNotBlank() }
    }

    private fun titleOf(html: String): String {
        metaContent(html, "og:title")?.let { return decodeEntities(it).replace(Regex("\\s+"), " ").trim() }
        Regex("(?is)<title\\b[^>]*>(.*?)</title>").find(html)?.let { match ->
            val title = cleanText(match.groupValues[1])
            if (title.isNotBlank()) return title
        }
        Regex("(?is)<h1\\b[^>]*>(.*?)</h1>").find(html)?.let { match ->
            val title = cleanText(match.groupValues[1])
            if (title.isNotBlank()) return title
        }
        return ""
    }

    private fun bylineOf(html: String): String {
        metaContent(html, "author")?.let { return decodeEntities(it).replace(Regex("\\s+"), " ").trim().take(120) }
        val classMatch = Regex(
            "(?is)<[^>]*class\\s*=\\s*[\"'][^\"']*(?:byline|author)[^\"']*[\"'][^>]*>(.*?)</[^>]+>",
        ).find(html)
        return classMatch?.let { cleanText(it.groupValues[1]).take(120) } ?: ""
    }

    private fun dateOf(html: String): String {
        metaContent(html, "article:published_time")
            ?: metaContent(html, "date")
            ?: metaContent(html, "pubdate")
            ?: Regex("(?is)<time\\b[^>]*>").find(html)?.let { attr(it.value, "datetime") }
            ?: return ""
        val value = metaContent(html, "article:published_time")
            ?: metaContent(html, "date")
            ?: metaContent(html, "pubdate")
            ?: attr(Regex("(?is)<time\\b[^>]*>").find(html)?.value ?: "", "datetime")
            ?: ""
        return value.trim().take(40)
    }

    private fun resolveImage(baseUrl: String, raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("data:", ignoreCase = true)) return null
        return runCatching {
            val resolved = URI(baseUrl).resolve(trimmed).toString()
            if (resolved.startsWith("http://") || resolved.startsWith("https://")) resolved else null
        }.getOrNull()
    }

    private fun chooseBody(html: String): String {
        val articles = Regex("(?is)<article\\b[^>]*>(.*?)</article\\s*>").findAll(html)
            .map { it.groupValues[1] }
            .toList()
        if (articles.isNotEmpty()) {
            return articles.maxByOrNull { cleanText(it).length } ?: articles.first()
        }
        return html
    }

    /**
     * Extracts a readable article from [html]. Returns null when the page has no readable
     * article text (for example a script-only page or a page with only menus).
     */
    fun extract(html: String, baseUrl: String = ""): ReaderArticle? {
        if (html.isBlank()) return null
        val title = titleOf(html)
        val byline = bylineOf(html)
        val date = dateOf(html)

        var body = chooseBody(html)
        body = removeBlocks(
            body,
            listOf("script", "style", "noscript", "svg", "template", "iframe", "form", "button", "nav", "aside", "header", "footer", "figure"),
        )
        // "figure" is removed as a wrapper, but its image is still useful.
        val figureImages = Regex("(?is)<figure\\b[^>]*>(.*?)</figure\\s*>").findAll(chooseBody(html))
            .flatMap { Regex("(?is)<img\\b[^>]*>").findAll(it.groupValues[1]) }
            .map { it.value }
            .toList()
        body = Regex("(?is)<!--.*?-->").replace(body, " ")

        val blocks = ArrayList<ReaderBlock>()
        var imageCount = 0
        fun addImage(tag: String) {
            if (imageCount >= 8) return
            val src = attr(tag, "src") ?: attr(tag, "data-src") ?: attr(tag, "data-original") ?: return
            val url = resolveImage(baseUrl, src) ?: return
            if (blocks.none { it.kind == ReaderBlock.IMAGE && it.url == url }) {
                blocks.add(ReaderBlock(kind = ReaderBlock.IMAGE, url = url))
                imageCount++
            }
        }
        figureImages.forEach { addImage(it) }

        val token = Regex("(?is)<(p|h2|h3)\\b[^>]*>(.*?)</\\1\\s*>|<img\\b[^>]*>")
        token.findAll(body).forEach { match ->
            val tag = match.groupValues[1].lowercase(Locale.US)
            if (tag.isEmpty()) {
                addImage(match.value)
            } else {
                val text = cleanText(match.groupValues[2])
                if (tag == "p" && text.length >= 2) {
                    // Very short fragments are captions or labels; keep real sentences.
                    if (text.length >= 20 || blocks.any { it.kind == ReaderBlock.PARAGRAPH }) {
                        blocks.add(ReaderBlock(kind = ReaderBlock.PARAGRAPH, text = text))
                    }
                } else if (tag == "h2" || tag == "h3") {
                    if (text.length in 3..140 && blocks.any { it.kind == ReaderBlock.PARAGRAPH || it.kind == ReaderBlock.IMAGE }) {
                        blocks.add(ReaderBlock(kind = ReaderBlock.HEADING, text = text))
                    }
                }
            }
        }

        val article = ReaderArticle(title = title, byline = byline, date = date, blocks = blocks)
        if (article.textLength < MIN_TEXT_LENGTH) return null
        return article
    }

    /** True when the page has almost no visible text after scripts and styles are removed. */
    fun pageHasLittleText(html: String): Boolean {
        val cleaned = removeBlocks(html, listOf("script", "style", "noscript", "svg", "template", "head"))
        return cleanText(cleaned).length < 80
    }
}

/** Reader font size. Saved on the phone in the news settings file. */
enum class ReaderFontSize(val key: String, val titleSp: Float, val bodySp: Float, val lineHeightSp: Float) {
    SMALL("small", 22f, 14f, 21f),
    NORMAL("normal", 24f, 16f, 25f),
    LARGE("large", 28f, 20f, 31f);

    fun next(): ReaderFontSize = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): ReaderFontSize = entries.firstOrNull { it.key == raw } ?: NORMAL
    }
}

/** Where a tap on a story goes. */
enum class StoryOpenTarget { SLINGSHOT, BROWSER }

/** What the article view is doing now. Failure keeps the reason so Try again can retry. */
enum class ArticleLoadStatus { LOADING, LOADED, FAILED }

data class ArticleLoadState(
    val status: ArticleLoadStatus = ArticleLoadStatus.LOADING,
    val error: String? = null,
    val retryCount: Int = 0,
    val fromSavedCopy: Boolean = false,
)

object ArticleStates {
    fun loading(state: ArticleLoadState = ArticleLoadState()) =
        state.copy(status = ArticleLoadStatus.LOADING, error = null, fromSavedCopy = false)

    fun loaded(retryCount: Int = 0) = ArticleLoadState(status = ArticleLoadStatus.LOADED, retryCount = retryCount)

    fun failed(reason: String, retryCount: Int = 0, fromSavedCopy: Boolean = false) =
        ArticleLoadState(status = ArticleLoadStatus.FAILED, error = reason, retryCount = retryCount, fromSavedCopy = fromSavedCopy)

    /** Try again goes back to loading and clears the old error. The retry count goes up. */
    fun retry(state: ArticleLoadState) =
        ArticleLoadState(status = ArticleLoadStatus.LOADING, error = null, retryCount = state.retryCount + 1, fromSavedCopy = state.fromSavedCopy)
}

/** Pure helpers for the reading settings: open in Slingshot (default on) and reader font size. */
object NewsReading {
    const val DEFAULT_OPEN_IN_SLINGSHOT = true

    fun openInSlingshot(stored: Boolean?): Boolean = stored ?: DEFAULT_OPEN_IN_SLINGSHOT

    fun target(stored: Boolean?): StoryOpenTarget =
        if (openInSlingshot(stored)) StoryOpenTarget.SLINGSHOT else StoryOpenTarget.BROWSER

    fun readerUnavailableMessage(articleAvailable: Boolean, pageNeedsJavaScript: Boolean): String? = when {
        pageNeedsJavaScript -> "This page needs JavaScript to show text. JavaScript is off in Slingshot."
        !articleAvailable -> "Reader mode is not available for this page"
        else -> null
    }
}
