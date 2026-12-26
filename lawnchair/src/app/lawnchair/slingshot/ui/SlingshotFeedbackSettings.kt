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

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lawnchair.slingshot.crash.SlingshotCrashCapture
import app.lawnchair.slingshot.feedback.DebugFeedbackUploader
import app.lawnchair.slingshot.feedback.FeedbackCategory
import app.lawnchair.slingshot.feedback.FeedbackComposer
import app.lawnchair.slingshot.feedback.FeedbackDraft
import app.lawnchair.slingshot.feedback.FeedbackEnvironment
import app.lawnchair.slingshot.feedback.FeedbackFile
import app.lawnchair.slingshot.feedback.FeedbackHistory
import app.lawnchair.slingshot.feedback.FeedbackHistoryItem
import app.lawnchair.slingshot.feedback.FeedbackInput
import app.lawnchair.slingshot.feedback.FeedbackPreviewPolicy
import app.lawnchair.slingshot.feedback.FeedbackStore
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Short feedback screen. It has no server and no account. Pressing Send opens a GitHub issue
 * with the text pre-filled, or saves the text to a file when no browser can open.
 */
@Composable
fun SlingshotFeedbackPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf(FeedbackCategory.BUG.name) }
    var replyNote by rememberSaveable { mutableStateOf("") }
    var includeDevice by rememberSaveable { mutableStateOf(true) }
    var includeCrash by rememberSaveable { mutableStateOf(true) }
    var history by remember { mutableStateOf(FeedbackStore.load(context)) }
    var status by remember { mutableStateOf("") }

    val category = FeedbackCategory.fromName(categoryName)
    val crashText = remember { SlingshotCrashCapture.readCrashText(context) }
    val env = remember {
        FeedbackEnvironment(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        )
    }
    val draft = FeedbackDraft(
        message = message,
        category = category,
        replyNote = replyNote,
        includeDevice = includeDevice,
        includeCrash = includeCrash,
        crashText = crashText,
    )
    // 2.0.23: build the preview from a short crash copy and only when a form value changes.
    // Before this, every keystroke laid out the whole crash log and froze the screen.
    val preview = remember(message, categoryName, replyNote, includeDevice, includeCrash, crashText, env) {
        FeedbackComposer.preview(FeedbackPreviewPolicy.forDisplay(draft), env)
    }
    val canSend = FeedbackComposer.canSend(message)

    PreferenceLayout(
        label = stringResource(R.string.slingshot_feedback_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            Text(
                text = stringResource(R.string.slingshot_feedback_intro),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        PreferenceGroup {
            OutlinedTextField(
                value = message,
                onValueChange = { message = FeedbackInput.typeMessage(message, it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.slingshot_feedback_message_label)) },
                placeholder = { Text(stringResource(R.string.slingshot_feedback_message_hint)) },
                minLines = 4,
            )
            Text(
                text = stringResource(R.string.slingshot_feedback_category),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            FeedbackCategory.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { categoryName = option.name }
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = category == option,
                        onClick = { categoryName = option.name },
                    )
                    Text(text = categoryLabel(option), modifier = Modifier.padding(start = 4.dp))
                }
            }
            OutlinedTextField(
                value = replyNote,
                onValueChange = { replyNote = FeedbackInput.typeReplyNote(replyNote, it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.slingshot_feedback_reply_note_label)) },
                supportingText = { Text(stringResource(R.string.slingshot_feedback_reply_note_desc)) },
                singleLine = true,
            )
        }

        PreferenceGroup {
            CheckRow(
                text = stringResource(R.string.slingshot_feedback_include_device),
                checked = includeDevice,
                onCheckedChange = { includeDevice = it },
            )
            CheckRow(
                text = stringResource(R.string.slingshot_feedback_include_crash),
                checked = includeCrash,
                onCheckedChange = { includeCrash = it },
            )
            if (crashText.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.slingshot_feedback_no_crash),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
            Text(
                text = stringResource(R.string.slingshot_feedback_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_feedback_preview_heading)) {
            Text(
                text = stringResource(R.string.slingshot_feedback_preview_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = preview.ifBlank { stringResource(R.string.slingshot_feedback_preview_empty) },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        val url = FeedbackComposer.issueUrl(draft, env) ?: return@Button
                        val openedMessage = context.getString(R.string.slingshot_feedback_status_opened)
                        val uploadedMessage = context.getString(R.string.slingshot_feedback_status_uploaded)
                        val savedMessage = context.getString(R.string.slingshot_feedback_status_saved)
                        val uploadFailedMessage = context.getString(R.string.slingshot_feedback_status_upload_failed_saved)
                        val saveFailedMessage = context.getString(R.string.slingshot_feedback_status_save_failed)
                        val uploadDirect = BuildConfig.DEBUG && DebugFeedbackUploader.isEnabled(context)
                        scope.launch {
                            val savedText = FeedbackComposer.uploadText(draft, env)
                            val now = System.currentTimeMillis()
                            var accepted = false
                            if (uploadDirect) {
                                val link = withContext(Dispatchers.IO) {
                                    DebugFeedbackUploader.upload(savedText)
                                }
                                if (link != null) {
                                    history = FeedbackStore.add(
                                        context,
                                        FeedbackHistoryItem(now, category, true, link, message.trim()),
                                    )
                                    status = uploadedMessage.format(link)
                                    accepted = true
                                } else {
                                    val place = withContext(Dispatchers.IO) {
                                        FeedbackFile.save(context, savedText)
                                    }
                                    if (place != null) {
                                        history = FeedbackStore.add(
                                            context,
                                            FeedbackHistoryItem(now, category, false, place, message.trim()),
                                        )
                                        status = uploadFailedMessage.format(place)
                                    } else {
                                        status = saveFailedMessage
                                    }
                                }
                            } else {
                                val opened = runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }.isSuccess
                                if (opened) {
                                    history = FeedbackStore.add(
                                        context,
                                        FeedbackHistoryItem(now, category, true, "", message.trim()),
                                    )
                                    status = openedMessage
                                    accepted = true
                                } else {
                                    val place = withContext(Dispatchers.IO) {
                                        FeedbackFile.save(context, savedText)
                                    }
                                    if (place != null) {
                                        history = FeedbackStore.add(
                                            context,
                                            FeedbackHistoryItem(now, category, false, place, message.trim()),
                                        )
                                        status = savedMessage.format(place)
                                    } else {
                                        status = saveFailedMessage
                                    }
                                }
                            }
                            if (accepted) {
                                message = ""
                                replyNote = FeedbackInput.clearNote()
                            }
                        }
                    },
                    enabled = canSend,
                ) {
                    Text(stringResource(R.string.slingshot_feedback_send))
                }
            }
            if (status.isNotEmpty()) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        if (BuildConfig.DEBUG) {
            PreferenceGroup(heading = stringResource(R.string.slingshot_debug_section)) {
                DebugFeedbackUploadPreference()
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_feedback_history_heading)) {
            if (history.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_feedback_history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            } else {
                history.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.slingshot_feedback_history_line,
                                FeedbackHistory.dateLabel(item.timeMillis),
                                categoryLabel(item.category),
                                stringResource(
                                    if (item.sent) R.string.slingshot_feedback_history_sent
                                    else R.string.slingshot_feedback_history_not_sent,
                                ),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        if (item.message.isNotBlank()) {
                            Text(
                                text = item.message,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (item.detail.isNotBlank()) {
                            Text(
                                text = item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    TextButton(
                        onClick = {
                            FeedbackStore.clear(context)
                            history = FeedbackHistory.clear()
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_feedback_history_clear))
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = text, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun categoryLabel(category: FeedbackCategory): String = stringResource(
    when (category) {
        FeedbackCategory.BUG -> R.string.slingshot_feedback_category_bug
        FeedbackCategory.IDEA -> R.string.slingshot_feedback_category_idea
        FeedbackCategory.OTHER -> R.string.slingshot_feedback_category_other
    },
)

/** Debug builds only: same switch style as the crash upload switch. Release builds show nothing. */
@Composable
fun DebugFeedbackUploadPreference() {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DebugFeedbackUploader.isEnabled(context)) }
    SwitchPreference(
        checked = enabled,
        onCheckedChange = {
            enabled = it
            DebugFeedbackUploader.setEnabled(context, it)
        },
        label = stringResource(R.string.slingshot_feedback_debug_upload),
        description = stringResource(R.string.slingshot_feedback_debug_upload_desc),
    )
}
