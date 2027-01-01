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
package app.lawnchair.slingshot.interactions

import kotlin.math.abs

/**
 * Tracks a downward pull on a drawer list and decides when it closes the drawer.
 *
 * Only downward movement while the list is at its very top counts, so a normal scroll never
 * closes the drawer. A short accidental pull stays below [closeDistancePx]. Once the
 * accumulated pull reaches it, [onMove] returns true during the drag, before the finger lifts.
 */
class DrawerPullToClose(private val closeDistancePx: Float) {

    init {
        require(closeDistancePx > 0f) { "closeDistancePx must be positive" }
    }

    private var tracking = false
    private var closed = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var pulledPx = 0f

    /** How far the finger has pulled down past the top in the current gesture. */
    val pullPx: Float get() = pulledPx

    fun onDown(x: Float, y: Float) {
        tracking = true
        closed = false
        downX = x
        downY = y
        lastX = x
        lastY = y
        pulledPx = 0f
    }

    /**
     * Feeds one move event. Returns true once, as soon as the pull reaches the close distance.
     *
     * @param atTop true when the list is scrolled to its very top.
     */
    fun onMove(x: Float, y: Float, atTop: Boolean): Boolean {
        if (!tracking || closed) {
            lastX = x
            lastY = y
            return false
        }
        val dy = y - lastY
        lastX = x
        lastY = y
        if (!atTop) {
            pulledPx = 0f
            return false
        }
        if (dy < 0f) {
            pulledPx = (pulledPx + dy).coerceAtLeast(0f)
            return false
        }
        if (dy == 0f) {
            return false
        }
        // A mainly sideways drag is a tab swipe, not a pull to close.
        if (abs(x - downX) > abs(y - downY)) {
            pulledPx = 0f
            return false
        }
        pulledPx += dy
        if (pulledPx >= closeDistancePx) {
            closed = true
            return true
        }
        return false
    }

    fun onUpOrCancel() {
        tracking = false
        closed = false
        pulledPx = 0f
    }

    companion object {
        /** Pull distance needed to close the drawer. */
        const val CLOSE_DISTANCE_DP = 72f

        /** Close distance in pixels: at least [CLOSE_DISTANCE_DP], never below four touch slops. */
        @JvmStatic
        fun distancePx(density: Float, touchSlopPx: Int): Float =
            maxOf(CLOSE_DISTANCE_DP * density, touchSlopPx * 4f)
    }
}
