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

import android.content.Context
import android.content.SharedPreferences
import app.lawnchair.slingshot.extras.CardConditions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Cards that the Live cards panel can show, in flip order. */
enum class LiveCard(val key: String) {
    MESSAGES("messages"),
    HOME("home"),
    MEDIA("media"),
    CALENDAR("calendar"),
    BATTERY("battery"),
    ALARM("alarm"),
    ;

    companion object {
        fun fromKey(key: String): LiveCard? = entries.firstOrNull { it.key == key }

        fun fromKeys(keys: Collection<String>?): Set<LiveCard> =
            keys?.mapNotNull { fromKey(it) }?.toSet() ?: emptySet()

        fun keysOf(cards: Set<LiveCard>): Set<String> = cards.map { it.key }.toSet()
    }
}

/** Pure rules for the Live cards panel. */
object LiveCardsLogic {

    /** Default panel cards: now playing, next calendar event, battery and next alarm. */
    val DEFAULT_CARDS: Set<LiveCard> = setOf(
        LiveCard.MEDIA,
        LiveCard.CALENDAR,
        LiveCard.BATTERY,
        LiveCard.ALARM,
    )

    fun enabledCards(selected: Set<LiveCard>): List<LiveCard> {
        val ordered = LiveCard.entries.filter { it in selected }
        return ordered.ifEmpty { listOf(LiveCard.MEDIA) }
    }

    fun normalizeIndex(index: Int, count: Int): Int {
        if (count <= 0) return 0
        val mod = index % count
        return if (mod < 0) mod + count else mod
    }

    fun nextIndex(current: Int, count: Int): Int =
        if (count <= 0) 0 else (normalizeIndex(current, count) + 1) % count

    fun prevIndex(current: Int, count: Int): Int =
        if (count <= 0) 0 else (normalizeIndex(current, count) - 1 + count) % count

    fun displayedChildIndex(selected: Set<LiveCard>, index: Int): Int {
        val cards = enabledCards(selected)
        return LiveCard.entries.indexOf(cards[normalizeIndex(index, cards.size)])
    }

    /** Calendar card text when READ_CALENDAR is off. Null means the card may query the calendar. */
    fun calendarOffMessage(permissionGranted: Boolean): String? =
        if (permissionGranted) null else "Calendar is off"

    fun calendarOffHint(permissionGranted: Boolean): String? =
        if (permissionGranted) null else "Allow calendar access in Slingshot settings"

    /** Next alarm text. null means Android reports no next alarm. */
    fun alarmText(nextAlarm: Long?, now: Long = System.currentTimeMillis()): String {
        if (nextAlarm == null || nextAlarm <= 0L) return "No alarm set"
        val whenCal = Calendar.getInstance().apply { timeInMillis = nextAlarm }
        val nowCal = Calendar.getInstance().apply { timeInMillis = now }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = now + 24L * 60 * 60 * 1000
        }
        val sameDay = nowCal.get(Calendar.YEAR) == whenCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == whenCal.get(Calendar.DAY_OF_YEAR)
        val isTomorrow = tomorrow.get(Calendar.YEAR) == whenCal.get(Calendar.YEAR) &&
            tomorrow.get(Calendar.DAY_OF_YEAR) == whenCal.get(Calendar.DAY_OF_YEAR)
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nextAlarm))
        return when {
            sameDay -> "Today $time"
            isTomorrow -> "Tomorrow $time"
            else -> SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(nextAlarm))
        }
    }

    /** Whether the Live cards card is enabled for rendering. */
    fun liveCardsVisible(integrationEnabled: Boolean): Boolean = integrationEnabled

    /** Whether the Messages page can show rows. */
    fun messagesVisible(integrationEnabled: Boolean, accessGranted: Boolean): Boolean =
        integrationEnabled && accessGranted

    /** Whether the Smart home page can show providers. */
    fun smartHomeVisible(integrationEnabled: Boolean, apiLevel: Int): Boolean =
        integrationEnabled && apiLevel >= 30
}

/** Per-widget card selection for the Live cards panel. Card choices are not notification text. */
object LiveCardsStore {

    const val PREFS_NAME = "slingshot_live_cards"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun cards(context: Context, widgetId: Int): Set<LiveCard> {
        val p = prefs(context)
        val key = "cards_$widgetId"
        if (!p.contains(key)) return LiveCardsLogic.DEFAULT_CARDS
        val stored = p.getStringSet(key, null) ?: return LiveCardsLogic.DEFAULT_CARDS
        val base = LiveCard.fromKeys(stored).ifEmpty { LiveCardsLogic.DEFAULT_CARDS }
        val visible = CardConditions.visible(context, widgetId, base) { it.key }
        return visible.ifEmpty { base }.toSet()
    }

    fun setCards(context: Context, widgetId: Int, cards: Set<LiveCard>) {
        val safe = cards.ifEmpty { setOf(LiveCard.MEDIA) }
        prefs(context).edit().putStringSet("cards_$widgetId", LiveCard.keysOf(safe)).apply()
    }

    fun index(context: Context, widgetId: Int): Int {
        val count = LiveCardsLogic.enabledCards(cards(context, widgetId)).size
        return LiveCardsLogic.normalizeIndex(prefs(context).getInt("index_$widgetId", 0), count)
    }

    fun setIndex(context: Context, widgetId: Int, index: Int) {
        val count = LiveCardsLogic.enabledCards(cards(context, widgetId)).size
        prefs(context).edit().putInt("index_$widgetId", LiveCardsLogic.normalizeIndex(index, count)).apply()
    }

    fun remove(context: Context, widgetId: Int) {
        prefs(context).edit()
            .remove("cards_$widgetId")
            .remove("index_$widgetId")
            .apply()
        CardConditions.removeWidget(context, widgetId)
    }
}
