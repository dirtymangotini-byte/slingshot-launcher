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
package app.lawnchair.search.algorithms.engine.provider

import android.content.Context
import android.util.Log
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.search.algorithms.engine.SearchProvider
import app.lawnchair.search.algorithms.engine.SearchResult
import app.lawnchair.slingshot.search.PlaySuggestions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Play Store suggestions for the typed words. Only the typed words leave the phone. The result
 * opens the Play Store search page for the suggestion. Off when the Play Store source is off.
 */
object PlayStoreSearchProvider : SearchProvider {
    override val id: String = "play_store"

    private val client by lazy { OkHttpClient() }

    override fun search(context: Context, query: String): Flow<List<SearchResult>> = flow {
        val prefs = PreferenceManager.getInstance(context)
        if (query.isBlank() || !prefs.searchResultPlayStore.get()) {
            emit(emptyList())
            return@flow
        }
        val maxResults = PreferenceManager2.getInstance(context).maxWebSuggestionResultCount.firstCached()
        val suggestions = try {
            val request = Request.Builder().url(PlaySuggestions.suggestUrl(query)).build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    PlaySuggestions.parse(response.body?.string().orEmpty())
                } else {
                    Log.w(TAG, "Play Store suggestion request failed: ${response.code}")
                    emptyList()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Play Store suggestion request failed", e)
            emptyList()
        }
        emit(suggestions.take(maxResults).map { SearchResult.PlaySuggestion(it) })
    }.flowOn(Dispatchers.IO)

    private const val TAG = "PlayStoreSearchProvider"
}
