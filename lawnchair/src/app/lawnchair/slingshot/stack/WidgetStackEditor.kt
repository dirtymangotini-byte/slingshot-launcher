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
package app.lawnchair.slingshot.stack

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import app.lawnchair.slingshot.SlingshotDialogs
import com.android.launcher3.Launcher
import com.android.launcher3.R

/** Long-press editor for a widget stack: page order, remove, open, add and resize. */
object WidgetStackEditor {

    fun show(launcher: Launcher, view: WidgetStackView) {
        val context = launcher
        val info = view.stackInfo
        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        val pad = dp(context, 16)
        content.setPadding(pad, dp(context, 8), pad, dp(context, 8))

        val hint = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.GRAY)
            text = context.getString(R.string.slingshot_stack_editor_hint)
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

        val count = view.pageCount()
        for (index in 0 until count) {
            val page = view.pageAt(index) ?: continue
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(context, 6), 0, dp(context, 6))

            val pageText = LinearLayout(context)
            pageText.orientation = LinearLayout.VERTICAL
            pageText.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val title = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                val pageName = if (page.isIconGroup) {
                    page.label.ifBlank { context.getString(R.string.slingshot_icon_group_title) }
                } else {
                    page.label.ifBlank { context.getString(R.string.slingshot_stack_widget_default) }
                }
                text = context.getString(R.string.slingshot_stack_editor_page, index + 1, pageName)
            }
            pageText.addView(title)
            val subtitle = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(Color.GRAY)
                text = when {
                    index == view.currentPage -> context.getString(R.string.slingshot_stack_editor_current)
                    page.isIconGroup -> context.getString(R.string.slingshot_stack_editor_tap_open)
                    page.appWidgetId <= 0 || page.state != StackPageState.READY ->
                        context.getString(R.string.slingshot_stack_needs_setup)
                    else -> context.getString(R.string.slingshot_stack_editor_tap_open)
                }
            }
            pageText.addView(subtitle)
            pageText.isClickable = true
            pageText.setOnClickListener {
                dialog?.dismiss()
                view.openPage(index)
            }
            row.addView(pageText)

            row.addView(iconButton(context, "▲", index > 0) {
                view.movePage(index, index - 1)
                reopen()
            })
            row.addView(iconButton(context, "▼", index < count - 1) {
                view.movePage(index, index + 1)
                reopen()
            })
            row.addView(iconButton(context, "✕", count > 1) {
                view.removePage(index)
                reopen()
            })
            rows.addView(row)
        }
        content.addView(rows)

        // Add widget
        val add = Button(context).apply {
            text = context.getString(R.string.slingshot_stack_add_widget)
            setOnClickListener {
                dialog?.dismiss()
                val sheet = launcher.openWidgetsFullSheet()
                sheet?.enterStackAddMode(info)
            }
        }
        content.addView(add)

        // Add icon group page (Slingshot 2.0.7)
        val addGroup = Button(context).apply {
            text = context.getString(R.string.slingshot_stack_add_icon_group)
            setOnClickListener {
                dialog?.dismiss()
                app.lawnchair.slingshot.home.IconGroupActions.chooseGroupForStack(launcher, info, view)
            }
        }
        content.addView(addGroup)

        // Slingshot 2.0.14: drag the current page out onto an empty home cell.
        val current = view.pageAt(view.currentPage)
        val canDragOut = count > 1 && current != null && !current.isIconGroup &&
            current.state == StackPageState.READY && current.appWidgetId > 0
        val dragOutReason = when {
            count <= 1 -> R.string.slingshot_stack_drag_out_single
            current?.isIconGroup == true -> R.string.slingshot_stack_drag_out_not_widget
            current == null || current.state != StackPageState.READY || current.appWidgetId <= 0 ->
                R.string.slingshot_stack_drag_out_needs_setup
            else -> R.string.slingshot_stack_drag_out
        }
        val dragOut = Button(context).apply {
            text = context.getString(dragOutReason)
            isEnabled = canDragOut
            alpha = if (canDragOut) 1f else 0.5f
            setOnClickListener {
                dialog?.dismiss()
                view.armPageDragOut()
                Toast.makeText(launcher, R.string.slingshot_stack_drag_out_hint, Toast.LENGTH_LONG).show()
            }
        }
        content.addView(dragOut)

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
        sizeRow.addView(iconButton(context, "−", true) {
            if (WidgetStackActions.resizeStack(launcher, view, info.spanX - 1, info.spanY)) {
                widthLabel.text = context.getString(R.string.slingshot_stack_width, info.spanX)
            }
        })
        sizeRow.addView(widthLabel)
        sizeRow.addView(iconButton(context, "+", true) {
            if (WidgetStackActions.resizeStack(launcher, view, info.spanX + 1, info.spanY)) {
                widthLabel.text = context.getString(R.string.slingshot_stack_width, info.spanX)
            }
        })
        sizeRow.addView(iconButton(context, "−", true) {
            if (WidgetStackActions.resizeStack(launcher, view, info.spanX, info.spanY - 1)) {
                heightLabel.text = context.getString(R.string.slingshot_stack_height, info.spanY)
            }
        })
        sizeRow.addView(heightLabel)
        sizeRow.addView(iconButton(context, "+", true) {
            if (WidgetStackActions.resizeStack(launcher, view, info.spanX, info.spanY + 1)) {
                heightLabel.text = context.getString(R.string.slingshot_stack_height, info.spanY)
            }
        })

        // Delete stack
        val delete = Button(context).apply {
            text = context.getString(R.string.slingshot_stack_delete)
            setOnClickListener {
                dialog?.dismiss()
                launcher.removeItem(view, info, true, "stack deleted")
            }
        }
        content.addView(delete)

        dialog = SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_stack_title)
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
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
