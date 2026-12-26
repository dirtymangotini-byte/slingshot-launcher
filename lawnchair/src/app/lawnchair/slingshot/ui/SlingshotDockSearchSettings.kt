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

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.search.algorithms.engine.provider.web.BingWebSearchProvider
import app.lawnchair.search.algorithms.engine.provider.web.DuckDuckGoWebSearchProvider
import app.lawnchair.search.algorithms.engine.provider.web.GoogleWebSearchProvider
import app.lawnchair.search.algorithms.engine.provider.web.PlayStoreWebSearchProvider
import app.lawnchair.search.algorithms.engine.provider.web.WebSearchProvider
import app.lawnchair.slingshot.search.SearchActionProvider
import app.lawnchair.slingshot.search.SlingshotSearchSettings
import app.lawnchair.slingshot.search.SlingshotWebEngine
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.util.FileAccessManager
import com.android.launcher3.R

/**
 * Settings for the dock search bar: which sources are on, the web search provider
 * (Google, DuckDuckGo or Bing) and the old direct-to-Google action. Contacts and file
 * permissions are asked only when the matching source is turned on. Only the typed words are
 * sent to the web or Play Store suggestion service; everything else stays on the phone.
 */
@Composable
fun SlingshotDockSearchPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    var version by remember { mutableIntStateOf(0) }
    var pickProvider by remember { mutableStateOf(false) }

    val peopleAdapter = prefs.searchResultPeople.getAdapter()
    val visualMediaAdapter = prefs.searchResultVisualMedia.getAdapter()
    val audioAdapter = prefs.searchResultAudio.getAdapter()
    val filesAdapter = prefs.searchResultFilesToggle.getAdapter()
    val webProviderAdapter = prefs2.webSuggestionProvider.getAdapter()

    val contactsGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED
    val mediaPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val filesGranted = mediaPermissions.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            peopleAdapter.onChange(true)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.slingshot_dock_search_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
        version++
    }
    val filesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.any { it }
        if (granted) {
            visualMediaAdapter.onChange(true)
            audioAdapter.onChange(true)
            filesAdapter.onChange(true)
            FileAccessManager.getInstance(context).refresh()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.slingshot_dock_search_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
        version++
    }

    val currentProvider = webProviderAdapter.state.value
    val currentEngine = SlingshotWebEngine.fromId(currentProvider.id)
    val legacyGoogle = remember(version) { SlingshotSearchSettings.legacyGoogle(context) }
    val actionProviders = remember(version) {
        SearchActionProvider.entries.associateWith { SlingshotSearchSettings.actionEnabled(context, it) }
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_dock_search_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_dock_search_bar_group)) {
            SwitchPreference(
                adapter = prefs.dockSearchBar.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_show),
                description = stringResource(R.string.slingshot_dock_search_show_desc),
            )
            SliderPreference(
                adapter = prefs.dockSearchBarWidth.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_width),
                valueRange = 60..100,
                step = 5,
                showUnit = "%",
            )
        }
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_dock_search_sources),
            description = stringResource(R.string.slingshot_dock_search_privacy),
        ) {
            SwitchPreference(
                adapter = prefs.searchResultApps.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_apps),
            )
            SwitchPreference(
                checked = contactsGranted && peopleAdapter.state.value,
                onCheckedChange = { checked ->
                    if (checked && !contactsGranted) {
                        contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                    } else {
                        peopleAdapter.onChange(checked)
                    }
                    version++
                },
                label = stringResource(R.string.slingshot_dock_search_contacts),
                description = stringResource(R.string.slingshot_dock_search_contacts_desc),
            )
            SwitchPreference(
                checked = filesGranted && filesAdapter.state.value,
                onCheckedChange = { checked ->
                    if (checked && !filesGranted) {
                        filesLauncher.launch(mediaPermissions.toTypedArray())
                    } else {
                        filesAdapter.onChange(checked)
                    }
                    version++
                },
                label = stringResource(R.string.slingshot_dock_search_files),
                description = stringResource(R.string.slingshot_dock_search_files_desc),
            )
            SwitchPreference(
                adapter = prefs.searchResultSettingsEntry.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_settings),
            )
            SwitchPreference(
                adapter = prefs.searchResultPlayStore.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_play),
                description = stringResource(R.string.slingshot_dock_search_play_desc),
            )
            SwitchPreference(
                adapter = prefs.searchResultStartPageSuggestion.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_web),
                description = stringResource(R.string.slingshot_dock_search_web_desc),
            )
            SwitchPreference(
                adapter = prefs.searchResultCalculator.getAdapter(),
                label = stringResource(R.string.slingshot_dock_search_calculator),
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_search_actions_group),
            description = stringResource(R.string.slingshot_search_actions_group_desc),
        ) {
            SearchActionProvider.entries.forEach { provider ->
                val (titleRes, descRes) = when (provider) {
                    SearchActionProvider.MESSAGES ->
                        R.string.slingshot_search_action_messages_title to R.string.slingshot_search_action_messages_desc
                    SearchActionProvider.MUSIC ->
                        R.string.slingshot_search_action_music_title to R.string.slingshot_search_action_music_desc
                    SearchActionProvider.CALL ->
                        R.string.slingshot_search_action_call_title to R.string.slingshot_search_action_call_desc
                }
                SwitchPreference(
                    checked = actionProviders[provider] == true,
                    onCheckedChange = { checked ->
                        SlingshotSearchSettings.setActionEnabled(context, provider, checked)
                        version++
                    },
                    label = stringResource(titleRes),
                    description = stringResource(descRes),
                )
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_dock_search_web_group)) {
            ClickablePreference(
                label = stringResource(R.string.slingshot_dock_search_provider),
                subtitle = stringResource(currentEngine.labelRes),
                onClick = { pickProvider = true },
            )
            SwitchPreference(
                checked = legacyGoogle,
                onCheckedChange = { checked ->
                    SlingshotSearchSettings.setLegacyGoogle(context, checked)
                    version++
                },
                label = stringResource(R.string.slingshot_dock_search_legacy),
                description = stringResource(R.string.slingshot_dock_search_legacy_desc),
            )
        }
    }

    if (pickProvider) {
        AlertDialog(
            onDismissRequest = { pickProvider = false },
            title = { Text(stringResource(R.string.slingshot_dock_search_provider)) },
            text = {
                Column {
                    SlingshotWebEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    webProviderAdapter.onChange(engine.toProvider())
                                    pickProvider = false
                                    version++
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = engine == currentEngine, onClick = null)
                            Text(
                                text = stringResource(engine.labelRes),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickProvider = false }) {
                    Text(stringResource(R.string.slingshot_news_cancel))
                }
            },
        )
    }
}

/** The web suggestion provider that matches a Slingshot web engine choice. */
fun SlingshotWebEngine.toProvider(): WebSearchProvider = when (this) {
    SlingshotWebEngine.GOOGLE -> GoogleWebSearchProvider
    SlingshotWebEngine.DUCKDUCKGO -> DuckDuckGoWebSearchProvider
    SlingshotWebEngine.BING -> BingWebSearchProvider
    SlingshotWebEngine.PLAY_STORE -> PlayStoreWebSearchProvider
}
