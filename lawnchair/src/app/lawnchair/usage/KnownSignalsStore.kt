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
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager

/**
 * Local list of Wi-Fi names and Bluetooth devices seen by the rule builder and the rule
 * runtime. Stays on the phone and is left out of backups, like other learned data.
 */
object KnownSignalsStore {
    private const val PREFS_NAME = "slingshot_rule_signals"
    private const val KEY_WIFI = "seen_wifi"
    private const val KEY_BLUETOOTH = "seen_bluetooth"
    private const val MAX_NAMES = 24

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun rememberWifi(context: Context, ssid: String?) {
        val name = ssid?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val current = prefs(context).getStringSet(KEY_WIFI, emptySet()).orEmpty().toMutableList()
        if (name in current) return
        current.add(0, name)
        while (current.size > MAX_NAMES) current.removeAt(current.size - 1)
        prefs(context).edit().putStringSet(KEY_WIFI, current.toSet()).apply()
    }

    @Synchronized
    fun rememberBluetooth(context: Context, names: Collection<String>) {
        val current = prefs(context).getStringSet(KEY_BLUETOOTH, emptySet()).orEmpty().toMutableList()
        var changed = false
        names.map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
            if (name !in current) {
                current.add(0, name)
                changed = true
            }
        }
        if (!changed) return
        while (current.size > MAX_NAMES) current.removeAt(current.size - 1)
        prefs(context).edit().putStringSet(KEY_BLUETOOTH, current.toSet()).apply()
    }

    /** Current Wi-Fi name, if Wi-Fi is connected and the name is known. */
    fun currentWifiSsid(context: Context): String? {
        val app = context.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) return null
        val wifi = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val raw = runCatching { @Suppress("DEPRECATION") wifi?.connectionInfo?.ssid }.getOrNull()
        return raw?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }

    fun wifiNames(context: Context): List<String> {
        val app = context.applicationContext
        val names = LinkedHashSet<String>()
        currentWifiSsid(app)?.let {
            rememberWifi(app, it)
            names.add(it)
        }
        names.addAll(prefs(app).getStringSet(KEY_WIFI, emptySet()).orEmpty())
        return names.toList()
    }

    /** Current connected Bluetooth device names, if the permission is granted. */
    fun currentBluetoothNames(context: Context): List<String> {
        val app = context.applicationContext
        if (!RuleSignals.hasPermission(app, Manifest.permission.BLUETOOTH_CONNECT)) return emptyList()
        val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return emptyList()
        val adapter = manager.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return runCatching {
            manager.getConnectedDevices(BluetoothProfile.GATT).mapNotNull { it.name }
        }.getOrDefault(emptyList())
    }

    /** Current device first, then paired devices, then devices seen before. */
    fun bluetoothNames(context: Context): List<String> {
        val app = context.applicationContext
        val names = LinkedHashSet<String>()
        val connected = currentBluetoothNames(app)
        names.addAll(connected)
        if (RuleSignals.hasPermission(app, Manifest.permission.BLUETOOTH_CONNECT)) {
            runCatching {
                val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                manager?.adapter?.bondedDevices?.mapNotNull { it.name }
            }.getOrNull()?.let { names.addAll(it) }
        }
        rememberBluetooth(app, names)
        names.addAll(prefs(app).getStringSet(KEY_BLUETOOTH, emptySet()).orEmpty())
        return names.toList()
    }
}
