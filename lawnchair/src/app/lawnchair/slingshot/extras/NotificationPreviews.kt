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
package app.lawnchair.slingshot.extras

import android.app.Notification
import android.graphics.drawable.GradientDrawable
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationManagerCompat
import com.android.launcher3.model.data.ItemInfo

/**
 * Short in-memory copy of active notification titles and text for the icon long-press sheet.
 * It reuses the notification access that Slingshot already asks for, stores nothing on disk and
 * is cleared as soon as a notification is removed or the listener disconnects.
 */
object NotificationPreviews {
    data class Preview(val id: Int, val title: String, val text: String)

    private val byPackage = LinkedHashMap<String, MutableList<Preview>>()

    @Synchronized
    fun clear() {
        byPackage.clear()
    }

    @Synchronized
    fun onPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return
        val list = byPackage.getOrPut(sbn.packageName) { ArrayList() }
        list.removeAll { it.id == sbn.id }
        list.add(0, Preview(sbn.id, title.take(80), text.take(140)))
        if (list.size > 5) list.removeAt(list.size - 1)
    }

    @Synchronized
    fun onRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        byPackage[sbn.packageName]?.removeAll { it.id == sbn.id }
        if (byPackage[sbn.packageName].isNullOrEmpty()) byPackage.remove(sbn.packageName)
    }

    @Synchronized
    fun forPackage(packageName: String, user: UserHandle?): List<Preview> {
        // The preview cache is keyed by package; the listener only runs for the current user.
        return byPackage[packageName]?.toList().orEmpty()
    }

    /** Adds the Notifications block at the top of the icon long-press sheet when it has rows. */
    @JvmStatic
    fun addToPopupSheet(container: ViewGroup, item: ItemInfo) {
        val context = container.context
        if (!ExtrasPrefs.notificationPreview(context)) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled() &&
            !NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        ) {
            return
        }
        val packageName = item.targetPackage ?: item.targetComponent?.packageName ?: return
        val previews = forPackage(packageName, item.user)
        if (previews.isEmpty()) return
        val block = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 16).toFloat()
                setColor(0x14000000)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                setMargins(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 4))
            }
        }
        val text = buildString {
            previews.take(3).forEachIndexed { index, preview ->
                if (index > 0) append('\n')
                if (preview.title.isNotEmpty()) append(preview.title)
                if (preview.title.isNotEmpty() && preview.text.isNotEmpty()) append(": ")
                append(preview.text)
            }
        }
        block.addView(TextView(context).apply {
            setTextColor(0xFF1F1F1F.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            this.text = "Notifications"
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        block.addView(TextView(context).apply {
            setTextColor(0xFF1F1F1F.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            this.text = text
        })
        block.setOnClickListener { /* keeps taps from closing the sheet by accident */ }
        container.addView(block, 0)
    }

    private fun dp(context: android.content.Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
