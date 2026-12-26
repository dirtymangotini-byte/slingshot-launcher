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
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.integrations.messages.MessageCentreScreen
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity
import app.lawnchair.slingshot.news.NewsPanel
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.news.SlingshotNewsActivity
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.Workspace
import com.android.launcher3.celllayout.CellLayoutLayoutParams

/**
 * Slingshot 2.0.22: News and the Message Centre are real extra pages in the normal home pager.
 * They sit in the Workspace screen order, so the page dots include them, normal swipes reach
 * them and edit mode can move them with the other pages. Each page keeps one Compose view for
 * its whole life, so scroll position and feed state survive moving between pages.
 */
object SlingshotHomePages {

    private const val PREFS = "slingshot_home_pages"
    private const val KEY_NEWS = "page_news"
    private const val KEY_MESSAGES = "page_messages"
    private const val KEY_MESSAGES_SHIFTED = "page_messages_shifted"
    private const val KEY_NEWS_ID = "page_news_id"
    private const val KEY_MESSAGES_ID = "page_messages_id"

    const val NEWS_SCREEN_ID = -701
    const val MESSAGES_SCREEN_ID = -702
    private const val NEWS_TAG = "slingshot_news_page"
    private const val MESSAGES_TAG = "slingshot_messages_page"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun newsVisible(context: Context): Boolean = prefs(context).getBoolean(KEY_NEWS, true)

    fun messagesVisible(context: Context): Boolean = prefs(context).getBoolean(KEY_MESSAGES, true)

    fun setVisible(context: Context, news: Boolean?, messages: Boolean?, launcher: Launcher? = null) {
        val p = prefs(context)
        if (news != null) p.edit().putBoolean(KEY_NEWS, news).apply()
        if (messages != null) p.edit().putBoolean(KEY_MESSAGES, messages).apply()
        val target = launcher ?: LawnchairLauncher.instance
        if (target != null) install(target.workspace, target, force = true)
    }

    /** Adds or removes the two pages after the model finishes binding and after a setting change. */
    @JvmStatic
    @JvmOverloads
    fun install(workspace: Workspace<*>?, launcher: Launcher, force: Boolean = false) {
        workspace ?: return
        val context = launcher
        val showMessages = messagesVisible(context)
        val showNews = newsVisible(context)
        val p = prefs(context)

        if (force) {
            if (!showMessages) workspace.removeSlingshotPage(MESSAGES_SCREEN_ID)
            if (!showNews) workspace.removeSlingshotPage(NEWS_SCREEN_ID)
        }

        if (showMessages && !workspace.containsScreenId(MESSAGES_SCREEN_ID)) {
            val shifted = p.getBoolean(KEY_MESSAGES_SHIFTED, false)
            val oldDefault = workspace.defaultPage
            val page = workspace.addSlingshotPage(MESSAGES_SCREEN_ID, 0)
            addComposePage(page, MESSAGES_TAG) {
                MessageCentreScreen(onClose = null, showPrivacy = false)
            }
            if (!shifted) {
                workspace.setDefaultPage(oldDefault + 1)
                p.edit().putBoolean(KEY_MESSAGES_SHIFTED, true).apply()
            }
        }

        if (showNews && !workspace.containsScreenId(NEWS_SCREEN_ID)) {
            val order = workspace.screenOrder
            var insert = order.size()
            while (insert > 0 && (order[insert - 1] == Workspace.EXTRA_EMPTY_SCREEN_ID ||
                    order[insert - 1] == Workspace.EXTRA_EMPTY_SCREEN_SECOND_ID)) {
                insert--
            }
            val page = workspace.addSlingshotPage(NEWS_SCREEN_ID, insert)
            addComposePage(page, NEWS_TAG) {
                NewsPanel(onClose = {}, showClose = false, modifier = Modifier.fillMaxSize())
            }
        }

        // Keep the page indicator in step when pages are added or removed at run time.
        workspace.requestLayout()
    }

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

    private fun addComposePage(page: CellLayout, tag: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        if (page.findViewWithTag<ComposeView>(tag) != null) return
        val compose = ComposeView(page.context).apply {
            this.tag = tag
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides PageBackOwner) {
                    LawnchairTheme {
                        content()
                    }
                }
            }
        }
        val lp = CellLayoutLayoutParams(
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        lp.cellX = 0
        lp.cellY = 0
        lp.cellHSpan = -1
        lp.cellVSpan = -1
        lp.canReorder = false
        if (!page.addViewToCellLayout(compose, 0, tag.hashCode(), lp, false)) {
            page.getShortcutsAndWidgets().addView(compose, lp)
        }
    }

    /** Jump straight to the news page. Returns false when the page is not on the home screen. */
    @JvmStatic
    fun openNews(context: Context): Boolean {
        if (!NewsStore.isEnabled(context)) return false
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
