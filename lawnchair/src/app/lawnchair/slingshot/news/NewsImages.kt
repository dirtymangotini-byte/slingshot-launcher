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
import android.graphics.BitmapFactory
import android.util.Log
import com.android.launcher3.R
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure naming rules for the news image cache. One file per image address, named by a short
 * stable hash plus the likely extension. No Android types, so the JVM tests can cover it.
 */
object NewsImageCache {
    const val DIR_NAME = "news_images"
    const val MAX_BYTES = 6 * 1024 * 1024

    fun key(url: String): String {
        var hash = 0x811c9dc5.toInt()
        for (ch in url.trim()) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return Integer.toHexString(hash)
    }

    fun extensionFor(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".png") -> ".png"
            path.endsWith(".webp") -> ".webp"
            path.endsWith(".gif") -> ".gif"
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> ".jpg"
            else -> ".img"
        }
    }

    fun fileName(url: String): String = key(url) + extensionFor(url)

    fun isHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }
}

/**
 * Small on-phone cache for news story images. Images download only when a story is shown or
 * opened, stay in the app's files folder, and are read from that file offline.
 */
object NewsImageStore {
    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 9_000
    private const val MAX_REDIRECTS = 4
    private const val TAG = "SlingshotNews"
    // A normal phone browser identity. Some image CDNs (BBC, Guardian) send a block page to
    // an unknown app user agent.
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 17; SM-S918B) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, NewsImageCache.DIR_NAME).apply { mkdirs() }

    fun cachedFile(context: Context, url: String): File? {
        if (url.isBlank()) return null
        val file = File(cacheDir(context), NewsImageCache.fileName(url))
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    /** Returns a local image file: the saved copy first, else a fresh download. Null on failure. */
    fun load(context: Context, url: String, force: Boolean = false): File? {
        if (!NewsImageCache.isHttpUrl(url)) return null
        val saved = cachedFile(context, url)
        if (saved != null && !force) return saved
        return try {
            val bytes = downloadBytes(url) ?: return saved
            val file = File(cacheDir(context), NewsImageCache.fileName(url))
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeBytes(bytes)
            if (temp.renameTo(file)) file else {
                temp.delete()
                saved
            }
        } catch (_: Exception) {
            saved
        }
    }

    private fun downloadBytes(url: String): ByteArray? {
        var current = url
        var hop = 0
        while (hop <= MAX_REDIRECTS) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                // Follow redirects by hand so 307/308 and cross-host redirects work too.
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-GB,en;q=0.9")
            }
            try {
                conn.connect()
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank() || hop == MAX_REDIRECTS) {
                        Log.w(TAG, "Image redirect failed ($code) for $current")
                        return null
                    }
                    current = URL(URL(current), location).toString()
                    hop++
                    continue
                }
                if (code !in 200..299) {
                    Log.w(TAG, "Image HTTP $code for $current")
                    return null
                }
                val type = conn.contentType.orEmpty().lowercase()
                if (type.startsWith("text/") || type.contains("html") || type.contains("json")) {
                    Log.w(TAG, "Image address returned $type for $current")
                    return null
                }
                val out = java.io.ByteArrayOutputStream()
                conn.inputStream.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > NewsImageCache.MAX_BYTES) {
                            Log.w(TAG, "Image larger than ${NewsImageCache.MAX_BYTES} bytes for $current")
                            return null
                        }
                        out.write(buffer, 0, read)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return null
                if (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) == null) {
                    Log.w(TAG, "Image could not be decoded for $current")
                    return null
                }
                return bytes
            } catch (e: Exception) {
                Log.w(TAG, "Image failed (${e.javaClass.simpleName}) for $current")
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    fun clear(context: Context) {
        runCatching { cacheDir(context).listFiles()?.forEach { it.delete() } }
    }

    fun summary(context: Context): Pair<Int, Long> {
        val files = cacheDir(context).listFiles()?.filter { it.isFile && it.name != ".tmp" } ?: emptyList()
        return files.size to files.sumOf { it.length() }
    }

    fun describeError(t: Throwable): String = when (t) {
        is SocketTimeoutException -> "slow"
        is UnknownHostException, is ConnectException, is NoRouteToHostException -> "offline"
        else -> "error"
    }
}

/**
 * Shows a story image from the on-phone cache. Shows a plain placeholder when there is no image
 * or the image could not be loaded (for example offline before it was saved).
 */
@Composable
fun NewsImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    corner: Dp = 12.dp,
) {
    val context = LocalContext.current
    var file by remember(url) { mutableStateOf<File?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        failed = false
        file = if (url.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { NewsImageStore.load(context, url) }
        }
    }
    Box(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val image = file
        if (image != null && !failed) {
            AsyncImage(
                model = image,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = stringResource(R.string.slingshot_news_no_image),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
