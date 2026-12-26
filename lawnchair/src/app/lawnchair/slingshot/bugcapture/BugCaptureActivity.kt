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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lawnchair.slingshot.feedback.FeedbackInput
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.BuildConfig
import com.android.launcher3.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Debug-only small note sheet opened after the floating bug button takes a screenshot. */
class BugCaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) {
            finish()
            return
        }
        val screenshotPath = intent?.getStringExtra(EXTRA_SCREENSHOT_PATH).orEmpty()
        val time = intent?.getLongExtra(EXTRA_TIME, System.currentTimeMillis()) ?: System.currentTimeMillis()
        setContent {
            LawnchairTheme {
                BugCaptureNoteSheet(
                    screenshotPath = screenshotPath,
                    timeMillis = time,
                    onCancel = {
                        runCatching { File(screenshotPath).delete() }
                        finish()
                    },
                    onSave = { note ->
                        // Save on a worker thread; finish right away so the app below is not blocked.
                        Thread {
                            runCatching {
                                DebugBugUploader.finishCapture(
                                    applicationContext,
                                    note,
                                    screenshotPath,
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

    companion object {
        const val EXTRA_SCREENSHOT_PATH = "screenshot_path"
        const val EXTRA_TIME = "capture_time"
    }
}

@Composable
private fun BugCaptureNoteSheet(
    screenshotPath: String,
    timeMillis: Long,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    val context = LocalContext.current
    val uploadReady = remember { DebugBugUploader.canUpload(context) }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .width(320.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.slingshot_bug_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.slingshot_bug_sheet_time, BugCapturePolicy.dateLabel(timeMillis)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = FeedbackInput.typeReplyNote(note, it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.slingshot_bug_sheet_note_label)) },
                    minLines = 2,
                    maxLines = 4,
                )
                if (screenshotPath.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.slingshot_bug_sheet_screenshot_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (!uploadReady) {
                    Text(
                        text = stringResource(R.string.slingshot_bug_sheet_no_token),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                ) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.slingshot_mc_cancel))
                    }
                    Button(onClick = { onSave(note) }) {
                        Text(stringResource(R.string.slingshot_bug_sheet_save))
                    }
                }
            }
        }
    }
}
