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
import android.view.ViewConfiguration
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.home.SlingshotHomePages
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController
import kotlin.math.abs

/**
 * Swiping the last home page to the left opens the news panel, like turning to the page on
 * the right of the home screen. 2.0.18 adds the mirror gesture: swiping right on the first
 * home page opens news, like turning to the page on the left of the home screen.
 *
 * 2.0.16 fixes kept for both directions:
 *  - It takes the touch as soon as a horizontal swipe passes the touch slop, before the
 *    workspace starts paging, so it triggers on the first try.
 *  - It works when the swipe starts part-way in from the screen edge (the old edge exclusion
 *    is gone; the edge gesture has its own controller and setting).
 *  - The threshold is 44 dp and the vertical check is forgiving.
 */
class SlingshotNewsSwipeTouchController(private val launcher: LawnchairLauncher) : TouchController {

    private var tracking = false
    private var claimed = false
    private var triggered = false
    private var firstPageGesture = false
    private var downX = 0f
    private var downY = 0f

    private fun touchSlopPx(): Float = ViewConfiguration.get(launcher).scaledTouchSlop.toFloat()

    private fun triggerPx(): Float = TRIGGER_DP * launcher.resources.displayMetrics.density

    private fun activeGesture(): NewsOpenGesture? {
        if (!NewsStore.isEnabled(launcher)) return null
        return when (NewsStore.openGesture(launcher)) {
            NewsOpenGesture.LAST_PAGE_SWIPE -> NewsOpenGesture.LAST_PAGE_SWIPE
            NewsOpenGesture.FIRST_PAGE_SWIPE -> NewsOpenGesture.FIRST_PAGE_SWIPE
            else -> null
        }
    }

    private fun canStart(): Boolean = launcher.isInState(LauncherState.NORMAL) &&
        AbstractFloatingView.getTopOpenView(launcher) == null

    private fun onLastPage(): Boolean {
        val workspace = launcher.workspace ?: return false
        val lastPage = workspace.pageCount - 1
        return lastPage >= 0 && workspace.currentPage == lastPage
    }

    private fun onFirstPage(): Boolean {
        val workspace = launcher.workspace ?: return false
        return workspace.pageCount > 0 && workspace.currentPage == 0
    }

    private fun onTargetPage(): Boolean = if (firstPageGesture) onFirstPage() else onLastPage()

    private fun isHorizontalSwipe(dx: Float, dy: Float): Boolean =
        abs(dx) > abs(dy) * 1.15f

    private fun inGestureDirection(dx: Float): Boolean =
        if (firstPageGesture) dx > 0f else dx < 0f

    private fun maybeTrigger(ev: MotionEvent) {
        if (triggered) return
        val dx = ev.x - downX
        val dy = ev.y - downY
        if (!inGestureDirection(dx) || !isHorizontalSwipe(dx, dy)) return
        if (abs(dx) >= triggerPx()) {
            triggered = true
            SlingshotNewsActivity.open(launcher)
        }
    }

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                triggered = false
                claimed = false
                val gesture = activeGesture()
                firstPageGesture = gesture == NewsOpenGesture.FIRST_PAGE_SWIPE
                // Slingshot 2.0.28: on the News or Messages page a horizontal swipe changes
                // the page back to the home screen; it must not open the news panel again.
                tracking = gesture != null && canStart() &&
                    !SlingshotHomePages.isOverlayPageTouch(launcher, ev)
                if (tracking) {
                    downX = ev.x
                    downY = ev.y
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                tracking = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return claimed
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > abs(dy) && !inGestureDirection(dx)) {
                    // The other horizontal direction belongs to the workspace.
                    tracking = false
                    return false
                }
                if (abs(dy) > abs(dx) && abs(dy) > touchSlopPx()) {
                    tracking = false
                    return false
                }
                if (!canStart() || !onTargetPage()) {
                    if (abs(dx) > abs(dy) || abs(dy) > touchSlopPx()) tracking = false
                    return false
                }
                if (!isHorizontalSwipe(dx, dy) || abs(dx) <= touchSlopPx()) return false
                // Claim the touch before the workspace starts paging, then trigger at the
                // shorter distance (or on the next move).
                claimed = true
                maybeTrigger(ev)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasTriggered = triggered
                tracking = false
                claimed = false
                triggered = false
                return wasTriggered
            }
        }
        return claimed
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (!claimed) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> maybeTrigger(ev)
            MotionEvent.ACTION_POINTER_DOWN -> tracking = false
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                maybeTrigger(ev)
                claimed = false
                tracking = false
                triggered = false
            }
        }
        return true
    }

    override fun onTouchControllerDestroyed() = Unit

    private companion object {
        const val TRIGGER_DP = 44f
    }
}
