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
package app.lawnchair.slingshot.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmallWinsTest {

    @Test
    fun `evening to morning window wraps past midnight`() {
        val start = 20 * 60
        val end = 7 * 60
        assertFalse(DarkSchedule.isDarkAt(19 * 60 + 59, start, end))
        assertTrue(DarkSchedule.isDarkAt(20 * 60, start, end))
        assertTrue(DarkSchedule.isDarkAt(23 * 60 + 59, start, end))
        assertTrue(DarkSchedule.isDarkAt(0, start, end))
        assertTrue(DarkSchedule.isDarkAt(6 * 60 + 59, start, end))
        assertFalse(DarkSchedule.isDarkAt(7 * 60, start, end))
        assertFalse(DarkSchedule.isDarkAt(12 * 60, start, end))
    }

    @Test
    fun `same day window and equal times`() {
        assertFalse(DarkSchedule.isDarkAt(8 * 60 + 59, 9 * 60, 17 * 60))
        assertTrue(DarkSchedule.isDarkAt(9 * 60, 9 * 60, 17 * 60))
        assertTrue(DarkSchedule.isDarkAt(16 * 60 + 59, 9 * 60, 17 * 60))
        assertFalse(DarkSchedule.isDarkAt(17 * 60, 9 * 60, 17 * 60))
        // Equal start and end is an empty window, never dark.
        assertFalse(DarkSchedule.isDarkAt(12 * 60, 12 * 60, 12 * 60))
        // Values are clamped to a valid day.
        assertTrue(DarkSchedule.isDarkAt(0, -50, 10))
        assertEquals(23 * 60 + 59, DarkSchedule.clampMinute(99999))
    }

    @Test
    fun `defaults are 20 to 7 and follow system off by default`() {
        val values = SmallWinsValues()
        assertEquals(20 * 60, values.darkScheduleStartMinute)
        assertEquals(7 * 60, values.darkScheduleEndMinute)
        assertFalse(values.darkScheduleEnabled)
        assertFalse(values.pureBlackDark)
        assertFalse(values.ultraImmersive)
        assertFalse(values.folderSwipeUpExpanded)
        assertFalse(values.faceDownScreenOff)
        assertFalse(values.drawerLetterIndex)
        assertEquals("20:00", DarkSchedule.format(values.darkScheduleStartMinute))
        assertEquals("07:00", DarkSchedule.format(values.darkScheduleEndMinute))
        assertEquals(DarkSchedule.minuteOfDay(20, 0), values.darkScheduleStartMinute)
    }

    @Test
    fun `effective theme follows manual choice then system then schedule`() {
        val values = SmallWinsValues(darkScheduleEnabled = true, darkScheduleStartMinute = 20 * 60, darkScheduleEndMinute = 7 * 60)
        // Manual choices always win.
        assertFalse(DarkSchedule.effectiveDark("light", systemDark = true, values = values, nowMinute = 23 * 60))
        assertTrue(DarkSchedule.effectiveDark("dark", systemDark = false, values = values, nowMinute = 12 * 60))
        // Schedule on: time window decides.
        assertTrue(DarkSchedule.effectiveDark("system", systemDark = false, values = values, nowMinute = 22 * 60))
        assertFalse(DarkSchedule.effectiveDark("system", systemDark = true, values = values, nowMinute = 12 * 60))
        // Schedule off: Android 12+ system dark theme switch decides.
        val followSystem = values.copy(darkScheduleEnabled = false)
        assertTrue(DarkSchedule.effectiveDark("system", systemDark = true, values = followSystem, nowMinute = 12 * 60))
        assertFalse(DarkSchedule.effectiveDark("system", systemDark = false, values = followSystem, nowMinute = 22 * 60))
    }

    @Test
    fun `settings JSON round trip keeps every value and rejects bad input`() {
        val values = SmallWinsValues(
            pureBlackDark = true,
            ultraImmersive = true,
            darkScheduleEnabled = true,
            darkScheduleStartMinute = 21 * 60 + 30,
            darkScheduleEndMinute = 6 * 60 + 15,
            folderSwipeUpExpanded = true,
            faceDownScreenOff = true,
            drawerLetterIndex = true,
        )
        val json = SmallWinsSettings.encodeJson(values)
        assertEquals(values, SmallWinsSettings.decodeJson(json))
        assertNotNull(SmallWinsSettings.decodeJson("{}")?.darkScheduleStartMinute)
        assertNull(SmallWinsSettings.decodeJson("not json"))
        assertNull(SmallWinsSettings.decodeJson(null))
        assertNull(SmallWinsSettings.decodeJson(""))
        val clamped = SmallWinsSettings.decodeJson("""{"darkScheduleStartMinute":99999,"darkScheduleEndMinute":-4}""")
        assertEquals(23 * 60 + 59, clamped?.darkScheduleStartMinute)
        assertEquals(0, clamped?.darkScheduleEndMinute)
    }

    @Test
    fun `settings persistence keys and backup entries cover all six settings`() {
        val settings = File("lawnchair/src/app/lawnchair/slingshot/settings/SmallWinsSettings.kt").readText()
        listOf(
            "pure_black_dark",
            "ultra_immersive",
            "dark_schedule_enabled",
            "dark_schedule_start_minute",
            "dark_schedule_end_minute",
            "folder_swipe_up_expanded",
            "face_down_screen_off",
            "drawer_letter_index",
        ).forEach { key -> assertTrue("Missing pref key $key", settings.contains("\"$key\"")) }
        val lawnchairBackup = File("lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt").readText()
        assertTrue(lawnchairBackup.contains("slingshot_small_wins.xml"))
        val slingshotBackup = File("lawnchair/src/app/lawnchair/slingshot/backup/SlingshotBackup.kt").readText()
        assertTrue(slingshotBackup.contains("SmallWinsSettings.JSON_ENTRY"))
        assertTrue(slingshotBackup.contains("SmallWinsSettings.setValues"))
        assertTrue(slingshotBackup.contains("SmallWinsSettings.encodeJson"))
    }

    @Test
    fun `settings JSON schema lists all six settings`() {
        val schema = File("docs/slingshot-settings.schema.json").readText()
        listOf(
            "pureBlackDark",
            "ultraImmersive",
            "darkScheduleEnabled",
            "darkScheduleStartMinute",
            "darkScheduleEndMinute",
            "folderSwipeUpExpanded",
            "faceDownScreenOff",
            "drawerLetterIndex",
        ).forEach { key -> assertTrue("Schema is missing $key", schema.contains("\"$key\"")) }
    }

    @Test
    fun `letter index maps labels to A to Z plus hash`() {
        assertEquals("A", DrawerLetterIndex.letterFor("Amazon"))
        assertEquals("Z", DrawerLetterIndex.letterFor("zebra"))
        assertEquals("#", DrawerLetterIndex.letterFor("1Password"))
        assertEquals("#", DrawerLetterIndex.letterFor(""))
        assertEquals("#", DrawerLetterIndex.letterFor("  "))
        assertEquals(27, DrawerLetterIndex.letters.size)
        assertEquals("A", DrawerLetterIndex.letters.first())
        assertEquals("Z", DrawerLetterIndex.letters[25])
        assertEquals("#", DrawerLetterIndex.letters.last())
    }

    @Test
    fun `letter index jumps to the first section for that letter`() {
        val sections = listOf("1Password", "Amazon", "Calendar", "Chrome", "Zillow", "Zebra")
        val map = DrawerLetterIndex.sectionLetters(sections)
        assertEquals(1, map["A"])
        assertEquals(2, map["C"])
        assertEquals(4, map["Z"])
        assertEquals(0, map["#"])
        assertEquals(1, DrawerLetterIndex.targetSectionIndex("a", sections))
        assertEquals(2, DrawerLetterIndex.targetSectionIndex("c", sections))
        assertEquals(0, DrawerLetterIndex.targetSectionIndex("#", sections))
        assertNull(DrawerLetterIndex.targetSectionIndex("Q", sections))
    }

    @Test
    fun `letter index shows only in flat name sorted vertical drawer with enough apps`() {
        val base = mapOf(
            "enabled" to true,
            "drawerList" to true,
            "groupedByCategory" to false,
            "flowerGrid" to false,
            "sortedByName" to true,
            "appCount" to 40,
        )
        assertTrue(DrawerLetterIndex.shouldShow(true, true, false, false, true, 40))
        assertFalse(DrawerLetterIndex.shouldShow(false, true, false, false, true, 40))
        assertFalse(DrawerLetterIndex.shouldShow(true, false, false, false, true, 40))
        assertFalse(DrawerLetterIndex.shouldShow(true, true, true, false, true, 40))
        assertFalse(DrawerLetterIndex.shouldShow(true, true, false, true, true, 40))
        assertFalse(DrawerLetterIndex.shouldShow(true, true, false, false, false, 40))
        assertFalse(DrawerLetterIndex.shouldShow(true, true, false, false, true, 19))
        assertTrue(DrawerLetterIndex.shouldShow(true, true, false, false, true, 20))
        assertEquals(6, base.size)
    }

    @Test
    fun `face down helpers are honest about sensors`() {
        assertTrue(FaceDown.isNear(5f, 5f))
        assertTrue(FaceDown.isNear(1f, 8f))
        assertFalse(FaceDown.isNear(0f, 5f))
        assertFalse(FaceDown.isNear(5f, 5f) && FaceDown.isNear(8f, 5f))
        assertTrue(FaceDown.canEnable(sensorAvailable = true, settingOn = true))
        assertFalse(FaceDown.canEnable(sensorAvailable = false, settingOn = true))
        assertFalse(FaceDown.canEnable(sensorAvailable = true, settingOn = false))
        assertNull(FaceDown.disabledReason(sensorAvailable = true))
        assertNotNull(FaceDown.disabledReason(sensorAvailable = false))
    }

    @Test
    fun `plain search words are in the added strings`() {
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText().lowercase()
        listOf("pure black", "immersive", "dark theme schedule", "letter index", "face down").forEach { phrase ->
            assertTrue("Missing plain phrase $phrase", strings.contains(phrase))
        }
    }
}
