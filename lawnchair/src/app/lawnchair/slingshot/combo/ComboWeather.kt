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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONObject

/**
 * Local weather for the combo widget from Open-Meteo: a free public forecast feed with no key
 * and no account. It uses the last known coarse location on the phone and does nothing when
 * location is off or not allowed.
 */
object ComboWeather {

    private const val STALE_AFTER_MS = 60 * 60 * 1000L
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 7_000

    fun isStale(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val weather = ComboWidgetStore.weather(context) ?: return true
        return now - weather.updatedAt >= STALE_AFTER_MS || now < weather.updatedAt
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun lastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        return try {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            manager.getProviders(true).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Fetches a fresh forecast and saves it. Returns true when the saved value changed. */
    fun refresh(context: Context): Boolean {
        val location = lastKnownLocation(context) ?: return false
        return try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=" +
                String.format(Locale.US, "%.3f", location.latitude) +
                "&longitude=" +
                String.format(Locale.US, "%.3f", location.longitude) +
                "&current=temperature_2m,weather_code&timezone=auto"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "Slingshot/1.8 (Android; combo widget)")
            }
            val body = try {
                conn.connect()
                if (conn.responseCode !in 200..299) return false
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val current = JSONObject(body).optJSONObject("current") ?: return false
            val temp = current.optDouble("temperature_2m", Double.NaN)
            val code = current.optInt("weather_code", -1)
            if (temp.isNaN()) return false
            ComboWidgetStore.saveWeather(
                context,
                ComboWidgetStore.WeatherInfo(tempC = temp, code = code, updatedAt = System.currentTimeMillis()),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Plain words for a WMO weather code (Open-Meteo). */
    fun describe(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> ""
    }

    fun formatTemperature(tempC: Double): String = String.format(Locale.getDefault(), "%.0f°", tempC)
}
