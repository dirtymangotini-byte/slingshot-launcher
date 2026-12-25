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

import java.util.Locale

/** The cards a combo widget stack can hold, in the order they flip. */
enum class ComboCard(val key: String) {
    CLOCK("clock"),
    WEATHER("weather"),
    NEWS("news"),
    CALENDAR("calendar"),
    BATTERY("battery"),
    MUSIC("music"),
    ;

    companion object {
        fun fromKey(key: String): ComboCard? = entries.firstOrNull { it.key == key }

        fun fromKeys(keys: Collection<String>?): Set<ComboCard> =
            keys?.mapNotNull { fromKey(it) }?.toSet() ?: emptySet()

        fun keysOf(cards: Set<ComboCard>): Set<String> = cards.map { it.key }.toSet()
    }
}

/** Card sizes for the combo widget: the target cells when it is added, and its layout. */
enum class ComboSize(val key: String, val cellWidth: Int, val cellHeight: Int) {
    SMALL("small", 2, 2),
    MEDIUM("medium", 4, 2),
    LARGE("large", 4, 3),
    ;

    companion object {
        fun fromKey(key: String?): ComboSize = entries.firstOrNull { it.key == key?.lowercase(Locale.US) } ?: MEDIUM
    }
}

/**
 * Pure ordering rules for the combo widget stack: which cards show, in what order, and which one
 * comes next or before. Works the same for tap, swipe and the small arrows.
 */
object ComboStack {

    /** All six cards are on by default. */
    val DEFAULT_CARDS: Set<ComboCard> = ComboCard.entries.toSet()

    /** Enabled cards in the fixed card order (clock, weather, news, calendar, battery, music). */
    fun enabledCards(selected: Set<ComboCard>): List<ComboCard> {
        val ordered = ComboCard.entries.filter { it in selected }
        return ordered.ifEmpty { listOf(ComboCard.CLOCK) }
    }

    fun normalizeIndex(index: Int, count: Int): Int {
        if (count <= 0) return 0
        val mod = index % count
        return if (mod < 0) mod + count else mod
    }

    /** Index after flipping forward; wraps from the last card to the first. */
    fun nextIndex(current: Int, count: Int): Int =
        if (count <= 0) 0 else (normalizeIndex(current, count) + 1) % count

    /** Index after flipping back; wraps from the first card to the last. */
    fun prevIndex(current: Int, count: Int): Int =
        if (count <= 0) 0 else (normalizeIndex(current, count) - 1 + count) % count

    /** The card shown at [index] for the selected set, or null when the set is empty. */
    fun cardAt(selected: Set<ComboCard>, index: Int): ComboCard? {
        val cards = enabledCards(selected)
        if (cards.isEmpty()) return null
        return cards[normalizeIndex(index, cards.size)]
    }

    /** The fixed child number of a card in the widget layouts (children follow the enum order). */
    fun flipperChildIndex(card: ComboCard): Int = ComboCard.entries.indexOf(card)

    /**
     * The child number the widget's ViewFlipper must show for enabled-card position [index].
     * Disabled cards stay in the layout, so enabled index 0 can map to child 1 or higher.
     */
    fun displayedChildIndex(selected: Set<ComboCard>, index: Int): Int {
        val cards = enabledCards(selected)
        return flipperChildIndex(cards[normalizeIndex(index, cards.size)])
    }
}
