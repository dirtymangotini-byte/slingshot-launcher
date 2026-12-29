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
package app.lawnchair.slingshot.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.home.SlingshotHomePages
import app.lawnchair.slingshot.news.NewsCache
import app.lawnchair.slingshot.news.NewsOpenGesture
import app.lawnchair.slingshot.news.NewsSources
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.news.NewsTopics
import app.lawnchair.slingshot.news.ReaderFontSize
import app.lawnchair.slingshot.news.SlingshotNewsActivity
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R
import java.util.Locale

/**
 * One settings screen for the news panel: on/off, the Add news source page, the plain list of
 * sources that are on, a custom feed URL, refresh interval, clear cache and a privacy note.
 */
@Composable
fun SlingshotNewsPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val enabled = remember(version) { NewsStore.isEnabled(context) }
    val addedSources = remember(version) {
        NewsStore.allSources(context).filter { NewsStore.isSourceEnabled(context, it.id) }
    }
    val refreshMinutes = remember(version) { NewsStore.refreshMinutes(context) }
    val cacheInfo = remember(version) { NewsStore.cacheSummary(context) }
    val openInSlingshot = remember(version) { NewsStore.openStoriesInSlingshot(context) }
    val readerFont = remember(version) { NewsStore.readerFontSize(context) }
    val savedArticleCount = remember(version) { NewsStore.savedArticleCount(context) }
    val openGesture = remember(version) { NewsStore.openGesture(context) }
    val newsSide = remember(version) { SlingshotHomePages.newsSide(context) }

    var showAdd by remember { mutableStateOf(false) }
    var pickRefresh by remember { mutableStateOf(false) }
    var pickFont by remember { mutableStateOf(false) }
    var pickGesture by remember { mutableStateOf(false) }
    var showWords by remember { mutableStateOf(false) }
    val mutedWords = remember(version) { NewsStore.blockedWords(context) }
    val mutedSources = remember(version) { NewsStore.blockedSources(context) }
    var showHomePage by remember { mutableStateOf(SlingshotHomePages.newsVisible(context)) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_news),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_open),
                subtitle = stringResource(R.string.slingshot_news_open_desc),
                onClick = {
                    if (!NewsStore.isEnabled(context)) {
                        NewsStore.setEnabled(context, true)
                        version++
                    }
                    SlingshotNewsActivity.open(context)
                },
            )
            SwitchPreference(
                checked = enabled,
                onCheckedChange = { checked ->
                    NewsStore.setEnabled(context, checked)
                    version++
                },
                label = stringResource(R.string.slingshot_news_show),
                description = stringResource(R.string.slingshot_news_show_desc),
            )
            SwitchPreference(
                checked = showHomePage,
                onCheckedChange = { checked ->
                    showHomePage = checked
                    SlingshotHomePages.setVisible(context, news = checked, messages = null)
                },
                label = stringResource(R.string.slingshot_page_show_news),
                description = stringResource(R.string.slingshot_page_show_news_desc),
            )
            HomePageSidePreference(
                side = newsSide,
                onSideChange = { side ->
                    SlingshotHomePages.setNewsSide(context, side)
                    version++
                },
            )
            SwitchPreference(
                checked = openInSlingshot,
                onCheckedChange = { checked ->
                    NewsStore.setOpenStoriesInSlingshot(context, checked)
                    version++
                },
                label = stringResource(R.string.slingshot_news_open_stories_in_slingshot),
                description = stringResource(R.string.slingshot_news_open_stories_in_slingshot_desc),
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_open_gesture),
                subtitle = stringResource(newsGestureLabel(openGesture)) + " · " +
                    stringResource(R.string.slingshot_news_open_gesture_desc),
                onClick = { pickGesture = true },
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_news_sources),
            description = stringResource(R.string.slingshot_news_sources_desc),
        ) {
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_add_source),
                subtitle = stringResource(R.string.slingshot_news_add_source_desc),
                onClick = {
                    if (!NewsStore.isEnabled(context)) {
                        NewsStore.setEnabled(context, true)
                        version++
                    }
                    SlingshotNewsActivity.open(context, addSource = true)
                },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_add_custom_source),
                subtitle = stringResource(R.string.slingshot_news_add_custom_source_desc),
                onClick = { showAdd = true },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_muted_words),
                subtitle = if (mutedWords.isEmpty()) {
                    stringResource(R.string.slingshot_news_muted_words_none)
                } else {
                    mutedWords.joinToString(", ")
                },
                onClick = { showWords = true },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_muted_sources),
                subtitle = if (mutedSources.isEmpty()) {
                    stringResource(R.string.slingshot_news_muted_sources_none)
                } else {
                    mutedSources.joinToString(", ") + " · " + stringResource(R.string.slingshot_news_tap_to_clear)
                },
                onClick = {
                    if (mutedSources.isNotEmpty()) {
                        NewsStore.clearBlockedSources(context)
                        version++
                    }
                },
            )
            if (addedSources.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_news_added_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            NewsTopics.ORDER.forEach { topic ->
                val topicSources = addedSources.filter { it.topic == topic }
                if (topicSources.isEmpty()) return@forEach
                Text(
                    text = stringResource(newsTopicLabel(topic)),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
                topicSources.forEach { source ->
                    if (source.userAdded) {
                        ClickablePreference(
                            label = source.name,
                            subtitle = source.url + " · " + stringResource(R.string.slingshot_news_remove),
                            onClick = {
                                NewsStore.removeUserSource(context, source.id)
                                version++
                            },
                        )
                    } else {
                        SwitchPreference(
                            checked = true,
                            onCheckedChange = { checked ->
                                NewsStore.setSourceEnabled(context, source.id, checked)
                                version++
                            },
                            label = source.name,
                        )
                    }
                }
            }
        }

        PreferenceGroup {
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_refresh_interval),
                subtitle = stringResource(R.string.slingshot_news_refresh_interval_value, refreshMinutes) +
                    " · " + stringResource(R.string.slingshot_news_refresh_interval_desc),
                onClick = { pickRefresh = true },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_clear_cache),
                subtitle = stringResource(
                    R.string.slingshot_news_clear_cache_desc,
                    cacheInfo.first,
                    formatBytes(cacheInfo.second),
                ),
                onClick = {
                    NewsStore.clearCache(context)
                    version++
                    Toast.makeText(context, context.getString(R.string.slingshot_news_cache_cleared), Toast.LENGTH_SHORT).show()
                },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_reader_font_size),
                subtitle = stringResource(
                    when (readerFont) {
                        ReaderFontSize.SMALL -> R.string.slingshot_news_font_small
                        ReaderFontSize.NORMAL -> R.string.slingshot_news_font_normal
                        ReaderFontSize.LARGE -> R.string.slingshot_news_font_large
                    },
                ) + " · " + stringResource(R.string.slingshot_news_reader_font_size_desc),
                onClick = { pickFont = true },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_news_clear_article_text),
                subtitle = stringResource(R.string.slingshot_news_clear_article_text_desc, savedArticleCount),
                onClick = {
                    NewsStore.clearSavedArticleText(context)
                    version++
                    Toast.makeText(context, context.getString(R.string.slingshot_news_article_text_cleared), Toast.LENGTH_SHORT).show()
                },
            )
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_news_privacy_title)) {
            Text(
                text = stringResource(R.string.slingshot_news_privacy_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    if (showAdd) {
        AddSourceDialog(
            onAdd = { name, url ->
                if (NewsSources.validateUrl(url) == null) {
                    AddResult.INVALID
                } else {
                    val added = NewsStore.addUserSource(context, name, url)
                    if (added == null) {
                        AddResult.EXISTS
                    } else {
                        version++
                        showAdd = false
                        AddResult.OK
                    }
                }
            },
            onDismiss = { showAdd = false },
        )
    }

    if (pickFont) {
        AlertDialog(
            onDismissRequest = { pickFont = false },
            title = { Text(stringResource(R.string.slingshot_news_reader_font_size)) },
            text = {
                Column {
                    ReaderFontSize.entries.forEach { size ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    NewsStore.setReaderFontSize(context, size)
                                    version++
                                    pickFont = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = size == readerFont, onClick = null)
                            Text(
                                text = stringResource(
                                    when (size) {
                                        ReaderFontSize.SMALL -> R.string.slingshot_news_font_small
                                        ReaderFontSize.NORMAL -> R.string.slingshot_news_font_normal
                                        ReaderFontSize.LARGE -> R.string.slingshot_news_font_large
                                    },
                                ),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickFont = false }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }

    if (pickGesture) {
        AlertDialog(
            onDismissRequest = { pickGesture = false },
            title = { Text(stringResource(R.string.slingshot_news_open_gesture)) },
            text = {
                Column {
                    NewsOpenGesture.entries.forEach { gesture ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    NewsStore.setOpenGesture(context, gesture)
                                    version++
                                    pickGesture = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = gesture == openGesture, onClick = null)
                            Text(
                                text = stringResource(newsGestureLabel(gesture)),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickGesture = false }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }

    if (pickRefresh) {
        AlertDialog(
            onDismissRequest = { pickRefresh = false },
            title = { Text(stringResource(R.string.slingshot_news_refresh_interval)) },
            text = {
                Column {
                    NewsCache.REFRESH_CHOICES.forEach { minutes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    NewsStore.setRefreshMinutes(context, minutes)
                                    version++
                                    pickRefresh = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = minutes == refreshMinutes, onClick = null)
                            Text(
                                text = stringResource(R.string.slingshot_news_refresh_interval_value, minutes),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickRefresh = false }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }

    if (showWords) {
        var wordsText by remember { mutableStateOf(mutedWords.joinToString(", ")) }
        AlertDialog(
            onDismissRequest = { showWords = false },
            title = { Text(stringResource(R.string.slingshot_news_muted_words)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.slingshot_news_muted_words_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = wordsText,
                        onValueChange = { wordsText = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.slingshot_news_muted_words_label)) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        NewsStore.setBlockedWords(context, wordsText.split(',', '\n'))
                        version++
                        showWords = false
                    },
                ) {
                    Text(stringResource(R.string.slingshot_news_save_words))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            NewsStore.clearBlockedWords(context)
                            wordsText = ""
                            version++
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_news_clear_words))
                    }
                    TextButton(onClick = { showWords = false }) {
                        Text(stringResource(R.string.slingshot_news_cancel))
                    }
                }
            },
        )
    }
}

private fun newsTopicLabel(topic: String): Int = when (topic) {
    NewsTopics.NEWS -> R.string.slingshot_news_topic_news
    NewsTopics.TECHNOLOGY -> R.string.slingshot_news_topic_technology
    NewsTopics.GAMES -> R.string.slingshot_news_topic_games
    NewsTopics.ENTERTAINMENT -> R.string.slingshot_news_topic_entertainment
    NewsTopics.SPORTS -> R.string.slingshot_news_topic_sports
    NewsTopics.SCIENCE -> R.string.slingshot_news_topic_science
    NewsTopics.BUSINESS -> R.string.slingshot_news_topic_business
    NewsTopics.HEALTH -> R.string.slingshot_news_topic_health
    else -> R.string.slingshot_news_topic_news
}

internal fun newsGestureLabel(gesture: NewsOpenGesture): Int = when (gesture) {
    NewsOpenGesture.LAST_PAGE_SWIPE -> R.string.slingshot_news_gesture_last_page
    NewsOpenGesture.FIRST_PAGE_SWIPE -> R.string.slingshot_news_gesture_first_page
    NewsOpenGesture.LEFT_EDGE_SWIPE -> R.string.slingshot_news_gesture_left_edge
    NewsOpenGesture.SWIPE_UP_HOME -> R.string.slingshot_news_gesture_swipe_up
    NewsOpenGesture.SWIPE_DOWN_HOME -> R.string.slingshot_news_gesture_swipe_down
    NewsOpenGesture.DOUBLE_TAP_HOME -> R.string.slingshot_news_gesture_double_tap
    NewsOpenGesture.LONG_PRESS_HOME -> R.string.slingshot_news_gesture_long_press
}

private enum class AddResult { OK, INVALID, EXISTS }

@Composable
private fun AddSourceDialog(
    onAdd: (String, String) -> AddResult,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val invalidText = stringResource(R.string.slingshot_news_add_invalid)
    val existsText = stringResource(R.string.slingshot_news_add_exists)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.slingshot_news_add_custom_source)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_news_add_name)) },
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_news_add_url)) },
                )
                error?.let { text ->
                    Text(
                        text = text,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = when (onAdd(name, url)) {
                    AddResult.OK -> null
                    AddResult.INVALID -> invalidText
                    AddResult.EXISTS -> existsText
                }
            }) {
                Text(stringResource(R.string.slingshot_news_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.slingshot_news_cancel))
            }
        },
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
