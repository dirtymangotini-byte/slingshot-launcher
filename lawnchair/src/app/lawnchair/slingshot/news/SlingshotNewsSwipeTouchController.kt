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
package app.lawnchair.slingshot.news

import android.view.MotionEvent
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController
import kotlin.math.abs

/**
 * Swiping the last home page to the left opens the news panel, like turning to the page on
 * the right of the home screen. Touches that start at the screen edge belong to the edge swipe
 * gesture, so they are left alone here.
 */
class SlingshotNewsSwipeTouchController(private val launcher: LawnchairLauncher) : TouchController {

    private var tracking = false
    private var downX = 0f
    private var downY = 0f
    private var triggered = false

    private fun thresholdPx(): Float = THRESHOLD_DP * launcher.resources.displayMetrics.density
    private fun edgePx(): Float = EDGE_DP * launcher.resources.displayMetrics.density

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                triggered = false
                tracking = NewsStore.isEnabled(launcher)
                if (tracking) {
                    downX = ev.x
                    downY = ev.y
                    val width = launcher.resources.displayMetrics.widthPixels
                    if (ev.x < edgePx() || ev.x > width - edgePx()) tracking = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                if (!launcher.isInState(LauncherState.NORMAL) ||
                    AbstractFloatingView.getTopOpenView(launcher) != null
                ) {
                    tracking = false
                    return false
                }
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (dx < -thresholdPx() && abs(dx) > abs(dy) * 1.5f) {
                    val workspace = launcher.workspace
                    val lastPage = workspace.pageCount - 1
                    if (lastPage >= 0 && workspace.currentPage == lastPage) {
                        tracking = false
                        triggered = true
                        SlingshotNewsActivity.open(launcher)
                        return true
                    }
                    tracking = false
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracking = false
        }
        return false
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> triggered = false
        }
        return triggered
    }

    override fun onTouchControllerDestroyed() = Unit

    private companion object {
        const val THRESHOLD_DP = 72f
        const val EDGE_DP = 24f
    }
}
