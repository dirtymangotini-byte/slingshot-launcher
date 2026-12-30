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

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePagesAndDockTest {

    private fun text(path: String) = File(path).readText()

    @Test
    fun `news and message centre are installed as normal workspace pager pages`() {
        val pages = text("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(pages.contains("workspace.addSlingshotPage(MESSAGES_SCREEN_ID, insert)"))
        assertTrue(pages.contains("workspace.addSlingshotPage(NEWS_SCREEN_ID, insert)"))
        // 2.0.27: News and Messages have a left or right side setting and share the side UI.
        assertTrue(pages.contains("fun newsSide("))
        assertTrue(pages.contains("fun messagesSide("))
        assertTrue(pages.contains("fun setNewsSide("))
        assertTrue(pages.contains("fun setMessagesSide("))
        assertTrue(pages.contains("SIDE_LEFT"))
        assertTrue(pages.contains("SIDE_RIGHT"))
        assertTrue(pages.contains("NewsPanel("))
        assertTrue(pages.contains("MessageCentreScreen("))
        assertTrue(pages.contains("ViewCompositionStrategy.DisposeOnDetachedFromWindow"))
        val workspace = text("src/com/android/launcher3/Workspace.java")
        assertTrue(workspace.contains("public CellLayout addSlingshotPage(int screenId, int insertIndex)"))
        assertTrue(workspace.contains("mPageIndicator.setMarkersCount(getChildCount() / getPanelCount())"))
        assertTrue(workspace.contains("public void removeSlingshotPage(int screenId)"))
        val launcher = text("src/com/android/launcher3/Launcher.java")
        assertTrue(launcher.contains("SlingshotHomePages.install(mWorkspace, this)"))
        // Gestures and shortcuts still jump straight to the page.
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/news/SlingshotNewsActivity.kt").contains("SlingshotHomePages.openNews(context)"))
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt").contains("SlingshotHomePages.openMessages(context)"))
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/home/MessageCentreShortcut.kt").contains("SlingshotHomePages.openMessages(context)"))
        // Both pages can be hidden, shown and placed from their settings with the same rows.
        val newsSettings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotNewsSettings.kt")
        val messagesSettings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt")
        assertTrue(newsSettings.contains("SlingshotHomePages.setVisible(context, news = checked"))
        assertTrue(messagesSettings.contains("SlingshotHomePages.setVisible(context, news = null, messages = checked)"))
        assertTrue(newsSettings.contains("HomePageSidePreference("))
        assertTrue(messagesSettings.contains("HomePageSidePreference("))
        val side = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotHomePageSide.kt")
        assertTrue(side.contains("R.string.slingshot_page_side"))
        assertTrue(side.contains("R.string.slingshot_page_side_left"))
        assertTrue(side.contains("R.string.slingshot_page_side_right"))
        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        assertTrue(strings.contains("name=\"slingshot_page_show_news\">Show News on the home screen"))
        // 2.0.29: one Message centre switch, no separate "Show Messages on the home screen" switch.
        assertFalse(messagesSettings.contains("slingshot_page_show_messages"))
        assertFalse(strings.contains("name=\"slingshot_page_show_messages\""))
        assertTrue(pages.contains("IntegrationPrefs.messagesEnabled(context)"))
    }

    @Test
    fun `the news and messages pages scroll themselves instead of the launcher gesture`() {
        val pages = text("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(pages.contains("fun isOverlayPageTouch("))
        val workspace = text("src/com/android/launcher3/Workspace.java")
        val vertical = text("lawnchair/src/app/lawnchair/gestures/VerticalSwipeTouchController.kt")
        assertTrue(vertical.contains("SlingshotHomePages.isOverlayPageTouch(launcher, ev)"))
        val allApps = text("src/com/android/launcher3/touch/AllAppsSwipeController.java")
        assertTrue(allApps.contains("SlingshotHomePages.isOverlayPageTouch(mLauncher, ev)"))
        // The opening gesture on normal home pages still works.
        assertTrue(vertical.contains("NewsOpenGesture.isHomeSwipe"))
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/news/SlingshotNewsSwipeTouchController.kt").contains("NewsOpenGesture.LAST_PAGE_SWIPE"))
        // 2.0.29: no swipe-up app drawer and no swipe-down notifications on those pages only.
        val portrait = text("quickstep/src/com/android/launcher3/uioverrides/touchcontrollers/PortraitStatesTouchController.java")
        assertTrue(portrait.contains("SlingshotHomePages.isOverlayPageTouch(mLauncher, ev)"))
        val statusBar = text("quickstep/src/com/android/launcher3/uioverrides/touchcontrollers/StatusBarTouchController.java")
        assertTrue(statusBar.contains("SlingshotHomePages.isOverlayPageTouch(launcher, ev)"))
        val touch = text("src/com/android/launcher3/touch/WorkspaceTouchListener.java")
        assertTrue(touch.contains("SlingshotHomePages.isOverlayPageTouch(mLauncher, ev)"))
        // 2.0.29: the News chip row owns touches that start on it.
        assertTrue(pages.contains("fun isNewsChipBarTouch("))
        assertTrue(pages.contains("fun isInsideChipBar("))
        assertTrue(workspace.contains("isNewsChipBarTouch(mLauncher, ev)"))
        assertTrue(workspace.contains("mOverlayDragLock = 3"))
        val panel = text("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        assertTrue(panel.contains("setNewsChipBarBounds("))
        // 2.0.40: the chip row is a sticky header, so the pills stay pinned while stories scroll.
        assertTrue(panel.contains("stickyHeader(key = \"chips\")"))
        val chipIndex = panel.indexOf("stickyHeader(key = \"chips\")")
        val headerIndex = panel.indexOf("item(key = \"topic_header\")")
        assertTrue("Chips must sit inside the story list before the topic header", chipIndex in 1 until headerIndex)
    }

    @Test
    fun `the old feed switch is gone and nothing reads the feed setting`() {
        val home = text("lawnchair/src/app/lawnchair/ui/preferences/destinations/HomeScreenPreferences.kt")
        assertFalse(home.contains("minus_one_enable"))
        assertFalse(home.contains("FeedPreference()"))
        assertFalse(home.contains("enableFeed"))
        val launcher = text("lawnchair/src/app/lawnchair/LawnchairLauncher.kt")
        assertFalse(launcher.contains("enableFeed"))
        val overlay = text("lawnchair/src/app/lawnchair/nexuslauncher/OverlayCallbackImpl.kt")
        assertFalse(overlay.contains("enableFeed"))
        val handler = text("lawnchair/src/app/lawnchair/gestures/handlers/OpenFeedGestureHandler.kt")
        assertFalse(handler.contains("enableFeed"))
        val search = text("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt")
        assertFalse(search.contains("R.string.minus_one_enable"))
        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        assertTrue(strings.contains("name=\"slingshot_area_integrations_desc\">News, Messages"))
    }

    @Test
    fun `home search bar position moves between top bottom and off with live reload`() {
        val prefs = text("lawnchair/src/app/lawnchair/preferences/PreferenceManager.kt")
        assertTrue(prefs.contains("val homeSearchBar = StringPref(\"pref_homeSearchBar\", \"bottom\", recreate)"))
        assertTrue(prefs.contains("val dockSearchBar = BoolPref(\"pref_dockSearchBar\", true, recreate)"))
        assertTrue(prefs.contains("val dockSearchBarWidth = IntPref(\"pref_dockSearchBarWidth\", 100"))
        val hotseat = text("src/com/android/launcher3/Hotseat.java")
        // Bottom shows the dock bar only when the dock switch is also on; top and off hide it.
        assertTrue(hotseat.contains("shouldShowDockSearchBar()"))
        assertTrue(hotseat.contains("\"bottom\".equals(prefs.getHomeSearchBar().get())"))
        assertTrue(hotseat.contains("prefs.getDockSearchBar().get()"))
        assertTrue(hotseat.contains("getDockSearchBarWidth().get()"))
        val workspace = text("src/com/android/launcher3/Workspace.java")
        // Top shows the workspace bar; bottom and off hide it.
        assertTrue(workspace.contains("\"top\".equals(PreferenceManager.getInstance(getContext()).getHomeSearchBar().get())"))
        val home = text("lawnchair/src/app/lawnchair/ui/preferences/destinations/HomeScreenPreferences.kt")
        assertTrue(home.contains("ListPreferenceEntry(\"bottom\")"))
        assertTrue(home.contains("R.string.slingshot_search_bar_bottom"))
        val settings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotDockSearchSettings.kt")
        assertTrue(settings.contains("prefs.dockSearchBar.getAdapter()"))
        assertTrue(settings.contains("prefs.dockSearchBarWidth.getAdapter()"))
        assertTrue(settings.contains("valueRange = 60..100"))
        // The universal search results include apps, contacts, settings, web and message centre.
        val algorithm = text("lawnchair/src/app/lawnchair/search/algorithms/LawnchairLocalSearchAlgorithm.kt")
        assertTrue(algorithm.contains("messageCentreResults(query)"))
        assertTrue(algorithm.contains("R.string.slingshot_dock_search_message_centre_title"))
    }

    @Test
    fun `choosing centre page Home closes the app drawer state`() {
        val pages = text("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(pages.contains("launcher.isInState(LauncherState.ALL_APPS)"))
        assertTrue(pages.contains("launcher.stateManager.goToState(LauncherState.NORMAL)"))
        val journey = text("scripts/ci-feature-journey.py")
        assertTrue(journey.contains("home after closing the drawer"))
    }

    @Test
    fun `news saved view has a clear way back to the news feed`() {
        val panel = text("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        // Saved is its own screen with a fixed back control, not a state of the feed list.
        assertTrue(panel.contains("SavedHeader("))
        assertTrue(panel.contains("onBack = exitSaved"))
        assertTrue(panel.contains("val exitSaved: () -> Unit = { savedMode = false }"))
        assertTrue(panel.contains("R.string.slingshot_news_back_to_news"))
        assertTrue(panel.contains("SavedEmpty(onBrowse = exitSaved, folderEmpty = false)"))
        assertTrue(panel.contains("R.string.slingshot_news_browse_news"))
        assertTrue(panel.contains("BackHandler { savedMode = false }"))
        // System Back reaches the home page Compose back dispatcher, and the launcher asks the
        // page first before it handles Back itself.
        val pages = text("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(pages.contains("fun dispatchBack(): Boolean"))
        assertTrue(pages.contains("if (!dispatcher.hasEnabledCallbacks()) return false"))
        assertTrue(pages.contains("dispatcher.onBackPressed()"))
        // Saved has its own list state, so leaving Saved keeps the feed at its chip row.
        assertTrue(panel.contains("val savedListState = rememberLazyListState()"))
        assertTrue(panel.contains("state = if (savedMode) savedListState else feedListState"))
        val launcher = text("lawnchair/src/app/lawnchair/LawnchairLauncher.kt")
        assertTrue(launcher.contains("if (app.lawnchair.slingshot.home.SlingshotHomePages.dispatchBack()) return"))
        // The Saved chip still toggles back to the feed, and chips are hidden in Saved.
        assertTrue(panel.contains("savedMode = !savedMode"))
        assertTrue(panel.contains("if (!savedMode) {"))
        // Saved handles the empty list before the feed loading or empty blocks, so a fresh
        // Saved view or a slow feed can never hide the way out.
        val savedEmpty = panel.indexOf("savedMode && items.isEmpty() ->")
        val loading = panel.indexOf("loading && items.isEmpty() && !savedMode ->")
        assertTrue("Saved empty branch must come before the feed loading branch", savedEmpty in 1 until loading)
        assertFalse(panel.contains("item(key = \"topic_header\") {\n                            val topic = if (savedMode)"))
        val strings = text("lawnchair/res/values/slingshot_strings.xml")
        assertTrue(strings.contains("name=\"slingshot_news_back_to_news\">Back to news</string>"))
        assertTrue(strings.contains("name=\"slingshot_news_saved_title\">Saved stories</string>"))
        assertTrue(strings.contains("name=\"slingshot_news_saved_empty_title\">No saved stories yet</string>"))
        assertTrue(strings.contains("name=\"slingshot_news_browse_news\">Browse news</string>"))
        val journey = text("scripts/ci-feature-journey.py")
        assertTrue(journey.contains("Back to news"))
        assertTrue(journey.contains("Saved stories"))
        assertTrue(journey.contains("news-saved-empty.png"))
        assertTrue(journey.contains("news-saved.png"))
        assertTrue(journey.contains("screencap"))
    }

    @Test
    fun `settings rows always get an icon from the shared vector set`() {
        assertTrue(text("lawnchair/src/app/lawnchair/ui/preferences/components/NavigationActionPreference.kt").contains("iconResource ?: R.drawable.ic_about"))
        assertTrue(text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/ClickablePreference.kt").contains("iconResource ?: R.drawable.ic_edit"))
        val messageSettings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt")
        assertTrue(messageSettings.contains("PreferenceIcon(R.drawable.ic_message)"))
    }
}
