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
package app.lawnchair.slingshot.news

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsScrollBackTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `workspace locks drag direction on the news and messages pages`() {
        val workspace = source("src/com/android/launcher3/Workspace.java")
        assertTrue(workspace.contains("handleOverlayPageTouch(ev)"))
        assertTrue(workspace.contains(".isOverlayPageTouch(mLauncher, ev)"))
        assertTrue(workspace.contains("mOverlayDragLock"))
        assertTrue(workspace.contains("resetTouchState();"))
        assertTrue(workspace.contains("dy > dx"))
        // Vertical drags return false so the page list keeps the touch; horizontal drags
        // fall through to the normal pager.
        val block = workspace.substring(workspace.indexOf("private boolean handleOverlayPageTouch"))
        assertTrue(block.contains("if (mOverlayDragLock == 2 || mOverlayDragLock == 3)"))
        assertTrue(block.contains("return true;"))
        assertTrue(block.contains("return false;"))
    }

    @Test
    fun `home touch listener skips long press and double tap on overlay pages`() {
        val touch = source("src/com/android/launcher3/touch/WorkspaceTouchListener.java")
        assertTrue(touch.contains("SlingshotHomePages.isOverlayPageTouch(mLauncher, ev)"))
        assertTrue(touch.contains("mOverlayPageTouch"))
        val block = touch.substring(touch.indexOf("mOverlayPageTouch = SlingshotHomePages"))
        assertTrue(block.contains("return false;"))
    }

    @Test
    fun `edge and news open gestures stay off the news page so swiping back pages home`() {
        val edge = source("lawnchair/src/app/lawnchair/gestures/EdgeSwipeTouchController.kt")
        assertTrue(edge.contains("SlingshotHomePages.isOverlayPageTouch(launcher, ev)"))
        val edgeBlock = edge.substring(edge.indexOf("private fun edgeAt"))
        assertTrue(edgeBlock.contains("return null"))
        val swipe = source("lawnchair/src/app/lawnchair/slingshot/news/SlingshotNewsSwipeTouchController.kt")
        assertTrue(swipe.contains("!SlingshotHomePages.isOverlayPageTouch(launcher, ev)"))
        // The opening gesture on normal home pages still works.
        assertTrue(swipe.contains("NewsOpenGesture.LAST_PAGE_SWIPE"))
        assertTrue(swipe.contains("NewsOpenGesture.FIRST_PAGE_SWIPE"))
        assertTrue(edge.contains("NewsOpenGesture.LEFT_EDGE_SWIPE"))
    }

    @Test
    fun `news panel has one header and ends above the dock`() {
        val panel = source("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        // One "News" title in the header; the list now only names the active source.
        val titleUses = Regex("R\\.string\\.slingshot_news_title").findAll(panel).count()
        // header and the active-source fallback label; the story list no longer prints "News"
        assertEquals(2, titleUses)
        assertFalse(panel.contains("headlineMedium"))
        val lead = panel.substring(panel.indexOf("private fun LeadStoryCard"), panel.indexOf("private fun SaveButton"))
        assertFalse(lead.contains("vertical = 10.dp"))
        assertTrue(panel.contains("bottomContentPadding: Dp = 24.dp"))
        assertTrue(panel.contains("navigationBarsPadding()"))
        assertTrue(panel.contains("bottom = bottomContentPadding"))
        assertTrue(panel.contains("verticalArrangement = Arrangement.spacedBy(10.dp)"))
        assertTrue(panel.contains("horizontal = 20.dp"))
        assertTrue(panel.contains("RoundedCornerShape(24.dp)"))
        assertTrue(panel.contains("RoundedCornerShape(18.dp)"))
        // 2.0.38: Search news has its own page; the panel itself only has the folder dialog
        // text field and no search box inline.
        assertFalse(panel.contains("slingshot_news_search_hint"))
        assertFalse(panel.contains("Icons.Rounded.Search"))
        assertTrue(panel.contains("NewsSearchScreen("))
        assertTrue(panel.contains("OutlinedTextField("))
        // Cards keep their tap action and the save action still has its own button.
        assertTrue(panel.contains(".clickable(onClick = onClick)"))
        assertTrue(panel.contains("SaveButton("))
        // The home page passes dock clearance so the last card is not behind the dock.
        val pages = source("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(pages.contains("bottomContentPadding = 176.dp"))
    }
}
