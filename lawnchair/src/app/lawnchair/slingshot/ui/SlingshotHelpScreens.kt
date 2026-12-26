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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.help.HelpRow
import app.lawnchair.slingshot.help.NovaHelpContent
import app.lawnchair.slingshot.help.OemGestureContent
import app.lawnchair.slingshot.help.SimpleMode
import app.lawnchair.slingshot.help.YourDataContent
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R

@Composable
private fun HelpParagraph(
    title: String?,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = if (title.isNullOrBlank()) 0.dp else 3.dp),
        )
    }
}

@Composable
private fun HelpRowItem(row: HelpRow) {
    HelpParagraph(title = stringResource(row.title), body = stringResource(row.body))
}

/** Simple mode switch screen. Turning it on hides advanced rows across Slingshot settings. */
@Composable
fun SlingshotSimpleModePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(SimpleMode.isEnabled(context)) }
    PreferenceLayout(
        label = stringResource(R.string.slingshot_simple_mode),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_simple_mode_group),
            description = stringResource(R.string.slingshot_simple_mode_screen_desc),
        ) {
            SwitchPreference(
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    SimpleMode.setEnabled(context, it)
                },
                label = stringResource(R.string.slingshot_simple_mode_label),
                description = stringResource(R.string.slingshot_simple_mode_desc),
            )
        }
    }
}

/** Plain words about Nova import: what imports, what does not, what to set by hand. */
@Composable
fun SlingshotNovaHelpPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_switching_nova),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            HelpParagraph(title = null, body = stringResource(NovaHelpContent.intro))
        }
        PreferenceGroup(heading = stringResource(NovaHelpContent.headings[0])) {
            NovaHelpContent.imports.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(NovaHelpContent.headings[1])) {
            NovaHelpContent.doesNotImport.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(NovaHelpContent.headings[2])) {
            NovaHelpContent.manual.forEach { line ->
                HelpParagraph(title = null, body = "• " + stringResource(line))
            }
        }
    }
}

/** One screen for every permission and feature, what each touches, and what stays on the phone. */
@Composable
fun SlingshotYourDataPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_your_data),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            HelpParagraph(title = null, body = stringResource(YourDataContent.intro))
            Text(
                text = stringResource(YourDataContent.statement),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        PreferenceGroup(heading = stringResource(YourDataContent.headings[0])) {
            HelpRowItem(YourDataContent.network)
        }
        PreferenceGroup(heading = stringResource(YourDataContent.headings[1])) {
            YourDataContent.permissions.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(YourDataContent.headings[2])) {
            YourDataContent.onPhone.forEach { line ->
                HelpParagraph(title = null, body = "• " + stringResource(line))
            }
            HelpRowItem(YourDataContent.services)
        }
    }
}

/** Known gesture limits for Samsung, OnePlus and Xiaomi third-party launchers. */
@Composable
fun SlingshotOemGesturesPreference(modifier: Modifier = Modifier) {
    PreferenceLayout(
        label = stringResource(R.string.slingshot_oem_gestures),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            HelpParagraph(title = null, body = stringResource(OemGestureContent.intro))
        }
        PreferenceGroup(heading = stringResource(OemGestureContent.headings[0])) {
            OemGestureContent.samsung.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(OemGestureContent.headings[1])) {
            OemGestureContent.oneplus.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(OemGestureContent.headings[2])) {
            OemGestureContent.xiaomi.forEach { HelpRowItem(it) }
        }
        PreferenceGroup(heading = stringResource(OemGestureContent.headings[3])) {
            HelpParagraph(title = null, body = stringResource(OemGestureContent.general))
        }
    }
}
