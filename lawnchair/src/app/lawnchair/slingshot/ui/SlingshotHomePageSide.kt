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
package app.lawnchair.slingshot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.home.SlingshotHomePages
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import com.android.launcher3.R

/**
 * The shared side setting for the News and Messages home pages. Both settings pages use this
 * one row and the same two choices, so the wording and options always match.
 */
@Composable
fun HomePageSidePreference(
    side: String,
    onSideChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickSide by remember { mutableStateOf(false) }
    val currentLabel = stringResource(
        if (side == SlingshotHomePages.SIDE_LEFT) R.string.slingshot_page_side_left
        else R.string.slingshot_page_side_right,
    )
    ClickablePreference(
        label = stringResource(R.string.slingshot_page_side),
        subtitle = currentLabel + " · " + stringResource(R.string.slingshot_page_side_desc),
        modifier = modifier,
        onClick = { pickSide = true },
    )
    if (pickSide) {
        AlertDialog(
            onDismissRequest = { pickSide = false },
            title = { Text(stringResource(R.string.slingshot_page_side)) },
            text = {
                Column {
                    listOf(
                        SlingshotHomePages.SIDE_LEFT to R.string.slingshot_page_side_left,
                        SlingshotHomePages.SIDE_RIGHT to R.string.slingshot_page_side_right,
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickSide = false
                                    onSideChange(value)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = value == side, onClick = null)
                            Text(
                                text = stringResource(label),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickSide = false }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }
}
