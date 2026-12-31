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

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.Log
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList

/**
 * On-phone usage data for the app drawer rows. Nothing leaves the phone: counts, recent
 * launches and (only when Mango turns location on) the place where an app was opened are kept
 * in one private SharedPreferences file.
 */
class UsageStore private constructor(context: Context) {

    private val context = context.applicationContext
    private val prefs = this.context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val lock = Any()
    private val counts = HashMap<String, Int>()
    private val lastLaunch = HashMap<String, Long>()
    private val events = ArrayList<LaunchEvent>()

    init {
        load()
    }

    /** Add one app launch. [location] is null when location is off or unknown. */
    fun recordLaunch(key: String, timestamp: Long, location: GeoPoint?) {
        synchronized(lock) {
            counts[key] = (counts[key] ?: 0) + 1
            lastLaunch[key] = timestamp
            events.add(LaunchEvent(key, timestamp, location?.latitude, location?.longitude))
            if (events.size > MAX_EVENTS) {
                events.sortBy { it.timestamp }
                while (events.size > MAX_EVENTS) {
                    events.removeAt(0)
                }
            }
            save()
        }
        notifyListeners()
        PredictionRuntime.onAppLaunched(context)
    }

    /** Clear launch counts, recent launches and learned places. Rules stay. */
    fun reset() {
        synchronized(lock) {
            counts.clear()
            lastLaunch.clear()
            events.clear()
            save()
        }
        notifyListeners()
    }

    /** Delete one app's launch counts, last launch time and events. Rules stay. */
    fun deleteApp(key: String) {
        synchronized(lock) {
            val before = UsageSnapshot(HashMap(counts), HashMap(lastLaunch), ArrayList(events))
            val after = UsageEdits.deleteApp(before, key)
            counts.clear()
            counts.putAll(after.counts)
            lastLaunch.clear()
            lastLaunch.putAll(after.lastLaunch)
            events.clear()
            events.addAll(after.events)
            save()
        }
        notifyListeners()
    }

    /** Forget one learned place: removes the launch events that learned it. Counts stay. */
    fun forgetPlace(placeId: String, zone: ZoneId = ZoneId.systemDefault()) {
        synchronized(lock) {
            val before = UsageSnapshot(HashMap(counts), HashMap(lastLaunch), ArrayList(events))
            val after = UsageEdits.forgetPlace(before, placeId, zone)
            events.clear()
            events.addAll(after.events)
            save()
        }
        notifyListeners()
    }

    /** Reset predictions to empty: delete all learned data and all user rules. */
    fun resetPredictions(context: Context) {
        reset()
        PredictionRuleStore.getInstance(context).deleteAll()
    }

    fun snapshot(): UsageSnapshot = synchronized(lock) {
        UsageSnapshot(HashMap(counts), HashMap(lastLaunch), ArrayList(events))
    }

    /** Drop saved coordinates when location is turned off. Counts and times stay. */
    fun stripLocations() {
        var changed = false
        synchronized(lock) {
            for (index in events.indices) {
                val event = events[index]
                if (event.latitude != null || event.longitude != null) {
                    events[index] = event.copy(latitude = null, longitude = null)
                    changed = true
                }
            }
            if (changed) save()
        }
        if (changed) notifyListeners()
    }

    fun getCounts(): Map<String, Int> = synchronized(lock) { HashMap(counts) }

    fun getLastLaunch(): Map<String, Long> = synchronized(lock) { HashMap(lastLaunch) }

    fun getEvents(): List<LaunchEvent> = synchronized(lock) { ArrayList(events) }

    fun getMostUsed(visibleKeys: Set<String>, limit: Int): List<String> {
        val rules = runCatching { PredictionRuleStore.getInstance(context).rules }.getOrDefault(emptyList())
        val automation = runCatching { AutomationRuleStore.getInstance(context).rules }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        val currentPlace = if (AutomationRules.needsPlace(automation)) {
            RuleSignals.currentPlaceModel(context, getEvents(), now)
        } else {
            null
        }
        val contextNow = RuleSignals.collect(
            context = context,
            rules = automation,
            recentApps = getLastLaunch(),
            nowMillis = now,
            place = currentPlace?.label,
            placeId = currentPlace?.id,
            placeName = currentPlace?.name,
        )
        val hidden = PredictionRules.suppressedFromMostUsed(rules, visibleKeys) +
            AutomationRules.hiddenApps(automation, contextNow)
        return SlingshotUsage.mostUsed(getCounts(), getLastLaunch(), visibleKeys - hidden, limit)
    }

    /** Predicted row items with the one-line reason for each app. User rules beat learning. */
    fun getPredictedItems(
        visibleKeys: Set<String>,
        limit: Int,
        nowMillis: Long,
        location: GeoPoint?,
    ): List<PredictedItem> {
        val rules = runCatching { PredictionRuleStore.getInstance(context).rules }.getOrDefault(emptyList())
        val automation = runCatching { AutomationRuleStore.getInstance(context).rules }.getOrDefault(emptyList())
        val events = getEvents()
        val currentPlace = if (location != null) {
            val place = SlingshotUsage.nearestPlace(
                SlingshotUsage.learnPlaces(events, ZoneId.systemDefault()),
                location.latitude,
                location.longitude,
            )
            place?.let { PlaceStore.getInstance(context).apply(listOf(it)).first() }
        } else if (AutomationRules.needsPlace(automation)) {
            RuleSignals.currentPlaceModel(context, events, nowMillis)
        } else {
            null
        }
        val contextNow = RuleSignals.collect(
            context = context,
            rules = automation,
            recentApps = getLastLaunch(),
            nowMillis = nowMillis,
            place = currentPlace?.label,
            placeId = currentPlace?.id,
            placeName = currentPlace?.name,
        )
        val hidden = AutomationRules.hiddenApps(automation, contextNow)
        val suggested = AutomationRules.suggestedApps(automation, contextNow)?.let { (rule, apps) ->
            val reason = "Rule: " + (rule.name.ifBlank { "your rule" })
            apps.map { PredictedItem(it, reason, pinned = true, ruleId = rule.id) }
        }.orEmpty()
        return PredictionRules.predict(
            events = events,
            visibleKeys = visibleKeys,
            nowMillis = nowMillis,
            zone = ZoneId.systemDefault(),
            currentLocation = location,
            rules = rules,
            limit = limit,
            placeSignalOn = location != null,
            hiddenKeys = hidden,
            suggested = suggested,
        )
    }

    fun getPredicted(
        visibleKeys: Set<String>,
        limit: Int,
        nowMillis: Long,
        location: GeoPoint?,
    ): List<String> = getPredictedItems(visibleKeys, limit, nowMillis, location).map { it.key }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    /** Redraws open rows after a prediction event, for example Wi-Fi connecting. */
    fun notifyChanged() {
        notifyListeners()
    }

    private fun notifyListeners() {
        mainHandler.post { listeners.forEach { it() } }
    }

    private fun load() {
        val raw = prefs.getString(KEY_DATA, null) ?: return
        runCatching {
            val root = JSONObject(raw)
            val apps = root.optJSONObject("apps")
            if (apps != null) {
                for (key in apps.keys()) {
                    val entry = apps.optJSONObject(key) ?: continue
                    val count = entry.optInt("count", 0)
                    if (count > 0) counts[key] = count
                    val last = entry.optLong("last", 0L)
                    if (last > 0L) lastLaunch[key] = last
                }
            }
            val array = root.optJSONArray("events")
            if (array != null) {
                for (index in 0 until array.length()) {
                    val entry = array.optJSONObject(index) ?: continue
                    val key = entry.optString("key")
                    if (key.isEmpty()) continue
                    val latitude = if (entry.has("lat")) entry.optDouble("lat") else null
                    val longitude = if (entry.has("lon")) entry.optDouble("lon") else null
                    events.add(LaunchEvent(key, entry.optLong("ts"), latitude, longitude))
                }
            }
        }.onFailure { Log.w(TAG, "Could not read usage data", it) }
    }

    private fun save() {
        runCatching {
            val root = JSONObject()
            val apps = JSONObject()
            for ((key, count) in counts) {
                apps.put(key, JSONObject().put("count", count).put("last", lastLaunch[key] ?: 0L))
            }
            root.put("apps", apps)
            val array = JSONArray()
            for (event in events) {
                val entry = JSONObject().put("key", event.key).put("ts", event.timestamp)
                if (event.latitude != null && event.longitude != null) {
                    entry.put("lat", event.latitude).put("lon", event.longitude)
                }
                array.put(entry)
            }
            root.put("events", array)
            prefs.edit().putString(KEY_DATA, root.toString()).apply()
        }.onFailure { Log.w(TAG, "Could not save usage data", it) }
    }

    companion object {
        private const val TAG = "SlingshotUsage"
        private const val PREFS_NAME = "slingshot_usage"
        private const val KEY_DATA = "data"
        private const val MAX_EVENTS = 400

        @Volatile
        private var instance: UsageStore? = null

        fun getInstance(context: Context): UsageStore =
            instance ?: synchronized(this) {
                instance ?: UsageStore(context.applicationContext).also { instance = it }
            }
    }
}

/** Reads the current coarse location from the phone. Returns null without permission. */
object LocationSignal {

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun currentLocation(context: Context): GeoPoint? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null
        return runCatching {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
            providers
                .mapNotNull { provider ->
                    runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
                }
                .filter { it.latitude != 0.0 || it.longitude != 0.0 }
                .maxByOrNull { it.time }
                ?.let { GeoPoint(it.latitude, it.longitude) }
        }.getOrNull()
    }
}

/** Records one launcher app launch on a background thread. */
object UsageRecorder {

    private const val TAG = "SlingshotUsage"

    fun record(context: Context, componentName: ComponentName, user: UserHandle) {
        val appContext = context.applicationContext
        if (componentName.packageName == appContext.packageName) return
        val key = ComponentKey(componentName, user).toString()
        val timestamp = System.currentTimeMillis()
        Executors.MODEL_EXECUTOR.execute {
            runCatching {
                val enabled = PreferenceManager.getInstance(appContext).usageLocationEnabled.get()
                val location = if (enabled) LocationSignal.currentLocation(appContext) else null
                UsageStore.getInstance(appContext).recordLaunch(key, timestamp, location)
            }.onFailure { Log.w(TAG, "Could not record launch", it) }
        }
    }
}
