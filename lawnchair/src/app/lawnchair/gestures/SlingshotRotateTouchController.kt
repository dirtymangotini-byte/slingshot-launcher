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
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.preferences2.PreferenceManager2
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.util.TouchController
import kotlin.math.abs
import kotlin.math.atan2
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Two-finger rotate on the home screen. The angle between the two fingers is measured from the
 * moment the second finger lands. Turning the fingers by [ROTATE_THRESHOLD_DEGREES] in either
 * direction runs the action set for "Rotate with two fingers" in Gestures and inputs.
 *
 * The touch is only taken once the turn passes the threshold, so pinching, paging and the other
 * two-finger gestures keep working until then.
 */
class SlingshotRotateTouchController(
    private val launcher: LawnchairLauncher,
    private val gestureController: GestureController,
) : TouchController {

    private val prefs = PreferenceManager2.getInstance(launcher)
    private var action: GestureHandlerConfig = GestureHandlerConfig.NoOp

    private var tracking = false
    private var triggered = false
    private var lastAngle = 0f
    private var accumulated = 0f

    private val prefsJob = launcher.lifecycleScope.launch {
        prefs.rotateGestureHandler.get()
            .onEach { action = it }
            .launchIn(this)
    }

    override fun onTouchControllerDestroyed() {
        prefsJob.cancel()
    }

    private fun canStart() = action !is GestureHandlerConfig.NoOp &&
        launcher.isInState(LauncherState.NORMAL) &&
        AbstractFloatingView.getTopOpenView(launcher) == null &&
        !launcher.dragController.isDragging

    private fun track(ev: MotionEvent) {
        if (!tracking) return
        if (ev.pointerCount < 2) {
            tracking = false
            return
        }
        val angle = angleOf(ev)
        var delta = angle - lastAngle
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        accumulated += delta
        lastAngle = angle
        if (!triggered && abs(accumulated) >= ROTATE_THRESHOLD_DEGREES) {
            triggered = true
            gestureController.handle(action)
        }
    }

    private fun angleOf(ev: MotionEvent): Float {
        val dx = ev.getX(1) - ev.getX(0)
        val dy = ev.getY(1) - ev.getY(0)
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracking = false
                triggered = false
                accumulated = 0f
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.pointerCount == 2 && canStart()) {
                    tracking = true
                    triggered = false
                    accumulated = 0f
                    lastAngle = angleOf(ev)
                }
            }

            MotionEvent.ACTION_MOVE -> track(ev)

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracking = false
        }
        return triggered
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> track(ev)

            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                tracking = false
        }
        return triggered
    }

    private companion object {
        /** Degrees the fingers must turn before the rotate action runs. */
        const val ROTATE_THRESHOLD_DEGREES = 30f
    }
}
