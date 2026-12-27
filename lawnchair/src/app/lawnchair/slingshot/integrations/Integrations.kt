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
import app.lawnchair.slingshot.integrations.messages.CannedReplies
import app.lawnchair.slingshot.integrations.messages.MessageCentreAlarm
import app.lawnchair.slingshot.integrations.messages.MessageCentreListenerWatchdog
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.slingshot.integrations.messages.StashRetention
import app.lawnchair.slingshot.integrations.messages.SnoozeChoice
import app.lawnchair.slingshot.integrations.messages.SnoozeCodec
import app.lawnchair.slingshot.integrations.messages.SnoozeState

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
    private const val KEY_MUTED_THREADS = "message_muted_threads"
    private const val KEY_SNOOZE_THREADS = "message_snoozed_threads"
    private const val KEY_SNOOZE_APPS = "message_snoozed_apps"
    private const val KEY_CANNED = "message_canned_replies"
    private const val KEY_EXTRA_APPS = "message_extra_apps"
    private const val KEY_EXCLUDED_APPS = "message_excluded_apps"
    private const val KEY_BADGE = "message_home_badge"
    private const val KEY_DEFAULT_SNOOZE = "message_default_snooze"
    private const val KEY_STASH_RETENTION = "message_stash_retention"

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
        val appCtx = context.applicationContext
        prefs(appCtx).edit().putBoolean(KEY_MESSAGES, enabled).apply()
        if (enabled) {
            // Ask the system to bind the listener if access is already granted, then pick up
            // the notifications that are active now.
            if (notificationAccessGranted(appCtx)) {
                runCatching {
                    android.service.notification.NotificationListenerService.requestRebind(
                        android.content.ComponentName(
                            appCtx,
                            app.lawnchair.slingshot.integrations.messages.SlingshotMessagesListenerService::class.java,
                        ),
                    )
                }
            }
            MessageStore.reloadFromActive(appCtx)
            // 2.0.30: arm the listener watchdog as soon as the switch is on with access.
            MessageCentreListenerWatchdog.sync(appCtx, rebindNow = true)
        } else {
            MessageStore.clearAll(appCtx)
            MessageCentreListenerWatchdog.cancel(appCtx)
        }
        app.lawnchair.slingshot.home.SlingshotHomePages.onMessagesEnabledChanged(appCtx)
        MessageCentreAlarm.sync(appCtx)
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

    /** Muted conversations, stored by their stable conversation key. */
    fun mutedConversations(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_MUTED_THREADS, emptySet())?.toSet() ?: emptySet()

    fun setConversationMuted(context: Context, conversationKey: String, muted: Boolean) {
        val current = mutedConversations(context).toMutableSet()
        if (muted) current.add(conversationKey) else current.remove(conversationKey)
        prefs(context).edit().putStringSet(KEY_MUTED_THREADS, current).apply()
    }

    /** Snoozed conversations and apps. Absolute end times are kept on the phone. */
    fun snoozeState(context: Context): SnoozeState {
        val p = prefs(context)
        return SnoozeCodec.decode(
            p.getStringSet(KEY_SNOOZE_THREADS, emptySet()),
            p.getStringSet(KEY_SNOOZE_APPS, emptySet()),
        )
    }

    fun setSnoozeState(context: Context, state: SnoozeState) {
        val (threads, apps) = SnoozeCodec.encode(state)
        prefs(context).edit()
            .putStringSet(KEY_SNOOZE_THREADS, threads)
            .putStringSet(KEY_SNOOZE_APPS, apps)
            .apply()
        MessageCentreAlarm.sync(context)
    }

    /** Editable canned replies for quick reply. */
    fun cannedReplies(context: Context): List<String> =
        CannedReplies.decode(prefs(context).getString(KEY_CANNED, null))

    fun setCannedReplies(context: Context, replies: List<String>) {
        prefs(context).edit().putString(KEY_CANNED, CannedReplies.encode(replies)).apply()
    }

    /** Extra apps the user added to the message centre, plus apps the user turned off. */
    fun extraMessagePackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_EXTRA_APPS, emptySet())?.toSet() ?: emptySet()

    fun excludedMessagePackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_EXCLUDED_APPS, emptySet())?.toSet() ?: emptySet()

    fun setMessagePackageIncluded(context: Context, packageName: String, included: Boolean) {
        val extra = extraMessagePackages(context).toMutableSet()
        val excluded = excludedMessagePackages(context).toMutableSet()
        if (included) {
            excluded.remove(packageName)
            // A known or message-category app is included again by clearing exclusion.
            if (packageName !in app.lawnchair.slingshot.integrations.messages.MessagingApps.KNOWN_PACKAGES) {
                extra.add(packageName)
            }
        } else {
            extra.remove(packageName)
            excluded.add(packageName)
        }
        prefs(context).edit()
            .putStringSet(KEY_EXTRA_APPS, extra)
            .putStringSet(KEY_EXCLUDED_APPS, excluded)
            .apply()
    }

    fun addMessagePackage(context: Context, packageName: String) {
        setMessagePackageIncluded(context, packageName, true)
    }

    fun homeBadgeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BADGE, false)

    fun setHomeBadgeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BADGE, enabled).apply()
    }

    fun defaultSnooze(context: Context): SnoozeChoice =
        SnoozeChoice.fromKey(prefs(context).getString(KEY_DEFAULT_SNOOZE, null))

    fun setDefaultSnooze(context: Context, choice: SnoozeChoice) {
        prefs(context).edit().putString(KEY_DEFAULT_SNOOZE, choice.key).apply()
    }

    /** 2.0.23: how long the on-phone message archive keeps a seen message. */
    fun stashRetention(context: Context): StashRetention =
        StashRetention.fromKey(prefs(context).getString(KEY_STASH_RETENTION, null))

    fun setStashRetention(context: Context, retention: StashRetention) {
        prefs(context).edit().putString(KEY_STASH_RETENTION, retention.key).apply()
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
