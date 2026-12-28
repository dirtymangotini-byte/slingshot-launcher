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
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.lawnchair.slingshot.home.MessageCentreShortcut
import app.lawnchair.slingshot.home.SlingshotHomePages
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.messages.MessageCentrePermissionActivity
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
 * Message centre: recent conversations from messaging apps, grouped by app, with an app icon
 * filter strip, local search, quick reply in a rounded sheet, snooze, mute and undo.
 * The list stays in memory only. Also used as a full home page.
 */
class SlingshotMessagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openArchive = intent?.getBooleanExtra(EXTRA_OPEN_ARCHIVE, false) == true
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                MessageCentreScreen(onClose = { finish() }, initialArchive = openArchive)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ARCHIVE = "open_message_archive"

        fun open(context: Context) {
            // 2.0.22: when the Message Centre is a home page, jump straight to it.
            if (app.lawnchair.slingshot.home.SlingshotHomePages.openMessages(context)) return
            val intent = Intent(context, SlingshotMessagesActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        /** 2.0.23: opens the message centre straight on the on-phone archive. */
        fun openArchive(context: Context) {
            val intent = Intent(context, SlingshotMessagesActivity::class.java)
                .putExtra(EXTRA_OPEN_ARCHIVE, true)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageCentreScreen(
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showPrivacy: Boolean = true,
    initialArchive: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var revision by remember { mutableStateOf(MessageStore.revision.get()) }
    var resumeTick by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<String?>(null) }
    var snoozeTarget by remember { mutableStateOf<Conversation?>(null) }
    var muteTarget by remember { mutableStateOf<Conversation?>(null) }
    var replyTarget by remember { mutableStateOf<ConversationRow?>(null) }
    // 2.0.23: on-phone message archive (stash) view.
    var showArchive by remember { mutableStateOf(initialArchive) }
    var stashQuery by remember { mutableStateOf("") }
    var stashTick by remember { mutableStateOf(0) }
    var stashStatus by remember { mutableStateOf("") }
    var showRetention by remember { mutableStateOf(false) }
    // 2.0.32: result line for the "Send test notification" button.
    var testStatus by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        // 2.0.35: the store listener only updates the list state. It must not bump the resume
        // counter, or the LaunchedEffect keyed on it reloads the store after every change.
        val listener = MessageStoreListener {
            revision = MessageStore.revision.get()
        }
        MessageStore.addListener(listener)
        onDispose { MessageStore.removeListener(listener) }
    }

    val enabled = remember(resumeTick) { IntegrationPrefs.messagesEnabled(context) }
    // 2.0.35: also refresh on MessageStore.revision. The home page has no Activity resume event,
    // so granting notification access in Android settings must refresh through the listener.
    val access = remember(resumeTick, revision) { IntegrationPrefs.notificationAccessGranted(context) }
    // 2.0.29: on open and after returning from Android settings, pick up messages that are
    // already active or archived so the list is not empty while the listener catches up.
    LaunchedEffect(enabled, access, resumeTick) {
        if (enabled) {
            MessageStore.reloadFromActive(context)
            // 2.0.30: rebind a lost listener and arm the watchdog every time the page shows.
            MessageCentreListenerWatchdog.sync(context)
        }
    }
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

    fun postTestNotification() {
        // Make sure the listener is connected, then post the test notification. The normal
        // listener path reads it like any other message notification and adds a row.
        MessageCentreListenerWatchdog.sync(context, rebindNow = true)
        val posted = MessageTestNotification.post(context)
        if (posted) {
            MessageStore.reloadFromActive(context)
            testStatus = context.getString(R.string.slingshot_mc_test_sent)
        } else {
            testStatus = context.getString(R.string.slingshot_mc_test_failed)
        }
        refresh()
    }

    val testPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            postTestNotification()
        } else {
            testStatus = context.getString(R.string.slingshot_mc_test_failed)
        }
    }

    fun sendTestNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            testPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            postTestNotification()
        }
    }

    fun openConversation(row: ConversationRow) {
        val sent = row.contentIntent?.let { intent -> runCatching { intent.send() }.isSuccess } ?: false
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
        val next = if (wholeApp) old.withApp(conversation.packageName, until) else old.withConversation(conversation.key, until)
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
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(if (showPrivacy) Modifier.statusBarsPadding() else Modifier)
                .then(if (showPrivacy) Modifier.navigationBarsPadding() else Modifier)
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.slingshot_mc_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (showPrivacy) {
                        Text(
                            text = stringResource(R.string.slingshot_mc_privacy_short),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = {
                    showArchive = !showArchive
                    stashStatus = ""
                    stashTick++
                }) {
                    Text(
                        stringResource(
                            if (showArchive) R.string.slingshot_mc_archive_back
                            else R.string.slingshot_mc_archive,
                        ),
                    )
                }
                IconButton(onClick = { MessageCentreShortcut.openSettings(context) }) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.slingshot_mc_settings))
                }
                if (onClose != null) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.slingshot_mc_close))
                    }
                }
            }

            if (enabled && access && !showArchive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = { sendTestNotification() }) {
                        Text(stringResource(R.string.slingshot_mc_send_test))
                    }
                    if (testStatus.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = testStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (enabled && access && snoozedCount > 0) {
                Text(
                    text = stringResource(R.string.slingshot_mc_snoozed_count, snoozedCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }

            if (showArchive) {
                val retention = remember(stashTick) { IntegrationPrefs.stashRetention(context) }
                val stash = remember(stashTick) { MessageStashStore.messages(context) }
                val shownStash = remember(stash, stashQuery) { MessageStash.search(stash, stashQuery) }
                OutlinedTextField(
                    value = stashQuery,
                    onValueChange = { stashQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.slingshot_mc_archive_search_hint)) },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { showRetention = true }) {
                        Text(stringResource(R.string.slingshot_mc_archive_retention_current, retentionLabel(retention)))
                    }
                    OutlinedButton(onClick = {
                        val saved = MessageStashFile.save(context, MessageStash.exportText(shownStash))
                        stashStatus = if (saved != null) {
                            context.getString(R.string.slingshot_mc_archive_exported, saved)
                        } else {
                            context.getString(R.string.slingshot_mc_archive_export_failed)
                        }
                    }) {
                        Text(stringResource(R.string.slingshot_mc_archive_export))
                    }
                    OutlinedButton(onClick = {
                        MessageStashStore.clear(context)
                        stashStatus = context.getString(R.string.slingshot_mc_archive_cleared)
                        stashTick++
                    }) {
                        Text(stringResource(R.string.slingshot_mc_archive_clear))
                    }
                }
                Text(
                    text = if (stashQuery.isBlank()) {
                        stringResource(R.string.slingshot_mc_archive_privacy)
                    } else {
                        stringResource(R.string.slingshot_mc_archive_count, shownStash.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                if (stashStatus.isNotEmpty()) {
                    Text(
                        text = stashStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                if (shownStash.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (stash.isEmpty()) R.string.slingshot_mc_archive_empty
                            else R.string.slingshot_mc_empty_search,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(shownStash, key = { it.time.toString() + "|" + it.id }) { message ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(packageName = message.packageName, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = message.conversationName.ifBlank { stringResource(R.string.slingshot_mc_unknown_sender) },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = messageTime(message.time),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = message.appLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = message.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
                    }
                }
            } else when {
                !enabled -> {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(24.dp))
                        Text(stringResource(R.string.slingshot_mc_disabled), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.slingshot_mc_disabled_help),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = {
                            IntegrationPrefs.setMessagesEnabled(context, true)
                            SlingshotHomePages.setVisible(context, news = null, messages = true)
                            if (!IntegrationPrefs.notificationAccessGranted(context)) {
                                MessageCentrePermissionActivity.open(context)
                            }
                            refresh()
                        }) {
                            Text(stringResource(R.string.slingshot_mc_turn_on))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { MessageCentrePermissionActivity.open(context) }) {
                            Text(stringResource(R.string.slingshot_mc_permission_page))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { MessageCentreShortcut.openSettings(context) }) {
                            Text(stringResource(R.string.slingshot_mc_settings))
                        }
                    }
                }
                !access -> {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(24.dp))
                        Text(stringResource(R.string.slingshot_mc_needs_access_title), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.slingshot_mc_needs_access),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { IntegrationPrefs.openNotificationAccess(context) }) {
                            Text(stringResource(R.string.slingshot_mc_grant_access))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { MessageCentrePermissionActivity.open(context) }) {
                            Text(stringResource(R.string.slingshot_mc_open_permission_page))
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = { Text(stringResource(R.string.slingshot_mc_search_hint)) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppFilterPill(
                            label = stringResource(R.string.slingshot_mc_filter_all),
                            selected = selectedApp == null,
                            packageName = null,
                            onClick = { selectedApp = null },
                        )
                        appChoices.forEach { (packageName, label) ->
                            AppFilterPill(
                                label = label,
                                selected = selectedApp == packageName,
                                packageName = packageName,
                                onClick = { selectedApp = packageName },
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            filteredRows.groupBy { it.conversation.packageName }.forEach { (pkg, group) ->
                                val label = group.first().conversation.appLabel
                                item(key = "header:$pkg") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AppIcon(packageName = pkg, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                group.forEach { row ->
                                    item(key = row.conversation.key) {
                                        ConversationRowCard(
                                            row = row,
                                            onOpen = { openConversation(row) },
                                            onReply = { replyTarget = row },
                                            onSnooze = { snoozeTarget = row.conversation },
                                            onMute = { muteTarget = row.conversation },
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 20.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        )
                                    }
                                }
                            }
                            item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showRetention) {
        AlertDialog(
            onDismissRequest = { showRetention = false },
            title = { Text(stringResource(R.string.slingshot_mc_archive_retention_title)) },
            text = {
                Column {
                    StashRetention.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    IntegrationPrefs.setStashRetention(context, option)
                                    showRetention = false
                                    stashTick++
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(
                                selected = IntegrationPrefs.stashRetention(context) == option,
                                onClick = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(retentionLabel(option))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRetention = false }) {
                    Text(stringResource(R.string.slingshot_mc_cancel))
                }
            },
        )
    }

    replyTarget?.let { row ->
        val c = row.conversation
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { replyTarget = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            QuickReplySheet(
                row = row,
                cannedReplies = cannedReplies,
                onOpen = {
                    replyTarget = null
                    openConversation(row)
                },
                onSent = {
                    replyTarget = null
                    refresh()
                },
                onDismiss = { replyTarget = null },
            )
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
                    TextButton(onClick = {
                        muteTarget = null
                        applyMute(conversation, wholeApp = false)
                    }) { Text(stringResource(R.string.slingshot_mc_mute_thread)) }
                    TextButton(onClick = {
                        muteTarget = null
                        applyMute(conversation, wholeApp = true)
                    }) { Text(stringResource(R.string.slingshot_mc_mute_app, conversation.appLabel)) }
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
private fun AppFilterPill(
    label: String,
    selected: Boolean,
    packageName: String?,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (packageName != null) {
                AppIcon(packageName = packageName, modifier = Modifier.size(18.dp))
            }
            Text(text = label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun ConversationRowCard(
    row: ConversationRow,
    onOpen: () -> Unit,
    onReply: () -> Unit,
    onSnooze: () -> Unit,
    onMute: () -> Unit,
) {
    val c = row.conversation
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (row.photo != null) {
                Image(
                    bitmap = row.photo.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = c.initial,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = c.conversationName.ifBlank { stringResource(R.string.slingshot_mc_unknown_sender) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = messageTime(c.time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = c.snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (c.unreadCount == null || c.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .semantics { contentDescription = "Unread" },
                    )
                }
            }
        }
        if (row.replyAction != null && row.replyTarget != null) {
            IconButton(onClick = onReply) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.slingshot_mc_reply),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        IconButton(onClick = onSnooze) {
            Icon(Icons.Outlined.Bedtime, contentDescription = stringResource(R.string.slingshot_mc_snooze))
        }
        IconButton(onClick = onMute) {
            Icon(Icons.Outlined.NotificationsOff, contentDescription = stringResource(R.string.slingshot_mc_mute))
        }
    }
}

@Composable
private fun QuickReplySheet(
    row: ConversationRow,
    cannedReplies: List<String>,
    onOpen: () -> Unit,
    onSent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = row.conversation
    var reply by remember(c.key) { mutableStateOf("") }
    val action = row.replyAction
    val target = row.replyTarget
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = c.conversationName.ifBlank { stringResource(R.string.slingshot_mc_unknown_sender) },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (c.snippet.isNotBlank()) {
            Text(
                text = c.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
        }
        if (action != null && target != null) {
            OutlinedTextField(
                value = reply,
                onValueChange = { reply = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text(stringResource(R.string.slingshot_mc_reply_hint)) },
            )
            if (cannedReplies.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cannedReplies.forEach { canned ->
                        OutlinedButton(
                            onClick = { reply = canned },
                            shape = RoundedCornerShape(50),
                        ) { Text(canned, maxLines = 1) }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.slingshot_mc_cancel))
                }
                Button(
                    enabled = reply.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    onClick = {
                        val ok = MessageReplySender.sendReply(context, action, target, reply)
                        if (ok) {
                            val marked = MessageStore.markRead(context, c.latestId)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (marked) R.string.slingshot_mc_reply_sent
                                    else R.string.slingshot_mc_reply_mark_read_failed,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onSent()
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
                OutlinedButton(onClick = onOpen, shape = RoundedCornerShape(50)) {
                    Text(stringResource(R.string.slingshot_mc_open_in_app))
                }
            }
        }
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
        (listOf(defaultChoice) + SnoozePlanner.defaultChoices().filterNot { it == defaultChoice }).distinct()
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
                    AppFilterPill(
                        label = stringResource(R.string.slingshot_mc_snooze_thread),
                        selected = !wholeApp,
                        packageName = null,
                        onClick = { wholeApp = false },
                    )
                    AppFilterPill(
                        label = stringResource(R.string.slingshot_mc_snooze_app, conversation.appLabel),
                        selected = wholeApp,
                        packageName = null,
                        onClick = { wholeApp = true },
                    )
                }
                Spacer(Modifier.height(6.dp))
                choices.forEach { choice ->
                    TextButton(onClick = {
                        onPick(wholeApp, SnoozePlanner.until(choice, System.currentTimeMillis()))
                    }) { Text(snoozeChoiceLabel(choice)) }
                }
                TextButton(onClick = {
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
                }) { Text(stringResource(R.string.slingshot_mc_snooze_custom)) }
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
private fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val drawable = remember(packageName) {
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
    if (drawable != null) {
        Image(
            painter = rememberDrawablePainter(drawable),
            contentDescription = null,
            modifier = modifier,
        )
    }
}

@Composable
private fun retentionLabel(retention: StashRetention): String = when (retention) {
    StashRetention.SEVEN_DAYS -> stringResource(R.string.slingshot_mc_archive_retention_7)
    StashRetention.THIRTY_DAYS -> stringResource(R.string.slingshot_mc_archive_retention_30)
    StashRetention.NINETY_DAYS -> stringResource(R.string.slingshot_mc_archive_retention_90)
    StashRetention.KEEP_ALL -> stringResource(R.string.slingshot_mc_archive_retention_all)
}

private fun messageTime(time: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = time }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))
    } else {
        SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(time))
    }
}
