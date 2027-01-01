/*
 * Copyright 2022, Lawnchair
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

package app.lawnchair

import android.Manifest
import android.animation.AnimatorSet
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.KeyguardManager
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Pair
import android.view.Display
import android.view.View
import android.view.ViewTreeObserver
import android.window.SplashScreen
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairApp.Companion.showQuickstepWarningIfNecessary
import app.lawnchair.compat.LawnchairQuickstepCompat
import app.lawnchair.data.AppDatabase
import app.lawnchair.data.wallpaper.service.WallpaperService
import app.lawnchair.gestures.EdgeSwipeTouchController
import app.lawnchair.gestures.GestureController
import app.lawnchair.gestures.SlingshotPinchTouchController
import app.lawnchair.gestures.SlingshotRotateTouchController
import app.lawnchair.gestures.VerticalSwipeTouchController
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.handlers.SleepGestureHandler
import app.lawnchair.gestures.ui.LawnchairShortcutActivity
import app.lawnchair.nexuslauncher.OverlayCallbackImpl
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.root.RootHelperManager
import app.lawnchair.root.RootNotAvailableException
import app.lawnchair.slingshot.perf.SlingshotPerf
import app.lawnchair.slingshot.settings.DarkSchedule
import app.lawnchair.slingshot.settings.FaceDown
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.theme.ThemeProvider
import app.lawnchair.ui.popup.LauncherOptionsPopup
import app.lawnchair.ui.popup.LawnchairShortcut
import app.lawnchair.util.getThemedIconPacksInstalled
import app.lawnchair.util.unsafeLazy
import app.lawnchair.views.LawnchairFloatingSurfaceView
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BaseActivity
import com.android.launcher3.BubbleTextView
import com.android.launcher3.GestureNavContract
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_ALL_APPS_PREDICTION
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT_PREDICTION
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_WIDGETS_PREDICTION
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.PredictedContainerInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.shortcuts.DeepShortcutView
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.statemanager.StateManager.StateHandler
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.uioverrides.states.AllAppsState
import com.android.launcher3.uioverrides.states.BackgroundAppState
import com.android.launcher3.uioverrides.states.OverviewState
import com.android.launcher3.util.ActivityOptionsWrapper
import com.android.launcher3.util.Executors
import com.android.launcher3.util.RunnableList
import com.android.launcher3.util.SystemUiController.UI_STATE_BASE_WINDOW
import com.android.launcher3.util.Themes
import com.android.launcher3.util.TouchController
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.OptionsPopupView
import com.android.launcher3.views.OptionsPopupView.OptionItem
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.RoundedCornerEnforcement
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.shared.system.QuickStepContract
import com.kieronquinn.app.smartspacer.sdk.client.SmartspacerClient
import com.patrykmichalik.opto.core.onEach
import dev.kdrag0n.monet.theme.ColorScheme
import java.util.stream.Stream
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class LawnchairLauncher : QuickstepLauncher() {
    private val defaultOverlay by unsafeLazy { OverlayCallbackImpl(this) }
    private val prefs by unsafeLazy { PreferenceManager.getInstance(this) }
    private val preferenceManager2 by unsafeLazy { PreferenceManager2.getInstance(this) }
    private val insetsController: WindowInsetsControllerCompat by lazy {
        val window = launcher.window
            ?: throw Exception("WindowInsetsControllerCompat not available.")
        WindowInsetsControllerCompat(window, rootView)
    }
    private val themeProvider by unsafeLazy { ThemeProvider.INSTANCE.get(this) }
    private var proximityRegistered = false
    private var faceDownTriggered = false
    private var smallWinsThemeJob: Job? = null
    private val messageBadgeListener = app.lawnchair.slingshot.integrations.messages.MessageStoreListener {
        app.lawnchair.slingshot.home.SlingshotHomeBadge.refresh(this)
    }

    /** 2.0.13: hide both system bars on the home screen only while Ultra immersive is on. */
    private fun applySmallWinsBars() {
        val immersive = SmallWinsSettings.ultraImmersive(this) &&
            stateManager.currentStableState == LauncherState.NORMAL &&
            hasWindowFocus()
        with(insetsController) {
            if (immersive) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
        val pureBlack = SmallWinsSettings.pureBlackActive(this)
        window?.decorView?.setBackgroundColor(if (pureBlack) Color.BLACK else Color.TRANSPARENT)
    }

    private val smallWinsStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionComplete(finalState: LauncherState) {
            applySmallWinsBars()
        }
    }

    /** 2.0.13: face-down screen off. Uses the proximity sensor; no permission is needed. */
    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val sensor = event?.sensor ?: return
            val near = FaceDown.isNear(event.values.firstOrNull() ?: 0f, sensor.maximumRange)
            if (!near) {
                faceDownTriggered = false
                return
            }
            if (faceDownTriggered) return
            val keyguard = getSystemService(KeyguardManager::class.java)
            if (stateManager.currentStableState != LauncherState.NORMAL || !hasWindowFocus()) return
            if (keyguard?.isKeyguardLocked == true) return
            faceDownTriggered = true
            lifecycleScope.launch {
                runCatching { SleepGestureHandler(this@LawnchairLauncher).onTrigger(this@LawnchairLauncher) }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private fun updateFaceDownListener() {
        val manager = getSystemService(SensorManager::class.java) ?: return
        val wanted = SmallWinsSettings.faceDownScreenOff(this) &&
            manager.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
        if (wanted && !proximityRegistered) {
            proximityRegistered = manager.registerListener(
                proximityListener,
                manager.getDefaultSensor(Sensor.TYPE_PROXIMITY),
                SensorManager.SENSOR_DELAY_NORMAL,
            )
        } else if (!wanted && proximityRegistered) {
            manager.unregisterListener(proximityListener)
            proximityRegistered = false
        }
    }

    /** Rechecks the dark theme time window and AMOLED surfaces when the launcher resumes. */
    private fun updateSmallWinsTheme() {
        val values = SmallWinsSettings.values(this)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        if (prefs.launcherTheme.get() == "system" && values.darkScheduleEnabled) {
            val wantDark = DarkSchedule.isDarkAt(DarkSchedule.nowMinute(), values)
            if (wantDark != night) {
                recreate()
                return
            }
        }
        applySmallWinsBars()
    }
    private val noStatusBarStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is OverviewState) {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {
            if (finalState !is OverviewState) {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    private val rememberPositionStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is AllAppsState) {
                mAppsView.activeRecyclerView.restoreScrollPosition()
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {}
    }
    private val statusBarClockListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            when (toState) {
                is BackgroundAppState,
                is OverviewState,
                is AllAppsState,
                -> {
                    LawnchairApp.instance.restoreClockInStatusBar()
                }

                else -> {
                    workspace.updateStatusbarClock()
                }
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {}
    }
    private val clearSearchStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionComplete(finalState: LauncherState) {
            if (finalState == LauncherState.NORMAL && mAppsView != null && mAppsView.isSearching) {
                mAppsView?.post {
                    mAppsView.reset(false, true)
                }
            }
        }
    }

    /** 2.0.15: the app drawer's view holders are inflated only when the drawer first opens. */
    private val preInflateDrawerListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is AllAppsState) {
                val start = SystemClock.uptimeMillis()
                mAppsView?.appsStore?.preInflateNow()
                SlingshotPerf.logTiming("drawer_preinflate", start)
            }
        }
    }

    /** Debug timing: from the drawer transition start to the first frame that shows it. */
    private val drawerPerfListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is AllAppsState) {
                SlingshotPerf.logOnNextDraw(dragLayer, "drawer_open", SystemClock.uptimeMillis())
            }
        }

        override fun onStateTransitionComplete(finalState: LauncherState) {}
    }

    private lateinit var colorScheme: ColorScheme
    private var hasBackGesture = false

    /**
     * Slingshot 2.0.2: the crash notification needs the notification permission on Android 13
     * and newer. Ask once so the notification that opens the crash text can show.
     */
    private fun askForCrashNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val prefs = getSharedPreferences("slingshot_crash_notify", MODE_PRIVATE)
            if (prefs.getBoolean("asked", false)) return
            prefs.edit().putBoolean("asked", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7301)
        } catch (t: Throwable) {
            Log.w("LawnchairLauncher", "Could not ask for the notification permission", t)
        }
    }

    val gestureController by unsafeLazy { GestureController(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        val perfCreateStart = SystemClock.uptimeMillis()
        SlingshotPerf.logProcessTiming("launcher_oncreate_start")
        layoutInflater.factory2 = LawnchairLayoutFactory(this)
        super.onCreate(savedInstanceState)
        SlingshotPerf.logTiming("launcher_super_oncreate", perfCreateStart)
        askForCrashNotificationPermissionOnce()

        prefs.launcherTheme.subscribeChanges(this, ::updateTheme)
        prefs.feedProvider.subscribeChanges(this, defaultOverlay::reconnect)
        launcher.stateManager.addStateListener(clearSearchStateListener)
        launcher.stateManager.addStateListener(preInflateDrawerListener)
        launcher.stateManager.addStateListener(drawerPerfListener)
        launcher.stateManager.addStateListener(smallWinsStateListener)
        app.lawnchair.slingshot.home.SlingshotHomeBadge.install(this)
        app.lawnchair.slingshot.integrations.messages.MessageStore.addListener(messageBadgeListener)

        if (prefs.autoLaunchRoot.get()) {
            lifecycleScope.launch {
                try {
                    RootHelperManager.INSTANCE.get(this@LawnchairLauncher)
                } catch (_: RootNotAvailableException) {
                }
            }
        }

        preferenceManager2.showStatusBar.get().distinctUntilChanged().onEach {
            with(insetsController) {
                if (it) {
                    show(WindowInsetsCompat.Type.statusBars())
                } else {
                    hide(WindowInsetsCompat.Type.statusBars())
                }
            }
            with(launcher.stateManager) {
                if (it) {
                    removeStateListener(noStatusBarStateListener)
                } else {
                    addStateListener(noStatusBarStateListener)
                }
            }
        }.launchIn(scope = lifecycleScope)

        preferenceManager2.statusBarClock.get().distinctUntilChanged().onEach {
            with(launcher.stateManager) {
                if (it) {
                    addStateListener(statusBarClockListener)
                } else {
                    removeStateListener(statusBarClockListener)
                    // Make sure status bar clock is restored when the preference is toggled off
                    LawnchairApp.instance.restoreClockInStatusBar()
                }
            }
        }.launchIn(scope = lifecycleScope)
        preferenceManager2.rememberPosition.get().onEach {
            with(launcher.stateManager) {
                if (it) {
                    addStateListener(rememberPositionStateListener)
                } else {
                    removeStateListener(rememberPositionStateListener)
                }
            }
        }.launchIn(scope = lifecycleScope)

        prefs.overrideWindowCornerRadius.subscribeValues(this) {
            QuickStepContract.sHasCustomCornerRadius = it
        }
        prefs.windowCornerRadius.subscribeValues(this) {
            QuickStepContract.sCustomCornerRadius = it.toFloat()
        }
        preferenceManager2.roundedWidgets.onEach(launchIn = lifecycleScope) {
            RoundedCornerEnforcement.sRoundedCornerEnabled = it
        }
        val isWorkspaceDarkText = Themes.getAttrBoolean(this, R.attr.isWorkspaceDarkText)
        preferenceManager2.darkStatusBar.onEach(launchIn = lifecycleScope) { darkStatusBar ->
            systemUiController?.updateUiState(UI_STATE_BASE_WINDOW, isWorkspaceDarkText || darkStatusBar)
        }
        preferenceManager2.backPressGestureHandler.onEach(launchIn = lifecycleScope) { handler ->
            hasBackGesture = handler !is GestureHandlerConfig.NoOp
        }

        lifecycleScope.launch {
            LauncherOptionsPopup.restoreMissingPopupOptions(launcher)
            LauncherOptionsPopup.migrateLegacyPreferences(launcher)
        }

        // Handle update from version 12 Alpha 4 to version 12 Alpha 5.
        if (
            prefs.themedIcons.get() &&
            packageManager.getThemedIconPacksInstalled(this).isEmpty()
        ) {
            prefs.themedIcons.set(newValue = false)
        }

        colorScheme = themeProvider.colorScheme

        showQuickstepWarningIfNecessary()

        val perfReloadStart = SystemClock.uptimeMillis()
        reloadIconsIfNeeded()
        SlingshotPerf.logTiming("launcher_reload_icons", perfReloadStart)

        val perfCheckpointStart = SystemClock.uptimeMillis()
        val appContext = applicationContext
        com.android.launcher3.util.Executors.ORDERED_BG_EXECUTOR.execute {
            AppDatabase.INSTANCE.get(appContext).checkpointSync()
            SlingshotPerf.logTiming("launcher_db_checkpoint_async", perfCheckpointStart)
        }
        SlingshotPerf.logTiming("launcher_oncreate", perfCreateStart)
        SlingshotPerf.logProcessTiming("launcher_oncreate_end")
    }

    /** Slingshot 2.0.34: send results for launchers started by home page Compose code. */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        app.lawnchair.slingshot.home.SlingshotActivityResults.dispatchActivityResult(
            this,
            requestCode,
            resultCode,
            data,
        )
        // Also let Launcher clear its pending request flag for Quickstep's proxy result path.
        super.onActivityResult(requestCode, resultCode, data)
    }

    /** Slingshot 2.0.34: send permission results for home page Compose code. */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        app.lawnchair.slingshot.home.SlingshotActivityResults.dispatchPermissionResult(
            this,
            requestCode,
            permissions,
            grantResults,
        )
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    override fun onNewIntent(intent: Intent?) {
        if (intent != null && intent.action == LawnchairShortcutActivity.START_ACTION) {
            val handlerString = intent.getStringExtra(LawnchairShortcutActivity.EXTRA_HANDLER)
            val config = handlerString?.let { GestureHandlerConfig.fromString(it) }
            if (config != null && config.isExternallyInvokable()) {
                gestureController.handle(config)
            }
        }

        super.onNewIntent(intent)
    }

    override fun collectStateHandlers(out: MutableList<StateHandler<LauncherState>>) {
        super.collectStateHandlers(out)
        out.add(SearchBarStateHandler(this))
    }

    override fun getAllAppsItemLongClickListener(): View.OnLongClickListener {
        return View.OnLongClickListener { view ->
            if (view is FolderIcon && view.mInfo.id != ItemInfo.NO_ID) {
                LawnchairShortcut.showAppDrawerFolderPopup(this, view)
            } else {
                super.getAllAppsItemLongClickListener().onLongClick(view)
            }
        }
    }

    override fun getSupportedShortcuts(container: Int): Stream<SystemShortcut.Factory<*>> {
        val all: List<SystemShortcut.Factory<*>> =
            super.getSupportedShortcuts(container).toList() + listOf<SystemShortcut.Factory<*>>(
                LawnchairShortcut.CUSTOMIZE,
                LawnchairShortcut.UNINSTALL,
                LawnchairShortcut.OPEN_IN_STORE,
                LawnchairShortcut.PAUSE_APPS,
                LawnchairShortcut.ADD_TO_ICON_GROUP,
                LawnchairShortcut.PLACEMENT,
                LawnchairShortcut.POPUP_WIDGET,
                LawnchairShortcut.FREE_RESIZE,
            )
        // Nova order for the app shortcut menu: App info, Edit, Uninstall, Remove.
        // Widgets are shown in their own row below by PopupContainerWithArrow.
        val order = listOf<SystemShortcut.Factory<*>>(
            SystemShortcut.APP_INFO,
            LawnchairShortcut.CUSTOMIZE,
            LawnchairShortcut.ADD_TO_ICON_GROUP,
            LawnchairShortcut.PLACEMENT,
            LawnchairShortcut.POPUP_WIDGET,
            LawnchairShortcut.FREE_RESIZE,
            LawnchairShortcut.UNINSTALL,
            SystemShortcut.REMOVE,
            LawnchairShortcut.PAUSE_APPS,
            LawnchairShortcut.OPEN_IN_STORE,
            SystemShortcut.WIDGETS,
            SystemShortcut.INSTALL,
        )
        return all.sortedBy { factory ->
            order.indexOfFirst { it === factory }.let { if (it < 0) order.size else it }
        }.stream()
    }

    fun updateTheme() {
        if (themeProvider.colorScheme != colorScheme) {
            recreate()
        } else {
            mWallpaperThemeManager.updateTheme()
        }
        updateSmallWinsTheme()
    }

    override fun onStateBack() {
        // Slingshot 2.0.36: a Compose home page (for example News Saved) can handle Back first.
        if (app.lawnchair.slingshot.home.SlingshotHomePages.dispatchBack()) return
        val searchInput = mAppsView?.searchUiManager?.editText
        val isSearching = mAppsView?.isSearching == true || searchInput?.hasFocus() == true
        if (isSearching) {
            mAppsView?.searchUiManager?.resetSearch()
            allAppsController.animateAllAppsToNoScale()
        } else {
            super.onStateBack()
        }
    }

    override fun createTouchControllers(): Array<TouchController> {
        val edgeSwipeController = EdgeSwipeTouchController(this, gestureController)
        val newsSwipeController = app.lawnchair.slingshot.news.SlingshotNewsSwipeTouchController(this)
        val pinchController = SlingshotPinchTouchController(this, gestureController)
        val rotateController = SlingshotRotateTouchController(this, gestureController)
        val verticalSwipeController = VerticalSwipeTouchController(this, gestureController)
        return arrayOf<TouchController>(
            edgeSwipeController,
            newsSwipeController,
            rotateController,
            pinchController,
            verticalSwipeController,
        ) + super.createTouchControllers()
    }

    override fun handleHomeTap() {
        gestureController.onHomePressed()
    }

    fun bindItems(items: List<ItemInfo>, forceAnimateIcons: Boolean) {
        // pE-TODO(QPR1): Note: null is modelWriter + bindItems override something
        val inflatedItems = items.map { i ->
            Pair.create(
                i,
                itemInflater?.inflateItem(
                    i,
                    null,
                ),
            )
        }.toList()
        bindInflatedItems(inflatedItems, if (forceAnimateIcons) AnimatorSet() else null)
    }

    override fun handleGestureContract(intent: Intent) {
        if (!LawnchairApp.isRecentsEnabled && prefs.enableGnc.get()) {
            val gnc = GestureNavContract.fromIntent(intent)
            if (gnc != null) {
                AbstractFloatingView.closeOpenViews(
                    this,
                    false,
                    AbstractFloatingView.TYPE_ICON_SURFACE,
                )
                LawnchairFloatingSurfaceView.show(this, gnc)
            }
        }
    }

    override fun onUiChangedWhileSleeping() {
        if (Utilities.ATLEAST_S) {
            super.onUiChangedWhileSleeping()
        }
    }

    override fun showDefaultOptions(x: Float, y: Float) {
        val showWallpaperCarousel = "+carousel" in preferenceManager2.launcherPopupOrder.firstCached()

        if (showWallpaperCarousel) {
            show<LawnchairLauncher>(
                this,
                getPopupTarget(x, y),
                OptionsPopupView.getOptions(this),
            )
        } else {
            super.showDefaultOptions(x, y)
        }
    }

    private fun <T> show(
        activityContext: ActivityContext?,
        targetRect: RectF,
        items: List<OptionItem>,
        shouldAddArrow: Boolean = false,
        width: Int = 0,
    ): OptionsPopupView<T>? where T : Context?, T : ActivityContext? {
        if (activityContext == null) return null

        val isEmpty = WallpaperService.INSTANCE.get(this).getTopWallpapers().isEmpty()
        val layout = if (isEmpty) R.layout.longpress_options_menu else R.layout.wallpaper_options_popup

        val popup = activityContext.layoutInflater.inflate(layout, activityContext.dragLayer, false) as OptionsPopupView<T>
        popup.setTargetRect(targetRect)
        popup.setShouldAddArrow(shouldAddArrow)

        for (item in items) {
            val deepLayout = if (isEmpty) R.layout.system_shortcut else R.layout.wallpaper_options_popup_item

            val view = popup.inflateAndAdd<DeepShortcutView>(deepLayout, popup)
            if (width > 0) view.layoutParams.width = width
            view.iconView.setBackgroundDrawable(item.icon)
            view.bubbleText.text = item.label
            view.setOnClickListener(popup)
            view.setOnLongClickListener(popup)
            popup.mItemMap[view] = item
        }

        popup.show()
        return popup
    }

    fun createAppWidgetHolder(): LauncherWidgetHolder {
        val holder = LauncherWidgetHolder.newInstance(this)
        holder.setAppWidgetRemovedCallback { appWidgetId ->
            workspace.removeWidget(appWidgetId)
        }
        return holder
    }

    override fun makeDefaultActivityOptions(splashScreenStyle: Int): ActivityOptionsWrapper {
        val callbacks = RunnableList()
        val options = if (Utilities.ATLEAST_Q) {
            LawnchairQuickstepCompat.activityOptionsCompat.makeCustomAnimation(
                this,
                0,
                0,
                Executors.MAIN_EXECUTOR.handler,
                null,
            ) {
                callbacks.executeAllAndDestroy()
            }
        } else {
            ActivityOptions.makeBasic()
        }
        if (Utilities.ATLEAST_T) {
            options.splashScreenStyle = splashScreenStyle
        }

        Utilities.allowBGLaunch(options)
        return ActivityOptionsWrapper(options, callbacks)
    }

    override fun getActivityLaunchOptions(v: View?, item: ItemInfo?): ActivityOptionsWrapper {
        return runCatching {
            super.getActivityLaunchOptions(v, item)
        }.getOrElse {
            getActivityLaunchOptionsDefault(v)
        }
    }

    private fun getActivityLaunchOptionsDefault(v: View?): ActivityOptionsWrapper {
        var left = 0
        var top = 0
        var width = v!!.measuredWidth
        var height = v.measuredHeight
        if (v is BubbleTextView) {
            // Launch from center of icon, not entire view
            val icon: Drawable? = v.icon
            if (icon != null) {
                val bounds = icon.bounds
                left = (width - bounds.width()) / 2
                top = v.paddingTop
                width = bounds.width()
                height = bounds.height()
            }
        }
        val options = Utilities.allowBGLaunch(
            ActivityOptions.makeClipRevealAnimation(
                v,
                left,
                top,
                width,
                height,
            ),
        )
        if (Utilities.ATLEAST_T) {
            options.splashScreenStyle = SplashScreen.SPLASH_SCREEN_STYLE_ICON
        }
        options.launchDisplayId = if (v.display != null) v.display.displayId else Display.DEFAULT_DISPLAY
        val callback = RunnableList()
        return ActivityOptionsWrapper(options, callback)
    }

    override fun onResume() {
        val perfResumeStart = SystemClock.uptimeMillis()
        SlingshotPerf.logSincePause("resume_since_pause")
        SlingshotPerf.logProcessTiming("resume_start")
        super.onResume()
        SlingshotPerf.logTiming("resume_super", perfResumeStart)
        restartIfPending()
        val perfBadgeStart = SystemClock.uptimeMillis()
        app.lawnchair.slingshot.home.SlingshotHomeBadge.refresh(this)
        SlingshotPerf.logTiming("resume_badge", perfBadgeStart)
        // 2.0.35: refresh the Messages home page after returning from Android settings so a
        // changed notification-access grant updates the page without a restart.
        if (app.lawnchair.slingshot.integrations.IntegrationPrefs.messagesEnabled(this)) {
            val perfMessagesStart = SystemClock.uptimeMillis()
            app.lawnchair.slingshot.integrations.messages.MessageStore.refresh(this)
            SlingshotPerf.logTiming("resume_messages", perfMessagesStart)
        }
        val perfToken = SlingshotPerf.onResumeStarted()
        smallWinsThemeJob?.cancel()
        smallWinsThemeJob = lifecycleScope.launch {
            while (true) {
                delay(30_000L)
                if (!isFinishing && !isDestroyed) updateSmallWinsTheme()
            }
        }

        dragLayer.viewTreeObserver.addOnDrawListener(
            object : ViewTreeObserver.OnDrawListener {
                private var handled = false

                override fun onDraw() {
                    if (handled) {
                        return
                    }
                    handled = true

                    dragLayer.post {
                        val perfPostStart = SystemClock.uptimeMillis()
                        dragLayer.viewTreeObserver.removeOnDrawListener(this)
                        // First frame after resume is the usable-home point for the timing log.
                        SlingshotPerf.onFirstDrawAfterResume(this@LawnchairLauncher, perfToken)
                        SlingshotPerf.logTiming("resume_to_draw", perfResumeStart)
                        SlingshotPerf.logProcessTiming("first_draw")
                        // Drop stuck All Apps RenderEffect on icons after returning home.
                        depthController.clearStuckBlurOnResumeIfHome()
                        // Work that can wait a frame runs here instead of blocking onResume.
                        refreshPredictionContainersFromModel()
                        updateFaceDownListener()
                        updateSmallWinsTheme()
                        SlingshotPerf.logTiming("resume_post_draw", perfPostStart)
                    }
                }
            },
        )
        SlingshotPerf.logTiming("resume_setup", perfResumeStart)
        SlingshotPerf.logProcessTiming("resume_end")
    }

    override fun onStateSetEnd(state: LauncherState) {
        super.onStateSetEnd(state)
        val perfPredictionsStart = SystemClock.uptimeMillis()
        refreshPredictionContainersFromModel()
        SlingshotPerf.logTiming("state_end_predictions", perfPredictionsStart)
        val perfBadgeStart = SystemClock.uptimeMillis()
        app.lawnchair.slingshot.home.SlingshotHomeBadge.refresh(this)
        SlingshotPerf.logTiming("state_end_badge", perfBadgeStart)
    }

    override fun onPause() {
        super.onPause()
        SlingshotPerf.onPause()
        smallWinsThemeJob?.cancel()
        smallWinsThemeJob = null
        // Restore both bars as soon as an app or a panel takes over.
        with(insetsController) { show(WindowInsetsCompat.Type.systemBars()) }
        val manager = getSystemService(SensorManager::class.java)
        if (proximityRegistered && manager != null) {
            manager.unregisterListener(proximityListener)
            proximityRegistered = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        app.lawnchair.slingshot.integrations.messages.MessageStore.removeListener(messageBadgeListener)
        // Only actually closes if required, safe to call if not enabled
        SmartspacerClient.close()
    }

    override fun getDefaultOverlay(): LauncherOverlayManager = defaultOverlay

    fun recreateIfNotScheduled() {
        if (sRestartFlags == 0) {
            recreate()
        }
    }

    private fun restartIfPending() {
        when {
            sRestartFlags and FLAG_RESTART != 0 -> lawnchairApp.restart(false)

            sRestartFlags and FLAG_RECREATE != 0 -> {
                sRestartFlags = 0
                recreate()
            }
        }
    }

    private fun refreshPredictionContainersFromModel() {
        LauncherAppState.getInstance(this).model.loadAsync { dataModel ->
            if (dataModel == null || isDestroyed) return@loadAsync

            val predictedContainers = synchronized(dataModel) {
                listOf(
                    dataModel.itemsIdMap[CONTAINER_ALL_APPS_PREDICTION] as? PredictedContainerInfo,
                    dataModel.itemsIdMap[CONTAINER_HOTSEAT_PREDICTION] as? PredictedContainerInfo,
                    dataModel.itemsIdMap[CONTAINER_WIDGETS_PREDICTION] as? PredictedContainerInfo,
                ).filterNotNull()
            }

            Executors.MAIN_EXECUTOR.execute {
                if (isDestroyed) return@execute
                predictedContainers.forEach(::bindPredictedContainerInfo)
            }
        }
    }

    /**
     * Reloads app icons if there is an active icon pack & [PreferenceManager2.alwaysReloadIcons] is enabled.
     */
    private fun reloadIconsIfNeeded() {
        if (
            preferenceManager2.alwaysReloadIcons.firstCached()
        ) {
            LauncherAppState.getInstance(this).model.reloadIfActive()
        }
    }

    companion object {
        private const val FLAG_RECREATE = 1 shl 0
        private const val FLAG_RESTART = 1 shl 1

        var sRestartFlags = 0

        val instance get() = LawnchairApp.launcher
    }
}

val Context.launcher: LawnchairLauncher
    get() = BaseActivity.fromContext(this)

val Context.launcherNullable: LawnchairLauncher? get() = try {
    launcher
} catch (_: IllegalArgumentException) {
    null
}
