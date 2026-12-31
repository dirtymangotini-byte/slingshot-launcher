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

import android.content.Context
import org.json.JSONObject

/**
 * Custom place names keyed by the stable place id. Plain values only, so rename and forget
 * can be unit tested on the JVM. Home and Work keep their automatic names until renamed.
 */
data class PlaceBook(val names: Map<String, String> = emptyMap()) {

    fun customName(placeId: String): String? = names[placeId]?.trim()?.takeIf { it.isNotEmpty() }

    fun nameOf(place: Place): String =
        customName(place.id) ?: place.name.ifBlank { defaultName(place.label) }

    /** A blank name clears the custom name and returns the automatic name. */
    fun rename(placeId: String, name: String): PlaceBook {
        val trimmed = name.trim()
        if (placeId.isBlank()) return this
        return if (trimmed.isEmpty()) {
            copy(names = names - placeId)
        } else {
            copy(names = names + (placeId to trimmed))
        }
    }

    fun forget(placeId: String): PlaceBook = copy(names = names - placeId)

    /** Applies the custom names to a learned place list. */
    fun applyTo(places: List<Place>): List<Place> = places.map { place ->
        place.copy(name = nameOf(place))
    }

    companion object {
        fun defaultName(label: PlaceLabel): String = when (label) {
            PlaceLabel.HOME -> "Home"
            PlaceLabel.WORK -> "Work"
            PlaceLabel.OTHER -> "Place"
        }
    }
}

/** What the places screen should tell the user about location access right now. */
enum class PlaceAccessState {
    NEED_LOCATION_SWITCH,
    NEED_PERMISSION,
    NEED_ANDROID_LOCATION,
    READY,
    ;

    val needsLocation: Boolean get() = this != READY
}

/** Pure place access decision, so the no-permission state can be unit tested. */
object PlaceAccess {
    fun state(
        locationPrefOn: Boolean,
        permissionGranted: Boolean,
        locationSettingOn: Boolean,
    ): PlaceAccessState = when {
        !locationPrefOn -> PlaceAccessState.NEED_LOCATION_SWITCH
        !permissionGranted -> PlaceAccessState.NEED_PERMISSION
        !locationSettingOn -> PlaceAccessState.NEED_ANDROID_LOCATION
        else -> PlaceAccessState.READY
    }
}

/** On-phone store for custom place names. Nothing leaves the phone. */
class PlaceStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun book(): PlaceBook = synchronized(lock) { read() }

    fun apply(places: List<Place>): List<Place> = book().applyTo(places)

    fun nameOf(place: Place): String = book().nameOf(place)

    /**
     * Renames one learned place. Home and Work keep their learned cluster (same id). Rule
     * text that stores the old name is updated too, so rules show the new name.
     */
    fun rename(place: Place, name: String) {
        synchronized(lock) {
            val updated = read().rename(place.id, name)
            write(updated)
        }
        val newName = book().nameOf(place)
        runCatching {
            val ruleStore = PredictionRuleStore.getInstance(appContext)
            ruleStore.rules.filter { it.placeId == place.id }.forEach { rule ->
                ruleStore.update(rule.copy(placeName = newName))
            }
        }
        runCatching {
            val automationStore = AutomationRuleStore.getInstance(appContext)
            automationStore.rules.forEach { rule ->
                if (rule.conditions.any { it.placeId == place.id }) {
                    automationStore.update(
                        rule.copy(
                            conditions = rule.conditions.map { condition ->
                                if (condition.placeId == place.id) condition.copy(placeName = newName) else condition
                            },
                        ),
                    )
                }
            }
        }
    }

    /** Forget one learned place: removes its name and the launch events that learned it. */
    fun forget(place: Place) {
        synchronized(lock) {
            write(read().forget(place.id))
        }
        UsageStore.getInstance(appContext).forgetPlace(place.id)
    }

    private fun read(): PlaceBook {
        val raw = prefs.getString(KEY_NAMES, null) ?: return PlaceBook()
        return runCatching {
            val root = JSONObject(raw)
            val names = LinkedHashMap<String, String>()
            for (id in root.keys()) {
                val value = root.optString(id).trim()
                if (value.isNotEmpty()) names[id] = value
            }
            PlaceBook(names)
        }.getOrDefault(PlaceBook())
    }

    private fun write(book: PlaceBook) {
        val root = JSONObject()
        book.names.forEach { (id, name) -> root.put(id, name) }
        prefs.edit().putString(KEY_NAMES, root.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "slingshot_places"
        private const val KEY_NAMES = "names"

        @Volatile
        private var instance: PlaceStore? = null

        fun getInstance(context: Context): PlaceStore =
            instance ?: synchronized(this) {
                instance ?: PlaceStore(context.applicationContext).also { instance = it }
            }
    }
}
