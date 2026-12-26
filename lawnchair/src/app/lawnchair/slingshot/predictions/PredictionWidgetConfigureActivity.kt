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
package app.lawnchair.slingshot.predictions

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
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R

/** Setup screen for the Most used and Predicted apps widgets: pick the grid size. */
class PredictionWidgetConfigureActivity : ComponentActivity() {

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
        val kind = PredictionWidgets.kindFor(this, appWidgetId)
        enableEdgeToEdge()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                PredictionWidgetConfigScreen(
                    kind = kind,
                    initial = PredictionWidgetStore.grid(this, appWidgetId),
                    onCancel = { finish() },
                    onSave = { grid ->
                        PredictionWidgetStore.setGrid(this, appWidgetId, grid)
                        PredictionWidgets.updateWidget(this, appWidgetId)
                        PredictionWidgets.notifyWidgets(this)
                        app.lawnchair.usage.PredictionRuntime.onWidgetsChanged(this)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun PredictionWidgetConfigScreen(
    kind: PredictionWidgetKind,
    initial: PredictionWidgetGrid,
    onCancel: () -> Unit,
    onSave: (PredictionWidgetGrid) -> Unit,
) {
    var grid by remember { mutableStateOf(initial) }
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
                text = stringResource(
                    if (kind == PredictionWidgetKind.MOST_USED) R.string.slingshot_most_used_widget_label
                    else R.string.slingshot_predicted_widget_label,
                ),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(
                    if (kind == PredictionWidgetKind.MOST_USED) R.string.slingshot_most_used_widget_setup
                    else R.string.slingshot_predicted_widget_setup,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            Text(
                text = stringResource(R.string.slingshot_prediction_widget_grid_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            PredictionWidgetGrid.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { grid = option }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == grid, onClick = null)
                    Text(
                        text = stringResource(
                            when (option) {
                                PredictionWidgetGrid.TWO_BY_ONE -> R.string.slingshot_prediction_widget_grid_2x1
                                PredictionWidgetGrid.TWO_BY_TWO -> R.string.slingshot_prediction_widget_grid_2x2
                                PredictionWidgetGrid.FOUR_BY_TWO -> R.string.slingshot_prediction_widget_grid_4x2
                            },
                        ),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Text(
                text = stringResource(R.string.slingshot_prediction_widget_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.padding(top = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.slingshot_combo_cancel))
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                Button(onClick = { onSave(grid) }) {
                    Text(stringResource(R.string.slingshot_combo_save))
                }
            }
        }
    }
}
