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

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.TypedValue
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.android.launcher3.R
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun pageErrorReason(t: Throwable): String = when (t) {
    is SocketTimeoutException -> "The page took too long to answer."
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> "No internet connection."
    is BrokenFeedException -> "Could not load the page (${t.message ?: "error"})."
    else -> "Could not load the page."
}

private fun openBrowser(context: Context, link: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
        )
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.slingshot_news_open_browser_failed), Toast.LENGTH_SHORT).show()
    }
}

/**
 * In-panel article view. The normal view uses a WebView with JavaScript off, third-party
 * cookies off and no tracker or ad code run by Slingshot. Reader mode uses the local extraction.
 * A saved story keeps its last good extract on the phone so it opens without a connection.
 */
@Composable
fun ArticleScreen(
    item: NewsItem,
    onExtract: (ReaderArticle) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(ArticleLoadState()) }
    var retryToken by remember { mutableIntStateOf(0) }
    var html by remember { mutableStateOf<String?>(null) }
    var article by remember { mutableStateOf<ReaderArticle?>(null) }
    var readerMode by remember { mutableStateOf(false) }
    var needsJavaScript by remember { mutableStateOf(false) }
    var summaryOnly by remember { mutableStateOf(false) }
    var readerMessage by remember { mutableStateOf<String?>(null) }
    var fontSize by remember { mutableStateOf(NewsStore.readerFontSize(context)) }
    var webLoading by remember { mutableStateOf(true) }
    var webProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(item.link, retryToken) {
        state = ArticleStates.loading(state)
        readerMessage = null
        summaryOnly = false
        val cached = NewsStore.savedArticleText(context, item.link)
        // Full story content from the feed is a native fallback that needs no page scripts.
        val feedArticle = withContext(Dispatchers.Default) {
            ArticleReader.extractFeedContent(item.contentHtml, item.link)
        }
        // If the page and the feed content both fail, show the feed summary as a plain page
        // instead of an empty message. Open in browser stays available in the top bar.
        val summaryArticle = item.summary.trim().takeIf { it.isNotBlank() }?.let { summary ->
            ReaderArticle(
                title = item.title,
                blocks = listOf(ReaderBlock(kind = ReaderBlock.PARAGRAPH, text = summary)),
            )
        }
        val summaryMessage = context.getString(R.string.slingshot_news_full_text_unavailable)
        try {
            val page = withContext(Dispatchers.IO) { NewsStore.downloadPage(item.link) }
            val extracted = withContext(Dispatchers.Default) { ArticleReader.extract(page, item.link) }
            html = page
            val realArticle = extracted ?: feedArticle
            summaryOnly = realArticle == null && summaryArticle != null
            val chosen = realArticle ?: summaryArticle
            article = chosen
            needsJavaScript = chosen == null && ArticleReader.pageHasLittleText(page)
            if (chosen != null) {
                // Show the extracted article text first: it needs no page scripts.
                readerMode = true
                if (summaryOnly) {
                    readerMessage = summaryMessage
                } else {
                    NewsStore.saveArticleText(context, item.link, chosen)
                    onExtract(chosen)
                    if (cached == null || cached != chosen) {
                        // A fresh good extract replaces the old saved copy for saved stories.
                        NewsStore.saveArticleText(context, item.link, chosen)
                    }
                }
            } else {
                readerMode = false
            }
            state = ArticleStates.loaded(state.retryCount)
        } catch (t: Throwable) {
            val reason = pageErrorReason(t)
            val realArticle = cached ?: feedArticle
            summaryOnly = realArticle == null && summaryArticle != null
            val offline = realArticle ?: summaryArticle
            if (offline != null) {
                article = offline
                readerMode = true
                if (summaryOnly) readerMessage = summaryMessage
                state = ArticleStates.failed(reason, state.retryCount, fromSavedCopy = true)
            } else {
                article = null
                state = ArticleStates.failed(reason, state.retryCount)
            }
        }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Title, source and back button: back returns to the same feed scroll position.
            Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.slingshot_news_article_back))
                    }
                    Text(
                        text = item.source.ifBlank { stringResource(R.string.slingshot_news_title) },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { openBrowser(context, item.link) }) {
                        Text(stringResource(R.string.slingshot_news_open_in_browser))
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // Reader toggle and font size, shown when there is article text to read.
            val canShowControls = article != null
            if (canShowControls) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = {
                        readerMode = !readerMode
                        readerMessage = null
                    }) {
                        Text(
                            stringResource(
                                if (readerMode) R.string.slingshot_news_normal_view else R.string.slingshot_news_reader_mode,
                            ),
                        )
                    }
                    if (readerMode) {
                        Spacer(Modifier.weight(1f))
                        ReaderFontSize.entries.forEach { size ->
                            val selected = size == fontSize
                            TextButton(onClick = {
                                fontSize = size
                                NewsStore.setReaderFontSize(context, size)
                            }) {
                                Text(
                                    text = stringResource(
                                        when (size) {
                                            ReaderFontSize.SMALL -> R.string.slingshot_news_font_small
                                            ReaderFontSize.NORMAL -> R.string.slingshot_news_font_normal
                                            ReaderFontSize.LARGE -> R.string.slingshot_news_font_large
                                        },
                                    ),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            readerMessage?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when {
                    state.status == ArticleLoadStatus.LOADING && article == null -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.slingshot_news_article_loading))
                        }
                    }
                    state.status == ArticleLoadStatus.FAILED && article == null -> {
                        ArticleMessage(
                            message = stringResource(
                                R.string.slingshot_news_article_failed,
                                state.error ?: stringResource(R.string.slingshot_news_err_unknown),
                            ),
                            onRetry = { retryToken++ },
                            onBrowser = { openBrowser(context, item.link) },
                        )
                    }
                    state.status == ArticleLoadStatus.LOADED && article == null -> {
                        ArticleMessage(
                            message = stringResource(R.string.slingshot_news_full_text_unavailable),
                            onRetry = { retryToken++ },
                            onBrowser = { openBrowser(context, item.link) },
                        )
                    }
                    readerMode && article != null -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (state.status == ArticleLoadStatus.FAILED) {
                                SavedCopyBanner(
                                    reason = state.error ?: stringResource(R.string.slingshot_news_err_unknown),
                                    onRetry = { retryToken++ },
                                    onBrowser = { openBrowser(context, item.link) },
                                )
                            } else if (state.status == ArticleLoadStatus.LOADING) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            ReaderArticleView(
                                item = item,
                                article = article ?: ReaderArticle(),
                                fontSize = fontSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    state.status == ArticleLoadStatus.LOADED && article != null && !readerMode && html != null -> {
                        NormalArticleWebView(
                            link = item.link,
                            loading = webLoading,
                            progress = webProgress,
                            onLoading = { webLoading = it },
                            onProgress = { webProgress = it },
                        )
                    }
                    state.status == ArticleLoadStatus.LOADING && article != null -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        ReaderArticleView(
                            item = item,
                            article = article ?: ReaderArticle(),
                            fontSize = fontSize,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        if (state.status == ArticleLoadStatus.FAILED) {
                            ArticleMessage(
                                message = stringResource(
                                    R.string.slingshot_news_article_failed,
                                    state.error ?: stringResource(R.string.slingshot_news_err_unknown),
                                ),
                                onRetry = { retryToken++ },
                                onBrowser = { openBrowser(context, item.link) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleMessage(message: String, onRetry: () -> Unit, onBrowser: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(12.dp))
        Row {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.slingshot_news_try_again))
            }
            TextButton(onClick = onBrowser) {
                Text(stringResource(R.string.slingshot_news_open_in_browser))
            }
        }
    }
}

@Composable
private fun SavedCopyBanner(reason: String, onRetry: () -> Unit, onBrowser: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.slingshot_news_saved_copy_reason, reason),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        Row {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.slingshot_news_try_again))
            }
            TextButton(onClick = onBrowser) {
                Text(stringResource(R.string.slingshot_news_open_in_browser))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun NormalArticleWebView(
    link: String,
    loading: Boolean,
    progress: Float,
    onLoading: (Boolean) -> Unit,
    onProgress: (Float) -> Unit,
) {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.loadsImagesAutomatically = true
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            // Third-party cookies stay off. JavaScript is off, so page scripts cannot run.
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = object : WebChromeClient() {
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    onLoading(true)
                    onProgress(0f)
                }


                override fun onPageFinished(view: WebView?, url: String?) {
                    onLoading(false)
                    onProgress(1f)
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) onLoading(false)
                }
            }
            loadUrl(link)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
        if (loading) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun ReaderArticleView(
    item: NewsItem,
    article: ReaderArticle,
    fontSize: ReaderFontSize,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // The story image, from the on-phone cache, with a placeholder when there is none.
        NewsImage(
            url = item.imageUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 220.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = item.title.ifBlank { article.title },
            fontSize = fontSize.titleSp.sp,
            lineHeight = (fontSize.titleSp * 1.25f).sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val meta = listOf(
            item.source,
            article.byline,
            article.date.take(10),
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        article.blocks.forEach { block ->
            when (block.kind) {
                ReaderBlock.HEADING -> {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = block.text,
                        fontSize = (fontSize.bodySp + 3f).sp,
                        lineHeight = (fontSize.lineHeightSp + 3f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                ReaderBlock.IMAGE -> {
                    Spacer(Modifier.height(10.dp))
                    NewsImage(
                        url = block.url,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 320.dp),
                    )
                }
                else -> {
                    Text(
                        text = block.text,
                        fontSize = fontSize.bodySp.sp,
                        lineHeight = fontSize.lineHeightSp.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
