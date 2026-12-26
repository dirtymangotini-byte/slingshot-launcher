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

import app.lawnchair.slingshot.SlingshotDialogs
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.ShortcutAndWidgetContainer
import com.android.launcher3.model.data.ItemInfo

/** Per-icon resize for icons and icon groups while free placement is on. */
object FreePlacementActions {

    private const val MIN_SCALE = 0.7f
    private const val MAX_SCALE = 1.6f

    fun canResize(info: ItemInfo?, container: Int, freeEnabled: Boolean): Boolean {
        if (!freeEnabled || info == null) return false
        if (container != Favorites.CONTAINER_DESKTOP) return false
        return info.itemType == Favorites.ITEM_TYPE_APPLICATION ||
            info.itemType == Favorites.ITEM_TYPE_DEEP_SHORTCUT ||
            info.itemType == Favorites.ITEM_TYPE_SHORTCUT ||
            info.itemType == Favorites.ITEM_TYPE_ICON_GROUP
    }

    /** Opens a simple size dialog. The new size is saved as a free width/height on the item. */
    fun showResizeDialog(launcher: Launcher, info: ItemInfo, view: View) {
        val container = view.parent as? ShortcutAndWidgetContainer ?: return
        val cellLayout = container.parent as? CellLayout ?: return
        val pageW = container.width.toFloat().takeIf { it > 0f } ?: cellLayout.width.toFloat()
        val pageH = container.height.toFloat().takeIf { it > 0f } ?: cellLayout.height.toFloat()
        if (pageW <= 0f || pageH <= 0f) return

        val currentW = itemWidthPx(info, view, container, pageW)
        val currentH = itemHeightPx(info, view, container, pageH)
        val baseW = if (info.freeW > 0) FreePlacementGeometry.pixelsOf(info.freeW, pageW) else currentW
        val baseH = if (info.freeH > 0) FreePlacementGeometry.pixelsOf(info.freeH, pageH) else currentH
        val density = launcher.resources.displayMetrics.density
        val minSize = 40f * density
        val baseLeft = FreePlacementGeometry.pixelsOf(info.freeX, pageW).takeIf { info.freeW > 0 }
            ?: view.left.toFloat()
        val baseTop = FreePlacementGeometry.pixelsOf(info.freeY, pageH).takeIf { info.freeH > 0 }
            ?: view.top.toFloat()

        val seek = SeekBar(launcher).apply {
            max = ((MAX_SCALE - MIN_SCALE) * 100).toInt()
            progress = 30
        }
        val label = TextView(launcher).apply {
            text = launcher.getString(R.string.slingshot_free_resize_value, 100)
            setPadding(0, 0, 0, (12 * density).toInt())
        }
        val box = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (12 * density).toInt(), (20 * density).toInt(), 0)
            addView(label)
            addView(seek)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = launcher.getString(
                    R.string.slingshot_free_resize_value,
                    (100 + progress).coerceIn((MIN_SCALE * 100).toInt(), (MAX_SCALE * 100).toInt()),
                )
            }

            override fun onStartTrackingTouch(bar: SeekBar?) = Unit

            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_free_resize_title)
            .setView(box)
            .setNegativeButton(R.string.slingshot_news_cancel, null)
            .setPositiveButton(R.string.slingshot_free_resize_apply) { _, _ ->
                val percent = 100 + seek.progress
                val scale = percent / 100f
                // Size is relative to the current icon size when it has no saved free size yet.
                val newW = (baseW * scale).coerceAtLeast(minSize).coerceAtMost(pageW)
                val newH = (baseH * scale).coerceAtLeast(minSize).coerceAtMost(pageH)
                val wPermille = FreePlacementGeometry.permilleOf(newW, pageW)
                    .coerceIn(FreePlacementGeometry.MIN_SIZE_PERMILLE, FreePlacementGeometry.MAX)
                val hPermille = FreePlacementGeometry.permilleOf(newH, pageH)
                    .coerceIn(FreePlacementGeometry.MIN_SIZE_PERMILLE, FreePlacementGeometry.MAX)
                info.freeW = wPermille
                info.freeH = hPermille
                info.freeX = FreePlacementGeometry.permilleOf(baseLeft, pageW)
                info.freeY = FreePlacementGeometry.permilleOf(baseTop, pageH)
                launcher.modelWriter.updateItemInDatabase(info)
                container.requestLayout()
                container.invalidate()
            }
            .show()
    }

    private fun itemWidthPx(info: ItemInfo, view: View, container: ShortcutAndWidgetContainer, pageW: Float): Float {
        if (info.freeW > 0) return FreePlacementGeometry.pixelsOf(info.freeW, pageW)
        if (view.width > 0) return view.width.toFloat()
        val cellW = container.width.toFloat() / container.childCount.coerceAtLeast(1)
        return cellW.coerceAtMost(pageW).takeIf { it > 0f } ?: pageW
    }

    private fun itemHeightPx(info: ItemInfo, view: View, container: ShortcutAndWidgetContainer, pageH: Float): Float {
        if (info.freeH > 0) return FreePlacementGeometry.pixelsOf(info.freeH, pageH)
        if (view.height > 0) return view.height.toFloat()
        return pageH
    }
}
