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
package app.lawnchair.slingshot.categories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerGroupsTest {

    @Test
    fun `default groups use one model for profiles all apps and categories`() {
        val groups = DrawerGroups.defaultGroups()
        assertEquals(DrawerGroups.PERSONAL, groups.first().id)
        assertEquals(GroupKind.PROFILE, groups.first().kind)
        assertTrue(groups.any { it.id == DrawerGroups.WORK && it.kind == GroupKind.PROFILE })
        assertTrue(groups.any { it.id == DrawerGroups.ALL && it.kind == GroupKind.ALL_APPS })
        assertTrue(groups.any { it.id == AppCategories.COMMUNICATION && it.kind == GroupKind.CATEGORY })
        assertTrue(groups.none { it.kind == GroupKind.CUSTOM })
    }

    @Test
    fun `add rename style main list and delete a custom group`() {
        var groups = DrawerGroups.defaultGroups()
        groups = DrawerGroups.add(groups, "  Shopping   list ")
        val custom = groups.last()
        assertEquals("Shopping list", custom.name)
        assertEquals(GroupKind.CUSTOM, custom.kind)
        assertEquals(AppGroupStyle.TAB, custom.style)
        assertTrue(custom.id.startsWith("tab:"))
        // Duplicate and blank names are ignored.
        assertEquals(groups, DrawerGroups.add(groups, "shopping list"))
        assertEquals(groups, DrawerGroups.add(groups, "   "))

        groups = DrawerGroups.setStyle(groups, custom.id, AppGroupStyle.FOLDER)
        assertEquals(AppGroupStyle.FOLDER, groups.last().style)
        groups = DrawerGroups.setShowInMainList(groups, custom.id, false)
        assertFalse(groups.last().showInMainList)
        groups = DrawerGroups.rename(groups, custom.id, "Weekend")
        assertEquals("Weekend", groups.last().name)
        groups = DrawerGroups.setApp(groups, custom.id, "app:a", true)
        groups = DrawerGroups.setApp(groups, custom.id, "app:b", true)
        assertEquals(listOf("app:a", "app:b"), groups.last().appKeys)
        groups = DrawerGroups.setApp(groups, custom.id, "app:a", false)
        assertEquals(listOf("app:b"), groups.last().appKeys)
        groups = DrawerGroups.remove(groups, custom.id)
        assertTrue(groups.none { it.id == custom.id })
    }

    @Test
    fun `locked default groups cannot be renamed or deleted`() {
        val groups = DrawerGroups.defaultGroups()
        assertTrue(DrawerGroups.isLocked(groups.first { it.id == DrawerGroups.ALL }))
        assertTrue(DrawerGroups.isLocked(groups.first { it.id == AppCategories.SHOPPING }))
        assertTrue(DrawerGroups.isLocked(groups.first { it.id == DrawerGroups.WORK }))
        assertEquals(groups, DrawerGroups.remove(groups, DrawerGroups.ALL))
        assertEquals(groups, DrawerGroups.rename(groups, DrawerGroups.ALL, "Everything"))
        assertEquals(groups, DrawerGroups.setStyle(groups, DrawerGroups.WORK, AppGroupStyle.FOLDER))
    }

    @Test
    fun `groups move to top bottom and drag place`() {
        val groups = DrawerGroups.defaultGroups().take(5)
        val ids = groups.map { it.id }
        val moved = DrawerGroups.moveToBottom(groups, ids[1])
        assertEquals(ids[1], moved.last().id)
        val top = DrawerGroups.moveToTop(moved, ids[3])
        assertEquals(ids[3], top.first().id)
        val drag = DrawerGroups.moveTo(top, ids[0], ids[4])
        assertEquals(
            top.indexOfFirst { it.id == ids[4] },
            drag.indexOfFirst { it.id == ids[0] },
        )
        assertEquals(DrawerGroups.moveToBottom(groups, ids.last()), DrawerGroups.move(groups, ids.last(), groups.lastIndex))
        assertEquals(groups, DrawerGroups.move(groups, "missing", 0))
    }

    @Test
    fun `apps inside a group move to top bottom and drag place`() {
        val keys = listOf("a", "b", "c", "d")
        assertEquals(listOf("d", "a", "b", "c"), DrawerGroups.moveKeyToTop(keys, "d"))
        assertEquals(listOf("a", "b", "d", "c"), DrawerGroups.moveKeyToBottom(keys, "c"))
        assertEquals(listOf("a", "d", "b", "c"), DrawerGroups.moveKeyTo(keys, "d", "b"))
        assertEquals(listOf("a", "c", "d", "b"), DrawerGroups.moveKeyTo(keys, "b", "d"))
        assertEquals(keys, DrawerGroups.moveKey(keys, "missing", 1))
    }

    @Test
    fun `legacy categories app groups and tab setup migrate without losing data`() {
        val tabs = listOf(
            DrawerTab("tab:chat", "Chat", setOf("app:wa", "app:tg"), AppGroupStyle.TAB, true),
            DrawerTab("tab:games", "Games folder", setOf("app:game"), AppGroupStyle.FOLDER, false),
        )
        val userCategories = listOf(UserCategory("user:mine", "Mine"))
        val overrides = mapOf(
            "app:wa" to "user:mine",
            "app:yt" to AppCategories.MEDIA,
        )
        val oldOrder = listOf(
            DrawerGroups.PERSONAL,
            DrawerGroups.WORK,
            DrawerGroups.ALL,
            AppCategories.COMMUNICATION,
            "user:mine",
            "tab:chat",
            AppCategories.MEDIA,
        )
        val result = DrawerGroups.migrateLegacy(
            oldOrder = oldOrder,
            fallbackCategoryOrder = AppCategories.BUILT_IN_ORDER,
            hasWork = true,
            oldTabs = tabs,
            oldOverrides = overrides,
            userCategories = userCategories,
            sort = CategorySort.RECENTLY_USED,
        )
        val ids = result.groups.map { it.id }
        // The old tab order is kept, folder groups follow, then missing default categories.
        assertEquals(
            listOf(
                DrawerGroups.PERSONAL,
                DrawerGroups.WORK,
                DrawerGroups.ALL,
                AppCategories.COMMUNICATION,
                "user:mine",
                "tab:chat",
                AppCategories.MEDIA,
                "tab:games",
            ),
            ids.take(8),
        )
        assertEquals(CategorySort.RECENTLY_USED, result.sort)
        // User category becomes a normal custom group with its old app membership.
        val mine = result.groups.first { it.id == "user:mine" }
        assertEquals("Mine", mine.name)
        assertEquals(GroupKind.CUSTOM, mine.kind)
        assertEquals(listOf("app:wa"), mine.appKeys)
        assertFalse("user:mine" in result.overrides.values)
        // Old category override for a built-in category is kept.
        assertEquals(AppCategories.MEDIA, result.overrides["app:yt"])
        // Custom tab and folder settings survive with style, main list and app keys.
        val chat = result.groups.first { it.id == "tab:chat" }
        assertEquals(AppGroupStyle.TAB, chat.style)
        assertTrue(chat.showInMainList)
        assertEquals(listOf("app:wa", "app:tg"), chat.appKeys)
        val folder = result.groups.first { it.id == "tab:games" }
        assertEquals(AppGroupStyle.FOLDER, folder.style)
        assertFalse(folder.showInMainList)
        assertEquals(listOf("app:game"), folder.appKeys)
        // Every built-in category is still present as a group.
        AppCategories.BUILT_IN_ORDER.forEach { category ->
            assertTrue("Missing category group $category", result.groups.any { it.id == category && it.kind == GroupKind.CATEGORY })
        }
    }

    @Test
    fun `unified groups survive encode and decode`() {
        var groups = DrawerGroups.defaultGroups()
        groups = DrawerGroups.add(groups, "Chat & calls")
        val id = groups.last().id
        groups = DrawerGroups.setApp(groups, id, "com.example.chat/.Main#0", true)
        groups = DrawerGroups.setApp(groups, id, "com.example.talk/.Main#0", true)
        groups = DrawerGroups.setStyle(groups, id, AppGroupStyle.FOLDER)
        groups = DrawerGroups.setShowInMainList(groups, id, false)
        val encoded = DrawerGroups.encode(groups)
        val decoded = DrawerGroups.decode(encoded)
        assertEquals(groups, decoded)
        assertEquals(DrawerGroups.defaultGroups(), DrawerGroups.decode(null))
        // Decoding fills missing new defaults without dropping saved custom groups.
        val partial = DrawerGroups.encode(DrawerGroups.add(emptyList(), "Only"))
        val filled = DrawerGroups.decode(partial)
        assertTrue(filled.any { it.name == "Only" })
        assertTrue(filled.any { it.id == DrawerGroups.WORK })
        assertTrue(filled.any { it.id == AppCategories.SHOPPING })
    }

    @Test
    fun `tab groups are only tab style while folders stay out of the tab row`() {
        var groups = DrawerGroups.defaultGroups()
        groups = DrawerGroups.add(groups, "Shop tab")
        val tabId = groups.last().id
        groups = DrawerGroups.add(groups, "Shop folder")
        val folderId = groups.last().id
        groups = DrawerGroups.setStyle(groups, folderId, AppGroupStyle.FOLDER)
        val tabs = DrawerGroups.tabGroups(groups, hasWork = true)
        assertTrue(tabs.any { it.id == tabId })
        assertFalse(tabs.any { it.id == folderId })
        assertFalse(DrawerGroups.tabGroups(groups, hasWork = false).any { it.id == DrawerGroups.WORK })
        assertTrue(DrawerGroups.folderGroups(groups).any { it.id == folderId })
        assertEquals("Shop tab", DrawerGroups.tabGroups(groups, hasWork = true).first { it.id == tabId }.name)
    }

    @Test
    fun `hidden from main list only hides apps from custom groups that turn it off`() {
        var groups = DrawerGroups.defaultGroups()
        groups = DrawerGroups.add(groups, "Hidden")
        val id = groups.last().id
        groups = DrawerGroups.setApp(groups, id, "app:hidden", true)
        groups = DrawerGroups.setShowInMainList(groups, id, false)
        assertTrue("app:hidden" in DrawerGroups.hiddenFromMainList(groups))
        assertTrue(id in DrawerGroups.hiddenIds(groups))
        groups = DrawerGroups.setShowInMainList(groups, id, true)
        assertTrue(DrawerGroups.hiddenFromMainList(groups).isEmpty())
    }
}
