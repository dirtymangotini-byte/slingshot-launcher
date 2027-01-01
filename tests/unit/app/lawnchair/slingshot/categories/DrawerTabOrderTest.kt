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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerTabOrderTest {

    private val categories = listOf(AppCategories.COMMUNICATION, AppCategories.MEDIA, AppCategories.OTHER)

    @Test
    fun `default order puts Default first then work categories and group tabs`() {
        val order = DrawerTabOrder.defaultOrder(
            hasWork = true,
            categoryOrder = categories,
            groupTabIds = listOf("tab:chat"),
        )
        assertEquals(
            listOf(
                AppCategories.ALL,
                DrawerTabOrder.WORK,
                AppCategories.COMMUNICATION,
                AppCategories.MEDIA,
                AppCategories.OTHER,
                "tab:chat",
            ),
            order,
        )
        val noWork = DrawerTabOrder.defaultOrder(false, categories, emptyList())
        assertFalse(DrawerTabOrder.WORK in noWork)
        assertEquals(AppCategories.ALL, noWork.first())
        assertEquals(AppCategories.COMMUNICATION, noWork[1])
        assertFalse(DrawerTabOrder.PERSONAL in order)
        assertFalse(DrawerTabOrder.PERSONAL in noWork)
    }

    @Test
    fun `legacy order replaces Personal with Default and keeps the other tabs`() {
        val legacy = listOf(
            DrawerTabOrder.PERSONAL,
            DrawerTabOrder.WORK,
            AppCategories.ALL,
            AppCategories.COMMUNICATION,
            "tab:chat",
        )
        assertEquals(
            listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION, "tab:chat"),
            DrawerTabOrder.migrateLegacyOrder(legacy),
        )
        assertEquals(
            listOf(AppCategories.ALL, DrawerTabOrder.WORK),
            DrawerTabOrder.migrateLegacyOrder(listOf(AppCategories.ALL, DrawerTabOrder.WORK)),
        )
        assertEquals(emptyList<String>(), DrawerTabOrder.migrateLegacyOrder(emptyList()))
    }

    @Test
    fun `fresh tab list starts with Default and has no Personal tab`() {
        val tabs = DrawerGroups.tabGroups(DrawerGroups.defaultGroups(), hasWork = false)
        assertEquals(AppCategories.ALL, tabs.first().id)
        assertTrue(tabs.none { it.id == DrawerTabOrder.PERSONAL })
        assertFalse(tabs.any { it.id == DrawerTabOrder.WORK })
        assertTrue(tabs.any { it.id == AppCategories.COMMUNICATION })
        val workTabs = DrawerGroups.tabGroups(DrawerGroups.defaultGroups(), hasWork = true)
        assertEquals(AppCategories.ALL, workTabs.first().id)
        assertEquals(DrawerTabOrder.WORK, workTabs[1].id)
    }

    @Test
    fun `saved order is kept and missing tabs are added at the end`() {
        val available = DrawerTabOrder.defaultOrder(true, categories, listOf("tab:chat"))
        val stored = listOf("gone", "tab:chat", AppCategories.ALL, DrawerTabOrder.WORK, DrawerTabOrder.WORK)
        val merged = DrawerTabOrder.merge(stored, available)
        assertEquals("tab:chat", merged[0])
        assertEquals(AppCategories.ALL, merged[1])
        assertEquals(DrawerTabOrder.WORK, merged[2])
        assertFalse(DrawerTabOrder.PERSONAL in merged)
        assertEquals(available.size, merged.size)
        // Unknown ids are dropped and a saved order with nothing valid gives the default order.
        assertFalse("bogus" in DrawerTabOrder.merge(listOf("bogus"), available))
        assertEquals(available, DrawerTabOrder.merge(emptyList(), available))
        // A new tab shows up once at the end.
        assertEquals(
            listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION, AppCategories.NEWS),
            DrawerTabOrder.merge(
                listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION),
                listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION, AppCategories.NEWS),
            ),
        )
    }

    @Test
    fun `drag move puts a tab at the place of another tab`() {
        val order = listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION)
        val moved = DrawerTabOrder.moveTo(order, AppCategories.COMMUNICATION, AppCategories.ALL)
        assertEquals(listOf(AppCategories.COMMUNICATION, AppCategories.ALL, DrawerTabOrder.WORK), moved)
        val back = DrawerTabOrder.moveTo(moved, DrawerTabOrder.WORK, AppCategories.ALL)
        assertEquals(listOf(AppCategories.COMMUNICATION, DrawerTabOrder.WORK, AppCategories.ALL), back)
        // Same tab, missing tab and no movement keep the order.
        assertEquals(order, DrawerTabOrder.moveTo(order, AppCategories.ALL, AppCategories.ALL))
        assertEquals(order, DrawerTabOrder.moveTo(order, "missing", DrawerTabOrder.WORK))
        assertEquals(order, DrawerTabOrder.moveTo(order, DrawerTabOrder.WORK, "missing"))
    }

    @Test
    fun `adjacent tab moves one step and stops at the ends`() {
        val order = listOf(AppCategories.ALL, DrawerTabOrder.WORK, AppCategories.COMMUNICATION, "tab:chat")
        assertEquals(DrawerTabOrder.WORK, DrawerTabOrder.adjacent(order, AppCategories.ALL, 1))
        assertEquals(AppCategories.COMMUNICATION, DrawerTabOrder.adjacent(order, DrawerTabOrder.WORK, 1))
        assertEquals(AppCategories.ALL, DrawerTabOrder.adjacent(order, DrawerTabOrder.WORK, -1))
        assertEquals("tab:chat", DrawerTabOrder.adjacent(order, AppCategories.COMMUNICATION, 1))
        assertNull(DrawerTabOrder.adjacent(order, AppCategories.ALL, -1))
        assertNull(DrawerTabOrder.adjacent(order, "tab:chat", 1))
        assertNull(DrawerTabOrder.adjacent(order, "missing", 1))
        assertNull(DrawerTabOrder.adjacent(order, AppCategories.ALL, 0))
        assertNull(DrawerTabOrder.adjacent(listOf(AppCategories.ALL), AppCategories.ALL, 1))
        // From a category tab the swipe moves to the next or previous tab in the same row.
        val full = listOf(
            AppCategories.ALL,
            DrawerTabOrder.WORK,
            AppCategories.COMMUNICATION,
            AppCategories.MEDIA,
            AppCategories.GAMES,
            AppCategories.TOOLS,
            "tab:chat",
        )
        assertEquals(AppCategories.MEDIA, DrawerTabOrder.adjacent(full, AppCategories.COMMUNICATION, 1))
        assertEquals(DrawerTabOrder.WORK, DrawerTabOrder.adjacent(full, AppCategories.COMMUNICATION, -1))
        assertEquals(AppCategories.COMMUNICATION, DrawerTabOrder.adjacent(full, DrawerTabOrder.WORK, 1))
        assertEquals(DrawerTabOrder.WORK, DrawerTabOrder.adjacent(full, AppCategories.ALL, 1))
    }

    @Test
    fun `swipe covers every configured tab in tab row order in both directions`() {
        val order = DrawerTabOrder.defaultOrder(
            hasWork = true,
            categoryOrder = listOf(AppCategories.SHOPPING, AppCategories.NEWS),
            groupTabIds = listOf("tab:deals"),
        )
        assertEquals(
            listOf(
                AppCategories.ALL,
                DrawerTabOrder.WORK,
                AppCategories.SHOPPING,
                AppCategories.NEWS,
                "tab:deals",
            ),
            order,
        )

        var current = order.first()
        val forward = mutableListOf(current)
        while (true) {
            val next = DrawerTabOrder.swipe(order, current, 1)
            if (!next.changed) break
            assertTrue("swipe must stay inside the configured tabs", next.tabId in order)
            current = next.tabId
            forward.add(current)
        }
        assertEquals("forward swipes must visit every configured tab once", order, forward)

        val backward = mutableListOf(current)
        while (true) {
            val next = DrawerTabOrder.swipe(order, current, -1)
            if (!next.changed) break
            assertTrue("swipe must stay inside the configured tabs", next.tabId in order)
            current = next.tabId
            backward.add(current)
        }
        assertEquals("backward swipes must visit every configured tab once", order.reversed(), backward)
    }

    @Test
    fun `swipe at either end of the tab row stays on the current tab`() {
        val order = listOf(
            AppCategories.ALL,
            DrawerTabOrder.WORK,
            AppCategories.SHOPPING,
        )
        assertEquals(
            DrawerTabOrder.TabSwipe(AppCategories.ALL, false),
            DrawerTabOrder.swipe(order, AppCategories.ALL, -1),
        )
        assertEquals(
            DrawerTabOrder.TabSwipe(AppCategories.SHOPPING, false),
            DrawerTabOrder.swipe(order, AppCategories.SHOPPING, 1),
        )
        assertEquals(
            DrawerTabOrder.TabSwipe(AppCategories.SHOPPING, true),
            DrawerTabOrder.swipe(order, DrawerTabOrder.WORK, 1),
        )
        assertEquals(
            DrawerTabOrder.TabSwipe("missing", false),
            DrawerTabOrder.swipe(order, "missing", 1),
        )
        assertEquals(
            DrawerTabOrder.TabSwipe(AppCategories.ALL, false),
            DrawerTabOrder.swipe(listOf(AppCategories.ALL), AppCategories.ALL, 1),
        )
    }

    @Test
    fun `swipe direction follows layout direction for RTL`() {
        // LTR: swipe left goes to the next tab, swipe right to the previous tab.
        assertEquals(1, DrawerTabOrder.swipeStep(swipeLeft = true, rtl = false))
        assertEquals(-1, DrawerTabOrder.swipeStep(swipeLeft = false, rtl = false))
        // RTL: swipe right goes to the next tab, swipe left to the previous tab.
        assertEquals(1, DrawerTabOrder.swipeStep(swipeLeft = false, rtl = true))
        assertEquals(-1, DrawerTabOrder.swipeStep(swipeLeft = true, rtl = true))
    }

    @Test
    fun `work tab uses work apps and the other tabs use personal apps`() {
        data class DrawerApp(val name: String, val work: Boolean)
        val apps = listOf(
            DrawerApp("Chrome", work = false),
            DrawerApp("Work Mail", work = true),
            DrawerApp("Cloned Chat", work = false),
            DrawerApp("Work Drive", work = true),
        )
        assertEquals(
            listOf("Work Mail", "Work Drive"),
            DrawerTabOrder.appsForTab(apps, DrawerTabOrder.WORK) { it.work }.map { it.name },
        )
        listOf(AppCategories.ALL, AppCategories.SHOPPING, "tab:deals").forEach { tab ->
            assertEquals(
                listOf("Chrome", "Cloned Chat"),
                DrawerTabOrder.appsForTab(apps, tab) { it.work }.map { it.name },
            )
        }
    }

    @Test
    fun `work tab stays in the normal drawer list with usage rows above the tab row`() {
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        listOf(
            "DrawerTabOrder.appsForTab(validApps, selectedCategoryId)",
            "position = addUsageRows(tabApps, position)",
            "val orderedApps = sortedApps(tabApps, sort)",
            "DrawerTabOrder.swipe(visibleTabIds, selectedCategoryId, step)",
        ).forEach { assertTrue("Missing normal drawer work tab code: $it", list.contains(it)) }
        assertFalse(
            "Work apps must not use the old stock list bypass",
            list.contains("if (isWorkOrPrivateSpace(appList) && !isWorkList)"),
        )
        val usageIndex = list.indexOf("position = addUsageRows(tabApps, position)")
        val rowIndex = list.indexOf("mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))")
        assertTrue("usage rows must be added before the tab row", usageIndex in 0 until rowIndex)

        val activity = File("src/com/android/launcher3/allapps/ActivityAllAppsContainerView.java").readText()
        listOf(
            "mDrawerMatcher",
            "boolean showTabs = false;",
            "mAH.get(AdapterHolder.MAIN).setup(mainRecyclerView, mDrawerMatcher)",
        ).forEach { assertTrue("Missing normal drawer Work tab container code: $it", activity.contains(it)) }
        assertFalse("Work tab must not route to the separate profile page", activity.contains("showDrawerTab"))
        assertFalse("Work tab must not use the old profile page selector", activity.contains("getStartDrawerPage"))
        assertFalse("Work tab must not sync through the old profile pager", activity.contains("onProfilePageChanged"))
    }

    @Test
    fun `move by one step stays inside the list`() {
        val order = listOf(DrawerTabOrder.WORK, AppCategories.ALL, AppCategories.COMMUNICATION)
        assertEquals(
            listOf(AppCategories.COMMUNICATION, DrawerTabOrder.WORK, AppCategories.ALL),
            DrawerTabOrder.move(order, AppCategories.COMMUNICATION, -2),
        )
        assertEquals(order, DrawerTabOrder.move(order, DrawerTabOrder.WORK, -1))
        assertEquals(order, DrawerTabOrder.move(order, AppCategories.COMMUNICATION, 5))
        assertEquals(order, DrawerTabOrder.move(order, "missing", 1))
    }

    @Test
    fun `category order changes inside the shared order and keeps the main tabs in place`() {
        val all = categories.toSet()
        val order = listOf(
            AppCategories.ALL,
            AppCategories.COMMUNICATION,
            DrawerTabOrder.WORK,
            AppCategories.MEDIA,
            "tab:chat",
            AppCategories.OTHER,
        )
        val moved = DrawerTabOrder.withCategoryOrder(
            order,
            all,
            listOf(AppCategories.OTHER, AppCategories.COMMUNICATION, AppCategories.MEDIA).filter { it in all },
        )
        assertEquals(
            listOf(
                AppCategories.ALL,
                AppCategories.OTHER,
                DrawerTabOrder.WORK,
                AppCategories.COMMUNICATION,
                "tab:chat",
                AppCategories.MEDIA,
            ),
            moved,
        )
    }

    @Test
    fun `a folder belongs to work only when every app in it is a work app`() {
        assertEquals(DrawerTabOrder.WORK, DrawerTabOrder.folderOwner(listOf(true, true)))
        assertEquals(AppCategories.ALL, DrawerTabOrder.folderOwner(listOf(true, false)))
        assertEquals(AppCategories.ALL, DrawerTabOrder.folderOwner(listOf(false)))
        assertEquals(AppCategories.ALL, DrawerTabOrder.folderOwner(emptyList()))
    }

    @Test
    fun `drawer shows one saved scrollable tab row with 48dp targets and a reset`() {
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        listOf(
            "DrawerGroups.tabGroups(groups, hasWorkTab())",
            "DrawerTabOrder.folderOwner(resolvedApps.map { isWorkUser(it) })",
            "GroupStore.selectedTab(context)",
            "GroupStore.setSelectedTab(context, categoryId)",
            "DrawerTabOrder.appsForTab(validApps, selectedCategoryId) { isWorkUser(it) }",
            "fun swipeTab(step: Int): Boolean",
            "DrawerTabOrder.swipe(visibleTabIds, selectedCategoryId, step)",
            "visibleTabIds = entries.map { it.first }",
        ).forEach { assertTrue("Missing drawer tab code: $it", list.contains(it)) }

        val touch = File("lawnchair/src/app/lawnchair/slingshot/interactions/SlingshotDrawerTouch.kt").readText()
        listOf(
            "fun onTouchEvent(view: RecyclerView, ev: MotionEvent): Boolean",
            "fun swipeTab(view: RecyclerView, dx: Float, dy: Float, durationMs: Long)",
            "SWIPE_MAX_MS",
            "apps?.swipeTab(delta)",
            "DrawerTabOrder.swipeStep(dx < 0f, rtl)",
            "view.layoutDirection == View.LAYOUT_DIRECTION_RTL",
            "view.parent?.requestDisallowInterceptTouchEvent(true)",
            "SlingshotAllAppsAdapter.VIEW_TYPE_CATEGORY_BAR",
            "view.getChildViewHolder(child)",
        ).forEach { assertTrue("Missing drawer tab swipe code: $it", touch.contains(it)) }
        val listSource = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        assertFalse(listSource.contains("if (isWorkList) return false"))
        val recycler = File("src/com/android/launcher3/allapps/AllAppsRecyclerView.java").readText()
        assertTrue(recycler.contains("SlingshotDrawerTouch.onTouchEvent(this, ev)"))
        // Usage rows are added before the tab row; folders are only added inside a main tab.
        val usageIndex = list.indexOf("position = addUsageRows(tabApps, position)")
        val rowIndex = list.indexOf("mAdapterItems.add(SlingshotAllAppsAdapter.CategoryBarAdapterItem(entries, selectedCategoryId))")
        assertTrue(usageIndex in 0 until rowIndex)
        val folderIndex = list.indexOf("position = addFolderTiles(owned, position)")
        assertTrue(folderIndex > rowIndex)

        val adapter = File("lawnchair/src/app/lawnchair/allapps/SlingshotAllAppsAdapter.kt").readText()
        listOf(
            "GroupStore.moveTabTo(mActivityContext, itemText, tabId)",
            "private const val TAB_DRAG_LABEL = \"slingshot_tab\"",
            "chip.minimumHeight = (48 * density).toInt()",
            "chip.minimumWidth = (48 * density).toInt()",
            "chip.isSelected = selected",
            "R.string.slingshot_tab_selected",
            "R.string.slingshot_tab_drag_hint",
            "R.string.slingshot_tab_moved",
            "chip.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT",
            "target.left < visibleStart || target.right > visibleEnd",
            "scroller.smoothScrollTo(left.coerceAtLeast(0), 0)",
        ).forEach { assertTrue("Missing tab chip code: $it", adapter.contains(it)) }

        val bar = File("lawnchair/res/layout/slingshot_category_bar.xml").readText()
        assertTrue(bar.contains("HorizontalScrollView"))

        val store = File("lawnchair/src/app/lawnchair/slingshot/categories/DrawerTabOrder.kt").readText()
        listOf("KEY_TAB_ORDER", "KEY_SELECTED_TAB", "fun resetOrder(context: Context)", "fun moveTabTo(context: Context, fromId: String, toId: String)", "AppCategoryStore.PREFS_NAME").forEach {
            assertTrue("Missing tab order store code: $it", store.contains(it))
        }
        val categories = File("lawnchair/src/app/lawnchair/slingshot/categories/AppCategoryStore.kt").readText()
        assertTrue(categories.contains("DrawerTabOrderStore.storedOrder(context)"))
        assertTrue(categories.contains("DrawerTabOrderStore.saveOrder(context, next)"))

        val container = File("src/com/android/launcher3/allapps/ActivityAllAppsContainerView.java").readText()
        listOf(
            "DrawerTabHost, TabScrollHost, ScrimView.ScrimDrawingController",
            "boolean tabsHidden = true;",
            "boolean showTabs = false;",
            "mDrawerMatcher",
            "mAH.get(AdapterHolder.MAIN).setup(mainRecyclerView, mDrawerMatcher)",
            ".setDrawerHost(this)",
        ).forEach { assertTrue("Missing drawer container code: $it", container.contains(it)) }

        val ui = File("lawnchair/src/app/lawnchair/slingshot/ui/OrganiseDrawerSettings.kt").readText()
        listOf(
            "GroupStore.moveTabTo(context, fromId, toId)",
            "GroupStore.moveTabTop(context, group.id)",
            "GroupStore.moveTabBottom(context, group.id)",
            "longPressDraggableHandle",
            "R.string.slingshot_groups_move_top",
            "R.string.slingshot_groups_move_bottom",
            "R.string.slingshot_groups_drag_group",
        ).forEach { assertTrue("Missing group reorder UI code: $it", ui.contains(it)) }
        val model = File("lawnchair/src/app/lawnchair/slingshot/categories/DrawerGroups.kt").readText()
        listOf(
            "fun move(", "fun moveTo(", "fun moveToTop(", "fun moveToBottom(",
            "fun moveKey(", "fun moveKeyToTop(", "fun moveKeyToBottom(",
            "fun moveGroupTo(context: Context", "fun moveGroupTop(context: Context",
            "fun moveGroupBottom(context: Context", "fun selectedTab(context: Context",
        ).forEach { assertTrue("Missing shared group order code: $it", model.contains(it)) }
        val drawer = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerPreferences.kt").readText()
        assertTrue(drawer.contains("destination = SlingshotOrganiseDrawer"))
        assertFalse(drawer.contains("destination = SlingshotTabOrder"))
        assertFalse(drawer.contains("destination = SlingshotDrawerTabs"))
        assertFalse(drawer.contains("destination = SlingshotCategories"))
        val nav = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt").readText()
        assertTrue(nav.contains("SlingshotOrganiseDrawerPreference()"))
        val routes = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceRoutes.kt").readText()
        assertTrue(routes.contains("slingshot-organise-drawer"))

        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        listOf(
            "name=\"slingshot_groups_move_top\">Move to top</string>",
            "name=\"slingshot_groups_move_bottom\">Move to bottom</string>",
            "name=\"slingshot_groups_drag_group\">Drag %1\$s to reorder</string>",
            "name=\"slingshot_groups_switched_custom\">Switched to Custom order</string>",
        ).forEach { assertTrue("Missing group string: $it", strings.contains(it)) }
    }
}
