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
package app.lawnchair.slingshot.integrations.livecards

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.extras.CardConditionButton
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R

/** Chooses which cards a Live cards panel shows. All three integrations stay off until enabled. */
class LiveCardsConfigureActivity : ComponentActivity() {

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
                LiveCardsConfigScreen(
                    appWidgetId = appWidgetId,
                    onCancel = { finish() },
                    onSave = { cards ->
                        LiveCardsStore.setCards(this, appWidgetId, cards)
                        LiveCardsStore.setIndex(this, appWidgetId, 0)
                        SlingshotLiveCardsWidgetProvider.updateWidget(this, appWidgetId)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveCardsConfigScreen(
    appWidgetId: Int,
    onCancel: () -> Unit,
    onSave: (Set<LiveCard>) -> Unit,
) {
    val context = LocalContext.current
    var cards by remember { mutableStateOf(LiveCardsStore.cards(context, appWidgetId)) }
    val compact = remember { mutableStateOf(false) } // keeps recomposition stable for switches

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
                text = stringResource(R.string.slingshot_live_cards_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.slingshot_live_cards_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            Text(
                text = stringResource(R.string.slingshot_live_cards_cards_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            LiveCard.entries.forEach { card ->
                val checked = card in cards
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cards = if (checked) cards - card else cards + card }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = liveCardLabel(card), style = MaterialTheme.typography.bodyLarge)
                        if (card == LiveCard.MESSAGES && !IntegrationPrefs.messagesEnabled(context)) {
                            Text(
                                text = stringResource(R.string.slingshot_live_cards_messages_off_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (card == LiveCard.HOME && !IntegrationPrefs.smartHomeEnabled(context)) {
                            Text(
                                text = stringResource(R.string.slingshot_live_cards_home_off_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(checked = checked, onCheckedChange = null)
                }
                if (checked) {
                    CardConditionButton(context, appWidgetId, card.key)
                }
            }
            if (cards.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_live_cards_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (!IntegrationPrefs.liveCardsEnabled(context)) {
                Text(
                    text = stringResource(R.string.slingshot_live_cards_off_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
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
                Button(onClick = { onSave(cards) }) {
                    Text(stringResource(R.string.slingshot_combo_save))
                }
            }
        }
    }
}

@Composable
private fun liveCardLabel(card: LiveCard): String = stringResource(
    when (card) {
        LiveCard.MESSAGES -> R.string.slingshot_messages_card_title
        LiveCard.HOME -> R.string.slingshot_smarthome_title
        LiveCard.MEDIA -> R.string.slingshot_combo_card_music
        LiveCard.CALENDAR -> R.string.slingshot_combo_card_calendar
        LiveCard.BATTERY -> R.string.slingshot_combo_card_battery
        LiveCard.ALARM -> R.string.slingshot_live_alarm_title
    },
)
