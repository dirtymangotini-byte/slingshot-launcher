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
package app.lawnchair.slingshot.interactions

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerPullToCloseTest {

    private val distance = 200f

    @Test
    fun `small pull at the top does not close`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(100f, 150f, atTop = true))
        assertFalse(pull.onMove(100f, 250f, atTop = true))
        assertEquals(150f, pull.pullPx)
        pull.onUpOrCancel()
    }

    @Test
    fun `deliberate pull at the top closes during the drag before the finger lifts`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(100f, 180f, atTop = true))
        // Reaching the close distance returns true on this move, without an up event.
        assertTrue(pull.onMove(100f, 300f, atTop = true))
        // It only reports the close once for one gesture.
        assertFalse(pull.onMove(100f, 380f, atTop = true))
        pull.onUpOrCancel()
    }

    @Test
    fun `pull while the list is not at the top scrolls and does not close`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(100f, 300f, atTop = false))
        assertFalse(pull.onMove(100f, 500f, atTop = false))
        assertEquals(0f, pull.pullPx)
        pull.onUpOrCancel()
    }

    @Test
    fun `continuing to pull after the list reaches the top counts the pull`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        // The finger first scrolls the list back to the top.
        assertFalse(pull.onMove(100f, 250f, atTop = false))
        assertFalse(pull.onMove(100f, 400f, atTop = true))
        assertEquals(150f, pull.pullPx)
        assertTrue(pull.onMove(100f, 480f, atTop = true))
        pull.onUpOrCancel()
    }

    @Test
    fun `dragging up at the top does not close`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 400f)
        assertFalse(pull.onMove(100f, 200f, atTop = true))
        assertEquals(0f, pull.pullPx)
        pull.onUpOrCancel()
    }

    @Test
    fun `a sideways swipe at the top does not close`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(500f, 250f, atTop = true))
        assertEquals(0f, pull.pullPx)
        pull.onUpOrCancel()
    }

    @Test
    fun `a new gesture starts with an empty pull`() {
        val pull = DrawerPullToClose(distance)
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(100f, 250f, atTop = true))
        pull.onUpOrCancel()
        pull.onDown(100f, 100f)
        assertFalse(pull.onMove(100f, 150f, atTop = true))
        assertEquals(50f, pull.pullPx)
        pull.onUpOrCancel()
    }

    @Test
    fun `close distance stays above small pulls on real screens`() {
        assertTrue(DrawerPullToClose.distancePx(3f, 24) >= DrawerPullToClose.CLOSE_DISTANCE_DP * 3f)
        assertTrue(DrawerPullToClose.distancePx(3f, 24) >= 96f)
        assertEquals(96f, DrawerPullToClose.distancePx(1f, 24), 0.01f)
    }

    @Test
    fun `drawer list checks at top and closes during move with an accessibility action`() {
        val touch = File(
            "lawnchair/src/app/lawnchair/slingshot/interactions/SlingshotDrawerTouch.kt",
        ).readText()
        assertTrue(touch.contains("DrawerPullToClose.distancePx"))
        assertTrue(touch.contains("view.computeVerticalScrollOffset() <= 0"))
        assertTrue(touch.contains("pull.onMove(ev.x, ev.y"))
        assertTrue(touch.contains("closeDrawer(view.context)"))
        assertTrue(touch.contains("launcher.stateManager.goToState(LauncherState.NORMAL)"))
        assertTrue(touch.contains("TYPE_FOLDER"))
        assertTrue(touch.contains("RecyclerViewAccessibilityDelegate"))
        assertTrue(touch.contains("ACTION_DISMISS"))
        assertTrue(touch.contains("R.string.slingshot_drawer_close"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("slingshot_drawer_close"))
        assertTrue(strings.contains("Close app drawer"))
    }

    @Test
    fun `drawer folder app list uses the same pull to close`() {
        val folder = File("src/com/android/launcher3/folder/Folder.java").readText()
        assertTrue(folder.contains("mIsOpen && isInAppDrawer()"))
        assertTrue(folder.contains("isInDrawerFolderContent"))
        assertTrue(folder.contains("drawerPull().onMove(ev.getX(), ev.getY(), true)"))
        assertTrue(folder.contains("SlingshotDrawerTouch.closeDrawer(getContext())"))
    }
}
