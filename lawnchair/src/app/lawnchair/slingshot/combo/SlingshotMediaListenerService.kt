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

import android.app.Notification
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Reads the "now playing" title and artist from media notifications for the combo widget's
 * music card. It only stores the title, artist and playing state on the phone. The user turns
 * this on in system notification access settings only when the music card is picked.
 */
class SlingshotMediaListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification
        val extras = notification?.extras
        if (sbn == null || notification == null || extras == null) return
        if (sbn.packageName == packageName) return
        val token = extras.getParcelable<android.media.session.MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
            ?: return
        // Live cards panel reads title, artist and controls from the MediaSession in memory.
        app.lawnchair.slingshot.integrations.livecards.LiveCardsMedia.update(this, notification, token)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (title.isBlank()) return
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val playing = try {
            MediaController(this, token).playbackState?.state == PlaybackState.STATE_PLAYING
        } catch (_: Exception) {
            notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        }
        val current = ComboWidgetStore.media(this)
        val next = ComboWidgetStore.MediaInfo(title = title, artist = artist, playing = playing)
        if (current != next) {
            ComboWidgetStore.saveMedia(this, next)
            SlingshotComboWidgetProvider.notifyWidgets(this)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        if (!extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        app.lawnchair.slingshot.integrations.livecards.LiveCardsMedia.clear(this)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val current = ComboWidgetStore.media(this) ?: return
        if (title.isBlank() || title == current.title) {
            ComboWidgetStore.saveMedia(this, null)
            SlingshotComboWidgetProvider.notifyWidgets(this)
        }
    }

    override fun onListenerDisconnected() {
        app.lawnchair.slingshot.integrations.livecards.LiveCardsMedia.clear(this)
        ComboWidgetStore.saveMedia(this, null)
        SlingshotComboWidgetProvider.notifyWidgets(this)
    }
}
