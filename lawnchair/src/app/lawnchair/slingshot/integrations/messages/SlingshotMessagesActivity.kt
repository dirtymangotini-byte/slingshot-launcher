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

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.lawnchair.slingshot.home.MessageCentreShortcut
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Message centre: one list of recent conversations from messaging apps, with app filters,
 * search on the phone, quick reply through the notification's own RemoteInput action, snooze,
 * mute and undo. The list is kept in memory only.
 */
class SlingshotMessagesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                MessageCentreScreen(onClose = { finish() })
            }
        }
    }

    companion object {
        fun open(context: Context) {
            val intent = Intent(context, SlingshotMessagesActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun MessageCentreScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var revision by remember { mutableStateOf(MessageStore.revision.get()) }
    var resumeTick by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<String?>(null) }
    var snoozeTarget by remember { mutableStateOf<Conversation?>(null) }
    var muteTarget by remember { mutableStateOf<Conversation?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        val listener = MessageStoreListener {
            revision = MessageStore.revision.get()
            resumeTick++
        }
        MessageStore.addListener(listener)
        onDispose { MessageStore.removeListener(listener) }
    }

    val enabled = remember(resumeTick) { IntegrationPrefs.messagesEnabled(context) }
    val access = remember(resumeTick) { IntegrationPrefs.notificationAccessGranted(context) }
    val rows = remember(revision, resumeTick) {
        if (enabled && access) MessageStore.conversations(context) else emptyList()
    }
    val baseConversations = remember(revision, resumeTick) {
        if (enabled && access) MessageStore.allConversations(context) else emptyList()
    }
    val snoozedCount = remember(revision, resumeTick) {
        if (enabled) MessageStore.snoozedCount(context) else 0
    }
    val cannedReplies = remember(resumeTick) { IntegrationPrefs.cannedReplies(context) }
    val appChoices = remember(rows) { MessageCentreRules.appChoices(rows.map { it.conversation }) }
    val filteredRows = remember(rows, query, selectedApp) {
        val conversations = rows.map { it.conversation }
        val allowed = MessageCentreRules.search(
            MessageCentreRules.filterApp(conversations, selectedApp),
            query,
        ).map { it.key }.toMutableSet()
        rows.filter { it.conversation.key in allowed }
    }

    fun refresh() {
        revision = MessageStore.revision.get()
        resumeTick++
    }

    fun openConversation(row: ConversationRow) {
        val sent = row.contentIntent?.let { intent ->
            runCatching { intent.send() }.isSuccess
        } ?: false
        if (sent) return
        val launch = context.packageManager.getLaunchIntentForPackage(row.conversation.packageName)
        val opened = launch != null && runCatching {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, context.getString(R.string.slingshot_mc_open_failed), Toast.LENGTH_SHORT).show()
        }
    }

    fun applySnooze(conversation: Conversation, wholeApp: Boolean, until: Long) {
        val old = IntegrationPrefs.snoozeState(context)
        val next = if (wholeApp) {
            old.withApp(conversation.packageName, until)
        } else {
            old.withConversation(conversation.key, until)
        }
        IntegrationPrefs.setSnoozeState(context, next)
        MessageStore.refresh(context)
        refresh()
        scope.launch {
            snackbar.showSnackbar(
                message = context.getString(R.string.slingshot_mc_snoozed_done),
                actionLabel = context.getString(R.string.slingshot_mc_undo),
                duration = SnackbarDuration.Short,
            ).let { result ->
                if (result == SnackbarResult.ActionPerformed) {
                    IntegrationPrefs.setSnoozeState(context, old)
                    MessageStore.refresh(context)
                    refresh()
                }
            }
        }
    }

    fun applyMute(conversation: Conversation, wholeApp: Boolean) {
        val oldThreads = IntegrationPrefs.mutedConversations(context)
        val oldApps = IntegrationPrefs.mutedPackages(context)
        if (wholeApp) {
            IntegrationPrefs.setPackageMuted(context, conversation.packageName, true)
        } else {
            IntegrationPrefs.setConversationMuted(context, conversation.key, true)
        }
        MessageStore.refresh(context)
        refresh()
        val message = if (wholeApp) {
            context.getString(R.string.slingshot_mc_muted_app, conversation.appLabel)
        } else {
            context.getString(R.string.slingshot_mc_muted_thread)
        }
        scope.launch {
            snackbar.showSnackbar(
                message = message,
                actionLabel = context.getString(R.string.slingshot_mc_undo),
                duration = SnackbarDuration.Short,
            ).let { result ->
                if (result == SnackbarResult.ActionPerformed) {
                    if (wholeApp) {
                        val stillMuted = conversation.packageName in oldApps
                        IntegrationPrefs.setPackageMuted(context, conversation.packageName, stillMuted)
                    } else {
                        val stillMuted = conversation.key in oldThreads
                        IntegrationPrefs.setConversationMuted(context, conversation.key, stillMuted)
                    }
                    MessageStore.refresh(context)
                    refresh()
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.slingshot_mc_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { MessageCentreShortcut.openSettings(context) }) {
                    Text(stringResource(R.string.slingshot_mc_settings))
                }
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.slingshot_mc_close))
                }
            }
            Text(
                text = stringResource(R.string.slingshot_mc_privacy_short),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (enabled && access && snoozedCount > 0) {
                Text(
                    text = stringResource(R.string.slingshot_mc_snoozed_count, snoozedCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            when {
                !enabled -> {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.slingshot_mc_off), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { MessageCentreShortcut.openSettings(context) }) {
                        Text(stringResource(R.string.slingshot_mc_settings))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { MessageCentrePermissionActivity.open(context) }) {
                        Text(stringResource(R.string.slingshot_mc_permission_page))
                    }
                }
                !access -> {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.slingshot_mc_needs_access), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { MessageCentrePermissionActivity.open(context) }) {
                        Text(stringResource(R.string.slingshot_mc_open_permission_page))
                    }
                }
                else -> {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.slingshot_mc_search_hint)) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedApp == null,
                            onClick = { selectedApp = null },
                            label = { Text(stringResource(R.string.slingshot_mc_filter_all)) },
                        )
                        appChoices.forEach { (packageName, label) ->
                            FilterChip(
                                selected = selectedApp == packageName,
                                onClick = { selectedApp = packageName },
                                label = { Text(label) },
                            )
                        }
                    }
                    if (filteredRows.isEmpty()) {
                        Text(
                            text = when {
                                rows.isEmpty() && snoozedCount > 0 && baseConversations.isNotEmpty() ->
                                    stringResource(R.string.slingshot_mc_empty_snoozed)
                                rows.isEmpty() -> stringResource(R.string.slingshot_mc_empty)
                                else -> stringResource(R.string.slingshot_mc_empty_search)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filteredRows, key = { it.conversation.key }) { row ->
                                ConversationCard(
                                    row = row,
                                    cannedReplies = cannedReplies,
                                    onOpen = { openConversation(row) },
                                    onSnooze = { snoozeTarget = row.conversation },
                                    onMute = { muteTarget = row.conversation },
                                    onReplySent = { refresh() },
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    snoozeTarget?.let { conversation ->
        SnoozeDialog(
            conversation = conversation,
            defaultChoice = IntegrationPrefs.defaultSnooze(context),
            onDismiss = { snoozeTarget = null },
            onPick = { wholeApp, until ->
                snoozeTarget = null
                applySnooze(conversation, wholeApp, until)
            },
        )
    }

    muteTarget?.let { conversation ->
        AlertDialog(
            onDismissRequest = { muteTarget = null },
            title = { Text(stringResource(R.string.slingshot_mc_mute_title)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            muteTarget = null
                            applyMute(conversation, wholeApp = false)
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_mc_mute_thread))
                    }
                    TextButton(
                        onClick = {
                            muteTarget = null
                            applyMute(conversation, wholeApp = true)
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_mc_mute_app, conversation.appLabel))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { muteTarget = null }) {
                    Text(stringResource(R.string.slingshot_mc_cancel))
                }
            },
        )
    }
}

@Composable
private fun SnoozeDialog(
    conversation: Conversation,
    defaultChoice: SnoozeChoice,
    onDismiss: () -> Unit,
    onPick: (wholeApp: Boolean, until: Long) -> Unit,
) {
    val context = LocalContext.current
    var wholeApp by remember { mutableStateOf(false) }
    val choices = remember(defaultChoice) {
        (listOf(defaultChoice) + SnoozePlanner.defaultChoices().filterNot { it == defaultChoice })
            .distinct()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.slingshot_mc_snooze_title)) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = !wholeApp,
                        onClick = { wholeApp = false },
                        label = { Text(stringResource(R.string.slingshot_mc_snooze_thread)) },
                    )
                    FilterChip(
                        selected = wholeApp,
                        onClick = { wholeApp = true },
                        label = { Text(stringResource(R.string.slingshot_mc_snooze_app, conversation.appLabel)) },
                    )
                }
                Spacer(Modifier.height(6.dp))
                choices.forEach { choice ->
                    TextButton(
                        onClick = {
                            onPick(wholeApp, SnoozePlanner.until(choice, System.currentTimeMillis()))
                        },
                    ) {
                        Text(snoozeChoiceLabel(choice))
                    }
                }
                TextButton(
                    onClick = {
                        val now = Calendar.getInstance()
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                val picked = Calendar.getInstance().apply {
                                    set(Calendar.HOUR_OF_DAY, hour)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                val until = SnoozePlanner.until(
                                    SnoozeChoice.CUSTOM,
                                    System.currentTimeMillis(),
                                    customMillis = picked.timeInMillis,
                                )
                                onPick(wholeApp, until)
                            },
                            now.get(Calendar.HOUR_OF_DAY),
                            now.get(Calendar.MINUTE),
                            true,
                        ).show()
                    },
                ) {
                    Text(stringResource(R.string.slingshot_mc_snooze_custom))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.slingshot_mc_cancel))
            }
        },
    )
}

@Composable
private fun snoozeChoiceLabel(choice: SnoozeChoice): String = stringResource(
    when (choice) {
        SnoozeChoice.FIFTEEN_MINUTES -> R.string.slingshot_mc_snooze_15m
        SnoozeChoice.ONE_HOUR -> R.string.slingshot_mc_snooze_1h
        SnoozeChoice.TONIGHT -> R.string.slingshot_mc_snooze_tonight
        SnoozeChoice.TOMORROW_MORNING -> R.string.slingshot_mc_snooze_tomorrow
        SnoozeChoice.CUSTOM -> R.string.slingshot_mc_snooze_custom
    },
)

@Composable
private fun ConversationCard(
    row: ConversationRow,
    cannedReplies: List<String>,
    onOpen: () -> Unit,
    onSnooze: () -> Unit,
    onMute: () -> Unit,
    onReplySent: () -> Unit,
) {
    val context = LocalContext.current
    val c = row.conversation
    var reply by remember(c.key) { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (row.photo != null) {
                        androidx.compose.foundation.Image(
                            bitmap = row.photo.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Text(
                            text = c.initial,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = c.conversationName.ifBlank {
                                stringResource(R.string.slingshot_mc_unknown_sender)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .semantics { contentDescription = "Unread" },
                        )
                        if (c.unreadCount != null && c.unreadCount > 1) {
                            Text(
                                text = c.unreadCount.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                    if (c.snippet.isNotBlank()) {
                        Text(
                            text = c.snippet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        AppIcon(
                            packageName = c.packageName,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape),
                        )
                        Text(
                            text = " " + c.appLabel + " · " + messageTime(c.time),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onSnooze) {
                    Text(stringResource(R.string.slingshot_mc_snooze))
                }
                TextButton(onClick = onMute) {
                    Text(stringResource(R.string.slingshot_mc_mute))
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
                        placeholder = { Text(stringResource(R.string.slingshot_mc_reply_hint)) },
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = reply.isNotBlank(),
                        onClick = {
                            val ok = MessageReplySender.sendReply(context, action, target, reply)
                            if (ok) {
                                reply = ""
                                val marked = MessageStore.markRead(context, c.latestId)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (marked) R.string.slingshot_mc_reply_sent
                                        else R.string.slingshot_mc_reply_mark_read_failed,
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onReplySent()
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.slingshot_mc_reply_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        Text(stringResource(R.string.slingshot_mc_send))
                    }
                }
                if (cannedReplies.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        cannedReplies.forEach { canned ->
                            OutlinedButton(onClick = { reply = canned }) {
                                Text(canned, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.slingshot_mc_no_reply),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onOpen) {
                        Text(stringResource(R.string.slingshot_mc_open_in_app))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val drawable = remember(packageName) {
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
    if (drawable != null) {
        androidx.compose.foundation.Image(
            painter = rememberDrawablePainter(drawable),
            contentDescription = null,
            modifier = modifier,
        )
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
