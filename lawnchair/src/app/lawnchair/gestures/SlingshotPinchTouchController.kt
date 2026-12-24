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
package app.lawnchair.gestures

import android.view.MotionEvent
import android.view.ScaleGestureDetector
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController

/**
 * Nova-style pinch on the home screen: pinch in with two fingers to show the page overview.
 * Pinch out does nothing here; the drawer has its own pinch handler for the grid size.
 */
class SlingshotPinchTouchController(
    private val launcher: LawnchairLauncher,
) : TouchController, ScaleGestureDetector.OnScaleGestureListener {

    private val detector = ScaleGestureDetector(launcher, this)
    private var startSpan = 0f
    private var pinchedIn = false
    private var tracking = false

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            pinchedIn = false
            tracking = false
            startSpan = 0f
        }
        if (!tracking) {
            if (ev.pointerCount < 2) return false
            if (!launcher.isInState(LauncherState.NORMAL)) return false
            if (AbstractFloatingView.getTopOpenView(launcher) != null) return false
            tracking = true
        }
        detector.onTouchEvent(ev)
        return pinchedIn
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (!tracking) return false
        detector.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracking = false
        }
        return pinchedIn
    }

    override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
        startSpan = detector.currentSpan
        return true
    }

    override fun onScale(detector: ScaleGestureDetector): Boolean {
        if (!pinchedIn && startSpan > 0f && detector.currentSpan / startSpan < PINCH_IN_RATIO) {
            pinchedIn = true
            launcher.stateManager.goToState(LauncherState.OVERVIEW)
        }
        return true
    }

    override fun onScaleEnd(detector: ScaleGestureDetector) = Unit

    private companion object {
        /** Fingers must move to less than this part of the starting span. */
        const val PINCH_IN_RATIO = 0.75f
    }
}
