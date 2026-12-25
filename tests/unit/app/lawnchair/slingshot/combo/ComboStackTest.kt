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
package app.lawnchair.slingshot.combo

import org.junit.Assert.assertEquals
import org.junit.Test

class ComboStackTest {

    @Test
    fun stackOrderIsClockWeatherNewsCalendarBatteryMusic() {
        assertEquals(
            listOf(
                ComboCard.CLOCK,
                ComboCard.WEATHER,
                ComboCard.NEWS,
                ComboCard.CALENDAR,
                ComboCard.BATTERY,
                ComboCard.MUSIC,
            ),
            ComboStack.enabledCards(ComboStack.DEFAULT_CARDS),
        )
    }

    @Test
    fun stackOrderFollowsCardOrderNotPickOrder() {
        val picked = linkedSetOf(ComboCard.MUSIC, ComboCard.CALENDAR, ComboCard.CLOCK)
        assertEquals(
            listOf(ComboCard.CLOCK, ComboCard.CALENDAR, ComboCard.MUSIC),
            ComboStack.enabledCards(picked),
        )
    }

    @Test
    fun nextFlipsForwardAndWraps() {
        val count = 3
        assertEquals(1, ComboStack.nextIndex(0, count))
        assertEquals(2, ComboStack.nextIndex(1, count))
        assertEquals(0, ComboStack.nextIndex(2, count))
        assertEquals(0, ComboStack.nextIndex(5, count))
    }

    @Test
    fun prevFlipsBackAndWraps() {
        val count = 3
        assertEquals(2, ComboStack.prevIndex(0, count))
        assertEquals(0, ComboStack.prevIndex(1, count))
        assertEquals(1, ComboStack.prevIndex(2, count))
        // -1 is the same slot as the last card (2); the card before it is 1.
        assertEquals(1, ComboStack.prevIndex(-1, count))
    }

    @Test
    fun singleCardStackStaysOnSameCard() {
        assertEquals(0, ComboStack.nextIndex(0, 1))
        assertEquals(0, ComboStack.prevIndex(0, 1))
        assertEquals(ComboCard.BATTERY, ComboStack.cardAt(setOf(ComboCard.BATTERY), 7))
    }

    @Test
    fun emptySelectionFallsBackToClock() {
        assertEquals(listOf(ComboCard.CLOCK), ComboStack.enabledCards(emptySet()))
        assertEquals(ComboCard.CLOCK, ComboStack.cardAt(emptySet(), 0))
        assertEquals(0, ComboStack.normalizeIndex(2, 1))
    }

    @Test
    fun cardAtUsesEnabledCardsOnly() {
        val selected = setOf(ComboCard.CLOCK, ComboCard.NEWS, ComboCard.BATTERY)
        assertEquals(ComboCard.CLOCK, ComboStack.cardAt(selected, 0))
        assertEquals(ComboCard.NEWS, ComboStack.cardAt(selected, 1))
        assertEquals(ComboCard.BATTERY, ComboStack.cardAt(selected, 2))
        assertEquals(ComboCard.CLOCK, ComboStack.cardAt(selected, 3))
    }

    @Test
    fun normalizeIndexHandlesNegativeAndZeroCount() {
        assertEquals(0, ComboStack.normalizeIndex(0, 0))
        assertEquals(0, ComboStack.nextIndex(3, 0))
        assertEquals(0, ComboStack.prevIndex(3, 0))
        assertEquals(4, ComboStack.normalizeIndex(-2, 6))
        assertEquals(2, ComboStack.normalizeIndex(-4, 6))
    }

    @Test
    fun cardKeysRoundTrip() {
        val keys = ComboCard.keysOf(setOf(ComboCard.NEWS, ComboCard.MUSIC))
        assertEquals(setOf("news", "music"), keys)
        assertEquals(setOf(ComboCard.NEWS, ComboCard.MUSIC), ComboCard.fromKeys(keys))
        assertEquals(emptySet<ComboCard>(), ComboCard.fromKeys(setOf("unknown")))
        assertEquals(ComboCard.WEATHER, ComboCard.fromKey("weather"))
    }

    @Test
    fun displayedChildMapsEnabledCardToItsFixedLayoutChild() {
        val selected = setOf(ComboCard.WEATHER, ComboCard.NEWS)
        assertEquals(ComboCard.WEATHER.ordinal, ComboStack.displayedChildIndex(selected, 0))
        assertEquals(ComboCard.NEWS.ordinal, ComboStack.displayedChildIndex(selected, 1))
        // Wrap from the last enabled card back to the first.
        assertEquals(ComboCard.WEATHER.ordinal, ComboStack.displayedChildIndex(selected, 2))
        // With every card on, the child number equals the enabled-card position.
        for (i in ComboCard.entries.indices) {
            assertEquals(i, ComboStack.displayedChildIndex(ComboStack.DEFAULT_CARDS, i))
        }
        // An empty selection falls back to clock, child 0.
        assertEquals(0, ComboStack.displayedChildIndex(emptySet(), 0))
        assertEquals(ComboCard.MUSIC.ordinal, ComboStack.flipperChildIndex(ComboCard.MUSIC))
    }

    @Test
    fun sizeDefaultsToMedium() {
        assertEquals(ComboSize.MEDIUM, ComboSize.fromKey(null))
        assertEquals(ComboSize.MEDIUM, ComboSize.fromKey("huge"))
        assertEquals(ComboSize.SMALL, ComboSize.fromKey("small"))
        assertEquals(ComboSize.LARGE, ComboSize.fromKey("LARGE"))
        assertEquals(2, ComboSize.SMALL.cellWidth)
        assertEquals(3, ComboSize.LARGE.cellHeight)
    }
}
