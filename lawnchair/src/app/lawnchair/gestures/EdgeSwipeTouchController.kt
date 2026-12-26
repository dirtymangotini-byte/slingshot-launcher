package app.lawnchair.gestures

import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairLauncher
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.sidedrawer.SideDrawer
import app.lawnchair.slingshot.home.SlingshotHomePages
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.Utilities
import com.android.launcher3.util.MSDLPlayerWrapper
import com.android.launcher3.util.TouchController
import com.google.android.msdl.data.model.MSDLToken
import kotlin.math.abs
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Runs the "Swipe in from left / right edge" gestures: a swipe that starts within [EDGE_WIDTH_DP]
 * of the left or right screen edge (inside the system bars) and moves towards the middle. An edge
 * only takes the touch when it has an action and the home screen is showing with nothing open on
 * top, so normal page swipes, the feed swipe and every other gesture keep working as before.
 */
class EdgeSwipeTouchController(
    private val launcher: LawnchairLauncher,
    private val gestureController: GestureController,
) : TouchController {

    private enum class Edge { LEFT, RIGHT }

    private val prefs = PreferenceManager2.getInstance(launcher)
    private val density = launcher.resources.displayMetrics.density
    private val edgeWidth = EDGE_WIDTH_DP * density
    private val triggerDistance = TRIGGER_DISTANCE_DP * density

    // Just under the touch slop the workspace starts paging at, so this takes the touch first
    // without stealing taps that drift a little.
    private val interceptSlop = ViewConfiguration.get(launcher).scaledTouchSlop * 0.9f

    private var leftAction: GestureHandlerConfig = GestureHandlerConfig.NoOp
    private var rightAction: GestureHandlerConfig = GestureHandlerConfig.NoOp

    private var edge: Edge? = null
    private var downX = 0f
    private var downY = 0f
    private var triggered = false

    // Touch controllers are recreated on configuration changes; cancelled in onTouchControllerDestroyed.
    private val prefsJob = launcher.lifecycleScope.launch {
        prefs.leftEdgeSwipeGestureHandler.get()
            .onEach { leftAction = it }
            .launchIn(this)
        prefs.rightEdgeSwipeGestureHandler.get()
            .onEach { rightAction = it }
            .launchIn(this)
    }

    override fun onTouchControllerDestroyed() {
        prefsJob.cancel()
    }

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                edge = edgeAt(ev)
                downX = ev.x
                downY = ev.y
                triggered = false
            }

            // A second finger: not an edge swipe.
            MotionEvent.ACTION_POINTER_DOWN -> edge = null

            MotionEvent.ACTION_MOVE -> {
                val current = edge ?: return false
                if (!canTrigger()) {
                    // A drag, popup or state change started since the touch went down.
                    edge = null
                    return false
                }
                val inward = inwardDistance(current, ev)
                val vertical = abs(ev.y - downY)
                // More forgiving: only give up on a clearly vertical drag.
                if (vertical > interceptSlop * 2f && vertical > inward * 1.5f) {
                    // Mostly vertical: leave it to the other gestures.
                    edge = null
                    return false
                }
                if (inward <= interceptSlop) return false
                // Taking the touch here: this event itself isn't delivered again, so a fast swipe
                // that is already far enough has to trigger now.
                maybeTrigger(current, ev)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> edge = null
        }
        return false
    }

    override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
        val current = edge ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> maybeTrigger(current, ev)

            // A second finger after this took the touch: cancel for the rest of the gesture.
            MotionEvent.ACTION_POINTER_DOWN -> edge = null

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> edge = null
        }
        return true
    }

    private fun maybeTrigger(current: Edge, ev: MotionEvent) {
        if (!triggered && inwardDistance(current, ev) >= triggerDistance) {
            triggered = true
            trigger(current)
        }
    }

    private fun canTrigger() = launcher.isInState(LauncherState.NORMAL) &&
        AbstractFloatingView.getTopOpenView(launcher) == null &&
        !launcher.dragController.isDragging

    private fun newsLeftEdgeEnabled(): Boolean =
        app.lawnchair.slingshot.news.NewsStore.isEnabled(launcher) &&
            app.lawnchair.slingshot.news.NewsStore.openGesture(launcher) ==
            app.lawnchair.slingshot.news.NewsOpenGesture.LEFT_EDGE_SWIPE

    private fun edgeAt(ev: MotionEvent): Edge? {
        if ((ev.edgeFlags and Utilities.EDGE_NAV_BAR) != 0 || !canTrigger()) return null
        // Slingshot 2.0.28: on the News or Messages page an edge swipe changes the page like
        // the home screen, so it must not open the news panel or the side drawer again.
        if (SlingshotHomePages.isOverlayPageTouch(launcher, ev)) return null
        val dragLayer = launcher.dragLayer
        val insets = dragLayer.insets
        val leftHasAction = leftAction !is GestureHandlerConfig.NoOp || newsLeftEdgeEnabled()
        return when {
            ev.x <= insets.left + edgeWidth && leftHasAction -> Edge.LEFT
            ev.x >= dragLayer.width - insets.right - edgeWidth && rightAction !is GestureHandlerConfig.NoOp -> Edge.RIGHT
            else -> null
        }
    }

    private fun inwardDistance(edge: Edge, ev: MotionEvent) = if (edge == Edge.LEFT) ev.x - downX else downX - ev.x

    private fun trigger(edge: Edge) {
        MSDLPlayerWrapper.INSTANCE.get(launcher).playToken(MSDLToken.SWIPE_THRESHOLD_INDICATOR)
        var action = if (edge == Edge.LEFT) leftAction else rightAction
        // The left edge opens the news panel when that opening gesture is chosen and no other
        // left-edge action was set.
        if (edge == Edge.LEFT && action is GestureHandlerConfig.NoOp && newsLeftEdgeEnabled()) {
            action = GestureHandlerConfig.OpenNewsPanel
        }
        if (action is GestureHandlerConfig.OpenSideDrawer) {
            // Slide in from the edge the swipe started at.
            SideDrawer.show(launcher, fromLeft = edge == Edge.LEFT)
        } else {
            gestureController.handle(action)
        }
    }

    companion object {
        // 2.0.16: wider start zone and shorter swipe so the edge gesture works on the first try.
        private const val EDGE_WIDTH_DP = 40f
        private const val TRIGGER_DISTANCE_DP = 36f
    }
}
