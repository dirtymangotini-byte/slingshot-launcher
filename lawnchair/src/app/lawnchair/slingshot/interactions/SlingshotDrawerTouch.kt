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

import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.slingshot.grid.SlingshotGridSizing
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.views.OptionsPopupView
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Nova-style app drawer touch shortcuts, installed on [RecyclerView]:
 * - Long press on empty drawer space opens the drawer menu (Slingshot settings, Widgets,
 *   Wallpaper).
 * - Pinch in or out changes the app drawer grid column count by one (3 to 10) and shows a toast.
 *
 * The listener always returns false so normal scrolling, taps and icon drags still work.
 */
object SlingshotDrawerTouch {
    private const val MIN_COLUMNS = 3
    private const val MAX_COLUMNS = 10
    private const val ZOOM_IN_RATIO = 1.25f
    private const val ZOOM_OUT_RATIO = 0.8f

    @JvmStatic
    fun install(view: RecyclerView) {
        val context = view.context
        val prefs2 = PreferenceManager2.getInstance(context)
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        val handler = Handler(Looper.getMainLooper())

        var downX = 0f
        var downY = 0f
        var emptyDown = false
        var scaleHandled = false

        val longPress = Runnable {
            if (!emptyDown) return@Runnable
            emptyDown = false
            val launcher = Launcher.getLauncher(context)
            val bounds = Rect()
            launcher.dragLayer.getDescendantRectRelativeToSelf(view, bounds)
            val x = bounds.left + downX
            val y = bounds.top + downY
            val target = RectF(x - 1f, y - 1f, x + 1f, y + 1f)
            OptionsPopupView.show<Launcher>(
                launcher,
                target,
                OptionsPopupView.getDrawerOptions(launcher),
                true,
            )
        }

        val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                private var startSpan = 0f

                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    startSpan = detector.currentSpan
                    return startSpan > 0f
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    if (scaleHandled || startSpan <= 0f) return true
                    val ratio = detector.currentSpan / startSpan
                    if (ratio > ZOOM_IN_RATIO || ratio < ZOOM_OUT_RATIO) {
                        scaleHandled = true
                        val gridOption =
                            InvariantDeviceProfile.INSTANCE.get(context).closestProfile
                                ?: return true
                        val profile = Launcher.getLauncher(context).deviceProfile
                        val density = context.resources.displayMetrics.density
                        val minColumnWidth = SlingshotGridSizing.minDrawerColumnWidthPx(
                            profile.allAppsProfile.iconSizePx,
                            profile.allAppsProfile.iconTextSizePx,
                            profile.inv.enableTwoLinesInAllApps,
                            density,
                        )
                        val maxColumns = SlingshotGridSizing.effectiveColumns(
                            MAX_COLUMNS,
                            profile.deviceProperties.availableWidthPx,
                            (24f * density).toInt(),
                            minColumnWidth,
                            MIN_COLUMNS,
                        )
                        val stored = prefs2.drawerColumns.firstCached(gridOption = gridOption)
                        val current = stored.coerceAtMost(maxColumns)
                        val next = (if (ratio > 1f) current + 1 else current - 1)
                            .coerceIn(MIN_COLUMNS, maxColumns)
                        if (next != stored) {
                            val launcher = Launcher.getLauncher(context) as? LawnchairLauncher
                            launcher?.lifecycleScope?.launch {
                                prefs2.drawerColumns.set(next, gridOption)
                            }
                            Toast.makeText(
                                context,
                                context.getString(R.string.slingshot_drawer_columns_toast, next),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    return true
                }
            },
        )

        view.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    scaleHandled = false
                    emptyDown = view.findChildViewUnder(ev.x, ev.y) == null
                    if (emptyDown) {
                        handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                    }
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    emptyDown = false
                    handler.removeCallbacks(longPress)
                }

                MotionEvent.ACTION_MOVE -> {
                    if (emptyDown &&
                        (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop)
                    ) {
                        emptyDown = false
                    }
                    if (!emptyDown) handler.removeCallbacks(longPress)
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    emptyDown = false
                    handler.removeCallbacks(longPress)
                    if (ev.pointerCount <= 1) scaleHandled = false
                }
            }
            if (ev.pointerCount > 1) {
                scaleDetector.onTouchEvent(ev)
            }
            false
        }
    }
}
