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
package app.lawnchair.slingshot.integrations.livecards

import android.app.Notification
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState

/** In-memory now-playing state for the Live cards panel. It is not saved to disk. */
data class LiveMediaInfo(
    val title: String,
    val artist: String,
    val playing: Boolean,
    val canToggle: Boolean,
    val canNext: Boolean,
    val canPrev: Boolean,
)

/**
 * Holds the active MediaSession controller while the media listener service is connected.
 * The Live cards panel reads title, artist and playback state from the session, and play/pause
 * and skip buttons send transport controls only when the session allows them.
 */
object LiveCardsMedia {

    @Volatile
    private var state: LiveMediaInfo? = null

    @Volatile
    private var controller: MediaController? = null

    @Volatile
    private var callback: MediaController.Callback? = null

    @Volatile
    private var appContext: Context? = null

    fun current(): LiveMediaInfo? = state

    fun update(context: Context, notification: Notification, token: MediaSession.Token) {
        val app = context.applicationContext
        appContext = app
        val next = runCatching { MediaController(app, token) }.getOrNull() ?: return
        if (controller?.sessionToken != next.sessionToken) {
            unregisterCallback()
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(playbackState: PlaybackState?) {
                    refreshFromController()
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    refreshFromController()
                }

                override fun onSessionDestroyed() {
                    clear(app)
                }
            }
            callback = cb
            runCatching { next.registerCallback(cb) }
        }
        controller = next
        state = readState(notification, next)
        notifyWidgets(app)
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        unregisterCallback()
        controller = null
        state = null
        appContext = app
        notifyWidgets(app)
    }

    fun toggle(context: Context): Boolean {
        val c = controller ?: return false
        val playback = c.playbackState ?: return false
        return try {
            if (playback.state == PlaybackState.STATE_PLAYING) {
                c.transportControls.pause()
            } else {
                c.transportControls.play()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun next(context: Context): Boolean {
        val c = controller ?: return false
        return try {
            c.transportControls.skipToNext()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun prev(context: Context): Boolean {
        val c = controller ?: return false
        return try {
            c.transportControls.skipToPrevious()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun refreshFromController() {
        val c = controller ?: return
        val app = appContext ?: return
        state = readState(null, c)
        notifyWidgets(app)
    }

    private fun readState(notification: Notification?, controller: MediaController): LiveMediaInfo {
        val metadata = runCatching { controller.metadata }.getOrNull()
        val playback = runCatching { controller.playbackState }.getOrNull()
        val extras = notification?.extras
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val actions = playback?.actions ?: 0L
        val playing = playback?.state == PlaybackState.STATE_PLAYING
        val canToggle = playback != null && (
            actions and PlaybackState.ACTION_PLAY_PAUSE != 0L ||
                actions and PlaybackState.ACTION_PLAY != 0L ||
                actions and PlaybackState.ACTION_PAUSE != 0L
            )
        val canNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L
        val canPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L
        return LiveMediaInfo(
            title = title,
            artist = artist,
            playing = playing,
            canToggle = canToggle,
            canNext = canNext,
            canPrev = canPrev,
        )
    }

    private fun unregisterCallback() {
        val c = controller
        val cb = callback
        if (c != null && cb != null) {
            runCatching { c.unregisterCallback(cb) }
        }
        callback = null
    }

    private fun notifyWidgets(context: Context) {
        SlingshotLiveCardsWidgetProvider.notifyWidgets(context)
        app.lawnchair.slingshot.combo.SlingshotComboWidgetProvider.notifyWidgets(context)
    }
}
