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
        assertTrue(pages.contains("workspace.addSlingshotPage(MESSAGES_SCREEN_ID, 0)"))
        assertTrue(pages.contains("workspace.addSlingshotPage(NEWS_SCREEN_ID, insert)"))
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
        // Both pages can be hidden and shown from their settings.
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotNewsSettings.kt").contains("SlingshotHomePages.setVisible(context, news = checked"))
        assertTrue(text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt").contains("SlingshotHomePages.setVisible(context, news = null, messages = checked)"))
    }

    @Test
    fun `dock search bar is shown by default with show hide and width settings`() {
        val prefs = text("lawnchair/src/app/lawnchair/preferences/PreferenceManager.kt")
        assertTrue(prefs.contains("val dockSearchBar = BoolPref(\"pref_dockSearchBar\", true"))
        assertTrue(prefs.contains("val dockSearchBarWidth = IntPref(\"pref_dockSearchBarWidth\", 100"))
        val hotseat = text("src/com/android/launcher3/Hotseat.java")
        assertTrue(hotseat.contains("getDockSearchBar().get()"))
        assertTrue(hotseat.contains("getDockSearchBarWidth().get()"))
        assertFalse(hotseat.contains("mQsb.setVisibility(\"bottom\".equals("))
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
    fun `settings rows always get an icon from the shared vector set`() {
        assertTrue(text("lawnchair/src/app/lawnchair/ui/preferences/components/NavigationActionPreference.kt").contains("iconResource ?: R.drawable.ic_about"))
        assertTrue(text("lawnchair/src/app/lawnchair/ui/preferences/components/controls/ClickablePreference.kt").contains("iconResource ?: R.drawable.ic_edit"))
        val messageSettings = text("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotMessageCentreSettings.kt")
        assertTrue(messageSettings.contains("PreferenceIcon(R.drawable.ic_message)"))
    }
}
