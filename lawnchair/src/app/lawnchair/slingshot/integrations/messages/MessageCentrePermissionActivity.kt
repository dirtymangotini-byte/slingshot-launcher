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
package app.lawnchair.slingshot.integrations.messages

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.lawnchair.slingshot.home.MessageCentreShortcut
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R

/**
 * Plain-language permission page. It says what notification access and optional contacts are for,
 * what stays on the phone, and shows what is off and what that means. It checks again when the
 * user comes back from Android settings.
 */
class MessageCentrePermissionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                MessageCentrePermissionScreen(onClose = { finish() })
            }
        }
    }

    companion object {
        fun open(context: Context) {
            val intent = Intent(context, MessageCentrePermissionActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun MessageCentrePermissionScreen(onClose: () -> Unit) {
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
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { tick++ }

    val enabled = remember(tick) { IntegrationPrefs.messagesEnabled(context) }
    val access = remember(tick) { IntegrationPrefs.notificationAccessGranted(context) }
    val contacts = remember(tick) { ContactLookup.permissionGranted(context) }
    val state = MessagePermissionPlanner.centreState(enabled, access)
    val notificationLine = MessagePermissionPlanner.notificationLine(access)
    val contactsLine = MessagePermissionPlanner.contactsLine(contacts)

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.slingshot_mc_permissions_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.slingshot_mc_permissions_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )

            Spacer(Modifier.height(16.dp))
            PermissionBlock(
                line = notificationLine,
                statusLabel = stringResource(
                    if (access) R.string.slingshot_mc_permissions_status_on
                    else R.string.slingshot_mc_permissions_status_off,
                ),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { IntegrationPrefs.openNotificationAccess(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(stringResource(R.string.slingshot_mc_permissions_notification_btn))
            }

            Spacer(Modifier.height(18.dp))
            PermissionBlock(
                line = contactsLine,
                statusLabel = stringResource(
                    if (contacts) R.string.slingshot_mc_permissions_status_on
                    else R.string.slingshot_mc_permissions_status_off,
                ),
            )
            Spacer(Modifier.height(10.dp))
            if (contacts) {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.slingshot_mc_permissions_contacts_granted))
                }
            } else {
                Button(
                    onClick = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.slingshot_mc_permissions_contacts_btn))
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = when (state) {
                    CentreAccessState.OFF -> stringResource(R.string.slingshot_mc_permissions_off_note)
                    CentreAccessState.NEEDS_NOTIFICATION_ACCESS ->
                        stringResource(R.string.slingshot_mc_permissions_needs_access)
                    CentreAccessState.READY -> stringResource(R.string.slingshot_mc_permissions_ready)
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            if (state == CentreAccessState.READY) {
                Button(
                    onClick = { SlingshotMessagesActivity.open(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.slingshot_mc_permissions_open_centre))
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { MessageCentreShortcut.openSettings(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.slingshot_mc_permissions_open_settings))
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.slingshot_mc_permissions_privacy_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.slingshot_mc_permissions_privacy_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.slingshot_mc_close))
            }
        }
    }
}

@Composable
private fun PermissionBlock(line: PermissionLine, statusLabel: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = line.title + " · " + statusLabel,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = line.why,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = line.meaning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
