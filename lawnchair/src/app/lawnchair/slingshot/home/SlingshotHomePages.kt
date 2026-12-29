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
package app.lawnchair.slingshot.home

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.extras.CentrePage
import app.lawnchair.slingshot.extras.ExtrasPrefs
import app.lawnchair.slingshot.extras.NowPanel
import app.lawnchair.slingshot.extras.StickerOverlayView
import app.lawnchair.slingshot.integrations.messages.MessageCentreScreen
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity
import app.lawnchair.slingshot.news.NewsPanel
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.news.SlingshotNewsActivity
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.Workspace

/**
 * Slingshot 2.0.22: News and the Message Centre are real extra pages in the normal home pager.
 * They sit in the Workspace screen order, so the page dots include them, normal swipes reach
 * them and edit mode can move them with the other pages. Each page keeps one Compose view for
 * its whole life, so scroll position and feed state survive moving between pages.
 *
 * Slingshot 2.0.27: News and Messages each have a side setting (left or right of the home
 * pages). Both can sit on the same side or on opposite sides. The default stays Messages on
 * the left and News on the right.
 */
object SlingshotHomePages {

    private const val PREFS = "slingshot_home_pages"
    private const val KEY_NEWS = "page_news"
    private const val KEY_MESSAGES = "page_messages"
    private const val KEY_MESSAGES_SHIFTED = "page_messages_shifted"
    private const val KEY_NEWS_ID = "page_news_id"
    private const val KEY_MESSAGES_ID = "page_messages_id"
    private const val KEY_NEWS_SIDE = "page_news_side"
    private const val KEY_MESSAGES_SIDE = "page_messages_side"
    private const val KEY_LEFT_COUNT = "page_left_count"

    const val SIDE_LEFT = "left"
    const val SIDE_RIGHT = "right"

    const val NEWS_SCREEN_ID = -701
    const val MESSAGES_SCREEN_ID = -702
    const val NOW_SCREEN_ID = -703
    private const val NEWS_TAG = "slingshot_news_page"
    private const val MESSAGES_TAG = "slingshot_messages_page"
    private const val NOW_TAG = "slingshot_now_page"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun newsVisible(context: Context): Boolean = prefs(context).getBoolean(KEY_NEWS, true)

    /** 2.0.29: the single Message centre switch also shows or hides the Messages page. */
    fun messagesVisible(context: Context): Boolean =
        app.lawnchair.slingshot.integrations.IntegrationPrefs.messagesEnabled(context)

    /** Side of the home pages for the News panel: left or right. Default is right. */
    fun newsSide(context: Context): String =
        normalizeSide(prefs(context).getString(KEY_NEWS_SIDE, null), SIDE_RIGHT)

    /** Side of the home pages for the Messages panel: left or right. Default is left. */
    fun messagesSide(context: Context): String =
        normalizeSide(prefs(context).getString(KEY_MESSAGES_SIDE, null), SIDE_LEFT)

    private fun normalizeSide(raw: String?, fallback: String): String =
        if (raw == SIDE_LEFT || raw == SIDE_RIGHT) raw else fallback

    fun setNewsSide(context: Context, side: String) {
        prefs(context).edit().putString(KEY_NEWS_SIDE, normalizeSide(side, SIDE_RIGHT)).apply()
        reinstall(context)
    }

    fun setMessagesSide(context: Context, side: String) {
        prefs(context).edit().putString(KEY_MESSAGES_SIDE, normalizeSide(side, SIDE_LEFT)).apply()
        reinstall(context)
    }

    fun setVisible(context: Context, news: Boolean?, messages: Boolean?, launcher: Launcher? = null) {
        val p = prefs(context)
        if (news != null) p.edit().putBoolean(KEY_NEWS, news).apply()
        if (messages != null) {
            // One switch for reading messages and showing the Messages page. This also
            // reinstalls the pages through onMessagesEnabledChanged.
            app.lawnchair.slingshot.integrations.IntegrationPrefs.setMessagesEnabled(context, messages)
        }
        val target = launcher ?: LawnchairLauncher.instance
        if (target != null) install(target.workspace, target, force = true)
    }

    /** Reinstalls pages after the Message centre switch changes in any settings screen. */
    fun onMessagesEnabledChanged(context: Context) {
        reinstall(context)
    }

    private fun reinstall(context: Context) {
        val target = LawnchairLauncher.instance ?: return
        install(target.workspace, target, force = true)
    }

    /** Adds, removes or moves the two pages after the model finishes binding and after a setting change. */
    @JvmStatic
    @JvmOverloads
    fun install(workspace: Workspace<*>?, launcher: Launcher, force: Boolean = false) {
        workspace ?: return
        val context: Context = launcher
        val p = prefs(context)
        val showMessages = messagesVisible(context)
        val showNews = newsVisible(context)
        val showNow = ExtrasPrefs.nowPage(context)
        val newsSide = newsSide(context)
        val messagesSide = messagesSide(context)

        // Pages on the left shift the stored default home page index. Keep the default on the
        // same home page when pages are added, removed or moved.
        val oldLeft = if (p.contains(KEY_LEFT_COUNT)) {
            p.getInt(KEY_LEFT_COUNT, 0)
        } else if (p.getBoolean(KEY_MESSAGES_SHIFTED, false)) {
            1
        } else {
            0
        }
        val homeDefault = (workspace.defaultPage - oldLeft).coerceAtLeast(0)

        if (force) {
            if (workspace.containsScreenId(MESSAGES_SCREEN_ID)) workspace.removeSlingshotPage(MESSAGES_SCREEN_ID)
            if (workspace.containsScreenId(NEWS_SCREEN_ID)) workspace.removeSlingshotPage(NEWS_SCREEN_ID)
            if (workspace.containsScreenId(NOW_SCREEN_ID)) workspace.removeSlingshotPage(NOW_SCREEN_ID)
        }

        var baseCount = 0
        val order = workspace.screenOrder
        for (i in 0 until order.size()) {
            val id = order.get(i)
            if (id == NEWS_SCREEN_ID || id == MESSAGES_SCREEN_ID || id == NOW_SCREEN_ID) continue
            if (id == Workspace.EXTRA_EMPTY_SCREEN_ID || id == Workspace.EXTRA_EMPTY_SCREEN_SECOND_ID) continue
            baseCount++
        }

        var leftCount = 0
        if (showNow) {
            if (addNowPage(workspace, launcher, leftCount)) leftCount++
        }
        if (showMessages && messagesSide == SIDE_LEFT) {
            if (addMessagesPage(workspace, launcher, leftCount)) leftCount++
        }
        if (showNews && newsSide == SIDE_LEFT) {
            if (addNewsPage(workspace, launcher, leftCount)) leftCount++
        }
        var rightIndex = leftCount + baseCount
        if (showMessages && messagesSide == SIDE_RIGHT) {
            if (addMessagesPage(workspace, launcher, rightIndex)) rightIndex++
        }
        if (showNews && newsSide == SIDE_RIGHT) {
            if (addNewsPage(workspace, launcher, rightIndex)) rightIndex++
        }

        p.edit().putInt(KEY_LEFT_COUNT, leftCount).apply()
        val maxPage = (workspace.pageCount - 1).coerceAtLeast(0)
        var targetDefault = (homeDefault + leftCount).coerceAtMost(maxPage)
        // Slingshot 2.0.33 centre page: an extra page or the app drawer/search can be the centre.
        val centre = CentrePage.normalise(ExtrasPrefs.centrePage(context))
        val centreScreenId = when (centre) {
            CentrePage.APP_DRAWER, CentrePage.SEARCH -> null
            CentrePage.HOME -> null
            else -> centre.toLongOrNull()?.toInt()
        }
        if (centreScreenId != null) {
            val index = workspace.getPageIndexForScreenId(centreScreenId)
            if (index >= 0) targetDefault = index
        }
        if (workspace.defaultPage != targetDefault) {
            workspace.setDefaultPage(targetDefault)
        }
        if (force) {
            workspace.setCurrentPage(targetDefault)
            workspace.post {
                if (centre == CentrePage.APP_DRAWER || centre == CentrePage.SEARCH) {
                    if (launcher.isInState(LauncherState.NORMAL)) {
                        runCatching { launcher.stateManager.goToState(LauncherState.ALL_APPS) }
                    }
                } else if (launcher.isInState(LauncherState.ALL_APPS)) {
                    // 2.0.35: changing Centre page from Search or App drawer back to Home (or a
                    // page) closes the drawer instead of leaving the launcher stuck in it.
                    runCatching { launcher.stateManager.goToState(LauncherState.NORMAL) }
                }
            }
        }

        // Slingshot 2.0.33: draw saved image stickers over the home pages without taking touches.
        StickerOverlayView.install(workspace, context)
        // Keep the page indicator in step when pages are added or removed at run time.
        workspace.requestLayout()
    }

    private fun addMessagesPage(workspace: Workspace<*>, launcher: Launcher, index: Int): Boolean {
        if (workspace.containsScreenId(MESSAGES_SCREEN_ID)) return false
        val insert = index.coerceIn(0, workspace.screenOrder.size())
        val page = workspace.addSlingshotPage(MESSAGES_SCREEN_ID, insert)
        addComposePage(page, launcher, MESSAGES_TAG) {
            MessageCentreScreen(onClose = null, showPrivacy = false)
        }
        return true
    }

    private fun addNowPage(workspace: Workspace<*>, launcher: Launcher, index: Int): Boolean {
        if (workspace.containsScreenId(NOW_SCREEN_ID)) return false
        val insert = index.coerceIn(0, workspace.screenOrder.size())
        val page = workspace.addSlingshotPage(NOW_SCREEN_ID, insert)
        addComposePage(page, launcher, NOW_TAG) {
            NowPanel(modifier = Modifier.fillMaxSize())
        }
        return true
    }

    private fun addNewsPage(workspace: Workspace<*>, launcher: Launcher, index: Int): Boolean {
        if (workspace.containsScreenId(NEWS_SCREEN_ID)) return false
        val insert = index.coerceIn(0, workspace.screenOrder.size())
        val page = workspace.addSlingshotPage(NEWS_SCREEN_ID, insert)
        addComposePage(page, launcher, NEWS_TAG) {
            NewsPanel(
                onClose = {},
                showClose = false,
                // Keep the last story card above the dock and the search bar on the home page.
                bottomContentPadding = 176.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return true
    }

    /**
     * True when a touch is on the News or Messages page of the home pager (not on the dock).
     * The launcher must not use vertical swipes on these pages: the page scrolls its own list.
     */
    @JvmStatic
    fun isOverlayPageTouch(launcher: Launcher?, ev: MotionEvent?): Boolean {
        launcher ?: return false
        ev ?: return false
        val workspace = launcher.workspace ?: return false
        val page = workspace.getPageAt(workspace.currentPage) as? CellLayout ?: return false
        val hasOverlay = page.findViewWithTag<View>(NEWS_TAG) != null ||
            page.findViewWithTag<View>(MESSAGES_TAG) != null
        if (!hasOverlay) return false
        val hotseat = launcher.hotseat
        if (hotseat != null && launcher.dragLayer.isEventOverView(hotseat, ev)) return false
        return launcher.dragLayer.isEventOverView(page, ev)
    }

    // Slingshot 2.0.29: window bounds of the horizontal News chip row while it is visible.
    // A touch that starts inside this row belongs to Compose (chips scroll sideways, list
    // scrolls up and down), so the home pager must not take the drag for a page swipe.
    @Volatile
    private var newsChipLeft: Float = 0f
    @Volatile
    private var newsChipTop: Float = 0f
    @Volatile
    private var newsChipRight: Float = 0f
    @Volatile
    private var newsChipBottom: Float = 0f
    @Volatile
    private var newsChipBoundsValid: Boolean = false

    fun setNewsChipBarBounds(left: Float, top: Float, right: Float, bottom: Float) {
        newsChipLeft = left
        newsChipTop = top
        newsChipRight = right
        newsChipBottom = bottom
        newsChipBoundsValid = right > left && bottom > top
    }

    fun clearNewsChipBarBounds() {
        newsChipBoundsValid = false
    }

    /** True when the touch starts on the News chip row on the current News page. */
    @JvmStatic
    fun isNewsChipBarTouch(launcher: Launcher?, ev: MotionEvent?): Boolean {
        launcher ?: return false
        ev ?: return false
        if (!newsChipBoundsValid) return false
        val workspace = launcher.workspace ?: return false
        val page = workspace.getPageAt(workspace.currentPage) as? CellLayout ?: return false
        if (page.findViewWithTag<View>(NEWS_TAG) == null) return false
        return isInsideChipBar(ev.rawX, ev.rawY, newsChipLeft, newsChipTop, newsChipRight, newsChipBottom)
    }

    /** Pure hit test for the chip row bounds. Used by the touch handling and its unit test. */
    fun isInsideChipBar(x: Float, y: Float, left: Float, top: Float, right: Float, bottom: Float): Boolean =
        right > left && bottom > top &&
            x >= left && x <= right && y >= top && y <= bottom

    private object PageLifecycle : Lifecycle() {
        override var currentState: State = State.RESUMED
        override fun addObserver(observer: LifecycleObserver) = Unit
        override fun removeObserver(observer: LifecycleObserver) = Unit
    }

    /** The launcher is not a ComponentActivity, so each page supplies a back dispatcher for Compose. */
    private object PageBackOwner : OnBackPressedDispatcherOwner {
        override val onBackPressedDispatcher = OnBackPressedDispatcher()
        override val lifecycle: Lifecycle = PageLifecycle
    }

    /**
     * Slingshot 2.0.36: sends system Back to the active Compose home page callback (for example
     * the News Saved view). Returns true when a page callback handled Back.
     */
    @JvmStatic
    fun dispatchBack(): Boolean {
        val dispatcher = PageBackOwner.onBackPressedDispatcher
        if (!dispatcher.hasEnabledCallbacks()) return false
        dispatcher.onBackPressed()
        return true
    }

    /**
     * Supplies the launcher's own activity result registry and back dispatcher to every Compose
     * home page. Without the registry owner, rememberLauncherForActivityResult throws while the
     * launcher installs its pages on start.
     */
    @androidx.compose.runtime.Composable
    fun SlingshotHomePageProviders(
        resultOwner: ActivityResultRegistryOwner,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        CompositionLocalProvider(
            LocalOnBackPressedDispatcherOwner provides PageBackOwner,
            LocalActivityResultRegistryOwner provides resultOwner,
            content = content,
        )
    }

    private fun addComposePage(
        page: CellLayout,
        launcher: Launcher,
        tag: String,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        if (page.findViewWithTag<ComposeView>(tag) != null) return
        val resultOwner = SlingshotActivityResults.ownerFor(launcher)
        val compose = ComposeView(page.context).apply {
            this.tag = tag
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        }
        // Keep the Compose page outside the shortcut container: that container only holds
        // ItemInfo-tagged icons and widgets. CellLayout measures and lays out this overlay.
        page.addView(
            compose,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        // 2.0.35: give each page its own recomposer. The launcher window is relaunched
        // during startup; a ComposeView that takes the window recomposer then stops
        // recomposing while its buttons still receive clicks. An own recomposer, running
        // while the page is attached, keeps every page live across launcher relaunches.
        var installed = false
        var pageRecomposer: Recomposer? = null
        val installContent = {
            if (!installed) {
                installed = true
                val recomposerContext = AndroidUiDispatcher.Main + SupervisorJob()
                val recomposer = Recomposer(recomposerContext)
                pageRecomposer = recomposer
                compose.setParentCompositionContext(recomposer)
                CoroutineScope(recomposerContext).launch {
                    recomposer.runRecomposeAndApplyChanges()
                }
                compose.setContent {
                    SlingshotHomePageProviders(resultOwner) {
                        LawnchairTheme {
                            content()
                        }
                    }
                }
            }
        }
        if (compose.isAttachedToWindow) {
            installContent()
        }
        compose.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                installContent()
            }

            override fun onViewDetachedFromWindow(view: View) {
                pageRecomposer?.cancel()
                pageRecomposer = null
            }
        })
    }

    /** Jump straight to the news page. Returns false when the page is not on the home screen. */
    @JvmStatic
    fun openNews(context: Context): Boolean {
        if (!NewsStore.isEnabled(context)) return false
        // 2.0.30: refresh the cache in the background while the page shows the cached stories.
        app.lawnchair.slingshot.news.NewsBackgroundRefresh.refreshNow(context)
        val launcher = context as? Launcher ?: LawnchairLauncher.instance ?: return false
        val ws = launcher.workspace
        val index = ws.getPageIndexForScreenId(NEWS_SCREEN_ID)
        if (index < 0) return false
        ws.snapToPage(index)
        return true
    }

    /** Jump straight to the message centre page. Returns false when the page is not shown. */
    @JvmStatic
    fun openMessages(context: Context): Boolean {
        val launcher = context as? Launcher ?: LawnchairLauncher.instance ?: return false
        val ws = launcher.workspace
        val index = ws.getPageIndexForScreenId(MESSAGES_SCREEN_ID)
        if (index < 0) return false
        ws.snapToPage(index)
        return true
    }
}
