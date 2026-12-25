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

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.view.View
import android.widget.Toast
import app.lawnchair.slingshot.stack.StackPage
import app.lawnchair.slingshot.stack.StackPageKind
import app.lawnchair.slingshot.stack.StackPageState
import app.lawnchair.slingshot.SlingshotDialogs
import app.lawnchair.slingshot.stack.WidgetStackDb
import app.lawnchair.slingshot.stack.WidgetStackView
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.icons.cache.CacheLookupFlag.Companion.DEFAULT_LOOKUP_FLAG
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.IconGroupInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WidgetStackInfo
import com.android.launcher3.touch.ItemLongClickListener

/** Creates, edits, removes and ungroups home screen icon groups, and makes group stack pages. */
object IconGroupActions {

    fun hasGroups(context: Context): Boolean = IconGroupDb.hasGroups(context)

    fun onGroupLongClick(v: View, launcher: Launcher): Boolean {
        val info = v.tag as? IconGroupInfo ?: return false
        if (launcher.isInState(com.android.launcher3.LauncherState.EDIT_MODE)) {
            ItemLongClickListener.beginDrag(v, launcher, info, DragOptions())
            return true
        }
        val groupView = v as? IconGroupView ?: return false
        IconGroupEditor.show(launcher, groupView)
        return true
    }

    /** Places a new icon group on the current page, else the first page with a free cell. */
    fun createGroup(launcher: Launcher, apps: List<IconGroupApp>) {
        val normalized = IconGroupRules.normalizeApps(apps)
        if (!IconGroupRules.canCreateGroup(normalized)) {
            Toast.makeText(launcher, R.string.slingshot_icon_group_need_two, Toast.LENGTH_SHORT).show()
            return
        }
        val place = findFreeCell(launcher, 1, 1)
        if (place == null) {
            Toast.makeText(launcher, R.string.out_of_space, Toast.LENGTH_SHORT).show()
            return
        }
        val group = IconGroupInfo()
        group.options = IconGroupRules.AUTO_GRID
        launcher.modelWriter.addIconGroupToDatabase(
            group,
            normalized,
            Favorites.CONTAINER_DESKTOP,
            place.first,
            place.second[0],
            place.second[1],
        )
        launcher.inflateAndBindItemWithAnimation(group)
        Toast.makeText(launcher, R.string.slingshot_icon_group_created, Toast.LENGTH_SHORT).show()
    }

    /** Opens the app picker for the home screen long-press "Icon group" option. */
    fun pickAndCreate(launcher: Launcher) {
        IconGroupPicker.pickApps(launcher) { apps -> createGroup(launcher, apps) }
    }

    fun deleteGroup(launcher: Launcher, info: IconGroupInfo, reason: String?) {
        IconGroupDb.deleteGroup(launcher, info.id)
        launcher.modelWriter.deleteItemFromDatabase(info, reason)
    }

    /** Ordered apps of a group view, reloading from the database when needed. */
    fun appsOf(launcher: Launcher, view: IconGroupView): List<IconGroupApp> {
        val snapshot = view.appsSnapshot()
        if (snapshot.isNotEmpty()) return snapshot
        return IconGroupDb.readApps(launcher, view.groupId)
    }

    private fun saveApps(launcher: Launcher, view: IconGroupView, apps: List<IconGroupApp>) {
        val normalized = IconGroupRules.normalizeApps(apps)
        val info = view.groupInfo
        val gridSize = IconGroupRules.normalizeGridPreference(info?.options ?: IconGroupRules.AUTO_GRID)
        IconGroupDb.writeGroup(launcher, view.groupId, "", gridSize, normalized)
        if (info != null) info.pendingApps = normalized
        view.refresh()
    }

    fun addApps(launcher: Launcher, view: IconGroupView, newApps: List<IconGroupApp>) {
        var apps = appsOf(launcher, view)
        newApps.forEach { apps = IconGroupRules.addApp(apps, it) }
        saveApps(launcher, view, apps)
    }

    fun removeApp(launcher: Launcher, view: IconGroupView, index: Int) {
        val remaining = IconGroupRules.removeApp(appsOf(launcher, view), index)
        if (remaining.size < IconGroupRules.MIN_APPS) {
            // Removing below two apps turns the remaining apps back into single icons.
            ungroup(launcher, view)
            return
        }
        saveApps(launcher, view, remaining)
    }

    fun moveApp(launcher: Launcher, view: IconGroupView, from: Int, to: Int) {
        val moved = IconGroupRules.moveApp(appsOf(launcher, view), from, to)
        saveApps(launcher, view, moved)
    }

    /** Saves the grid size if the item size allows it. */
    fun setGridSize(launcher: Launcher, view: IconGroupView, preference: Int): Boolean {
        val info = view.groupInfo ?: return false
        val pref = IconGroupRules.normalizeGridPreference(preference)
        if (!IconGroupRules.canUseGrid(info.spanX.coerceAtLeast(1), info.spanY.coerceAtLeast(1), pref)) {
            Toast.makeText(launcher, R.string.slingshot_icon_group_grid_too_big, Toast.LENGTH_SHORT).show()
            return false
        }
        info.options = pref
        launcher.modelWriter.updateItemInDatabase(info)
        val apps = appsOf(launcher, view)
        IconGroupDb.writeGroup(launcher, view.groupId, "", pref, apps)
        view.setGridOverride(pref)
        return true
    }

    /** Resizes a group after checking that the new cells are free. */
    fun resizeGroup(launcher: Launcher, view: IconGroupView, newSpanX: Int, newSpanY: Int): Boolean {
        val info = view.groupInfo ?: return false
        val cellLayout = view.parent?.parent as? CellLayout ?: return false
        val lp = view.layoutParams as? CellLayoutLayoutParams ?: return false
        val spanX = newSpanX.coerceIn(1, cellLayout.countX)
        val spanY = newSpanY.coerceIn(1, cellLayout.countY)
        if (spanX == info.spanX && spanY == info.spanY) return true
        val cellX = lp.getCellX()
        val cellY = lp.getCellY()
        cellLayout.markCellsAsUnoccupiedForView(view)
        if (!cellLayout.isRegionVacant(cellX, cellY, spanX, spanY)) {
            cellLayout.markCellsAsOccupiedForView(view)
            Toast.makeText(launcher, R.string.out_of_space, Toast.LENGTH_SHORT).show()
            return false
        }
        lp.cellHSpan = spanX
        lp.cellVSpan = spanY
        info.spanX = spanX
        info.spanY = spanY
        cellLayout.markCellsAsOccupiedForView(view)
        view.requestLayout()
        view.updateForSize()
        runCatching { launcher.modelWriter.updateItemInDatabase(info) }
        return true
    }

    /**
     * Ungroups a group back to single icons. Each app gets its own free spot on the home screen;
     * an app that is no longer installed is skipped with a message (never a crash).
     */
    fun ungroup(launcher: Launcher, view: IconGroupView) {
        val info = view.groupInfo ?: return
        val apps = IconGroupRules.ungroup(appsOf(launcher, view))
        launcher.removeItem(view, info, true, "icon group ungrouped")
        val launcherApps = launcher.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val activities = runCatching {
            launcherApps?.getActivityList(null, Process.myUserHandle()) ?: emptyList()
        }.getOrDefault(emptyList())
        var placed = 0
        var skipped = 0
        for (app in apps) {
            val activity = activities.firstOrNull { it.componentName.flattenToString() == app.component }
                ?: activities.firstOrNull { it.componentName.packageName == app.packageName }
            if (activity == null) {
                skipped++
                continue
            }
            val place = findFreeCell(launcher, 1, 1) ?: run {
                skipped++
                null
            } ?: continue
            val appInfo = AppInfo(launcher, activity, Process.myUserHandle())
            if (app.label.isNotBlank()) appInfo.title = app.label
            val workspaceItem = appInfo.makeWorkspaceItem(launcher)
            runCatching {
                LauncherAppState.getInstance(launcher).iconCache.getTitleAndIcon(workspaceItem, DEFAULT_LOOKUP_FLAG)
            }
            if (app.label.isNotBlank()) workspaceItem.title = app.label
            launcher.modelWriter.addItemToDatabase(
                workspaceItem,
                Favorites.CONTAINER_DESKTOP,
                place.first,
                place.second[0],
                place.second[1],
            )
            launcher.inflateAndBindItemWithAnimation(workspaceItem)
            placed++
        }
        val message = if (skipped > 0) {
            launcher.getString(R.string.slingshot_icon_group_ungrouped_skipped, placed, skipped)
        } else {
            launcher.getString(R.string.slingshot_icon_group_ungrouped, placed)
        }
        Toast.makeText(launcher, message, Toast.LENGTH_SHORT).show()
    }

    fun findGroupView(launcher: Launcher, groupId: Int): IconGroupView? =
        groupViews(launcher).firstOrNull { it.groupId == groupId || (it.tag as? IconGroupInfo)?.id == groupId }

    private fun groupViews(launcher: Launcher): List<IconGroupView> {
        val result = ArrayList<IconGroupView>()
        val ws = launcher.workspace
        val screens = ws.screenOrder
        for (i in 0 until screens.size()) {
            val layout = ws.getScreenWithId(screens.get(i)) ?: continue
            val container = layout.shortcutsAndWidgets ?: continue
            for (j in 0 until container.childCount) {
                val child = container.getChildAt(j)
                if (child is IconGroupView) result.add(child)
            }
        }
        return result
    }

    /** All standalone icon groups on the home screen, with ids and app lists. */
    fun standaloneGroups(launcher: Launcher): List<IconGroup> = IconGroupDb.readStandaloneGroups(launcher)

    /** Called from the app long-press menu "Add to group". */
    fun chooseGroupForApp(launcher: Launcher, itemInfo: ItemInfo) {
        val component = itemInfo.targetComponent ?: return
        val label = itemInfo.title?.toString() ?: ""
        val app = IconGroupApp(
            component = component.flattenToString(),
            label = label,
            state = IconGroupAppState.READY,
        )
        val groups = standaloneGroups(launcher)
        if (groups.isEmpty()) {
            Toast.makeText(launcher, R.string.slingshot_icon_group_none, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = groups.map { group ->
            launcher.getString(
                R.string.slingshot_icon_group_choose_item,
                group.title.ifBlank { launcher.getString(R.string.slingshot_icon_group_title) },
                group.apps.size,
            )
        }.toTypedArray()
        SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_icon_group_add_to_group)
            .setItems(labels) { _, which ->
                val group = groups.getOrNull(which) ?: return@setItems
                addAppToGroup(launcher, group, app)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun addAppToGroup(launcher: Launcher, group: IconGroup, app: IconGroupApp) {
        if (group.apps.any { it.component == app.component }) {
            Toast.makeText(launcher, R.string.slingshot_icon_group_already, Toast.LENGTH_SHORT).show()
            return
        }
        val updated = IconGroupRules.addApp(group.apps, app)
        IconGroupDb.writeGroup(launcher, group.id, group.title, group.gridSize, updated)
        val view = findGroupView(launcher, group.id)
        if (view != null) {
            view.groupInfo?.pendingApps = updated
            view.refresh()
        }
        Toast.makeText(launcher, R.string.slingshot_icon_group_added, Toast.LENGTH_SHORT).show()
    }

    /** Adds an icon group page to a widget stack (from the stack editor or picker). */
    fun chooseGroupForStack(launcher: Launcher, stackInfo: WidgetStackInfo, view: WidgetStackView?) {
        IconGroupPicker.pickApps(launcher) { apps ->
            val title = launcher.getString(R.string.slingshot_icon_group_title)
            val groupId = IconGroupDb.createGroup(
                launcher,
                title,
                IconGroupRules.AUTO_GRID,
                IconGroupRules.normalizeApps(apps),
            )
            if (groupId <= 0) {
                Toast.makeText(launcher, R.string.slingshot_icon_group_cannot_add, Toast.LENGTH_SHORT).show()
                return@pickApps
            }
            val page = StackPage(
                appWidgetId = -1,
                provider = "",
                label = title,
                state = StackPageState.READY,
                kind = StackPageKind.ICON_GROUP,
                groupId = groupId,
            )
            if (view != null) {
                view.addPage(page)
            } else {
                val existing = WidgetStackDb.readPages(launcher, stackInfo.id)
                WidgetStackDb.writePages(launcher, stackInfo.id, existing + page)
            }
            Toast.makeText(launcher, R.string.slingshot_icon_group_stack_added, Toast.LENGTH_SHORT).show()
        }
    }

    /** Creates a new widget stack whose first page is an icon group (from the widget picker). */
    fun createStackWithGroup(launcher: Launcher) {
        IconGroupPicker.pickApps(launcher) { apps ->
            val title = launcher.getString(R.string.slingshot_icon_group_title)
            val groupId = IconGroupDb.createGroup(
                launcher,
                title,
                IconGroupRules.AUTO_GRID,
                IconGroupRules.normalizeApps(apps),
            )
            if (groupId <= 0) {
                Toast.makeText(launcher, R.string.slingshot_icon_group_cannot_add, Toast.LENGTH_SHORT).show()
                return@pickApps
            }
            val spanX = 2
            val spanY = 2
            val place = findFreeCell(launcher, spanX, spanY)
            if (place == null) {
                IconGroupDb.deleteGroup(launcher, groupId)
                Toast.makeText(launcher, R.string.out_of_space, Toast.LENGTH_SHORT).show()
                return@pickApps
            }
            val page = StackPage(
                appWidgetId = -1,
                provider = "",
                label = title,
                state = StackPageState.READY,
                kind = StackPageKind.ICON_GROUP,
                groupId = groupId,
            )
            val stack = WidgetStackInfo()
            stack.spanX = spanX
            stack.spanY = spanY
            launcher.modelWriter.addStackToDatabase(
                stack,
                listOf(page),
                Favorites.CONTAINER_DESKTOP,
                place.first,
                place.second[0],
                place.second[1],
            )
            launcher.inflateAndBindItemWithAnimation(stack)
        }
    }

    /** Finds a free (spanX, spanY) block on the current page, else any page, else a new page. */
    internal fun findFreeCell(launcher: Launcher, spanX: Int, spanY: Int): Pair<Int, IntArray>? {
        val ws = launcher.workspace
        val screens = ws.screenOrder
        if (screens.isEmpty()) return null
        val coords = IntArray(2)
        val current = ws.currentPage.coerceIn(0, screens.size() - 1)
        val order = ArrayList<Int>()
        order.add(current)
        for (i in 0 until screens.size()) if (i != current) order.add(i)
        for (index in order) {
            val layout = ws.getPageAt(index) as? CellLayout ?: continue
            if (layout.findCellForSpan(coords, spanX, spanY)) {
                return Pair(screens.get(index), coords)
            }
        }
        ws.addExtraEmptyScreens()
        val newIds = ws.commitExtraEmptyScreens()
        if (newIds.isEmpty) return null
        val screenId = newIds.getArray().get(0)
        val layout = ws.getScreenWithId(screenId) ?: return null
        return if (layout.findCellForSpan(coords, spanX, spanY)) {
            Pair(screenId, coords)
        } else {
            null
        }
    }
}
