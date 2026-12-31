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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.usage.ActivityKind
import app.lawnchair.usage.AutomationRule
import app.lawnchair.usage.AutomationRuleStore
import app.lawnchair.usage.AutomationRules
import app.lawnchair.usage.ConditionType
import app.lawnchair.usage.KnownSignalsStore
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PlaceStore
import app.lawnchair.usage.SlingshotUsage
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleStore
import app.lawnchair.usage.PredictionRules
import app.lawnchair.usage.RingerState
import app.lawnchair.usage.RotationState
import app.lawnchair.usage.RuleActionType
import app.lawnchair.usage.RuleCondition
import app.lawnchair.usage.RuleEvalContext
import app.lawnchair.usage.RuleEvaluation
import app.lawnchair.usage.RuleSignals
import app.lawnchair.usage.TimeRange
import app.lawnchair.usage.UsageStore
import com.android.launcher3.R
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.Locale

private data class BuilderApp(val key: String, val label: String)

private fun builderApps(context: Context): List<BuilderApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching {
        pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val activity = ri.activityInfo ?: return@mapNotNull null
            val key = ComponentName(activity.packageName, activity.name).flattenToString() +
                "#" + Process.myUserHandle().hashCode()
            BuilderApp(key, runCatching { ri.loadLabel(pm).toString() }.getOrDefault(activity.packageName))
        }.distinctBy { it.key }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }.getOrDefault(emptyList())
}

private fun evaluateNow(context: Context, rule: AutomationRule): RuleEvaluation {
    val usage = UsageStore.getInstance(context)
    val now = System.currentTimeMillis()
    val events = usage.getEvents()
    val place = RuleSignals.currentPlaceModel(context, events, now)
    val evalContext = RuleSignals.collect(
        context = context,
        rules = listOf(rule),
        recentApps = usage.getLastLaunch(),
        nowMillis = now,
        place = place?.label,
        placeId = place?.id,
        placeName = place?.name,
    )
    return AutomationRules.evaluate(rule, evalContext)
}

@Composable
private fun RuleInfo(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Rules screen: custom rules with real conditions, a first-match priority order, and tests. */
@Composable
fun AutomationRulesPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { AutomationRuleStore.getInstance(context) }
    val legacyStore = remember { PredictionRuleStore.getInstance(context) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { runCatching { store.reload() } }
    DisposableEffect(store) {
        val listener: () -> Unit = { tick++ }
        store.addListener(listener)
        onDispose { store.removeListener(listener) }
    }
    val rules = remember(tick) { store.rules }
    val legacy = remember(tick) { legacyStore.rules }
    val apps = remember { builderApps(context) }
    val labelOf: (String) -> String = { key -> predictionAppLabel(context, key) }

    var builderOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf(0L) }
    var draftName by remember { mutableStateOf("") }
    var draftEnabled by remember { mutableStateOf(true) }
    var draftConditions by remember { mutableStateOf(emptyList<RuleCondition>()) }
    var draftAction by remember { mutableStateOf(RuleActionType.SUGGEST) }
    var draftApps by remember { mutableStateOf(emptyList<String>()) }
    var draftTest by remember { mutableStateOf<String?>(null) }
    var builderError by remember { mutableStateOf<String?>(null) }
    var showTypePicker by remember { mutableStateOf(false) }
    var conditionType by remember { mutableStateOf<ConditionType?>(null) }
    var editingCondition by remember { mutableStateOf(-1) }
    var showActionAppPicker by remember { mutableStateOf(false) }
    var testingRule by remember { mutableStateOf<AutomationRule?>(null) }

    fun openBuilder(rule: AutomationRule?) {
        editingId = rule?.id ?: 0L
        draftName = rule?.name.orEmpty()
        draftEnabled = rule?.enabled ?: true
        draftConditions = rule?.conditions.orEmpty()
        draftAction = rule?.action ?: RuleActionType.SUGGEST
        draftApps = rule?.actionApps.orEmpty()
        draftTest = null
        builderError = null
        builderOpen = true
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_app_rules_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = "Your rules") {
            RuleInfo(
                title = "First matching rule wins",
                body = "Rules are checked from top to bottom. The first enabled rule whose conditions all match sets the action for predictions and widgets.",
            )
            RuleInfo(
                title = "All data stays on the phone",
                body = "Rules use time, days, Wi-Fi, Bluetooth, charging, audio, screen, rotation and optional activity or calendar access. No network use.",
            )
            OutlinedButton(
                onClick = { openBuilder(null) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.slingshot_app_rule_add))
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_app_rules_list_heading)) {
            if (rules.isEmpty()) {
                RuleInfo(
                    title = "No custom rules yet",
                    body = "Add a rule with one or more conditions. For example: weekdays, 7am to 9am, on Wi-Fi at home: suggest Gmail and Slack.",
                )
            } else {
                rules.forEachIndexed { index, rule ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${index + 1}. " + AutomationRules.describeRule(rule, labelOf),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { enabled ->
                                    store.setEnabled(rule, enabled)
                                    tick++
                                },
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { openBuilder(rule) }) { Text("Edit") }
                            TextButton(onClick = { testingRule = rule }) { Text("Test now") }
                            TextButton(onClick = {
                                store.delete(rule.id)
                                tick++
                            }) { Text(stringResource(R.string.slingshot_app_rule_delete)) }
                            TextButton(enabled = index > 0, onClick = { store.move(rule.id, true); tick++ }) {
                                Text("Up")
                            }
                            TextButton(enabled = index < rules.lastIndex, onClick = { store.move(rule.id, false); tick++ }) {
                                Text("Down")
                            }
                        }
                    }
                }
            }
        }

        if (legacy.isNotEmpty()) {
            PreferenceGroup(heading = "Simple app rules") {
                RuleInfo(
                    title = "Older simple rules still apply",
                    body = "These rules still work with custom rules. Turn one off or delete it, or add a custom rule for more conditions.",
                )
                legacy.forEach { rule ->
                    LegacyRuleRow(
                        context = context,
                        rule = rule,
                        onEnabled = { enabled ->
                            legacyStore.setEnabled(rule, enabled)
                            tick++
                        },
                        onDelete = {
                            legacyStore.delete(rule.id)
                            tick++
                        },
                    )
                }
            }
        }
    }

    if (builderOpen) {
        AlertDialog(
            onDismissRequest = { builderOpen = false },
            title = { Text(if (editingId == 0L) "New rule" else "Edit rule") },
            text = {
                Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it; builderError = null },
                        label = { Text("Rule name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Conditions (all must match):",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
                    if (draftConditions.isEmpty()) {
                        Text(
                            text = "No conditions yet. Add at least one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    draftConditions.forEachIndexed { index, condition ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = AutomationRules.describeCondition(condition, labelOf),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f).clickable {
                                    editingCondition = index
                                    conditionType = condition.type
                                },
                            )
                            TextButton(onClick = {
                                draftConditions = draftConditions.filterIndexed { i, _ -> i != index }
                                draftTest = null
                            }) { Text("Remove") }
                        }
                    }
                    Row {
                        TextButton(onClick = {
                            editingCondition = -1
                            showTypePicker = true
                            builderError = null
                        }) { Text("Add condition") }
                    }
                    Text(
                        text = "Action:",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    Row {
                        TextButton(onClick = {
                            draftAction = RuleActionType.SUGGEST
                            draftTest = null
                        }) { Text((if (draftAction == RuleActionType.SUGGEST) "✓ " else "") + "Suggest apps") }
                        TextButton(onClick = {
                            draftAction = RuleActionType.HIDE
                            draftTest = null
                        }) { Text((if (draftAction == RuleActionType.HIDE) "✓ " else "") + "Hide apps") }
                    }
                    OutlinedButton(
                        onClick = { showActionAppPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (draftApps.isEmpty()) "Pick apps"
                            else "Apps: " + draftApps.joinToString(", ") { labelOf(it) },
                        )
                    }
                    Text(
                        text = when (draftAction) {
                            RuleActionType.SUGGEST -> "When this rule matches, these apps go to the top of Predicted and the predicted widget."
                            RuleActionType.HIDE -> "When this rule matches, these apps are hidden from Predicted, Most used and both widgets."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    builderError?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    draftTest?.let { result ->
                        Text(
                            text = result,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Row(modifier = Modifier.padding(top = 6.dp)) {
                        TextButton(onClick = {
                            val candidate = AutomationRule(
                                id = editingId,
                                name = draftName,
                                enabled = draftEnabled,
                                conditions = draftConditions,
                                action = draftAction,
                                actionApps = draftApps,
                            )
                            val normalized = AutomationRules.normalize(candidate)
                            if (normalized == null) {
                                draftTest = "Add at least one condition and one app before testing."
                            } else {
                                draftTest = AutomationRules.describeRule(normalized, labelOf) + ". " +
                                    evaluateNow(context, normalized).explanation()
                            }
                        }) { Text("Test now") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val candidate = AutomationRule(
                        id = editingId,
                        name = draftName,
                        enabled = draftEnabled,
                        priority = rules.firstOrNull { it.id == editingId }?.priority ?: rules.size,
                        conditions = draftConditions,
                        action = draftAction,
                        actionApps = draftApps,
                    )
                    val normalized = AutomationRules.normalize(candidate)
                    if (normalized == null) {
                        builderError = "Add at least one condition and at least one app."
                    } else {
                        if (editingId == 0L) store.add(normalized) else store.update(normalized)
                        tick++
                        builderOpen = false
                    }
                }) { Text(stringResource(R.string.slingshot_app_rule_save)) }
            },
            dismissButton = { TextButton(onClick = { builderOpen = false }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }

    if (showTypePicker) {
        val options = listOf(
            "Time range" to ConditionType.TIME_RANGE,
            "Days of the week" to ConditionType.DAYS,
            "Place (home, work, or a named place)" to ConditionType.PLACE,
            "Wi-Fi" to ConditionType.WIFI,
            "Bluetooth" to ConditionType.BLUETOOTH,
            "Charging and battery" to ConditionType.CHARGING,
            "Audio (headphones, media)" to ConditionType.AUDIO,
            "Ringer and Do Not Disturb" to ConditionType.RINGER,
            "Activity (walking, running, driving, still)" to ConditionType.ACTIVITY,
            "Screen (on, just unlocked)" to ConditionType.SCREEN,
            "After an app" to ConditionType.AFTER_APP,
            "Calendar event in progress" to ConditionType.CALENDAR,
            "Rotation (portrait, landscape)" to ConditionType.ROTATION,
        )
        AlertDialog(
            onDismissRequest = { showTypePicker = false },
            title = { Text("Add a condition") },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    options.forEach { (label, type) ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                showTypePicker = false
                                conditionType = type
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTypePicker = false }) { Text("Cancel") } },
        )
    }

    conditionType?.let { type ->
        val existing = draftConditions.getOrNull(editingCondition)
        ConditionEditorDialog(
            type = type,
            initial = existing?.takeIf { it.type == type },
            apps = apps,
            labelOf = labelOf,
            onDismiss = { conditionType = null },
            onSave = { condition ->
                draftConditions = if (editingCondition in draftConditions.indices) {
                    draftConditions.mapIndexed { index, old -> if (index == editingCondition) condition else old }
                } else {
                    draftConditions + condition
                }
                draftTest = null
                builderError = null
                conditionType = null
                editingCondition = -1
            },
        )
    }

    if (showActionAppPicker) {
        AppMultiPickerDialog(
            apps = apps,
            selected = draftApps,
            onDismiss = { showActionAppPicker = false },
            onSave = { selected ->
                draftApps = selected
                draftTest = null
                builderError = null
                showActionAppPicker = false
            },
        )
    }

    testingRule?.let { rule ->
        val evaluation = remember(rule.id, rule.conditions, rule.action, rule.actionApps) {
            evaluateNow(context, rule)
        }
        AlertDialog(
            onDismissRequest = { testingRule = null },
            title = { Text("Test rule now") },
            text = {
                Column {
                    Text(
                        text = AutomationRules.describeRule(rule, labelOf),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = evaluation.explanation(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { testingRule = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun LegacyRuleRow(
    context: Context,
    rule: PredictionRule,
    onEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = predictionAppLabel(context, rule.appKey), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = PredictionRules.describeRule(rule) + if (rule.enabled) "" else " (off)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = rule.enabled, onCheckedChange = onEnabled)
        TextButton(onClick = onDelete) { Text(stringResource(R.string.slingshot_app_rule_delete)) }
    }
}

@Composable
private fun AppMultiPickerDialog(
    apps: List<BuilderApp>,
    selected: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var picked by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick apps") },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                apps.forEach { app ->
                    val on = app.key in picked
                    Text(
                        text = (if (on) "✓ " else "") + app.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable {
                            picked = if (on) picked - app.key else picked + app.key
                        }.padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(picked) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = (if (selected) "✓ " else "") + label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TimeAdjustRow(
    title: String,
    minute: Int,
    canUp: Boolean,
    onChange: (Int) -> Unit,
) {
    Text(text = "$title ${AutomationRules.formatTimePlain(minute)}", style = MaterialTheme.typography.bodyMedium)
    Row {
        TextButton(onClick = { onChange((minute - 30).coerceAtLeast(0)) }) { Text("-30 min") }
        TextButton(onClick = { onChange((minute + 30).coerceAtMost(24 * 60)) }) { Text("+30 min") }
    }
}

@Composable
private fun PermissionNote(
    context: Context,
    permission: String,
    plainText: String,
    onChanged: () -> Unit,
) {
    var granted by remember { mutableStateOf(RuleSignals.hasPermission(context, permission)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        onChanged()
    }
    Text(
        text = if (granted) plainText + " Permission: granted."
        else plainText + " Permission: not granted. The condition does not match until you allow it.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
    if (!granted) {
        TextButton(onClick = { launcher.launch(permission) }) { Text("Allow") }
    }
}

@Composable
private fun ConditionEditorDialog(
    type: ConditionType,
    initial: RuleCondition?,
    apps: List<BuilderApp>,
    labelOf: (String) -> String,
    onDismiss: () -> Unit,
    onSave: (RuleCondition) -> Unit,
) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var namesTick by remember { mutableIntStateOf(0) }
    val wifiNames = remember(type, namesTick) {
        if (type == ConditionType.WIFI) KnownSignalsStore.wifiNames(context) else emptyList()
    }
    val bluetoothNames = remember(type, namesTick) {
        if (type == ConditionType.BLUETOOTH) KnownSignalsStore.bluetoothNames(context) else emptyList()
    }

    var ranges by remember(type, initial) {
        mutableStateOf(
            initial?.timeRanges?.ifEmpty { null }
                ?: listOf(TimeRange(PredictionRules.DEFAULT_START_MINUTE, PredictionRules.DEFAULT_END_MINUTE)),
        )
    }
    var days by remember(type, initial) {
        mutableStateOf(initial?.days?.ifEmpty { null } ?: AutomationRules.WEEKDAYS)
    }
    var place by remember(type, initial) {
        mutableStateOf(initial?.place ?: PlaceLabel.HOME)
    }
    var placeId by remember(type, initial) { mutableStateOf(initial?.placeId.orEmpty()) }
    var placeName by remember(type, initial) { mutableStateOf(initial?.placeName.orEmpty()) }
    val learnedPlaces = remember(type, namesTick) {
        if (type == ConditionType.PLACE) {
            val usage = UsageStore.getInstance(context)
            PlaceStore.getInstance(context).apply(
                SlingshotUsage.learnPlaces(usage.getEvents(), ZoneId.systemDefault()),
            )
        } else {
            emptyList()
        }
    }
    var option by remember(type, initial) {
        mutableStateOf(
            initial?.option.orEmpty().ifBlank {
                when (type) {
                    ConditionType.WIFI -> RuleCondition.WIFI_ANY
                    ConditionType.BLUETOOTH -> RuleCondition.BLUETOOTH_ANY_AUDIO
                    ConditionType.CHARGING -> RuleCondition.CHARGING_YES
                    ConditionType.AUDIO -> RuleCondition.AUDIO_HEADPHONES
                    ConditionType.RINGER -> RuleCondition.RINGER_RING
                    ConditionType.ACTIVITY -> RuleCondition.ACTIVITY_WALKING
                    ConditionType.SCREEN -> RuleCondition.SCREEN_ON
                    ConditionType.ROTATION -> RuleCondition.ROTATION_PORTRAIT
                    else -> ""
                }
            },
        )
    }
    var device by remember(type, initial) { mutableStateOf(initial?.device.orEmpty()) }
    var number by remember(type, initial) { mutableStateOf(initial?.number?.takeIf { it > 0 } ?: 20) }
    var appKey by remember(type, initial) { mutableStateOf(initial?.appKey.orEmpty()) }
    var minutes by remember(type, initial) { mutableStateOf(initial?.minutes ?: 5) }

    val title = when (type) {
        ConditionType.TIME_RANGE -> "Time range"
        ConditionType.DAYS -> "Days of the week"
        ConditionType.PLACE -> "Place"
        ConditionType.WIFI -> "Wi-Fi"
        ConditionType.BLUETOOTH -> "Bluetooth"
        ConditionType.CHARGING -> "Charging and battery"
        ConditionType.AUDIO -> "Audio"
        ConditionType.RINGER -> "Ringer and Do Not Disturb"
        ConditionType.ACTIVITY -> "Activity"
        ConditionType.SCREEN -> "Screen"
        ConditionType.AFTER_APP -> "After an app"
        ConditionType.CALENDAR -> "Calendar"
        ConditionType.ROTATION -> "Rotation"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when (type) {
                    ConditionType.TIME_RANGE -> {
                        Text(
                            text = "One or more time ranges. All must match this condition if you add more than one range. A range can cross midnight, for example 10pm to 6am.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ranges.forEachIndexed { index, range ->
                            TimeAdjustRow("Start", range.startMinute, true) { value ->
                                ranges = ranges.mapIndexed { i, old ->
                                    if (i == index) old.copy(startMinute = value.coerceAtMost(24 * 60 - 1)) else old
                                }
                            }
                            TimeAdjustRow("End", range.endMinute, true) { value ->
                                ranges = ranges.mapIndexed { i, old ->
                                    if (i == index) old.copy(endMinute = value.coerceAtLeast(1)) else old
                                }
                            }
                            if (ranges.size > 1) {
                                TextButton(onClick = { ranges = ranges.filterIndexed { i, _ -> i != index } }) {
                                    Text("Remove this range")
                                }
                            }
                        }
                        TextButton(onClick = {
                            ranges = ranges + TimeRange(18 * 60, 20 * 60)
                        }) { Text("Add another range") }
                    }
                    ConditionType.DAYS -> {
                        Text(text = "Quick picks", style = MaterialTheme.typography.bodyMedium)
                        Row {
                            TextButton(onClick = { days = AutomationRules.WEEKDAYS }) { Text("Weekdays") }
                            TextButton(onClick = { days = AutomationRules.WEEKEND }) { Text("Weekends") }
                            TextButton(onClick = { days = AutomationRules.EVERY_DAY }) { Text("Every day") }
                        }
                        DayOfWeek.entries.forEach { day ->
                            ChoiceRow(AutomationRules.dayName(day), day in days) {
                                days = if (day in days) days - day else days + day
                            }
                        }
                    }
                    ConditionType.PLACE -> {
                        Text(
                            text = "Uses places learned on this phone and the Use location for predictions setting. Location is read only when this rule is checked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PermissionNote(
                            context = context,
                            permission = Manifest.permission.ACCESS_COARSE_LOCATION,
                            plainText = "Places need location permission. Nothing leaves the phone.",
                            onChanged = { namesTick++ },
                        )
                        if (learnedPlaces.isEmpty()) {
                            Text(
                                text = "No learned places yet. Turn on location and open apps at a place to learn it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        learnedPlaces.forEach { learned ->
                            ChoiceRow("At ${learned.name}", placeId == learned.id) {
                                place = learned.label
                                placeId = learned.id
                                placeName = learned.name
                                error = null
                            }
                        }
                        if (learnedPlaces.none { it.label == PlaceLabel.HOME }) {
                            ChoiceRow("At home", placeId.isBlank() && place == PlaceLabel.HOME) {
                                place = PlaceLabel.HOME; placeId = ""; placeName = ""; error = null
                            }
                        }
                        if (learnedPlaces.none { it.label == PlaceLabel.WORK }) {
                            ChoiceRow("At work", placeId.isBlank() && place == PlaceLabel.WORK) {
                                place = PlaceLabel.WORK; placeId = ""; placeName = ""; error = null
                            }
                        }
                        ChoiceRow("At another learned place", placeId.isBlank() && place == PlaceLabel.OTHER) {
                            place = PlaceLabel.OTHER; placeId = ""; placeName = ""; error = null
                        }
                    }
                    ConditionType.WIFI -> {
                        ChoiceRow("A given network is connected", option == RuleCondition.WIFI_SPECIFIC) {
                            option = RuleCondition.WIFI_SPECIFIC
                        }
                        if (option == RuleCondition.WIFI_SPECIFIC) {
                            OutlinedTextField(
                                value = device,
                                onValueChange = { device = it; error = null },
                                label = { Text("Network name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Current network and networks seen before. Connect to Wi-Fi to see its name here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            wifiNames.forEach { name ->
                                Text(
                                    text = (if (device.equals(name, ignoreCase = true)) "✓ " else "") + name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        device = name
                                        error = null
                                        namesTick++
                                    }.padding(vertical = 8.dp),
                                )
                            }
                        }
                        ChoiceRow("Any Wi-Fi", option == RuleCondition.WIFI_ANY) { option = RuleCondition.WIFI_ANY }
                        ChoiceRow("Mobile data instead of Wi-Fi", option == RuleCondition.WIFI_MOBILE) {
                            option = RuleCondition.WIFI_MOBILE
                        }
                    }
                    ConditionType.BLUETOOTH -> {
                        PermissionNote(
                            context = context,
                            permission = Manifest.permission.BLUETOOTH_CONNECT,
                            plainText = "Slingshot needs Bluetooth permission to see the names of paired and connected devices. It does not scan for new devices.",
                            onChanged = { namesTick++ },
                        )
                        ChoiceRow("A given device is connected", option == RuleCondition.BLUETOOTH_SPECIFIC) {
                            option = RuleCondition.BLUETOOTH_SPECIFIC
                        }
                        if (option == RuleCondition.BLUETOOTH_SPECIFIC) {
                            OutlinedTextField(
                                value = device,
                                onValueChange = { device = it; error = null },
                                label = { Text("Device name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (bluetoothNames.isEmpty()) {
                                Text(
                                    text = "No paired device names yet. Pair or connect a device and allow Bluetooth to see it here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            bluetoothNames.forEach { name ->
                                Text(
                                    text = (if (device.equals(name, ignoreCase = true)) "✓ " else "") + name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        device = name
                                        error = null
                                        namesTick++
                                    }.padding(vertical = 8.dp),
                                )
                            }
                        }
                        ChoiceRow("Any Bluetooth audio", option == RuleCondition.BLUETOOTH_ANY_AUDIO) {
                            option = RuleCondition.BLUETOOTH_ANY_AUDIO
                        }
                        ChoiceRow("Nothing connected", option == RuleCondition.BLUETOOTH_NONE) {
                            option = RuleCondition.BLUETOOTH_NONE
                        }
                    }
                    ConditionType.CHARGING -> {
                        ChoiceRow("Charging", option == RuleCondition.CHARGING_YES) { option = RuleCondition.CHARGING_YES }
                        ChoiceRow("Not charging", option == RuleCondition.CHARGING_NO) { option = RuleCondition.CHARGING_NO }
                        ChoiceRow("Battery below a chosen percentage", option == RuleCondition.CHARGING_BELOW) {
                            option = RuleCondition.CHARGING_BELOW
                        }
                        ChoiceRow("Battery above a chosen percentage", option == RuleCondition.CHARGING_ABOVE) {
                            option = RuleCondition.CHARGING_ABOVE
                        }
                        if (option == RuleCondition.CHARGING_BELOW || option == RuleCondition.CHARGING_ABOVE) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { number = (number - 5).coerceIn(0, 100) }) { Text("-5%") }
                                Text(text = "$number%", style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = { number = (number + 5).coerceIn(0, 100) }) { Text("+5%") }
                            }
                        }
                        ChoiceRow("Battery saver on", option == RuleCondition.CHARGING_SAVER) {
                            option = RuleCondition.CHARGING_SAVER
                        }
                    }
                    ConditionType.AUDIO -> {
                        ChoiceRow("Headphones or earbuds connected", option == RuleCondition.AUDIO_HEADPHONES) {
                            option = RuleCondition.AUDIO_HEADPHONES
                        }
                        ChoiceRow("Media playing", option == RuleCondition.AUDIO_MEDIA) { option = RuleCondition.AUDIO_MEDIA }
                    }
                    ConditionType.RINGER -> {
                        ChoiceRow("Phone silent", option == RuleCondition.RINGER_SILENT) { option = RuleCondition.RINGER_SILENT }
                        ChoiceRow("Phone on vibrate", option == RuleCondition.RINGER_VIBRATE) { option = RuleCondition.RINGER_VIBRATE }
                        ChoiceRow("Phone on ring", option == RuleCondition.RINGER_RING) { option = RuleCondition.RINGER_RING }
                        ChoiceRow("Do Not Disturb on", option == RuleCondition.RINGER_DND) { option = RuleCondition.RINGER_DND }
                    }
                    ConditionType.ACTIVITY -> {
                        PermissionNote(
                            context = context,
                            permission = Manifest.permission.ACTIVITY_RECOGNITION,
                            plainText = "Slingshot needs activity permission to read walking, running, driving and still from the phone's motion sensor. It is off by default. It uses no location and no continuous tracking.",
                            onChanged = {},
                        )
                        ActivityKind.entries.forEach { activity ->
                            ChoiceRow(
                                when (activity) {
                                    ActivityKind.WALKING -> "Walking"
                                    ActivityKind.RUNNING -> "Running"
                                    ActivityKind.DRIVING -> "Driving"
                                    ActivityKind.STILL -> "Still"
                                },
                                option == activity.key,
                            ) { option = activity.key }
                        }
                        Text(
                            text = "Activity is worked out from motion sensor events only while this condition is used. No polling and no wake locks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    ConditionType.SCREEN -> {
                        ChoiceRow("Phone just unlocked", option == RuleCondition.SCREEN_JUST_UNLOCKED) {
                            option = RuleCondition.SCREEN_JUST_UNLOCKED
                        }
                        ChoiceRow("Screen on", option == RuleCondition.SCREEN_ON) { option = RuleCondition.SCREEN_ON }
                    }
                    ConditionType.AFTER_APP -> {
                        Text(
                            text = "Matches when the chosen app was opened from Slingshot in the last few minutes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (appKey.isBlank()) "No app picked yet" else "App: " + labelOf(appKey),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { minutes = (minutes - 1).coerceAtLeast(1) }) { Text("-1 min") }
                            Text(text = "Last $minutes minutes", style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { minutes = (minutes + 1).coerceAtMost(120) }) { Text("+1 min") }
                        }
                        Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            apps.forEach { app ->
                                Text(
                                    text = (if (app.key == appKey) "✓ " else "") + app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        appKey = app.key
                                        error = null
                                    }.padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                    ConditionType.CALENDAR -> {
                        PermissionNote(
                            context = context,
                            permission = Manifest.permission.READ_CALENDAR,
                            plainText = "Slingshot needs calendar permission to check if an event is in progress. It reads only the event start and end time to answer yes or no. It is off by default and does not send event details anywhere.",
                            onChanged = {},
                        )
                        Text(
                            text = "Matches while a calendar event is in progress.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    ConditionType.ROTATION -> {
                        ChoiceRow("Portrait", option == RuleCondition.ROTATION_PORTRAIT) {
                            option = RuleCondition.ROTATION_PORTRAIT
                        }
                        ChoiceRow("Landscape", option == RuleCondition.ROTATION_LANDSCAPE) {
                            option = RuleCondition.ROTATION_LANDSCAPE
                        }
                    }
                }
                error?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val condition = when (type) {
                    ConditionType.TIME_RANGE -> RuleCondition(ConditionType.TIME_RANGE, timeRanges = ranges)
                    ConditionType.DAYS -> RuleCondition(ConditionType.DAYS, days = days)
                    ConditionType.PLACE -> RuleCondition(
                        ConditionType.PLACE,
                        place = place,
                        placeId = placeId.trim(),
                        placeName = placeName.trim(),
                    )
                    ConditionType.WIFI -> RuleCondition(ConditionType.WIFI, option = option, device = device.trim())
                    ConditionType.BLUETOOTH -> RuleCondition(ConditionType.BLUETOOTH, option = option, device = device.trim())
                    ConditionType.CHARGING -> RuleCondition(ConditionType.CHARGING, option = option, number = number)
                    ConditionType.AUDIO -> RuleCondition(ConditionType.AUDIO, option = option)
                    ConditionType.RINGER -> RuleCondition(ConditionType.RINGER, option = option)
                    ConditionType.ACTIVITY -> RuleCondition(ConditionType.ACTIVITY, option = option)
                    ConditionType.SCREEN -> RuleCondition(ConditionType.SCREEN, option = option)
                    ConditionType.AFTER_APP -> RuleCondition(ConditionType.AFTER_APP, appKey = appKey, minutes = minutes)
                    ConditionType.CALENDAR -> RuleCondition(ConditionType.CALENDAR)
                    ConditionType.ROTATION -> RuleCondition(ConditionType.ROTATION, option = option)
                }
                val normalized = AutomationRules.normalizeCondition(condition)
                when {
                    normalized == null -> error = "This condition is not complete. Check the value or pick an app or device."
                    type == ConditionType.TIME_RANGE && normalized.timeRanges.any { it.startMinute == it.endMinute } ->
                        error = "A time range must have a different start and end. For a range across midnight, set start later than end."
                    else -> onSave(normalized)
                }
            }) { Text(stringResource(R.string.slingshot_app_rule_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
    )
}
