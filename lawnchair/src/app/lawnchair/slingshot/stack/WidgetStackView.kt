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
package app.lawnchair.slingshot.stack

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Process
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAppState
import com.android.launcher3.R
import com.android.launcher3.model.data.WidgetStackInfo
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.WidgetManagerHelper
import com.android.launcher3.widget.util.WidgetSizes
import app.lawnchair.slingshot.home.IconGroupDb
import app.lawnchair.slingshot.home.IconGroupView
import kotlin.math.abs

/**
 * One home screen block that holds two or more app widgets. Only one widget is visible at a time.
 * Swipe up or down on the stack to page. See [WidgetStackRules] for the touch rule.
 */
class WidgetStackView(
    context: Context,
    val stackInfo: WidgetStackInfo,
    private val holder: LauncherWidgetHolder,
) : FrameLayout(context) {

    private val launcher: Launcher = Launcher.getLauncher(context)
    private val widgetManager = WidgetManagerHelper(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()

    private val pageContainer = FrameLayout(context)
    private val dots = LinearLayout(context)
    private val pageViews = ArrayList<View>()
    private var pages: MutableList<StackPage> = ArrayList()

    var currentPage: Int = 0
        private set

    private var configuringIndex = -1
    private var animating = false

    /** Set from the stack editor: the next long press drags the current page out of the stack. */
    private var pageDragArmed = false

    // Touch tracking
    private var tracking = false
    private var intercepting = false
    private var ignoreGesture = false
    private var startOnVerticalScrollable = false
    private var downX = 0f
    private var downY = 0f
    private var lastMoveY = 0f
    private var lastMoveTime = 0L
    private var releaseVelocity = 0f

    private val longPressRunnable = Runnable {
        if (!tracking || ignoreGesture || intercepting || animating) return@Runnable
        tracking = false
        if (pageDragArmed) {
            pageDragArmed = false
            WidgetStackActions.beginPageDrag(launcher, this, currentPage)
        } else {
            performLongClick()
        }
    }

    init {
        tag = stackInfo
        clipChildren = true
        clipToPadding = true

        pageContainer.clipChildren = true
        addView(
            pageContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        val dotMargin = dp(3)
        val dotPad = dp(4)
        dots.orientation = LinearLayout.HORIZONTAL
        dots.gravity = Gravity.CENTER
        dots.setPadding(dotPad, dotPad, dotPad, dotPad)
        dots.isClickable = false
        dots.isFocusable = false
        val dotLp = LayoutParams(
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        )
        dotLp.bottomMargin = dp(4)
        addView(dots, dotLp)
        (dots.layoutParams as MarginLayoutParams).setMargins(dotMargin, 0, dotMargin, dp(4))

        refreshPages()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()

    /** Reloads pages from memory (new stack) or the database and rebuilds the page views. */
    fun refreshPages() {
        animating = false
        val loaded = stackInfo.pendingPages ?: WidgetStackDb.readPages(context, stackInfo.id)
        pages = loaded.toMutableList()
        currentPage = WidgetStackRules.clampPage(stackInfo.options, pages.size)
        rebuildPageViews()
        updateDots()
    }

    private fun persistPages() {
        WidgetStackDb.writePages(context, stackInfo.id, pages)
    }

    private fun persistCurrentPage() {
        stackInfo.options = currentPage
        try {
            val db = LauncherAppState.getInstance(context).model.modelDbController.db
            WidgetStackDb.updateCurrentPage(db, stackInfo.id, currentPage)
        } catch (_: Throwable) {
            // The database is written on the next bind if this fails.
        }
    }

    private fun rebuildPageViews() {
        pageContainer.removeAllViews()
        pageViews.clear()
        pages.forEachIndexed { index, page ->
            val view = createPageView(index, page)
            view.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            view.visibility = if (index == currentPage) VISIBLE else INVISIBLE
            view.translationY = 0f
            pageContainer.addView(view)
            pageViews.add(view)
        }
    }

    private fun createPageView(index: Int, page: StackPage): View {
        // Slingshot 2.0.7: an icon group page. Taps launch the small icons; the stack keeps
        // vertical swipes for paging (an icon group never scrolls vertically).
        if (page.isIconGroup) {
            return IconGroupView(
                context,
                null,
                page.groupId,
                editable = false,
                inStack = true,
                spanX = stackInfo.spanX.coerceAtLeast(1),
                spanY = stackInfo.spanY.coerceAtLeast(1),
            )
        }
        val component = page.provider.takeIf { it.isNotBlank() }?.let {
            ComponentName.unflattenFromString(it)
        }
        val providerInfo = component?.let {
            runCatching { widgetManager.findProvider(it, Process.myUserHandle()) }.getOrNull()
        }
        var status = WidgetStackRules.pageStatus(page, providerInfo != null, providerInfo?.configure != null)

        if (status == StackPageStatus.NEEDS_BIND && providerInfo != null) {
            bindPage(index, providerInfo)?.let { updated ->
                status = WidgetStackRules.pageStatus(
                    updated,
                    providerInstalled = true,
                    providerHasConfigActivity = providerInfo.configure != null,
                )
            }
        }

        if (status == StackPageStatus.READY && providerInfo != null) {
            val hostView = try {
                holder.createView(page.appWidgetId, providerInfo)
            } catch (_: Throwable) {
                null
            }
            if (hostView != null) {
                hostView.tag = stackInfo
                updateHostSize(hostView)
                return hostView
            }
            status = StackPageStatus.MISSING_PROVIDER
        }
        return createPlaceholder(index, page, status)
    }

    /** Allocates and binds a new widget id for [page]. Returns the updated page, or null. */
    private fun bindPage(index: Int, providerInfo: com.android.launcher3.widget.LauncherAppWidgetProviderInfo): StackPage? {
        if (index !in pages.indices) return null
        val page = pages[index]
        val appWidgetId = try {
            holder.allocateAppWidgetId()
        } catch (_: Throwable) {
            AppWidgetManager.INVALID_APPWIDGET_ID
        }
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val options = WidgetSizes.getWidgetSizeOptions(
            context,
            providerInfo.provider,
            stackInfo.spanX.coerceAtLeast(1),
            stackInfo.spanY.coerceAtLeast(1),
        )
        val bound = try {
            widgetManager.bindAppWidgetIdIfAllowed(appWidgetId, providerInfo, options)
        } catch (_: Throwable) {
            false
        }
        if (!bound) {
            runCatching { holder.deleteAppWidgetId(appWidgetId) }
            return null
        }
        val state = if (providerInfo.configure != null) {
            StackPageState.NEEDS_SETUP
        } else {
            StackPageState.READY
        }
        val updated = page.copy(appWidgetId = appWidgetId, state = state)
        pages[index] = updated
        stackInfo.pendingPages = pages
        persistPages()
        return updated
    }

    private fun createPlaceholder(index: Int, page: StackPage, status: StackPageStatus): View {
        val container = LinearLayout(context)
        container.orientation = LinearLayout.VERTICAL
        container.gravity = Gravity.CENTER
        container.setPadding(dp(12), dp(12), dp(12), dp(20))
        val background = GradientDrawable()
        background.setColor(Color.argb(48, 128, 128, 128))
        background.cornerRadius = dp(16).toFloat()
        container.background = background

        val title = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.WHITE)
            text = when (status) {
                StackPageStatus.MISSING_PROVIDER -> context.getString(R.string.slingshot_stack_missing)
                StackPageStatus.NEEDS_SETUP, StackPageStatus.NEEDS_BIND ->
                    context.getString(R.string.slingshot_stack_needs_setup)
                StackPageStatus.READY -> ""
            }
        }
        container.addView(title)

        if (page.label.isNotBlank()) {
            val label = TextView(context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(Color.argb(200, 255, 255, 255))
                text = page.label
                maxLines = 2
            }
            container.addView(label)
        }

        container.isClickable = true
        container.setOnClickListener { onPlaceholderClick(index) }
        return container
    }

    private fun onPlaceholderClick(index: Int) {
        if (index !in pages.indices) return
        val page = pages[index]
        val component = page.provider.takeIf { it.isNotBlank() }?.let {
            ComponentName.unflattenFromString(it)
        }
        val providerInfo = component?.let {
            runCatching { widgetManager.findProvider(it, Process.myUserHandle()) }.getOrNull()
        }
        if (providerInfo == null) {
            Toast.makeText(context, R.string.slingshot_stack_missing, Toast.LENGTH_SHORT).show()
            refreshPages()
            return
        }
        when (WidgetStackRules.pageStatus(page, true, providerInfo.configure != null)) {
            StackPageStatus.NEEDS_BIND -> {
                val updated = bindPage(index, providerInfo)
                if (updated == null) {
                    Toast.makeText(context, R.string.slingshot_stack_cannot_add, Toast.LENGTH_SHORT).show()
                } else {
                    refreshPages()
                }
            }
            StackPageStatus.NEEDS_SETUP -> {
                configuringIndex = index
                try {
                    holder.startConfigActivity(launcher, page.appWidgetId, WidgetStackActions.REQUEST_CONFIGURE)
                } catch (_: Throwable) {
                    configuringIndex = -1
                }
            }
            StackPageStatus.READY -> refreshPages()
            StackPageStatus.MISSING_PROVIDER -> refreshPages()
        }
    }

    /** Called from Launcher.handleActivityResult after a page's configuration activity ends. */
    fun onConfigureResult(resultCode: Int) {
        val index = configuringIndex
        configuringIndex = -1
        if (index !in pages.indices) return
        if (resultCode == android.app.Activity.RESULT_OK) {
            pages[index] = pages[index].copy(
                state = WidgetStackRules.clearState(pages[index].state, StackPageState.NEEDS_SETUP),
            )
            stackInfo.pendingPages = pages
            persistPages()
        }
        refreshPages()
    }

    private fun updateHostSize(view: View) {
        if (view is AppWidgetHostView) {
            runCatching {
                WidgetSizes.updateWidgetSizeRanges(
                    view,
                    context,
                    stackInfo.spanX.coerceAtLeast(1),
                    stackInfo.spanY.coerceAtLeast(1),
                )
            }
        }
    }

    /** Called when the stack is resized or the device profile changes. */
    fun updateForSize() {
        pageViews.forEach { view ->
            updateHostSize(view)
            if (view is IconGroupView) {
                view.updateStackSpans(stackInfo.spanX.coerceAtLeast(1), stackInfo.spanY.coerceAtLeast(1))
            }
        }
        requestLayout()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pageViews.forEach { updateHostSize(it) }
    }

    private fun updateDots() {
        dots.removeAllViews()
        dots.visibility = if (pages.size > 1) VISIBLE else GONE
        for (i in pages.indices) {
            val dot = View(context)
            val drawable = GradientDrawable()
            drawable.shape = GradientDrawable.OVAL
            drawable.setColor(if (i == currentPage) Color.argb(230, 255, 255, 255) else Color.argb(110, 255, 255, 255))
            dot.background = drawable
            val width = if (i == currentPage) dp(12) else dp(5)
            val lp = LinearLayout.LayoutParams(width, dp(5))
            lp.setMargins(dp(3), 0, dp(3), 0)
            dot.layoutParams = lp
            dot.isClickable = false
            dots.addView(dot)
        }
    }

    // region Editing API

    fun pageCount(): Int = pages.size

    fun pageAt(index: Int): StackPage? = pages.getOrNull(index)

    fun pagesSnapshot(): List<StackPage> = pages.toList()

    /** The view of the page that is showing now. */
    fun currentPageView(): View? = pageViews.getOrNull(currentPage)

    /** Arms the next long press on the stack to drag the current page out. */
    fun armPageDragOut() {
        pageDragArmed = true
    }

    /**
     * Removes page [index] for a drag out to the home screen. Unlike [removePage] this keeps the
     * widget id and the icon group row, because the page becomes a normal home item. Returns
     * the removed page, or null when this page cannot be taken out.
     */
    fun removePageForEject(index: Int): StackPage? {
        if (pages.size <= 1 || index !in pages.indices) return null
        val removed = pages[index]
        pages = WidgetStackRules.removePage(pages, index).toMutableList()
        stackInfo.pendingPages = pages
        persistPages()
        currentPage = WidgetStackRules.clampPage(currentPage, pages.size)
        persistCurrentPage()
        refreshPages()
        return removed
    }

    fun selectPage(index: Int) {
        if (index !in pages.indices) return
        currentPage = index
        persistCurrentPage()
        for (i in pageViews.indices) {
            pageViews[i].translationY = 0f
            pageViews[i].visibility = if (i == currentPage) VISIBLE else INVISIBLE
        }
        updateDots()
    }

    /** Shows page [index] and opens its setup flow if it still needs one. */
    fun openPage(index: Int) {
        selectPage(index)
        val page = pages.getOrNull(index) ?: return
        if (page.isIconGroup) {
            selectPage(index)
            return
        }
        val component = page.provider.takeIf { it.isNotBlank() }?.let {
            ComponentName.unflattenFromString(it)
        }
        val providerInfo = component?.let {
            runCatching { widgetManager.findProvider(it, Process.myUserHandle()) }.getOrNull()
        }
        if (providerInfo == null ||
            StackPageRulesNeedsSetup(page, providerInfo.configure != null)
        ) {
            onPlaceholderClick(index)
        }
    }

    private fun StackPageRulesNeedsSetup(page: StackPage, hasConfig: Boolean): Boolean =
        WidgetStackRules.pageStatus(page, true, hasConfig) != StackPageStatus.READY

    fun movePage(from: Int, to: Int) {
        val moved = WidgetStackRules.movePage(pages, from, to)
        if (moved === pages) return
        pages = moved.toMutableList()
        stackInfo.pendingPages = pages
        persistPages()
        currentPage = WidgetStackRules.clampPage(currentPage, pages.size)
        persistCurrentPage()
        refreshPages()
    }

    fun removePage(index: Int): Boolean {
        if (pages.size <= 1 || index !in pages.indices) return false
        val removed = pages[index]
        if (removed.isIconGroup && removed.groupId > 0) {
            IconGroupDb.deleteGroup(context, removed.groupId)
        }
        pages = WidgetStackRules.removePage(pages, index).toMutableList()
        stackInfo.pendingPages = pages
        persistPages()
        currentPage = WidgetStackRules.clampPage(currentPage, pages.size)
        persistCurrentPage()
        refreshPages()
        return true
    }

    fun addPage(page: StackPage) {
        pages = WidgetStackRules.addPage(pages, page).toMutableList()
        stackInfo.pendingPages = pages
        persistPages()
        refreshPages()
    }

    fun setPages(newPages: List<StackPage>) {
        pages = newPages.toMutableList()
        stackInfo.pendingPages = pages
        persistPages()
        currentPage = WidgetStackRules.clampPage(currentPage, pages.size)
        persistCurrentPage()
        refreshPages()
    }

    // endregion

    // region Touch handling

    private fun scheduleLongPress() {
        if (startOnVerticalScrollable) return
        removeCallbacks(longPressRunnable)
        postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
    }

    private fun cancelLongPressTimer() {
        removeCallbacks(longPressRunnable)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (animating) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                tracking = true
                intercepting = false
                ignoreGesture = false
                releaseVelocity = 0f
                startOnVerticalScrollable = isVerticalScrollableAt(ev.x, ev.y)
                scheduleLongPress()
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tracking || intercepting) return intercepting
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dx) > touchSlop || abs(dy) > touchSlop) cancelLongPressTimer()
                if (pages.size < 2 || ignoreGesture) return false
                when (WidgetStackRules.decideGesture(dx, dy, touchSlop, startOnVerticalScrollable)) {
                    StackGestureDecision.IGNORE -> {
                        ignoreGesture = true
                        return false
                    }
                    StackGestureDecision.WAIT -> return false
                    StackGestureDecision.PAGE -> {
                        intercepting = true
                        tracking = false
                        lastMoveY = ev.y
                        lastMoveTime = ev.eventTime
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tracking = false
                cancelLongPressTimer()
                return false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!intercepting) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - downY
                val dt = ev.eventTime - lastMoveTime
                if (dt > 0) {
                    releaseVelocity = (ev.y - lastMoveY) / dt * 1000f
                }
                lastMoveY = ev.y
                lastMoveTime = ev.eventTime
                applyDragTranslation(dy)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dy = ev.y - downY
                val dt = ev.eventTime - lastMoveTime
                if (dt > 0) releaseVelocity = (ev.y - lastMoveY) / dt * 1000f
                finishDrag(dy, releaseVelocity)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                finishDrag(0f, 0f)
                return true
            }
        }
        return true
    }

    private fun applyDragTranslation(dy: Float) {
        if (pageViews.isEmpty()) return
        val current = pageViews.getOrNull(currentPage) ?: return
        if (abs(dy) < 1f) {
            resetTranslations(keepVisible = currentPage)
            current.translationY = 0f
            return
        }
        val delta = if (dy < 0f) 1 else -1
        val target = WidgetStackRules.advancePage(currentPage, pages.size, delta)
        val targetView = pageViews.getOrNull(target) ?: return
        for (i in pageViews.indices) {
            if (i != currentPage && i != target) {
                pageViews[i].visibility = INVISIBLE
                pageViews[i].translationY = 0f
            }
        }
        targetView.visibility = VISIBLE
        current.translationY = dy
        val height = height.coerceAtLeast(1)
        targetView.translationY = if (delta == 1) height + dy else -height + dy
    }

    private fun resetTranslations(keepVisible: Int) {
        pageViews.forEachIndexed { i, view ->
            view.translationY = 0f
            view.visibility = if (i == keepVisible) VISIBLE else INVISIBLE
        }
    }

    private fun finishDrag(dy: Float, velocityY: Float) {
        if (pageViews.isEmpty()) {
            intercepting = false
            return
        }
        val current = pageViews.getOrNull(currentPage) ?: run {
            intercepting = false
            return
        }
        val change = WidgetStackRules.shouldChangePage(dy, height.coerceAtLeast(1), velocityY, minFlingVelocity)
        val delta = if (change) {
            WidgetStackRules.pageDelta(dy, velocityY, minFlingVelocity)
        } else {
            0
        }
        val targetIndex = WidgetStackRules.advancePage(currentPage, pages.size, delta)
        val targetView = pageViews.getOrNull(targetIndex)
        val heightPx = height.coerceAtLeast(1).toFloat()
        intercepting = false

        if (delta == 0 || targetView == null || targetView === current) {
            // Slide back to the current page.
            val overshootIndex = WidgetStackRules.advancePage(
                currentPage,
                pages.size,
                if (dy < 0f) 1 else -1,
            )
            val overshootView = pageViews.getOrNull(overshootIndex)?.takeIf { it !== current }
            if (overshootView != null && abs(dy) > 1f) {
                animating = true
                val fromCurrent = current.translationY
                val fromOvershoot = overshootView.translationY
                val overshootExit = if (fromOvershoot >= 0f) heightPx else -heightPx
                val animator = ValueAnimator.ofFloat(0f, 1f)
                animator.duration = 140L
                animator.interpolator = DecelerateInterpolator()
                animator.addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    current.translationY = fromCurrent * (1f - t)
                    overshootView.translationY =
                        fromOvershoot + (overshootExit - fromOvershoot) * t
                }
                animator.addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            animating = false
                            resetTranslations(currentPage)
                            afterSettle()
                        }
                    },
                )
                animator.start()
            } else {
                resetTranslations(currentPage)
                afterSettle()
            }
            return
        }

        val exit = if (delta == 1) -heightPx else heightPx
        val targetFrom = targetView.translationY
        animating = true
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = 180L
        animator.interpolator = DecelerateInterpolator()
        animator.addUpdateListener { anim ->
            val t = anim.animatedValue as Float
            current.translationY = dy + (exit - dy) * t
            targetView.translationY = targetFrom * (1f - t)
        }
        animator.addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animating = false
                    currentPage = targetIndex
                    persistCurrentPage()
                    updateDots()
                    tickHaptic()
                    resetTranslations(targetIndex)
                    afterSettle()
                }
            },
        )
        animator.start()
    }

    private fun afterSettle() {
        if (pages.size > 1) dots.visibility = VISIBLE
    }

    private fun tickHaptic() {
        val enabled = try {
            PreferenceManager2.getInstance(context).widgetStackHaptics.firstCached()
        } catch (_: Throwable) {
            false
        }
        if (!enabled) return
        runCatching {
            launcher.window?.decorView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    /** Walks the view under (x, y) and checks whether it can scroll vertically. */
    private fun isVerticalScrollableAt(x: Float, y: Float): Boolean {
        val page = pageViews.getOrNull(currentPage) ?: return false
        if (page.canScrollVertically(1) || page.canScrollVertically(-1)) return true
        var group: ViewGroup = page as? ViewGroup ?: return false
        var lx = x - page.left
        var ly = y - page.top
        var guard = 0
        while (guard++ < 32) {
            var next: View? = null
            for (i in group.childCount - 1 downTo 0) {
                val child = group.getChildAt(i)
                if (child.visibility != VISIBLE) continue
                val cx = lx - child.left
                val cy = ly - child.top
                if (cx >= 0f && cy >= 0f && cx < child.width && cy < child.height) {
                    next = child
                    lx = cx
                    ly = cy
                    break
                }
            }
            val child = next ?: break
            if (child.canScrollVertically(1) || child.canScrollVertically(-1)) return true
            group = child as? ViewGroup ?: break
        }
        return false
    }

    // endregion

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelLongPressTimer()
        pageDragArmed = false
        animating = false
    }
}
