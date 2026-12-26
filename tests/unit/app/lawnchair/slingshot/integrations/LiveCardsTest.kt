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
package app.lawnchair.slingshot.integrations.livecards

import app.lawnchair.slingshot.integrations.Integrations
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCardsTest {

    @Test
    fun `all three integrations start off`() {
        assertTrue(Integrations.DEFAULT_ENABLED.isEmpty())
        for (kind in Integrations.Kind.entries) {
            assertFalse(kind in Integrations.DEFAULT_ENABLED)
        }
    }

    @Test
    fun `default live cards are media calendar battery and alarm`() {
        assertEquals(
            setOf(LiveCard.MEDIA, LiveCard.CALENDAR, LiveCard.BATTERY, LiveCard.ALARM),
            LiveCardsLogic.DEFAULT_CARDS,
        )
        assertEquals(
            listOf(LiveCard.MEDIA, LiveCard.CALENDAR, LiveCard.BATTERY, LiveCard.ALARM),
            LiveCardsLogic.enabledCards(LiveCardsLogic.DEFAULT_CARDS),
        )
    }

    @Test
    fun `card order is fixed and missing selection falls back to media`() {
        val picked = linkedSetOf(LiveCard.ALARM, LiveCard.MESSAGES, LiveCard.MEDIA, LiveCard.HOME)
        assertEquals(
            listOf(LiveCard.MESSAGES, LiveCard.HOME, LiveCard.MEDIA, LiveCard.ALARM),
            LiveCardsLogic.enabledCards(picked),
        )
        assertEquals(listOf(LiveCard.MEDIA), LiveCardsLogic.enabledCards(emptySet()))
        assertEquals(LiveCard.entries.indexOf(LiveCard.HOME), LiveCardsLogic.displayedChildIndex(picked, 1))
    }

    @Test
    fun `flip wraps around enabled cards`() {
        assertEquals(1, LiveCardsLogic.nextIndex(0, 3))
        assertEquals(2, LiveCardsLogic.prevIndex(0, 3))
        assertEquals(0, LiveCardsLogic.nextIndex(2, 3))
        assertEquals(2, LiveCardsLogic.nextIndex(7, 3))
    }

    @Test
    fun `calendar permission off path gives the off message and hint`() {
        assertEquals("Calendar is off", LiveCardsLogic.calendarOffMessage(false))
        assertEquals(
            "Allow calendar access in Slingshot settings",
            LiveCardsLogic.calendarOffHint(false),
        )
        assertNull(LiveCardsLogic.calendarOffMessage(true))
        assertNull(LiveCardsLogic.calendarOffHint(true))
    }

    @Test
    fun `live cards renderer checks the calendar permission before querying events`() {
        val source = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/livecards/LiveCardsRenderer.kt",
        ).readText()
        val offIndex = source.indexOf("LiveCardsLogic.calendarOffMessage(granted)")
        val queryIndex = source.indexOf("ComboWidgetRenderer.nextCalendarEvent(context)")
        assertTrue("calendar off check missing", offIndex >= 0)
        assertTrue("calendar event lookup missing", queryIndex >= 0)
        assertTrue("calendar lookup must come after the off check", offIndex < queryIndex)
        assertTrue(source.contains("Manifest.permission.READ_CALENDAR"))
    }

    @Test
    fun `next alarm text handles no alarm and a timed alarm`() {
        assertEquals("No alarm set", LiveCardsLogic.alarmText(null))
        assertEquals("No alarm set", LiveCardsLogic.alarmText(0L))
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 25, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val alarm = now + 2L * 60 * 60 * 1000
        assertTrue(LiveCardsLogic.alarmText(alarm, now).startsWith("Today "))
    }

    @Test
    fun `messages and smart home pages need their integration and access`() {
        assertFalse(LiveCardsLogic.messagesVisible(false, true))
        assertFalse(LiveCardsLogic.messagesVisible(true, false))
        assertTrue(LiveCardsLogic.messagesVisible(true, true))
        assertFalse(LiveCardsLogic.smartHomeVisible(false, 35))
        assertFalse(LiveCardsLogic.smartHomeVisible(true, 29))
        assertTrue(LiveCardsLogic.smartHomeVisible(true, 30))
    }
}
