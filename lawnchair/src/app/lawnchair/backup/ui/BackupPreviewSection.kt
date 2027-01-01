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
package app.lawnchair.backup.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lawnchair.backup.BackupPreview
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R

/**
 * Plain preview shown before a restore: what the file contains, and what on the phone will be
 * replaced. Unknown counts say so instead of showing zero. Shared by the `.lawnchairbackup`
 * restore screen and the `.slingshotbackup` restore dialog.
 */
@Composable
fun BackupPreviewSection(
    preview: BackupPreview?,
    includeLayout: Boolean,
    includeWallpaper: Boolean,
    modifier: Modifier = Modifier,
) {
    val unknown = stringResource(R.string.slingshot_backup_preview_unknown)
    PreferenceGroup(
        modifier = modifier,
        heading = stringResource(R.string.slingshot_backup_preview_contents),
    ) {
        preview?.appVersion?.let { version ->
            PreviewInfoRow(
                label = stringResource(R.string.slingshot_backup_preview_title),
                value = version,
            )
        }
        if (includeLayout) {
            PreviewCountRow(R.string.slingshot_backup_preview_pages, preview?.pages, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_items, preview?.homeItems, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_folders, preview?.folders, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_icon_groups, preview?.iconGroups, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_widget_stacks, preview?.widgetStacks, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_stack_pages, preview?.stackPages, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_shortcuts, preview?.shortcuts, unknown)
            PreviewCountRow(R.string.slingshot_backup_preview_free_placed, preview?.freePlaced, unknown)
            PreviewCountRow(
                R.string.slingshot_backup_preview_prediction_rules,
                preview?.predictionRules,
                unknown,
            )
            PreviewCountRow(
                R.string.slingshot_backup_preview_drawer_groups,
                preview?.drawerGroups,
                unknown,
            )
            PreviewCountRow(R.string.slingshot_backup_preview_settings_files, preview?.settingsFiles, unknown)
        }
        if (includeWallpaper) {
            PreviewInfoRow(
                label = stringResource(R.string.slingshot_backup_preview_wallpaper),
                value = if (preview?.hasWallpaper == true) {
                    stringResource(R.string.slingshot_backup_preview_included)
                } else {
                    stringResource(R.string.slingshot_backup_preview_not_included)
                },
            )
        }
        if (includeLayout) {
            PreviewInfoRow(
                label = stringResource(R.string.slingshot_backup_preview_screenshot),
                value = if (preview?.hasScreenshot == true) {
                    stringResource(R.string.slingshot_backup_preview_included)
                } else {
                    stringResource(R.string.slingshot_backup_preview_not_included)
                },
            )
        }
    }

    if (preview != null && includeLayout && !preview.layoutCountsAvailable) {
        Text(
            text = stringResource(R.string.slingshot_backup_preview_no_counts),
            modifier = Modifier,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (includeLayout || includeWallpaper) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_backup_preview_replace),
        ) {
            if (includeLayout) {
                PreviewTextRow(stringResource(R.string.slingshot_backup_preview_layout_replace))
                PreviewTextRow(stringResource(R.string.slingshot_backup_preview_kept))
            }
            if (includeWallpaper) {
                PreviewTextRow(stringResource(R.string.slingshot_backup_preview_wallpaper_replace))
            }
        }
    }
}

@Composable
private fun PreviewCountRow(label: Int, count: Int?, unknown: String) {
    PreviewInfoRow(
        label = stringResource(label),
        value = count?.toString() ?: unknown,
    )
}

@Composable
private fun PreviewInfoRow(label: String, value: String) {
    PreferenceTemplate(
        title = { Text(text = label) },
        description = { Text(text = value) },
    )
}

@Composable
private fun PreviewTextRow(text: String) {
    PreferenceTemplate(
        title = { Text(text = text) },
    )
}
