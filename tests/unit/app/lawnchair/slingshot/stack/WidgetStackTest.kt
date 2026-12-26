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
package app.lawnchair.slingshot.stack

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStackTest {

    private fun page(id: Int, label: String = "Widget $id") = StackPage(
        appWidgetId = id,
        provider = "com.example.widget/.Provider$id",
        label = label,
        state = StackPageState.READY,
    )

    @Test
    fun `page order wraps and clamps`() {
        assertEquals(0, WidgetStackRules.clampPage(-1, 3))
        assertEquals(2, WidgetStackRules.clampPage(9, 3))
        assertEquals(0, WidgetStackRules.clampPage(0, 0))
        assertEquals(1, WidgetStackRules.advancePage(0, 3, 1))
        assertEquals(0, WidgetStackRules.advancePage(2, 3, 1))
        assertEquals(2, WidgetStackRules.advancePage(0, 3, -1))
        assertEquals(0, WidgetStackRules.advancePage(1, 1, 5))
    }

    @Test
    fun `move page keeps the other pages in order`() {
        val pages = listOf(page(1), page(2), page(3))
        assertEquals(listOf(2, 3, 1), WidgetStackRules.movePage(pages, 0, 2).map { it.appWidgetId })
        assertEquals(listOf(2, 1, 3), WidgetStackRules.movePage(pages, 1, 0).map { it.appWidgetId })
        assertEquals(pages, WidgetStackRules.movePage(pages, 1, 1))
        assertEquals(pages, WidgetStackRules.movePage(pages, 9, 0))
        assertEquals(listOf(2, 3, 1), WidgetStackRules.movePage(pages, 0, 99).map { it.appWidgetId })
    }

    @Test
    fun `add and remove page`() {
        val pages = listOf(page(1), page(2))
        val added = WidgetStackRules.addPage(pages, page(3))
        assertEquals(listOf(1, 2, 3), added.map { it.appWidgetId })
        assertEquals(listOf(1, 3), WidgetStackRules.removePage(added, 1).map { it.appWidgetId })
        assertEquals(added, WidgetStackRules.removePage(added, 7))
        assertEquals(added, WidgetStackRules.removePage(added, -1))
    }

    @Test
    fun `normalize drops pages without provider or label`() {
        val pages = listOf(
            page(1),
            StackPage(appWidgetId = -1, provider = "", label = "", state = 0),
            StackPage(appWidgetId = -1, provider = "", label = "Missing app", state = 0),
        )
        assertEquals(listOf(1, -1), WidgetStackRules.normalize(pages).map { it.appWidgetId })
    }

    @Test
    fun `persistence repository stores order add and remove`() {
        val storage = MemoryWidgetStackStorage()
        val repo = WidgetStackRepository(storage)
        val stackId = 42
        repo.savePages(stackId, listOf(page(10), page(20), page(30)))
        assertEquals(listOf(10, 20, 30), repo.pages(stackId).map { it.appWidgetId })

        repo.addPage(stackId, page(40))
        assertEquals(listOf(10, 20, 30, 40), repo.pages(stackId).map { it.appWidgetId })

        repo.movePage(stackId, 3, 1)
        assertEquals(listOf(10, 40, 20, 30), repo.pages(stackId).map { it.appWidgetId })

        repo.removePage(stackId, 2)
        assertEquals(listOf(10, 40, 30), repo.pages(stackId).map { it.appWidgetId })

        // Re-opening the same storage keeps the pages (like a launcher restart).
        val reopened = WidgetStackRepository(storage)
        assertEquals(listOf(10, 40, 30), reopened.pages(stackId).map { it.appWidgetId })
        assertEquals("Widget 40", reopened.pages(stackId)[1].label)

        repo.delete(stackId)
        assertTrue(repo.pages(stackId).isEmpty())
    }

    @Test
    fun `backup codec round trip keeps stack layout ids and state`() {
        val stacks = listOf(
            StackBackup(
                stackId = 7,
                currentPage = 1,
                pages = listOf(
                    page(11, "Clock").copy(state = StackPageState.READY),
                    page(12, "Weather").copy(state = StackPageState.NEEDS_SETUP),
                    StackPage(-1, "com.gone.widget/.Prov", "Gone widget", StackPageState.NEEDS_BIND),
                ),
            ),
            StackBackup(8, 0, listOf(page(21), page(22))),
        )
        val json = WidgetStackCodec.encode(stacks)
        assertTrue(WidgetStackCodec.isValid(json))
        val decoded = WidgetStackCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(stacks, decoded)
    }

    @Test
    fun `older backup without stacks entry and bad json are handled`() {
        // A manifest-only check: an empty stack list still encodes as valid.
        val empty = WidgetStackCodec.encode(emptyList())
        assertEquals(emptyList<StackBackup>(), WidgetStackCodec.decode(empty))
        // Malformed or future data is rejected without throwing.
        assertNull(WidgetStackCodec.decode("not json"))
        assertNull(WidgetStackCodec.decode("""{"version":99,"stacks":[]}"""))
        assertNull(WidgetStackCodec.decode("""{"version":1}"""))
        assertFalse(WidgetStackCodec.isValid("{}"))
        // Missing optional fields fall back to safe defaults instead of crashing.
        val sparse = WidgetStackCodec.decode(
            """{"version":1,"stacks":[{"stackId":3,"pages":[{"provider":"p","label":"L"}]}]}""",
        )
        assertEquals(1, sparse!!.size)
        assertEquals(3, sparse[0].stackId)
        assertEquals(0, sparse[0].currentPage)
        assertEquals(-1, sparse[0].pages[0].appWidgetId)
        assertEquals("L", sparse[0].pages[0].label)
    }

    @Test
    fun `missing widget provider page becomes a placeholder page and keeps the rest`() {
        val pages = listOf(
            page(1, "Clock"),
            page(2, "Uninstalled widget"),
            page(3, "Weather"),
        )
        val statuses = pages.mapIndexed { index, p ->
            WidgetStackRules.pageStatus(p, providerInstalled = index != 1, providerHasConfigActivity = false)
        }
        assertEquals(
            listOf(StackPageStatus.READY, StackPageStatus.MISSING_PROVIDER, StackPageStatus.READY),
            statuses,
        )
        // The page still carries its label so the placeholder has a clear name, and paging skips
        // to the remaining pages.
        assertEquals("Uninstalled widget", pages[1].label)
        assertEquals(1, WidgetStackRules.advancePage(0, pages.size, 1))
        assertEquals(2, WidgetStackRules.advancePage(1, pages.size, 1))
        assertEquals(0, WidgetStackRules.advancePage(2, pages.size, 1))
    }

    @Test
    fun `restored page needs bind and never reports ready before binding`() {
        val restored = page(0).copy(
            appWidgetId = -1,
            state = StackPageState.NEEDS_BIND,
        )
        assertEquals(
            StackPageStatus.NEEDS_BIND,
            WidgetStackRules.pageStatus(restored, providerInstalled = true, providerHasConfigActivity = true),
        )
        val withConfig = restored.copy(state = StackPageState.NEEDS_SETUP, appWidgetId = 12)
        assertEquals(
            StackPageStatus.NEEDS_SETUP,
            WidgetStackRules.pageStatus(withConfig, true, true),
        )
        val ready = withConfig.copy(state = StackPageState.READY)
        assertEquals(StackPageStatus.READY, WidgetStackRules.pageStatus(ready, true, true))
        assertEquals(
            StackPageState.NEEDS_BIND,
            WidgetStackRules.clearState(StackPageState.NEEDS_SETUP or StackPageState.NEEDS_BIND, StackPageState.NEEDS_SETUP),
        )
        assertEquals(
            StackPageState.READY,
            WidgetStackRules.clearState(StackPageState.NEEDS_SETUP, StackPageState.NEEDS_SETUP),
        )
    }

    @Test
    fun `gesture rule gives horizontal and scrollable widget gestures to the widget`() {
        val slop = 24f
        // Horizontal drag always belongs to the widget.
        assertEquals(
            StackGestureDecision.IGNORE,
            WidgetStackRules.decideGesture(dx = 80f, dy = 10f, touchSlop = slop, startOnVerticalScrollable = false),
        )
        // Vertical drag on a vertically scrollable child belongs to the widget.
        assertEquals(
            StackGestureDecision.IGNORE,
            WidgetStackRules.decideGesture(dx = 2f, dy = 80f, touchSlop = slop, startOnVerticalScrollable = true),
        )
        // Small moves wait so taps and buttons still reach the widget.
        assertEquals(
            StackGestureDecision.WAIT,
            WidgetStackRules.decideGesture(dx = 2f, dy = 10f, touchSlop = slop, startOnVerticalScrollable = false),
        )
        // Diagonal but not clearly vertical waits.
        assertEquals(
            StackGestureDecision.WAIT,
            WidgetStackRules.decideGesture(dx = 50f, dy = 60f, touchSlop = slop, startOnVerticalScrollable = false),
        )
        // Clearly vertical on a normal chip pages the stack.
        assertEquals(
            StackGestureDecision.PAGE,
            WidgetStackRules.decideGesture(dx = 4f, dy = 80f, touchSlop = slop, startOnVerticalScrollable = false),
        )
        assertNotEquals(
            StackGestureDecision.PAGE,
            WidgetStackRules.decideGesture(dx = 30f, dy = 30f, touchSlop = slop, startOnVerticalScrollable = false),
        )
    }

    @Test
    fun `swipe release decides page change and direction`() {
        // Swipe up goes to the next page (+1).
        assertEquals(1, WidgetStackRules.pageDelta(dy = -200f, velocityY = 0f, minFlingVelocity = 100f))
        // Swipe down goes to the previous page (-1).
        assertEquals(-1, WidgetStackRules.pageDelta(dy = 200f, velocityY = 0f, minFlingVelocity = 100f))
        assertEquals(0, WidgetStackRules.pageDelta(dy = 0f, velocityY = 0f, minFlingVelocity = 100f))
        assertFalse(WidgetStackRules.shouldChangePage(dy = 5f, height = 500, velocityY = 0f, minFlingVelocity = 100f))

        assertTrue(WidgetStackRules.shouldChangePage(dy = -120f, height = 500, velocityY = 0f, minFlingVelocity = 100f))
        assertFalse(WidgetStackRules.shouldChangePage(dy = -30f, height = 500, velocityY = 0f, minFlingVelocity = 100f))
        // A fast short fling still changes the page.
        assertTrue(WidgetStackRules.shouldChangePage(dy = -30f, height = 500, velocityY = -400f, minFlingVelocity = 100f))
        assertFalse(WidgetStackRules.shouldChangePage(dy = -30f, height = 500, velocityY = -50f, minFlingVelocity = 100f))
    }

    @Test
    fun `drag a widget page into a stack keeps the order and the widget id`() {
        val pages = listOf(page(1), page(2))
        val inserted = WidgetStackRules.pageForWidget(55, "com.example.clock/.ClockWidget", "Clock")
        assertNotNull(inserted)
        assertEquals(55, inserted!!.appWidgetId)
        assertEquals(StackPageKind.WIDGET, inserted.kind)
        assertEquals(-1, inserted.groupId)
        val added = WidgetStackRules.addPage(pages, inserted)
        assertEquals(listOf(1, 2, 55), added.map { it.appWidgetId })
        // A bad widget id or blank provider never makes a page.
        assertNull(WidgetStackRules.pageForWidget(0, "com.example/.W", "Bad"))
        assertNull(WidgetStackRules.pageForWidget(9, "", "Bad"))
    }

    @Test
    fun `drag a widget page out removes only that page and keeps its widget id`() {
        val pages = listOf(page(1), page(55, "Clock"), page(2))
        val ejected = WidgetStackRules.ejectPage(pages, 1)
        assertNotNull(ejected)
        assertEquals(55, ejected!!.page.appWidgetId)
        assertEquals("Clock", ejected.page.label)
        assertEquals(listOf(1, 2), ejected.remaining.map { it.appWidgetId })
        // The page still owns its widget id, so it can become a normal widget again.
        assertTrue(ejected.page.appWidgetId > 0)
        assertNull(WidgetStackRules.ejectPage(pages, -1))
        assertNull(WidgetStackRules.ejectPage(pages, 3))
        // Moving the remaining pages still works after an eject.
        assertEquals(listOf(2, 1), WidgetStackRules.movePage(ejected.remaining, 0, 1).map { it.appWidgetId })
    }

    @Test
    fun `drag an icon group into a stack makes a group page with its group id`() {
        val pages = listOf(page(1), page(2))
        val groupPage = WidgetStackRules.pageForGroup(77, "Icon group")
        assertNotNull(groupPage)
        assertEquals(StackPageKind.ICON_GROUP, groupPage!!.kind)
        assertTrue(groupPage.isIconGroup)
        assertEquals(77, groupPage.groupId)
        assertEquals(-1, groupPage.appWidgetId)
        val added = WidgetStackRules.addPage(pages, groupPage)
        assertEquals(3, added.size)
        assertEquals(77, added[2].groupId)
        assertNull(WidgetStackRules.pageForGroup(0, "Bad"))
    }

    @Test
    fun `backup version 2 round trips a stack with a dragged widget and a group page`() {
        assertEquals(2, WidgetStackCodec.VERSION)
        val group = StackPage(
            appWidgetId = -1,
            provider = "",
            label = "Icon group",
            state = StackPageState.READY,
            kind = StackPageKind.ICON_GROUP,
            groupId = 77,
        )
        val stacks = listOf(StackBackup(9, 2, listOf(page(11, "Clock"), page(12, "Weather"), group)))
        val json = WidgetStackCodec.encode(stacks)
        assertTrue(json.contains("\"version\":2"))
        val decoded = WidgetStackCodec.decode(json)
        assertEquals(stacks, decoded)
        assertEquals(StackPageKind.ICON_GROUP, decoded!![0].pages[2].kind)
        assertEquals(77, decoded[0].pages[2].groupId)
        // Older version 1 backups still load.
        val old = """{"version":1,"stacks":[{"stackId":5,"pages":[{"appWidgetId":3,"provider":"p","label":"Old"}]}]}"""
        assertEquals(1, WidgetStackCodec.decode(old)!!.size)
    }

    @Test
    fun `database schema statements cover the stack table`() {
        assertTrue(WidgetStackDb.CREATE_SQL.contains("CREATE TABLE IF NOT EXISTS widget_stack_pages"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("stackId"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("rank"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("appWidgetId"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("provider"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("label"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("state"))
        assertTrue(WidgetStackDb.DROP_SQL.contains("DROP TABLE IF EXISTS widget_stack_pages"))
        // The stack table is unchanged. The launcher database is now 39 (free placement),
        // compatible with 38, and the older 38-to-37 downgrade entry is kept.
        val schema = File("res/raw/downgrade_schema.json").readText()
        assertTrue(schema.contains("\"version\" : 39"))
        assertTrue(schema.contains("\"downgrade_to_38\" : []"))
        assertTrue(schema.contains("\"downgrade_to_37\" : []"))
    }
}
