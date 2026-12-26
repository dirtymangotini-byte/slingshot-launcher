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
import kotlin.math.abs
import kotlin.math.max

/** Result of snapping one free rectangle against the other home screen items. */
data class FreeSnapResult(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** X positions of vertical guide lines, in layout pixels. */
    val verticalGuides: FloatArray,
    /** Y positions of horizontal guide lines, in layout pixels. */
    val horizontalGuides: FloatArray,
    val snappedX: Boolean,
    val snappedY: Boolean,
)

/**
 * Pure JVM rules for free placement.
 *
 * Positions and sizes are stored as permille (0..10000) of the page width and height. Zero on
 * all four fields means "not placed freely yet", so a grid layout keeps working unchanged.
 * A free item keeps normal cell values as a fallback for older versions and for actions that
 * still work on grid cells (folders, stacks, backup).
 */
object FreePlacementGeometry {
    const val UNSET = 0
    const val MAX = 10000
    const val MIN_SIZE_PERMILLE = 200
    const val MAX_SIZE_PERMILLE = 3000

    @JvmStatic
    fun clampPermille(value: Int): Int = value.coerceIn(UNSET, MAX)

    @JvmStatic
    fun isFree(freeX: Int, freeY: Int, freeW: Int, freeH: Int): Boolean =
        freeW > 0 && freeH > 0

    @JvmStatic
    fun permilleOf(pixel: Float, pageSize: Float): Int {
        if (pageSize <= 0f) return UNSET
        return (pixel * MAX / pageSize).toInt().coerceIn(0, MAX)
    }

    @JvmStatic
    fun pixelsOf(value: Int, pageSize: Float): Float {
        if (pageSize <= 0f) return 0f
        return value.toFloat() * pageSize / MAX
    }

    /** Keeps a resized icon at least [minPx] in size and inside the page. */
    fun resizeWidth(currentPx: Float, scale: Float, pageSize: Float, minPx: Float): Int {
        if (pageSize <= 0f) return UNSET
        val wanted = (currentPx * scale).coerceAtLeast(minPx).coerceAtMost(pageSize)
        return permilleOf(wanted, pageSize).coerceIn(MIN_SIZE_PERMILLE, MAX)
    }

    /**
     * Snaps a dragged rectangle to page edges and centres, other items' edges and centres, and
     * equal gaps between two neighbours. Returns the snapped rectangle and guide positions.
     * [others] is a flat array of left, top, right, bottom values.
     */
    @JvmStatic
    fun snapRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        others: FloatArray,
        pageW: Float,
        pageH: Float,
        tolerance: Float,
    ): FreeSnapResult {
        val vGuides = ArrayList<Float>()
        val hGuides = ArrayList<Float>()
        val rects = ArrayList<FloatArray>()
        var i = 0
        while (i + 3 < others.size) {
            rects.add(floatArrayOf(others[i], others[i + 1], others[i + 2], others[i + 3]))
            i += 4
        }

        // Page edges and centre.
        val vCandidates = ArrayList<Float>()
        vCandidates.add(0f)
        vCandidates.add(pageW / 2f)
        vCandidates.add(pageW)
        val hCandidates = ArrayList<Float>()
        hCandidates.add(0f)
        hCandidates.add(pageH / 2f)
        hCandidates.add(pageH)

        for (r in rects) {
            vCandidates.add(r[0])
            vCandidates.add((r[0] + r[2]) / 2f)
            vCandidates.add(r[2])
            hCandidates.add(r[1])
            hCandidates.add((r[1] + r[3]) / 2f)
            hCandidates.add(r[3])
        }

        var dx = 0f
        var bestDx = tolerance + 1f
        var bestVLine = 0f
        for (candidate in vCandidates) {
            val options = floatArrayOf(candidate - left, candidate - (left + right) / 2f, candidate - right)
            for (delta in options) {
                if (abs(delta) <= tolerance && abs(delta) < abs(bestDx)) {
                    bestDx = delta
                    bestVLine = candidate
                }
            }
        }
        if (abs(bestDx) <= tolerance) dx = bestDx

        var dy = 0f
        var bestDy = tolerance + 1f
        var bestHLine = 0f
        for (candidate in hCandidates) {
            val options = floatArrayOf(candidate - top, candidate - (top + bottom) / 2f, candidate - bottom)
            for (delta in options) {
                if (abs(delta) <= tolerance && abs(delta) < abs(bestDy)) {
                    bestDy = delta
                    bestHLine = candidate
                }
            }
        }
        if (abs(bestDy) <= tolerance) dy = bestDy

        // Equal gaps between two neighbours on the same axis. This wins over edge snapping when
        // both are in range, because equal spacing is the stronger visual relationship.
        val width = right - left
        val height = bottom - top
        val spacingX = spacingDelta(rects, left + dx, top, right + dx, bottom, true, tolerance)
        if (spacingX != null) {
            dx = spacingX.first - left
            vGuides.add(spacingX.second)
            vGuides.add(spacingX.third)
        } else if (abs(bestDx) <= tolerance) {
            vGuides.add(bestVLine)
        }
        val spacingY = spacingDelta(rects, left, top + dy, right, bottom + dy, false, tolerance)
        if (spacingY != null) {
            dy = spacingY.first - top
            hGuides.add(spacingY.second)
            hGuides.add(spacingY.third)
        } else if (abs(bestDy) <= tolerance) {
            hGuides.add(bestHLine)
        }

        return FreeSnapResult(
            left = left + dx,
            top = top + dy,
            right = right + dx,
            bottom = bottom + dy,
            verticalGuides = vGuides.distinct().toFloatArray(),
            horizontalGuides = hGuides.distinct().toFloatArray(),
            snappedX = abs(dx) > 0.01f,
            snappedY = abs(dy) > 0.01f,
        )
    }

    /** Returns [newStart, guideOne, guideTwo] when the rectangle can sit at an equal gap. */
    private fun spacingDelta(
        rects: List<FloatArray>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        horizontal: Boolean,
        tolerance: Float,
    ): Triple<Float, Float, Float>? {
        if (rects.isEmpty()) return null
        val start = if (horizontal) left else top
        val end = if (horizontal) right else bottom
        val crossStart = if (horizontal) top else left
        val crossEnd = if (horizontal) bottom else right
        var before: FloatArray? = null
        var after: FloatArray? = null
        for (r in rects) {
            val rCrossStart = if (horizontal) r[1] else r[0]
            val rCrossEnd = if (horizontal) r[3] else r[2]
            if (rCrossEnd <= crossStart || rCrossStart >= crossEnd) continue
            val rStart = if (horizontal) r[0] else r[1]
            val rEnd = if (horizontal) r[2] else r[3]
            if (rEnd <= start + tolerance && (before == null || rEnd > before[if (horizontal) 2 else 3])) {
                before = r
            }
            if (rStart >= end - tolerance && (after == null || rStart < after[if (horizontal) 0 else 1])) {
                after = r
            }
        }
        val b = before ?: return null
        val a = after ?: return null
        val beforeEnd = if (horizontal) b[2] else b[3]
        val afterStart = if (horizontal) a[0] else a[1]
        val size = end - start
        val gapTotal = afterStart - beforeEnd - size
        if (gapTotal < 0f) return null
        val newStart = beforeEnd + gapTotal / 2f
        if (abs(newStart - start) > tolerance) return null
        val guideOne = (beforeEnd + newStart) / 2f
        val guideTwo = (newStart + size + afterStart) / 2f
        return Triple(newStart, guideOne, guideTwo)
    }

    /** Default free size for a grid span, in pixels. */
    fun defaultSize(span: Int, cellSize: Float, border: Float): Float {
        val count = max(1, span)
        return count * cellSize + (count - 1) * border
    }
}

/** On/off setting for free placement and its alignment guides. Off by default. */
object FreePlacementPrefs {
    const val PREFS_NAME = "slingshot_free_placement"
    private const val KEY_ENABLED = "free_placement_enabled"
    private const val KEY_GUIDES = "alignment_guides_enabled"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    @JvmStatic
    fun guidesEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_GUIDES, true)

    @JvmStatic
    fun setGuidesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GUIDES, enabled).apply()
    }
}
