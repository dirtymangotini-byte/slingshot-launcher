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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.launcher3.R

/**
 * "Add news source" page. It looks and works like the source picker in Smart Launcher: a
 * language selector, a search box, a sideways row of Most popular cards, then collapsible topic
 * groups. The whole list is bundled in the app, so it works offline. A + adds a source and a
 * tick marks a source that is already on; tapping the tick removes it.
 */
@Composable
fun NewsSourcePicker(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(NewsStore.language(context)) }
    var expandedTopics by remember { mutableStateOf(setOf<String>()) }
    var languageMenu by remember { mutableStateOf(false) }
    val allSources = remember(version) { NewsStore.allSources(context) }
    val addedIds = remember(version) {
        allSources.filter { NewsStore.isSourceEnabled(context, it.id) }.map { it.id }.toSet()
    }
    val results = remember(query, allSources) {
        NewsSources.searchSources(allSources, query)
    }

    fun toggleTopic(topic: String) {
        expandedTopics = if (topic in expandedTopics) expandedTopics - topic else expandedTopics + topic
    }

    fun toggleSource(source: NewsSource) {
        NewsStore.toggleSourceInPicker(context, source)
        version++
    }

    BackHandler(onBack = onDone)

    Surface(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "header") {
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
                        text = stringResource(R.string.slingshot_news_add_source_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        TextButton(onClick = { languageMenu = true }) {
                            Text(
                                text = language.key,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.slingshot_news_language),
                            )
                        }
                        DropdownMenu(
                            expanded = languageMenu,
                            onDismissRequest = { languageMenu = false },
                        ) {
                            NewsLanguage.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text("${option.shortLabel} (${option.key})") },
                                    onClick = {
                                        language = option
                                        NewsStore.setLanguage(context, option)
                                        languageMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.slingshot_news_search_sources_hint)) },
                )
            }

            if (query.isNotBlank()) {
                if (results.isEmpty()) {
                    item(key = "no_results") {
                        Text(
                            text = stringResource(R.string.slingshot_news_no_source_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                        )
                    }
                } else {
                    items(results, key = { "search:${it.id}" }) { source ->
                        SourceRow(
                            source = source,
                            added = source.id in addedIds,
                            showTopic = true,
                            onToggle = { toggleSource(source) },
                        )
                    }
                }
            } else {
                item(key = "popular") {
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            text = stringResource(R.string.slingshot_news_most_popular),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                NewsSources.popularSources(allSources, language),
                                key = { "popular:${it.id}" },
                            ) { source ->
                                PopularSourceCard(
                                    source = source,
                                    added = source.id in addedIds,
                                    onToggle = { toggleSource(source) },
                                )
                            }
                        }
                    }
                }

                NewsTopics.ORDER.forEach { topic ->
                    val topicSources = NewsSources.sourcesInTopic(allSources, topic)
                    if (topicSources.isEmpty()) return@forEach
                    val isExpanded = topic in expandedTopics
                    item(key = "topic:$topic") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { toggleTopic(topic) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = topicName(topic),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = topicSources.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.rotate(if (isExpanded) 180f else 0f),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isExpanded) {
                        items(topicSources, key = { "topic-source:${it.id}" }) { source ->
                            SourceRow(
                                source = source,
                                added = source.id in addedIds,
                                showTopic = false,
                                onToggle = { toggleSource(source) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun topicName(topic: String): String = when (topic) {
    NewsTopics.NEWS -> stringResource(R.string.slingshot_news_topic_news)
    NewsTopics.TECHNOLOGY -> stringResource(R.string.slingshot_news_topic_technology)
    NewsTopics.GAMES -> stringResource(R.string.slingshot_news_topic_games)
    NewsTopics.ENTERTAINMENT -> stringResource(R.string.slingshot_news_topic_entertainment)
    NewsTopics.SPORTS -> stringResource(R.string.slingshot_news_topic_sports)
    NewsTopics.SCIENCE -> stringResource(R.string.slingshot_news_topic_science)
    NewsTopics.BUSINESS -> stringResource(R.string.slingshot_news_topic_business)
    NewsTopics.HEALTH -> stringResource(R.string.slingshot_news_topic_health)
    else -> NewsTopics.name(topic)
}

@Composable
private fun SourceMark(source: NewsSource, size: Int) {
    val background = Color(NewsSources.colorOf(source))
    val foreground = Color(NewsSources.markTextColor(NewsSources.colorOf(source)))
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 4).dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = source.mark.ifBlank { NewsSources.markFor(source.name) }.take(4),
            color = foreground,
            style = if (size >= 44) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun AddRemoveButton(added: Boolean, onClick: () -> Unit) {
    val bg = if (added) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary
    val fg = if (added) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg),
    ) {
        Icon(
            imageVector = if (added) Icons.Filled.Check else Icons.Filled.Add,
            contentDescription = stringResource(
                if (added) R.string.slingshot_news_source_remove else R.string.slingshot_news_source_add,
            ),
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PopularSourceCard(
    source: NewsSource,
    added: Boolean,
    onToggle: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(168.dp)
            .height(132.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onToggle)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceMark(source, 44)
            Spacer(Modifier.weight(1f))
            AddRemoveButton(added = added, onClick = onToggle)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = source.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = topicName(source.topic),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SourceRow(
    source: NewsSource,
    added: Boolean,
    showTopic: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceMark(source, 40)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showTopic) {
                Text(
                    text = topicName(source.topic),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (added) {
                Text(
                    text = stringResource(R.string.slingshot_news_source_added),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
        AddRemoveButton(added = added, onClick = onToggle)
    }
}
