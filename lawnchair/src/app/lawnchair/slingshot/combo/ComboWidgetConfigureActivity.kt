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
package app.lawnchair.slingshot.combo

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.lawnchair.slingshot.extras.CardConditionButton
import app.lawnchair.slingshot.news.NewsSources
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R

/**
 * The setup screen for a combo widget: pick which cards are in the stack and the card size.
 * READ_CALENDAR is asked only when the calendar card is turned on; notification access is
 * only offered when the now playing card is on.
 */
class ComboWidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                ComboConfigScreen(
                    appWidgetId = appWidgetId,
                    onCancel = { finish() },
                    onSave = { cards, size, newsSourceId ->
                        ComboWidgetStore.setCards(this, appWidgetId, cards)
                        ComboWidgetStore.setSize(this, appWidgetId, size)
                        ComboWidgetStore.setNewsSource(this, appWidgetId, newsSourceId)
                        ComboWidgetStore.setIndex(this, appWidgetId, 0)
                        SlingshotComboWidgetProvider.updateWidget(this, appWidgetId)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun ComboConfigScreen(
    appWidgetId: Int,
    onCancel: () -> Unit,
    onSave: (Set<ComboCard>, ComboSize, String?) -> Unit,
) {
    val context = LocalContext.current
    var cards by remember { mutableStateOf(ComboWidgetStore.cards(context, appWidgetId)) }
    var size by remember { mutableStateOf(ComboWidgetStore.size(context, appWidgetId)) }
    var newsSourceId by remember {
        mutableStateOf(ComboWidgetStore.newsSourceId(context, appWidgetId) ?: NewsSources.topStories.id)
    }
    val newsSources = remember { NewsStore.enabledSources(context).ifEmpty { listOf(NewsStore.defaultSource(context)) } }
    var calendarGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var notificationAccess by remember {
        mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> calendarGranted = granted }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.slingshot_combo_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.slingshot_combo_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )

            Text(
                text = stringResource(R.string.slingshot_combo_cards_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            ComboCard.entries.forEach { card ->
                val checked = card in cards
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (checked) {
                                cards = cards - card
                            } else {
                                cards = cards + card
                                if (card == ComboCard.CALENDAR && !calendarGranted) {
                                    permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                }
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = cardLabel(card), style = MaterialTheme.typography.bodyLarge)
                    }
                    Switch(checked = checked, onCheckedChange = null)
                }
                if (checked) {
                    CardConditionButton(context, appWidgetId, card.key)
                }
            }
            if (cards.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_combo_no_cards),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (ComboCard.CALENDAR in cards) {
                Text(
                    text = stringResource(
                        if (calendarGranted) R.string.slingshot_combo_calendar_note else R.string.slingshot_combo_calendar_denied,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (ComboCard.MUSIC in cards) {
                Text(
                    text = stringResource(R.string.slingshot_combo_music_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (!notificationAccess) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
                            .contains(context.packageName)
                    }) {
                        Text(stringResource(R.string.slingshot_combo_music_button))
                    }
                }
            }
            if (ComboCard.WEATHER in cards) {
                Text(
                    text = stringResource(R.string.slingshot_combo_weather_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (ComboCard.NEWS in cards) {
                Text(
                    text = stringResource(R.string.slingshot_combo_news_source_heading),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
                Text(
                    text = stringResource(R.string.slingshot_combo_news_source_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                newsSources.forEach { source ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { newsSourceId = source.id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = newsSourceId == source.id, onClick = null)
                        Text(
                            text = source.name,
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.slingshot_combo_size_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            ComboSize.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { size = option }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == size, onClick = null)
                    Text(
                        text = sizeLabel(option),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.slingshot_combo_cancel))
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                Button(onClick = { onSave(cards, size, newsSourceId) }) {
                    Text(stringResource(R.string.slingshot_combo_save))
                }
            }
        }
    }
}

@Composable
private fun cardLabel(card: ComboCard): String = stringResource(
    when (card) {
        ComboCard.CLOCK -> R.string.slingshot_combo_card_clock
        ComboCard.WEATHER -> R.string.slingshot_combo_card_weather
        ComboCard.NEWS -> R.string.slingshot_combo_card_news
        ComboCard.CALENDAR -> R.string.slingshot_combo_card_calendar
        ComboCard.BATTERY -> R.string.slingshot_combo_card_battery
        ComboCard.MUSIC -> R.string.slingshot_combo_card_music
    },
)

@Composable
private fun sizeLabel(size: ComboSize): String = stringResource(
    when (size) {
        ComboSize.SMALL -> R.string.slingshot_combo_size_small
        ComboSize.MEDIUM -> R.string.slingshot_combo_size_medium
        ComboSize.LARGE -> R.string.slingshot_combo_size_large
    },
)
