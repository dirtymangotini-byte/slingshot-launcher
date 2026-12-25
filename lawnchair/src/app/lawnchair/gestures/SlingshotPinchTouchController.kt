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
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.preferences2.PreferenceManager2
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Nova-style two-finger pinch on the home screen. Pinch in and pinch out each run a chosen
 * action: pinch in shows the page overview by default and pinch out does nothing by default.
 * The app drawer has its own pinch handler for the grid size, so this controller only works in
 * the normal home screen state.
 */
class SlingshotPinchTouchController(
    private val launcher: LawnchairLauncher,
    private val gestureController: GestureController,
) : TouchController, ScaleGestureDetector.OnScaleGestureListener {

    private val prefs = PreferenceManager2.getInstance(launcher)
    private val detector = ScaleGestureDetector(launcher, this)
    private var startSpan = 0f
    private var triggered = false
    private var tracking = false
    private var pinchInAction: GestureHandlerConfig = GestureHandlerConfig.ShowOverview
    private var pinchOutAction: GestureHandlerConfig = GestureHandlerConfig.NoOp

    private val prefsJob = launcher.lifecycleScope.launch {
        prefs.pinchInGestureHandler.get()
            .onEach { pinchInAction = it }
            .launchIn(this)
        prefs.pinchOutGestureHandler.get()
            .onEach { pinchOutAction = it }
            .launchIn(this)
    }

    override fun onTouchControllerDestroyed() {
        prefsJob.cancel()
    }

    private fun hasAction() =
        pinchInAction !is GestureHandlerConfig.NoOp || pinchOutAction !is GestureHandlerConfig.NoOp

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            triggered = false
            tracking = false
            startSpan = 0f
        }
        if (!tracking) {
            if (ev.pointerCount < 2) return false
            if (!launcher.isInState(LauncherState.NORMAL)) return false
            if (AbstractFloatingView.getTopOpenView(launcher) != null) return false
            if (!hasAction()) return false
            tracking = true
        }
        detector.onTouchEvent(ev)
        return triggered
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        if (!tracking) return false
        detector.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            tracking = false
        }
        return triggered
    }

    override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
        startSpan = detector.currentSpan
        return true
    }

    override fun onScale(detector: ScaleGestureDetector): Boolean {
        if (!triggered && startSpan > 0f) {
            val ratio = detector.currentSpan / startSpan
            val action = when {
                ratio < PINCH_IN_RATIO -> pinchInAction
                ratio > PINCH_OUT_RATIO -> pinchOutAction
                else -> null
            }
            if (action != null && action !is GestureHandlerConfig.NoOp) {
                triggered = true
                gestureController.handle(action)
            }
        }
        return true
    }

    override fun onScaleEnd(detector: ScaleGestureDetector) = Unit

    private companion object {
        /** Fingers must move to less than this part of the starting span for pinch in. */
        const val PINCH_IN_RATIO = 0.75f

        /** Fingers must move to more than this part of the starting span for pinch out. */
        const val PINCH_OUT_RATIO = 1.3f
    }
}
