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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.lawnchair.slingshot.SlingshotDialogs
import com.android.launcher3.R
import com.android.launcher3.model.data.IconGroupInfo
import kotlin.math.min

/**
 * One home screen block that shows two or more apps as a grid of small icons. Each icon launches
 * its app with one tap. Extra apps sit behind a small "more" tile that opens them as a list.
 *
 * Also used as a page inside a [app.lawnchair.slingshot.stack.WidgetStackView] (then [editable]
 * is false and the stack handles long press and vertical swipes).
 */
class IconGroupView(
    context: Context,
    val groupInfo: IconGroupInfo?,
    val groupId: Int,
    private val editable: Boolean = true,
    private val inStack: Boolean = false,
    spanX: Int = -1,
    spanY: Int = -1,
) : FrameLayout(context) {

    private var apps: List<IconGroupApp> = ArrayList()
    private var stackSpanX = spanX
    private var stackSpanY = spanY
    private var gridOverride: Int? = null

    init {
        if (groupInfo != null) tag = groupInfo
        clipChildren = false
        clipToPadding = false
        refresh()
    }

    private fun dp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        resources.displayMetrics,
    )

    private fun spanX(): Int = if (inStack) stackSpanX.coerceAtLeast(1) else (groupInfo?.spanX ?: 1).coerceAtLeast(1)

    private fun spanY(): Int = if (inStack) stackSpanY.coerceAtLeast(1) else (groupInfo?.spanY ?: 1).coerceAtLeast(1)

    private fun gridPreference(): Int {
        gridOverride?.let { return it }
        val info = groupInfo
        if (info != null && info.options != IconGroupRules.AUTO_GRID) {
            return IconGroupRules.normalizeGridPreference(info.options)
        }
        if (inStack) return IconGroupDb.readGridSize(context, groupId)
        return IconGroupRules.normalizeGridPreference(info?.options ?: IconGroupRules.AUTO_GRID)
    }

    /** Ordered apps currently in this group. */
    fun appsSnapshot(): List<IconGroupApp> = apps.toList()

    /** Reloads the apps from memory (new group) or the database and rebuilds the tiles. */
    fun refresh() {
        apps = IconGroupRules.normalizeApps(groupInfo?.pendingApps ?: IconGroupDb.readApps(context, groupId))
        rebuildTiles()
        requestLayout()
        invalidate()
    }

    /** Called when the group is resized or the device profile changes. */
    fun updateForSize() {
        rebuildTiles()
        requestLayout()
        invalidate()
    }

    /** Called by a widget stack when the stack's spans change. */
    fun updateStackSpans(spanX: Int, spanY: Int) {
        if (!inStack) return
        if (spanX == stackSpanX && spanY == stackSpanY) return
        stackSpanX = spanX
        stackSpanY = spanY
        updateForSize()
    }

    /** Used by the editor after it saves a new grid size. */
    fun setGridOverride(preference: Int) {
        gridOverride = IconGroupRules.normalizeGridPreference(preference)
        updateForSize()
    }

    private fun rebuildTiles() {
        removeAllViews()
        val capacity = IconGroupRules.capacity(spanX(), spanY(), gridPreference())
        val visible = IconGroupRules.visibleApps(apps, capacity)
        visible.forEach { app -> addView(createAppTile(app)) }
        if (IconGroupRules.hasMore(apps, capacity)) {
            addView(createMoreTile(IconGroupRules.moreCount(apps, capacity)))
        }
    }

    private fun isInstalled(app: IconGroupApp): Boolean {
        val cn = ComponentName.unflattenFromString(app.component) ?: return false
        return try {
            context.packageManager.getActivityInfo(cn, 0)
            true
        } catch (_: Throwable) {
            try {
                context.packageManager.getApplicationInfo(app.packageName, 0)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun loadIcon(app: IconGroupApp, view: ImageView) {
        val cn = ComponentName.unflattenFromString(app.component) ?: return
        runCatching {
            val drawable = try {
                context.packageManager.getActivityIcon(cn)
            } catch (_: Throwable) {
                context.packageManager.getApplicationIcon(app.packageName)
            }
            view.setImageDrawable(drawable)
        }
    }

    /**
     * A tile inside the group never calls the long-click method on the tile itself: that would
     * fire this same listener again in an endless loop (StackOverflowError). Ask the group view
     * to run its own workspace long-click action once instead (group editor or drag flow).
     */
    private fun handleTileLongClick(): Boolean {
        this@IconGroupView.performLongClick()
        return true
    }

    private fun createAppTile(app: IconGroupApp): View {
        val installed = isInstalled(app)
        val status = IconGroupRules.appStatus(app, installed)
        if (status == IconGroupAppStatus.MISSING) {
            return createMissingTile(app)
        }
        val icon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt())
            contentDescription = app.label
            setOnClickListener { launchApp(app) }
            if (editable) {
                isLongClickable = true
                setOnLongClickListener { handleTileLongClick() }
            }
        }
        loadIcon(app, icon)
        return icon
    }

    private fun createMissingTile(app: IconGroupApp): View {
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt())
            contentDescription = context.getString(
                R.string.slingshot_icon_group_missing,
                IconGroupRules.missingLabel(app),
            )
            setOnClickListener {
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.slingshot_icon_group_missing,
                        IconGroupRules.missingLabel(app),
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            if (editable) {
                isLongClickable = true
                setOnLongClickListener { handleTileLongClick() }
            }
        }
        val mark = TextView(context).apply {
            text = "?"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(Color.argb(90, 128, 128, 128))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
        }
        tile.addView(mark)
        val label = TextView(context).apply {
            text = IconGroupRules.missingLabel(app)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 7f)
            setTextColor(Color.argb(200, 255, 255, 255))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = Typeface.DEFAULT
        }
        tile.addView(label)
        return tile
    }

    private fun createMoreTile(count: Int): View {
        val label = context.getString(R.string.slingshot_icon_group_more_count, count)
        return TextView(context).apply {
            text = "+$count"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                // Dark tile under white text keeps the +N count readable in light and dark.
                setColor(Color.argb(220, 32, 32, 32))
            }
            contentDescription = label
            setOnClickListener { showMoreList() }
            if (editable) {
                isLongClickable = true
                setOnLongClickListener { handleTileLongClick() }
            }
        }
    }

    private fun showMoreList() {
        if (apps.isEmpty()) return
        val capacity = IconGroupRules.capacity(spanX(), spanY(), gridPreference())
        val items = if (IconGroupRules.hasMore(apps, capacity)) {
            IconGroupRules.moreApps(apps, capacity)
        } else {
            apps
        }
        val labels = items.map { app ->
            if (isInstalled(app)) app.label.ifBlank { app.packageName } else {
                context.getString(R.string.slingshot_icon_group_missing, IconGroupRules.missingLabel(app))
            }
        }.toTypedArray()
        SlingshotDialogs.builder(context)
            .setTitle(R.string.slingshot_icon_group_more_title)
            .setItems(labels) { _, which ->
                val app = items.getOrNull(which) ?: return@setItems
                if (isInstalled(app)) launchApp(app) else Toast.makeText(
                    context,
                    context.getString(
                        R.string.slingshot_icon_group_missing,
                        IconGroupRules.missingLabel(app),
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun launchApp(app: IconGroupApp) {
        val cn = ComponentName.unflattenFromString(app.component) ?: return
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(
                context,
                context.getString(
                    R.string.slingshot_icon_group_missing,
                    IconGroupRules.missingLabel(app),
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val (cols, rows) = IconGroupRules.gridDims(spanX(), spanY(), gridPreference())
        val tile = if (width > 0 && height > 0) {
            min(width / cols, height / rows)
        } else {
            0
        }
        val childSpec = MeasureSpec.makeMeasureSpec(tile.coerceAtLeast(0), MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(childSpec, childSpec)
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val width = right - left
        val height = bottom - top
        val (cols, rows) = IconGroupRules.gridDims(spanX(), spanY(), gridPreference())
        val tile = min(width / cols, height / rows)
        val gridW = tile * cols
        val gridH = tile * rows
        val startX = (width - gridW) / 2
        val startY = (height - gridH) / 2
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val col = i % cols
            val row = i / cols
            if (row >= rows) {
                child.layout(0, 0, 0, 0)
                continue
            }
            val x = startX + col * tile
            val y = startY + row * tile
            child.layout(x, y, x + tile, y + tile)
        }
    }
}
