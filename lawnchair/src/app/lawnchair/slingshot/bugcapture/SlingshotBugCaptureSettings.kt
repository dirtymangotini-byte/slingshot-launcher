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
package app.lawnchair.slingshot.bugcapture

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

private fun bugButtonEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    val component = ComponentName(context, DebugBugAccessibilityService::class.java)
    return enabled.split(':').any {
        it.equals(component.flattenToString(), ignoreCase = true) ||
            it.equals(component.flattenToShortString(), ignoreCase = true)
    }
}

/** Debug builds only: floating bug button control and the saved capture list. */
@Composable
fun SlingshotBugCapturesPreference(modifier: Modifier = Modifier) {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    val enabled = remember(tick) { bugButtonEnabled(context) }
    val items = remember(tick) { BugCaptureStore.items(context) }
    var tokenSaved by remember { mutableStateOf(BugCaptureTokenStore.hasToken(context)) }
    var tokenInput by remember { mutableStateOf("") }
    val canUpload = remember(tokenSaved) { DebugBugUploader.canUpload(context) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_bug_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_bug_token_heading)) {
            Text(
                text = stringResource(R.string.slingshot_bug_token_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (tokenSaved) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.slingshot_bug_token_saved,
                            BugCapturePolicy.maskedToken(true),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        BugCaptureTokenStore.clear(context)
                        tokenInput = ""
                        tokenSaved = false
                        status = context.getString(R.string.slingshot_bug_token_cleared)
                    }) { Text(stringResource(R.string.slingshot_bug_token_clear)) }
                }
            } else {
                Text(
                    text = stringResource(R.string.slingshot_bug_no_token),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.slingshot_bug_token_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = {
                        if (tokenInput.isNotBlank()) {
                            BugCaptureTokenStore.save(context, tokenInput)
                            tokenInput = ""
                            tokenSaved = true
                            status = context.getString(R.string.slingshot_bug_token_save_status)
                        }
                    }) { Text(stringResource(R.string.slingshot_bug_token_save)) }
                }
            }
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_bug_float_heading)) {
            ClickablePreference(
                label = stringResource(R.string.slingshot_bug_float_enable),
                subtitle = stringResource(
                    if (enabled) R.string.slingshot_bug_float_on else R.string.slingshot_bug_float_off,
                ),
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                },
            )
            Text(
                text = stringResource(
                    if (canUpload) R.string.slingshot_bug_upload_on_multi
                    else R.string.slingshot_bug_upload_off,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_bug_list_heading)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    val place = BugCaptureFile.saveDownloads(
                        context,
                        BugCapturePolicy.exportText(items),
                    )
                    status = if (place != null) {
                        context.getString(R.string.slingshot_bug_exported, place)
                    } else {
                        context.getString(R.string.slingshot_bug_export_failed)
                    }
                }) { Text(stringResource(R.string.slingshot_bug_export)) }
                TextButton(onClick = {
                    BugCaptureStore.clear(context)
                    status = context.getString(R.string.slingshot_bug_cleared)
                    tick++
                }) { Text(stringResource(R.string.slingshot_bug_clear)) }
            }
            if (status.isNotEmpty()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (items.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_bug_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = BugCapturePolicy.dateLabel(item.timeMillis),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (item.note.isNotBlank()) {
                        Text(text = item.note, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (item.screenshotPaths.size > 1) {
                        Text(
                            text = stringResource(
                                R.string.slingshot_bug_multi_screens,
                                item.screenshotPaths.size,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = item.device + " · " + item.appVersion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (item.uploaded) {
                            stringResource(R.string.slingshot_bug_sent, item.issueUrl)
                        } else {
                            stringResource(R.string.slingshot_bug_kept_local)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
