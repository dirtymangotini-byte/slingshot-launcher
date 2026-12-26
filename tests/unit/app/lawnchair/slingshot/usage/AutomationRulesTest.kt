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

import app.lawnchair.backup.BackupPreview
import app.lawnchair.slingshot.predictions.PredictionWidgetGrid
import app.lawnchair.slingshot.predictions.PredictionWidgetLogic
import app.lawnchair.usage.ActivityKind
import app.lawnchair.usage.AutomationRule
import app.lawnchair.usage.AutomationRuleCodec
import app.lawnchair.usage.AutomationRules
import app.lawnchair.usage.ConditionType
import app.lawnchair.usage.LaunchEvent
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PredictedItem
import app.lawnchair.usage.PredictionPowerPolicy
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleCodec
import app.lawnchair.usage.PredictionRuleType
import app.lawnchair.usage.PredictionRules
import app.lawnchair.usage.RingerState
import app.lawnchair.usage.RotationState
import app.lawnchair.usage.RuleActionType
import app.lawnchair.usage.RuleCondition
import app.lawnchair.usage.RuleEvalContext
import app.lawnchair.usage.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class AutomationRulesTest {

    private val zone = ZoneId.of("UTC")
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val wed8 = ZonedDateTime.of(2026, 12, 23, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val wed23 = ZonedDateTime.of(2026, 12, 23, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val thu5 = ZonedDateTime.of(2026, 12, 24, 5, 59, 0, 0, zone).toInstant().toEpochMilli()
    private val thu6 = ZonedDateTime.of(2026, 12, 24, 6, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val sat8 = ZonedDateTime.of(2026, 12, 26, 8, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun ctx(
        now: Long = wed8,
        wifiConnected: Boolean = false,
        wifiSsid: String? = null,
        mobileData: Boolean = false,
        bluetoothConnected: Boolean = false,
        bluetoothDevices: Set<String> = emptySet(),
        bluetoothAudio: Boolean = false,
        charging: Boolean = false,
        batteryPercent: Int = -1,
        batterySaver: Boolean = false,
        headphones: Boolean = false,
        mediaPlaying: Boolean = false,
        ringer: RingerState = RingerState.RING,
        dndOn: Boolean = false,
        activity: ActivityKind? = null,
        screenOn: Boolean = false,
        lastUnlockMillis: Long? = null,
        recentAppKeys: Map<String, Long> = emptyMap(),
        calendarEventInProgress: Boolean = false,
        rotation: RotationState? = null,
        place: PlaceLabel? = null,
    ) = RuleEvalContext(
        nowMillis = now,
        zone = zone,
        wifiConnected = wifiConnected,
        wifiSsid = wifiSsid,
        mobileData = mobileData,
        bluetoothConnected = bluetoothConnected,
        bluetoothDevices = bluetoothDevices,
        bluetoothAudio = bluetoothAudio,
        charging = charging,
        batteryPercent = batteryPercent,
        batterySaver = batterySaver,
        headphones = headphones,
        mediaPlaying = mediaPlaying,
        ringer = ringer,
        dndOn = dndOn,
        activity = activity,
        screenOn = screenOn,
        lastUnlockMillis = lastUnlockMillis,
        recentAppKeys = recentAppKeys,
        calendarEventInProgress = calendarEventInProgress,
        rotation = rotation,
        place = place,
    )

    private fun rule(
        id: Long = 1L,
        name: String = "",
        enabled: Boolean = true,
        priority: Int = 0,
        conditions: List<RuleCondition>,
        action: RuleActionType = RuleActionType.SUGGEST,
        apps: List<String> = listOf("pkg/.App#0"),
    ) = AutomationRule(id, name, enabled, priority, conditions, action, apps)

    private fun matches(condition: RuleCondition, context: RuleEvalContext): Boolean =
        AutomationRules.conditionMatches(condition, context).first

    @Test
    fun `time ranges match inside outside and across midnight`() {
        val ranges = RuleCondition.time(TimeRange(22 * 60, 6 * 60), TimeRange(12 * 60, 13 * 60))
        assertTrue(matches(ranges, ctx(now = wed23)))
        assertTrue(matches(ranges, ctx(now = thu5)))
        assertFalse(matches(ranges, ctx(now = thu6)))
        val midday = ZonedDateTime.of(2026, 12, 23, 12, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(matches(ranges, ctx(now = midday)))
        val before = ZonedDateTime.of(2026, 12, 23, 21, 59, 0, 0, zone).toInstant().toEpochMilli()
        assertFalse(matches(ranges, ctx(now = before)))
    }

    @Test
    fun `days quick picks work and all conditions must match`() {
        val days = RuleCondition.days(AutomationRules.WEEKDAYS)
        assertTrue(matches(days, ctx(now = wed8)))
        assertFalse(matches(days, ctx(now = sat8)))
        assertTrue(matches(RuleCondition.days(AutomationRules.WEEKEND), ctx(now = sat8)))
        assertTrue(matches(RuleCondition.days(AutomationRules.EVERY_DAY), ctx(now = sat8)))

        val rule = rule(conditions = listOf(
            days,
            RuleCondition.time(TimeRange(7 * 60, 9 * 60)),
            RuleCondition.wifi(RuleCondition.WIFI_ANY),
        ))
        assertTrue(AutomationRules.evaluate(rule, ctx(now = wed8, wifiConnected = true)).matched)
        assertFalse(AutomationRules.evaluate(rule, ctx(now = wed8, wifiConnected = false)).matched)
        assertFalse(AutomationRules.evaluate(rule, ctx(now = sat8, wifiConnected = true)).matched)
        assertFalse(AutomationRules.evaluate(rule, ctx(now = wed8 + hour, wifiConnected = true)).matched)
        val failed = AutomationRules.evaluate(rule, ctx(now = wed8, wifiConnected = false))
        assertTrue(failed.explanation().startsWith("Does not match."))
        assertTrue(failed.explanation().contains("Wi-Fi is not connected"))
    }

    @Test
    fun `wifi named any and mobile data conditions match`() {
        val named = RuleCondition.wifi(RuleCondition.WIFI_SPECIFIC, "Home")
        assertTrue(matches(named, ctx(wifiConnected = true, wifiSsid = "Home")))
        assertFalse(matches(named, ctx(wifiConnected = true, wifiSsid = "Cafe")))
        assertFalse(matches(named, ctx(wifiConnected = false, wifiSsid = "Home")))
        assertTrue(matches(RuleCondition.wifi(RuleCondition.WIFI_ANY), ctx(wifiConnected = true)))
        assertFalse(matches(RuleCondition.wifi(RuleCondition.WIFI_ANY), ctx(wifiConnected = false)))
        val mobile = RuleCondition.wifi(RuleCondition.WIFI_MOBILE)
        assertTrue(matches(mobile, ctx(mobileData = true, wifiConnected = false)))
        assertFalse(matches(mobile, ctx(mobileData = true, wifiConnected = true)))
        assertFalse(matches(mobile, ctx(mobileData = false, wifiConnected = false)))
    }

    @Test
    fun `bluetooth named audio and nothing connected conditions match`() {
        val named = RuleCondition.bluetooth(RuleCondition.BLUETOOTH_SPECIFIC, "Buds")
        assertTrue(matches(named, ctx(bluetoothConnected = true, bluetoothDevices = setOf("Buds"))))
        assertFalse(matches(named, ctx(bluetoothConnected = true, bluetoothDevices = setOf("Car"))))
        assertFalse(matches(named, ctx(bluetoothConnected = false, bluetoothDevices = setOf("Buds"))))
        assertTrue(matches(RuleCondition.bluetooth(RuleCondition.BLUETOOTH_ANY_AUDIO), ctx(bluetoothAudio = true)))
        assertFalse(matches(RuleCondition.bluetooth(RuleCondition.BLUETOOTH_ANY_AUDIO), ctx(bluetoothAudio = false)))
        assertTrue(matches(RuleCondition.bluetooth(RuleCondition.BLUETOOTH_NONE), ctx(bluetoothConnected = false)))
        assertFalse(matches(RuleCondition.bluetooth(RuleCondition.BLUETOOTH_NONE), ctx(bluetoothConnected = true)))
    }

    @Test
    fun `wifi and bluetooth together must both match`() {
        val rule = rule(conditions = listOf(
            RuleCondition.wifi(RuleCondition.WIFI_SPECIFIC, "Home"),
            RuleCondition.bluetooth(RuleCondition.BLUETOOTH_SPECIFIC, "Buds"),
        ))
        val both = ctx(
            wifiConnected = true, wifiSsid = "Home",
            bluetoothConnected = true, bluetoothDevices = setOf("Buds"),
        )
        assertTrue(AutomationRules.evaluate(rule, both).matched)
        assertFalse(AutomationRules.evaluate(rule, both.copy(bluetoothConnected = false)).matched)
        assertFalse(AutomationRules.evaluate(rule, both.copy(wifiSsid = "Work")).matched)
    }

    @Test
    fun `charging battery percentage and saver conditions match`() {
        assertTrue(matches(RuleCondition.charging(RuleCondition.CHARGING_YES), ctx(charging = true)))
        assertFalse(matches(RuleCondition.charging(RuleCondition.CHARGING_YES), ctx(charging = false)))
        assertTrue(matches(RuleCondition.charging(RuleCondition.CHARGING_NO), ctx(charging = false)))
        val below = RuleCondition.charging(RuleCondition.CHARGING_BELOW, 20)
        assertTrue(matches(below, ctx(batteryPercent = 19)))
        assertFalse(matches(below, ctx(batteryPercent = 20)))
        assertFalse(matches(below, ctx(batteryPercent = -1)))
        val above = RuleCondition.charging(RuleCondition.CHARGING_ABOVE, 80)
        assertTrue(matches(above, ctx(batteryPercent = 81)))
        assertFalse(matches(above, ctx(batteryPercent = 80)))
        assertTrue(matches(RuleCondition.charging(RuleCondition.CHARGING_SAVER), ctx(batterySaver = true)))
        assertFalse(matches(RuleCondition.charging(RuleCondition.CHARGING_SAVER), ctx(batterySaver = false)))
    }

    @Test
    fun `audio ringer and do not disturb conditions match`() {
        assertTrue(matches(RuleCondition.audio(RuleCondition.AUDIO_HEADPHONES), ctx(headphones = true)))
        assertFalse(matches(RuleCondition.audio(RuleCondition.AUDIO_HEADPHONES), ctx(headphones = false)))
        assertTrue(matches(RuleCondition.audio(RuleCondition.AUDIO_MEDIA), ctx(mediaPlaying = true)))
        assertTrue(matches(RuleCondition.ringer(RuleCondition.RINGER_SILENT), ctx(ringer = RingerState.SILENT)))
        assertTrue(matches(RuleCondition.ringer(RuleCondition.RINGER_VIBRATE), ctx(ringer = RingerState.VIBRATE)))
        assertTrue(matches(RuleCondition.ringer(RuleCondition.RINGER_RING), ctx(ringer = RingerState.RING)))
        assertFalse(matches(RuleCondition.ringer(RuleCondition.RINGER_SILENT), ctx(ringer = RingerState.RING)))
        assertTrue(matches(RuleCondition.ringer(RuleCondition.RINGER_DND), ctx(dndOn = true)))
        assertFalse(matches(RuleCondition.ringer(RuleCondition.RINGER_DND), ctx(dndOn = false)))
    }

    @Test
    fun `activity screen and unlock conditions match`() {
        ActivityKind.entries.forEach { activity ->
            assertTrue(matches(RuleCondition.activity(activity.key), ctx(activity = activity)))
            assertFalse(matches(RuleCondition.activity(activity.key), ctx(activity = null)))
        }
        assertTrue(matches(RuleCondition.activity(RuleCondition.ACTIVITY_WALKING), ctx(activity = ActivityKind.WALKING)))
        assertFalse(matches(RuleCondition.activity(RuleCondition.ACTIVITY_RUNNING), ctx(activity = ActivityKind.WALKING)))
        assertTrue(matches(RuleCondition.screen(RuleCondition.SCREEN_ON), ctx(screenOn = true)))
        val unlock = RuleCondition.screen(RuleCondition.SCREEN_JUST_UNLOCKED)
        assertTrue(matches(unlock, ctx(now = wed8 + 30_000L, screenOn = true, lastUnlockMillis = wed8)))
        assertFalse(matches(unlock, ctx(now = wed8 + 61_000L, screenOn = true, lastUnlockMillis = wed8)))
        assertFalse(matches(unlock, ctx(now = wed8 + 30_000L, screenOn = false, lastUnlockMillis = wed8)))
    }

    @Test
    fun `after app calendar rotation and place conditions match`() {
        val after = RuleCondition.afterApp("pkg/.Chat#0", 5)
        assertTrue(matches(after, ctx(recentAppKeys = mapOf("pkg/.Chat#0" to wed8 - 4 * 60_000L))))
        assertFalse(matches(after, ctx(recentAppKeys = mapOf("pkg/.Chat#0" to wed8 - 6 * 60_000L))))
        assertFalse(matches(after, ctx(recentAppKeys = mapOf("pkg/.Other#0" to wed8))))
        assertTrue(matches(RuleCondition.calendar(), ctx(calendarEventInProgress = true)))
        assertFalse(matches(RuleCondition.calendar(), ctx(calendarEventInProgress = false)))
        assertTrue(matches(RuleCondition.rotation(RuleCondition.ROTATION_PORTRAIT), ctx(rotation = RotationState.PORTRAIT)))
        assertTrue(matches(RuleCondition.rotation(RuleCondition.ROTATION_LANDSCAPE), ctx(rotation = RotationState.LANDSCAPE)))
        assertFalse(matches(RuleCondition.rotation(RuleCondition.ROTATION_PORTRAIT), ctx(rotation = RotationState.LANDSCAPE)))
        assertTrue(matches(RuleCondition.place(PlaceLabel.HOME), ctx(place = PlaceLabel.HOME)))
        assertFalse(matches(RuleCondition.place(PlaceLabel.HOME), ctx(place = PlaceLabel.WORK)))
        assertFalse(matches(RuleCondition.place(PlaceLabel.HOME), ctx(place = null)))
    }

    @Test
    fun `first matching rule wins and move changes the order`() {
        val always = RuleCondition.time(TimeRange(0, 24 * 60))
        val suggest = rule(id = 1, priority = 1, conditions = listOf(always), action = RuleActionType.SUGGEST, apps = listOf("pkg/.A#0"))
        val hide = rule(id = 2, priority = 0, conditions = listOf(always), action = RuleActionType.HIDE, apps = listOf("pkg/.B#0"))
        val disabled = rule(id = 3, priority = 2, enabled = false, conditions = listOf(always), apps = listOf("pkg/.C#0"))
        val rules = listOf(suggest, hide, disabled)
        val first = AutomationRules.firstMatch(rules, ctx())
        assertEquals(2L, first.rule?.id)
        assertEquals(setOf("pkg/.B#0"), AutomationRules.hiddenApps(rules, ctx()))
        assertNull(AutomationRules.suggestedApps(rules, ctx()))

        val moved = AutomationRules.move(rules, 2, up = false)
        assertEquals(listOf(1L, 2L, 3L), AutomationRules.ordered(moved).map { it.id })
        val afterMove = AutomationRules.firstMatch(moved, ctx())
        assertEquals(1L, afterMove.rule?.id)
        assertEquals(listOf("pkg/.A#0"), AutomationRules.suggestedApps(moved, ctx())?.second)
        assertTrue(AutomationRules.hiddenApps(moved, ctx()).isEmpty())

        // Up at the top does nothing; renumber writes 0, 1, 2.
        assertEquals(listOf(2L, 1L, 3L), AutomationRules.renumber(listOf(suggest, hide, disabled)).map { it.id })
        assertEquals(listOf(0, 1, 2), AutomationRules.renumber(listOf(suggest, hide, disabled)).map { it.priority })
    }

    @Test
    fun `rule sentence reads as one plain line and test explains why`() {
        val r = rule(
            conditions = listOf(
                RuleCondition.place(PlaceLabel.HOME),
                RuleCondition.days(AutomationRules.WEEKDAYS),
                RuleCondition.time(TimeRange(7 * 60, 9 * 60)),
            ),
            apps = listOf("gmail", "slack"),
        )
        val labels = mapOf("gmail" to "Gmail", "slack" to "Slack")
        assertEquals("At home, weekdays, 7am to 9am: suggest Gmail and Slack", AutomationRules.describeRule(r) { labels[it] ?: it })
        val named = r.copy(name = "Morning", action = RuleActionType.HIDE)
        assertEquals(
            "Morning: at home, weekdays, 7am to 9am: hide Gmail and Slack from predictions",
            AutomationRules.describeRule(named) { labels[it] ?: it },
        )
        val eval = AutomationRules.evaluate(named, ctx(now = wed8, place = PlaceLabel.HOME))
        assertTrue(eval.matched)
        assertTrue(eval.explanation().startsWith("Matches now."))
        val miss = AutomationRules.evaluate(named, ctx(now = sat8, place = PlaceLabel.WORK))
        assertFalse(miss.matched)
        assertTrue(miss.explanation().startsWith("Does not match."))
        assertTrue(miss.explanation().contains("place"))
    }

    @Test
    fun `rule actions change predictions and respect manual never suggest`() {
        val events = listOf(
            LaunchEvent("learned1", wed8 - hour),
            LaunchEvent("learned1", wed8 - 2 * hour),
            LaunchEvent("learned2", wed8 - 3 * hour),
            LaunchEvent("learned2", wed8 - 4 * hour),
        )
        val hidden = PredictionRules.predict(
            events = events,
            visibleKeys = setOf("learned1", "learned2", "suggested"),
            nowMillis = wed8,
            zone = zone,
            currentLocation = null,
            rules = emptyList(),
            limit = 3,
            hiddenKeys = setOf("learned1"),
            suggested = listOf(PredictedItem("suggested", "Rule: Morning", pinned = true, ruleId = 9)),
        )
        assertEquals("suggested", hidden.first().key)
        assertEquals("Rule: Morning", hidden.first().reason)
        assertFalse(hidden.any { it.key == "learned1" })
        assertTrue(hidden.any { it.key == "learned2" })

        // An older Never suggest rule still beats a custom suggestion.
        val legacy = listOf(PredictionRule(id = 1, appKey = "suggested", type = PredictionRuleType.NEVER_SUGGEST))
        val blocked = PredictionRules.predict(
            events = emptyList(),
            visibleKeys = setOf("suggested"),
            nowMillis = wed8,
            zone = zone,
            currentLocation = null,
            rules = legacy,
            limit = 3,
            suggested = listOf(PredictedItem("suggested", "Rule: Morning", pinned = true, ruleId = 9)),
        )
        assertTrue(blocked.isEmpty())
    }

    @Test
    fun `rule validation rejects incomplete rules and accepts cross midnight ranges`() {
        val valid = rule(conditions = listOf(RuleCondition.time(TimeRange(22 * 60, 6 * 60))))
        assertNotNull(AutomationRules.normalize(valid))
        assertNull(AutomationRules.normalize(valid.copy(conditions = emptyList())))
        assertNull(AutomationRules.normalize(valid.copy(actionApps = emptyList())))
        assertNull(AutomationRules.normalize(valid.copy(actionApps = listOf(" "))))
        assertNull(AutomationRules.normalizeCondition(RuleCondition.time(TimeRange(60, 60))))
        assertNull(AutomationRules.normalizeCondition(RuleCondition.time(TimeRange(-1, 60))))
        assertNull(AutomationRules.normalizeCondition(RuleCondition.wifi(RuleCondition.WIFI_SPECIFIC, "")))
        assertNull(AutomationRules.normalizeCondition(RuleCondition(ConditionType.CHARGING, option = RuleCondition.CHARGING_BELOW, number = 101)))
        assertNull(AutomationRules.normalizeCondition(RuleCondition.afterApp("")))
        assertNotNull(AutomationRules.normalizeCondition(RuleCondition.bluetooth(RuleCondition.BLUETOOTH_SPECIFIC, "Buds")))
    }

    @Test
    fun `custom rule backup round trip keeps every condition and stays compatible`() {
        val conditions = listOf(
            RuleCondition.time(TimeRange(22 * 60, 6 * 60), TimeRange(12 * 60, 13 * 60)),
            RuleCondition.days(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
            RuleCondition.place(PlaceLabel.WORK),
            RuleCondition.wifi(RuleCondition.WIFI_SPECIFIC, "Home"),
            RuleCondition.bluetooth(RuleCondition.BLUETOOTH_SPECIFIC, "Buds"),
            RuleCondition.charging(RuleCondition.CHARGING_BELOW, 25),
            RuleCondition.audio(RuleCondition.AUDIO_MEDIA),
            RuleCondition.ringer(RuleCondition.RINGER_DND),
            RuleCondition.activity(RuleCondition.ACTIVITY_DRIVING),
            RuleCondition.screen(RuleCondition.SCREEN_JUST_UNLOCKED),
            RuleCondition.afterApp("pkg/.Chat#0", 15),
            RuleCondition.calendar(),
            RuleCondition.rotation(RuleCondition.ROTATION_LANDSCAPE),
        )
        val custom = AutomationRule(
            id = 4L, name = "All conditions", enabled = false, priority = 2,
            conditions = conditions, action = RuleActionType.HIDE, actionApps = listOf("pkg/.A#0", "pkg/.B#0"),
        )
        val legacy = listOf(
            PredictionRule(id = 1, appKey = "pkg/.L#0", type = PredictionRuleType.ALWAYS_SHOW),
            PredictionRule(
                id = 2, appKey = "pkg/.T#0", type = PredictionRuleType.TIME_WINDOW,
                days = AutomationRules.WEEKDAYS, startMinute = 7 * 60, endMinute = 9 * 60,
            ),
        )
        val json = PredictionRuleCodec.encode(legacy, listOf(custom))
        assertTrue(PredictionRuleCodec.isValid(json))
        assertEquals(legacy.map { PredictionRuleCodec.normalize(it) }, PredictionRuleCodec.decode(json))
        val decoded = PredictionRuleCodec.decodeAutomation(json)
        assertNotNull(decoded)
        assertEquals(listOf(custom), decoded)
        assertEquals(listOf(custom), PredictionRuleCodec.decodeAutomationBackupEntry(json))
        assertTrue(PredictionRuleCodec.decodeAutomation(winningLegacyOnly(legacy)).orEmpty().isEmpty())
        assertEquals(emptyList<AutomationRule>(), PredictionRuleCodec.decodeAutomationBackupEntry(null))
        assertNull(PredictionRuleCodec.decodeAutomation("{broken"))
        assertNull(AutomationRuleCodec.decodeRuleText("{\"action\":\"suggest\",\"conditions\":[],\"actionApps\":[]}"))
        // Older fields are ignored and older builds can still read the legacy rules in a new backup.
        val withExtra = "{\"version\":1,\"rules\":[{\"app\":\"pkg/.A#0\",\"type\":\"always_show\"}]," +
            "\"automationRules\":[{\"bogus\":true}]}"
        assertEquals(1, PredictionRuleCodec.decode(withExtra)?.size)
        assertTrue(PredictionRuleCodec.decodeAutomation(withExtra).orEmpty().isEmpty())
    }

    private fun winningLegacyOnly(legacy: List<PredictionRule>): String =
        PredictionRuleCodec.encode(legacy)

    @Test
    fun `next edge returns the next time day boundary or null`() {
        val overnight = rule(conditions = listOf(RuleCondition.time(TimeRange(22 * 60, 6 * 60))))
        val before = ZonedDateTime.of(2026, 12, 23, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(wed23 - hour, AutomationRules.nextEdgeMillis(listOf(overnight), emptyList(), before, zone))
        assertEquals(thu6, AutomationRules.nextEdgeMillis(listOf(overnight), emptyList(), wed23 + hour, zone))
        assertNull(AutomationRules.nextEdgeMillis(listOf(overnight.copy(enabled = false)), emptyList(), before, zone))
        assertNull(AutomationRules.nextEdgeMillis(emptyList(), emptyList(), before, zone))

        val daysOnly = rule(conditions = listOf(RuleCondition.days(AutomationRules.EVERY_DAY)))
        val nextDay = ZonedDateTime.of(2026, 12, 24, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(nextDay, AutomationRules.nextEdgeMillis(listOf(daysOnly), emptyList(), before, zone))

        val legacy = listOf(
            PredictionRule(
                id = 1, appKey = "pkg/.A#0", type = PredictionRuleType.TIME_WINDOW,
                days = setOf(DayOfWeek.WEDNESDAY), startMinute = 9 * 60, endMinute = 10 * 60,
            ),
        )
        val nextWednesday = ZonedDateTime.of(2026, 12, 30, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(nextWednesday, AutomationRules.nextEdgeMillis(emptyList(), legacy, thu6, zone))
    }

    @Test
    fun `low power policy listens only when active and debounces updates`() {
        assertFalse(PredictionPowerPolicy.shouldListen(false, false))
        assertTrue(PredictionPowerPolicy.shouldListen(true, false))
        assertTrue(PredictionPowerPolicy.shouldListen(false, true))
        assertTrue(PredictionPowerPolicy.shouldListen(true, true))
        assertEquals(0L, PredictionPowerPolicy.debounceMs(batterySaver = false, immediate = true))
        assertEquals(PredictionPowerPolicy.DEBOUNCE_MS, PredictionPowerPolicy.debounceMs(batterySaver = false))
        assertEquals(PredictionPowerPolicy.SAVER_DEBOUNCE_MS, PredictionPowerPolicy.debounceMs(batterySaver = true))
        assertTrue(PredictionPowerPolicy.SAVER_DEBOUNCE_MS > PredictionPowerPolicy.DEBOUNCE_MS)

        val wifiOnly = rule(conditions = listOf(RuleCondition.wifi(RuleCondition.WIFI_ANY)))
        assertEquals(setOf("wifi"), PredictionPowerPolicy.neededSignals(listOf(wifiOnly), false))
        assertTrue(PredictionPowerPolicy.neededSignals(listOf(wifiOnly), true).containsAll(
            setOf("wifi", "bluetooth", "charging", "audio", "screen", "rotation", "time"),
        ))
        assertEquals(emptySet<String>(), PredictionPowerPolicy.neededSignals(emptyList(), false))

        val activity = rule(conditions = listOf(RuleCondition.activity(RuleCondition.ACTIVITY_WALKING)))
        assertTrue(AutomationRules.needsActivity(listOf(activity)))
        assertTrue("activity" in PredictionPowerPolicy.neededSignals(listOf(activity), false))
        val timeAndDays = rule(conditions = listOf(
            RuleCondition.time(TimeRange(7 * 60, 9 * 60)),
            RuleCondition.days(AutomationRules.WEEKDAYS),
        ))
        assertTrue("time" in PredictionPowerPolicy.neededSignals(listOf(timeAndDays), false))
        assertFalse("time" in PredictionPowerPolicy.neededSignals(listOf(wifiOnly), false))
    }

    @Test
    fun `prediction widgets offer three grid sizes and back up with settings`() {
        assertEquals(listOf(2, 4, 8), PredictionWidgetGrid.entries.map { it.count })
        assertEquals(2, PredictionWidgetGrid.TWO_BY_ONE.columns)
        assertEquals(2, PredictionWidgetGrid.TWO_BY_TWO.rows)
        assertEquals(4, PredictionWidgetGrid.FOUR_BY_TWO.columns)
        assertEquals(PredictionWidgetGrid.TWO_BY_TWO, PredictionWidgetGrid.fromKey(null))
        assertEquals(PredictionWidgetGrid.FOUR_BY_TWO, PredictionWidgetGrid.fromKey("4x2"))
        val keys = (1..10).map { "app$it" }
        assertEquals(keys.take(2), PredictionWidgetLogic.slice(keys, PredictionWidgetGrid.TWO_BY_ONE))
        assertEquals(keys.take(4), PredictionWidgetLogic.slice(keys, PredictionWidgetGrid.TWO_BY_TWO))
        assertEquals(keys.take(8), PredictionWidgetLogic.slice(keys, PredictionWidgetGrid.FOUR_BY_TWO))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_app_widgets.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_rule_signals.xml"))
    }
}
