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

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import app.lawnchair.slingshot.SlingshotDialogs
import com.android.launcher3.Launcher
import com.android.launcher3.R

/** Long-press editor for an icon group: order, remove, add, grid size, resize, ungroup, delete. */
object IconGroupEditor {

    fun show(launcher: Launcher, view: IconGroupView) {
        val context = launcher
        val info = view.groupInfo ?: return
        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        val pad = dp(context, 16)
        content.setPadding(pad, dp(context, 8), pad, dp(context, 8))

        val hint = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.GRAY)
            text = context.getString(R.string.slingshot_icon_group_editor_hint)
        }
        content.addView(hint)

        val scroll = ScrollView(context)
        val rows = LinearLayout(context)
        rows.orientation = LinearLayout.VERTICAL
        scroll.addView(rows)
        content.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        var dialog: AlertDialog? = null
        val reopen = {
            dialog?.dismiss()
            show(launcher, view)
        }

        val apps = IconGroupActions.appsOf(launcher, view)
        for (index in apps.indices) {
            val app = apps[index]
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(context, 6), 0, dp(context, 6))

            val appText = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                text = if (app.label.isNotBlank()) app.label else app.component
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(appText)

            row.addView(iconButton(context, "▲", index > 0) {
                IconGroupActions.moveApp(launcher, view, index, index - 1)
                reopen()
            })
            row.addView(iconButton(context, "▼", index < apps.size - 1) {
                IconGroupActions.moveApp(launcher, view, index, index + 1)
                reopen()
            })
            row.addView(iconButton(context, "✕", apps.size > 1) {
                IconGroupActions.removeApp(launcher, view, index)
                reopen()
            })
            rows.addView(row)
        }
        content.addView(scroll)

        // Add app
        val add = Button(context).apply {
            text = context.getString(R.string.slingshot_icon_group_add_app)
            setOnClickListener {
                dialog?.dismiss()
                IconGroupPicker.pickApps(
                    launcher,
                    excludeComponents = apps.map { it.component }.toSet(),
                    minCount = 1,
                ) { picked ->
                    IconGroupActions.addApps(launcher, view, picked)
                    show(launcher, view)
                }
            }
        }
        content.addView(add)

        // Grid size choice (2x2 always, 3x3 only when the group is at least 2x2 cells)
        val gridRow = LinearLayout(context)
        gridRow.orientation = LinearLayout.HORIZONTAL
        gridRow.gravity = Gravity.CENTER_VERTICAL
        val gridLabel = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            text = context.getString(R.string.slingshot_icon_group_grid_size)
        }
        gridRow.addView(gridLabel)
        val currentPref = IconGroupRules.normalizeGridPreference(info.options)
        val spanX = info.spanX.coerceAtLeast(1)
        val spanY = info.spanY.coerceAtLeast(1)
        val options = listOf(
            Triple(IconGroupRules.AUTO_GRID, R.string.slingshot_icon_group_grid_auto, true),
            Triple(
                IconGroupRules.GRID_2,
                R.string.slingshot_icon_group_grid_2,
                IconGroupRules.canUseGrid(spanX, spanY, IconGroupRules.GRID_2),
            ),
            Triple(
                IconGroupRules.GRID_3,
                R.string.slingshot_icon_group_grid_3,
                IconGroupRules.canUseGrid(spanX, spanY, IconGroupRules.GRID_3),
            ),
        )
        options.forEach { (preference, labelRes, allowed) ->
            val selected = preference == currentPref
            val button = iconButton(
                context,
                context.getString(labelRes) + if (selected) " ✓" else "",
                allowed,
            ) {
                if (IconGroupActions.setGridSize(launcher, view, preference)) reopen()
            }
            gridRow.addView(button)
        }
        content.addView(gridRow)

        // Size row
        val sizeRow = LinearLayout(context)
        sizeRow.orientation = LinearLayout.HORIZONTAL
        sizeRow.gravity = Gravity.CENTER_VERTICAL
        content.addView(sizeRow)
        val widthLabel = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            text = context.getString(R.string.slingshot_stack_width, info.spanX)
        }
        val heightLabel = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            text = context.getString(R.string.slingshot_stack_height, info.spanY)
        }
        sizeRow.addView(iconButton(context, "−", info.spanX > 1) {
            if (IconGroupActions.resizeGroup(launcher, view, info.spanX - 1, info.spanY)) {
                reopen()
            }
        })
        sizeRow.addView(widthLabel)
        sizeRow.addView(iconButton(context, "+", true) {
            if (IconGroupActions.resizeGroup(launcher, view, info.spanX + 1, info.spanY)) {
                reopen()
            }
        })
        sizeRow.addView(iconButton(context, "−", info.spanY > 1) {
            if (IconGroupActions.resizeGroup(launcher, view, info.spanX, info.spanY - 1)) {
                reopen()
            }
        })
        sizeRow.addView(heightLabel)
        sizeRow.addView(iconButton(context, "+", true) {
            if (IconGroupActions.resizeGroup(launcher, view, info.spanX, info.spanY + 1)) {
                reopen()
            }
        })

        // Free placement: scale the group freely instead of changing the cell span.
        if (FreePlacementPrefs.isEnabled(launcher) &&
            info.container == com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP
        ) {
            val freeSize = Button(context).apply {
                text = context.getString(R.string.slingshot_free_resize_group)
                setOnClickListener {
                    dialog?.dismiss()
                    FreePlacementActions.showResizeDialog(launcher, info, view)
                }
            }
            content.addView(freeSize)
        }

        // Ungroup
        val ungroup = Button(context).apply {
            text = context.getString(R.string.slingshot_icon_group_ungroup)
            setOnClickListener {
                dialog?.dismiss()
                IconGroupActions.ungroup(launcher, view)
            }
        }
        content.addView(ungroup)

        // Delete group
        val delete = Button(context).apply {
            text = context.getString(R.string.slingshot_icon_group_delete)
            setOnClickListener {
                dialog?.dismiss()
                launcher.removeItem(view, info, true, "icon group deleted")
            }
        }
        content.addView(delete)

        dialog = SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_icon_group_title)
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.show()
    }

    private fun iconButton(
        context: Context,
        label: String,
        enabled: Boolean,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
        isClickable = true
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.35f
        setOnClickListener { onClick() }
    }

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
}
