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
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.extras.CentrePage
import app.lawnchair.slingshot.extras.ExtrasPrefs
import app.lawnchair.slingshot.extras.HomeScreenPicture
import app.lawnchair.slingshot.extras.PrivateSpaceSupport
import app.lawnchair.slingshot.extras.StickerOverlayView
import app.lawnchair.slingshot.extras.StickerStore
import app.lawnchair.slingshot.extras.ThemePack
import app.lawnchair.slingshot.home.SlingshotHomePages
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R
import kotlinx.coroutines.launch

/** All optional Slingshot 2.0.33 features with plain-language switches and local actions. */
@Composable
fun SlingshotExtrasPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var notificationPreview by remember { mutableStateOf(ExtrasPrefs.notificationPreview(context)) }
    var searchFolders by remember { mutableStateOf(ExtrasPrefs.searchFolders(context)) }
    var searchHistory by remember { mutableStateOf(ExtrasPrefs.searchHistory(context)) }
    var searchChips by remember { mutableStateOf(ExtrasPrefs.searchChips(context)) }
    var nowPage by remember { mutableStateOf(ExtrasPrefs.nowPage(context)) }
    var adaptive by remember { mutableStateOf(ExtrasPrefs.adaptiveLayouts(context)) }
    var stickers by remember { mutableStateOf(ExtrasPrefs.stickers(context)) }
    var centre by remember { mutableStateOf(ExtrasPrefs.centrePage(context)) }
    var stickerTick by remember { mutableIntStateOf(0) }
    var centreDialog by remember { mutableStateOf(false) }
    var pendingTheme by remember { mutableStateOf<Pair<Uri, ThemePack.Summary>?>(null) }

    fun reinstallPages() {
        val launcher = LawnchairLauncher.instance ?: return
        SlingshotHomePages.install(launcher.workspace, launcher, force = true)
    }

    val exportTheme = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ThemePack.MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = ThemePack.export(context, uri).isSuccess
                Toast.makeText(
                    context,
                    if (ok) R.string.slingshot_extras_theme_exported else R.string.slingshot_extras_theme_export_failed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importTheme = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val preview = ThemePack.preview(context, uri).getOrNull()
                if (preview == null) {
                    Toast.makeText(context, R.string.slingshot_extras_theme_failed, Toast.LENGTH_SHORT).show()
                } else {
                    pendingTheme = uri to preview
                }
            }
        }
    }
    val addSticker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val added = StickerStore.addFromUri(context, uri)
            stickerTick++
            if (added != null) {
                LawnchairLauncher.instance?.let { StickerOverlayView.install(it.workspace, context) }
                Toast.makeText(context, R.string.slingshot_extras_sticker_added, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, R.string.slingshot_extras_sticker_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_area_extras),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_extras_group_look),
            description = stringResource(R.string.slingshot_extras_desc),
        ) {
            SwitchPreference(
                checked = nowPage,
                onCheckedChange = {
                    nowPage = it
                    ExtrasPrefs.setNowPage(context, it)
                    reinstallPages()
                },
                label = stringResource(R.string.slingshot_extras_now_page),
                description = stringResource(R.string.slingshot_extras_now_page_desc),
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_centre_page),
                subtitle = stringResource(R.string.slingshot_extras_centre_page_desc),
                onClick = { centreDialog = true },
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_extras_group_search)) {
            SwitchPreference(
                checked = searchFolders,
                onCheckedChange = {
                    searchFolders = it
                    ExtrasPrefs.setSearchFolders(context, it)
                },
                label = stringResource(R.string.slingshot_extras_search_folders),
                description = stringResource(R.string.slingshot_extras_search_folders_desc),
            )
            SwitchPreference(
                checked = searchHistory,
                onCheckedChange = {
                    searchHistory = it
                    ExtrasPrefs.setSearchHistory(context, it)
                },
                label = stringResource(R.string.slingshot_extras_search_history),
                description = stringResource(R.string.slingshot_extras_search_history_desc),
            )
            SwitchPreference(
                checked = searchChips,
                onCheckedChange = {
                    searchChips = it
                    ExtrasPrefs.setSearchChips(context, it)
                    Toast.makeText(context, R.string.slingshot_manual_order_moved, Toast.LENGTH_SHORT).show()
                },
                label = stringResource(R.string.slingshot_extras_search_chips),
                description = stringResource(R.string.slingshot_extras_search_chips_desc),
            )
        }
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_extras_group_cards),
            description = stringResource(R.string.slingshot_extras_cards_info),
        ) {
            SwitchPreference(
                checked = notificationPreview,
                onCheckedChange = {
                    notificationPreview = it
                    ExtrasPrefs.setNotificationPreview(context, it)
                },
                label = stringResource(R.string.slingshot_extras_notification_preview),
                description = stringResource(R.string.slingshot_extras_notification_preview_desc),
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_extras_group_backup)) {
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_theme_export),
                subtitle = stringResource(R.string.slingshot_extras_theme_export_desc),
                onClick = { exportTheme.launch(ThemePack.generateFileName()) },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_theme_import),
                subtitle = stringResource(R.string.slingshot_extras_theme_import_desc),
                onClick = { importTheme.launch(arrayOf("*/*")) },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_theme_share),
                subtitle = stringResource(R.string.slingshot_extras_theme_share_desc),
                onClick = {
                    scope.launch {
                        val file = ThemePack.exportToCache(context).getOrNull()
                        if (file == null) {
                            Toast.makeText(context, R.string.slingshot_extras_theme_export_failed, Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = ThemePack.MIME_TYPE
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, null))
                            }
                        }
                    }
                },
            )
            SwitchPreference(
                checked = stickers,
                onCheckedChange = {
                    stickers = it
                    ExtrasPrefs.setStickers(context, it)
                    LawnchairLauncher.instance?.let { StickerOverlayView.install(it.workspace, context) }
                },
                label = stringResource(R.string.slingshot_extras_stickers),
                description = stringResource(R.string.slingshot_extras_stickers_desc),
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_sticker_add),
                subtitle = stringResource(R.string.slingshot_extras_sticker_add_desc) + " " +
                    stringResource(R.string.slingshot_extras_sticker_count, stickerTick + StickerStore.all(context).size),
                onClick = { addSticker.launch("image/*") },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_extras_share_home),
                subtitle = stringResource(R.string.slingshot_extras_share_home_desc),
                onClick = {
                    val bitmap = HomeScreenPicture.capture(context)
                    if (bitmap == null || !HomeScreenPicture.share(context, bitmap)) {
                        Toast.makeText(context, R.string.slingshot_extras_share_failed, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_extras_group_device)) {
            SwitchPreference(
                checked = adaptive,
                onCheckedChange = {
                    adaptive = it
                    ExtrasPrefs.setAdaptiveLayouts(context, it)
                },
                label = stringResource(R.string.slingshot_extras_adaptive_layouts),
                description = stringResource(R.string.slingshot_extras_adaptive_layouts_desc),
            )
            Text(
                text = stringResource(R.string.slingshot_extras_private_space),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            Text(
                text = PrivateSpaceSupport.stateText(context),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            Text(
                text = stringResource(R.string.slingshot_extras_no_ads),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }

    if (centreDialog) {
        val options = listOf(
            CentrePage.HOME to R.string.slingshot_extras_centre_home,
            SlingshotHomePages.NOW_SCREEN_ID.toString() to R.string.slingshot_extras_centre_now,
            SlingshotHomePages.MESSAGES_SCREEN_ID.toString() to R.string.slingshot_extras_centre_messages,
            SlingshotHomePages.NEWS_SCREEN_ID.toString() to R.string.slingshot_extras_centre_news,
            CentrePage.APP_DRAWER to R.string.slingshot_extras_centre_drawer,
            CentrePage.SEARCH to R.string.slingshot_extras_centre_search,
        )
        AlertDialog(
            onDismissRequest = { centreDialog = false },
            title = { Text(stringResource(R.string.slingshot_extras_centre_page)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    options.forEach { (value, label) ->
                        Text(
                            text = stringResource(label),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    centre = value
                                    ExtrasPrefs.setCentrePage(context, value)
                                    centreDialog = false
                                    reinstallPages()
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { centreDialog = false }) {
                    Text(stringResource(R.string.slingshot_card_when_cancel))
                }
            },
        )
    }

    pendingTheme?.let { (uri, summary) ->
        AlertDialog(
            onDismissRequest = { pendingTheme = null },
            title = { Text(stringResource(R.string.slingshot_extras_theme_preview_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.slingshot_extras_theme_preview_body,
                        summary.entries,
                        summary.sections.joinToString(", ").ifBlank { "theme settings" },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingTheme = null
                    scope.launch {
                        val ok = ThemePack.import(context, uri).isSuccess
                        Toast.makeText(
                            context,
                            if (ok) R.string.slingshot_extras_theme_applied else R.string.slingshot_extras_theme_failed,
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.slingshot_backup_preview_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTheme = null }) {
                    Text(stringResource(R.string.slingshot_card_when_cancel))
                }
            },
        )
    }
}
