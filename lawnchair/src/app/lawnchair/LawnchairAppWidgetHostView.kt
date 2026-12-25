package app.lawnchair

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.RemoteViews
import app.lawnchair.slingshot.combo.SlingshotComboWidgetProvider
import app.lawnchair.smartspace.SmartspaceAppWidgetProvider
import com.android.launcher3.R
import com.android.launcher3.util.Themes
import com.android.launcher3.widget.LauncherAppWidgetHostView

class LawnchairAppWidgetHostView @JvmOverloads constructor(
    context: Context,
    private var previewMode: Boolean = false,
) : LauncherAppWidgetHostView(context) {

    private var customView: ViewGroup? = null

    // Swipe support for the Slingshot combo widget: swipe left or right on the card to flip it.
    private var isComboWidget = false
    private var comboWidgetId = -1
    private var comboDownX = 0f
    private var comboDownY = 0f
    private var comboTracking = false
    private var comboSwiping = false
    private val comboTouchSlop by lazy { ViewConfiguration.get(context).scaledTouchSlop }

    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo) {
        isComboWidget = info.provider.packageName == context.packageName &&
            info.provider.className == SlingshotComboWidgetProvider::class.java.name
        comboWidgetId = appWidgetId
        inflateCustomView(info)
        super.setAppWidget(appWidgetId, info)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isComboWidget && customView == null) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    comboDownX = ev.x
                    comboDownY = ev.y
                    comboTracking = true
                    comboSwiping = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (comboTracking) {
                        val dx = ev.x - comboDownX
                        val dy = ev.y - comboDownY
                        if (kotlin.math.abs(dx) > comboTouchSlop * 2 && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f) {
                            comboSwiping = true
                            comboTracking = false
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    comboTracking = false
                    comboSwiping = false
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (comboSwiping && isComboWidget) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - comboDownX
                    if (comboWidgetId >= 0 && kotlin.math.abs(dx) > comboTouchSlop * 4) {
                        SlingshotComboWidgetProvider.flip(context, comboWidgetId, if (dx < 0) 1 else -1)
                    }
                    comboSwiping = false
                }
                MotionEvent.ACTION_CANCEL -> comboSwiping = false
            }
            return true
        }
        return super.onTouchEvent(ev)
    }

    fun disablePreviewMode() {
        previewMode = false
        inflateCustomView(appWidgetInfo)
    }

    private fun inflateCustomView(info: AppWidgetProviderInfo) {
        customView = inflateCustomView(context, info, previewMode)
        if (customView == null) {
            return
        }
        customView!!.setOnLongClickListener(this)
        removeAllViews()
        addView(customView, MATCH_PARENT, MATCH_PARENT)
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        if (customView != null) return
        super.updateAppWidget(remoteViews)
    }

    override fun getDefaultView(): View {
        if (customView != null) return getEmptyView()
        return super.getDefaultView()
    }

    override fun getErrorView(): View {
        if (customView != null) return getEmptyView()
        return super.getErrorView()
    }

    private fun getEmptyView(): View {
        return View(context)
    }

    companion object {

        private val customLayouts = mapOf(
            SmartspaceAppWidgetProvider.componentName to R.layout.smartspace_widget,
        )

        @JvmStatic
        fun inflateCustomView(context: Context, info: AppWidgetProviderInfo, previewMode: Boolean): ViewGroup? {
            val layoutId = customLayouts[info.provider] ?: return null

            val inflationContext = if (previewMode) Themes.createWidgetPreviewContext(context) else context
            return LayoutInflater.from(inflationContext)
                .inflate(layoutId, null, false) as ViewGroup
        }
    }
}
