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
package app.lawnchair.usage

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** What a custom prediction rule does when all its conditions match. */
enum class RuleActionType(val storageKey: String) {
    SUGGEST("suggest"),
    HIDE("hide"),
    ;

    companion object {
        fun fromStorage(key: String?): RuleActionType? = entries.firstOrNull { it.storageKey == key }
        fun fromValue(key: String?): RuleActionType? =
            entries.firstOrNull { it.storageKey == key || it.name.equals(key, ignoreCase = true) }
    }
}

/** One kind of condition a custom prediction rule can use. */
enum class ConditionType(val storageKey: String) {
    TIME_RANGE("time_range"),
    DAYS("days"),
    PLACE("place"),
    WIFI("wifi"),
    BLUETOOTH("bluetooth"),
    CHARGING("charging"),
    AUDIO("audio"),
    RINGER("ringer"),
    ACTIVITY("activity"),
    SCREEN("screen"),
    AFTER_APP("after_app"),
    CALENDAR("calendar"),
    ROTATION("rotation"),
    ;

    companion object {
        fun fromStorage(key: String?): ConditionType? = entries.firstOrNull { it.storageKey == key }
        fun fromValue(key: String?): ConditionType? =
            entries.firstOrNull { it.storageKey == key || it.name.equals(key, ignoreCase = true) }
    }
}

data class TimeRange(val startMinute: Int, val endMinute: Int) {
    val crossesMidnight: Boolean get() = endMinute < startMinute
}

data class RuleCondition(
    val type: ConditionType,
    val timeRanges: List<TimeRange> = emptyList(),
    val days: Set<DayOfWeek> = emptySet(),
    val place: PlaceLabel? = null,
    val option: String = "",
    val device: String = "",
    val appKey: String = "",
    val number: Int = 0,
    val minutes: Int = 5,
    // 2.0.42: a place condition can target one learned place by id plus its display name.
    // Older conditions have only [place] (HOME, WORK, OTHER) and stay valid.
    val placeId: String = "",
    val placeName: String = "",
) {
    companion object {
        const val WIFI_SPECIFIC = "specific"
        const val WIFI_ANY = "any"
        const val WIFI_MOBILE = "mobile"

        const val BLUETOOTH_SPECIFIC = "specific"
        const val BLUETOOTH_ANY_AUDIO = "any_audio"
        const val BLUETOOTH_NONE = "none"

        const val CHARGING_YES = "charging"
        const val CHARGING_NO = "not_charging"
        const val CHARGING_BELOW = "below"
        const val CHARGING_ABOVE = "above"
        const val CHARGING_SAVER = "saver"

        const val AUDIO_HEADPHONES = "headphones"
        const val AUDIO_MEDIA = "media"

        const val RINGER_SILENT = "silent"
        const val RINGER_VIBRATE = "vibrate"
        const val RINGER_RING = "ring"
        const val RINGER_DND = "dnd"

        const val ACTIVITY_WALKING = "walking"
        const val ACTIVITY_RUNNING = "running"
        const val ACTIVITY_DRIVING = "driving"
        const val ACTIVITY_STILL = "still"

        const val SCREEN_JUST_UNLOCKED = "just_unlocked"
        const val SCREEN_ON = "on"

        const val ROTATION_PORTRAIT = "portrait"
        const val ROTATION_LANDSCAPE = "landscape"

        fun time(vararg ranges: TimeRange) = RuleCondition(ConditionType.TIME_RANGE, timeRanges = ranges.toList())
        fun days(days: Set<DayOfWeek>) = RuleCondition(ConditionType.DAYS, days = days)
        fun place(place: PlaceLabel) = RuleCondition(ConditionType.PLACE, place = place)
        fun place(place: Place) = RuleCondition(
            ConditionType.PLACE,
            place = place.label,
            placeId = place.id,
            placeName = place.name,
        )
        fun wifi(option: String, ssid: String = "") =
            RuleCondition(ConditionType.WIFI, option = option, device = ssid.trim())
        fun bluetooth(option: String, device: String = "") =
            RuleCondition(ConditionType.BLUETOOTH, option = option, device = device.trim())
        fun charging(option: String, percent: Int = 20) =
            RuleCondition(ConditionType.CHARGING, option = option, number = percent.coerceIn(0, 100))
        fun audio(option: String) = RuleCondition(ConditionType.AUDIO, option = option)
        fun ringer(option: String) = RuleCondition(ConditionType.RINGER, option = option)
        fun activity(option: String) = RuleCondition(ConditionType.ACTIVITY, option = option)
        fun screen(option: String) = RuleCondition(ConditionType.SCREEN, option = option)
        fun afterApp(appKey: String, minutes: Int = 5) = RuleCondition(
            ConditionType.AFTER_APP,
            appKey = appKey,
            minutes = minutes.coerceIn(1, 120),
        )
        fun calendar() = RuleCondition(ConditionType.CALENDAR)
        fun rotation(option: String) = RuleCondition(ConditionType.ROTATION, option = option)
    }
}

data class AutomationRule(
    val id: Long = 0L,
    val name: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val conditions: List<RuleCondition> = emptyList(),
    val action: RuleActionType = RuleActionType.SUGGEST,
    val actionApps: List<String> = emptyList(),
)

enum class RingerState { SILENT, VIBRATE, RING }
enum class RotationState(val key: String) {
    PORTRAIT(RuleCondition.ROTATION_PORTRAIT),
    LANDSCAPE(RuleCondition.ROTATION_LANDSCAPE),
    ;

    companion object {
        fun fromKey(key: String?): RotationState? = entries.firstOrNull { it.key == key }
    }
}

enum class ActivityKind(val key: String) {
    WALKING(RuleCondition.ACTIVITY_WALKING),
    RUNNING(RuleCondition.ACTIVITY_RUNNING),
    DRIVING(RuleCondition.ACTIVITY_DRIVING),
    STILL(RuleCondition.ACTIVITY_STILL),
    ;

    companion object {
        fun fromKey(key: String?): ActivityKind? = entries.firstOrNull { it.key == key }
    }
}

/** Signals at one moment. All fields are plain values so rule matching can be tested on the JVM. */
data class RuleEvalContext(
    val nowMillis: Long = 0L,
    val zone: ZoneId = ZoneId.systemDefault(),
    val wifiConnected: Boolean = false,
    val wifiSsid: String? = null,
    val mobileData: Boolean = false,
    val bluetoothConnected: Boolean = false,
    val bluetoothDevices: Set<String> = emptySet(),
    val bluetoothAudio: Boolean = false,
    val charging: Boolean = false,
    val batteryPercent: Int = -1,
    val batterySaver: Boolean = false,
    val headphones: Boolean = false,
    val mediaPlaying: Boolean = false,
    val ringer: RingerState = RingerState.RING,
    val dndOn: Boolean = false,
    val activity: ActivityKind? = null,
    val screenOn: Boolean = false,
    val lastUnlockMillis: Long? = null,
    val recentAppKeys: Map<String, Long> = emptyMap(),
    val calendarEventInProgress: Boolean = false,
    val rotation: RotationState? = null,
    val place: PlaceLabel? = null,
    val placeId: String? = null,
    val placeName: String? = null,
)

data class ConditionResult(
    val condition: RuleCondition,
    val matched: Boolean,
    val reason: String,
)

data class RuleEvaluation(
    val rule: AutomationRule?,
    val matched: Boolean,
    val results: List<ConditionResult>,
) {
    /** Plain reason why the rule does or does not match right now. */
    fun explanation(): String {
        if (results.isEmpty()) return if (matched) "This rule matches now." else "No conditions were checked."
        val bad = results.filter { !it.matched }
        return if (bad.isEmpty()) {
            "Matches now. " + results.joinToString("; ") { it.reason } + "."
        } else {
            "Does not match. " + bad.joinToString("; ") { it.reason } + "."
        }
    }
}

object AutomationRules {

    /** A "just unlocked" condition matches this long after the phone unlocks. */
    const val JUST_UNLOCKED_WINDOW_MS = 60_000L

    val WEEKDAYS: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )
    val WEEKEND: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    val EVERY_DAY: Set<DayOfWeek> = DayOfWeek.entries.toSet()

    /** Sorts rules by priority, then id. Lower priority number comes first. */
    fun ordered(rules: List<AutomationRule>): List<AutomationRule> =
        rules.sortedWith(compareBy<AutomationRule> { it.priority }.thenBy { it.id })

    /** Returns a new list with the rule moved one place up or down. */
    fun move(rules: List<AutomationRule>, id: Long, up: Boolean): List<AutomationRule> {
        val list = ordered(rules).toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return list
        val target = if (up) index - 1 else index + 1
        if (target !in list.indices) return list
        val item = list.removeAt(index)
        list.add(target, item)
        return list.mapIndexed { position, rule -> rule.copy(priority = position) }
    }

    /** Returns a new list with priorities written as 0, 1, 2, ... in current order. */
    fun renumber(rules: List<AutomationRule>): List<AutomationRule> =
        ordered(rules).mapIndexed { position, rule -> rule.copy(priority = position) }

    fun normalize(rule: AutomationRule): AutomationRule? {
        if (rule.conditions.isEmpty()) return null
        if (rule.actionApps.isEmpty()) return null
        val apps = rule.actionApps.filter { it.isNotBlank() }.distinct()
        if (apps.isEmpty()) return null
        val conditions = rule.conditions.map { normalizeCondition(it) ?: return null }
        return rule.copy(
            name = rule.name.trim(),
            priority = rule.priority.coerceAtLeast(0),
            conditions = conditions,
            actionApps = apps,
        )
    }

    fun normalizeCondition(condition: RuleCondition): RuleCondition? = when (condition.type) {
        ConditionType.TIME_RANGE -> {
            if (condition.timeRanges.isEmpty()) return null
            if (condition.timeRanges.any { r ->
                    r.startMinute !in 0..(24 * 60 - 1) ||
                        r.endMinute !in 1..(24 * 60) ||
                        r.startMinute == r.endMinute
                }
            ) return null
            RuleCondition(ConditionType.TIME_RANGE, timeRanges = condition.timeRanges)
        }
        ConditionType.DAYS -> if (condition.days.isEmpty()) null else RuleCondition(ConditionType.DAYS, days = condition.days)
        ConditionType.PLACE -> {
            val placeId = condition.placeId.trim()
            val placeName = condition.placeName.trim()
            val label = condition.place ?: if (placeId.isNotEmpty()) PlaceLabel.OTHER else return null
            RuleCondition(
                ConditionType.PLACE,
                place = label,
                placeId = placeId,
                placeName = placeName,
            )
        }
        ConditionType.WIFI -> when (condition.option) {
            RuleCondition.WIFI_SPECIFIC -> if (condition.device.isBlank()) null else condition.copy(device = condition.device.trim())
            RuleCondition.WIFI_ANY, RuleCondition.WIFI_MOBILE -> RuleCondition(ConditionType.WIFI, option = condition.option)
            else -> null
        }
        ConditionType.BLUETOOTH -> when (condition.option) {
            RuleCondition.BLUETOOTH_SPECIFIC -> if (condition.device.isBlank()) null else condition.copy(device = condition.device.trim())
            RuleCondition.BLUETOOTH_ANY_AUDIO, RuleCondition.BLUETOOTH_NONE ->
                RuleCondition(ConditionType.BLUETOOTH, option = condition.option)
            else -> null
        }
        ConditionType.CHARGING -> when (condition.option) {
            RuleCondition.CHARGING_YES, RuleCondition.CHARGING_NO, RuleCondition.CHARGING_SAVER -> condition.copy(number = 0)
            RuleCondition.CHARGING_BELOW, RuleCondition.CHARGING_ABOVE ->
                if (condition.number !in 0..100) null else condition.copy(number = condition.number)
            else -> null
        }
        ConditionType.AUDIO -> if (condition.option in setOf(RuleCondition.AUDIO_HEADPHONES, RuleCondition.AUDIO_MEDIA)) {
            RuleCondition(ConditionType.AUDIO, option = condition.option)
        } else {
            null
        }
        ConditionType.RINGER -> if (condition.option in setOf(
                RuleCondition.RINGER_SILENT, RuleCondition.RINGER_VIBRATE, RuleCondition.RINGER_RING, RuleCondition.RINGER_DND,
            )
        ) {
            RuleCondition(ConditionType.RINGER, option = condition.option)
        } else {
            null
        }
        ConditionType.ACTIVITY -> if (ActivityKind.fromKey(condition.option) != null) {
            RuleCondition(ConditionType.ACTIVITY, option = condition.option)
        } else {
            null
        }
        ConditionType.SCREEN -> if (condition.option in setOf(RuleCondition.SCREEN_JUST_UNLOCKED, RuleCondition.SCREEN_ON)) {
            RuleCondition(ConditionType.SCREEN, option = condition.option)
        } else {
            null
        }
        ConditionType.AFTER_APP -> if (condition.appKey.isBlank()) null else {
            RuleCondition(
                ConditionType.AFTER_APP,
                appKey = condition.appKey.trim(),
                minutes = condition.minutes.coerceIn(1, 120),
            )
        }
        ConditionType.CALENDAR -> RuleCondition(ConditionType.CALENDAR)
        ConditionType.ROTATION -> if (RotationState.fromKey(condition.option) != null) {
            RuleCondition(ConditionType.ROTATION, option = condition.option)
        } else {
            null
        }
    }

    private fun minuteOfDay(nowMillis: Long, zone: ZoneId): Int {
        val time = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return time.hour * 60 + time.minute
    }

    fun timeRangeMatches(range: TimeRange, nowMillis: Long, zone: ZoneId): Boolean {
        val minute = minuteOfDay(nowMillis, zone)
        return if (range.startMinute < range.endMinute) {
            minute >= range.startMinute && minute < range.endMinute
        } else {
            // Across midnight, for example 22:00 to 06:00.
            minute >= range.startMinute || minute < range.endMinute
        }
    }

    fun conditionMatches(condition: RuleCondition, context: RuleEvalContext): Pair<Boolean, String> {
        val now = context.nowMillis
        val zone = context.zone
        return when (condition.type) {
            ConditionType.TIME_RANGE -> {
                val match = condition.timeRanges.any { timeRangeMatches(it, now, zone) }
                val text = condition.timeRanges.joinToString(" or ") { "${formatTimePlain(it.startMinute)} to ${formatTimePlain(it.endMinute)}" }
                match to if (match) "the time is inside $text" else "the time is outside $text"
            }
            ConditionType.DAYS -> {
                val today = Instant.ofEpochMilli(now).atZone(zone).dayOfWeek
                val match = today in condition.days
                match to if (match) "today is ${dayName(today)}, which is in ${describeDays(condition.days)}" else
                    "today is ${dayName(today)}, which is not in ${describeDays(condition.days)}"
            }
            ConditionType.PLACE -> {
                val ruleId = condition.placeId.takeIf { it.isNotBlank() }
                val match = if (ruleId != null) {
                    context.placeId == ruleId
                } else {
                    when (condition.place) {
                        PlaceLabel.HOME -> context.place == PlaceLabel.HOME
                        PlaceLabel.WORK -> context.place == PlaceLabel.WORK
                        PlaceLabel.OTHER -> context.place == PlaceLabel.OTHER
                        null -> false
                    }
                }
                val expected = condition.placeName.takeIf { it.isNotBlank() }
                    ?: placeName(condition.place)
                val actual = context.placeName?.takeIf { it.isNotBlank() }
                    ?: context.place?.let { placeName(it) }
                    ?: "not known"
                match to if (match) "the place is $expected" else "the place is $actual, not $expected"
            }
            ConditionType.WIFI -> when (condition.option) {
                RuleCondition.WIFI_SPECIFIC -> {
                    val match = context.wifiConnected && !context.wifiSsid.isNullOrBlank() &&
                        context.wifiSsid.equals(condition.device, ignoreCase = true)
                    val actual = if (context.wifiConnected) context.wifiSsid?.takeIf { it.isNotBlank() } ?: "a network with no name" else "no Wi-Fi"
                    match to if (match) "Wi-Fi \"${condition.device}\" is connected" else "Wi-Fi is $actual"
                }
                RuleCondition.WIFI_ANY -> context.wifiConnected to
                    if (context.wifiConnected) "Wi-Fi is connected" else "Wi-Fi is not connected"
                RuleCondition.WIFI_MOBILE -> {
                    val match = context.mobileData && !context.wifiConnected
                    match to if (match) "mobile data is on and Wi-Fi is off" else
                        if (context.wifiConnected) "Wi-Fi is connected" else "mobile data is off"
                }
                else -> false to "the Wi-Fi condition is not valid"
            }
            ConditionType.BLUETOOTH -> when (condition.option) {
                RuleCondition.BLUETOOTH_SPECIFIC -> {
                    val match = context.bluetoothConnected && context.bluetoothDevices.any {
                        it.equals(condition.device, ignoreCase = true)
                    }
                    match to if (match) "Bluetooth \"${condition.device}\" is connected" else
                        if (context.bluetoothConnected) "Bluetooth is connected to ${context.bluetoothDevices.joinToString(", ").ifBlank { "another device" }}" else
                            "Bluetooth is not connected"
                }
                RuleCondition.BLUETOOTH_ANY_AUDIO -> context.bluetoothAudio to
                    if (context.bluetoothAudio) "Bluetooth audio is connected" else "Bluetooth audio is not connected"
                RuleCondition.BLUETOOTH_NONE -> !context.bluetoothConnected to
                    if (!context.bluetoothConnected) "no Bluetooth device is connected" else "a Bluetooth device is connected"
                else -> false to "the Bluetooth condition is not valid"
            }
            ConditionType.CHARGING -> when (condition.option) {
                RuleCondition.CHARGING_YES -> context.charging to if (context.charging) "the phone is charging" else "the phone is not charging"
                RuleCondition.CHARGING_NO -> !context.charging to if (!context.charging) "the phone is not charging" else "the phone is charging"
                RuleCondition.CHARGING_BELOW -> {
                    val match = context.batteryPercent in 0 until condition.number
                    match to if (match) "battery is ${context.batteryPercent}%, below ${condition.number}%" else
                        "battery is ${batteryText(context.batteryPercent)}, not below ${condition.number}%"
                }
                RuleCondition.CHARGING_ABOVE -> {
                    val match = context.batteryPercent > condition.number
                    match to if (match) "battery is ${context.batteryPercent}%, above ${condition.number}%" else
                        "battery is ${batteryText(context.batteryPercent)}, not above ${condition.number}%"
                }
                RuleCondition.CHARGING_SAVER -> context.batterySaver to
                    if (context.batterySaver) "battery saver is on" else "battery saver is off"
                else -> false to "the charging condition is not valid"
            }
            ConditionType.AUDIO -> when (condition.option) {
                RuleCondition.AUDIO_HEADPHONES -> context.headphones to
                    if (context.headphones) "headphones or earbuds are connected" else "headphones or earbuds are not connected"
                RuleCondition.AUDIO_MEDIA -> context.mediaPlaying to
                    if (context.mediaPlaying) "media is playing" else "media is not playing"
                else -> false to "the audio condition is not valid"
            }
            ConditionType.RINGER -> when (condition.option) {
                RuleCondition.RINGER_DND -> context.dndOn to
                    if (context.dndOn) "Do Not Disturb is on" else "Do Not Disturb is off"
                RuleCondition.RINGER_SILENT -> (context.ringer == RingerState.SILENT) to
                    if (context.ringer == RingerState.SILENT) "the phone is silent" else "the phone is ${ringerName(context.ringer)}"
                RuleCondition.RINGER_VIBRATE -> (context.ringer == RingerState.VIBRATE) to
                    if (context.ringer == RingerState.VIBRATE) "the phone is on vibrate" else "the phone is ${ringerName(context.ringer)}"
                RuleCondition.RINGER_RING -> (context.ringer == RingerState.RING) to
                    if (context.ringer == RingerState.RING) "the phone is on ring" else "the phone is ${ringerName(context.ringer)}"
                else -> false to "the ringer condition is not valid"
            }
            ConditionType.ACTIVITY -> {
                val wanted = ActivityKind.fromKey(condition.option)
                if (wanted == null) {
                    false to "the activity condition is not valid"
                } else if (context.activity == null) {
                    false to "activity recognition is off or has no reading yet"
                } else {
                    (context.activity == wanted) to
                        if (context.activity == wanted) "the phone is ${activityName(wanted)}" else
                            "the phone is ${activityName(context.activity)}, not ${activityName(wanted)}"
                }
            }
            ConditionType.SCREEN -> when (condition.option) {
                RuleCondition.SCREEN_ON -> context.screenOn to if (context.screenOn) "the screen is on" else "the screen is off"
                RuleCondition.SCREEN_JUST_UNLOCKED -> {
                    val unlock = context.lastUnlockMillis
                    val match = context.screenOn && unlock != null &&
                        now >= unlock && now - unlock <= JUST_UNLOCKED_WINDOW_MS
                    match to if (match) "the phone was just unlocked" else "the phone was not just unlocked"
                }
                else -> false to "the screen condition is not valid"
            }
            ConditionType.AFTER_APP -> {
                val last = context.recentAppKeys[condition.appKey]
                val match = last != null && now >= last && now - last <= condition.minutes * 60_000L
                match to if (match) "the app was used in the last ${condition.minutes} minutes" else
                    "the app was not used in the last ${condition.minutes} minutes"
            }
            ConditionType.CALENDAR -> context.calendarEventInProgress to
                if (context.calendarEventInProgress) "a calendar event is in progress" else "no calendar event is in progress"
            ConditionType.ROTATION -> {
                val wanted = RotationState.fromKey(condition.option)
                val match = wanted != null && context.rotation == wanted
                match to if (match) "the screen is ${wanted?.key}" else
                    "the screen is ${context.rotation?.key ?: "not known"}, not ${wanted?.key ?: "known"}"
            }
        }
    }

    /** Checks all conditions of one rule. All conditions must match. */
    fun evaluate(rule: AutomationRule, context: RuleEvalContext): RuleEvaluation {
        val results = rule.conditions.map { condition ->
            val (matched, reason) = conditionMatches(condition, context)
            ConditionResult(condition, matched, reason)
        }
        return RuleEvaluation(rule = rule, matched = results.isNotEmpty() && results.all { it.matched }, results = results)
    }

    /** First enabled rule, in priority order, whose conditions all match. First match wins. */
    fun firstMatch(rules: List<AutomationRule>, context: RuleEvalContext): RuleEvaluation {
        ordered(rules).filter { it.enabled }.forEach { rule ->
            val evaluation = evaluate(rule, context)
            if (evaluation.matched) return evaluation
        }
        return RuleEvaluation(rule = null, matched = false, results = emptyList())
    }

    /** Apps hidden from predictions and Most used by the first matching rule, if it is a hide rule. */
    fun hiddenApps(rules: List<AutomationRule>, context: RuleEvalContext): Set<String> {
        val match = firstMatch(rules, context)
        val rule = match.rule ?: return emptySet()
        if (!match.matched || rule.action != RuleActionType.HIDE) return emptySet()
        return rule.actionApps.toSet()
    }

    /** Apps placed at the top of predictions by the first matching rule, if it is a suggest rule. */
    fun suggestedApps(rules: List<AutomationRule>, context: RuleEvalContext): Pair<AutomationRule, List<String>>? {
        val match = firstMatch(rules, context)
        val rule = match.rule ?: return null
        if (!match.matched || rule.action != RuleActionType.SUGGEST) return null
        return rule to rule.actionApps
    }

    fun formatTimePlain(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 24 * 60)
        val hour24 = (clamped / 60) % 24
        val minute = clamped % 60
        val suffix = if (hour24 < 12) "am" else "pm"
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        return if (minute == 0) "$hour12$suffix" else String.format(Locale.US, "%d:%02d%s", hour12, minute, suffix)
    }

    fun dayShort(day: DayOfWeek): String =
        day.name.take(3).lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }

    fun dayName(day: DayOfWeek): String =
        day.name.lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }

    fun describeDays(days: Set<DayOfWeek>): String = when {
        days.isEmpty() -> "no days"
        days == EVERY_DAY -> "every day"
        days == WEEKDAYS -> "weekdays"
        days == WEEKEND -> "weekends"
        else -> DayOfWeek.entries.filter { it in days }.joinToString(", ") { dayShort(it) }
    }

    private fun placeName(place: PlaceLabel?): String = when (place) {
        PlaceLabel.HOME -> "home"
        PlaceLabel.WORK -> "work"
        PlaceLabel.OTHER -> "another place"
        null -> "not known"
    }

    private fun ringerName(ringer: RingerState): String = when (ringer) {
        RingerState.SILENT -> "silent"
        RingerState.VIBRATE -> "on vibrate"
        RingerState.RING -> "on ring"
    }

    private fun activityName(activity: ActivityKind): String = when (activity) {
        ActivityKind.WALKING -> "walking"
        ActivityKind.RUNNING -> "running"
        ActivityKind.DRIVING -> "driving"
        ActivityKind.STILL -> "still"
    }

    private fun batteryText(percent: Int): String = if (percent < 0) "not known" else "$percent%"

    /** Plain phrase for one condition, used in the rule sentence. */
    fun describeCondition(condition: RuleCondition, appLabel: (String) -> String = { it }): String = when (condition.type) {
        ConditionType.TIME_RANGE -> condition.timeRanges.joinToString(" and ") {
            "${formatTimePlain(it.startMinute)} to ${formatTimePlain(it.endMinute)}"
        }
        ConditionType.DAYS -> describeDays(condition.days)
        ConditionType.PLACE -> if (condition.placeId.isNotBlank()) {
            "at ${condition.placeName.ifBlank { "a saved place" }}"
        } else {
            "at ${placeName(condition.place)}"
        }
        ConditionType.WIFI -> when (condition.option) {
            RuleCondition.WIFI_SPECIFIC -> "on Wi-Fi \"${condition.device}\""
            RuleCondition.WIFI_ANY -> "on Wi-Fi"
            RuleCondition.WIFI_MOBILE -> "on mobile data"
            else -> "on Wi-Fi"
        }
        ConditionType.BLUETOOTH -> when (condition.option) {
            RuleCondition.BLUETOOTH_SPECIFIC -> "with Bluetooth \"${condition.device}\" connected"
            RuleCondition.BLUETOOTH_ANY_AUDIO -> "with Bluetooth audio connected"
            RuleCondition.BLUETOOTH_NONE -> "with no Bluetooth connected"
            else -> "with Bluetooth"
        }
        ConditionType.CHARGING -> when (condition.option) {
            RuleCondition.CHARGING_YES -> "while charging"
            RuleCondition.CHARGING_NO -> "while not charging"
            RuleCondition.CHARGING_BELOW -> "battery below ${condition.number}%"
            RuleCondition.CHARGING_ABOVE -> "battery above ${condition.number}%"
            RuleCondition.CHARGING_SAVER -> "battery saver on"
            else -> "while charging"
        }
        ConditionType.AUDIO -> when (condition.option) {
            RuleCondition.AUDIO_HEADPHONES -> "with headphones or earbuds connected"
            RuleCondition.AUDIO_MEDIA -> "with media playing"
            else -> "with audio"
        }
        ConditionType.RINGER -> when (condition.option) {
            RuleCondition.RINGER_SILENT -> "phone silent"
            RuleCondition.RINGER_VIBRATE -> "phone on vibrate"
            RuleCondition.RINGER_RING -> "phone on ring"
            RuleCondition.RINGER_DND -> "Do Not Disturb on"
            else -> "phone ringer"
        }
        ConditionType.ACTIVITY -> when (condition.option) {
            RuleCondition.ACTIVITY_WALKING -> "walking"
            RuleCondition.ACTIVITY_RUNNING -> "running"
            RuleCondition.ACTIVITY_DRIVING -> "driving"
            RuleCondition.ACTIVITY_STILL -> "still"
            else -> "activity"
        }
        ConditionType.SCREEN -> when (condition.option) {
            RuleCondition.SCREEN_JUST_UNLOCKED -> "just after unlock"
            RuleCondition.SCREEN_ON -> "screen on"
            else -> "screen"
        }
        ConditionType.AFTER_APP -> "\"${appLabel(condition.appKey)}\" used in the last ${condition.minutes} minutes"
        ConditionType.CALENDAR -> "calendar event in progress"
        ConditionType.ROTATION -> when (condition.option) {
            RuleCondition.ROTATION_PORTRAIT -> "portrait"
            RuleCondition.ROTATION_LANDSCAPE -> "landscape"
            else -> "rotation"
        }
    }

    /** One plain sentence for the rules list, for example "weekdays, 7am to 9am: suggest Gmail". */
    fun describeRule(rule: AutomationRule, appLabel: (String) -> String = { it }): String {
        val conditions = rule.conditions.joinToString(", ") { describeCondition(it, appLabel) }
        val apps = rule.actionApps.joinToString(" and ") { appLabel(it) }
        val action = when (rule.action) {
            RuleActionType.SUGGEST -> "suggest $apps"
            RuleActionType.HIDE -> "hide $apps from predictions"
        }
        val sentence = "$conditions: $action"
        val prefix = rule.name.trim().takeIf { it.isNotEmpty() }?.let { "$it: " }
        return if (prefix != null) {
            prefix + sentence
        } else {
            sentence.replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    /**
     * Next moment when a time range or day starts or ends, for a one-shot alarm. Returns null
     * when no enabled rule has a time or day condition.
     */
    fun nextEdgeMillis(
        rules: List<AutomationRule>,
        legacyRules: List<PredictionRule> = emptyList(),
        nowMillis: Long,
        zone: ZoneId,
    ): Long? {
        var next: Long? = null
        fun consider(candidate: Long) {
            if (candidate > nowMillis && (next == null || candidate < next!!)) next = candidate
        }
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        fun at(date: java.time.LocalDate, minute: Int): Long =
            date.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

        rules.filter { it.enabled }.forEach { rule ->
            rule.conditions.forEach { condition ->
                when (condition.type) {
                    ConditionType.TIME_RANGE -> condition.timeRanges.forEach { range ->
                        for (offset in -1L..8L) {
                            val date = today.plusDays(offset)
                            consider(at(date, range.startMinute))
                            consider(at(date, range.endMinute))
                        }
                    }
                    ConditionType.DAYS -> {
                        for (offset in 1L..3L) consider(at(today.plusDays(offset), 0))
                    }
                    else -> Unit
                }
            }
        }
        legacyRules.filter { it.enabled && it.type == PredictionRuleType.TIME_WINDOW }.forEach { rule ->
            for (offset in -1L..8L) {
                val date = today.plusDays(offset)
                if (date.dayOfWeek in rule.days) {
                    consider(at(date, rule.startMinute))
                    consider(at(date, rule.endMinute))
                }
            }
        }
        return next
    }

    /** True when a rule uses a condition that needs activity recognition. */
    fun needsActivity(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.ACTIVITY } }

    /** True when a rule uses a condition that needs calendar access. */
    fun needsCalendar(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.CALENDAR } }

    fun needsWifi(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.WIFI } }

    fun needsBluetooth(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.BLUETOOTH } }

    fun needsCharging(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.CHARGING } }

    fun needsAudio(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.AUDIO || c.type == ConditionType.RINGER } }

    fun needsScreen(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.SCREEN } }

    fun needsAfterApp(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.AFTER_APP } }

    fun needsRotation(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.ROTATION } }

    fun needsPlace(rules: List<AutomationRule>): Boolean =
        rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.PLACE } }
}

/**
 * Pure low-power policy for the prediction runtime, so the rules can be tested without
 * Android. The runtime listens only when a rule or widget is active, and batches updates.
 */
object PredictionPowerPolicy {
    const val DEBOUNCE_MS = 1200L
    const val SAVER_DEBOUNCE_MS = 5000L

    /** No background listener, alarm or sensor when no rule and no prediction widget is on. */
    fun shouldListen(hasEnabledRules: Boolean, hasPredictionWidgets: Boolean): Boolean =
        hasEnabledRules || hasPredictionWidgets

    /** Debounce time for signal events; battery saver uses a longer wait. */
    fun debounceMs(batterySaver: Boolean, immediate: Boolean = false): Long = when {
        immediate -> 0L
        batterySaver -> SAVER_DEBOUNCE_MS
        else -> DEBOUNCE_MS
    }

    /** Signal groups the runtime must listen to, based only on the conditions in active rules. */
    fun neededSignals(rules: List<AutomationRule>, predictionWidgetsActive: Boolean): Set<String> {
        val signals = LinkedHashSet<String>()
        if (predictionWidgetsActive) {
            signals.add("wifi")
            signals.add("bluetooth")
            signals.add("charging")
            signals.add("audio")
            signals.add("screen")
            signals.add("rotation")
            signals.add("time")
            return signals
        }
        if (AutomationRules.needsWifi(rules)) signals.add("wifi")
        if (AutomationRules.needsBluetooth(rules)) signals.add("bluetooth")
        if (AutomationRules.needsCharging(rules)) signals.add("charging")
        if (AutomationRules.needsAudio(rules)) signals.add("audio")
        if (AutomationRules.needsScreen(rules)) signals.add("screen")
        if (AutomationRules.needsRotation(rules)) signals.add("rotation")
        if (rules.any { it.enabled && it.conditions.any { c -> c.type == ConditionType.TIME_RANGE || c.type == ConditionType.DAYS } }) {
            signals.add("time")
        }
        if (AutomationRules.needsActivity(rules)) signals.add("activity")
        if (AutomationRules.needsCalendar(rules)) signals.add("calendar")
        if (AutomationRules.needsPlace(rules)) signals.add("place")
        return signals
    }
}
