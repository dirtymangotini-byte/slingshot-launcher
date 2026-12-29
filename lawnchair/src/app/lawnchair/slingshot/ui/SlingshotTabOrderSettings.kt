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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.slingshot.categories.DrawerTabOrder
import app.lawnchair.slingshot.categories.DrawerTabOrderStore
import app.lawnchair.slingshot.categories.DrawerTabStore
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R

/**
 * 2.0.39: one shared order for the drawer tab row. Personal, Work, All apps, the categories and
 * the app group tabs sit in the same list. Drag the tabs in the drawer or use Up and Down here.
 * Reset brings back the default order.
 */
@Composable
fun SlingshotTabOrderPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val order = remember(version) { DrawerTabOrderStore.order(context) }
    val labels = remember(version) { AppCategoryStore.labels(context) }
    val tabs = remember(version) { DrawerTabStore.tabs(context) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_tab_order_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_tab_order_title),
            description = stringResource(R.string.slingshot_tab_order_desc),
        ) {
            order.forEachIndexed { index, id ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = DrawerTabOrder.label(context, id, labels, tabs),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (index > 0) {
                        TextButton(onClick = {
                            DrawerTabOrderStore.moveTab(context, id, -1)
                            version++
                        }) {
                            Text(stringResource(R.string.slingshot_categories_move_up))
                        }
                    }
                    if (index < order.size - 1) {
                        TextButton(onClick = {
                            DrawerTabOrderStore.moveTab(context, id, 1)
                            version++
                        }) {
                            Text(stringResource(R.string.slingshot_categories_move_down))
                        }
                    }
                }
            }
        }
        PreferenceGroup {
            Column {
                ClickablePreference(
                    label = stringResource(R.string.slingshot_tab_order_reset),
                    subtitle = stringResource(R.string.slingshot_tab_order_reset_desc),
                    onClick = {
                        DrawerTabOrderStore.resetOrder(context)
                        version++
                    },
                )
            }
        }
    }
}
