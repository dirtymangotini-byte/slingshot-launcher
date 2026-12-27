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

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.usage.AutomationRules
import com.android.launcher3.R

/** "When: Always / rule" row for a Combo or Live card. Uses the existing local rule builder. */
@Composable
fun CardConditionButton(
    context: Context,
    widgetId: Int,
    cardKey: String,
    modifier: Modifier = Modifier,
) {
    val rules = CardConditions.availableRules(context)
    if (rules.isEmpty()) return
    var tick by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf(false) }
    val currentId = remember(tick, cardKey) { CardConditions.ruleId(context, widgetId, cardKey) }
    val current = remember(tick, currentId) { rules.firstOrNull { it.id == currentId } }
    val describe: (app.lawnchair.usage.AutomationRule) -> String = { rule ->
        AutomationRules.describeRule(rule) { key -> key.substringAfterLast('/').substringBefore('#') }
    }
    val label = if (current == null) {
        stringResource(R.string.slingshot_card_when_always)
    } else {
        stringResource(R.string.slingshot_card_when_value, describe(current))
    }
    TextButton(
        onClick = { open = true },
        modifier = modifier.padding(start = 0.dp, bottom = 4.dp),
    ) {
        Text(text = label)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.slingshot_card_when_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.slingshot_card_when_always),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                CardConditions.setRuleId(context, widgetId, cardKey, 0L)
                                tick++
                                open = false
                            }
                            .padding(vertical = 10.dp),
                    )
                    rules.forEach { rule ->
                        Text(
                            text = describe(rule),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    CardConditions.setRuleId(context, widgetId, cardKey, rule.id)
                                    tick++
                                    open = false
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.slingshot_card_when_cancel))
                }
            },
        )
    }
}
