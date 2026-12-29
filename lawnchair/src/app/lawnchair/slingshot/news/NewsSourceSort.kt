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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.launcher3.R

/**
 * Slingshot 2.0.38: "Sort feeds" page. Lists every feed, on or off, in the order of the news
 * chip row. Drag the handle or use the arrows to move a feed. A feed that is off can be turned
 * on here, and a custom feed can be renamed or removed. Every change saves at once. Reset order
 * brings back the default bundled order.
 */
@Composable
fun NewsSourceSort(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var sources by remember { mutableStateOf(NewsStore.allSourcesOrdered(context)) }
    var renameSource by remember { mutableStateOf<NewsSource?>(null) }
    var renameText by remember { mutableStateOf("") }

    fun save(updated: List<NewsSource>) {
        sources = updated
        NewsStore.setSourceOrder(context, updated.map { it.id })
    }

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (index !in sources.indices || target !in sources.indices) return
        val updated = sources.toMutableList()
        val item = updated.removeAt(index)
        updated.add(target, item)
        save(updated)
    }

    fun refresh() {
        sources = NewsStore.allSourcesOrdered(context)
        version++
    }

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
                    text = stringResource(R.string.slingshot_news_sort_feeds),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        NewsStore.resetSourceOrder(context)
                        refresh()
                    },
                    enabled = sources.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.slingshot_news_sort_reset))
                }
            }
            Text(
                text = stringResource(R.string.slingshot_news_sort_feeds_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            if (sources.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_news_no_source),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                ) {
                    itemsIndexed(sources, key = { _, source -> "${source.id}:$version" }) { index, source ->
                        val enabled = NewsStore.isSourceEnabled(context, source.id)
                        SortRow(
                            source = source,
                            enabled = enabled,
                            updatedAt = NewsStore.cached(context, source.id)?.fetchedAt ?: 0L,
                            canMoveUp = index > 0,
                            canMoveDown = index < sources.lastIndex,
                            onMoveUp = { move(index, -1) },
                            onMoveDown = { move(index, 1) },
                            onDragStep = { delta -> move(index, delta) },
                            onToggleEnabled = {
                                NewsStore.setSourceEnabled(context, source.id, !enabled)
                                version++
                            },
                            onRename = {
                                renameSource = source
                                renameText = source.name
                            },
                            onRemove = {
                                NewsStore.removeUserSource(context, source.id)
                                refresh()
                            },
                        )
                    }
                }
            }
        }
    }

    renameSource?.let { source ->
        AlertDialog(
            onDismissRequest = { renameSource = null },
            title = { Text(stringResource(R.string.slingshot_news_rename_feed)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.slingshot_news_feed_name)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (NewsStore.renameUserSource(context, source.id, renameText)) {
                            renameSource = null
                            refresh()
                        }
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text(stringResource(R.string.slingshot_news_save_name))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameSource = null }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }
}

@Composable
private fun SortRow(
    source: NewsSource,
    enabled: Boolean,
    updatedAt: Long,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDragStep: (Int) -> Unit,
    onToggleEnabled: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    val background = Color(NewsSources.colorOf(source))
    val foreground = Color(NewsSources.markTextColor(NewsSources.colorOf(source)))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .alpha(if (enabled) 1f else 0.62f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Drag handle: slide up or down to move the feed one place at a time.
        Box(
            modifier = Modifier
                .size(32.dp)
                .pointerInput(source.id, canMoveUp, canMoveDown) {
                    var total = 0f
                    detectDragGestures(
                        onDragStart = { total = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            total += dragAmount.y
                            if (total > 48f && canMoveDown) {
                                onDragStep(1)
                                total = 0f
                            } else if (total < -48f && canMoveUp) {
                                onDragStep(-1)
                                total = 0f
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = stringResource(R.string.slingshot_news_drag_feed),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = source.mark.ifBlank { NewsSources.markFor(source.name) }.take(4),
                color = foreground,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (updatedAt > 0L) {
                    stringResource(
                        R.string.slingshot_news_feed_updated,
                        DateUtils.getRelativeTimeSpanString(
                            updatedAt,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS,
                        ).toString(),
                    )
                } else {
                    stringResource(R.string.slingshot_news_feed_not_updated)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (source.userAdded) {
                Row {
                    TextButton(
                        onClick = onRename,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(stringResource(R.string.slingshot_news_rename_feed_short))
                    }
                    TextButton(
                        onClick = onRemove,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text(stringResource(R.string.slingshot_news_remove_feed_short))
                    }
                }
            }
        }
        TextButton(onClick = onToggleEnabled) {
            Text(
                stringResource(if (enabled) R.string.slingshot_news_feed_on else R.string.slingshot_news_feed_off),
            )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.slingshot_news_sort_up),
            )
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.slingshot_news_sort_down),
            )
        }
    }
}
