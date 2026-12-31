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
package app.lawnchair.usage

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ranking helpers for the two Slingshot app drawer rows: "Most used" and "Predicted".
 *
 * This file has no Android dependencies so the ranking, the time decay, the day and time
 * signals and the place learning can be unit tested on the JVM.
 */
data class GeoPoint(val latitude: Double, val longitude: Double)

/** One app launch: which app, when, and where (only when location is turned on). */
data class LaunchEvent(
    val key: String,
    val timestamp: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

enum class PlaceLabel { HOME, WORK, OTHER }

/**
 * A place learned on the phone from event locations. [id] is a stable key built from the
 * place coordinates, so a rule can target this one place. [name] is the automatic name
 * (Home, Work, or "Place 1", "Place 2", ...). A custom name is kept by [PlaceBook].
 */
data class Place(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val launches: Int,
    val nightLaunches: Int,
    val workTimeLaunches: Int,
    val label: PlaceLabel,
    val name: String = "",
    val lastLaunch: Long? = null,
)

object SlingshotUsage {

    /** Score halves every 72 hours. */
    const val HALF_LIFE_HOURS = 72.0

    /** Events within 150 m of each other belong to the same place. */
    const val PLACE_RADIUS_METERS = 150.0

    /** A place needs at least this many matching launches to be called Home or Work. */
    const val MIN_PLACE_LAUNCHES = 2

    private const val HOUR_MS = 3_600_000.0
    private const val TIME_OF_DAY_SIGMA_HOURS = 3.0
    private const val SAME_PLACE_WEIGHT = 2.0
    private const val OTHER_PLACE_WEIGHT = 0.6

    /**
     * Most used row: rank by launch count, then by the latest launch, then by key.
     * Only keys in [visibleKeys] are returned, so hidden and removed apps never appear.
     */
    fun mostUsed(
        counts: Map<String, Int>,
        lastLaunch: Map<String, Long>,
        visibleKeys: Set<String>,
        limit: Int,
    ): List<String> {
        if (limit <= 0) return emptyList()
        return counts.entries
            .filter { it.key in visibleKeys && it.value > 0 }
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { lastLaunch[it.key] ?: 0L }
                    .thenBy { it.key },
            )
            .take(limit)
            .map { it.key }
    }

    /**
     * Predicted row overlap rule: when Most used and Predicted are both shown, an app that is
     * already in Most used is not repeated in Predicted. [candidates] is the ranked prediction
     * list and [excluded] holds the apps Most used shows. The first [limit] apps that are not
     * excluded are returned. Fewer apps come back when there are not enough other candidates.
     */
    fun predictedWithoutOverlap(
        candidates: List<String>,
        excluded: Set<String>,
        limit: Int,
    ): List<String> {
        if (limit <= 0) return emptyList()
        val result = ArrayList<String>(minOf(limit, candidates.size))
        for (key in candidates) {
            if (key in excluded || key in result) continue
            result.add(key)
            if (result.size == limit) break
        }
        return result
    }

    /** Time decay: 1.0 at the launch time, 0.5 after 72 hours. */
    fun recencyWeight(ageMillis: Long): Double {
        val hours = ageMillis.coerceAtLeast(0L) / HOUR_MS
        return 2.0.pow(-hours / HALF_LIFE_HOURS)
    }

    /** Time of day: 2.0 at the same hour, 0.5 twelve hours away, on a 24 hour clock. */
    fun timeOfDayWeight(eventHour: Int, nowHour: Int): Double {
        val raw = abs(eventHour - nowHour)
        val diff = min(raw, 24 - raw).toDouble()
        return 0.5 + 1.5 * exp(-(diff * diff) / (2.0 * TIME_OF_DAY_SIGMA_HOURS * TIME_OF_DAY_SIGMA_HOURS))
    }

    /** Day of week: same day 1.4, same weekday/weekend group 1.1, weekday vs weekend 0.7. */
    fun dayOfWeekWeight(eventDay: DayOfWeek, nowDay: DayOfWeek): Double {
        if (eventDay == nowDay) return 1.4
        val eventWeekend = eventDay == DayOfWeek.SATURDAY || eventDay == DayOfWeek.SUNDAY
        val nowWeekend = nowDay == DayOfWeek.SATURDAY || nowDay == DayOfWeek.SUNDAY
        return if (eventWeekend == nowWeekend) 1.1 else 0.7
    }

    /** Stable place key from coordinates, rounded to about 11 meters. */
    fun placeId(latitude: Double, longitude: Double): String {
        val lat = Math.round(latitude * 10_000.0)
        val lon = Math.round(longitude * 10_000.0)
        return "p_${lat}_${lon}"
    }

    /**
     * True when [current] matches a rule place. A rule with [rulePlaceId] matches only that
     * one learned place. Older rules without an id match by label: Home, Work, or OTHER
     * (any learned place that is not Home or Work).
     */
    fun placeMatches(rulePlace: PlaceLabel?, rulePlaceId: String?, current: Place?): Boolean {
        if (current == null) return false
        if (!rulePlaceId.isNullOrBlank()) return current.id == rulePlaceId
        return when (rulePlace) {
            PlaceLabel.HOME -> current.label == PlaceLabel.HOME
            PlaceLabel.WORK -> current.label == PlaceLabel.WORK
            PlaceLabel.OTHER -> current.label == PlaceLabel.OTHER
            null -> false
        }
    }

    /**
     * Learn places from where apps were opened. Places are clusters of events within
     * [PLACE_RADIUS_METERS]. The place with the most late night launches is Home; the other
     * place with the most weekday work hour launches (09:00 to 16:59, Monday to Friday) is Work.
     * Every other place gets its own stable id and its own automatic name ("Place 1", ...).
     */
    fun learnPlaces(events: List<LaunchEvent>, zone: ZoneId): List<Place> {
        data class Cluster(
            val latitude: Double,
            val longitude: Double,
            var launches: Int = 0,
            var night: Int = 0,
            var workTime: Int = 0,
            var lastLaunch: Long? = null,
        )

        val clusters = ArrayList<Cluster>()
        events.forEach { event ->
            val latitude = event.latitude ?: return@forEach
            val longitude = event.longitude ?: return@forEach
            val dateTime = Instant.ofEpochMilli(event.timestamp).atZone(zone)
            val hour = dateTime.hour
            val isNight = hour >= 22 || hour < 6
            val isWorkTime = dateTime.dayOfWeek.value in 1..5 && hour in 9..16
            val cluster = clusters.firstOrNull {
                distanceMeters(it.latitude, it.longitude, latitude, longitude) <= PLACE_RADIUS_METERS
            } ?: Cluster(latitude, longitude).also { clusters.add(it) }
            cluster.launches++
            if (isNight) cluster.night++
            if (isWorkTime) cluster.workTime++
            if (cluster.lastLaunch == null || event.timestamp > cluster.lastLaunch!!) {
                cluster.lastLaunch = event.timestamp
            }
        }

        var homeIndex = -1
        clusters.forEachIndexed { index, cluster ->
            if (cluster.night >= MIN_PLACE_LAUNCHES &&
                (homeIndex < 0 || cluster.night > clusters[homeIndex].night)
            ) {
                homeIndex = index
            }
        }
        var workIndex = -1
        clusters.forEachIndexed { index, cluster ->
            if (index != homeIndex && cluster.workTime >= MIN_PLACE_LAUNCHES &&
                (workIndex < 0 || cluster.workTime > clusters[workIndex].workTime)
            ) {
                workIndex = index
            }
        }
        if (homeIndex < 0 && workIndex < 0) {
            val best = clusters.indices.maxByOrNull { clusters[it].launches }
            if (best != null) {
                if (clusters[best].night >= clusters[best].workTime) {
                    homeIndex = best
                } else {
                    workIndex = best
                }
            }
        }

        var otherNumber = 0
        val usedIds = HashSet<String>()
        return clusters.mapIndexed { index, cluster ->
            val label = when (index) {
                homeIndex -> PlaceLabel.HOME
                workIndex -> PlaceLabel.WORK
                else -> PlaceLabel.OTHER
            }
            val name = when (label) {
                PlaceLabel.HOME -> "Home"
                PlaceLabel.WORK -> "Work"
                PlaceLabel.OTHER -> {
                    otherNumber++
                    "Place $otherNumber"
                }
            }
            var id = placeId(cluster.latitude, cluster.longitude)
            if (!usedIds.add(id)) {
                id = "${id}_$index"
                usedIds.add(id)
            }
            Place(
                id = id,
                latitude = cluster.latitude,
                longitude = cluster.longitude,
                launches = cluster.launches,
                nightLaunches = cluster.night,
                workTimeLaunches = cluster.workTime,
                label = label,
                name = name,
                lastLaunch = cluster.lastLaunch,
            )
        }
    }

    /** The learned place at [latitude], [longitude], or null when no place is within range. */
    fun nearestPlace(places: List<Place>, latitude: Double, longitude: Double): Place? =
        places.filter {
            distanceMeters(it.latitude, it.longitude, latitude, longitude) <= PLACE_RADIUS_METERS
        }.minByOrNull {
            distanceMeters(it.latitude, it.longitude, latitude, longitude)
        }

    /**
     * Predicted row: each recent launch of a visible app adds a score:
     *
     *   time decay x time of day x day of week x place
     *
     * The place factor is 2.0 when the launch happened at the current learned place, 0.6 when
     * it happened at a different learned place, and 1.0 when there is no usable location.
     * Apps are ranked by score, then by latest launch, then by key. The top app is the one
     * Mango is most likely to want next.
     */
    fun rankPredicted(
        events: List<LaunchEvent>,
        visibleKeys: Set<String>,
        nowMillis: Long,
        zone: ZoneId,
        currentLocation: GeoPoint? = null,
        limit: Int = 5,
    ): List<String> {
        if (limit <= 0 || events.isEmpty()) return emptyList()
        val places = learnPlaces(events, zone)
        val currentPlaceId = currentLocation?.let {
            nearestPlace(places, it.latitude, it.longitude)?.id
        }
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val scores = HashMap<String, Double>()
        val lastSeen = HashMap<String, Long>()

        events.forEach { event ->
            if (event.key !in visibleKeys) return@forEach
            if (event.timestamp > nowMillis) return@forEach
            val eventTime = Instant.ofEpochMilli(event.timestamp).atZone(zone)
            val weight = recencyWeight(nowMillis - event.timestamp) *
                timeOfDayWeight(eventTime.hour, now.hour) *
                dayOfWeekWeight(eventTime.dayOfWeek, now.dayOfWeek) *
                placeWeight(event, places, currentPlaceId, currentLocation)
            if (weight <= 0.0) return@forEach
            scores[event.key] = (scores[event.key] ?: 0.0) + weight
            if (event.timestamp > (lastSeen[event.key] ?: 0L)) {
                lastSeen[event.key] = event.timestamp
            }
        }

        return scores.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Double>> { it.value }
                    .thenByDescending { lastSeen[it.key] ?: 0L }
                    .thenBy { it.key },
            )
            .take(limit)
            .map { it.key }
    }

    private fun placeWeight(
        event: LaunchEvent,
        places: List<Place>,
        currentPlaceId: String?,
        currentLocation: GeoPoint?,
    ): Double {
        if (currentLocation == null) return 1.0
        val here = currentPlaceId ?: return 1.0
        val latitude = event.latitude ?: return 1.0
        val longitude = event.longitude ?: return 1.0
        val eventPlace = nearestPlace(places, latitude, longitude) ?: return 1.0
        return if (eventPlace.id == here) SAME_PLACE_WEIGHT else OTHER_PLACE_WEIGHT
    }

    /** Great circle distance in meters. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * earthRadius * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
