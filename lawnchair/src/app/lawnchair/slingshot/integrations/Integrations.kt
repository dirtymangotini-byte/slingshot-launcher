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
package app.lawnchair.slingshot.integrations

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import app.lawnchair.slingshot.home.SlingshotSettingsShortcut

/** Small pure checks and the on-phone preference store for the three integrations. */
object Integrations {

    /** Android 11 is the first version with the system Home controls API. */
    const val MIN_HOME_CONTROLS_API = 30

    enum class Kind(val key: String) {
        MESSAGES("messages"),
        SMART_HOME("smart_home"),
        LIVE_CARDS("live_cards"),
    }

    /** All three integrations start off. */
    val DEFAULT_ENABLED: Set<Kind> = emptySet()

    fun homeControlsAvailable(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        apiLevel >= MIN_HOME_CONTROLS_API
}

/** SharedPreferences for the integration switches and the muted message apps only. */
object IntegrationPrefs {

    const val PREFS_NAME = "slingshot_integrations"

    private const val KEY_MESSAGES = "messages_enabled"
    private const val KEY_SMART_HOME = "smart_home_enabled"
    private const val KEY_LIVE_CARDS = "live_cards_enabled"
    private const val KEY_MUTED = "muted_message_packages"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context, kind: Integrations.Kind): Boolean = when (kind) {
        Integrations.Kind.MESSAGES -> messagesEnabled(context)
        Integrations.Kind.SMART_HOME -> smartHomeEnabled(context)
        Integrations.Kind.LIVE_CARDS -> liveCardsEnabled(context)
    }

    fun setEnabled(context: Context, kind: Integrations.Kind, enabled: Boolean) {
        when (kind) {
            Integrations.Kind.MESSAGES -> setMessagesEnabled(context, enabled)
            Integrations.Kind.SMART_HOME -> setSmartHomeEnabled(context, enabled)
            Integrations.Kind.LIVE_CARDS -> setLiveCardsEnabled(context, enabled)
        }
    }

    fun messagesEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MESSAGES, false)

    fun setMessagesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MESSAGES, enabled).apply()
    }

    fun smartHomeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SMART_HOME, false)

    fun setSmartHomeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART_HOME, enabled).apply()
    }

    fun liveCardsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LIVE_CARDS, false)

    fun setLiveCardsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LIVE_CARDS, enabled).apply()
    }

    /** Packages the user muted inside Slingshot. No notification text is stored here. */
    fun mutedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_MUTED, emptySet())?.toSet() ?: emptySet()

    fun setPackageMuted(context: Context, packageName: String, muted: Boolean) {
        val current = mutedPackages(context).toMutableSet()
        if (muted) current.add(packageName) else current.remove(packageName)
        prefs(context).edit().putStringSet(KEY_MUTED, current).apply()
    }

    /** Notification access is granted in Android settings, not with a runtime permission dialog. */
    fun notificationAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun openNotificationAccess(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openSlingshotSettings(context: Context) {
        runCatching {
            val intent = SlingshotSettingsShortcut.createIntent(context)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
