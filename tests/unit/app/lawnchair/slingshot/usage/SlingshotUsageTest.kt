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
import app.lawnchair.usage.SlingshotUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class SlingshotUsageTest {

    private val home = GeoPoint(51.5000, -0.1200)
    private val work = GeoPoint(51.5200, -0.1000)

    // Wednesday 2026-12-23 10:00 UTC, in milliseconds.
    private val wednesday10 = ZonedDateTime.of(2026, 12, 23, 10, 0, 0, 0, ZoneId.of("UTC"))
        .toInstant().toEpochMilli()
    private val hour = 3_600_000L
    private val day = 24 * hour

    @Test
    fun `most used ranks by launch count`() {
        val counts = mapOf("a" to 2, "b" to 7, "c" to 4)
        val last = mapOf("a" to 300L, "b" to 100L, "c" to 200L)
        val ranked = SlingshotUsage.mostUsed(counts, last, counts.keys, 2)
        assertEquals(listOf("b", "c"), ranked)
    }

    @Test
    fun `most used breaks a count tie by latest launch then key`() {
        val counts = mapOf("a" to 3, "b" to 3, "c" to 3)
        val last = mapOf("a" to 100L, "b" to 300L, "c" to 300L)
        assertEquals(listOf("b", "c", "a"), SlingshotUsage.mostUsed(counts, last, counts.keys, 5))
    }

    @Test
    fun `most used respects the row limit`() {
        val counts = mapOf("a" to 5, "b" to 4, "c" to 3, "d" to 2)
        val ranked = SlingshotUsage.mostUsed(counts, emptyMap(), counts.keys, 2)
        assertEquals(listOf("a", "b"), ranked)
    }

    @Test
    fun `hidden apps never appear in most used even with the highest count`() {
        val counts = mapOf("hidden" to 99, "shown" to 1, "gone" to 50)
        val visible = setOf("shown", "a")
        val ranked = SlingshotUsage.mostUsed(counts, emptyMap(), visible, 5)
        assertEquals(listOf("shown"), ranked)
        assertFalse(ranked.contains("hidden"))
        assertFalse(ranked.contains("gone"))
    }

    @Test
    fun `hidden apps never appear in predicted even with many recent launches`() {
        val events = listOf(
            LaunchEvent("hidden", wednesday10 - hour),
            LaunchEvent("hidden", wednesday10 - 2 * hour),
            LaunchEvent("shown", wednesday10 - 5 * hour),
        )
        val ranked = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = setOf("shown"),
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            limit = 5,
        )
        assertEquals(listOf("shown"), ranked)
        assertFalse(ranked.contains("hidden"))
    }

    @Test
    fun `recency weight halves every 72 hours and always falls with age`() {
        assertEquals(1.0, SlingshotUsage.recencyWeight(0), 0.0001)
        assertEquals(0.5, SlingshotUsage.recencyWeight(72 * hour), 0.0001)
        assertEquals(0.25, SlingshotUsage.recencyWeight(144 * hour), 0.0001)
        assertEquals(1.0, SlingshotUsage.recencyWeight(-5 * hour), 0.0001)
        assertTrue(SlingshotUsage.recencyWeight(24 * hour) > SlingshotUsage.recencyWeight(120 * hour))
    }

    @Test
    fun `recent launches beat older launches with the same count and context`() {
        // Same weekday, same hour, same place; one app launched recently, the other three days ago.
        val recent = wednesday10 - 2 * hour
        val old = wednesday10 - 6 * day - 2 * hour
        val events = listOf(
            LaunchEvent("old", old),
            LaunchEvent("new", recent),
        )
        val ranked = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = setOf("old", "new"),
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            limit = 5,
        )
        assertEquals(listOf("new", "old"), ranked)
    }

    @Test
    fun `time of day weight peaks at the same hour and is circular`() {
        assertEquals(2.0, SlingshotUsage.timeOfDayWeight(10, 10), 0.0001)
        assertEquals(0.5, SlingshotUsage.timeOfDayWeight(22, 10), 0.01)
        assertEquals(
            SlingshotUsage.timeOfDayWeight(23, 0),
            SlingshotUsage.timeOfDayWeight(0, 23),
            0.0001,
        )
        assertTrue(
            SlingshotUsage.timeOfDayWeight(23, 0) > SlingshotUsage.timeOfDayWeight(12, 0),
        )
    }

    @Test
    fun `time of day signal lifts the app used at this hour`() {
        // Both launched today at home, same age in hours? Make both two hours old, so the
        // only difference is the hour bucket: one at 08:00, one at 10:00, checked at 10:00.
        val events = listOf(
            LaunchEvent("morning8", wednesday10 - 2 * hour),
            LaunchEvent("morning10", wednesday10 - hour),
        )
        val ranked = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = setOf("morning8", "morning10"),
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            limit = 5,
        )
        assertEquals(listOf("morning10", "morning8"), ranked)
    }

    @Test
    fun `day of week weight prefers the same day then the same weekday type`() {
        assertEquals(1.4, SlingshotUsage.dayOfWeekWeight(DayOfWeek.WEDNESDAY, DayOfWeek.WEDNESDAY), 0.0001)
        assertEquals(1.1, SlingshotUsage.dayOfWeekWeight(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), 0.0001)
        assertEquals(0.7, SlingshotUsage.dayOfWeekWeight(DayOfWeek.SATURDAY, DayOfWeek.WEDNESDAY), 0.0001)
        assertEquals(1.1, SlingshotUsage.dayOfWeekWeight(DayOfWeek.SUNDAY, DayOfWeek.SATURDAY), 0.0001)
    }

    @Test
    fun `learns home from night launches and work from weekday work hour launches`() {
        val events = ArrayList<LaunchEvent>()
        // Home: three late night launches at 23:00.
        repeat(3) { index ->
            val ts = ZonedDateTime.of(2026, 12, 20 + index, 23, 0, 0, 0, ZoneId.of("UTC"))
                .toInstant().toEpochMilli()
            events.add(LaunchEvent("maps", ts, home.latitude, home.longitude))
        }
        // Work: three weekday 10:00 launches.
        repeat(3) { index ->
            val ts = ZonedDateTime.of(2026, 12, 21 + index, 10, 0, 0, 0, ZoneId.of("UTC"))
                .toInstant().toEpochMilli()
            events.add(LaunchEvent("mail", ts, work.latitude, work.longitude))
        }
        val places = SlingshotUsage.learnPlaces(events, ZoneId.of("UTC"))
        assertEquals(2, places.size)
        val homePlace = places.first { it.label == PlaceLabel.HOME }
        val workPlace = places.first { it.label == PlaceLabel.WORK }
        assertEquals(home.latitude, homePlace.latitude, 0.0001)
        assertEquals(work.latitude, workPlace.latitude, 0.0001)
        assertEquals(3, homePlace.nightLaunches)
        assertEquals(3, workPlace.workTimeLaunches)
    }

    @Test
    fun `current place is a signal and no place falls back to time signals only`() {
        val events = ArrayList<LaunchEvent>()
        repeat(3) { index ->
            val ts = wednesday10 - (index + 1) * hour
            events.add(LaunchEvent("homeApp", ts, home.latitude, home.longitude))
            events.add(LaunchEvent("workApp", ts, work.latitude, work.longitude))
        }
        val visible = setOf("homeApp", "workApp")

        val atHome = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = visible,
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            currentLocation = home,
            limit = 5,
        )
        assertEquals("homeApp", atHome.first())

        val atWork = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = visible,
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            currentLocation = work,
            limit = 5,
        )
        assertEquals("workApp", atWork.first())

        // Without a current location both apps score the same; the key breaks the tie.
        val noLocation = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = visible,
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            currentLocation = null,
            limit = 5,
        )
        assertEquals(setOf("homeApp", "workApp"), noLocation.toSet())

        // Events without stored coordinates still work when no location is available.
        val noCoords = events.map { it.copy(latitude = null, longitude = null) }
        val noCoordsRanked = SlingshotUsage.rankPredicted(
            events = noCoords,
            visibleKeys = visible,
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            currentLocation = home,
            limit = 5,
        )
        assertEquals(setOf("homeApp", "workApp"), noCoordsRanked.toSet())
    }

    @Test
    fun `predicted respects the row limit and ignores unknown apps`() {
        val events = listOf(
            LaunchEvent("a", wednesday10 - hour),
            LaunchEvent("b", wednesday10 - 2 * hour),
            LaunchEvent("c", wednesday10 - 3 * hour),
            LaunchEvent("uninstalled", wednesday10 - hour),
        )
        val ranked = SlingshotUsage.rankPredicted(
            events = events,
            visibleKeys = setOf("a", "b", "c"),
            nowMillis = wednesday10,
            zone = ZoneId.of("UTC"),
            limit = 2,
        )
        assertEquals(listOf("a", "b"), ranked)
    }

    @Test
    fun `predicted overlap drops several most used apps and fills the slots with the next ranked apps`() {
        val candidates = listOf("chrome", "gmail", "maps", "photos", "camera", "calendar", "clock")
        val excluded = setOf("chrome", "gmail", "maps")
        val shown = SlingshotUsage.predictedWithoutOverlap(candidates, excluded, 4)
        assertEquals(listOf("photos", "camera", "calendar", "clock"), shown)
        assertEquals(4, shown.size)
        assertFalse(shown.any { it in excluded })
    }

    @Test
    fun `predicted overlap shows fewer apps when there are not enough other candidates`() {
        val candidates = listOf("chrome", "gmail", "maps")
        val excluded = setOf("chrome", "gmail", "photos")
        val shown = SlingshotUsage.predictedWithoutOverlap(candidates, excluded, 4)
        assertEquals(listOf("maps"), shown)
        assertEquals(shown.size, shown.toSet().size)
        assertEquals(
            emptyList<String>(),
            SlingshotUsage.predictedWithoutOverlap(candidates, setOf("chrome", "gmail", "maps"), 4),
        )
    }

    @Test
    fun `predicted overlap keeps the full ranked list when most used is off`() {
        val candidates = listOf("chrome", "maps", "camera")
        assertEquals(candidates, SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 3))
        assertEquals(listOf("chrome", "maps"), SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 2))
        assertEquals(emptyList<String>(), SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 0))
    }

    @Test
    fun `distance helper is zero for the same point and about 150 m for a small offset`() {
        assertEquals(0.0, SlingshotUsage.distanceMeters(51.5, -0.12, 51.5, -0.12), 0.01)
        assertEquals(111.0, SlingshotUsage.distanceMeters(51.5, -0.12, 51.501, -0.12), 1.0)
    }
}
