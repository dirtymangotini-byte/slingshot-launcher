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

import android.content.Context
import android.content.SharedPreferences
import app.lawnchair.slingshot.extras.CardConditions

/** Small on-phone store for each combo widget's cards, size and shown card, plus its data. */
object ComboWidgetStore {

    const val PREFS_NAME = "slingshot_combo"

    private const val KEY_WEATHER_TEMP = "weather_temp"
    private const val KEY_WEATHER_CODE = "weather_code"
    private const val KEY_WEATHER_AT = "weather_at"
    private const val KEY_MEDIA_TITLE = "media_title"
    private const val KEY_MEDIA_ARTIST = "media_artist"
    private const val KEY_MEDIA_PLAYING = "media_playing"

    data class WeatherInfo(val tempC: Double, val code: Int, val updatedAt: Long)
    data class MediaInfo(val title: String, val artist: String, val playing: Boolean)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun cards(context: Context, widgetId: Int): Set<ComboCard> {
        val p = prefs(context)
        val key = "cards_$widgetId"
        if (!p.contains(key)) return ComboStack.DEFAULT_CARDS
        val stored = p.getStringSet(key, null) ?: return ComboStack.DEFAULT_CARDS
        val base = ComboCard.fromKeys(stored).ifEmpty { ComboStack.DEFAULT_CARDS }
        val visible = CardConditions.visible(context, widgetId, base) { it.key }
        return visible.ifEmpty { base }.toSet()
    }

    fun setCards(context: Context, widgetId: Int, cards: Set<ComboCard>) {
        val safe = cards.ifEmpty { setOf(ComboCard.CLOCK) }
        prefs(context).edit().putStringSet("cards_$widgetId", ComboCard.keysOf(safe)).apply()
    }

    fun size(context: Context, widgetId: Int): ComboSize =
        ComboSize.fromKey(prefs(context).getString("size_$widgetId", null))

    fun setSize(context: Context, widgetId: Int, size: ComboSize) {
        prefs(context).edit().putString("size_$widgetId", size.key).apply()
    }

    /** Slingshot 2.0.38: the news feed shown in the widget's news card. */
    fun newsSourceId(context: Context, widgetId: Int): String? =
        prefs(context).getString("news_source_$widgetId", null)?.takeIf { it.isNotBlank() }

    fun setNewsSource(context: Context, widgetId: Int, sourceId: String?) {
        val editor = prefs(context).edit()
        if (sourceId.isNullOrBlank()) editor.remove("news_source_$widgetId")
        else editor.putString("news_source_$widgetId", sourceId)
        editor.apply()
    }

    fun index(context: Context, widgetId: Int): Int {
        val count = ComboStack.enabledCards(cards(context, widgetId)).size
        return ComboStack.normalizeIndex(prefs(context).getInt("index_$widgetId", 0), count)
    }

    fun setIndex(context: Context, widgetId: Int, index: Int) {
        val count = ComboStack.enabledCards(cards(context, widgetId)).size
        prefs(context).edit().putInt("index_$widgetId", ComboStack.normalizeIndex(index, count)).apply()
    }

    fun remove(context: Context, widgetId: Int) {
        prefs(context).edit()
            .remove("cards_$widgetId")
            .remove("size_$widgetId")
            .remove("index_$widgetId")
            .remove("news_source_$widgetId")
            .apply()
        CardConditions.removeWidget(context, widgetId)
    }

    fun weather(context: Context): WeatherInfo? {
        val p = prefs(context)
        val at = p.getLong(KEY_WEATHER_AT, 0L)
        if (at <= 0L) return null
        return WeatherInfo(
            tempC = p.getFloat(KEY_WEATHER_TEMP, 0f).toDouble(),
            code = p.getInt(KEY_WEATHER_CODE, -1),
            updatedAt = at,
        )
    }

    fun saveWeather(context: Context, weather: WeatherInfo) {
        prefs(context).edit()
            .putFloat(KEY_WEATHER_TEMP, weather.tempC.toFloat())
            .putInt(KEY_WEATHER_CODE, weather.code)
            .putLong(KEY_WEATHER_AT, weather.updatedAt)
            .apply()
    }

    fun media(context: Context): MediaInfo? {
        val p = prefs(context)
        val title = p.getString(KEY_MEDIA_TITLE, null)?.takeIf { it.isNotBlank() } ?: return null
        return MediaInfo(
            title = title,
            artist = p.getString(KEY_MEDIA_ARTIST, "") ?: "",
            playing = p.getBoolean(KEY_MEDIA_PLAYING, false),
        )
    }

    fun saveMedia(context: Context, media: MediaInfo?) {
        val editor = prefs(context).edit()
        if (media == null || media.title.isBlank()) {
            editor.remove(KEY_MEDIA_TITLE).remove(KEY_MEDIA_ARTIST).remove(KEY_MEDIA_PLAYING)
        } else {
            editor.putString(KEY_MEDIA_TITLE, media.title)
                .putString(KEY_MEDIA_ARTIST, media.artist)
                .putBoolean(KEY_MEDIA_PLAYING, media.playing)
        }
        editor.apply()
    }
}
