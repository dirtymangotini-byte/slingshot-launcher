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
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Process
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.usage.AutomationRuleStore
import app.lawnchair.usage.AutomationRules
import app.lawnchair.usage.LocationSignal
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleStore
import app.lawnchair.usage.PredictionRuleType
import app.lawnchair.usage.PredictionRules
import app.lawnchair.usage.PredictionSignalState
import app.lawnchair.usage.RuleSignals
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PlaceStore
import app.lawnchair.usage.RuleConflictKind
import app.lawnchair.usage.UsageStore
import com.android.launcher3.R
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** App name from a ComponentKey string ("package/class#user"). Falls back to the package name. */
fun predictionAppLabel(context: Context, key: String): String {
    val component = key.substringBefore('#')
    val packageName = component.substringBefore('/')
    val label = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrNull()
    return label?.takeIf { it.isNotBlank() } ?: packageName.ifBlank { key }
}

private data class PredictionApp(val key: String, val label: String)

private fun launchableApps(context: Context): List<PredictionApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching {
        pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
            val activity = ri.activityInfo ?: return@mapNotNull null
            val key = ComponentName(activity.packageName, activity.name).flattenToString() + "#" + Process.myUserHandle().hashCode()
            PredictionApp(key, runCatching { ri.loadLabel(pm).toString() }.getOrDefault(activity.packageName))
        }.distinctBy { it.key }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }.getOrDefault(emptyList())
}

/** True when Android Usage Access is granted. Slingshot does not need it, but shows the state. */
private fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
    val mode = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
    }.getOrDefault(AppOpsManager.MODE_ERRORED)
    return mode == AppOpsManager.MODE_ALLOWED
}

private fun signalState(context: Context, locationEnabledPref: Boolean): PredictionSignalState {
    val permission = LocationSignal.hasPermission(context)
    val locationSetting = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        runCatching { manager?.isLocationEnabled == true }.getOrDefault(false)
    } else {
        true
    }
    return PredictionSignalState(
        usageOn = true,
        timeOn = true,
        placeOn = locationEnabledPref && permission && locationSetting,
        usageAccessGranted = hasUsageAccess(context),
        locationPermissionGranted = permission,
        locationSettingOn = locationSetting,
    )
}

private fun formatLastLaunch(millis: Long?): String =
    if (millis == null || millis <= 0L) "never" else SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))

private fun placeLabelText(place: PlaceLabel): String = when (place) {
    PlaceLabel.HOME -> "home"
    PlaceLabel.WORK -> "work"
    PlaceLabel.OTHER -> "other"
}

private fun dayShort(day: DayOfWeek): String = day.name.take(3).lowercase(Locale.US).replaceFirstChar { it.uppercase() }

private fun hourText(hour: Int): String = String.format(Locale.US, "%02d:00", hour)

@Composable
private fun InfoRow(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Prediction data screen: shows in plain words what Slingshot learned, what signal is on, and
 * buttons to delete one app's history, delete all learned data, or reset predictions to empty.
 */
@Composable
fun SlingshotPredictionDataPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(1500)
        }
    }
    val locationPref = remember(tick) { prefs.usageLocationEnabled.get() }
    val signals = remember(tick, locationPref) { signalState(context, locationPref) }
    val usageStore = remember { UsageStore.getInstance(context) }
    val snapshot = remember(tick) { runCatching { usageStore.snapshot() }.getOrNull() }
    val summary = remember(tick, signals) {
        PredictionRules.summarize(
            events = snapshot?.events.orEmpty(),
            counts = snapshot?.counts.orEmpty(),
            lastLaunch = snapshot?.lastLaunch.orEmpty(),
            zone = ZoneId.systemDefault(),
            signals = signals,
        )
    }
    val automationStore = remember { AutomationRuleStore.getInstance(context) }
    val automationRules = remember(tick) { runCatching { automationStore.reload() }.getOrDefault(automationStore.rules) }
    val placeStore = remember { PlaceStore.getInstance(context) }
    val firedRule = remember(tick, automationRules, snapshot) {
        val now = System.currentTimeMillis()
        val events = snapshot?.events.orEmpty()
        val currentPlace = RuleSignals.currentPlaceModel(context, events, now)
        val evalContext = RuleSignals.collect(
            context = context,
            rules = automationRules,
            recentApps = snapshot?.lastLaunch.orEmpty(),
            nowMillis = now,
            place = currentPlace?.label,
            placeId = currentPlace?.id,
            placeName = currentPlace?.name,
        )
        AutomationRules.firstMatch(automationRules, evalContext)
    }
    var confirmDeleteApp by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmResetPredictions by remember { mutableStateOf(false) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_prediction_data_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = "Rule matching now") {
            val fired = firedRule.rule
            if (firedRule.matched && fired != null) {
                InfoRow(
                    title = AutomationRules.describeRule(fired) { key -> predictionAppLabel(context, key) },
                    body = firedRule.explanation(),
                )
            } else {
                InfoRow(
                    title = "No custom rule matches right now",
                    body = "Learned data and older simple rules still apply. Add a rule, or test one, on the App rules screen.",
                )
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_prediction_signals_heading)) {
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_signal_usage),
                body = if (signals.usageOn) "On. Slingshot counts apps you open from Slingshot." else "Off",
            )
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_signal_time),
                body = if (signals.timeOn) "On. Uses the hour and day on this phone." else "Off",
            )
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_signal_place),
                body = when {
                    signals.placeOn -> "On. Uses places learned on this phone."
                    !signals.locationPermissionGranted && locationPref ->
                        "Off. Location permission is not granted."
                    !locationPref -> "Off. Use location for predictions is off."
                    !signals.locationSettingOn -> "Off. Location is off in Android settings."
                    else -> "Off"
                },
            )
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_location_permission),
                body = if (signals.locationPermissionGranted) "Granted" else "Not granted",
            )
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_usage_access),
                body = if (signals.usageAccessGranted) {
                    "Granted. Slingshot does not read Android usage stats; it only uses its own launch log."
                } else {
                    "Not granted. Slingshot does not read Android usage stats; it only uses its own launch log."
                },
            )
            InfoRow(
                title = stringResource(R.string.slingshot_prediction_never_collected),
                body = "Never collected: no accounts, no contacts, no content. Nothing leaves the phone.",
            )
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_prediction_learned_heading)) {
            if (summary.apps.isEmpty()) {
                InfoRow(
                    title = stringResource(R.string.slingshot_prediction_nothing_learned),
                    body = "Open apps from Slingshot to start. Slingshot does not read Android usage stats.",
                )
            } else {
                summary.apps.forEach { app ->
                    val label = remember(app.key) { predictionAppLabel(context, app.key) }
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { confirmDeleteApp = app.key }) {
                                Text(stringResource(R.string.slingshot_prediction_delete_app))
                            }
                        }
                        Text(
                            text = "Launched ${app.launchCount} time(s). Last launch: ${formatLastLaunch(app.lastLaunch)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Usual times: ${if (app.hours.isEmpty()) "none yet" else app.hours.joinToString(", ") { hourText(it) }}. " +
                                "Days: ${if (app.days.isEmpty()) "none yet" else app.days.joinToString(", ") { dayShort(it) }}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (app.places.isNotEmpty()) {
                            Text(
                                text = "Opened at: ${app.places.joinToString(", ") { placeStore.nameOf(it) }}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_prediction_places_heading)) {
            when {
                !signals.placeOn -> InfoRow(
                    title = "Learned places: off",
                    body = if (!locationPref) "Use location for predictions is off." else "Location permission or Android location is off.",
                )
                summary.places.isEmpty() -> InfoRow(
                    title = "No learned places yet",
                    body = "Places are learned from app launches while location is on.",
                )
                else -> placeStore.apply(summary.places).forEach { place ->
                    InfoRow(
                        title = place.name,
                        body = "${place.launches} launch(es) learned at this place.",
                    )
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_prediction_delete_heading)) {
            ClickableRow(
                label = stringResource(R.string.slingshot_prediction_delete_all),
                onClick = { confirmDeleteAll = true },
            )
            ClickableRow(
                label = stringResource(R.string.slingshot_prediction_reset_empty),
                onClick = { confirmResetPredictions = true },
            )
        }
    }

    confirmDeleteApp?.let { key ->
        val label = predictionAppLabel(context, key)
        val count = snapshot?.counts?.get(key) ?: 0
        AlertDialog(
            onDismissRequest = { confirmDeleteApp = null },
            title = { Text("Delete history for $label?") },
            text = { Text("Removes $count launch count(s), the last launch time, all launch times and learned places for $label. Other apps and your rules stay.") },
            confirmButton = {
                TextButton(onClick = {
                    usageStore.deleteApp(key)
                    confirmDeleteApp = null
                    tick++
                }) { Text(stringResource(R.string.slingshot_prediction_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteApp = null }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }
    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Delete all learned data?") },
            text = { Text("Removes every launch count, last launch time, launch time and learned place. Your app rules stay. Predicted goes back to learned-data only, plus your rules.") },
            confirmButton = {
                TextButton(onClick = {
                    usageStore.reset()
                    confirmDeleteAll = false
                    tick++
                }) { Text(stringResource(R.string.slingshot_prediction_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }
    if (confirmResetPredictions) {
        AlertDialog(
            onDismissRequest = { confirmResetPredictions = false },
            title = { Text("Reset predictions to empty?") },
            text = { Text("Removes all learned data (launch counts, launch times and learned places) and all app rules. Most used and Predicted stay empty until you open apps again or add rules.") },
            confirmButton = {
                TextButton(onClick = {
                    usageStore.resetPredictions(context)
                    confirmResetPredictions = false
                    tick++
                }) { Text(stringResource(R.string.slingshot_prediction_reset)) }
            },
            dismissButton = { TextButton(onClick = { confirmResetPredictions = false }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }
}

@Composable
private fun ClickableRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

private enum class RuleDialogStep { NONE, APP, TYPE, PLACE, TIME }

/**
 * App rules screen: always show, never suggest, pin to a place, pin to a time window. Rules
 * apply on top of learned data; conflicts show a short warning instead of being hidden.
 */
@Composable
fun SlingshotPredictionRulesPreference(modifier: Modifier = Modifier) {
    AutomationRulesPreference(modifier)
    return

    @Suppress("UNREACHABLE_CODE")
    val context = LocalContext.current
    val store = remember { PredictionRuleStore.getInstance(context) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(1500)
        }
    }
    val rules = remember(tick) { runCatching { store.reload() }.getOrDefault(store.rules) }
    val apps = remember { launchableApps(context) }
    val conflicts = remember(rules) { PredictionRules.conflicts(rules) }

    var step by remember { mutableStateOf(RuleDialogStep.NONE) }
    var selectedApp by remember { mutableStateOf<PredictionApp?>(null) }
    var draftType by remember { mutableStateOf(PredictionRuleType.ALWAYS_SHOW) }
    var draftDays by remember { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) }
    var draftStart by remember { mutableIntStateOf(PredictionRules.DEFAULT_START_MINUTE) }
    var draftEnd by remember { mutableIntStateOf(PredictionRules.DEFAULT_END_MINUTE) }
    var timeError by remember { mutableStateOf<String?>(null) }

    fun resetDraft() {
        selectedApp = null
        draftDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        draftStart = PredictionRules.DEFAULT_START_MINUTE
        draftEnd = PredictionRules.DEFAULT_END_MINUTE
        timeError = null
        step = RuleDialogStep.NONE
    }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_app_rules_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_app_rules_heading)) {
            InfoRow(
                title = "Your rules beat learned data",
                body = "Never suggest always wins over Always show. A warning shows when rules disagree.",
            )
            OutlinedButton(
                onClick = { step = RuleDialogStep.APP },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.slingshot_app_rule_add))
            }
        }

        if (conflicts.isNotEmpty()) {
            PreferenceGroup(heading = stringResource(R.string.slingshot_app_rule_warnings_heading)) {
                conflicts.forEach { conflict ->
                    val appLabel = predictionAppLabel(context, conflict.appKey)
                    val text = when (conflict.kind) {
                        RuleConflictKind.NEVER_BEATS_ALWAYS -> "Never suggest beats Always show for $appLabel."
                        RuleConflictKind.NEVER_BEATS_RULE -> "Never suggest beats another rule for $appLabel. That rule is ignored."
                        RuleConflictKind.ALWAYS_BEATS_RULE -> "Always show beats another rule for $appLabel. That rule is ignored."
                        RuleConflictKind.OVERLAPPING_WINDOWS -> "Two time windows overlap for $appLabel. Both apply."
                        RuleConflictKind.DUPLICATE_RULE -> "Two rules say the same thing for $appLabel. One is enough."
                    }
                    InfoRow(title = text, body = "Change or turn off one rule to clear this warning.")
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_app_rules_list_heading)) {
            if (rules.isEmpty()) {
                InfoRow(title = "No rules yet", body = "Add a rule to pin an app, block it from suggestions, or set a place or time window.")
            } else {
                rules.forEach { rule ->
                    val appLabel = remember(rule.appKey) { predictionAppLabel(context, rule.appKey) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = appLabel, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = PredictionRules.describeRule(rule) + if (rule.enabled) "" else " (off)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { enabled ->
                                store.update(rule.copy(enabled = enabled))
                                tick++
                            },
                        )
                        TextButton(onClick = {
                            store.delete(rule.id)
                            tick++
                        }) {
                            Text(stringResource(R.string.slingshot_app_rule_delete))
                        }
                    }
                }
            }
        }
    }

    if (step == RuleDialogStep.APP) {
        AlertDialog(
            onDismissRequest = { resetDraft() },
            title = { Text(stringResource(R.string.slingshot_app_rule_pick_app)) },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { app ->
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedApp = app
                                step = RuleDialogStep.TYPE
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { resetDraft() }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }
    if (step == RuleDialogStep.TYPE) {
        val appLabel = selectedApp?.label.orEmpty()
        AlertDialog(
            onDismissRequest = { resetDraft() },
            title = { Text("Rule for $appLabel") },
            text = {
                Column {
                    TextButton(onClick = {
                        draftType = PredictionRuleType.ALWAYS_SHOW
                        selectedApp?.let { store.add(PredictionRule(appKey = it.key, type = draftType)) }
                        tick++
                        resetDraft()
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.slingshot_app_rule_always_show)) }
                    TextButton(onClick = {
                        draftType = PredictionRuleType.NEVER_SUGGEST
                        selectedApp?.let { store.add(PredictionRule(appKey = it.key, type = draftType)) }
                        tick++
                        resetDraft()
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.slingshot_app_rule_never_suggest)) }
                    TextButton(onClick = { step = RuleDialogStep.PLACE }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.slingshot_app_rule_pin_place))
                    }
                    TextButton(onClick = { step = RuleDialogStep.TIME }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.slingshot_app_rule_pin_time))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { resetDraft() }) { Text(stringResource(R.string.slingshot_effect_cancel)) } },
        )
    }
    if (step == RuleDialogStep.PLACE) {
        val appLabel = selectedApp?.label.orEmpty()
        AlertDialog(
            onDismissRequest = { resetDraft() },
            title = { Text("Show $appLabel at a place") },
            text = {
                Column {
                    Text(
                        text = "Needs Use location for predictions and location permission. At other places the app is not pinned.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = {
                        selectedApp?.let { store.add(PredictionRule(appKey = it.key, type = PredictionRuleType.PLACE, place = PlaceLabel.HOME)) }
                        tick++
                        resetDraft()
                    }, modifier = Modifier.fillMaxWidth()) { Text("At home") }
                    TextButton(onClick = {
                        selectedApp?.let { store.add(PredictionRule(appKey = it.key, type = PredictionRuleType.PLACE, place = PlaceLabel.WORK)) }
                        tick++
                        resetDraft()
                    }, modifier = Modifier.fillMaxWidth()) { Text("At work") }
                }
            },
            confirmButton = { TextButton(onClick = { step = RuleDialogStep.TYPE }) { Text("Back") } },
        )
    }
    if (step == RuleDialogStep.TIME) {
        val appLabel = selectedApp?.label.orEmpty()
        AlertDialog(
            onDismissRequest = { resetDraft() },
            title = { Text("Show $appLabel at a time") },
            text = {
                Column {
                    Text(text = "Days", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY).forEach { day ->
                            DayToggle(day, draftDays) { days -> draftDays = days }
                        }
                    }
                    Row {
                        listOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).forEach { day ->
                            DayToggle(day, draftDays) { days -> draftDays = days }
                        }
                    }
                    Text(text = "Start ${PredictionRules.formatMinute(draftStart)}", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        TextButton(onClick = { draftStart = (draftStart - 30).coerceAtLeast(0); timeError = null }) { Text("-30 min") }
                        TextButton(onClick = { draftStart = (draftStart + 30).coerceAtMost(23 * 60 + 30); timeError = null }) { Text("+30 min") }
                    }
                    Text(text = "End ${PredictionRules.formatMinute(draftEnd)}", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        TextButton(onClick = { draftEnd = (draftEnd - 30).coerceAtLeast(30); timeError = null }) { Text("-30 min") }
                        TextButton(onClick = { draftEnd = (draftEnd + 30).coerceAtMost(24 * 60); timeError = null }) { Text("+30 min") }
                    }
                    timeError?.let { error ->
                        Text(text = error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        draftDays.isEmpty() -> timeError = "Pick at least one day."
                        draftEnd <= draftStart -> timeError = "End must be after start."
                        else -> {
                            selectedApp?.let {
                                store.add(
                                    PredictionRule(
                                        appKey = it.key,
                                        type = PredictionRuleType.TIME_WINDOW,
                                        days = draftDays,
                                        startMinute = draftStart,
                                        endMinute = draftEnd,
                                    ),
                                )
                            }
                            tick++
                            resetDraft()
                        }
                    }
                }) { Text(stringResource(R.string.slingshot_app_rule_save)) }
            },
            dismissButton = { TextButton(onClick = { step = RuleDialogStep.TYPE }) { Text("Back") } },
        )
    }
}

@Composable
private fun DayToggle(day: DayOfWeek, selectedDays: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val selected = day in selectedDays
    TextButton(onClick = {
        onChange(if (selected) selectedDays - day else selectedDays + day)
    }) { Text((if (selected) "✓ " else "") + dayShort(day)) }
}
