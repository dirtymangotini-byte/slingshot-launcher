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

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Values of the six small settings in 2.0.13. All stay on the phone. */
@Serializable
data class SmallWinsValues(
    val pureBlackDark: Boolean = false,
    val ultraImmersive: Boolean = false,
    val darkScheduleEnabled: Boolean = false,
    val darkScheduleStartMinute: Int = DarkSchedule.DEFAULT_START_MINUTE,
    val darkScheduleEndMinute: Int = DarkSchedule.DEFAULT_END_MINUTE,
    val folderSwipeUpExpanded: Boolean = false,
    val faceDownScreenOff: Boolean = false,
    val drawerLetterIndex: Boolean = false,
) {
    fun normalized(): SmallWinsValues = copy(
        darkScheduleStartMinute = DarkSchedule.clampMinute(darkScheduleStartMinute),
        darkScheduleEndMinute = DarkSchedule.clampMinute(darkScheduleEndMinute),
    )
}

/** Dark theme time window rules. Pure functions so the JVM tests can cover midnight wrap. */
object DarkSchedule {
    const val DEFAULT_START_MINUTE = 20 * 60
    const val DEFAULT_END_MINUTE = 7 * 60

    fun clampMinute(minute: Int): Int = minute.coerceIn(0, 23 * 60 + 59)

    fun minuteOfDay(hour: Int, minute: Int): Int = clampMinute(hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59))

    fun format(minute: Int): String {
        val value = clampMinute(minute)
        return "%02d:%02d".format(value / 60, value % 60)
    }

    /**
     * True when [nowMinute] (minutes after midnight) is inside the window from [startMinute]
     * to [endMinute]. The end minute is exclusive. A start later than the end wraps past
     * midnight (20:00 to 07:00 is dark from 20:00 to 23:59 and from 00:00 to 06:59).
     * Equal start and end means an empty window, so the theme stays light.
     */
    fun isDarkAt(nowMinute: Int, startMinute: Int, endMinute: Int): Boolean {
        val now = clampMinute(nowMinute)
        val start = clampMinute(startMinute)
        val end = clampMinute(endMinute)
        if (start == end) return false
        return if (start < end) {
            now >= start && now < end
        } else {
            now >= start || now < end
        }
    }

    fun isDarkAt(nowMinute: Int, values: SmallWinsValues): Boolean =
        values.darkScheduleEnabled &&
            isDarkAt(nowMinute, values.darkScheduleStartMinute, values.darkScheduleEndMinute)

    fun nowMinute(): Int {
        val calendar = java.util.Calendar.getInstance()
        return minuteOfDay(calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE))
    }

    /**
     * Effective dark theme. The manual Light and Dark choices win; Follow system uses the
     * Android dark theme switch unless the time window is turned on.
     */
    fun effectiveDark(themeChoice: String, systemDark: Boolean, values: SmallWinsValues, nowMinute: Int): Boolean =
        when (themeChoice) {
            "light" -> false
            "dark" -> true
            else -> if (values.darkScheduleEnabled) isDarkAt(nowMinute, values) else systemDark
        }
}

/** Reads and writes the six settings in one private SharedPreferences file. */
object SmallWinsSettings {
    const val PREFS_NAME = "slingshot_small_wins"
    const val JSON_ENTRY = "small_wins.json"
    const val KEY_PURE_BLACK_DARK = "pure_black_dark"
    const val KEY_ULTRA_IMMERSIVE = "ultra_immersive"
    const val KEY_DARK_SCHEDULE_ENABLED = "dark_schedule_enabled"
    const val KEY_DARK_SCHEDULE_START = "dark_schedule_start_minute"
    const val KEY_DARK_SCHEDULE_END = "dark_schedule_end_minute"
    const val KEY_FOLDER_SWIPE_UP = "folder_swipe_up_expanded"
    const val KEY_FACE_DOWN_SCREEN_OFF = "face_down_screen_off"
    const val KEY_DRAWER_LETTER_INDEX = "drawer_letter_index"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun values(context: Context): SmallWinsValues {
        val p = prefs(context)
        return SmallWinsValues(
            pureBlackDark = p.getBoolean(KEY_PURE_BLACK_DARK, false),
            ultraImmersive = p.getBoolean(KEY_ULTRA_IMMERSIVE, false),
            darkScheduleEnabled = p.getBoolean(KEY_DARK_SCHEDULE_ENABLED, false),
            darkScheduleStartMinute = p.getInt(KEY_DARK_SCHEDULE_START, DarkSchedule.DEFAULT_START_MINUTE),
            darkScheduleEndMinute = p.getInt(KEY_DARK_SCHEDULE_END, DarkSchedule.DEFAULT_END_MINUTE),
            folderSwipeUpExpanded = p.getBoolean(KEY_FOLDER_SWIPE_UP, false),
            faceDownScreenOff = p.getBoolean(KEY_FACE_DOWN_SCREEN_OFF, false),
            drawerLetterIndex = p.getBoolean(KEY_DRAWER_LETTER_INDEX, false),
        ).normalized()
    }

    @JvmStatic
    fun setValues(context: Context, values: SmallWinsValues) {
        val v = values.normalized()
        prefs(context).edit()
            .putBoolean(KEY_PURE_BLACK_DARK, v.pureBlackDark)
            .putBoolean(KEY_ULTRA_IMMERSIVE, v.ultraImmersive)
            .putBoolean(KEY_DARK_SCHEDULE_ENABLED, v.darkScheduleEnabled)
            .putInt(KEY_DARK_SCHEDULE_START, v.darkScheduleStartMinute)
            .putInt(KEY_DARK_SCHEDULE_END, v.darkScheduleEndMinute)
            .putBoolean(KEY_FOLDER_SWIPE_UP, v.folderSwipeUpExpanded)
            .putBoolean(KEY_FACE_DOWN_SCREEN_OFF, v.faceDownScreenOff)
            .putBoolean(KEY_DRAWER_LETTER_INDEX, v.drawerLetterIndex)
            .apply()
    }

    fun update(context: Context, block: (SmallWinsValues) -> SmallWinsValues) {
        setValues(context, block(values(context)))
    }

    @JvmStatic
    fun pureBlackDark(context: Context): Boolean = values(context).pureBlackDark

    /** True when the pure black dark theme should paint right now (setting on and dark active). */
    @JvmStatic
    fun pureBlackActive(context: Context): Boolean {
        if (!pureBlackDark(context)) return false
        return com.android.launcher3.Utilities.isDarkTheme(context)
    }

    @JvmStatic
    fun ultraImmersive(context: Context): Boolean = values(context).ultraImmersive

    @JvmStatic
    fun darkScheduleEnabled(context: Context): Boolean = values(context).darkScheduleEnabled

    @JvmStatic
    fun folderSwipeUpExpanded(context: Context): Boolean = values(context).folderSwipeUpExpanded

    @JvmStatic
    fun faceDownScreenOff(context: Context): Boolean = values(context).faceDownScreenOff

    @JvmStatic
    fun drawerLetterIndex(context: Context): Boolean = values(context).drawerLetterIndex

    fun encodeJson(values: SmallWinsValues): String = json.encodeToString(SmallWinsValues.serializer(), values.normalized())

    fun decodeJson(text: String?): SmallWinsValues? {
        if (text.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(SmallWinsValues.serializer(), text) }.getOrNull()?.normalized()
    }
}

/**
 * Right-edge A-Z plus # index for the vertical app drawer. [sectionNames] are the section
 * headers on the first app of each letter, in the order shown in the drawer.
 */
object DrawerLetterIndex {
    val letters: List<String> = ('A'..'Z').map { it.toString() } + "#"
    const val MIN_APPS_FOR_INDEX = 20

    fun letterFor(label: String): String {
        val first = label.trim().firstOrNull() ?: return "#"
        val upper = first.uppercaseChar()
        return if (upper in 'A'..'Z') upper.toString() else "#"
    }

    /** Maps each A-Z / # letter to the first section name in [sectionNames] for that bucket. */
    fun sectionLetters(sectionNames: List<String>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        sectionNames.forEachIndexed { index, name ->
            val letter = letterFor(name)
            if (letter !in result) result[letter] = index
        }
        return result
    }

    /** First section index for a tapped letter, or null when no app starts with that letter. */
    fun targetSectionIndex(letter: String, sectionNames: List<String>): Int? {
        val wanted = letterFor(letter)
        return sectionNames.indexOfFirst { letterFor(it) == wanted }.takeIf { it >= 0 }
    }

    fun shouldShow(
        enabled: Boolean,
        drawerList: Boolean,
        groupedByCategory: Boolean,
        flowerGrid: Boolean,
        sortedByName: Boolean,
        appCount: Int,
    ): Boolean = enabled && drawerList && !groupedByCategory && !flowerGrid && sortedByName &&
        appCount >= MIN_APPS_FOR_INDEX
}

/** Face-down detection helpers. The proximity sensor needs no permission. */
object FaceDown {
    /** Most proximity sensors report near as a non-zero value and far as 0. */
    fun isNear(value: Float, maxRange: Float): Boolean = value > 0f && value <= maxRange

    /** True when Slingshot may react: setting on, sensor present, home screen visible. */
    fun canEnable(sensorAvailable: Boolean, settingOn: Boolean): Boolean = sensorAvailable && settingOn

    fun disabledReason(sensorAvailable: Boolean): String? =
        if (sensorAvailable) null else "No proximity sensor on this phone"
}
