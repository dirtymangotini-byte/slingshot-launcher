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
package app.lawnchair.slingshot.integrations.smarthome

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import app.lawnchair.slingshot.integrations.Integrations

/** One installed app that publishes Android Home controls. */
data class HomeControlApp(
    val packageName: String,
    val label: String,
)

/** What the Smart home card can show in the Slingshot card itself. */
data class SmartHomeCardState(
    val available: Boolean,
    val apps: List<HomeControlApp>,
    val message: String,
    val buttonLabel: String,
)

/**
 * Pure mapping for the Smart home card. Android does not give a third-party launcher a public API
 * to read or operate other apps' device controls: ControlsProviderManager is system-only. The card
 * therefore lists installed control providers and opens Android's own Home controls panel, where
 * the actual device toggles live.
 */
object SmartHomeLogic {

    const val MIN_API = Integrations.MIN_HOME_CONTROLS_API

    fun available(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        Integrations.homeControlsAvailable(apiLevel)

    fun cardState(
        apiLevel: Int,
        providers: List<HomeControlApp>,
        maxRows: Int = 3,
    ): SmartHomeCardState {
        if (!available(apiLevel)) {
            return SmartHomeCardState(
                available = false,
                apps = emptyList(),
                message = "Not available on this Android version",
                buttonLabel = "Not available",
            )
        }
        val apps = providers
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .take(maxRows.coerceAtLeast(0))
        val message = if (providers.isEmpty()) {
            "No home control apps found"
        } else {
            apps.joinToString(", ") { it.label }
        }
        return SmartHomeCardState(
            available = true,
            apps = apps,
            message = message,
            buttonLabel = "Open home controls",
        )
    }

    /** Status line for the Integrations settings row. */
    fun settingsStatus(apiLevel: Int, providerCount: Int): String = when {
        !available(apiLevel) -> "Not available on this Android version"
        providerCount <= 0 -> "Home controls available · no control apps found"
        providerCount == 1 -> "Home controls available · 1 control app found"
        else -> "Home controls available · $providerCount control apps found"
    }
}

/** Android side of Smart home: find installed providers and open the system panel. */
object SmartHomeSystem {

    const val CONTROLS_PROVIDER_ACTION = "android.service.controls.ControlsProviderService"

    /** Known system panel entry points, tried in order. */
    private val PANEL_ACTIONS = listOf(
        "android.settings.ACTION_DEVICE_CONTROLS_SETTINGS",
        "android.settings.ACTION_HOME_CONTROLS_SETTINGS",
        "android.settings.ACTION_POWER_MENU_SETTINGS",
    )

    fun installedProviders(context: Context): List<HomeControlApp> {
        val pm = context.packageManager
        val services = runCatching {
            pm.queryIntentServices(Intent(CONTROLS_PROVIDER_ACTION), PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())
        val result = LinkedHashMap<String, HomeControlApp>()
        for (service in services) {
            val packageName = service.serviceInfo?.packageName ?: continue
            if (packageName == context.packageName) continue
            val label = runCatching { service.loadLabel(pm).toString() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: packageName
            result.putIfAbsent(packageName, HomeControlApp(packageName, label))
        }
        return result.values.sortedBy { it.label.lowercase() }
    }

    /**
     * Opens the system Home controls panel. Android does not publish a stable public intent for
     * every OEM, so known Settings actions are tried first, then the provider app, then Settings.
     * Returns true when an activity was started.
     */
    fun openHomeControls(context: Context): Boolean {
        if (!Integrations.homeControlsAvailable()) return false
        for (action in PANEL_ACTIONS) {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (tryStart(context, intent)) return true
        }
        // No Settings entry matched. Open an installed provider app if there is one.
        for (provider in installedProviders(context)) {
            val launch = context.packageManager.getLaunchIntentForPackage(provider.packageName)
            if (launch != null && tryStart(context, launch)) return true
        }
        return tryStart(
            context,
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun openProvider(context: Context, packageName: String): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStart(context, launch)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean = try {
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }

    /** Component name helper for tests and callers that need the provider action. */
    fun providerIntent(packageName: String): Intent =
        Intent(CONTROLS_PROVIDER_ACTION).setPackage(packageName)

    @Suppress("unused")
    fun component(context: Context, className: String): ComponentName =
        ComponentName(context.packageName, className)
}
