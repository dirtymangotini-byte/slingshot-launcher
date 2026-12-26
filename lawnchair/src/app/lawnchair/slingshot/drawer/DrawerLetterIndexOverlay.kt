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
package app.lawnchair.slingshot.drawer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.slingshot.categories.AppCategoryStore
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.DrawerGrouping
import app.lawnchair.slingshot.settings.DrawerLetterIndex
import app.lawnchair.slingshot.settings.SmallWinsSettings
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsRecyclerView
import kotlin.math.abs

/**
 * 2.0.13: A-Z plus # index down the right edge of the vertical app drawer. It draws over the
 * list and turns taps or drags into a jump to the first app of that letter. Shown only when
 * the drawer is a flat, name-sorted vertical list with enough apps, and never in paged/grid
 * or flower drawer modes.
 */
object DrawerLetterIndexOverlay {
    private const val STRIP_WIDTH_DP = 30f
    private const val TOP_BOTTOM_DP = 36f

    @Volatile
    private var dragging = false

    private fun density(rv: AllAppsRecyclerView): Float = rv.resources.displayMetrics.density

    @JvmStatic
    fun shouldShow(rv: AllAppsRecyclerView): Boolean {
        val context = rv.context
        if (!SmallWinsSettings.drawerLetterIndex(context)) return false
        val prefs = PreferenceManager.getInstance(context)
        val categoriesGrouped = AppCategoryStore.isEnabled(context) &&
            AppCategoryStore.grouping(context) != DrawerGrouping.FLAT
        val appsCount = rv.apps?.adapterItems?.size ?: 0
        return DrawerLetterIndex.shouldShow(
            enabled = true,
            drawerList = prefs.drawerList.get(),
            groupedByCategory = categoriesGrouped,
            flowerGrid = prefs.flowerGrid.get(),
            sortedByName = AppCategoryStore.sort(context) == CategorySort.NAME,
            appCount = appsCount,
        )
    }

    private fun stripBounds(rv: AllAppsRecyclerView): IntArray {
        val d = density(rv)
        val left = (rv.width - STRIP_WIDTH_DP * d).toInt().coerceAtLeast(0)
        val top = (rv.paddingTop + TOP_BOTTOM_DP * d).toInt()
        val bottom = (rv.height - rv.paddingBottom - TOP_BOTTOM_DP * d).toInt()
        return intArrayOf(left, top, rv.width, bottom.coerceAtLeast(top + 1))
    }

    private fun letterAt(rv: AllAppsRecyclerView, y: Float): String {
        val b = stripBounds(rv)
        val letters = DrawerLetterIndex.letters
        val step = (b[3] - b[1]).toFloat() / letters.size
        val index = ((y - b[1]) / step).toInt().coerceIn(0, letters.size - 1)
        return letters[index]
    }

    @JvmStatic
    fun draw(rv: AllAppsRecyclerView, canvas: Canvas) {
        if (!shouldShow(rv) || rv.width == 0 || rv.height == 0) return
        val context = rv.context
        val d = density(rv)
        val b = stripBounds(rv)
        val letters = DrawerLetterIndex.letters
        val step = (b[3] - b[1]).toFloat() / letters.size
        val letterTextSize = 10.5f * d
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = letterTextSize
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val activeColor = ContextCompat.getColor(context, R.color.slingshot_letter_index_active)
        val idleColor = ContextCompat.getColor(context, R.color.slingshot_letter_index_idle)
        val centerX = (b[0] + b[2]) / 2f
        val sections = rv.apps?.fastScrollerSections ?: emptyList()
        val firstSection = sections.firstOrNull()?.sectionName?.toString().orEmpty()
        val activeLetter = DrawerLetterIndex.letterFor(firstSection)
        // A faint rounded backing keeps the letters readable over icons and wallpaper.
        paint.color = ContextCompat.getColor(context, R.color.slingshot_letter_index_bg)
        val pad = 4f * d
        canvas.drawRoundRect(
            b[0].toFloat() + 2f * d,
            b[1] - pad,
            b[2].toFloat() - 2f * d,
            b[3] + pad,
            10f * d,
            10f * d,
            paint,
        )
        letters.forEachIndexed { index, letter ->
            paint.color = if (letter == activeLetter || dragging) activeColor else idleColor
            val baseline = b[1] + step * index + step / 2f + letterTextSize / 3f
            canvas.drawText(letter, centerX, baseline, paint)
        }
    }

    @JvmStatic
    fun onTouch(rv: AllAppsRecyclerView, ev: MotionEvent): Boolean {
        if (!shouldShow(rv)) {
            dragging = false
            return false
        }
        val b = stripBounds(rv)
        val slop = 12f * density(rv)
        val withinStrip = ev.x >= b[0] - slop && ev.x <= b[2] + slop &&
            ev.y >= b[1] - slop && ev.y <= b[3] + slop
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!withinStrip) return false
                dragging = true
                jump(rv, letterAt(rv, ev.y))
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                jump(rv, letterAt(rv, ev.y))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                rv.invalidate()
                return true
            }
        }
        return false
    }

    private fun jump(rv: AllAppsRecyclerView, letter: String) {
        val sections = rv.apps?.fastScrollerSections ?: return
        if (sections.isEmpty()) return
        val names = sections.map { it.sectionName.toString() }
        val target = DrawerLetterIndex.targetSectionIndex(letter, names) ?: return
        val fraction = (target + 0.5f) / sections.size
        rv.scrollToPositionAtProgress(fraction.coerceIn(0f, 0.999f))
        rv.invalidate()
    }

    @JvmStatic
    fun isDragging(): Boolean = dragging
}
