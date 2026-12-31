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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.rounded.DragHandle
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Slingshot 2.0.40: "Sort feeds" page. Lists only the feeds that are on, in the order of the
 * news chip row. Hold the handle to drag a feed, or use the Move to top and Move to bottom
 * buttons. A custom feed can be renamed or removed here. Every change saves at once. Reset
 * order brings back the default bundled order.
 */
@Composable
fun NewsSourceSort(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var sources by remember { mutableStateOf(NewsStore.enabledSources(context)) }
    var renameSource by remember { mutableStateOf<NewsSource?>(null) }
    var renameText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun save(updated: List<NewsSource>) {
        sources = updated
        NewsStore.setSourceOrder(context, updated.map { it.id })
    }

    fun refresh() {
        sources = NewsStore.enabledSources(context)
    }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromId = from.key as? String
        val toId = to.key as? String
        if (fromId != null && toId != null) {
            val updated = reorderSources(sources, fromId, toId)
            if (updated != sources) save(updated)
        }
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
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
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
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                ) {
                    itemsIndexed(sources, key = { _, source -> source.id }) { index, source ->
                        ReorderableItem(state = reorderState, key = source.id) {
                            val scope = this
                            val interactionSource = remember { MutableInteractionSource() }
                            SortRow(
                                source = source,
                                updatedAt = NewsStore.cached(context, source.id)?.fetchedAt ?: 0L,
                                canMoveTop = index > 0,
                                canMoveBottom = index < sources.lastIndex,
                                onMoveTop = { save(moveSourceToTop(sources, source.id)) },
                                onMoveBottom = { save(moveSourceToBottom(sources, source.id)) },
                                onRename = {
                                    renameSource = source
                                    renameText = source.name
                                },
                                onRemove = {
                                    NewsStore.removeUserSource(context, source.id)
                                    refresh()
                                },
                                dragHandle = {
                                    IconButton(
                                        modifier = with(scope) {
                                            Modifier.longPressDraggableHandle(
                                                interactionSource = interactionSource,
                                                onDragStarted = {},
                                                onDragStopped = {},
                                            )
                                        },
                                        onClick = {},
                                        interactionSource = interactionSource,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = stringResource(R.string.slingshot_news_drag_feed),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )
                        }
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

/** Moves the feed with [id] to [targetIndex]. Unknown ids keep the list as it is. */
internal fun moveSource(sources: List<NewsSource>, id: String, targetIndex: Int): List<NewsSource> {
    val from = sources.indexOfFirst { it.id == id }
    if (from < 0) return sources
    val to = targetIndex.coerceIn(0, sources.lastIndex)
    if (from == to) return sources
    val updated = sources.toMutableList()
    updated.add(to, updated.removeAt(from))
    return updated
}

/** Move to top: puts the feed first. */
internal fun moveSourceToTop(sources: List<NewsSource>, id: String): List<NewsSource> =
    moveSource(sources, id, 0)

/** Move to bottom: puts the feed last. */
internal fun moveSourceToBottom(sources: List<NewsSource>, id: String): List<NewsSource> =
    moveSource(sources, id, sources.lastIndex)

/** Drag and drop: puts the feed [fromId] at the place of the feed [toId]. */
internal fun reorderSources(sources: List<NewsSource>, fromId: String, toId: String): List<NewsSource> {
    val to = sources.indexOfFirst { it.id == toId }
    if (to < 0) return sources
    return moveSource(sources, fromId, to)
}

@Composable
private fun SortRow(
    source: NewsSource,
    updatedAt: Long,
    canMoveTop: Boolean,
    canMoveBottom: Boolean,
    onMoveTop: () -> Unit,
    onMoveBottom: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    dragHandle: @Composable () -> Unit,
) {
    val background = Color(NewsSources.colorOf(source))
    val foreground = Color(NewsSources.markTextColor(NewsSources.colorOf(source)))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dragHandle()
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
                text = feedUpdatedText(updatedAt),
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
        IconButton(onClick = onMoveTop, enabled = canMoveTop) {
            Icon(
                imageVector = Icons.Filled.VerticalAlignTop,
                contentDescription = stringResource(R.string.slingshot_news_sort_top),
            )
        }
        IconButton(onClick = onMoveBottom, enabled = canMoveBottom) {
            Icon(
                imageVector = Icons.Filled.VerticalAlignBottom,
                contentDescription = stringResource(R.string.slingshot_news_sort_bottom),
            )
        }
    }
}
