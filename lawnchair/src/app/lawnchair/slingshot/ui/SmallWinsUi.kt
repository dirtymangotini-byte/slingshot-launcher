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

import android.app.TimePickerDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.settings.DarkSchedule
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.slingshot.settings.SmallWinsValues
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import com.android.launcher3.R

/** 2.0.13: dark theme schedule row with Follow system / Time window and two time pickers. */
@Composable
fun DarkThemeSchedulePreference() {
    val context = LocalContext.current
    var values by remember { mutableStateOf(SmallWinsSettings.values(context)) }
    var open by remember { mutableStateOf(false) }
    val summary = if (values.darkScheduleEnabled) {
        stringResource(
            R.string.slingshot_dark_schedule_summary,
            DarkSchedule.format(values.darkScheduleStartMinute),
            DarkSchedule.format(values.darkScheduleEndMinute),
        )
    } else {
        stringResource(R.string.slingshot_dark_schedule_follow_system)
    }
    ClickablePreference(
        label = stringResource(R.string.slingshot_dark_schedule_title),
        subtitle = summary,
        onClick = { open = true },
    )

    if (open) {
        var pickStart by remember { mutableStateOf(false) }
        var pickEnd by remember { mutableStateOf(false) }
        fun save(next: SmallWinsValues) {
            values = next
            SmallWinsSettings.setValues(context, next)
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.slingshot_dark_schedule_title)) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { save(values.copy(darkScheduleEnabled = false)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = !values.darkScheduleEnabled,
                            onClick = { save(values.copy(darkScheduleEnabled = false)) },
                        )
                        Text(
                            text = stringResource(R.string.slingshot_dark_schedule_follow_system),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { save(values.copy(darkScheduleEnabled = true)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = values.darkScheduleEnabled,
                            onClick = { save(values.copy(darkScheduleEnabled = true)) },
                        )
                        Text(
                            text = stringResource(R.string.slingshot_dark_schedule_window),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_dark_schedule_start),
                        subtitle = DarkSchedule.format(values.darkScheduleStartMinute),
                        onClick = { pickStart = true },
                    )
                    ClickablePreference(
                        label = stringResource(R.string.slingshot_dark_schedule_end),
                        subtitle = DarkSchedule.format(values.darkScheduleEndMinute),
                        onClick = { pickEnd = true },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.slingshot_dark_schedule_done))
                }
            },
        )
        if (pickStart) {
            val start = values.darkScheduleStartMinute
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    save(
                        values.copy(
                            darkScheduleEnabled = true,
                            darkScheduleStartMinute = DarkSchedule.minuteOfDay(hour, minute),
                        ),
                    )
                    pickStart = false
                },
                start / 60,
                start % 60,
                true,
            ).apply {
                setOnCancelListener { pickStart = false }
                show()
            }
        }
        if (pickEnd) {
            val end = values.darkScheduleEndMinute
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    save(
                        values.copy(
                            darkScheduleEnabled = true,
                            darkScheduleEndMinute = DarkSchedule.minuteOfDay(hour, minute),
                        ),
                    )
                    pickEnd = false
                },
                end / 60,
                end % 60,
                true,
            ).apply {
                setOnCancelListener { pickEnd = false }
                show()
            }
        }
    }
}
