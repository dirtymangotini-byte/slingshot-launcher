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

import app.lawnchair.slingshot.stack.StackPage
import app.lawnchair.slingshot.stack.StackPageKind
import app.lawnchair.slingshot.stack.StackPageState
import app.lawnchair.slingshot.stack.WidgetStackCodec
import app.lawnchair.slingshot.stack.WidgetStackDb
import app.lawnchair.slingshot.stack.WidgetStackRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconGroupTest {

    private fun app(name: String, label: String = name, state: Int = IconGroupAppState.READY) =
        IconGroupApp(component = "com.example.$name/.Main", label = label, state = state)

    @Test
    fun `grid size follows the cell size up to 3 by 3`() {
        // 1x1 shows a 2x2 grid.
        assertEquals(Pair(2, 2), IconGroupRules.gridDims(1, 1))
        assertEquals(4, IconGroupRules.capacity(1, 1))
        // Larger groups show more icons, up to 3x3 (9 icons).
        assertEquals(Pair(3, 2), IconGroupRules.gridDims(2, 1))
        assertEquals(Pair(2, 3), IconGroupRules.gridDims(1, 2))
        assertEquals(Pair(3, 3), IconGroupRules.gridDims(2, 2))
        assertEquals(Pair(3, 3), IconGroupRules.gridDims(4, 4))
        assertEquals(9, IconGroupRules.capacity(2, 2))
        // A chosen grid size wins when the size allows it.
        assertEquals(Pair(2, 2), IconGroupRules.gridDims(2, 2, IconGroupRules.GRID_2))
        assertEquals(Pair(3, 3), IconGroupRules.gridDims(2, 2, IconGroupRules.GRID_3))
        // 3x3 needs at least a 2x2 group.
        assertFalse(IconGroupRules.canUseGrid(1, 1, IconGroupRules.GRID_3))
        assertTrue(IconGroupRules.canUseGrid(2, 2, IconGroupRules.GRID_3))
        assertEquals(Pair(2, 2), IconGroupRules.gridDims(1, 1, IconGroupRules.GRID_3))
        // Unknown values fall back to Auto.
        assertEquals(IconGroupRules.AUTO_GRID, IconGroupRules.normalizeGridPreference(9))
    }

    @Test
    fun `extra apps go behind the more tile in order`() {
        val apps = (1..6).map { app("A$it", "App $it") }
        // 1x1: 4 slots. Show 3 apps and a "more" tile for the other 3.
        assertEquals(listOf("App 1", "App 2", "App 3"), IconGroupRules.visibleApps(apps, 4).map { it.label })
        assertTrue(IconGroupRules.hasMore(apps, 4))
        assertEquals(listOf("App 4", "App 5", "App 6"), IconGroupRules.moreApps(apps, 4).map { it.label })
        assertEquals(3, IconGroupRules.moreCount(apps, 4))
        // A 2x2 group has 9 slots, so all 6 apps fit and the more tile is hidden.
        assertFalse(IconGroupRules.hasMore(apps, 9))
        assertEquals(6, IconGroupRules.visibleApps(apps, 9).size)
        assertTrue(IconGroupRules.moreApps(apps, 9).isEmpty())
        // Exactly filling the slots hides the more tile.
        assertFalse(IconGroupRules.hasMore(apps.take(4), 4))
        assertEquals(4, IconGroupRules.visibleApps(apps.take(4), 4).size)
    }

    @Test
    fun `add remove and order rules`() {
        val one = app("one", "One")
        val two = app("two", "Two")
        val apps = listOf(one, two)
        assertTrue(IconGroupRules.canCreateGroup(apps))
        assertFalse(IconGroupRules.canCreateGroup(listOf(one)))
        assertFalse(IconGroupRules.canCreateGroup(listOf(one, one)))
        // Adding the same app twice keeps one entry.
        assertEquals(listOf(one, two), IconGroupRules.addApp(apps, one))
        val three = app("three", "Three")
        assertEquals(listOf(one, two, three), IconGroupRules.addApp(apps, three))
        // Remove by index and by component.
        assertEquals(listOf(one, three), IconGroupRules.removeApp(listOf(one, two, three), 1))
        assertEquals(listOf(one, three), IconGroupRules.removeAppByComponent(listOf(one, two, three), two.component))
        assertEquals(listOf(one, two), IconGroupRules.removeApp(apps, 9))
        // Move keeps the other apps in order.
        val four = app("four", "Four")
        val list = listOf(one, two, three, four)
        assertEquals(listOf("Three", "One", "Two", "Four"), IconGroupRules.moveApp(list, 2, 0).map { it.label })
        assertEquals(listOf("One", "Four", "Two", "Three"), IconGroupRules.moveApp(list, 3, 1).map { it.label })
        assertEquals(list, IconGroupRules.moveApp(list, 1, 1))
        assertEquals(list, IconGroupRules.moveApp(list, 9, 0))
        assertEquals(listOf("One", "Two", "Four", "Three"), IconGroupRules.moveApp(list, 2, 99).map { it.label })
        // Ungroup returns the apps in their stored order.
        assertEquals(list, IconGroupRules.ungroup(list))
    }

    @Test
    fun `persistence repository stores order add remove and ungroup`() {
        val storage = MemoryIconGroupStorage()
        val repo = IconGroupRepository(storage)
        val groupId = 21
        repo.saveApps(groupId, listOf(app("a", "A"), app("b", "B"), app("c", "C")))
        assertEquals(listOf("A", "B", "C"), repo.apps(groupId).map { it.label })

        repo.addApp(groupId, app("d", "D"))
        assertEquals(listOf("A", "B", "C", "D"), repo.apps(groupId).map { it.label })
        // Duplicate add is ignored.
        repo.addApp(groupId, app("d", "D"))
        assertEquals(4, repo.apps(groupId).size)

        repo.moveApp(groupId, 3, 1)
        assertEquals(listOf("A", "D", "B", "C"), repo.apps(groupId).map { it.label })

        repo.removeApp(groupId, 2)
        assertEquals(listOf("A", "D", "C"), repo.apps(groupId).map { it.label })

        // Re-opening the same storage keeps the apps (like a launcher restart).
        val reopened = IconGroupRepository(storage)
        assertEquals(listOf("A", "D", "C"), reopened.apps(groupId).map { it.label })
        assertEquals("com.example.a/.Main", reopened.apps(groupId)[0].component)

        // Ungroup returns every app in order and deletes the group.
        val ungrouped = repo.ungroup(groupId)
        assertEquals(listOf("A", "D", "C"), ungrouped.map { it.label })
        assertTrue(repo.apps(groupId).isEmpty())

        // Delete removes the group too.
        repo.saveApps(22, listOf(app("x"), app("y")))
        repo.delete(22)
        assertTrue(repo.apps(22).isEmpty())
    }

    @Test
    fun `backup codec round trip keeps groups apps and grid size`() {
        val groups = listOf(
            IconGroupBackup(
                groupId = 7,
                title = "Social",
                gridSize = IconGroupRules.GRID_2,
                apps = listOf(app("chat", "Chat"), app("mail", "Mail")),
            ),
            IconGroupBackup(
                groupId = 8,
                title = "Tools",
                gridSize = IconGroupRules.AUTO_GRID,
                apps = listOf(
                    app("calc", "Calculator"),
                    IconGroupApp("com.gone.app/.Main", "Gone app", IconGroupAppState.MISSING),
                ),
            ),
        )
        val json = IconGroupCodec.encode(groups)
        assertTrue(IconGroupCodec.isValid(json))
        val decoded = IconGroupCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(groups, decoded)
    }

    @Test
    fun `older backups without icon groups and bad json are handled`() {
        val empty = IconGroupCodec.encode(emptyList())
        assertEquals(emptyList<IconGroupBackup>(), IconGroupCodec.decode(empty))
        assertNull(IconGroupCodec.decode("not json"))
        assertNull(IconGroupCodec.decode(""))
        assertNull(IconGroupCodec.decode("""{"version":99,"groups":[]}"""))
        assertNull(IconGroupCodec.decode("""{"version":1}"""))
        assertFalse(IconGroupCodec.isValid("{}"))
        // Missing optional fields fall back to safe defaults instead of crashing.
        val sparse = IconGroupCodec.decode(
            """{"version":1,"groups":[{"groupId":3,"apps":[{"component":"p/.A","label":"A"},{"label":"Only label"}]}]}""",
        )
        assertEquals(1, sparse!!.size)
        assertEquals(3, sparse[0].groupId)
        assertEquals("", sparse[0].title)
        assertEquals(IconGroupRules.AUTO_GRID, sparse[0].gridSize)
        assertEquals(2, sparse[0].apps.size)
        assertEquals("A", sparse[0].apps[0].label)
        assertEquals("Only label", sparse[0].apps[1].label)
    }

    @Test
    fun `restore keeps a missing app as a labelled placeholder`() {
        val json = IconGroupCodec.encode(
            listOf(
                IconGroupBackup(
                    groupId = 9,
                    title = "Group",
                    gridSize = IconGroupRules.AUTO_GRID,
                    apps = listOf(app("here", "Here"), app("gone", "Gone app")),
                ),
            ),
        )
        val restored = IconGroupCodec.decode(json)!!.single().apps
        // "gone" is no longer installed. The group still loads and keeps the other apps.
        assertEquals(IconGroupAppStatus.READY, IconGroupRules.appStatus(restored[0], installed = true))
        assertEquals(IconGroupAppStatus.MISSING, IconGroupRules.appStatus(restored[1], installed = false))
        // The placeholder keeps the saved label so it has a clear name.
        assertEquals("Gone app", IconGroupRules.missingLabel(restored[1]))
        assertEquals("com.example.gone/.Main", IconGroupRules.missingLabel(IconGroupApp("com.example.gone/.Main", "")))
        assertEquals("App", IconGroupRules.missingLabel(IconGroupApp("", "")))
        // A group with a missing app still creates a group and keeps order.
        assertTrue(IconGroupRules.canCreateGroup(restored))
        assertEquals(listOf("Here", "Gone app"), restored.map { it.label })
    }

    @Test
    fun `stack with an icon group page keeps kind and group id`() {
        val widgetPage = StackPage(
            appWidgetId = 4,
            provider = "com.example.widget/.Provider",
            label = "Clock",
            state = StackPageState.READY,
        )
        val groupPage = StackPage(
            appWidgetId = -1,
            provider = "",
            label = "Icon group",
            state = StackPageState.READY,
            kind = StackPageKind.ICON_GROUP,
            groupId = 55,
        )
        // The group page is kept even with no widget provider.
        val pages = WidgetStackRules.normalize(listOf(widgetPage, groupPage))
        assertEquals(2, pages.size)
        assertTrue(pages[1].isIconGroup)
        assertEquals(55, pages[1].groupId)
        // Swipe paging and reorder work over the group page too.
        assertEquals(1, WidgetStackRules.advancePage(0, pages.size, 1))
        assertEquals(0, WidgetStackRules.advancePage(1, pages.size, 1))
        assertEquals(listOf(groupPage, widgetPage), WidgetStackRules.movePage(pages, 1, 0))
        assertEquals(listOf(widgetPage), WidgetStackRules.removePage(pages, 1))
        // Add and remove keep the group id.
        val added = WidgetStackRules.addPage(listOf(widgetPage), groupPage)
        assertEquals(55, added[1].groupId)

        // Backup codec keeps the page kind and group id.
        val json = WidgetStackCodec.encode(listOf(app.lawnchair.slingshot.stack.StackBackup(3, 1, pages)))
        val decoded = WidgetStackCodec.decode(json)!!.single()
        assertEquals(1, decoded.currentPage)
        assertEquals(StackPageKind.ICON_GROUP, decoded.pages[1].kind)
        assertEquals(55, decoded.pages[1].groupId)
        assertEquals(StackPageKind.WIDGET, decoded.pages[0].kind)
    }

    @Test
    fun `older stack backup pages default to widget pages`() {
        val decoded = WidgetStackCodec.decode(
            """{"version":1,"stacks":[{"stackId":3,"pages":[{"provider":"p","label":"L"}]}]}""",
        )
        assertEquals(1, decoded!!.size)
        val page = decoded[0].pages[0]
        assertEquals(StackPageKind.WIDGET, page.kind)
        assertEquals(-1, page.groupId)
        assertFalse(page.isIconGroup)
    }

    @Test
    fun `database schema statements cover the icon group tables`() {
        assertTrue(IconGroupDb.CREATE_GROUPS_SQL.contains("CREATE TABLE IF NOT EXISTS icon_groups"))
        assertTrue(IconGroupDb.CREATE_GROUPS_SQL.contains("title"))
        assertTrue(IconGroupDb.CREATE_GROUPS_SQL.contains("gridSize"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("CREATE TABLE IF NOT EXISTS icon_group_apps"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("groupId"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("rank"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("component"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("label"))
        assertTrue(IconGroupDb.CREATE_APPS_SQL.contains("state"))
        assertTrue(IconGroupDb.DROP_APPS_SQL.contains("DROP TABLE IF EXISTS icon_group_apps"))
        assertTrue(IconGroupDb.DROP_GROUPS_SQL.contains("DROP TABLE IF EXISTS icon_groups"))
        // The stack page table carries kind and groupId for icon group pages (schema 36).
        assertTrue(WidgetStackDb.CREATE_SQL.contains("kind"))
        assertTrue(WidgetStackDb.CREATE_SQL.contains("groupId"))
    }
}
