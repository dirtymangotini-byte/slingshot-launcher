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

class NewsGestureTest {

    @Test
    fun `gesture defaults to the last page swipe and unknown keys fall back`() {
        assertEquals(NewsOpenGesture.LAST_PAGE_SWIPE, NewsOpenGesture.DEFAULT)
        assertEquals(NewsOpenGesture.LAST_PAGE_SWIPE, NewsOpenGesture.fromKey(null))
        assertEquals(NewsOpenGesture.LAST_PAGE_SWIPE, NewsOpenGesture.fromKey(""))
        assertEquals(NewsOpenGesture.LAST_PAGE_SWIPE, NewsOpenGesture.fromKey("made_up"))
        assertEquals(NewsOpenGesture.LEFT_EDGE_SWIPE, NewsOpenGesture.fromKey("left_edge_swipe"))
        assertEquals(NewsOpenGesture.FIRST_PAGE_SWIPE, NewsOpenGesture.fromKey("first_page_swipe"))
        assertEquals(NewsOpenGesture.DOUBLE_TAP_HOME, NewsOpenGesture.fromKey("double_tap_home"))
        assertEquals(NewsOpenGesture.LONG_PRESS_HOME, NewsOpenGesture.fromKey("long_press_home"))
        // Every choice has a unique saved key and covers all seven requested options.
        assertEquals(7, NewsOpenGesture.entries.size)
        assertEquals(7, NewsOpenGesture.entries.map { it.key }.toSet().size)
        assertTrue(NewsOpenGesture.isHomeSwipe(NewsOpenGesture.SWIPE_UP_HOME))
        assertTrue(NewsOpenGesture.isHomeSwipe(NewsOpenGesture.SWIPE_DOWN_HOME))
        assertFalse(NewsOpenGesture.isHomeSwipe(NewsOpenGesture.LAST_PAGE_SWIPE))
        assertFalse(NewsOpenGesture.isHomeSwipe(NewsOpenGesture.FIRST_PAGE_SWIPE))
        assertFalse(NewsOpenGesture.isHomeSwipe(null))
    }

    @Test
    fun `news store saves the opening gesture key and keeps old settings compatible`() {
        val store = File("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt").readText()
        assertTrue(store.contains("news_open_gesture"))
        assertTrue(store.contains("fun openGesture("))
        assertTrue(store.contains("fun setOpenGesture("))
        assertTrue(store.contains("NewsOpenGesture.fromKey"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        listOf(
            "slingshot_news_open_gesture",
            "slingshot_news_gesture_last_page",
            "slingshot_news_gesture_first_page",
            "slingshot_news_gesture_left_edge",
            "slingshot_news_gesture_swipe_up",
            "slingshot_news_gesture_swipe_down",
            "slingshot_news_gesture_double_tap",
            "slingshot_news_gesture_long_press",
        ).forEach { key -> assertTrue("Missing string $key", strings.contains("name=\"$key\"")) }
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotNewsSettings.kt").readText()
        assertTrue(settings.contains("NewsOpenGesture.entries"))
        assertTrue(settings.contains("NewsStore.setOpenGesture"))
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("R.string.slingshot_news_open_gesture"))
    }

    @Test
    fun `left swipe controller triggers on the first try and allows near-edge starts`() {
        val swipe = File("lawnchair/src/app/lawnchair/slingshot/news/SlingshotNewsSwipeTouchController.kt").readText()
        assertTrue(swipe.contains("NewsOpenGesture.LAST_PAGE_SWIPE"))
        assertTrue(swipe.contains("NewsOpenGesture.FIRST_PAGE_SWIPE"))
        assertTrue(swipe.contains("scaledTouchSlop"))
        assertTrue(swipe.contains("claimed = true"))
        assertTrue(swipe.contains("TRIGGER_DP = 44f"))
        // The old code dropped touches that started within the edge zone. That exclusion is gone.
        assertFalse(swipe.contains("edgePx"))
        assertFalse(swipe.contains("EDGE_DP"))
        assertTrue(swipe.contains("onLastPage()"))
        assertTrue(swipe.contains("onFirstPage()"))
        assertTrue(swipe.contains("inGestureDirection"))
        assertTrue(swipe.contains("workspace.currentPage == 0"))
    }

    @Test
    fun `left edge gesture is more forgiving and used only when chosen`() {
        val edge = File("lawnchair/src/app/lawnchair/gestures/EdgeSwipeTouchController.kt").readText()
        assertTrue(edge.contains("EDGE_WIDTH_DP = 40f"))
        assertTrue(edge.contains("TRIGGER_DISTANCE_DP = 36f"))
        assertTrue(edge.contains("NewsOpenGesture.LEFT_EDGE_SWIPE"))
        assertTrue(edge.contains("leftHasAction"))
        assertTrue(edge.contains("newsLeftEdgeEnabled()"))
        assertTrue(edge.contains("vertical > interceptSlop * 2f"))
    }

    @Test
    fun `empty home gestures open news only when selected`() {
        val touch = File("src/com/android/launcher3/touch/WorkspaceTouchListener.java").readText()
        assertTrue(touch.contains("SlingshotNewsGestures.shouldOpenOnDoubleTap"))
        assertTrue(touch.contains("SlingshotNewsGestures.shouldOpenOnLongPress"))
        assertTrue(touch.contains("SlingshotNewsGestures.open"))
        val vertical = File("lawnchair/src/app/lawnchair/gestures/VerticalSwipeTouchController.kt").readText()
        assertTrue(vertical.contains("NewsOpenGesture.isHomeSwipe"))
        assertTrue(vertical.contains("isTouchOnEmptyHome"))
        assertTrue(vertical.contains("SWIPE_UP_HOME"))
        assertTrue(vertical.contains("SWIPE_DOWN_HOME"))
        val workspace = File("src/com/android/launcher3/Workspace.java").readText()
        assertTrue(workspace.contains("isTouchOnAnyIcon"))
        val gestures = File("lawnchair/src/app/lawnchair/slingshot/news/SlingshotNewsGestures.kt").readText()
        assertTrue(gestures.contains("DOUBLE_TAP_HOME"))
        assertTrue(gestures.contains("LONG_PRESS_HOME"))
    }
}
