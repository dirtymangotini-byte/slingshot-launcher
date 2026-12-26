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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * Draws the free placement alignment guides over the workspace while a drag is in progress.
 * Lines are in page coordinates; [pageLeft] and [pageTop] move them into this view.
 */
class FreePlacementGuidesView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 120, 190, 255)
        strokeWidth = context.resources.displayMetrics.density * 1.5f
        style = Paint.Style.STROKE
    }
    private var vertical = FloatArray(0)
    private var horizontal = FloatArray(0)
    private var pageLeft = 0f
    private var pageTop = 0f
    private var pageWidth = 0f
    private var pageHeight = 0f

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setGuides(vertical: FloatArray, horizontal: FloatArray, left: Float, top: Float, width: Float, height: Float) {
        this.vertical = vertical
        this.horizontal = horizontal
        pageLeft = left
        pageTop = top
        pageWidth = width
        pageHeight = height
        invalidate()
    }

    fun showResult(result: FreeSnapResult, left: Float, top: Float, width: Float, height: Float) {
        setGuides(result.verticalGuides, result.horizontalGuides, left, top, width, height)
    }

    fun clear() {
        if (vertical.isNotEmpty() || horizontal.isNotEmpty()) {
            vertical = FloatArray(0)
            horizontal = FloatArray(0)
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (x in vertical) {
            val sx = pageLeft + x
            canvas.drawLine(sx, pageTop, sx, pageTop + pageHeight, paint)
        }
        for (y in horizontal) {
            val sy = pageTop + y
            canvas.drawLine(pageLeft, sy, pageLeft + pageWidth, sy, paint)
        }
    }
}
