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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
 * headlines with source, time and thumbnail. 2.0.40: the chip row is a sticky header, so the
 * pills stay at the top while the story list scrolls. It is still inside the story list, so a
 * vertical drag that starts on a chip scrolls the list, and a horizontal drag that starts on a
 * chip scrolls the chips on their own (the workspace leaves that touch to Compose). A fetch
 * only runs while this panel is on screen (and on its refresh interval while it is open).
 * Saved headlines show with a plain reason when the network or the feed fails.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    var showSettings by remember { mutableStateOf(false) }
    var showSortSources by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showFeedStatus by remember { mutableStateOf(false) }
    var hideRead by remember { mutableStateOf(NewsStore.hideRead(context)) }
    var readLinks by remember { mutableStateOf(NewsStore.readLinks(context)) }
    var blockedWords by remember { mutableStateOf(NewsStore.blockedWords(context)) }
    var blockedSources by remember { mutableStateOf(NewsStore.blockedSources(context)) }
    var savedFolderNames by remember { mutableStateOf(NewsStore.savedFolderNames(context)) }
    var savedFolderMap by remember { mutableStateOf(NewsStore.savedFolderMap(context)) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var newFolderDialog by remember { mutableStateOf(false) }
    var folderForItem by remember { mutableStateOf<NewsItem?>(null) }
    var feed by remember { mutableStateOf<CachedFeed?>(null) }
    DisposableEffect(Unit) {
        onDispose { SlingshotHomePages.clearNewsChipBarBounds() }
    }
    // Slingshot 2.0.38: a home page NewsPanel can be made before the first Add news source
    // page is finished elsewhere. When that page is done, close any first-use picker still open.
    DisposableEffect(context) {
        val prefs = context.applicationContext.getSharedPreferences(
            NewsStore.PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == NewsStore.KEY_SOURCE_PICKER_SEEN && !startWithSourcePicker) {
                showSourcePicker = false
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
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

    // Slingshot 2.0.38: opening a story marks it read. Saved and Search use this too.
    fun openStory(item: NewsItem) {
        readLinks = NewsStore.markRead(context, item.link)
        if (NewsStore.storyOpenTarget(context) == StoryOpenTarget.SLINGSHOT) {
            articleItem = item
        } else {
            openInBrowser(context, item.link)
        }
    }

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

    // Slingshot 2.0.40: Sort feeds and Add news source live in the News settings page now.
    if (showSettings) {
        NewsSettingsScreen(
            onDone = { showSettings = false },
            onSortFeeds = {
                showSettings = false
                showSortSources = true
            },
            onAddSource = {
                showSettings = false
                showSourcePicker = true
            },
            modifier = modifier,
        )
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

    if (showSearch) {
        NewsSearchScreen(
            feedItems = uniqueStories(feed?.items.orEmpty()),
            savedStories = savedStories,
            onOpen = { item ->
                showSearch = false
                openStory(item)
            },
            onDone = { showSearch = false },
            modifier = modifier,
        )
        return
    }

    if (showFeedStatus) {
        NewsFeedStatusScreen(onDone = { showFeedStatus = false }, modifier = modifier)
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

    val allFeedItems = uniqueStories(feed?.items.orEmpty())
    val savedItemsAll = uniqueStories(savedStories)
    val items = if (savedMode) {
        savedItemsAll.filter { selectedFolder == null || savedFolderMap[it.link] == selectedFolder }
    } else {
        // Slingshot 2.0.38: all stories show, with or without an image. Group the same
        // headline, drop muted words and sources, and hide read stories when asked.
        NewsFilters.visibleFeed(allFeedItems, readLinks, hideRead, blockedWords, blockedSources)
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
                    count = savedItemsAll.size,
                    showClose = showClose,
                    onBack = exitSaved,
                    onClose = onClose,
                )
            } else {
                // Slingshot 2.0.40: a small header with the page name, a Refresh icon, a Settings
                // icon and Close. The long privacy line moved out of the header.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 4.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.slingshot_news_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        forceNext = true
                        reloadToken++
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.slingshot_news_refresh),
                        )
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.slingshot_news_settings),
                        )
                    }
                    if (showClose) {
                        TextButton(onClick = onClose) {
                            Text(stringResource(R.string.slingshot_news_close))
                        }
                    }
                }
            }

            if (savedMode) {
                SavedFolderBar(
                    folders = savedFolderNames,
                    selected = selectedFolder,
                    onSelect = { selectedFolder = it },
                    onNewFolder = {
                        folderForItem = null
                        newFolderDialog = true
                    },
                )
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
                savedMode && savedStories.isEmpty() -> {
                    SavedEmpty(onBrowse = exitSaved, folderEmpty = false)
                }
                savedMode && items.isEmpty() -> {
                    SavedEmpty(onBrowse = { selectedFolder = null }, folderEmpty = true)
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
                loading && items.isEmpty() && !savedMode -> {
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
                                val feedHadStories = !savedMode && allFeedItems.isNotEmpty()
                                Text(
                                    stringResource(
                                        if (feedHadStories) {
                                            R.string.slingshot_news_all_hidden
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
                    LazyColumn(
                        state = if (savedMode) savedListState else feedListState,
                        modifier = Modifier.fillMaxSize(),
                        // The list scrolls to its last card and stops above the dock on the
                        // home page, and above the gesture bar in the standalone panel.
                        contentPadding = PaddingValues(
                            top = if (savedMode) 4.dp else 0.dp,
                            bottom = bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!savedMode) {
                            // 2.0.40: a sticky header keeps the pills at the top while stories scroll.
                            stickyHeader(key = "chips") {
                                NewsChipBar(
                                    savedMode = savedMode,
                                    onSavedClick = { savedMode = !savedMode },
                                    onSearchClick = { showSearch = true },
                                    hideRead = hideRead,
                                    onHideReadClick = {
                                        val next = !hideRead
                                        hideRead = next
                                        NewsStore.setHideRead(context, next)
                                    },
                                    onMarkAllReadClick = {
                                        readLinks = NewsStore.markAllRead(
                                            context,
                                            allFeedItems.map { it.link },
                                        )
                                    },
                                    onFeedStatusClick = { showFeedStatus = true },
                                    sources = sources,
                                    activeId = active?.id,
                                    onSourceClick = { source ->
                                        savedMode = false
                                        selected = source
                                        forceNext = false
                                    },
                                )
                            }
                            item(key = "topic_header") {
                                Text(
                                    text = active?.name ?: stringResource(R.string.slingshot_news_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 2.dp),
                                )
                            }
                        }
                        itemsIndexed(items, key = { _, item -> item.link }) { index, item ->
                            val read = item.link in readLinks
                            val saved = SavedStories.isSaved(savedStories, item.link)
                            val mute: (() -> Unit)? = if (item.source.isNotBlank()) {
                                {
                                    NewsStore.addBlockedSource(context, item.source)
                                    blockedSources = NewsStore.blockedSources(context)
                                }
                            } else {
                                null
                            }
                            // Horizontal padding sits on each story now, so the sticky chip bar
                            // can reach both screen edges with its background.
                            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                                if (index == 0 && !savedMode) {
                                    LeadStoryCard(
                                        item = item,
                                        saved = saved,
                                        read = read,
                                        onClick = { openStory(item) },
                                        onToggleSaved = { toggleSaved(item) },
                                        onMuteSource = mute,
                                    )
                                } else {
                                    NewsRow(
                                        item = item,
                                        saved = saved,
                                        read = read,
                                        onClick = { openStory(item) },
                                        onToggleSaved = { toggleSaved(item) },
                                        folderNames = savedFolderNames,
                                        currentFolder = savedFolderMap[item.link],
                                        onMoveFolder = if (savedMode) {
                                            { folder ->
                                                NewsStore.moveSavedToFolder(context, item.link, folder)
                                                savedFolderMap = NewsStore.savedFolderMap(context)
                                            }
                                        } else {
                                            null
                                        },
                                        onNewFolder = if (savedMode) {
                                            {
                                                folderForItem = item
                                                newFolderDialog = true
                                            }
                                        } else {
                                            null
                                        },
                                        onMuteSource = mute,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (newFolderDialog) {
        NewFolderDialog(
            onDismiss = {
                newFolderDialog = false
                folderForItem = null
            },
            onCreate = { rawName ->
                val clean = NewsStore.addSavedFolder(context, rawName)
                if (clean != null) {
                    savedFolderNames = NewsStore.savedFolderNames(context)
                    val target = folderForItem
                    if (target != null) {
                        NewsStore.moveSavedToFolder(context, target.link, clean)
                        savedFolderMap = NewsStore.savedFolderMap(context)
                    } else {
                        selectedFolder = clean
                    }
                }
                newFolderDialog = false
                folderForItem = null
            },
        )
    }
}

/** Slingshot 2.0.40: the pinned chip row. Saved, Search, Hide read, Mark all read, Feed status
 * and the feed chips stay at the top of the News page while the story list scrolls. */
@Composable
private fun NewsChipBar(
    savedMode: Boolean,
    onSavedClick: () -> Unit,
    onSearchClick: () -> Unit,
    hideRead: Boolean,
    onHideReadClick: () -> Unit,
    onMarkAllReadClick: () -> Unit,
    onFeedStatusClick: () -> Unit,
    sources: List<NewsSource>,
    activeId: String?,
    onSourceClick: (NewsSource) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                SlingshotHomePages.setNewsChipBarBounds(
                    bounds.left,
                    bounds.top,
                    bounds.right,
                    bounds.bottom,
                )
            }
            .padding(top = 2.dp, bottom = 6.dp),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "saved") {
                SourceChip(
                    label = stringResource(R.string.slingshot_news_saved),
                    selected = false,
                    // 2.0.35: tap Saved to open it; tap it again to go back to the news feed.
                    onClick = onSavedClick,
                )
            }
            item(key = "search_news") {
                SourceChip(
                    label = stringResource(R.string.slingshot_news_search_title),
                    selected = false,
                    onClick = onSearchClick,
                )
            }
            item(key = "hide_read") {
                SourceChip(
                    label = stringResource(R.string.slingshot_news_hide_read),
                    selected = hideRead,
                    onClick = onHideReadClick,
                )
            }
            item(key = "mark_all_read") {
                SourceChip(
                    label = stringResource(R.string.slingshot_news_mark_all_read),
                    selected = false,
                    onClick = onMarkAllReadClick,
                )
            }
            item(key = "feed_status") {
                SourceChip(
                    label = stringResource(R.string.slingshot_news_feed_status),
                    selected = false,
                    onClick = onFeedStatusClick,
                )
            }
            items(sources, key = { it.id }) { source ->
                SourceChip(
                    label = source.name,
                    selected = !savedMode && activeId == source.id,
                    onClick = { onSourceClick(source) },
                )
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
private fun SavedEmpty(onBrowse: () -> Unit, folderEmpty: Boolean) {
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
                text = stringResource(
                    if (folderEmpty) R.string.slingshot_news_saved_folder_empty_title else R.string.slingshot_news_saved_empty_title,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (folderEmpty) R.string.slingshot_news_saved_folder_empty else R.string.slingshot_news_saved_empty,
                ),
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

/** Slingshot 2.0.38: Saved folder chips. All shows every saved story. */
@Composable
private fun SavedFolderBar(
    folders: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onNewFolder: () -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "folder_all") {
            SourceChip(
                label = stringResource(R.string.slingshot_news_saved_all),
                selected = selected == null,
                onClick = { onSelect(null) },
            )
        }
        items(folders, key = { "folder:$it" }) { folder ->
            SourceChip(
                label = folder,
                selected = selected == folder,
                onClick = { onSelect(folder) },
            )
        }
        item(key = "folder_new") {
            SourceChip(
                label = stringResource(R.string.slingshot_news_saved_new_folder),
                selected = false,
                onClick = onNewFolder,
            )
        }
    }
}

@Composable
private fun NewFolderDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.slingshot_news_saved_new_folder_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.slingshot_news_saved_folder_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.slingshot_news_saved_create_folder))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.slingshot_news_cancel))
            }
        },
    )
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
private fun LeadStoryCard(
    item: NewsItem,
    saved: Boolean,
    read: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit,
    onMuteSource: (() -> Unit)?,
) {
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
                color = if (read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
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
                    StoryMenu(item = item, onMuteSource = onMuteSource)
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
private fun NewsRow(
    item: NewsItem,
    saved: Boolean,
    read: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit,
    folderNames: List<String> = emptyList(),
    currentFolder: String? = null,
    onMoveFolder: ((String?) -> Unit)? = null,
    onNewFolder: (() -> Unit)? = null,
    onMuteSource: (() -> Unit)? = null,
) {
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
                color = if (read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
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
        StoryMenu(
            item = item,
            folderNames = folderNames,
            currentFolder = currentFolder,
            onMoveFolder = onMoveFolder,
            onNewFolder = onNewFolder,
            onMuteSource = onMuteSource,
        )
    }
}

/** Slingshot 2.0.38: share, copy link, mute source and Saved folder moves for one story. */
@Composable
private fun StoryMenu(
    item: NewsItem,
    folderNames: List<String> = emptyList(),
    currentFolder: String? = null,
    onMoveFolder: ((String?) -> Unit)? = null,
    onNewFolder: (() -> Unit)? = null,
    onMuteSource: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.slingshot_news_story_menu),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.slingshot_news_share)) },
                onClick = {
                    open = false
                    shareStory(context, item)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.slingshot_news_copy_link)) },
                onClick = {
                    open = false
                    copyLink(context, item)
                },
            )
            if (onMuteSource != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.slingshot_news_mute_source)) },
                    onClick = {
                        open = false
                        onMuteSource()
                    },
                )
            }
            if (onMoveFolder != null) {
                folderNames.forEach { folder ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.slingshot_news_move_to_folder, folder)) },
                        onClick = {
                            open = false
                            onMoveFolder(folder)
                        },
                    )
                }
                if (currentFolder != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.slingshot_news_remove_from_folder)) },
                        onClick = {
                            open = false
                            onMoveFolder(null)
                        },
                    )
                }
                if (onNewFolder != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.slingshot_news_new_folder)) },
                        onClick = {
                            open = false
                            onNewFolder()
                        },
                    )
                }
            }
        }
    }
}

private fun shareStory(context: Context, item: NewsItem) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, item.title + "\n" + item.link)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.slingshot_news_share)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.slingshot_news_share_failed), Toast.LENGTH_SHORT).show()
    }
}

private fun copyLink(context: Context, item: NewsItem) {
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(item.title, item.link))
        Toast.makeText(context, context.getString(R.string.slingshot_news_link_copied), Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.slingshot_news_share_failed), Toast.LENGTH_SHORT).show()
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
