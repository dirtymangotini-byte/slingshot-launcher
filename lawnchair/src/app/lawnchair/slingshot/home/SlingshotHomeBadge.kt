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
package app.lawnchair.slingshot.home

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.integrations.IntegrationPrefs
import app.lawnchair.slingshot.integrations.messages.MessageStore
import app.lawnchair.theme.color.tokens.ColorTokens
import com.android.launcher3.LauncherState

/**
 * Optional small unread badge on the home screen. It sits at the top right, shows the unread
 * message count and opens the message centre on tap. It only exists while the option is on;
 * the count comes from the in-memory message list, so nothing extra is stored.
 */
object SlingshotHomeBadge {

    private const val TAG = "slingshot_home_badge"

    fun install(launcher: LawnchairLauncher): TextView? {
        val root = launcher.rootView as? FrameLayout ?: return null
        val existing = root.findViewWithTag<TextView>(TAG)
        if (existing != null) return existing
        val context = launcher
        val density = context.resources.displayMetrics.density
        val accent = runCatching { ColorTokens.ColorAccent.resolveColor(context) }.getOrDefault(Color.DKGRAY)
        val badge = TextView(context).apply {
            tag = TAG
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            minWidth = (22 * density).toInt()
            setPadding((8 * density).toInt(), (3 * density).toInt(), (8 * density).toInt(), (3 * density).toInt())
            elevation = 4 * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density
                setColor(accent)
            }
            visibility = View.GONE
            setOnClickListener { MessageCentreShortcut.open(context) }
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END,
        ).apply {
            setMargins(0, (48 * density).toInt(), (12 * density).toInt(), 0)
        }
        root.addView(badge, params)
        return badge
    }

    fun refresh(launcher: LawnchairLauncher) {
        val badge = install(launcher) ?: return
        val enabled = IntegrationPrefs.messagesEnabled(launcher) &&
            IntegrationPrefs.homeBadgeEnabled(launcher) &&
            IntegrationPrefs.notificationAccessGranted(launcher)
        val onHome = launcher.stateManager.currentStableState == LauncherState.NORMAL
        val count = if (enabled && onHome) runCatching { MessageStore.unreadCount(launcher) }.getOrDefault(0) else 0
        if (count <= 0) {
            badge.visibility = View.GONE
            return
        }
        val label = if (count > 99) "99+" else count.toString()
        badge.text = label
        badge.contentDescription = "Message centre, $count unread"
        badge.visibility = View.VISIBLE
    }
}
