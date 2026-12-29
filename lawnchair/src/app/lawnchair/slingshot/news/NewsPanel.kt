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

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.lawnchair.slingshot.home.SlingshotHomePages
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.android.launcher3.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * The news panel: chips for Google News top stories, topics and sources, and a list of
 * headlines with source, time and thumbnail. The chip row is the first item of the story list
 * so a vertical drag that starts on a chip scrolls the list, and a horizontal drag that
 * starts on a chip scrolls the chips on their own (the workspace leaves that touch to Compose). A fetch only runs while this panel
 * is on screen (and on its refresh interval while it is open). Saved headlines show with a
 * plain reason when the network or the feed fails.
 */
@Composable
fun NewsPanel(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    startWithSourcePicker: Boolean = false,
    finishOnPickerDone: Boolean = false,
    showClose: Boolean = true,
    bottomContentPadding: Dp = 24.dp,
) {
    val context = LocalContext.current
    var sourcesVersion by remember { mutableIntStateOf(0) }
    val sources = remember(sourcesVersion) { NewsStore.enabledSources(context) }
    var showSourcePicker by remember {
        mutableStateOf(startWithSourcePicker || !NewsStore.hasSeenSourcePicker(context))
    }
    var selected by remember { mutableStateOf<NewsSource?>(null) }
    var showSortSources by remember { mutableStateOf(false) }
    var feed by remember { mutableStateOf<CachedFeed?>(null) }
    DisposableEffect(Unit) {
        onDispose { SlingshotHomePages.clearNewsChipBarBounds() }
    }
    var error by remember { mutableStateOf<FeedError?>(null) }
    var errorDetail by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var forceNext by remember { mutableStateOf(false) }
    var savedMode by remember { mutableStateOf(false) }
    var savedStories by remember { mutableStateOf(NewsStore.savedStories(context)) }
    // Opened story stays inside the panel; the feed scroll state lives here so Back restores it.
    var articleItem by remember { mutableStateOf<NewsItem?>(null) }
    val feedListState = rememberLazyListState()
    // Slingshot 2.0.36: Saved keeps its own scroll state. With the shared state, leaving Saved
    // kept the first saved story in view and scrolled the feed past its chip row.
    val savedListState = rememberLazyListState()
    val lastExtracts = remember { mutableStateMapOf<String, ReaderArticle>() }

    fun toggleSaved(item: NewsItem) {
        savedStories = NewsStore.toggleSaved(context, item)
        if (SavedStories.isSaved(savedStories, item.link)) {
            lastExtracts[item.link]?.let { NewsStore.saveArticleText(context, item.link, it) }
        }
    }

    val active: NewsSource? = selected ?: sources.firstOrNull { it.id == NewsSources.topStories.id } ?: sources.firstOrNull()

    LaunchedEffect(active?.id, reloadToken, savedMode) {
        if (savedMode) return@LaunchedEffect
        val source = active ?: return@LaunchedEffect
        val force = forceNext
        forceNext = false
        val interval = NewsStore.refreshMinutes(context)
        var first = true
        while (true) {
            if (first) {
                // 2.0.30: show the cached stories at once; the fetch runs in the background.
                feed = NewsStore.cached(context, source.id)
                error = null
                errorDetail = null
                loading = feed == null
                NewsBackgroundRefresh.refreshNow(context)
            }
            val result = NewsStore.fetch(context, source, force = force && first)
            feed = result.feed
            error = result.error
            errorDetail = result.errorDetail
            loading = false
            first = false
            delay(interval * 60_000L)
        }
    }

    fun finishSourcePicker() {
        NewsStore.setSourcePickerSeen(context)
        if (finishOnPickerDone) {
            onClose()
            return
        }
        showSourcePicker = false
        sourcesVersion++
        selected = null
        savedMode = false
    }

    if (showSourcePicker) {
        NewsSourcePicker(onDone = { finishSourcePicker() }, modifier = modifier)
        return
    }

    // Slingshot 2.0.37: custom feed order. Changes save at once; the chip row refreshes here.
    if (showSortSources) {
        NewsSourceSort(
            onDone = {
                showSortSources = false
                sourcesVersion++
            },
            modifier = modifier,
        )
        return
    }

    articleItem?.let { openItem ->
        ArticleScreen(
            item = openItem,
            onExtract = { extract -> lastExtracts[openItem.link] = extract },
            onBack = { articleItem = null },
            modifier = modifier,
        )
        return
    }

    // Slingshot 2.0.36: system Back leaves Saved before it leaves the News page.
    if (savedMode) {
        BackHandler { savedMode = false }
    }

    val items = if (savedMode) {
        uniqueStories(savedStories)
    } else {
        // Slingshot 2.0.37: the feeds show only stories that have an image.
        feedStories(feed?.items.orEmpty())
    }
    val exitSaved: () -> Unit = { savedMode = false }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (savedMode) {
                // Slingshot 2.0.36: Saved is its own screen. The back control stays at the top,
                // so the user can always leave, even when the list is empty or still loading.
                SavedHeader(
                    count = items.size,
                    showClose = showClose,
                    onBack = exitSaved,
                    onClose = onClose,
                )
            } else {
                // One clear header: the page name, the privacy line and the refresh action.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.slingshot_news_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.slingshot_news_privacy),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = {
                        forceNext = true
                        reloadToken++
                    }) {
                        Text(stringResource(R.string.slingshot_news_refresh))
                    }
                    if (showClose) {
                        TextButton(onClick = onClose) {
                            Text(stringResource(R.string.slingshot_news_close))
                        }
                    }
                }
            }

            val currentError = error
            val retry: () -> Unit = {
                forceNext = true
                reloadToken++
            }
            if (currentError != null && !savedMode && items.isNotEmpty()) {
                ErrorBanner(error = currentError, errorDetail = errorDetail, feed = feed, onRetry = retry)
            }

            when {
                // Saved comes first: the feed loading state or a missing source must never
                // cover the Saved list or its way out.
                savedMode && items.isEmpty() -> {
                    SavedEmpty(onBrowse = exitSaved)
                }
                active == null && !savedMode -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.slingshot_news_no_source))
                    }
                }
                loading && items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.slingshot_news_loading))
                        }
                    }
                }
                items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            currentError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = feedErrorText(currentError, errorDetail),
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = retry) {
                                    Text(stringResource(R.string.slingshot_news_try_again))
                                }
                            }
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val feedHadStories = !savedMode && feed?.items?.isNotEmpty() == true
                                Text(
                                    stringResource(
                                        if (feedHadStories) {
                                            R.string.slingshot_news_no_image_stories
                                        } else {
                                            R.string.slingshot_news_empty
                                        },
                                    ),
                                )
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = retry) {
                                    Text(stringResource(R.string.slingshot_news_try_again))
                                }
                            }
                        }
                    }
                }
                else -> {
                    val openStory: (NewsItem) -> Unit = { item ->
                        if (NewsStore.storyOpenTarget(context) == StoryOpenTarget.SLINGSHOT) {
                            articleItem = item
                        } else {
                            openInBrowser(context, item.link)
                        }
                    }
                    LazyColumn(
                        state = if (savedMode) savedListState else feedListState,
                        modifier = Modifier.fillMaxSize(),
                        // The list scrolls to its last card and stops above the dock on the
                        // home page, and above the gesture bar in the standalone panel.
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (savedMode) 4.dp else 0.dp,
                            bottom = bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!savedMode) {
                            item(key = "chips") {
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            val bounds = coords.boundsInWindow()
                                            SlingshotHomePages.setNewsChipBarBounds(
                                                bounds.left,
                                                bounds.top,
                                                bounds.right,
                                                bounds.bottom,
                                            )
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    item(key = "add_source") {
                                        SourceChip(
                                            label = stringResource(R.string.slingshot_news_add_source_chip),
                                            selected = false,
                                            onClick = { showSourcePicker = true },
                                        )
                                    }
                                    item(key = "sort_sources") {
                                        SourceChip(
                                            label = stringResource(R.string.slingshot_news_sort_feeds),
                                            selected = false,
                                            onClick = { showSortSources = true },
                                        )
                                    }
                                    item(key = "saved") {
                                        SourceChip(
                                            label = stringResource(R.string.slingshot_news_saved),
                                            selected = savedMode,
                                            // 2.0.35: tap Saved again to go back to the news feed.
                                            onClick = { savedMode = !savedMode },
                                        )
                                    }
                                    items(sources, key = { it.id }) { source ->
                                        val isSelected = !savedMode && active?.id == source.id
                                        SourceChip(
                                            label = source.name,
                                            selected = isSelected,
                                            onClick = {
                                                savedMode = false
                                                selected = source
                                                forceNext = false
                                            },
                                        )
                                    }
                                }
                            }
                            item(key = "topic_header") {
                                Text(
                                    text = active?.name ?: stringResource(R.string.slingshot_news_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                                )
                            }
                        }
                        itemsIndexed(items, key = { _, item -> item.link }) { index, item ->
                            if (index == 0 && !savedMode) {
                                LeadStoryCard(
                                    item = item,
                                    saved = SavedStories.isSaved(savedStories, item.link),
                                    onClick = { openStory(item) },
                                    onToggleSaved = { toggleSaved(item) },
                                )
                            } else {
                                NewsRow(
                                    item = item,
                                    saved = SavedStories.isSaved(savedStories, item.link),
                                    onClick = { openStory(item) },
                                    onToggleSaved = { toggleSaved(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Slingshot 2.0.36: the Saved screen header with a fixed way back to the news feed. */
@Composable
private fun SavedHeader(count: Int, showClose: Boolean, onBack: () -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.slingshot_news_back_to_news))
            }
            Spacer(Modifier.weight(1f))
            if (showClose) {
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.slingshot_news_close))
                }
            }
        }
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp)) {
            Text(
                text = stringResource(R.string.slingshot_news_saved_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val subtitle = when (count) {
                0 -> stringResource(R.string.slingshot_news_saved_subtitle_empty)
                1 -> stringResource(R.string.slingshot_news_saved_subtitle_one)
                else -> stringResource(R.string.slingshot_news_saved_subtitle_many, count)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Slingshot 2.0.36: the empty Saved screen. It always offers a way back to the feed. */
@Composable
private fun SavedEmpty(onBrowse: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.slingshot_news_saved_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.slingshot_news_saved_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onBrowse) {
                Text(stringResource(R.string.slingshot_news_browse_news))
            }
        }
    }
}

@Composable
private fun SourceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun feedErrorMessage(error: FeedError): String = when (error) {
    FeedError.NO_NETWORK -> stringResource(R.string.slingshot_news_err_no_network)
    FeedError.SLOW -> stringResource(R.string.slingshot_news_err_slow)
    FeedError.BROKEN_FEED -> stringResource(R.string.slingshot_news_err_broken)
    FeedError.UNKNOWN -> stringResource(R.string.slingshot_news_err_unknown)
}

@Composable
private fun feedErrorText(error: FeedError, detail: String?): String {
    val base = feedErrorMessage(error)
    if (detail.isNullOrBlank()) return base
    return stringResource(R.string.slingshot_news_err_detail, base, detail)
}

@Composable
private fun ErrorBanner(
    error: FeedError,
    errorDetail: String?,
    feed: CachedFeed?,
    onRetry: () -> Unit,
) {
    val hasSaved = feed != null && feed.items.isNotEmpty()
    val reason = feedErrorText(error, errorDetail)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = if (hasSaved) {
                reason + " " + stringResource(
                    R.string.slingshot_news_showing_saved,
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(feed.fetchedAt)),
                )
            } else {
                reason
            },
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.slingshot_news_try_again))
        }
    }
}

@Composable
private fun storyMeta(item: NewsItem): String {
    val now = remember { System.currentTimeMillis() }
    val timeText = remember(item.publishedAt) {
        if (item.publishedAt > 0L) {
            DateUtils.getRelativeTimeSpanString(item.publishedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
        } else {
            ""
        }
    }
    return listOf(item.source, timeText).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Large top-story card with a wide image, used at the top of the news page. */
@Composable
private fun LeadStoryCard(item: NewsItem, saved: Boolean, onClick: () -> Unit, onToggleSaved: () -> Unit) {
    val meta = storyMeta(item)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
    ) {
        // A story without an image is a clean text card: no empty image box at all.
        if (!item.imageUrl.isNullOrBlank()) {
            NewsImage(
                url = item.imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                corner = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )
        }
        Column(modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 12.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SaveButton(saved = saved, onToggleSaved = onToggleSaved)
                }
            }
        }
    }
}

@Composable
private fun SaveButton(saved: Boolean, onToggleSaved: () -> Unit) {
    IconButton(onClick = onToggleSaved, modifier = Modifier.size(40.dp)) {
        Icon(
            imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
            contentDescription = stringResource(
                if (saved) R.string.slingshot_news_unsave else R.string.slingshot_news_save,
            ),
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NewsRow(item: NewsItem, saved: Boolean, onClick: () -> Unit, onToggleSaved: () -> Unit) {
    val meta = storyMeta(item)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Only a story with an image gets the thumbnail slot; text cards have no empty box.
        if (!item.imageUrl.isNullOrBlank()) {
            NewsImage(
                url = item.imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                corner = 12.dp,
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(4f / 3f),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        SaveButton(saved = saved, onToggleSaved = onToggleSaved)
    }
}

private fun openInBrowser(context: Context, link: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.slingshot_news_open_browser_failed), Toast.LENGTH_SHORT).show()
    }
}
