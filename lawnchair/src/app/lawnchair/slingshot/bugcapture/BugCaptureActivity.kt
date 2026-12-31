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

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lawnchair.slingshot.feedback.FeedbackInput
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

/**
 * Debug-only note sheet opened after the floating bug button takes a screenshot. It shows a
 * thumbnail for each pending screenshot, lets the user remove screens, add more screens, add a
 * note, and send all kept screens in one GitHub issue.
 */
class BugCaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) {
            finish()
            return
        }
        BugCaptureUiState.sheetVisible = true
        val time = intent?.getLongExtra(EXTRA_TIME, System.currentTimeMillis()) ?: System.currentTimeMillis()
        setContent {
            LawnchairTheme {
                BugCaptureNoteSheet(
                    timeMillis = time,
                    onCancel = {
                        BugCapturePending.clear(applicationContext)
                        finish()
                    },
                    onAddAnother = {
                        BugCaptureUiState.sheetVisible = false
                        finish()
                    },
                    onSend = { note, paths ->
                        BugCapturePending.clear(applicationContext, deleteFiles = false)
                        // Save on a worker thread; finish right away so the app below is not blocked.
                        Thread {
                            runCatching {
                                DebugBugUploader.finishCapture(
                                    applicationContext,
                                    note,
                                    paths,
                                    time,
                                )
                            }
                        }.start()
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        BugCaptureUiState.sheetVisible = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TIME = "capture_time"
    }
}

@Composable
private fun BugCaptureNoteSheet(
    timeMillis: Long,
    onCancel: () -> Unit,
    onAddAnother: () -> Unit,
    onSend: (String, List<String>) -> Unit,
) {
    val context = LocalContext.current
    var paths by remember { mutableStateOf(BugCapturePending.paths(context)) }
    // The sheet closes when another screen is added, so the note lives in the pending session.
    var note by remember { mutableStateOf(BugCapturePending.note(context)) }
    val uploadReady = remember { DebugBugUploader.canUpload(context) }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.slingshot_bug_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.slingshot_bug_sheet_time, BugCapturePolicy.dateLabel(timeMillis)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
                Text(
                    text = when {
                        paths.isEmpty() -> stringResource(R.string.slingshot_bug_sheet_no_screens)
                        paths.size == 1 -> stringResource(R.string.slingshot_bug_sheet_one_screen)
                        else -> stringResource(R.string.slingshot_bug_sheet_screens_count, paths.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (paths.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        paths.forEachIndexed { index, path ->
                            ScreenshotThumb(
                                path = path,
                                index = index,
                                onRemove = {
                                    paths = BugCapturePending.remove(context, path)
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        val next = FeedbackInput.typeReplyNote(note, it)
                        note = next
                        BugCapturePending.setNote(context, next)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    label = { Text(stringResource(R.string.slingshot_bug_sheet_note_label)) },
                    minLines = 2,
                    maxLines = 4,
                )
                if (!uploadReady) {
                    Text(
                        text = stringResource(R.string.slingshot_bug_sheet_no_token),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                TextButton(
                    onClick = onAddAnother,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                ) {
                    Text(stringResource(R.string.slingshot_bug_sheet_add_another))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.slingshot_mc_cancel))
                    }
                    Button(
                        onClick = { onSend(note, paths) },
                        enabled = paths.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.slingshot_bug_sheet_send))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenshotThumb(
    path: String,
    index: Int,
    onRemove: () -> Unit,
) {
    val bitmap = remember(path) {
        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }
    Column(
        modifier = Modifier.width(104.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.slingshot_bug_sheet_thumb_desc, index + 1),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 96.dp, height = 150.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 150.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.slingshot_bug_sheet_thumb_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(
            onClick = onRemove,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(stringResource(R.string.slingshot_bug_sheet_remove))
        }
    }
}
