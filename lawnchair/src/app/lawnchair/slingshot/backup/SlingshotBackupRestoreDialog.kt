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
package app.lawnchair.slingshot.backup

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.backup.BackupPreview
import app.lawnchair.backup.ui.BackupPreviewSection
import com.android.launcher3.R
import kotlinx.coroutines.launch

/**
 * Shows the contents of a chosen `.slingshotbackup` file and what restore will replace, and only
 * then lets the person restore it. Call it with the picked URI and clear the URI in [onDismiss].
 */
@Composable
fun SlingshotBackupRestoreDialog(
    uri: Uri?,
    onDismiss: () -> Unit,
    onRestored: (Boolean) -> Unit,
) {
    if (uri == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember(uri) { mutableStateOf<BackupPreview?>(null) }
    var loading by remember(uri) { mutableStateOf(true) }
    var failed by remember(uri) { mutableStateOf(false) }
    var restoring by remember(uri) { mutableStateOf(false) }
    var restoreInPlace by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val result = SlingshotBackup.preview(context, uri)
        preview = result.getOrNull()
        failed = result.isFailure
        loading = false
    }

    AlertDialog(
        onDismissRequest = { if (!restoring) onDismiss() },
        title = { Text(text = stringResource(R.string.slingshot_backup_preview_title)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(top = 4.dp),
            ) {
                when {
                    loading -> Text(text = stringResource(R.string.slingshot_backup_preview_loading))
                    failed -> Text(
                        text = stringResource(R.string.slingshot_backup_preview_failed),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> {
                        BackupPreviewSection(
                            preview = preview,
                            includeLayout = true,
                            includeWallpaper = preview?.hasWallpaper == true,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = !restoring) { restoreInPlace = !restoreInPlace }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Checkbox(
                                checked = restoreInPlace,
                                onCheckedChange = { restoreInPlace = it },
                                enabled = !restoring,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.slingshot_restore_in_place),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Text(
                            text = stringResource(R.string.slingshot_backup_preview_later),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !loading && !failed && !restoring,
                onClick = {
                    restoring = true
                    scope.launch {
                        val ok = SlingshotBackup.restore(context, uri, restoreInPlace).isSuccess
                        restoring = false
                        onRestored(ok)
                    }
                },
            ) {
                Text(
                    text = if (restoring) {
                        stringResource(R.string.slingshot_backup_preview_restoring)
                    } else {
                        stringResource(R.string.slingshot_backup_preview_restore)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !restoring) {
                Text(text = stringResource(R.string.slingshot_backup_preview_cancel))
            }
        },
    )
}
