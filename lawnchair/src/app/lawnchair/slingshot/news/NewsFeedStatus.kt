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

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Slingshot 2.0.38: "Feed status" page. One place that shows the last update time and the last
 * error for each feed that is on, with one button that retries the failed feeds.
 */
@Composable
fun NewsFeedStatusScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var retrying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sources = remember(version) { NewsStore.enabledSources(context) }
    val errors = remember(version) { NewsStore.feedErrors(context) }
    val failed = sources.filter { it.id in errors }

    BackHandler(onBack = onDone)

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDone) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.slingshot_news_done),
                    )
                }
                Text(
                    text = stringResource(R.string.slingshot_news_feed_status),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = stringResource(R.string.slingshot_news_feed_status_hint, failed.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Button(
                onClick = {
                    retrying = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching { NewsStore.refreshAll(context, force = true) }
                        }
                        retrying = false
                        version++
                    }
                },
                enabled = !retrying && sources.isNotEmpty(),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    stringResource(
                        if (retrying) R.string.slingshot_news_feed_status_checking else R.string.slingshot_news_feed_status_retry,
                    ),
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            ) {
                items(sources, key = { it.id }) { source ->
                    val error = errors[source.id]
                    val fetchedAt = NewsStore.cached(context, source.id)?.fetchedAt ?: 0L
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = source.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = feedUpdatedText(fetchedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (error != null) {
                            Text(
                                text = statusErrorText(error.first, error.second),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.slingshot_news_feed_status_ok),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Update time that reads naturally: "Updated just now" under one minute, then "Updated 5
 * minutes ago" and so on. Shared by Feed status and Sort feeds.
 */
@Composable
internal fun feedUpdatedText(updatedAt: Long): String {
    if (updatedAt <= 0L) return stringResource(R.string.slingshot_news_feed_not_updated)
    val now = System.currentTimeMillis()
    val relative = if (now - updatedAt < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.time_just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(updatedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    return stringResource(R.string.slingshot_news_feed_updated, relative)
}

@Composable
private fun statusErrorText(error: FeedError, detail: String?): String {
    val base = stringResource(
        when (error) {
            FeedError.NO_NETWORK -> R.string.slingshot_news_err_no_network
            FeedError.SLOW -> R.string.slingshot_news_err_slow
            FeedError.BROKEN_FEED -> R.string.slingshot_news_err_broken
            FeedError.UNKNOWN -> R.string.slingshot_news_err_unknown
        },
    )
    if (detail.isNullOrBlank()) return base
    return stringResource(R.string.slingshot_news_err_detail, base, detail)
}
