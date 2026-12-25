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
package app.lawnchair.slingshot.categories

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher3.allapps.BaseAllAppsAdapter
import kotlin.math.max

/**
 * Smart Launcher style flower grid for the app drawer: a packed honeycomb pattern. Each even row
 * holds [columns] icons. Each odd row is shifted by half a cell and holds [columns] - 1 icons.
 * Icon rows overlap slightly (pitch = 0.82 of the icon cell height), so more icons fit on one
 * screen than in the normal grid. Full-width rows (usage rows, category headers, the category
 * bar) take their own row at full width.
 */
class SlingshotFlowerLayoutManager(private val context: Context) : RecyclerView.LayoutManager() {

    /** Icons in an even row. Set from the drawer columns + 1. */
    var columns: Int = 5
        set(value) {
            if (field != value) {
                field = max(2, value)
                invalidateRows()
            }
        }

    /** Height of one icon cell, from the device profile. */
    var iconRowHeightPx: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidateRows()
            }
        }

    private data class Row(
        val start: Int,
        val count: Int,
        val iconRow: Boolean,
        val odd: Boolean,
        val y: Int,
        val height: Int,
    )

    private val rows = ArrayList<Row>()
    private val typeHeights = HashMap<Int, Int>()
    private var signature: Int = 0
    private var scrollOffset = 0
    private var totalHeight = 0
    private var boundRecycler: RecyclerView? = null
    private val density = context.resources.displayMetrics.density

    override fun generateDefaultLayoutParams(): RecyclerView.LayoutParams =
        RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.WRAP_CONTENT,
            RecyclerView.LayoutParams.WRAP_CONTENT,
        )

    override fun canScrollVertically(): Boolean = true

    override fun onAttachedToWindow(view: RecyclerView) {
        super.onAttachedToWindow(view)
        boundRecycler = view
        invalidateRows()
    }

    override fun onDetachedFromWindow(view: RecyclerView, recycler: RecyclerView.Recycler) {
        boundRecycler = null
        super.onDetachedFromWindow(view, recycler)
    }

    private fun invalidateRows() {
        signature = 0
        requestLayout()
    }

    private fun iconPitch(): Int {
        val base = if (iconRowHeightPx > 0) iconRowHeightPx else (64f * density).toInt()
        return max(1, (base * 0.82f).toInt())
    }

    private fun isIconType(viewType: Int): Boolean =
        BaseAllAppsAdapter.isIconViewType(viewType)

    private fun heightForType(viewType: Int): Int =
        typeHeights[viewType] ?: when {
            isIconType(viewType) -> iconPitch()
            viewType == SLINGSHOT_ROW_VIEW_TYPE -> (iconRowHeightPx.takeIf { it > 0 } ?: (72f * density).toInt())
            viewType == CATEGORY_HEADER_VIEW_TYPE -> (40f * density).toInt()
            viewType == CATEGORY_BAR_VIEW_TYPE -> (52f * density).toInt()
            else -> (56f * density).toInt()
        }

    private fun computeSignature(adapter: RecyclerView.Adapter<*>, width: Int): Int {
        var hash = 17
        hash = 31 * hash + width
        hash = 31 * hash + columns
        hash = 31 * hash + iconRowHeightPx
        val count = adapter.itemCount
        for (i in 0 until count) {
            hash = 31 * hash + adapter.getItemViewType(i)
        }
        return hash
    }

    private fun buildRows(adapter: RecyclerView.Adapter<*>, width: Int) {
        rows.clear()
        val count = adapter.itemCount
        var pos = 0
        var y = 0
        var odd = false
        while (pos < count) {
            val type = adapter.getItemViewType(pos)
            if (isIconType(type)) {
                val maxPerRow = if (odd) (columns - 1).coerceAtLeast(1) else columns
                var run = 0
                while (pos + run < count && run < maxPerRow && isIconType(adapter.getItemViewType(pos + run))) {
                    run++
                }
                val h = iconPitch()
                rows.add(Row(pos, run, iconRow = true, odd = odd, y = y, height = h))
                y += h
                pos += run
                odd = !odd
            } else {
                val h = heightForType(type)
                rows.add(Row(pos, 1, iconRow = false, odd = false, y = y, height = h))
                y += h
                pos++
                odd = false
            }
        }
        totalHeight = y
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        val adapter = boundRecycler?.adapter
        if (adapter == null || adapter.itemCount == 0) {
            removeAndRecycleAllViews(recycler)
            rows.clear()
            scrollOffset = 0
            totalHeight = 0
            signature = 0
            return
        }
        val horizontalPadding = paddingLeft + paddingRight
        val width = width - horizontalPadding
        if (width <= 0) return
        val sig = computeSignature(adapter, width)
        if (sig != signature) {
            signature = sig
            buildRows(adapter, width)
        }
        val viewport = height - paddingTop - paddingBottom
        scrollOffset = scrollOffset.coerceIn(0, max(0, totalHeight - viewport))
        detachAndScrapAttachedViews(recycler)
        if (rows.isEmpty()) return
        var first = rows.indexOfFirst { it.y + it.height > scrollOffset }
        if (first < 0) first = rows.size - 1
        for (i in first until rows.size) {
            val row = rows[i]
            val top = paddingTop + row.y - scrollOffset
            if (top > height - paddingBottom) break
            layoutRow(recycler, row, top, width, horizontalPadding)
        }
    }

    private fun layoutRow(
        recycler: RecyclerView.Recycler,
        row: Row,
        top: Int,
        width: Int,
        horizontalPadding: Int,
    ) {
        if (row.iconRow) {
            val colWidth = max(1, width / columns)
            val offset = if (row.odd) colWidth / 2 else 0
            for (i in 0 until row.count) {
                val pos = row.start + i
                val view = recycler.getViewForPosition(pos)
                addView(view, 0)
                val wSpec = View.MeasureSpec.makeMeasureSpec(colWidth, View.MeasureSpec.EXACTLY)
                val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                view.measure(wSpec, hSpec)
                val left = paddingLeft + offset + i * colWidth
                val childHeight = if (view.measuredHeight > 0) view.measuredHeight else row.height
                layoutDecoratedWithMargins(view, left, top, left + colWidth, top + childHeight)
            }
            return
        }
        val pos = row.start
        val view = recycler.getViewForPosition(pos)
        addView(view, 0)
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.measure(wSpec, hSpec)
        val measured = max(view.measuredHeight, 1)
        val type = boundRecycler?.getChildViewHolder(view)?.itemViewType ?: -1
        if (type != -1 && typeHeights[type] != measured) {
            val first = type !in typeHeights
            typeHeights[type] = measured
            // Rebuild row positions once we know the real height of this row type.
            val delta = measured - row.height
            if (delta != 0) {
                signature = 0
                if (first || delta != 0) boundRecycler?.post { requestLayout() }
            }
        }
        layoutDecoratedWithMargins(view, paddingLeft, top, paddingLeft + width, top + measured)
    }

    override fun scrollVerticallyBy(
        dy: Int,
        recycler: RecyclerView.Recycler,
        state: RecyclerView.State,
    ): Int {
        if (rows.isEmpty() || childCount == 0) return 0
        val viewport = height - paddingTop - paddingBottom
        val maxScroll = max(0, totalHeight - viewport)
        val target = (scrollOffset + dy).coerceIn(0, maxScroll)
        val moved = target - scrollOffset
        if (moved != 0) {
            scrollOffset = target
            onLayoutChildren(recycler, state)
        }
        return moved
    }

    override fun computeVerticalScrollOffset(state: RecyclerView.State): Int = scrollOffset

    override fun computeVerticalScrollExtent(state: RecyclerView.State): Int =
        max(0, height - paddingTop - paddingBottom)

    override fun computeVerticalScrollRange(state: RecyclerView.State): Int = max(1, totalHeight)

    override fun scrollToPosition(position: Int) {
        if (rows.isEmpty()) return
        val row = rows.firstOrNull { position >= it.start && position < it.start + it.count }
            ?: rows.lastOrNull()
            ?: return
        scrollOffset = row.y
        requestLayout()
    }

    override fun smoothScrollToPosition(
        recyclerView: RecyclerView,
        state: RecyclerView.State,
        position: Int,
    ) {
        scrollToPosition(position)
    }

    companion object {
        /**
         * Even rows of the flower grid hold one more icon than the drawer columns, and never
         * fewer than 3 icons. Shared by the adapter and the layout manager so a column count
         * change always reaches the flower grid.
         */
        fun columnsForAppsPerRow(appsPerRow: Int): Int = (appsPerRow + 1).coerceAtLeast(3)

        private const val SLINGSHOT_ROW_VIEW_TYPE = 1 shl 12
        private const val CATEGORY_HEADER_VIEW_TYPE = 1 shl 14
        private const val CATEGORY_BAR_VIEW_TYPE = 1 shl 15
    }
}
