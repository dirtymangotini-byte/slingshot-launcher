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
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.lawnchair.slingshot.help.SimpleMode
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.Integrations
import app.lawnchair.slingshot.integrations.livecards.SlingshotLiveCardsWidgetProvider
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.integrations.messages.MessagesWidgetRenderer
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesWidgetProvider
import app.lawnchair.slingshot.integrations.smarthome.SmartHomeLogic
import app.lawnchair.slingshot.integrations.smarthome.SmartHomeSystem
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.PreferenceIcon
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R
import kotlinx.coroutines.delay

/**
 * Integrations settings: Messages, Smart home and Live cards, all off until the user turns them
 * on. Each row shows the switch, the permission state, why it is needed and a button to the
 * matching Android screen. The Your data note says what is read and that it stays on the phone.
 */
@Composable
fun SlingshotIntegrationsPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val simpleMode = SimpleMode.isEnabled(context)
    var tick by remember { mutableStateOf(0) }

    // Refresh when the user comes back from a system screen or a new notification arrives.
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(1000)
        }
    }

    val messagesEnabled = remember(tick) { IntegrationPrefs.messagesEnabled(context) }
    val smartHomeEnabled = remember(tick) { IntegrationPrefs.smartHomeEnabled(context) }
    val liveCardsEnabled = remember(tick) { IntegrationPrefs.liveCardsEnabled(context) }
    val notificationAccess = remember(tick) { IntegrationPrefs.notificationAccessGranted(context) }
    val calendarAccess = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val api = remember { Build.VERSION.SDK_INT }
    val homeAvailable = remember(api) { SmartHomeLogic.available(api) }
    val providers = remember(tick) { SmartHomeSystem.installedProviders(context) }
    val activeApps = remember(tick) { MessageStore.activeApps() }
    val muted = remember(tick) { IntegrationPrefs.mutedPackages(context) }
    val allApps = remember(tick, activeApps, muted) {
        (activeApps + muted.map { it to MessagesWidgetRenderer.appLabel(context, it) })
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    val calendarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { tick++ }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_integrations_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(R.string.slingshot_integrations),
            description = stringResource(R.string.slingshot_integrations_your_data),
        ) {
            IntegrationRow(
                iconResource = R.drawable.ic_message,
                title = stringResource(R.string.slingshot_integrations_messages),
                why = stringResource(R.string.slingshot_integrations_messages_why),
                status = stringResource(
                    if (notificationAccess) R.string.slingshot_integrations_status_notification_granted
                    else R.string.slingshot_integrations_status_notification_missing,
                ),
                checked = messagesEnabled,
                onCheckedChange = { checked ->
                    IntegrationPrefs.setMessagesEnabled(context, checked)
                    if (checked && !IntegrationPrefs.notificationAccessGranted(context)) {
                        IntegrationPrefs.openNotificationAccess(context)
                    }
                    if (checked) SlingshotMessagesWidgetProvider.notifyWidgets(context)
                    else MessageStore.clearAll(context)
                    tick++
                },
                buttonLabel = stringResource(R.string.slingshot_integrations_access_notification),
                onButton = { IntegrationPrefs.openNotificationAccess(context) },
            )
            if (!simpleMode) {
                Text(
                    text = stringResource(R.string.slingshot_integrations_messages_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (simpleMode) {
                // Integration details stay hidden in Simple mode.
            } else if (allApps.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_integrations_muted_apps),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                )
                allApps.forEach { (packageName, label) ->
                    val isMuted = packageName in muted
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = isMuted,
                            onCheckedChange = { mute ->
                                IntegrationPrefs.setPackageMuted(context, packageName, mute)
                                MessageStore.refresh(context)
                                tick++
                            },
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.slingshot_integrations_muted_apps_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            IntegrationRow(
                iconResource = R.drawable.ic_lightbulb,
                title = stringResource(R.string.slingshot_integrations_smarthome),
                why = stringResource(R.string.slingshot_integrations_smarthome_why),
                status = stringResource(
                    if (homeAvailable) {
                        R.string.slingshot_integrations_status_home
                    } else {
                        R.string.slingshot_integrations_status_home_unavailable
                    },
                ) + if (homeAvailable) {
                    " · " + SmartHomeLogic.settingsStatus(api, providers.size)
                } else {
                    ""
                },
                checked = smartHomeEnabled,
                onCheckedChange = { checked ->
                    IntegrationPrefs.setSmartHomeEnabled(context, checked)
                    SlingshotLiveCardsWidgetProvider.notifyWidgets(context)
                    tick++
                },
                buttonLabel = stringResource(R.string.slingshot_integrations_access_home),
                onButton = { SmartHomeSystem.openHomeControls(context) },
                buttonEnabled = homeAvailable,
            )
            if (!simpleMode) {
                Text(
                    text = stringResource(R.string.slingshot_integrations_smarthome_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            IntegrationRow(
                iconResource = R.drawable.ic_smartspace,
                title = stringResource(R.string.slingshot_integrations_livecards),
                why = stringResource(R.string.slingshot_integrations_livecards_why),
                status = stringResource(
                    if (notificationAccess) R.string.slingshot_integrations_status_notification_granted
                    else R.string.slingshot_integrations_status_notification_missing,
                ) + " · " + stringResource(
                    if (calendarAccess) R.string.slingshot_integrations_status_calendar_granted
                    else R.string.slingshot_integrations_status_calendar_missing,
                ),
                checked = liveCardsEnabled,
                onCheckedChange = { checked ->
                    IntegrationPrefs.setLiveCardsEnabled(context, checked)
                    SlingshotLiveCardsWidgetProvider.notifyWidgets(context)
                    tick++
                },
                buttonLabel = stringResource(R.string.slingshot_integrations_access_notification),
                onButton = { IntegrationPrefs.openNotificationAccess(context) },
                secondButtonLabel = stringResource(R.string.slingshot_integrations_access_calendar),
                onSecondButton = {
                    if (calendarAccess) {
                        // Already granted; nothing to ask.
                    } else {
                        calendarLauncher.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
            )
            if (!simpleMode) {
                Text(
                    text = stringResource(R.string.slingshot_integrations_livecards_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        if (!simpleMode) {
            Text(
                text = stringResource(R.string.slingshot_integrations_your_data),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun IntegrationRow(
    iconResource: Int,
    title: String,
    why: String,
    status: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    buttonLabel: String,
    onButton: () -> Unit,
    buttonEnabled: Boolean = true,
    secondButtonLabel: String? = null,
    onSecondButton: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreferenceIcon(iconResource)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = why,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onButton, enabled = buttonEnabled) {
                Text(text = buttonLabel)
            }
            if (secondButtonLabel != null && onSecondButton != null) {
                Spacer(Modifier.height(0.dp))
                OutlinedButton(
                    onClick = onSecondButton,
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Text(text = secondButtonLabel)
                }
            }
        }
    }
}

/** Integration kind constants kept next to the settings UI for the search registry tests. */
object IntegrationSettingsInfo {
    val ALL: List<Integrations.Kind> = Integrations.Kind.entries.toList()
    val DEFAULT: Set<Integrations.Kind> = Integrations.DEFAULT_ENABLED
}
