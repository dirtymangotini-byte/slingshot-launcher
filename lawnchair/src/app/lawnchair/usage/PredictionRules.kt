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

/** A rule type that the user sets for one app. Rules beat the learned model. */
enum class PredictionRuleType(val dbValue: Int, val storageKey: String) {
    ALWAYS_SHOW(0, "always_show"),
    NEVER_SUGGEST(1, "never_suggest"),
    PLACE(2, "place"),
    TIME_WINDOW(3, "time"),
    ;

    companion object {
        fun fromDb(value: Int): PredictionRuleType? = entries.firstOrNull { it.dbValue == value }
        fun fromStorage(key: String): PredictionRuleType? = entries.firstOrNull { it.storageKey == key }
    }
}

/**
 * One user rule for one app. All fields are plain values so the rule can be stored in the
 * launcher database, written to `.slingshotbackup` and tested on the JVM.
 */
data class PredictionRule(
    val id: Long = 0L,
    val appKey: String,
    val type: PredictionRuleType,
    val place: PlaceLabel? = null,
    val days: Set<DayOfWeek> = emptySet(),
    val startMinute: Int = 7 * 60,
    val endMinute: Int = 9 * 60,
    val enabled: Boolean = true,
    // 2.0.42: a place rule can target one learned place by id plus its display name.
    // Older rules have only [place] (HOME, WORK, OTHER) and stay valid.
    val placeId: String? = null,
    val placeName: String? = null,
)

/** Why two enabled rules for the same app disagree. The UI turns each kind into one line. */
enum class RuleConflictKind {
    NEVER_BEATS_ALWAYS,
    NEVER_BEATS_RULE,
    ALWAYS_BEATS_RULE,
    OVERLAPPING_WINDOWS,
    DUPLICATE_RULE,
}

data class RuleConflict(
    val appKey: String,
    val kind: RuleConflictKind,
    val ruleId: Long = 0L,
    val otherRuleId: Long = 0L,
)

/** One row of the Predicted section. [pinned] is true when a user rule put it there. */
data class PredictedItem(
    val key: String,
    val reason: String,
    val pinned: Boolean,
    val ruleId: Long? = null,
)

/** What signal is on right now. Permission values are filled by the Android layer. */
data class PredictionSignalState(
    val usageOn: Boolean = true,
    val timeOn: Boolean = true,
    val placeOn: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val locationSettingOn: Boolean = false,
)

/** Learned pattern for one app, for the prediction data screen. */
data class AppLearned(
    val key: String,
    val launchCount: Int,
    val lastLaunch: Long?,
    val hours: List<Int>,
    val days: List<DayOfWeek>,
    val places: List<Place>,
)

/** Plain summary of all learned data and signals, for the prediction data screen. */
data class LearnedSummary(
    val apps: List<AppLearned>,
    val places: List<Place>,
    val signals: PredictionSignalState,
    val totalEvents: Int,
)

/** Counts, last launch times and events. Used for delete and reset paths. */
data class UsageSnapshot(
    val counts: Map<String, Int>,
    val lastLaunch: Map<String, Long>,
    val events: List<LaunchEvent>,
)

/** Pure edit operations on learned data, so delete and reset can be unit tested. */
object UsageEdits {
    fun deleteApp(snapshot: UsageSnapshot, key: String): UsageSnapshot = UsageSnapshot(
        counts = snapshot.counts - key,
        lastLaunch = snapshot.lastLaunch - key,
        events = snapshot.events.filter { it.key != key },
    )

    fun clearLearned(snapshot: UsageSnapshot): UsageSnapshot = UsageSnapshot(emptyMap(), emptyMap(), emptyList())

    /**
     * Forgets one learned place: removes the launch events that belong to that place and
     * keeps events at other places, even a different place near it. Launch counts stay.
     */
    fun forgetPlace(snapshot: UsageSnapshot, placeId: String, zone: ZoneId): UsageSnapshot {
        val places = SlingshotUsage.learnPlaces(snapshot.events, zone)
        if (places.none { it.id == placeId }) return snapshot
        val remaining = snapshot.events.filter { event ->
            if (event.latitude == null || event.longitude == null) {
                true
            } else {
                val nearest = SlingshotUsage.nearestPlace(places, event.latitude, event.longitude)
                nearest?.id != placeId
            }
        }
        return snapshot.copy(events = remaining)
    }

    /** Reset predictions to empty: remove all learned data and all app rules. */
    fun resetPredictions(snapshot: UsageSnapshot, rules: List<PredictionRule>): Pair<UsageSnapshot, List<PredictionRule>> =
        clearLearned(snapshot) to emptyList()
}

object PredictionRules {

    const val DEFAULT_START_MINUTE = 7 * 60
    const val DEFAULT_END_MINUTE = 9 * 60

    /** Rules that apply to a visible app and are enabled, keyed by app. */
    private fun enabledFor(rules: List<PredictionRule>, visibleKeys: Set<String>): List<PredictionRule> =
        rules.filter { it.enabled && it.appKey in visibleKeys }.sortedBy { it.id }

    /** One-line rule text, also used as the reason on a predicted item. */
    fun describeRule(rule: PredictionRule): String = when (rule.type) {
        PredictionRuleType.ALWAYS_SHOW -> "Pinned: always"
        PredictionRuleType.NEVER_SUGGEST -> "Never suggest"
        PredictionRuleType.PLACE -> {
            if (!rule.placeId.isNullOrBlank()) {
                "Pinned: at ${rule.placeName?.takeIf { it.isNotBlank() } ?: "a saved place"}"
            } else {
                when (rule.place) {
                    PlaceLabel.HOME -> "Pinned: at home"
                    PlaceLabel.WORK -> "Pinned: at work"
                    PlaceLabel.OTHER, null -> "Pinned: at another place"
                }
            }
        }
        PredictionRuleType.TIME_WINDOW -> describeTimeWindow(rule)
    }

    fun describeTimeWindow(rule: PredictionRule): String {
        val start = formatMinute(rule.startMinute)
        val end = formatMinute(rule.endMinute)
        val weekdays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        return when {
            rule.days == weekdays && rule.startMinute == DEFAULT_START_MINUTE && rule.endMinute == DEFAULT_END_MINUTE ->
                "Pinned: weekday mornings"
            rule.days == weekdays -> "Pinned: weekdays $start-$end"
            rule.days == weekend -> "Pinned: weekends $start-$end"
            else -> {
                val dayText = DayOfWeek.entries.filter { it in rule.days }
                    .joinToString(", ") { it.name.take(3).lowercase(Locale.US).replaceFirstChar { c -> c.uppercase() } }
                "Pinned: $dayText $start-$end"
            }
        }
    }

    fun formatMinute(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 24 * 60 - 1)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    fun timeWindowMatches(rule: PredictionRule, nowMillis: Long, zone: ZoneId): Boolean {
        if (rule.type != PredictionRuleType.TIME_WINDOW) return false
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        if (now.dayOfWeek !in rule.days) return false
        val minute = now.hour * 60 + now.minute
        return minute >= rule.startMinute && minute < rule.endMinute
    }

    /**
     * Reason for a learned (not pinned) app: the hour when the app is most often opened, if it
     * was opened at that hour at least twice. Otherwise a plain recent-use line.
     */
    fun learnedReason(key: String, events: List<LaunchEvent>, zone: ZoneId): String {
        val hourCounts = IntArray(24)
        events.filter { it.key == key }.forEach { event ->
            hourCounts[Instant.ofEpochMilli(event.timestamp).atZone(zone).hour]++
        }
        // 2.0.23: the predicted row no longer explains itself under each icon.
        return ""
    }

    /**
     * Builds the Predicted row. Order of priority:
     * 1. Never suggest removes the app from Predicted and Most used.
     * 2. Always show adds the app.
     * 3. Time window adds the app when the day and time match.
     * 4. Place adds the app when the current learned place matches (only when place is on).
     * 5. The learned model fills the remaining places.
     * Enabled rules come first, in that order; learned apps never fill a slot held by a rule.
     */
    fun predict(
        events: List<LaunchEvent>,
        visibleKeys: Set<String>,
        nowMillis: Long,
        zone: ZoneId,
        currentLocation: GeoPoint?,
        rules: List<PredictionRule>,
        limit: Int,
        placeSignalOn: Boolean = currentLocation != null,
        hiddenKeys: Set<String> = emptySet(),
        suggested: List<PredictedItem> = emptyList(),
    ): List<PredictedItem> {
        if (limit <= 0) return emptyList()
        val active = enabledFor(rules, visibleKeys)
        val never = active.filter { it.type == PredictionRuleType.NEVER_SUGGEST }.map { it.appKey }.toSet()
        val allowed = visibleKeys - never - hiddenKeys

        val places = SlingshotUsage.learnPlaces(events, zone)
        val currentPlace = if (placeSignalOn && currentLocation != null) {
            SlingshotUsage.nearestPlace(places, currentLocation.latitude, currentLocation.longitude)
        } else {
            null
        }

        val result = ArrayList<PredictedItem>()
        val seen = HashSet<String>()
        fun addLocked(rule: PredictionRule): Boolean {
            if (rule.appKey !in allowed || rule.appKey in seen) return false
            if (result.size >= limit) return false
            result.add(PredictedItem(rule.appKey, describeRule(rule), pinned = true, ruleId = rule.id))
            seen.add(rule.appKey)
            return true
        }

        // 2.0.19: apps suggested by the first matching custom rule go to the top.
        suggested.forEach { item ->
            if (item.key in allowed && item.key !in seen && result.size < limit) {
                result.add(item)
                seen.add(item.key)
            }
        }
        active.filter { it.type == PredictionRuleType.ALWAYS_SHOW }.forEach { addLocked(it) }
        active.filter { it.type == PredictionRuleType.TIME_WINDOW }
            .filter { timeWindowMatches(it, nowMillis, zone) }
            .forEach { addLocked(it) }
        if (currentPlace != null) {
            active.filter { it.type == PredictionRuleType.PLACE }
                .filter { SlingshotUsage.placeMatches(it.place, it.placeId, currentPlace) }
                .forEach { addLocked(it) }
        }

        if (result.size < limit) {
            val learned = SlingshotUsage.rankPredicted(
                events = events,
                visibleKeys = allowed - seen,
                nowMillis = nowMillis,
                zone = zone,
                currentLocation = if (placeSignalOn) currentLocation else null,
                limit = limit - result.size,
            )
            learned.forEach { key ->
                if (result.size < limit && key !in seen) {
                    result.add(PredictedItem(key, learnedReason(key, events, zone), pinned = false))
                    seen.add(key)
                }
            }
        }
        return result
    }

    /** Keys that the Most used row must not show: any enabled Never suggest rule. */
    fun suppressedFromMostUsed(rules: List<PredictionRule>, visibleKeys: Set<String>): Set<String> =
        rules.filter { it.enabled && it.type == PredictionRuleType.NEVER_SUGGEST && it.appKey in visibleKeys }
            .map { it.appKey }
            .toSet()

    /** Enabled rules that disagree for the same app. Nothing is hidden silently. */
    fun conflicts(rules: List<PredictionRule>): List<RuleConflict> {
        val enabled = rules.filter { it.enabled }
        val conflicts = ArrayList<RuleConflict>()
        enabled.groupBy { it.appKey }.forEach { (app, list) ->
            val never = list.filter { it.type == PredictionRuleType.NEVER_SUGGEST }
            val always = list.filter { it.type == PredictionRuleType.ALWAYS_SHOW }
            val conditional = list.filter {
                it.type == PredictionRuleType.PLACE || it.type == PredictionRuleType.TIME_WINDOW
            }
            never.forEach { n ->
                always.forEach { a ->
                    conflicts.add(RuleConflict(app, RuleConflictKind.NEVER_BEATS_ALWAYS, n.id, a.id))
                }
                conditional.forEach { c ->
                    conflicts.add(RuleConflict(app, RuleConflictKind.NEVER_BEATS_RULE, n.id, c.id))
                }
                never.filter { it.id > n.id }.forEach { other ->
                    conflicts.add(RuleConflict(app, RuleConflictKind.DUPLICATE_RULE, n.id, other.id))
                }
            }
            if (never.isEmpty()) {
                always.forEach { a ->
                    conditional.forEach { c ->
                        conflicts.add(RuleConflict(app, RuleConflictKind.ALWAYS_BEATS_RULE, a.id, c.id))
                    }
                    always.filter { it.id > a.id }.forEach { other ->
                        conflicts.add(RuleConflict(app, RuleConflictKind.DUPLICATE_RULE, a.id, other.id))
                    }
                }
            }
            conditional.filter { it.type == PredictionRuleType.PLACE }.forEachIndexed { index, first ->
                list.dropWhile { it != first }.drop(1)
                    .filter {
                        it.type == PredictionRuleType.PLACE &&
                            it.place == first.place && it.placeId == first.placeId
                    }
                    .forEach { other ->
                        conflicts.add(RuleConflict(app, RuleConflictKind.DUPLICATE_RULE, first.id, other.id))
                    }
            }
            val windows = conditional.filter { it.type == PredictionRuleType.TIME_WINDOW }
            for (i in windows.indices) {
                for (j in i + 1 until windows.size) {
                    val a = windows[i]
                    val b = windows[j]
                    if (a.days.intersect(b.days).isNotEmpty() &&
                        a.startMinute < b.endMinute && b.startMinute < a.endMinute
                    ) {
                        conflicts.add(RuleConflict(app, RuleConflictKind.OVERLAPPING_WINDOWS, a.id, b.id))
                    }
                }
            }
        }
        return conflicts
    }

    /**
     * Plain summary of learned data: launch count per app, biggest first, with last launch,
     * usual hours and days, and learned places for each app.
     */
    fun summarize(
        events: List<LaunchEvent>,
        counts: Map<String, Int>,
        lastLaunch: Map<String, Long>,
        zone: ZoneId,
        signals: PredictionSignalState = PredictionSignalState(),
    ): LearnedSummary {
        val places = SlingshotUsage.learnPlaces(events, zone)
        val apps = counts.filter { it.value > 0 }.keys.map { key ->
            val appEvents = events.filter { it.key == key }
            val hourCounts = IntArray(24)
            val dayCounts = IntArray(8)
            val seenPlaces = LinkedHashMap<String, Place>()
            appEvents.forEach { event ->
                val dateTime = Instant.ofEpochMilli(event.timestamp).atZone(zone)
                hourCounts[dateTime.hour]++
                dayCounts[dateTime.dayOfWeek.value]++
                if (event.latitude != null && event.longitude != null) {
                    SlingshotUsage.nearestPlace(places, event.latitude, event.longitude)
                        ?.let { seenPlaces.putIfAbsent(it.id, it) }
                }
            }
            val hours = hourCounts.indices.filter { hourCounts[it] > 0 }
                .sortedWith(compareByDescending<Int> { hourCounts[it] }.thenBy { it })
                .take(3)
            val days = DayOfWeek.entries.filter { dayCounts[it.value] > 0 }
            AppLearned(
                key = key,
                launchCount = counts[key] ?: 0,
                lastLaunch = lastLaunch[key],
                hours = hours,
                days = days,
                places = seenPlaces.values.toList(),
            )
        }.sortedWith(
            compareByDescending<AppLearned> { it.launchCount }
                .thenByDescending { it.lastLaunch ?: 0L }
                .thenBy { it.key },
        )
        return LearnedSummary(apps = apps, places = places, signals = signals, totalEvents = events.size)
    }
}
