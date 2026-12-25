package app.lawnchair.backup.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.lawnchair.backup.ui.RestoreNovaBackupViewModel.Event
import app.lawnchair.backup.ui.RestoreNovaBackupViewModel.State
import app.lawnchair.slingshot.nova.NovaBackupConverter.NovaBackupInfo
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.navigation.RestoreNovaBackup
import app.lawnchair.util.BackHandler
import app.lawnchair.util.restartLauncher
import com.android.launcher3.R
import java.util.Base64
import kotlinx.coroutines.flow.Flow

fun NavGraphBuilder.restoreNovaBackupGraph() {
    composable<RestoreNovaBackup> { backStackEntry ->
        val route: RestoreNovaBackup = backStackEntry.toRoute()
        val backupUri = remember {
            String(Base64.getDecoder().decode(route.base64Uri)).toUri()
        }
        val viewModel: RestoreNovaBackupViewModel = viewModel()
        DisposableEffect(key1 = null) {
            viewModel.init(backupUri)
            onDispose { }
        }
        RestoreNovaBackupScreen()
    }
}

@Composable
internal fun RestoreNovaBackupScreen(
    viewModel: RestoreNovaBackupViewModel = viewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle()

    CollectEvents(viewModel.events)

    PreferenceLayout(
        label = stringResource(id = R.string.restore_nova_backup),
        backArrowVisible = !LocalIsExpandedScreen.current,
    ) {
        when (val stateValue = state.value) {
            is State.Success -> {
                RestoreNovaBackupContent(
                    state = stateValue,
                    onRestore = viewModel::restore,
                )
            }

            is State.Loading -> RestoreNovaBackupLoading()

            is State.Error -> RestoreNovaBackupError(stateValue)
        }
    }
}

@Composable
internal fun ColumnScope.RestoreNovaBackupContent(
    state: State.Success,
    onRestore: () -> Unit,
) {
    if (state.isRestoring) {
        BackHandler {}
    }

    BackupInfoGroup(state.info)

    if (state.restoreError != null) {
        PreferenceGroup(heading = stringResource(R.string.nova_import_restore_failed)) {
            PreferenceTemplate(
                title = { Text(text = stringResource(R.string.nova_import_restore_failed)) },
                description = { Text(text = state.restoreError) },
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .padding(horizontal = 16.dp),
    ) {
        Button(
            onClick = onRestore,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(),
            enabled = !state.isRestoring,
        ) {
            Text(text = stringResource(id = R.string.action_restore))
        }
    }

    ImportLogSection(log = state.log, startExpanded = state.restoreError != null)
}

@Composable
private fun BackupInfoGroup(info: NovaBackupInfo) {
    PreferenceGroup {
        if (info.columns != null && info.rows != null) {
            BackupInfoStringPreference(
                R.string.nova_grid_label,
                stringResource(R.string.nova_grid_value, info.columns, info.rows),
            )
        }
        BackupInfoIntPreference(R.string.nova_dock_label, info.hotseatCount)
        BackupInfoIntPreference(R.string.nova_app_label, info.appCount)
        BackupInfoIntPreference(R.string.nova_widget_label, info.widgetCount)
        BackupInfoIntPreference(R.string.nova_folder_label, info.folderCount)
        BackupInfoIntPreference(R.string.nova_shortcut_label, info.shortcutCount)
        BackupInfoStringPreference(R.string.nova_icon_pack_label, info.iconPackLabel)
        BackupInfoIntPreference(R.string.nova_deep_shortcut_label, info.deepShortcutCount)
        BackupInfoIntPreference(R.string.nova_page_label, info.pageCount)
        if (info.skippedNovaOwn > 0) {
            BackupInfoIntPreference(R.string.nova_skipped_nova_label, info.skippedNovaOwn)
        }
        if (info.skippedUnknown > 0) {
            BackupInfoIntPreference(R.string.nova_skipped_unknown_label, info.skippedUnknown)
        }
        if (info.skippedDrawerGroup > 0) {
            BackupInfoIntPreference(R.string.nova_skipped_drawer_group_label, info.skippedDrawerGroup)
        }
    }
    if (info.mapped.isNotEmpty()) {
        PreferenceGroup(heading = stringResource(R.string.nova_import_mapped_heading)) {
            info.mapped.forEach { entry ->
                PreferenceTemplate(
                    title = { Text(text = entry) },
                    description = { Text(text = stringResource(R.string.nova_import_mapped_badge)) },
                )
            }
        }
    }
    if (info.notDecoded.isNotEmpty()) {
        PreferenceGroup(heading = stringResource(R.string.nova_import_not_decoded_heading)) {
            info.notDecoded.forEach { entry ->
                PreferenceTemplate(
                    title = { Text(text = entry) },
                    description = { Text(text = stringResource(R.string.nova_import_not_decoded_badge)) },
                )
            }
        }
    }
}

/**
 * Expandable import log with Copy, Save to .txt and Share. [startExpanded] is true after a
 * failure so the reason and the log are visible at once.
 */
@Composable
private fun ImportLogSection(log: String, startExpanded: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(startExpanded) }
    LaunchedEffect(startExpanded) {
        if (startExpanded) expanded = true
    }
    val context = LocalContext.current

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val saved = runCatching {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("No output stream for the picked file")
            stream.use { it.write(log.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        Toast.makeText(
            context,
            if (saved) R.string.nova_import_log_saved else R.string.nova_import_log_save_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    PreferenceGroup {
        ClickablePreference(
            label = stringResource(R.string.nova_import_log),
            subtitle = stringResource(R.string.nova_import_log_desc),
            iconResource = R.drawable.ic_about,
            onClick = { expanded = !expanded },
        )
    }

    if (expanded) {
        PreferenceGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = log.ifEmpty { "…" },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val copied = runCatching {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    ?: error("No clipboard service")
                                clipboard.setPrimaryClip(ClipData.newPlainText("Nova import log", log))
                            }.isSuccess
                            Toast.makeText(
                                context,
                                if (copied) R.string.nova_import_log_copied else R.string.nova_import_log_copy_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.nova_import_log_copy))
                    }
                    OutlinedButton(
                        onClick = {
                            saveLauncher.launch(context.getString(R.string.nova_import_log_file_name))
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.nova_import_log_save))
                    }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.nova_import_log_share_subject))
                                putExtra(Intent.EXTRA_TEXT, log)
                            }
                            val chooser = Intent.createChooser(send, context.getString(R.string.nova_import_log_share_title))
                            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(chooser) }
                                .onFailure {
                                    Toast.makeText(context, R.string.nova_import_log_share_failed, Toast.LENGTH_SHORT).show()
                                }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.nova_import_log_share))
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupInfoIntPreference(@StringRes labelRes: Int, value: Int?) {
    if (value != null && value > 0) {
        PreferenceTemplate(
            title = { Text(text = stringResource(labelRes)) },
            description = { Text(text = value.toString()) },
        )
    }
}

@Composable
private fun BackupInfoStringPreference(@StringRes labelRes: Int, value: String?) {
    if (!value.isNullOrEmpty()) {
        PreferenceTemplate(
            title = { Text(text = stringResource(labelRes)) },
            description = { Text(text = value) },
        )
    }
}

@Composable
private fun RestoreNovaBackupLoading() {
    Box(modifier = Modifier.fillMaxSize()) {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun ColumnScope.RestoreNovaBackupError(state: State.Error) {
    PreferenceGroup(heading = stringResource(R.string.nova_import_failed)) {
        PreferenceTemplate(
            title = { Text(text = stringResource(R.string.nova_import_failed)) },
            description = { Text(text = state.message) },
        )
    }
    ImportLogSection(log = state.log, startExpanded = true)
}

@Composable
private fun CollectEvents(events: Flow<Event>) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        events.collect { event ->
            when (event) {
                is Event.RestoreSuccess -> {
                    Toast.makeText(context, R.string.backup_restore_success, Toast.LENGTH_SHORT)
                        .show()
                    restartLauncher(context)
                }

                is Event.RestoreError -> {
                    Toast.makeText(context, R.string.backup_restore_error, Toast.LENGTH_SHORT)
                        .show()
                }
            }
        }
    }
}

@Composable
fun restoreNovaBackupOpener(): () -> Unit {
    val navController = LocalNavController.current

    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val uri = it.data?.data ?: return@rememberLauncherForActivityResult

            val base64Uri = Base64.getEncoder().encodeToString(uri.toString().toByteArray())
            navController.navigate(RestoreNovaBackup(base64Uri))
        }

    return {
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .let { request.launch(it) }
    }
}
