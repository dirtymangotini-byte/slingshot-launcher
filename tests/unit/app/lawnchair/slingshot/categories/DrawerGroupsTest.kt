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
    fun `default groups use one model with Default first and no Personal tab`() {
        val groups = DrawerGroups.defaultGroups()
        assertEquals(DrawerGroups.ALL, groups.first().id)
        assertEquals(GroupKind.ALL_APPS, groups.first().kind)
        assertTrue(groups.none { it.id == DrawerGroups.PERSONAL })
        assertTrue(groups.any { it.id == DrawerGroups.WORK && it.kind == GroupKind.PROFILE })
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
        // 2.0.45: Personal becomes Default in its slot, other tabs keep their order,
        // folder groups follow, then missing default categories.
        assertEquals(
            listOf(
                DrawerGroups.ALL,
                DrawerGroups.WORK,
                AppCategories.COMMUNICATION,
                "user:mine",
                "tab:chat",
                AppCategories.MEDIA,
                "tab:games",
                AppCategories.GAMES,
            ),
            ids.take(8),
        )
        assertTrue(result.groups.none { it.id == DrawerGroups.PERSONAL })
        assertEquals(DrawerGroups.ALL, result.groups.first { it.id == "tab:games" }.parentId)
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
    fun `legacy personal tab merges into Default keeping tabs folders and apps`() {
        val folder = DrawerGroup(
            id = "folder:docs",
            name = "Docs",
            appKeys = listOf("app:a", "app:b"),
            style = AppGroupStyle.FOLDER,
            kind = GroupKind.CUSTOM,
            parentId = DrawerGroups.PERSONAL,
        )
        val groups = listOf(
            DrawerGroup(DrawerGroups.PERSONAL, appKeys = listOf("app:only"), kind = GroupKind.PROFILE),
            DrawerGroup(DrawerGroups.WORK, kind = GroupKind.PROFILE),
            DrawerGroup(DrawerGroups.ALL, appKeys = listOf("app:all"), kind = GroupKind.ALL_APPS),
            DrawerGroup(AppCategories.COMMUNICATION, kind = GroupKind.CATEGORY),
            DrawerGroup("tab:fun", "Fun", listOf("app:fun"), kind = GroupKind.CUSTOM),
            folder,
        )
        val migrated = DrawerGroups.migrateLegacyPersonal(groups)
        assertEquals(
            listOf(DrawerGroups.ALL, DrawerGroups.WORK, AppCategories.COMMUNICATION, "tab:fun"),
            migrated.filter { it.style == AppGroupStyle.TAB }.map { it.id },
        )
        assertTrue(migrated.none { it.id == DrawerGroups.PERSONAL })
        val all = migrated.first { it.id == DrawerGroups.ALL }
        assertEquals(GroupKind.ALL_APPS, all.kind)
        assertEquals(listOf("app:all", "app:only"), all.appKeys)
        val movedFolder = migrated.first { it.id == folder.id }
        assertEquals(DrawerGroups.ALL, movedFolder.parentId)
        assertEquals(listOf("app:a", "app:b"), movedFolder.appKeys)
        // Personal after All apps keeps Default at the front and only drops Personal.
        val allFirst = DrawerGroups.migrateLegacyPersonal(
            listOf(
                DrawerGroup(DrawerGroups.ALL, kind = GroupKind.ALL_APPS),
                DrawerGroup(DrawerGroups.WORK, kind = GroupKind.PROFILE),
                DrawerGroup(DrawerGroups.PERSONAL, appKeys = listOf("app:only"), kind = GroupKind.PROFILE),
            ),
        )
        assertEquals(listOf(DrawerGroups.ALL, DrawerGroups.WORK), allFirst.map { it.id })
        assertEquals(listOf("app:only"), allFirst.first().appKeys)
        // Running the migration again changes nothing.
        assertEquals(migrated, DrawerGroups.migrateLegacyPersonal(migrated))
    }

    @Test
    fun `stored legacy groups and old backups migrate Personal into Default`() {
        val legacyGroups = listOf(
            DrawerGroup(DrawerGroups.PERSONAL, kind = GroupKind.PROFILE),
            DrawerGroup(DrawerGroups.WORK, kind = GroupKind.PROFILE),
            DrawerGroup(DrawerGroups.ALL, kind = GroupKind.ALL_APPS),
            DrawerGroup(
                id = "folder:docs",
                name = "Docs",
                appKeys = listOf("app:a", "app:b"),
                style = AppGroupStyle.FOLDER,
                showInMainList = false,
                kind = GroupKind.CUSTOM,
                parentId = DrawerGroups.PERSONAL,
            ),
        )
        val decoded = DrawerGroups.decode(DrawerGroups.encode(legacyGroups))
        assertEquals(DrawerGroups.ALL, decoded.first().id)
        assertTrue(decoded.none { it.id == DrawerGroups.PERSONAL })
        val folder = decoded.first { it.id == "folder:docs" }
        assertEquals(DrawerGroups.ALL, folder.parentId)
        assertEquals(listOf("app:a", "app:b"), folder.appKeys)
        assertEquals(GroupKind.ALL_APPS, decoded.first { it.id == DrawerGroups.ALL }.kind)

        val encodedBackup = DrawerGroupsCodec.encode(
            DrawerGroupsCodec.Snapshot(groups = legacyGroups, hiddenDefaults = setOf(DrawerGroups.PERSONAL)),
        )
        val backup = DrawerGroupsCodec.decode(encodedBackup)!!
        assertEquals(DrawerGroups.ALL, backup.groups.first().id)
        assertTrue(backup.groups.none { it.id == DrawerGroups.PERSONAL })
        assertEquals(DrawerGroups.ALL, backup.groups.first { it.id == "folder:docs" }.parentId)
        assertFalse(DrawerGroups.PERSONAL in backup.hiddenDefaults)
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

    @Test
    fun `add a tab and add folders inside one tab only`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Work tools")
        val tab = groups.last()
        assertEquals("Work tools", tab.name)
        assertEquals(AppGroupStyle.TAB, tab.style)
        assertTrue(tab.id.startsWith("tab:"))
        groups = DrawerGroups.addFolder(groups, tab.id, "Daily")
        val folder = groups.last()
        assertEquals(tab.id, folder.parentId)
        assertEquals(AppGroupStyle.FOLDER, folder.style)
        assertEquals("Daily", folder.name)
        // A folder cannot be added outside a tab, and a folder cannot hold another folder.
        assertEquals(groups, DrawerGroups.addFolder(groups, "missing", "Bad"))
        assertEquals(groups, DrawerGroups.addFolder(groups, folder.id, "Nested"))
        assertEquals(listOf(folder.id), DrawerGroups.foldersInTab(groups, tab.id).map { it.id })
        assertFalse(DrawerGroups.tabGroups(groups, true).any { it.id == folder.id })
    }

    @Test
    fun `place an app in a tab then move it into a folder and back to the tab`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "New tab")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Folder")
        val folderId = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:a", tabId, null)
        assertEquals(AppPlacement(tabId, null), DrawerGroups.placementFor(groups, "app:a"))
        assertTrue("app:a" in groups.first { it.id == tabId }.appKeys)
        assertTrue("app:a" !in groups.first { it.id == folderId }.appKeys)
        // Move into the folder: the app leaves the tab direct list.
        groups = DrawerGroups.placeApp(groups, "app:a", tabId, folderId)
        assertEquals(AppPlacement(tabId, folderId), DrawerGroups.placementFor(groups, "app:a"))
        assertTrue("app:a" !in groups.first { it.id == tabId }.appKeys)
        assertTrue("app:a" in groups.first { it.id == folderId }.appKeys)
        // The folder must belong to the chosen tab.
        assertEquals(groups, DrawerGroups.placeApp(groups, "app:a", tabId, "missing"))
        // Move back to the tab.
        groups = DrawerGroups.placeApp(groups, "app:a", tabId, null)
        assertEquals(AppPlacement(tabId, null), DrawerGroups.placementFor(groups, "app:a"))
        assertTrue("app:a" in groups.first { it.id == tabId }.appKeys)
        assertTrue("app:a" !in groups.first { it.id == folderId }.appKeys)
    }

    @Test
    fun `moving a folder into another tab keeps its apps`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Tab one")
        val firstTab = groups.last().id
        groups = DrawerGroups.addTab(groups, "Tab two")
        val secondTab = groups.last().id
        groups = DrawerGroups.addFolder(groups, firstTab, "Folder")
        val folder = groups.last()
        groups = DrawerGroups.placeApp(groups, "app:a", firstTab, folder.id)
        groups = DrawerGroups.setParent(groups, folder.id, secondTab)
        assertEquals(secondTab, groups.first { it.id == folder.id }.parentId)
        assertEquals(listOf("app:a"), groups.first { it.id == folder.id }.appKeys)
        assertTrue(DrawerGroups.foldersInTab(groups, firstTab).isEmpty())
        assertEquals(listOf(folder.id), DrawerGroups.foldersInTab(groups, secondTab).map { it.id })
        // A folder cannot be a parent.
        assertEquals(groups, DrawerGroups.setParent(groups, folder.id, folder.id))
    }

    @Test
    fun `place an app into a custom folder inside a category tab`() {
        val base = DrawerGroups.defaultGroups()
        var groups = DrawerGroups.addFolder(base, AppCategories.SHOPPING, "Deals")
        val folder = groups.last()
        groups = DrawerGroups.placeApp(groups, "app:temu", AppCategories.SHOPPING, folder.id)
        assertEquals(AppPlacement(AppCategories.SHOPPING, folder.id), DrawerGroups.placementFor(groups, "app:temu"))
        assertTrue("app:temu" in groups.first { it.id == folder.id }.appKeys)
        // Choosing the category tab directly leaves the custom folder; the tab is automatic.
        groups = DrawerGroups.placeApp(groups, "app:temu", AppCategories.SHOPPING, null)
        assertEquals(null, DrawerGroups.placementFor(groups, "app:temu"))
        assertFalse("app:temu" in groups.first { it.id == folder.id }.appKeys)
    }

    @Test
    fun `folders reorder inside their tab with top bottom and drag`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Tools")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "One")
        val one = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Two")
        val two = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Three")
        val three = groups.last().id
        groups = DrawerGroups.moveFolderTop(groups, three)
        assertEquals(listOf(three, one, two), DrawerGroups.foldersInTab(groups, tabId).map { it.id })
        groups = DrawerGroups.moveFolderBottom(groups, three)
        assertEquals(listOf(one, two, three), DrawerGroups.foldersInTab(groups, tabId).map { it.id })
        groups = DrawerGroups.moveFolderTo(groups, three, one)
        assertEquals(listOf(three, one, two), DrawerGroups.foldersInTab(groups, tabId).map { it.id })
    }

    @Test
    fun `tabs reorder among tabs without moving folders out of their parent`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Alpha")
        val alpha = groups.last().id
        groups = DrawerGroups.addTab(groups, "Beta")
        val beta = groups.last().id
        groups = DrawerGroups.addFolder(groups, alpha, "Inside alpha")
        val folder = groups.last().id
        val before = DrawerGroups.tabGroups(groups, true).map { it.id }
        groups = DrawerGroups.moveTabTo(groups, beta, before.first())
        val tabs = DrawerGroups.tabGroups(groups, true).map { it.id }
        assertEquals(beta, tabs.first())
        assertEquals(listOf(folder), DrawerGroups.foldersInTab(groups, alpha).map { it.id })
        groups = DrawerGroups.moveTabBottom(groups, beta)
        assertEquals(beta, DrawerGroups.tabGroups(groups, true).last().id)
        groups = DrawerGroups.moveTabTop(groups, beta)
        assertEquals(beta, DrawerGroups.tabGroups(groups, true).first().id)
    }

    @Test
    fun `per app default flag keeps one hidden app in the default tab`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Hidden tab")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Hidden folder")
        val folderId = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:keep", tabId, folderId)
        groups = DrawerGroups.placeApp(groups, "app:hide", tabId, folderId)
        groups = DrawerGroups.setShowInMainList(groups, folderId, false)
        assertTrue("app:keep" in DrawerGroups.hiddenFromMainList(groups))
        assertTrue("app:hide" in DrawerGroups.hiddenFromMainList(groups))
        var flags = DrawerGroups.setAlsoShowInDefault(emptySet(), "app:keep", true)
        assertTrue(DrawerGroups.hiddenFromMainList(groups, flags).containsAll(listOf("app:hide")))
        assertFalse("app:keep" in DrawerGroups.hiddenFromMainList(groups, flags))
        flags = DrawerGroups.setAlsoShowInDefault(flags, "app:keep", false)
        assertTrue("app:keep" in DrawerGroups.hiddenFromMainList(groups, flags))
    }

    @Test
    fun `folder migration gives an orphan folder the first tab or a new Other tab`() {
        val folder = DrawerGroup("folder:old", "Old folder", listOf("app:a"), AppGroupStyle.FOLDER)
        val withTabs = DrawerGroups.normalize(
            listOf(
                DrawerGroup(DrawerGroups.ALL, kind = GroupKind.ALL_APPS),
                folder,
            ),
        )
        assertEquals(DrawerGroups.ALL, withTabs.first { it.id == folder.id }.parentId)
        assertEquals(listOf("app:a"), withTabs.first { it.id == folder.id }.appKeys)
        // No tab at all: add a new Other tab and put the folder there.
        val onlyFolder = DrawerGroups.normalize(listOf(folder))
        val other = onlyFolder.first { it.style == AppGroupStyle.TAB }
        assertEquals("Other", other.name)
        assertEquals(other.id, onlyFolder.first { it.id == folder.id }.parentId)
        assertEquals(listOf("app:a"), onlyFolder.first { it.id == folder.id }.appKeys)
        // Nested folders are flattened one level: the folder moves to the tab above its parent.
        val nested = DrawerGroups.normalize(
            listOf(
                DrawerGroup(DrawerGroups.ALL, kind = GroupKind.ALL_APPS),
                DrawerGroup("folder:parent", "Parent", style = AppGroupStyle.FOLDER, parentId = DrawerGroups.ALL),
                DrawerGroup("folder:child", "Child", style = AppGroupStyle.FOLDER, parentId = "folder:parent"),
            ),
        )
        assertEquals(DrawerGroups.ALL, nested.first { it.id == "folder:child" }.parentId)
    }

    @Test
    fun `deleting a tab keeps its folders and apps in another tab`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Temporary")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Kept folder")
        val folder = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:a", tabId, folder)
        groups = DrawerGroups.remove(groups, tabId)
        assertTrue(groups.none { it.id == tabId })
        val kept = groups.first { it.id == folder }
        assertEquals(DrawerGroups.ALL, kept.parentId)
        assertEquals(listOf("app:a"), kept.appKeys)
    }

    @Test
    fun `folder parent and per app flags survive encode and decode`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Coding")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Editors")
        val folderId = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:editor", tabId, folderId)
        groups = DrawerGroups.setShowInMainList(groups, folderId, false)
        val flags = DrawerGroups.setAlsoShowInDefault(emptySet(), "app:editor", true)
        val decoded = DrawerGroups.decode(DrawerGroups.encode(groups))
        assertEquals(groups, decoded)
        assertEquals(tabId, decoded.first { it.id == folderId }.parentId)
        assertFalse("app:editor" in DrawerGroups.hiddenFromMainList(decoded, flags))
        // Old 2.0.43 lines without a parent field still load and assign a parent tab.
        val old = "folder:old\t${java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("Old".toByteArray())}\tcustom\tfolder\t0\t"
        val oldDecoded = DrawerGroups.decode(old)
        val oldFolder = oldDecoded.first { it.id == "folder:old" }
        val otherTab = oldDecoded.first { it.style == AppGroupStyle.TAB && it.name == "Other" }
        assertEquals(otherTab.id, oldFolder.parentId)
    }

    @Test
    fun `placement health lists only default empty hidden flagged and missing apps`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Games")
        val gamesId = groups.last().id
        groups = DrawerGroups.addTab(groups, "Empty custom")
        val emptyId = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:a", gamesId, null)
        groups = DrawerGroups.placeApp(groups, "app:c", gamesId, null)
        groups = DrawerGroups.setShowInMainList(groups, gamesId, false)
        groups = DrawerGroups.setApp(groups, gamesId, "app:missing", true)
        val health = DrawerGroups.placementHealth(
            groups = groups,
            installedKeys = setOf("app:a", "app:b", "app:c"),
            alsoShow = setOf("app:a"),
            categoryOf = { AppCategories.OTHER },
        )
        assertEquals(listOf("app:b"), health.onlyDefault)
        assertTrue(emptyId in health.emptyTabs)
        assertEquals(listOf("app:c"), health.hiddenApps)
        assertEquals(listOf("app:a"), health.flaggedApps)
        assertEquals(listOf("app:missing"), health.missingKeys)
        assertTrue(groups.any { it.id == emptyId })
    }

    @Test
    fun `auto place sends a new app to a custom tab or folder and ignores missing rules`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Games")
        val tabId = groups.last().id
        groups = DrawerGroups.autoPlace(groups, "app:game", tabId)
        assertEquals(tabId, DrawerGroups.placementFor(groups, "app:game")?.tabId)
        groups = DrawerGroups.addFolder(groups, tabId, "Puzzles")
        val folderId = groups.last().id
        groups = DrawerGroups.autoPlace(groups, "app:puzzle", folderId)
        val placement = DrawerGroups.placementFor(groups, "app:puzzle")
        assertEquals(tabId, placement?.tabId)
        assertEquals(folderId, placement?.folderId)
        assertEquals(groups, DrawerGroups.autoPlace(groups, "app:x", "missing"))
    }

    @Test
    fun `import groups adds reusable nova tabs and folders`() {
        val base = DrawerGroups.defaultGroups()
        val imported = listOf(
            DrawerGroups.ImportedGroup("Games", false, listOf("app:game")),
            DrawerGroups.ImportedGroup("Puzzles", true, listOf("app:puzzle")),
        )
        val next = DrawerGroups.importGroups(base, imported)
        val gamesTab = next.first { it.kind == GroupKind.CUSTOM && it.style == AppGroupStyle.TAB && it.name == "Games" }
        val puzzles = next.first { it.kind == GroupKind.CUSTOM && it.style == AppGroupStyle.FOLDER && it.name == "Puzzles" }
        assertEquals(gamesTab.id, puzzles.parentId)
        assertEquals(gamesTab.id, DrawerGroups.placementFor(next, "app:game")?.tabId)
        assertEquals(gamesTab.id, DrawerGroups.placementFor(next, "app:puzzle")?.tabId)
        assertEquals(puzzles.id, DrawerGroups.placementFor(next, "app:puzzle")?.folderId)
        // Running the same import again reuses groups and produces the same layout.
        assertEquals(next, DrawerGroups.importGroups(next, imported))
    }

    @Test
    fun `readable drawer groups codec round trips layout flags rules and hidden defaults`() {
        var groups = DrawerGroups.addTab(DrawerGroups.defaultGroups(), "Coding")
        val tabId = groups.last().id
        groups = DrawerGroups.addFolder(groups, tabId, "Editors")
        val folderId = groups.last().id
        groups = DrawerGroups.placeApp(groups, "app:editor", tabId, folderId)
        val normalized = DrawerGroups.normalize(groups)
        val snapshot = DrawerGroupsCodec.Snapshot(
            groups = normalized,
            categoryOverrides = mapOf("app:editor" to AppCategories.TOOLS),
            sort = CategorySort.CUSTOM,
            alsoShowInDefault = setOf("app:editor"),
            autoPlaceEnabled = true,
            autoPlaceRules = mapOf(AppCategories.TOOLS to folderId),
            hiddenDefaults = setOf(AppCategories.FOOD),
        )
        val encoded = DrawerGroupsCodec.encode(snapshot)
        val decoded = DrawerGroupsCodec.decode(encoded)
        assertEquals(snapshot, decoded)
        assertEquals(normalized.size, DrawerGroupsCodec.groupCount(encoded))
        assertTrue(DrawerGroupsCodec.decode("not json") == null)
        assertTrue(DrawerGroupsCodec.decode("{\"version\":99,\"groups\":[]}") == null)
    }
}
