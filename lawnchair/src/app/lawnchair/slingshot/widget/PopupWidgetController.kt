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
package app.lawnchair.slingshot.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Process
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.model.WidgetItem
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.util.PackageUserKey
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.WidgetManagerHelper
import com.android.launcher3.widget.picker.model.data.WidgetPickerDataUtils.findAllWidgetsForPackageUser
import com.android.launcher3.widget.util.WidgetSizes
import kotlin.math.ceil
import kotlin.math.min

/**
 * Owns one popup widget: allocate an id, bind it, create the live host view, and on close
 * release the view and delete the id. Kept free of Android types so unit tests can check that
 * every close path releases the view and the id exactly once.
 */
interface PopupWidgetHost {
    fun allocateId(): Int
    fun bind(id: Int): Boolean
    fun createView(id: Int): Any?
    fun releaseView(view: Any)
    fun deleteId(id: Int)
}

class PopupWidgetSession(private val host: PopupWidgetHost) {
    private var view: Any? = null
    private var id: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    val isOpen: Boolean get() = view != null
    val activeView: Any? get() = view
    val activeId: Int get() = id

    /** Returns the live host view, or null when this app widget cannot be shown. */
    fun open(): Any? {
        if (view != null) return view
        val allocated = host.allocateId()
        if (allocated <= 0) return null
        id = allocated
        if (!host.bind(allocated)) {
            host.deleteId(allocated)
            id = AppWidgetManager.INVALID_APPWIDGET_ID
            return null
        }
        val created = try {
            host.createView(allocated)
        } catch (_: Throwable) {
            null
        }
        if (created == null) {
            host.deleteId(allocated)
            id = AppWidgetManager.INVALID_APPWIDGET_ID
            return null
        }
        view = created
        return created
    }

    /** Releases the host view first, then deletes the widget id. Safe to call more than once. */
    fun close() {
        val active = view
        view = null
        if (active != null) {
            runCatching { host.releaseView(active) }
        }
        val activeId = id
        id = AppWidgetManager.INVALID_APPWIDGET_ID
        if (activeId > 0) {
            runCatching { host.deleteId(activeId) }
        }
    }
}

object PopupWidgetRules {
    /** Widgets that need a setup screen are not shown in the popup. */
    fun canShowInPopup(hasWidget: Boolean, needsSetup: Boolean): Boolean = hasWidget && !needsSetup

    fun providerIsReady(providerInstalled: Boolean, appWidgetId: Int): Boolean =
        providerInstalled && appWidgetId > 0
}

object PopupWidgetController {
    private var activeDialog: android.app.Dialog? = null
    private var activeSession: PopupWidgetSession? = null

    /** First real widget of the app, read from the already loaded widget picker data. */
    fun widgetFor(launcher: LawnchairLauncher, itemInfo: ItemInfo): WidgetItem? {
        val key = PackageUserKey.fromItemInfo(itemInfo) ?: return null
        val data = launcher.widgetPickerDataProvider.get()
        return findAllWidgetsForPackageUser(data, key)
            .firstOrNull { !it.isShortcut && it.widgetInfo != null && it.user == Process.myUserHandle() }
    }

    fun hasWidget(launcher: LawnchairLauncher, itemInfo: ItemInfo): Boolean = widgetFor(launcher, itemInfo) != null

    fun show(launcher: LawnchairLauncher, itemInfo: ItemInfo) {
        val item = widgetFor(launcher, itemInfo)
        val provider = item?.widgetInfo
        if (item == null || provider == null) {
            Toast.makeText(launcher, R.string.slingshot_popup_widget_none, Toast.LENGTH_SHORT).show()
            return
        }
        if (!PopupWidgetRules.canShowInPopup(true, provider.configure != null)) {
            Toast.makeText(launcher, R.string.slingshot_popup_widget_needs_setup, Toast.LENGTH_SHORT).show()
            return
        }
        showPopup(launcher, provider, item.label?.toString().orEmpty())
    }

    fun closeActive() {
        runCatching { activeDialog?.dismiss() }
        activeDialog = null
        activeSession?.close()
        activeSession = null
    }

    private fun showPopup(
        launcher: LawnchairLauncher,
        provider: LauncherAppWidgetProviderInfo,
        label: String,
    ) {
        closeActive()
        val profile = launcher.deviceProfile
        val idp = LauncherAppState.getIDP(launcher)
        val density = launcher.resources.displayMetrics.density
        val cellW = (profile.getCellSize().x / density).coerceAtLeast(1f)
        val cellH = (profile.getCellSize().y / density).coerceAtLeast(1f)
        val spanX = ceil(provider.minWidth / cellW).toInt().coerceIn(1, idp.numColumns)
        val spanY = ceil(provider.minHeight / cellH).toInt().coerceIn(1, idp.numRows)

        val holder = launcher.appWidgetHolder
        val manager = WidgetManagerHelper(launcher)
        val options = WidgetSizes.getWidgetSizeOptions(launcher, provider.provider, spanX, spanY)
        val host = object : PopupWidgetHost {
            override fun allocateId(): Int = holder.allocateAppWidgetId()

            override fun bind(id: Int): Boolean = runCatching {
                manager.bindAppWidgetIdIfAllowed(id, provider, options)
            }.getOrDefault(false)

            override fun createView(id: Int): Any? = holder.createView(id, provider)

            override fun releaseView(view: Any) {
                val hostView = view as? View ?: return
                (hostView.parent as? ViewGroup)?.removeView(hostView)
                (hostView as? AppWidgetHostView)?.let { it.removeAllViews() }
            }

            override fun deleteId(id: Int) {
                runCatching { holder.deleteAppWidgetId(id) }
            }
        }
        val session = PopupWidgetSession(host)
        val view = session.open() as? View
        if (view == null) {
            Toast.makeText(launcher, R.string.slingshot_popup_widget_cannot_show, Toast.LENGTH_SHORT).show()
            return
        }

        val metrics = launcher.resources.displayMetrics
        val pad = dp(launcher, 12)
        val maxWidth = metrics.widthPixels - dp(launcher, 24)
        val maxHeight = metrics.heightPixels - dp(launcher, 120)
        val widthPx = min(dp(launcher, provider.minWidth), maxWidth).coerceAtLeast(dp(launcher, 120))
        val heightPx = min(dp(launcher, provider.minHeight), maxHeight).coerceAtLeast(dp(launcher, 80))

        val content = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dp(launcher, 20).toFloat()
                setColor(Color.argb(245, 32, 32, 32))
            }
        }
        val title = TextView(launcher).apply {
            text = launcher.getString(R.string.slingshot_popup_widget_title, label.ifBlank {
                launcher.getString(R.string.slingshot_stack_widget_default)
            })
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, 0, dp(launcher, 6))
        }
        content.addView(title, LinearLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT))

        val container = FrameLayout(launcher)
        container.addView(view, FrameLayout.LayoutParams(widthPx, heightPx))
        content.addView(container, LinearLayout.LayoutParams(widthPx, heightPx))

        val dialog = android.app.Dialog(launcher)
        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.45f }
        }
        dialog.setOnDismissListener {
            if (activeDialog === dialog) {
                activeDialog = null
                activeSession = null
            }
            session.close()
        }
        activeDialog = dialog
        activeSession = session
        dialog.show()
        // Tell the provider the exact size of the popup, in pixels, so it fills its real size.
        runCatching {
            (view as? AppWidgetHostView)?.updateAppWidgetSize(
                Bundle.EMPTY,
                widthPx,
                heightPx,
                widthPx,
                heightPx,
            )
        }
        // A little extra space for the title row.
        dialog.window?.setLayout(widthPx + pad * 2, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(context: Context, value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics,
    ).toInt()
}
