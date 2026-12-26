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

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.messages.CannedReplies
import app.lawnchair.slingshot.integrations.messages.CentreAccessState
import app.lawnchair.slingshot.home.SlingshotHomePages
import app.lawnchair.slingshot.integrations.messages.MessageCentrePermissionActivity
import app.lawnchair.slingshot.integrations.messages.MessagePermissionPlanner
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity
import app.lawnchair.slingshot.integrations.messages.StashRetention
import app.lawnchair.slingshot.integrations.messages.MessagingApps
import app.lawnchair.slingshot.integrations.messages.SnoozeChoice
import app.lawnchair.slingshot.integrations.messages.SnoozePlanner
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R

/**
 * Own settings area for the message centre: on/off, permission page link, which apps to include,
 * canned replies, default snooze time, home screen unread badge and the mute list.
 */
@Composable
fun SlingshotMessageCentrePreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val enabled = remember(tick) { IntegrationPrefs.messagesEnabled(context) }
    val access = remember(tick) { IntegrationPrefs.notificationAccessGranted(context) }
    val state = MessagePermissionPlanner.centreState(enabled, access)
    val cannedReplies = remember(tick) { IntegrationPrefs.cannedReplies(context) }
    val defaultSnooze = remember(tick) { IntegrationPrefs.defaultSnooze(context) }
    val badgeEnabled = remember(tick) { IntegrationPrefs.homeBadgeEnabled(context) }
    val excluded = remember(tick) { IntegrationPrefs.excludedMessagePackages(context) }
    val extra = remember(tick) { IntegrationPrefs.extraMessagePackages(context) }
    val activeApps = remember(tick) { MessageStore.activeApps() }
    val knownInstalled = remember(tick) { knownInstalledApps(context) }
    val candidates = remember(tick, activeApps, extra, excluded, knownInstalled) {
        (knownInstalled + activeApps + extra.map { it to appLabel(context, it) } +
            excluded.map { it to appLabel(context, it) })
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
    val mutedApps = remember(tick) { IntegrationPrefs.mutedPackages(context).toList().sorted() }
    val mutedThreads = remember(tick) { IntegrationPrefs.mutedConversations(context).toList().sorted() }
    val threadLabels = remember(tick) { MessageStore.conversationLabels(context) }

    var showAddApp by remember { mutableStateOf(false) }
    // null = no dialog. first = old text for edit (null for a new reply), second = text in the box.
    var replyDialog by remember { mutableStateOf<Pair<String?, String>?>(null) }
    var showHomePage by remember { mutableStateOf(SlingshotHomePages.messagesVisible(context)) }
    var messagesSide by remember { mutableStateOf(SlingshotHomePages.messagesSide(context)) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_mc_settings_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_message_centre)) {
            SettingsSwitchRow(
                title = stringResource(R.string.slingshot_page_show_messages),
                description = stringResource(R.string.slingshot_page_show_messages_desc),
                checked = showHomePage,
                onCheckedChange = { checked ->
                    showHomePage = checked
                    SlingshotHomePages.setVisible(context, news = null, messages = checked)
                },
            )
            HomePageSidePreference(
                side = messagesSide,
                onSideChange = { side ->
                    SlingshotHomePages.setMessagesSide(context, side)
                    messagesSide = side
                },
            )
            SettingsSwitchRow(
                title = stringResource(R.string.slingshot_mc_settings_switch),
                description = stringResource(R.string.slingshot_mc_settings_switch_desc),
                status = stringResource(
                    when (state) {
                        CentreAccessState.OFF -> R.string.slingshot_mc_settings_status_off
                        CentreAccessState.NEEDS_NOTIFICATION_ACCESS -> R.string.slingshot_mc_settings_status_missing
                        CentreAccessState.READY -> R.string.slingshot_mc_settings_status_ready
                    },
                ),
                checked = enabled,
                onCheckedChange = { checked ->
                    IntegrationPrefs.setMessagesEnabled(context, checked)
                    if (checked && !IntegrationPrefs.notificationAccessGranted(context)) {
                        MessageCentrePermissionActivity.open(context)
                    }
                    MessageStore.refresh(context)
                    tick++
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                OutlinedButton(onClick = { MessageCentrePermissionActivity.open(context) }) {
                    Text(stringResource(R.string.slingshot_mc_permission_page))
                }
            }
            Text(
                text = stringResource(R.string.slingshot_mc_settings_permissions_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_mc_settings_apps),
            description = stringResource(R.string.slingshot_mc_settings_apps_desc),
        ) {
            if (candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_mc_settings_apps_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            candidates.forEach { (packageName, label) ->
                val included = packageName !in excluded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            IntegrationPrefs.setMessagePackageIncluded(context, packageName, !included)
                            MessageStore.reloadFromActive(context)
                            MessageStore.refresh(context)
                            tick++
                        }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = label, modifier = Modifier.weight(1f))
                    Switch(
                        checked = included,
                        onCheckedChange = { checked ->
                            IntegrationPrefs.setMessagePackageIncluded(context, packageName, checked)
                            MessageStore.reloadFromActive(context)
                            MessageStore.refresh(context)
                            tick++
                        },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                OutlinedButton(onClick = { showAddApp = true }) {
                    Text(stringResource(R.string.slingshot_mc_settings_add_app))
                }
            }
            Text(
                text = stringResource(R.string.slingshot_mc_settings_add_app_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_mc_settings_canned),
            description = stringResource(R.string.slingshot_mc_settings_canned_desc),
        ) {
            cannedReplies.forEach { reply ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = reply, modifier = Modifier.weight(1f))
                    TextButton(onClick = { replyDialog = reply to reply }) {
                        Text(stringResource(R.string.slingshot_mc_settings_edit_reply))
                    }
                    TextButton(onClick = {
                        IntegrationPrefs.setCannedReplies(context, CannedReplies.remove(cannedReplies, reply))
                        tick++
                    }) {
                        Text(stringResource(R.string.slingshot_mc_settings_delete_reply))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                OutlinedButton(onClick = { replyDialog = null to "" }) {
                    Text(stringResource(R.string.slingshot_mc_settings_add_reply))
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                TextButton(onClick = {
                    IntegrationPrefs.setCannedReplies(context, CannedReplies.DEFAULTS)
                    tick++
                }) {
                    Text(stringResource(R.string.slingshot_mc_settings_reset_replies))
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_mc_settings_snooze_default)) {
            Text(
                text = stringResource(R.string.slingshot_mc_settings_snooze_default_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            SnoozePlanner.defaultChoices().forEach { choice ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            IntegrationPrefs.setDefaultSnooze(context, choice)
                            tick++
                        }
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = defaultSnooze == choice,
                        onClick = {
                            IntegrationPrefs.setDefaultSnooze(context, choice)
                            tick++
                        },
                    )
                    Text(text = snoozeDefaultLabel(choice))
                }
            }
            SettingsSwitchRow(
                title = stringResource(R.string.slingshot_mc_settings_badge),
                description = stringResource(R.string.slingshot_mc_settings_badge_desc),
                checked = badgeEnabled,
                onCheckedChange = { checked ->
                    IntegrationPrefs.setHomeBadgeEnabled(context, checked)
                    MessageStore.refresh(context)
                    tick++
                },
            )
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_mc_settings_mute_list),
            description = stringResource(R.string.slingshot_mc_settings_mute_list_desc),
        ) {
            if (mutedApps.isEmpty() && mutedThreads.isEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_mc_settings_mute_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            mutedApps.forEach { packageName ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = appLabel(context, packageName),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        IntegrationPrefs.setPackageMuted(context, packageName, false)
                        MessageStore.refresh(context)
                        tick++
                    }) {
                        Text(stringResource(R.string.slingshot_mc_settings_unmute))
                    }
                }
            }
            mutedThreads.forEach { key ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = threadLabels[key] ?: stringResource(R.string.slingshot_mc_settings_saved_conv),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        IntegrationPrefs.setConversationMuted(context, key, false)
                        MessageStore.refresh(context)
                        tick++
                    }) {
                        Text(stringResource(R.string.slingshot_mc_settings_unmute))
                    }
                }
            }
        }

        PreferenceGroup(
            heading = stringResource(R.string.slingshot_mc_archive),
            description = stringResource(R.string.slingshot_mc_archive_privacy),
        ) {
            val retention = remember(tick) { IntegrationPrefs.stashRetention(context) }
            ClickablePreference(
                label = stringResource(R.string.slingshot_mc_archive_open),
                subtitle = stringResource(R.string.slingshot_mc_archive_retention_current, retentionLabel(retention)),
                onClick = { SlingshotMessagesActivity.openArchive(context) },
            )
        }

        Text(
            text = stringResource(R.string.slingshot_mc_settings_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }

    if (showAddApp) {
        AddAppDialog(
            context = context,
            excluded = excluded,
            onDismiss = { showAddApp = false },
            onPick = { packageName ->
                IntegrationPrefs.setMessagePackageIncluded(context, packageName, true)
                MessageStore.reloadFromActive(context)
                MessageStore.refresh(context)
                showAddApp = false
                tick++
            },
        )
    }

    replyDialog?.let { (old, initial) ->
        var text by remember(old, initial) { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { replyDialog = null },
            title = {
                Text(
                    stringResource(
                        if (old == null) R.string.slingshot_mc_settings_add_reply
                        else R.string.slingshot_mc_settings_edit_reply,
                    ),
                )
            },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.slingshot_mc_settings_reply_hint)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = if (old == null) {
                            CannedReplies.add(cannedReplies, text)
                        } else {
                            CannedReplies.update(cannedReplies, old, text)
                        }
                        IntegrationPrefs.setCannedReplies(context, next)
                        replyDialog = null
                        tick++
                    },
                ) {
                    Text(stringResource(R.string.slingshot_mc_settings_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { replyDialog = null }) {
                    Text(stringResource(R.string.slingshot_mc_settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    status: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        app.lawnchair.ui.preferences.components.PreferenceIcon(R.drawable.ic_message)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (status != null) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AddAppDialog(
    context: Context,
    excluded: Set<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val apps = remember { launchableApps(context) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, apps, excluded) {
        val needle = query.trim().lowercase()
        apps.filter { (packageName, label) ->
            packageName !in excluded &&
                (needle.isEmpty() || label.lowercase().contains(needle) || packageName.contains(needle))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.slingshot_mc_settings_include_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.slingshot_mc_settings_include_search)) },
                )
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(stringResource(R.string.slingshot_mc_settings_include_none))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        filtered.forEach { (packageName, label) ->
                            TextButton(
                                onClick = { onPick(packageName) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = label)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.slingshot_mc_settings_cancel))
            }
        },
    )
}

@Composable
private fun retentionLabel(retention: StashRetention): String = stringResource(
    when (retention) {
        StashRetention.SEVEN_DAYS -> R.string.slingshot_mc_archive_retention_7
        StashRetention.THIRTY_DAYS -> R.string.slingshot_mc_archive_retention_30
        StashRetention.NINETY_DAYS -> R.string.slingshot_mc_archive_retention_90
        StashRetention.KEEP_ALL -> R.string.slingshot_mc_archive_retention_all
    },
)

@Composable
private fun snoozeDefaultLabel(choice: SnoozeChoice): String = stringResource(
    when (choice) {
        SnoozeChoice.FIFTEEN_MINUTES -> R.string.slingshot_mc_snooze_15m
        SnoozeChoice.ONE_HOUR -> R.string.slingshot_mc_snooze_1h
        SnoozeChoice.TONIGHT -> R.string.slingshot_mc_snooze_tonight
        SnoozeChoice.TOMORROW_MORNING -> R.string.slingshot_mc_snooze_tomorrow
        SnoozeChoice.CUSTOM -> R.string.slingshot_mc_snooze_custom
    },
)

private fun appLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

private fun knownInstalledApps(context: Context): List<Pair<String, String>> =
    MessagingApps.KNOWN_PACKAGES.mapNotNull { packageName ->
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            packageName to pm.getApplicationLabel(info).toString()
        }.getOrNull()
    }

private fun launchableApps(context: Context): List<Pair<String, String>> = runCatching {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(intent, 0).mapNotNull { info ->
        val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
        val label = runCatching { info.loadLabel(pm).toString() }.getOrNull().orEmpty()
        packageName to label.ifBlank { packageName }
    }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
}.getOrDefault(emptyList())
