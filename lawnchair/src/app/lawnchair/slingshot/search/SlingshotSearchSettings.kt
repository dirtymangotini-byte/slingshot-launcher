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
package app.lawnchair.slingshot.search

import android.content.Context
import com.android.launcher3.R
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

/** The search providers Slingshot offers for the dock search bar. */
enum class SlingshotWebEngine(
    val id: String,
    val labelRes: Int,
    private val searchTemplate: String,
    private val suggestTemplate: String,
) {
    GOOGLE(
        id = "google",
        labelRes = R.string.search_provider_google,
        searchTemplate = "https://www.google.com/search?q=%s",
        suggestTemplate = "https://www.google.com/complete/search?client=firefox&q=%s",
    ),
    DUCKDUCKGO(
        id = "duckduckgo",
        labelRes = R.string.search_provider_duckduckgo,
        searchTemplate = "https://duckduckgo.com/?q=%s",
        suggestTemplate = "https://ac.duckduckgo.com/ac/?type=json&q=%s",
    ),
    BING(
        id = "bing",
        labelRes = R.string.search_provider_bing,
        searchTemplate = "https://www.bing.com/search?q=%s",
        suggestTemplate = "https://api.bing.com/osjson.aspx?query=%s",
    ),
    PLAY_STORE(
        id = "playstore",
        labelRes = R.string.search_provider_play_store,
        searchTemplate = "https://play.google.com/store/search?q=%s&c=apps",
        suggestTemplate = PlaySuggestions.SUGGEST_TEMPLATE,
    ),
    ;

    /** Search page for the typed words. Only the typed words leave the phone. */
    fun searchUrl(query: String): String = searchTemplate.format(encode(query))

    /** Suggestion service URL for the typed words. */
    fun suggestionUrl(query: String): String = suggestTemplate.format(encode(query))

    /** The id of the matching web suggestion provider in the search engine. */
    fun providerId(): String = id

    companion object {
        fun fromId(id: String?): SlingshotWebEngine =
            entries.firstOrNull { it.id == id || (id == "play_store" && it == PLAY_STORE) } ?: GOOGLE

        fun encode(query: String): String = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
    }
}

/**
 * Play Store suggestions for the typed words. The endpoint is Google's public autocomplete
 * service for the market. Only the typed words leave the phone. Parsing is tolerant: plain
 * strings and objects with an "s" or "title" field both work.
 */
object PlaySuggestions {
    const val SUGGEST_TEMPLATE = "https://market.android.com/suggest/SuggRequest?json=1&c=3&query=%s"
    const val MAX_SUGGESTIONS = 5

    fun suggestUrl(query: String): String = SUGGEST_TEMPLATE.format(SlingshotWebEngine.encode(query))

    fun parse(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return emptyList()
        val out = ArrayList<String>()
        if (root is JsonArray) {
            // OpenSearch format: ["query", ["suggestion", ...]]. A plain array of strings is
            // taken as it is.
            val openSearch = root.size > 1 && root[0] is JsonPrimitive && root[1] is JsonArray
            val start = if (openSearch) 1 else 0
            for (i in start until root.size) collect(root[i], out, depth = 0)
        } else {
            collect(root, out, depth = 0)
        }
        return out.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_SUGGESTIONS)
    }

    private fun collect(element: JsonElement, out: MutableList<String>, depth: Int) {
        if (depth > 4) return
        when (element) {
            is JsonArray -> element.forEach { collect(it, out, depth + 1) }
            is JsonObject -> {
                val text = (element["s"] ?: element["title"] ?: element["name"])
                    ?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                if (text != null) {
                    out.add(text)
                } else {
                    element.values.forEach { collect(it, out, depth + 1) }
                }
            }
            is JsonPrimitive -> {
                // The first element of the OpenSearch array is the query itself; skip it by
                // only taking strings after the first array element when inside an array.
                if (element.isString) out.add(element.content)
            }
        }
    }
}

/**
 * Dock search bar choices that are not in the Lawnchair preference list: the old direct-to-Google
 * action. Source on/off switches and the web provider use the existing search preferences.
 */
object SlingshotSearchSettings {
    const val PREFS_NAME = "slingshot_dock_search"
    private const val KEY_LEGACY_GOOGLE = "legacy_direct_google"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** True keeps the old action: the dock search bar opens the search app directly. */
    fun legacyGoogle(context: Context): Boolean = prefs(context).getBoolean(KEY_LEGACY_GOOGLE, false)

    fun setLegacyGoogle(context: Context, legacy: Boolean) {
        prefs(context).edit().putBoolean(KEY_LEGACY_GOOGLE, legacy).apply()
    }

    /** True when a typed search action provider is on. All three are on until switched off. */
    fun actionEnabled(context: Context, provider: SearchActionProvider): Boolean =
        prefs(context).getBoolean(provider.prefsKey, true)

    fun setActionEnabled(context: Context, provider: SearchActionProvider, enabled: Boolean) {
        prefs(context).edit().putBoolean(provider.prefsKey, enabled).apply()
    }
}
