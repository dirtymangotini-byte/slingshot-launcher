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
package app.lawnchair.slingshot.usage

import app.lawnchair.usage.GeoPoint
import app.lawnchair.usage.LaunchEvent
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleCodec
import app.lawnchair.usage.PredictionRuleType
import app.lawnchair.usage.PredictionRules
import app.lawnchair.usage.PredictionSignalState
import app.lawnchair.usage.RuleConflictKind
import app.lawnchair.usage.UsageEdits
import app.lawnchair.usage.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class PredictionRulesTest {

    private val zone = ZoneId.of("UTC")
    private val home = GeoPoint(51.5000, -0.1200)
    private val work = GeoPoint(51.5200, -0.1000)
    private val hour = 3_600_000L
    private val day = 24 * hour

    // Wednesday 2026-12-23 08:00 UTC.
    private val wednesday8 = ZonedDateTime.of(2026, 12, 23, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val saturday8 = ZonedDateTime.of(2026, 12, 26, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )

    private fun rule(
        id: Long,
        key: String,
        type: PredictionRuleType,
        place: PlaceLabel? = null,
        days: Set<DayOfWeek> = emptySet(),
        start: Int = 7 * 60,
        end: Int = 9 * 60,
        enabled: Boolean = true,
    ) = PredictionRule(id, key, type, place, days, start, end, enabled)

    private fun eventsAtHome() = listOf(
        // Home: two late night launches (Tuesday 23:00 and Wednesday 00:00).
        LaunchEvent("learned", wednesday8 - 9 * hour, home.latitude, home.longitude),
        LaunchEvent("learned", wednesday8 - 8 * hour, home.latitude, home.longitude),
        // Work: two weekday work-hour launches (Tuesday 10:00 and 11:00).
        LaunchEvent("workApp", wednesday8 - 22 * hour, work.latitude, work.longitude),
        LaunchEvent("workApp", wednesday8 - 21 * hour, work.latitude, work.longitude),
    )

    @Test
    fun `never suggest beats always show and keeps the app out of predicted`() {
        val rules = listOf(
            rule(1, "app", PredictionRuleType.ALWAYS_SHOW),
            rule(2, "app", PredictionRuleType.NEVER_SUGGEST),
        )
        val items = PredictionRules.predict(
            events = emptyList(),
            visibleKeys = setOf("app", "other"),
            nowMillis = wednesday8,
            zone = zone,
            currentLocation = null,
            rules = rules,
            limit = 5,
        )
        assertFalse(items.any { it.key == "app" })
        val conflicts = PredictionRules.conflicts(rules)
        assertEquals(1, conflicts.size)
        assertEquals(RuleConflictKind.NEVER_BEATS_ALWAYS, conflicts[0].kind)
    }

    @Test
    fun `always show adds the app with a pinned reason even with no launches`() {
        val rules = listOf(rule(1, "app", PredictionRuleType.ALWAYS_SHOW))
        val items = PredictionRules.predict(
            events = emptyList(),
            visibleKeys = setOf("app"),
            nowMillis = wednesday8,
            zone = zone,
            currentLocation = null,
            rules = rules,
            limit = 5,
        )
        assertEquals(1, items.size)
        assertEquals("app", items[0].key)
        assertEquals("Pinned: always", items[0].reason)
        assertTrue(items[0].pinned)
    }

    @Test
    fun `never suggest removes the app from most used`() {
        val rules = listOf(
            rule(1, "app", PredictionRuleType.NEVER_SUGGEST),
            rule(2, "off", PredictionRuleType.NEVER_SUGGEST, enabled = false),
        )
        val suppressed = PredictionRules.suppressedFromMostUsed(rules, setOf("app", "off", "other"))
        assertEquals(setOf("app"), suppressed)
    }

    @Test
    fun `place rule pins the app only at the matching place and only when place is on`() {
        val rules = listOf(rule(1, "homeApp", PredictionRuleType.PLACE, place = PlaceLabel.HOME))
        val base = eventsAtHome()
        val atHome = PredictionRules.predict(base, setOf("homeApp"), wednesday8, zone, home, rules, 5)
        assertEquals("homeApp", atHome.first().key)
        assertEquals("Pinned: at home", atHome.first().reason)

        val atWork = PredictionRules.predict(base, setOf("homeApp"), wednesday8, zone, work, rules, 5)
        assertFalse(atWork.any { it.key == "homeApp" && it.pinned })

        // Location off (null or place signal off): the place rule does nothing.
        assertTrue(PredictionRules.predict(base, setOf("homeApp"), wednesday8, zone, null, rules, 5).isEmpty())
        assertTrue(
            PredictionRules.predict(
                base, setOf("homeApp"), wednesday8, zone, home, rules, 5, placeSignalOn = false,
            ).isEmpty(),
        )
    }

    @Test
    fun `time window pins the app only on its days and hours`() {
        val rules = listOf(
            rule(1, "morning", PredictionRuleType.TIME_WINDOW, days = weekdays, start = 7 * 60, end = 9 * 60),
        )
        val inWindow = PredictionRules.predict(emptyList(), setOf("morning"), wednesday8, zone, null, rules, 5)
        assertEquals("morning", inWindow[0].key)
        assertEquals("Pinned: weekday mornings", inWindow[0].reason)

        // Same clock time on Saturday: not pinned.
        assertTrue(PredictionRules.predict(emptyList(), setOf("morning"), saturday8, zone, null, rules, 5).isEmpty())
        // Wednesday 09:00 is the end of the window, so it is outside.
        assertTrue(
            PredictionRules.predict(emptyList(), setOf("morning"), wednesday8 + hour, zone, null, rules, 5).isEmpty(),
        )
        // Wednesday 07:00 is the start, so it is inside.
        assertEquals(
            "morning",
            PredictionRules.predict(emptyList(), setOf("morning"), wednesday8 - hour, zone, null, rules, 5)[0].key,
        )
    }

    @Test
    fun `custom days and times show as pinned text`() {
        val custom = rule(1, "app", PredictionRuleType.TIME_WINDOW, days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), start = 18 * 60, end = 20 * 60)
        assertEquals("Pinned: Mon, Thu 18:00-20:00", PredictionRules.describeRule(custom))
        val weekend = rule(2, "app", PredictionRuleType.TIME_WINDOW, days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), start = 10 * 60, end = 12 * 60)
        assertEquals("Pinned: weekends 10:00-12:00", PredictionRules.describeRule(weekend))
    }

    @Test
    fun `disabled rules do nothing`() {
        val rules = listOf(
            rule(1, "always", PredictionRuleType.ALWAYS_SHOW, enabled = false),
            rule(2, "never", PredictionRuleType.NEVER_SUGGEST, enabled = false),
            rule(3, "morning", PredictionRuleType.TIME_WINDOW, days = weekdays, enabled = false),
        )
        val items = PredictionRules.predict(
            events = emptyList(),
            visibleKeys = setOf("always", "never", "morning"),
            nowMillis = wednesday8,
            zone = zone,
            currentLocation = null,
            rules = rules,
            limit = 5,
        )
        assertTrue(items.isEmpty())
        assertTrue(PredictionRules.suppressedFromMostUsed(rules, setOf("never")).isEmpty())
        assertTrue(PredictionRules.conflicts(rules).isEmpty())
    }

    @Test
    fun `rules fill predicted before learned apps and respect the limit`() {
        val events = listOf(
            LaunchEvent("learned", wednesday8 - hour),
            LaunchEvent("learned", wednesday8 - 2 * hour),
        )
        val rules = listOf(rule(1, "pinned", PredictionRuleType.ALWAYS_SHOW))
        val two = PredictionRules.predict(events, setOf("learned", "pinned"), wednesday8, zone, null, rules, 2)
        assertEquals(listOf("pinned", "learned"), two.map { it.key })
        assertTrue(two[1].reason.isEmpty())

        // A limit of one holds only the pinned app.
        val one = PredictionRules.predict(events, setOf("learned", "pinned"), wednesday8, zone, null, rules, 1)
        assertEquals(listOf("pinned"), one.map { it.key })
    }

    @Test
    fun `rules override learned for the same app and learned apps have no explanation text`() {
        val events = listOf(
            LaunchEvent("app", wednesday8 - hour),
            LaunchEvent("app", wednesday8 - day - hour),
            LaunchEvent("app", wednesday8 - 2 * day - hour),
        )
        val rules = listOf(rule(1, "app", PredictionRuleType.ALWAYS_SHOW))
        val pinned = PredictionRules.predict(events, setOf("app"), wednesday8, zone, null, rules, 5)
        assertEquals(1, pinned.size)
        assertEquals("Pinned: always", pinned[0].reason)

        val learned = PredictionRules.predict(events, setOf("app"), wednesday8, zone, null, emptyList(), 5)
        assertTrue(learned[0].reason.isEmpty())
        assertFalse(learned[0].pinned)
    }

    @Test
    fun `conflicts warn for ignored rules and overlapping time windows`() {
        val rules = listOf(
            rule(1, "a", PredictionRuleType.NEVER_SUGGEST),
            rule(2, "a", PredictionRuleType.TIME_WINDOW, days = weekdays),
            rule(3, "b", PredictionRuleType.ALWAYS_SHOW),
            rule(4, "b", PredictionRuleType.PLACE, place = PlaceLabel.WORK),
            rule(5, "c", PredictionRuleType.TIME_WINDOW, days = weekdays, start = 7 * 60, end = 9 * 60),
            rule(6, "c", PredictionRuleType.TIME_WINDOW, days = setOf(DayOfWeek.WEDNESDAY), start = 8 * 60, end = 10 * 60),
            rule(7, "d", PredictionRuleType.TIME_WINDOW, days = setOf(DayOfWeek.MONDAY), start = 7 * 60, end = 9 * 60),
            rule(8, "d", PredictionRuleType.TIME_WINDOW, days = setOf(DayOfWeek.TUESDAY), start = 7 * 60, end = 9 * 60),
        )
        val conflicts = PredictionRules.conflicts(rules)
        assertTrue(conflicts.any { it.appKey == "a" && it.kind == RuleConflictKind.NEVER_BEATS_RULE })
        assertTrue(conflicts.any { it.appKey == "b" && it.kind == RuleConflictKind.ALWAYS_BEATS_RULE })
        assertTrue(conflicts.any { it.appKey == "c" && it.kind == RuleConflictKind.OVERLAPPING_WINDOWS })
        assertFalse(conflicts.any { it.appKey == "d" && it.kind == RuleConflictKind.OVERLAPPING_WINDOWS })
    }

    @Test
    fun `learned summary lists counts biggest first with patterns and places`() {
        val tue10 = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tue11 = tue10 + hour
        val tue23 = ZonedDateTime.of(2026, 12, 22, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val wed0 = tue23 + hour
        val wed1 = wed0 + hour
        val events = listOf(
            LaunchEvent("b", tue23, home.latitude, home.longitude),
            LaunchEvent("b", wed0, home.latitude, home.longitude),
            LaunchEvent("b", wed1, home.latitude, home.longitude),
            LaunchEvent("a", tue10, work.latitude, work.longitude),
            LaunchEvent("a", tue11, work.latitude, work.longitude),
        )
        val summary = PredictionRules.summarize(
            events = events,
            counts = mapOf("a" to 2, "b" to 3, "zero" to 0),
            lastLaunch = mapOf("a" to tue11, "b" to wed1),
            zone = zone,
            signals = PredictionSignalState(placeOn = true, locationPermissionGranted = true),
        )
        assertEquals(listOf("b", "a"), summary.apps.map { it.key })
        assertEquals(3, summary.apps[0].launchCount)
        assertEquals(wed1, summary.apps[0].lastLaunch)
        assertEquals(listOf(0, 1, 23), summary.apps[0].hours)
        assertEquals(listOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY), summary.apps[0].days)
        assertEquals(listOf(PlaceLabel.HOME), summary.apps[0].places.map { it.label })
        assertEquals(listOf(10, 11), summary.apps[1].hours)
        assertEquals(listOf(DayOfWeek.TUESDAY), summary.apps[1].days)
        assertEquals(listOf(PlaceLabel.WORK), summary.apps[1].places.map { it.label })
        assertEquals(5, summary.totalEvents)
        assertTrue(summary.places.any { it.label == PlaceLabel.HOME })
        assertTrue(summary.places.any { it.label == PlaceLabel.WORK })
        assertTrue(summary.signals.placeOn)
        assertFalse(summary.signals.usageAccessGranted)
    }

    @Test
    fun `empty learned data says nothing learned and place signal off by default`() {
        val summary = PredictionRules.summarize(emptyList(), emptyMap(), emptyMap(), zone)
        assertTrue(summary.apps.isEmpty())
        assertTrue(summary.places.isEmpty())
        assertEquals(0, summary.totalEvents)
        assertFalse(summary.signals.placeOn)
        assertFalse(summary.signals.locationPermissionGranted)
    }

    @Test
    fun `delete one app keeps other apps and reset clears learned data and rules`() {
        val snapshot = UsageSnapshot(
            counts = mapOf("a" to 2, "b" to 3),
            lastLaunch = mapOf("a" to 10L, "b" to 20L),
            events = listOf(LaunchEvent("a", 10L), LaunchEvent("b", 20L)),
        )
        val afterDelete = UsageEdits.deleteApp(snapshot, "a")
        assertEquals(mapOf("b" to 3), afterDelete.counts)
        assertEquals(mapOf("b" to 20L), afterDelete.lastLaunch)
        assertEquals(listOf("b"), afterDelete.events.map { it.key })

        val cleared = UsageEdits.clearLearned(snapshot)
        assertTrue(cleared.counts.isEmpty() && cleared.lastLaunch.isEmpty() && cleared.events.isEmpty())

        val rules = listOf(rule(1, "a", PredictionRuleType.ALWAYS_SHOW))
        val (resetSnapshot, resetRules) = UsageEdits.resetPredictions(snapshot, rules)
        assertTrue(resetSnapshot.events.isEmpty())
        assertTrue(resetSnapshot.counts.isEmpty())
        assertTrue(resetRules.isEmpty())
    }

    @Test
    fun `rules backup round trip keeps every rule type and enabled flag`() {
        val rules = listOf(
            PredictionRule(id = 1, appKey = "pkg/.Main#0", type = PredictionRuleType.ALWAYS_SHOW),
            PredictionRule(id = 2, appKey = "pkg/.Two#0", type = PredictionRuleType.NEVER_SUGGEST, enabled = false),
            PredictionRule(id = 3, appKey = "pkg/.Three#0", type = PredictionRuleType.PLACE, place = PlaceLabel.WORK),
            PredictionRule(
                id = 4, appKey = "pkg/.Four#0", type = PredictionRuleType.TIME_WINDOW,
                days = weekdays, startMinute = 7 * 60, endMinute = 9 * 60,
            ),
        )
        val json = PredictionRuleCodec.encode(rules)
        assertTrue(PredictionRuleCodec.isValid(json))
        assertTrue(json.contains("\"app\""))
        assertTrue(json.contains("\"type\""))
        assertTrue(json.contains("\"place\""))
        assertTrue(json.contains("\"enabled\""))
        val decoded = PredictionRuleCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(rules.map { PredictionRuleCodec.normalize(it) }, decoded)
    }

    @Test
    fun `restore checks rules and older backups have no rules`() {
        // An older backup has no prediction_rules.json entry: valid, no rules.
        assertEquals(emptyList<PredictionRule>(), PredictionRuleCodec.decodeBackupEntry(null))
        // Broken entries are rejected.
        assertNull(PredictionRuleCodec.decodeBackupEntry("{not json"))
        assertNull(PredictionRuleCodec.decodeBackupEntry("{\"version\":99,\"rules\":[]}"))
        assertNull(PredictionRuleCodec.decodeBackupEntry("{\"rules\":[]}"))
        // Unknown fields are ignored. Invalid rules are skipped; valid rules stay.
        val text = """
            {"version":1,"future":true,"rules":[
              {"app":"pkg/.A#0","type":"always_show","enabled":true,"extra":1},
              {"app":"","type":"always_show"},
              {"app":"pkg/.B#0","type":"bogus"},
              {"app":"pkg/.C#0","type":"time","days":"MON,TUE","startMinute":600,"endMinute":600},
              {"app":"pkg/.D#0","type":"place"},
              {"app":"pkg/.E#0","type":"time","days":"MON,FRI","startMinute":420,"endMinute":540,"enabled":false}
            ]}
        """.trimIndent()
        val rules = PredictionRuleCodec.decodeBackupEntry(text)
        assertEquals(2, rules?.size)
        assertEquals("pkg/.A#0", rules?.get(0)?.appKey)
        assertEquals(PredictionRuleType.TIME_WINDOW, rules?.get(1)?.type)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), rules?.get(1)?.days)
        assertFalse(rules?.get(1)?.enabled ?: true)
    }
}
