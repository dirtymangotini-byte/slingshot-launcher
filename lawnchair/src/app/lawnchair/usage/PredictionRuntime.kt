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
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.CalendarContract
import android.view.OrientationEventListener
import com.android.launcher3.util.Executors
import androidx.core.content.ContextCompat
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.slingshot.predictions.PredictionWidgets
import java.time.Instant
import java.time.ZoneId
import java.util.ArrayDeque

/**
 * Reads the signals that custom rules use. It reads only the signals that the enabled rules
 * need. The values are used for one comparison; nothing is sent off the phone.
 */
object RuleSignals {

    @Volatile
    var lastUnlockMillis: Long? = null

    fun hasPermission(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** The learned place the phone is at now, with its id and display name, or null. */
    fun currentPlaceModel(context: Context, events: List<LaunchEvent>, nowMillis: Long): Place? {
        if (events.isEmpty()) return null
        val enabled = runCatching { PreferenceManager.getInstance(context).usageLocationEnabled.get() }.getOrDefault(false)
        if (!enabled) return null
        val location = LocationSignal.currentLocation(context) ?: return null
        val places = SlingshotUsage.learnPlaces(events, ZoneId.systemDefault())
        val place = SlingshotUsage.nearestPlace(places, location.latitude, location.longitude) ?: return null
        return PlaceStore.getInstance(context).apply(listOf(place)).first()
    }

    fun currentPlace(context: Context, events: List<LaunchEvent>, nowMillis: Long): PlaceLabel? =
        currentPlaceModel(context, events, nowMillis)?.label

    fun collect(
        context: Context,
        rules: List<AutomationRule>,
        recentApps: Map<String, Long> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis(),
        place: PlaceLabel? = null,
        placeId: String? = null,
        placeName: String? = null,
    ): RuleEvalContext {
        val app = context.applicationContext
        val zone = ZoneId.systemDefault()

        var wifiConnected = false
        var wifiSsid: String? = null
        var mobileData = false
        if (AutomationRules.needsWifi(rules)) {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val capabilities = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            wifiConnected = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            mobileData = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            if (wifiConnected) {
                val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val raw = runCatching { @Suppress("DEPRECATION") wifi?.connectionInfo?.ssid }.getOrNull()
                wifiSsid = raw?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                KnownSignalsStore.rememberWifi(app, wifiSsid)
            }
        }

        var bluetoothConnected = false
        var bluetoothAudio = false
        val bluetoothDevices = HashSet<String>()
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (AutomationRules.needsBluetooth(rules) || AutomationRules.needsAudio(rules)) {
            val outputs = runCatching { audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
            bluetoothAudio = outputs.any { isBluetoothAudio(it.type) }
        }
        if (AutomationRules.needsBluetooth(rules)) {
            val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter
            if (adapter?.isEnabled == true) {
                val connected = runCatching {
                    manager.getConnectedDevices(BluetoothProfile.GATT).mapNotNull { it.name ?: it.address }
                }.getOrDefault(emptyList())
                bluetoothDevices.addAll(connected)
                KnownSignalsStore.rememberBluetooth(app, connected)
                bluetoothConnected = connected.isNotEmpty() || bluetoothAudio
            }
        }

        var charging = false
        var batteryPercent = -1
        var batterySaver = false
        if (AutomationRules.needsCharging(rules)) {
            val battery = runCatching {
                app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else -1
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            batterySaver = runCatching {
                (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
            }.getOrDefault(false)
        }

        var headphones = false
        var mediaPlaying = false
        var ringer = RingerState.RING
        var dndOn = false
        if (AutomationRules.needsAudio(rules)) {
            val outputs = runCatching { audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
            headphones = outputs.any { isHeadphone(it.type) }
            mediaPlaying = runCatching { audio?.isMusicActive == true }.getOrDefault(false)
            ringer = when (runCatching { audio?.ringerMode }.getOrNull()) {
                AudioManager.RINGER_MODE_SILENT -> RingerState.SILENT
                AudioManager.RINGER_MODE_VIBRATE -> RingerState.VIBRATE
                else -> RingerState.RING
            }
            val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            dndOn = runCatching {
                notifications != null &&
                    notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            }.getOrDefault(false)
        }

        val activity = if (AutomationRules.needsActivity(rules)) {
            if (hasPermission(app, Manifest.permission.ACTIVITY_RECOGNITION)) ActivityRecognizer.current else null
        } else {
            null
        }

        var screenOn = false
        if (AutomationRules.needsScreen(rules)) {
            screenOn = runCatching {
                (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == true
            }.getOrDefault(false)
        }

        val calendarEvent = if (AutomationRules.needsCalendar(rules) &&
            hasPermission(app, Manifest.permission.READ_CALENDAR)
        ) {
            calendarEventInProgress(app, nowMillis)
        } else {
            false
        }

        val rotation = if (AutomationRules.needsRotation(rules)) {
            val orientation = app.resources.configuration.orientation
            if (orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                RotationState.LANDSCAPE
            } else {
                RotationState.PORTRAIT
            }
        } else {
            null
        }

        return RuleEvalContext(
            nowMillis = nowMillis,
            zone = zone,
            wifiConnected = wifiConnected,
            wifiSsid = wifiSsid,
            mobileData = mobileData,
            bluetoothConnected = bluetoothConnected,
            bluetoothDevices = bluetoothDevices,
            bluetoothAudio = bluetoothAudio,
            charging = charging,
            batteryPercent = batteryPercent,
            batterySaver = batterySaver,
            headphones = headphones,
            mediaPlaying = mediaPlaying,
            ringer = ringer,
            dndOn = dndOn,
            activity = activity,
            screenOn = screenOn,
            lastUnlockMillis = lastUnlockMillis,
            recentAppKeys = recentApps,
            calendarEventInProgress = calendarEvent,
            rotation = rotation,
            place = place,
            placeId = placeId,
            placeName = placeName,
        )
    }

    private fun isBluetoothAudio(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        -> true
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        } else {
            false
        }
    }

    private fun isHeadphone(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        -> true
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            type == AudioDeviceInfo.TYPE_BLE_HEADSET
        } else {
            false
        }
    }

    private fun calendarEventInProgress(context: Context, nowMillis: Long): Boolean = runCatching {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(nowMillis.toString())
            .appendPath(nowMillis.toString())
            .build()
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.END),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val begin = cursor.getLong(0)
                val end = cursor.getLong(1)
                if (begin <= nowMillis && end > nowMillis) return@use true
            }
            false
        } ?: false
    }.getOrDefault(false)
}

/**
 * Event-driven, coarse activity recognition. It uses the step detector and the accelerometer
 * only while an activity rule is on and the permission is granted. No polling and no location.
 */
object ActivityRecognizer {

    @Volatile
    var current: ActivityKind? = null

    private var started = false
    private var manager: android.hardware.SensorManager? = null
    private var listener: android.hardware.SensorEventListener? = null
    private val stepTimes = ArrayDeque<Long>()
    private var meanMagnitude = 9.81f
    private var variance = 0f
    private var lastMotion = 0L
    private var lastClassify = 0L

    fun start(context: Context) {
        if (started) return
        val app = context.applicationContext
        if (!RuleSignals.hasPermission(app, Manifest.permission.ACTIVITY_RECOGNITION)) {
            current = null
            return
        }
        val sm = app.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager ?: return
        manager = sm
        val sensorListener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val now = System.currentTimeMillis()
                when (event.sensor.type) {
                    android.hardware.Sensor.TYPE_STEP_DETECTOR -> {
                        stepTimes.addLast(now)
                        classify(now)
                    }
                    android.hardware.Sensor.TYPE_ACCELEROMETER -> {
                        val x = event.values.getOrNull(0) ?: return
                        val y = event.values.getOrNull(1) ?: return
                        val z = event.values.getOrNull(2) ?: return
                        val magnitude = kotlin.math.sqrt(x * x + y * y + z * z)
                        meanMagnitude += (magnitude - meanMagnitude) * 0.1f
                        val diff = magnitude - meanMagnitude
                        variance += (diff * diff - variance) * 0.05f
                        if (kotlin.math.abs(magnitude - 9.81f) > 1.2f) lastMotion = now
                        if (now - lastClassify >= 1000L) classify(now)
                    }
                }
            }

            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
        }
        listener = sensorListener
        val step = sm.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_DETECTOR)
        val accel = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        if (step != null) sm.registerListener(sensorListener, step, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
        if (accel != null) sm.registerListener(sensorListener, accel, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
        started = step != null || accel != null
        if (started) classify(System.currentTimeMillis())
    }

    private fun classify(now: Long) {
        lastClassify = now
        while (stepTimes.isNotEmpty() && now - stepTimes.first() > 15_000L) stepTimes.removeFirst()
        val rate = stepTimes.size / 15.0
        current = when {
            stepTimes.isNotEmpty() -> if (rate >= 2.2) ActivityKind.RUNNING else ActivityKind.WALKING
            now - lastMotion < 8_000L -> ActivityKind.DRIVING
            else -> ActivityKind.STILL
        }
    }

    fun stop() {
        if (started) {
            runCatching { listener?.let { manager?.unregisterListener(it) } }
            started = false
            listener = null
            manager = null
        }
        stepTimes.clear()
        current = null
    }
}

/**
 * Low-power runtime for prediction rules and widgets. It registers broadcasts, sensors and
 * one time-edge alarm only while at least one enabled rule or one prediction widget needs
 * them. Without rules or widgets it removes all of them. Updates are debounced; no wake
 * locks and no polling.
 */
object PredictionRuntime {

    const val ACTION_TIME_EDGE = "app.lawnchair.slingshot.action.PREDICTION_TIME_EDGE"
    private const val ALARM_REQUEST_CODE = 0x5A17

    private val handler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var receiver: BroadcastReceiver? = null
    private var pendingRefresh: Runnable? = null
    private var pendingEdge = false
    private var active = false

    private val eventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_TIME_EDGE -> {
                    pendingEdge = true
                    scheduleRefresh(context, immediate = true)
                }
                Intent.ACTION_USER_PRESENT -> {
                    RuleSignals.lastUnlockMillis = System.currentTimeMillis()
                    scheduleRefresh(context)
                }
                null -> Unit
                else -> scheduleRefresh(context)
            }
        }
    }

    private data class SyncInputs(
        val rules: List<AutomationRule>,
        val legacy: List<PredictionRule>,
        val widgetsActive: Boolean,
    )

    private fun readInputs(app: Context): SyncInputs = SyncInputs(
        rules = runCatching { AutomationRuleStore.getInstance(app).rules }.getOrDefault(emptyList()),
        legacy = runCatching { PredictionRuleStore.getInstance(app).rules }.getOrDefault(emptyList()),
        widgetsActive = runCatching { PredictionWidgets.hasWidgets(app) }.getOrDefault(false),
    )

    /** Starts or stops background listeners to match the current rules and widgets. */
    fun sync(context: Context) {
        val app = context.applicationContext
        applySync(app, readInputs(app))
    }

    /**
     * 2.0.45: cold start reads rules and widgets on a background thread, then registers on the
     * main thread. These database reads blocked the main thread for about one second.
     */
    fun syncAsync(context: Context) {
        val app = context.applicationContext
        Executors.ORDERED_BG_EXECUTOR.execute {
            val inputs = readInputs(app)
            Executors.MAIN_EXECUTOR.execute { applySync(app, inputs) }
        }
    }

    @Synchronized
    private fun applySync(app: Context, inputs: SyncInputs) {
        appContext = app
        val rules = inputs.rules
        val legacy = inputs.legacy
        val widgetsActive = inputs.widgetsActive
        val rulesActive = rules.any { it.enabled } || legacy.any { it.enabled }
        val shouldRun = PredictionPowerPolicy.shouldListen(rulesActive, widgetsActive)
        if (!shouldRun) {
            stop(app)
            return
        }
        active = true
        registerEventReceiver(app, widgetsActive, rules)
        if (AutomationRules.needsActivity(rules)) ActivityRecognizer.start(app) else ActivityRecognizer.stop()
        scheduleEdgeAlarm(app, rules, legacy)
    }

    @Synchronized
    private fun registerEventReceiver(app: Context, widgetsActive: Boolean, rules: List<AutomationRule>) {
        if (receiver != null) return
        val filter = IntentFilter()
        if (widgetsActive || AutomationRules.needsWifi(rules)) {
            filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
            filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION)
        }
        if (widgetsActive || AutomationRules.needsBluetooth(rules)) {
            filter.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            filter.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED)
            filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        if (widgetsActive || AutomationRules.needsCharging(rules)) {
            filter.addAction(Intent.ACTION_POWER_CONNECTED)
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED)
            filter.addAction(Intent.ACTION_BATTERY_CHANGED)
            filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            filter.addAction(Intent.ACTION_BATTERY_LOW)
            filter.addAction(Intent.ACTION_BATTERY_OKAY)
        }
        if (widgetsActive || AutomationRules.needsAudio(rules)) {
            filter.addAction(Intent.ACTION_HEADSET_PLUG)
            filter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        if (widgetsActive || AutomationRules.needsScreen(rules)) {
            filter.addAction(Intent.ACTION_SCREEN_ON)
            filter.addAction(Intent.ACTION_SCREEN_OFF)
            filter.addAction(Intent.ACTION_USER_PRESENT)
        }
        if (widgetsActive || AutomationRules.needsRotation(rules)) {
            filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        if (widgetsActive) {
            // Widgets also refresh when the time or day changes and on the main signal events.
            filter.addAction(Intent.ACTION_TIME_CHANGED)
            filter.addAction(Intent.ACTION_TIMEZONE_CHANGED)
            filter.addAction(Intent.ACTION_DATE_CHANGED)
        }
        if (filter.actionsIterator()?.hasNext() != true) return
        runCatching {
            ContextCompat.registerReceiver(app, eventReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = eventReceiver
        }
    }

    @Synchronized
    private fun stop(app: Context) {
        active = false
        pendingRefresh?.let { handler.removeCallbacks(it) }
        pendingRefresh = null
        pendingEdge = false
        receiver?.let { runCatching { app.unregisterReceiver(it) } }
        receiver = null
        cancelEdgeAlarm(app)
        ActivityRecognizer.stop()
    }

    @Synchronized
    private fun scheduleEdgeAlarm(app: Context, rules: List<AutomationRule>, legacy: List<PredictionRule>) {
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pending = edgePendingIntent(app) ?: return
        val next = AutomationRules.nextEdgeMillis(rules, legacy, System.currentTimeMillis(), ZoneId.systemDefault())
        if (next == null) {
            manager?.cancel(pending)
            return
        }
        runCatching {
            // One alarm at the next time window edge. In Doze Android may move it; no wake lock.
            manager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    private fun cancelEdgeAlarm(app: Context) {
        val manager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pending = edgePendingIntent(app) ?: return
        manager?.cancel(pending)
    }

    private fun edgePendingIntent(app: Context): PendingIntent? {
        val intent = Intent(app, PredictionEventReceiver::class.java).setAction(ACTION_TIME_EDGE)
        return PendingIntent.getBroadcast(
            app,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Called after an app launch, so an "after an app" rule can react. */
    fun onAppLaunched(context: Context) {
        scheduleRefresh(context.applicationContext)
    }

    /** Called by widgets after they are added or removed. */
    fun onWidgetsChanged(context: Context) {
        sync(context.applicationContext)
    }

    /** Called by the one-shot alarm at a time window edge. */
    fun onTimeEdge(context: Context) {
        pendingEdge = true
        scheduleRefresh(context.applicationContext, immediate = true)
    }

    @Synchronized
    private fun scheduleRefresh(context: Context, immediate: Boolean = false) {
        val app = context.applicationContext
        if (!active) return
        val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val saver = runCatching { power?.isPowerSaveMode == true }.getOrDefault(false)
        val delay = PredictionPowerPolicy.debounceMs(batterySaver = saver, immediate = immediate)
        pendingRefresh?.let { handler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingRefresh = null
            if (!active) return@Runnable
            val edge = pendingEdge
            pendingEdge = false
            runCatching { PredictionWidgets.notifyWidgets(app) }
            runCatching { UsageStore.getInstance(app).notifyChanged() }
            val rules = runCatching { AutomationRuleStore.getInstance(app).rules }.getOrDefault(emptyList())
            val legacy = runCatching { PredictionRuleStore.getInstance(app).rules }.getOrDefault(emptyList())
            scheduleEdgeAlarm(app, rules, legacy)
            if (edge) Unit
        }
        pendingRefresh = runnable
        handler.postDelayed(runnable, delay)
    }

    /** For tests and tools: true when the runtime is listening. */
    fun isActive(): Boolean = active
}

/** Receives the one-shot time edge alarm. It is explicit, so it needs no exported intent filter. */
class PredictionEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PredictionRuntime.onTimeEdge(context)
    }
}
