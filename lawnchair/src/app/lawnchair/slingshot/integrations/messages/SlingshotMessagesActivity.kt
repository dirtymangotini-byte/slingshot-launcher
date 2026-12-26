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

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.Integrations
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * In-app Messages panel: one row per unread conversation and an inline quick reply that uses
 * the notification's RemoteInput action. Nothing on this screen is saved to disk.
 */
class SlingshotMessagesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                MessagesPanel(onClose = { finish() })
            }
        }
    }
}

@Composable
private fun MessagesPanel(onClose: () -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableStateOf(0) }
    var settingsRevision by remember { mutableStateOf(0) }

    // Re-read the in-memory list and the system access state while the panel is open.
    LaunchedEffect(Unit) {
        while (true) {
            revision = MessageStore.revision.get()
            settingsRevision++
            delay(700)
        }
    }

    val enabled = remember(settingsRevision) { IntegrationPrefs.messagesEnabled(context) }
    val access = remember(settingsRevision) { IntegrationPrefs.notificationAccessGranted(context) }
    val conversations = remember(revision, settingsRevision) {
        if (enabled && access) MessageStore.conversations(context) else emptyList()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.slingshot_messages_card_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.slingshot_messages_close))
                }
            }
            Text(
                text = stringResource(R.string.slingshot_messages_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            when {
                !enabled -> {
                    Text(
                        text = stringResource(R.string.slingshot_messages_card_off),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { IntegrationPrefs.openSlingshotSettings(context) }) {
                        Text(stringResource(R.string.slingshot_integrations_open_settings))
                    }
                }
                !access -> {
                    IntegrationAccessRow(
                        text = stringResource(R.string.slingshot_messages_access_missing),
                        button = stringResource(R.string.slingshot_messages_turn_on_access),
                        onClick = { IntegrationPrefs.openNotificationAccess(context) },
                    )
                }
                conversations.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.slingshot_messages_no_conversations),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                else -> {
                    conversations.forEach { row ->
                        ConversationCard(row = row, onChanged = { settingsRevision++ })
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun IntegrationAccessRow(text: String, button: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onClick) { Text(button) }
    }
}

@Composable
private fun ConversationCard(row: ConversationRow, onChanged: () -> Unit) {
    val context = LocalContext.current
    val c = row.conversation
    var reply by remember(c.key) { mutableStateOf("") }
    var sending by remember(c.key) { mutableStateOf(false) }
    val muted = remember(c.packageName) {
        IntegrationPrefs.mutedPackages(context).contains(c.packageName)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val sent = row.contentIntent?.let { intent ->
                            runCatching { intent.send() }.isSuccess
                        } ?: false
                        if (!sent) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.slingshot_messages_open_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = c.initial,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = c.conversationName.ifBlank { c.appLabel },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (c.unreadCount != null && c.unreadCount > 1) {
                            Text(
                                text = c.unreadCount.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (c.snippet.isNotBlank()) {
                        Text(
                            text = c.snippet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                    Text(
                        text = c.appLabel + " · " + messageTime(c.time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (!muted) {
                    TextButton(onClick = {
                        IntegrationPrefs.setPackageMuted(context, c.packageName, true)
                        onChanged()
                    }) {
                        Text(stringResource(R.string.slingshot_messages_mute_app, c.appLabel))
                    }
                }
            }

            val action = row.replyAction
            val target = row.replyTarget
            if (action != null && target != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { reply = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        enabled = !sending,
                        placeholder = { Text(stringResource(R.string.slingshot_messages_reply_hint)) },
                    )
                    Spacer(Modifier.size(8.dp))
                    Button(
                        enabled = !sending && reply.isNotBlank(),
                        onClick = {
                            sending = true
                            val ok = MessageReplySender.sendReply(context, action, target, reply)
                            sending = false
                            if (ok) {
                                reply = ""
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.slingshot_messages_reply_sent),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.slingshot_messages_reply_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_messages_send))
                    }
                }
            }
        }
    }
}

private fun messageTime(time: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = time }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))
    } else {
        SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(time))
    }
}
