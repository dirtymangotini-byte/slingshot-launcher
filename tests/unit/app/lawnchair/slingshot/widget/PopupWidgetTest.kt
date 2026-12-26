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
package app.lawnchair.slingshot.widget

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupWidgetTest {

    private class FakeHost(
        private val id: Int = 321,
        private val bindOk: Boolean = true,
        private val view: Any? = Any(),
    ) : PopupWidgetHost {
        var allocated = 0
        var bound = 0
        var created = 0
        var released = 0
        var deleted = 0
        val releasedViews = ArrayList<Any>()
        val deletedIds = ArrayList<Int>()

        override fun allocateId(): Int {
            allocated++
            return id
        }

        override fun bind(id: Int): Boolean {
            bound++
            return bindOk
        }

        override fun createView(id: Int): Any? {
            created++
            return view
        }

        override fun releaseView(view: Any) {
            released++
            releasedViews.add(view)
        }

        override fun deleteId(id: Int) {
            deleted++
            deletedIds.add(id)
        }
    }

    @Test
    fun `popup open shows the live host view and close releases the view then the widget id`() {
        val fake = FakeHost()
        val session = PopupWidgetSession(fake)
        val view = session.open()
        assertNotNull(view)
        assertTrue(session.isOpen)
        assertEquals(321, session.activeId)
        assertEquals(1, fake.allocated)
        assertEquals(1, fake.bound)
        assertEquals(1, fake.created)
        assertEquals(0, fake.released)
        assertEquals(0, fake.deleted)

        session.close()
        assertFalse(session.isOpen)
        assertNull(session.activeView)
        assertEquals(1, fake.released)
        assertEquals(view, fake.releasedViews[0])
        assertEquals(listOf(321), fake.deletedIds)

        // Closing again does nothing, so nothing leaks and no id is deleted twice.
        session.close()
        assertEquals(1, fake.released)
        assertEquals(1, fake.deleted)
    }

    @Test
    fun `failed bind deletes the id and opens nothing`() {
        val fake = FakeHost(bindOk = false)
        val session = PopupWidgetSession(fake)
        assertNull(session.open())
        assertFalse(session.isOpen)
        assertEquals(0, fake.created)
        assertEquals(0, fake.released)
        assertEquals(listOf(321), fake.deletedIds)
        session.close()
        assertEquals(1, fake.deleted)
    }

    @Test
    fun `failed host view deletes the id and closes cleanly`() {
        val fake = FakeHost(view = null)
        val session = PopupWidgetSession(fake)
        assertNull(session.open())
        assertFalse(session.isOpen)
        assertEquals(listOf(321), fake.deletedIds)
        session.close()
        assertEquals(0, fake.released)
        assertEquals(1, fake.deleted)
    }

    @Test
    fun `no allocated id opens nothing and deletes nothing`() {
        val fake = FakeHost(id = -1)
        val session = PopupWidgetSession(fake)
        assertNull(session.open())
        assertFalse(session.isOpen)
        assertEquals(1, fake.allocated)
        assertEquals(0, fake.bound)
        assertEquals(0, fake.deleted)
    }

    @Test
    fun `popup widget rules refuse apps without a widget and widgets that need setup`() {
        assertTrue(PopupWidgetRules.canShowInPopup(hasWidget = true, needsSetup = false))
        assertFalse(PopupWidgetRules.canShowInPopup(hasWidget = false, needsSetup = false))
        assertFalse(PopupWidgetRules.canShowInPopup(hasWidget = true, needsSetup = true))
        assertTrue(PopupWidgetRules.providerIsReady(providerInstalled = true, appWidgetId = 12))
        assertFalse(PopupWidgetRules.providerIsReady(providerInstalled = false, appWidgetId = 12))
        assertFalse(PopupWidgetRules.providerIsReady(providerInstalled = true, appWidgetId = -1))
    }

    @Test
    fun `menu and settings strings use the plain words widget popup widget and stack`() {
        val text = File("lawnchair/res/values/slingshot_strings.xml").readText()
        fun value(name: String): String =
            text.substringAfter("name=\"$name\">").substringBefore("<")
        assertEquals("Popup widget", value("slingshot_popup_widget"))
        assertEquals("No widget for this app", value("slingshot_popup_widget_none"))
        assertTrue(value("slingshot_popup_widget_none_desc").contains("no home screen widget"))
        assertTrue(value("slingshot_popup_widget_desc").contains("popup"))
        assertTrue(value("slingshot_popup_widget_desc").contains("widget"))
        assertTrue(value("slingshot_stack_drag_out").contains("page"))
        assertTrue(value("slingshot_stack_drag_widget_title").contains("widget"))
        assertTrue(value("slingshot_stack_drag_widget_title").contains("stack"))
        assertTrue(value("slingshot_stack_drag_group_title").contains("stack"))
        // The long-press menu source adds the row and the settings search source lists it.
        val menu = File("lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt").readText()
        assertTrue(menu.contains("slingshot_popup_widget"))
        assertTrue(menu.contains("slingshot_popup_widget_none"))
        assertTrue(menu.contains("isEnabled(): Boolean = false"))
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("R.string.slingshot_popup_widget"))
        assertTrue(search.contains("R.string.slingshot_stack_drag_widget_title"))
        assertTrue(search.contains("R.string.slingshot_stack_drag_group_title"))
    }
}
