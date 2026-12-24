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

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.backup.ui.restoreNovaBackupOpener
import app.lawnchair.slingshot.backup.SlingshotBackup
import app.lawnchair.slingshot.effects.SlingshotEffectPrefs
import app.lawnchair.slingshot.effects.SlingshotEffects
import app.lawnchair.slingshot.update.SlingshotUpdater
import app.lawnchair.slingshot.whatsnew.ReleaseNotes
import app.lawnchair.slingshot.whatsnew.WhatsNewParser
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.About
import app.lawnchair.ui.preferences.navigation.AppDrawer
import app.lawnchair.ui.preferences.navigation.BackupAndRestore
import app.lawnchair.ui.preferences.navigation.Dock
import app.lawnchair.ui.preferences.navigation.Folders
import app.lawnchair.ui.preferences.navigation.General
import app.lawnchair.ui.preferences.navigation.Gestures
import app.lawnchair.ui.preferences.navigation.HomeScreen
import app.lawnchair.ui.preferences.navigation.Search
import app.lawnchair.ui.preferences.destinations.SearchRoute
import app.lawnchair.util.restartLauncher
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Slingshot settings menu. The layout follows Nova's own settings list and links to the
 * matching Lawnchair preference screens.
 */
@Composable
fun SlingshotSettingsPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = app.lawnchair.ui.preferences.LocalNavController.current
    val novaImport = restoreNovaBackupOpener()

    val restoreOwnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val outcome = SlingshotBackup.restore(context, uri)
            if (outcome.isSuccess) {
                Toast.makeText(context, R.string.backup_restore_success, Toast.LENGTH_SHORT).show()
                restartLauncher(context)
            } else {
                Toast.makeText(context, R.string.slingshot_backup_invalid, Toast.LENGTH_LONG).show()
            }
        }
    }
    val createOwnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            val contents = LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS or LawnchairBackup.INCLUDE_WALLPAPER
            val outcome = SlingshotBackup.create(context, uri, contents, bitmap)
            Toast.makeText(
                context,
                if (outcome.isSuccess) R.string.slingshot_backup_success else R.string.backup_restore_error,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_settings_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_home_screen),
                subtitle = stringResource(R.string.slingshot_home_screen_desc),
                destination = HomeScreen,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_app_drawer),
                subtitle = stringResource(R.string.slingshot_app_drawer_desc),
                destination = AppDrawer,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_folders),
                subtitle = stringResource(R.string.slingshot_folders_desc),
                destination = Folders,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_icon_layout),
                subtitle = stringResource(R.string.slingshot_icon_layout_desc),
                destination = General,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_gestures),
                subtitle = stringResource(R.string.slingshot_gestures_desc),
                destination = Gestures,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_dock),
                subtitle = stringResource(R.string.slingshot_dock_desc),
                destination = Dock,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_search),
                subtitle = stringResource(R.string.slingshot_search_desc),
                destination = Search(SearchRoute.DOCK_SEARCH),
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_general),
                subtitle = stringResource(R.string.slingshot_general_desc),
                destination = General,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_backup_import)) {
            ClickablePreference(
                label = stringResource(R.string.restore_nova_backup),
                subtitle = stringResource(R.string.restore_nova_backup_description),
                onClick = novaImport,
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_backup_create),
                subtitle = stringResource(R.string.slingshot_backup_create_desc),
                onClick = {
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = SlingshotBackup.MIME_TYPE
                        putExtra(Intent.EXTRA_TITLE, SlingshotBackup.generateFileName())
                    }
                    createOwnLauncher.launch(intent)
                },
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_backup_restore),
                subtitle = stringResource(R.string.slingshot_backup_restore_desc),
                onClick = {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    restoreOwnLauncher.launch(intent)
                },
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_backup_import),
                subtitle = stringResource(R.string.slingshot_backup_import_desc),
                destination = BackupAndRestore,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.slingshot_effects_heading)) {
            var homeEffect by remember { mutableStateOf(SlingshotEffectPrefs.homeEffect(context)) }
            ClickablePreference(
                label = stringResource(R.string.slingshot_home_effect),
                subtitle = stringResource(
                    R.string.slingshot_effect_current,
                    SlingshotEffects.homeEffectName(homeEffect),
                ),
                onClick = { homeEffect = SlingshotEffectPrefs.nextHomeEffect(context) },
            )
            var drawerEffect by remember { mutableStateOf(SlingshotEffectPrefs.drawerEffect(context)) }
            ClickablePreference(
                label = stringResource(R.string.slingshot_drawer_effect),
                subtitle = stringResource(
                    R.string.slingshot_effect_current,
                    SlingshotEffects.drawerEffectName(drawerEffect),
                ),
                onClick = { drawerEffect = SlingshotEffectPrefs.nextDrawerEffect(context) },
            )
        }
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_whats_new),
                subtitle = stringResource(R.string.slingshot_whats_new_desc),
                destination = app.lawnchair.ui.preferences.navigation.SlingshotWhatsNew,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_check_updates),
                subtitle = stringResource(R.string.slingshot_check_updates_desc),
                destination = app.lawnchair.ui.preferences.navigation.SlingshotUpdate,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_about),
                subtitle = stringResource(R.string.slingshot_about_desc),
                destination = About,
            )
        }
    }
}

@Composable
fun SlingshotWhatsNewPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var releases by remember { mutableStateOf<List<ReleaseNotes>?>(null) }
    LaunchedEffect(Unit) {
        releases = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
            }.map { WhatsNewParser.parse(it) }.getOrDefault(emptyList())
        }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_whats_new),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        val list = releases
        if (list == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (list.isEmpty()) {
            Text(
                text = stringResource(R.string.slingshot_whats_new),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            PreferenceGroup {
                list.forEach { release ->
                    Text(
                        text = "v${release.version}" + if (release.date.isNotEmpty()) " — ${release.date}" else "",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    release.entries.forEach { entry ->
                        Text(
                            text = "• $entry",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SlingshotUpdatePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<SlingshotUpdater.UpdateStatus?>(null) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var downloaded by remember { mutableStateOf<java.io.File?>(null) }

    LaunchedEffect(Unit) {
        val result = SlingshotUpdater.check()
        checking = false
        failed = result.isFailure
        status = result.getOrNull()
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_check_updates),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup {
            when {
                checking -> Text(
                    text = stringResource(R.string.slingshot_update_checking),
                    modifier = Modifier.padding(16.dp),
                )
                failed -> Text(
                    text = stringResource(R.string.slingshot_update_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
                status?.release == null -> Text(
                    text = stringResource(R.string.slingshot_update_not_available),
                    modifier = Modifier.padding(16.dp),
                )
                else -> {
                    val current = status!!
                    val release = current.release!!
                    Text(
                        text = if (current.isNewer) {
                            stringResource(
                                R.string.slingshot_update_available,
                                release.version,
                                release.versionCode,
                                current.currentVersionCode,
                            )
                        } else {
                            stringResource(R.string.slingshot_update_up_to_date, current.currentVersionCode)
                        },
                        modifier = Modifier.padding(16.dp),
                    )
                    val p = progress
                    val file = downloaded
                    when {
                        p != null -> Text(
                            text = stringResource(R.string.slingshot_update_downloading, p),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        file != null -> {
                            Text(
                                text = stringResource(R.string.slingshot_update_downloaded),
                                modifier = Modifier.padding(16.dp),
                            )
                            Button(
                                onClick = {
                                    if (SlingshotUpdater.canInstallPackages(context)) {
                                        SlingshotUpdater.install(context, file)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            R.string.slingshot_update_install_permission,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        SlingshotUpdater.openInstallPermissionSettings(context)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Text(stringResource(R.string.slingshot_update_install))
                            }
                        }
                        current.isNewer -> Button(
                            onClick = {
                                scope.launch {
                                    progress = 0
                                    val result = SlingshotUpdater.download(context, release) { progress = it }
                                    progress = null
                                    result.onSuccess { downloaded = it }.onFailure {
                                        failed = true
                                        Toast.makeText(
                                            context,
                                            R.string.slingshot_update_failed,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Text(stringResource(R.string.slingshot_update_download))
                        }
                    }
                }
            }
        }
    }
}
