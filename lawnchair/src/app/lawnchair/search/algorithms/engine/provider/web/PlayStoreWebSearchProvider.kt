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
package app.lawnchair.search.algorithms.engine.provider.web

import android.net.Uri
import com.android.launcher3.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Play Store as a search provider choice. The search row opens the Play Store app search
 * (with the Play Store web page as fallback); suggestions come from [PlaySuggestions], not
 * from this provider, so they are not requested twice.
 */
object PlayStoreWebSearchProvider : WebSearchProvider {

    override val label = R.string.search_provider_play_store

    override val iconRes = R.drawable.ic_launcher_home

    override val id: String = "playstore"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query.trim())
        return "https://play.google.com/store/search?q=$encodedQuery&c=apps"
    }

    override fun toString(): String = id
}
