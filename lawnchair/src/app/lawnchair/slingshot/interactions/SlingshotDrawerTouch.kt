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

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerViewAccessibilityDelegate
import app.lawnchair.LawnchairLauncher
import app.lawnchair.allapps.LawnchairAlphabeticalAppsList
import app.lawnchair.allapps.SlingshotAllAppsAdapter
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.slingshot.categories.DrawerTabOrder
import app.lawnchair.slingshot.grid.DrawerGridPolicy
import app.lawnchair.slingshot.grid.SlingshotGridSizing
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsRecyclerView
import com.android.launcher3.views.OptionsPopupView
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.launch

/**
 * Nova-style app drawer touch shortcuts, installed on [RecyclerView]:
 * - Long press on empty drawer space opens the drawer menu (Slingshot settings, Widgets,
 *   Wallpaper).
 * - Pinch in or out changes the app drawer grid column count by one (3 to 10) and shows a toast.
 * - A quick sideways swipe moves to the next or previous drawer tab, the way Nova does.
 *
 * The listener always returns false so normal scrolling, taps and icon drags still work.
 */
object SlingshotDrawerTouch {
    private const val TAG = "SlingshotDrawerSwipe"
    private const val MIN_COLUMNS = 3
    private const val MAX_COLUMNS = 10
    private const val ZOOM_IN_RATIO = 1.25f
    private const val ZOOM_OUT_RATIO = 0.8f
    private const val SWIPE_MIN_DP = 64f
    private const val SWIPE_MAX_MS = 650L
    private const val SWIPE_DIRECTION_RATIO = 1.5f

    private var swipeView: RecyclerView? = null
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var swipeDownTime = 0L
    private var swipeTracking = false
    private var pullView: RecyclerView? = null
    private var pullToClose: DrawerPullToClose? = null
    private var pullClosed = false

    /**
     * Watches all touch events before the list or its children consume them. It never consumes
     * the event: vertical scroll, taps, long press and icon drags keep the normal path.
     */
    @JvmStatic
    fun onTouchEvent(view: RecyclerView, ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeView = view
                swipeDownX = ev.x
                swipeDownY = ev.y
                swipeDownTime = ev.eventTime
                // A swipe that starts on the tab row scrolls the row, so do not change tab.
                val child = view.findChildViewUnder(ev.x, ev.y)
                val onTabRow = child != null &&
                    view.getChildViewHolder(child)?.itemViewType ==
                    SlingshotAllAppsAdapter.VIEW_TYPE_CATEGORY_BAR
                swipeTracking = !onTabRow
                if (!onTabRow) {
                    // Stop the Personal/Work pager from taking the swipe to the Work page
                    // before the drawer can move to the next tab in the row.
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }
                val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop
                val pull = DrawerPullToClose(
                    DrawerPullToClose.distancePx(
                        view.resources.displayMetrics.density,
                        touchSlop,
                    ),
                )
                pull.onDown(ev.x, ev.y)
                pullToClose = pull
                pullView = view
                pullClosed = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                swipeTracking = false
                pullToClose?.onUpOrCancel()
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) {
                    swipeTracking = false
                    pullToClose?.onUpOrCancel()
                } else if (!pullClosed && pullView === view) {
                    val pull = pullToClose
                    if (pull != null &&
                        pull.onMove(ev.x, ev.y, view.computeVerticalScrollOffset() <= 0)
                    ) {
                        pullClosed = true
                        swipeTracking = false
                        view.stopScroll()
                        Log.d(TAG, "pull close y=${ev.y}")
                        closeDrawer(view.context)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (swipeTracking && swipeView === view && ev.pointerCount <= 1) {
                    swipeTab(view, ev.x - swipeDownX, ev.y - swipeDownY, ev.eventTime - swipeDownTime)
                }
                view.parent?.requestDisallowInterceptTouchEvent(false)
                swipeTracking = false
                swipeView = null
                pullToClose?.onUpOrCancel()
                pullToClose = null
                pullView = null
            }
            MotionEvent.ACTION_CANCEL -> {
                view.parent?.requestDisallowInterceptTouchEvent(false)
                swipeTracking = false
                swipeView = null
                pullToClose?.onUpOrCancel()
                pullToClose = null
                pullView = null
            }
        }
        return false
    }

    private fun swipeTab(view: RecyclerView, dx: Float, dy: Float, durationMs: Long) {
        val density = view.resources.displayMetrics.density
        val slop = ViewConfiguration.get(view.context).scaledTouchSlop
        val distance = max(SWIPE_MIN_DP * density, slop * 3f)
        if (durationMs !in 1..SWIPE_MAX_MS) return
        if (abs(dx) < distance || abs(dx) <= abs(dy) * SWIPE_DIRECTION_RATIO) return
        // Swipe left goes to the next tab in LTR; in RTL the next tab sits to the left, so swipe
        // right goes to the next tab.
        val rtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val delta = DrawerTabOrder.swipeStep(dx < 0f, rtl)
        val apps = (view as? AllAppsRecyclerView)?.mApps as? LawnchairAlphabeticalAppsList<*>
        val switched = apps?.swipeTab(delta) == true
        Log.d(TAG, "tab swipe dx=$dx dy=$dy delta=$delta switched=$switched")
    }

    /** Closes the open app drawer and any drawer folder over it. */
    @JvmStatic
    fun closeDrawer(context: Context): Boolean {
        val launcher = Launcher.getLauncher(context)
        if (!launcher.isInState(LauncherState.ALL_APPS)) return false
        AbstractFloatingView.closeOpenViews(
            launcher,
            true,
            AbstractFloatingView.TYPE_FOLDER,
        )
        launcher.stateManager.goToState(LauncherState.NORMAL)
        return true
    }

    @JvmStatic
    fun install(view: RecyclerView) {
        val context = view.context
        val prefs2 = PreferenceManager2.getInstance(context)
        val closeLabel = context.getString(R.string.slingshot_drawer_close)
        // Wrap RecyclerView's own delegate so scrolling and item accessibility stay intact.
        view.setAccessibilityDelegateCompat(
            object : RecyclerViewAccessibilityDelegate(view) {
                override fun onInitializeAccessibilityNodeInfo(
                    host: View,
                    info: AccessibilityNodeInfoCompat,
                ) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.addAction(
                        AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                            AccessibilityNodeInfoCompat.ACTION_DISMISS,
                            closeLabel,
                        ),
                    )
                }

                override fun performAccessibilityAction(
                    host: View,
                    action: Int,
                    args: Bundle?,
                ): Boolean {
                    if (action == AccessibilityNodeInfoCompat.ACTION_DISMISS) {
                        return closeDrawer(host.context)
                    }
                    return super.performAccessibilityAction(host, action, args)
                }
            },
        )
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
                        val maxColumns = DrawerGridPolicy.MAX_COLUMNS
                        val stored = DrawerGridPolicy.columns(
                            prefs2.drawerColumns.firstCached(gridOption = gridOption),
                        )
                        val current = stored.coerceIn(MIN_COLUMNS, maxColumns)
                        val next = DrawerGridPolicy.columns(
                            if (ratio > 1f) current + 1 else current - 1,
                        )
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
