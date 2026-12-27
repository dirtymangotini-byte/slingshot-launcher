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
package app.lawnchair.slingshot.extras

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.combo.ComboWidgetRenderer
import app.lawnchair.slingshot.combo.ComboWidgetStore
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.usage.UsageStore
import com.android.launcher3.R

/** Slingshot 2.0.33 optional local Now page. Everything shown is already on the phone. */
@Composable
fun NowPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val snapshot = remember {
        val usage = runCatching { UsageStore.getInstance(context).getCounts() }.getOrDefault(emptyMap())
        val predicted = usage.entries.sortedByDescending { it.value }.take(5).mapNotNull { (key, _) ->
            val component = runCatching { ComponentName.unflattenFromString(key.substringBefore('#')) }.getOrNull()
                ?: return@mapNotNull null
            val pkg = component.packageName
            val label = runCatching {
                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(pkg)
            label to pkg
        }.distinctBy { it.second }
        NowSnapshot(
            predicted = predicted,
            cards = buildList {
                runCatching { ComboWidgetRenderer.nextCalendarEvent(context) }.getOrNull()?.let {
                    add("Calendar: ${it.first}")
                }
                ComboWidgetStore.weather(context)?.let { add("Weather: ${it.tempC.toInt()}°C") }
                NewsStore.lastHeadline(context)?.let { add("News: ${it.second}") }
            },
            saved = runCatching { NewsStore.savedStories(context) }.getOrDefault(emptyList()).take(4).map { it.title },
            unread = runCatching { MessageStore.unreadCount(context) }.getOrDefault(0),
        )
    }
    LawnchairTheme {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.slingshot_now_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.slingshot_now_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )

            NowSection(stringResource(R.string.slingshot_now_predicted)) {
                if (snapshot.predicted.isEmpty()) {
                    NowEmpty(stringResource(R.string.slingshot_now_predicted_empty))
                } else {
                    snapshot.predicted.forEach { (label, pkg) ->
                        NowRow(label) {
                            runCatching {
                                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                                    ?: return@runCatching
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(launch)
                            }
                        }
                    }
                }
            }

            NowSection(stringResource(R.string.slingshot_now_cards)) {
                if (snapshot.cards.isEmpty()) {
                    NowEmpty(stringResource(R.string.slingshot_now_cards_empty))
                } else {
                    snapshot.cards.forEach { NowRow(it) {} }
                }
            }

            NowSection(stringResource(R.string.slingshot_now_saved)) {
                if (snapshot.saved.isEmpty()) {
                    NowEmpty(stringResource(R.string.slingshot_now_saved_empty))
                } else {
                    snapshot.saved.forEach { NowRow(it) {} }
                }
            }

            NowSection(stringResource(R.string.slingshot_now_messages)) {
                if (snapshot.unread <= 0) {
                    NowEmpty(stringResource(R.string.slingshot_now_messages_empty))
                } else {
                    NowRow(stringResource(R.string.slingshot_now_unread, snapshot.unread)) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(
                                        android.net.Uri.parse("slingshot://message-centre"),
                                        "vnd.android.cursor.item/vnd.slingshot.message",
                                    )
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

private data class NowSnapshot(
    val predicted: List<Pair<String, String>>,
    val cards: List<String>,
    val saved: List<String>,
    val unread: Int,
)

@Composable
private fun NowSection(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) { content() }
    }
}

@Composable
private fun NowRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun NowEmpty(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
