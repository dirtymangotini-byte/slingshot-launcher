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

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.os.Process
import android.view.Gravity
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import app.lawnchair.slingshot.SlingshotDialogs
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.graphics.DragPreviewProvider
import com.android.launcher3.model.WidgetItem
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.WidgetStackInfo
import com.android.launcher3.touch.ItemLongClickListener
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.PendingAppWidgetHostView
import com.android.launcher3.widget.WidgetManagerHelper
import com.android.launcher3.widget.util.WidgetSizes
import java.util.Collections

/** A widget stack page that is being dragged out to become a normal home screen widget. */
class StackPageDragInfo(
    val stackId: Int,
    val pageIndex: Int,
    appWidgetId: Int,
    provider: ComponentName,
) : LauncherAppWidgetInfo(appWidgetId, provider)

/** Creates, edits, refreshes and removes widget stacks. */
object WidgetStackActions {
    const val REQUEST_CONFIGURE = 22347

    private data class StackSummary(
        val id: Int,
        val label: String,
        val spanX: Int,
        val spanY: Int,
        val pageCount: Int,
    )

    fun hasStacks(context: Context): Boolean = WidgetStackDb.hasStacks(context)

    /** Long-press drag of the current stack page. The page becomes a normal widget on drop. */
    fun beginPageDrag(launcher: Launcher, view: WidgetStackView, index: Int) {
        if (view.pageCount() <= 1) {
            Toast.makeText(launcher, R.string.slingshot_stack_drag_out_single, Toast.LENGTH_SHORT).show()
            return
        }
        val page = view.pageAt(index) ?: return
        if (page.isIconGroup) {
            Toast.makeText(launcher, R.string.slingshot_stack_drag_out_not_widget, Toast.LENGTH_SHORT).show()
            return
        }
        val component = page.provider.takeIf { it.isNotBlank() }?.let { ComponentName.unflattenFromString(it) }
        if (component == null || page.appWidgetId <= 0 || page.state != StackPageState.READY) {
            Toast.makeText(launcher, R.string.slingshot_stack_drag_out_needs_setup, Toast.LENGTH_SHORT).show()
            return
        }
        val dragInfo = StackPageDragInfo(view.stackInfo.id, index, page.appWidgetId, component)
        dragInfo.title = page.label
        dragInfo.spanX = view.stackInfo.spanX.coerceAtLeast(1)
        dragInfo.spanY = view.stackInfo.spanY.coerceAtLeast(1)
        val previewView = view.currentPageView() ?: view
        val workspace = launcher.workspace
        workspace.beginDragShared(
            view,
            null,
            workspace,
            dragInfo,
            DragPreviewProvider(previewView),
            DragOptions(),
        )
    }

    /** Drops a widget dragged from a page onto a stack. The widget id moves with the page. */
    fun dropWidgetIntoStack(
        launcher: Launcher,
        stackView: WidgetStackView,
        widgetView: View,
        info: LauncherAppWidgetInfo,
    ): Boolean {
        val provider = info.providerName ?: return false
        if (!info.isWidgetIdAllocated() || info.appWidgetId <= 0 || widgetView is PendingAppWidgetHostView) {
            return false
        }
        val label = widgetTitle(launcher, info).ifBlank {
            launcher.getString(R.string.slingshot_stack_widget_default)
        }
        val page = WidgetStackRules.pageForWidget(
            appWidgetId = info.appWidgetId,
            provider = provider.flattenToString(),
            label = label,
        ) ?: return false
        stackView.addPage(page)
        // Remove the old home row but keep the widget id; the stack page now owns it.
        launcher.modelWriter.deleteItemsFromDatabase(Collections.singletonList(info), "moved to stack")
        launcher.workspace.removeWorkspaceItem(widgetView)
        Toast.makeText(launcher, R.string.slingshot_stack_drop_widget_added, Toast.LENGTH_SHORT).show()
        return true
    }

    /** Drops a standalone icon group onto a stack. Its group row becomes the stack page. */
    fun dropGroupIntoStack(
        launcher: Launcher,
        stackView: WidgetStackView,
        groupView: View,
        info: com.android.launcher3.model.data.IconGroupInfo,
    ): Boolean {
        val label = info.title?.toString()?.takeIf { it.isNotBlank() }
            ?: launcher.getString(R.string.slingshot_icon_group_title)
        val page = WidgetStackRules.pageForGroup(info.id, label) ?: return false
        stackView.addPage(page)
        // Keep the icon_groups row; only the standalone home row goes away.
        launcher.modelWriter.deleteItemsFromDatabase(Collections.singletonList(info), "moved to stack")
        launcher.workspace.removeWorkspaceItem(groupView)
        Toast.makeText(launcher, R.string.slingshot_stack_drop_group_added, Toast.LENGTH_SHORT).show()
        return true
    }

    /** Turns an ejected widget page into a normal home screen widget at [cellX], [cellY]. */
    fun ejectPageToCell(
        launcher: Launcher,
        dragInfo: StackPageDragInfo,
        cellLayout: com.android.launcher3.CellLayout,
        cellX: Int,
        cellY: Int,
        screenId: Int,
    ): Boolean {
        val stackView = findStackView(launcher, dragInfo.stackId) ?: return false
        val page = stackView.pageAt(dragInfo.pageIndex) ?: return false
        if (page.isIconGroup || page.appWidgetId != dragInfo.appWidgetId) return false
        val component = page.provider.takeIf { it.isNotBlank() }?.let { ComponentName.unflattenFromString(it) }
            ?: return false
        if (cellLayout.getChildAt(cellX, cellY) != null) {
            Toast.makeText(launcher, R.string.slingshot_stack_drop_empty_only, Toast.LENGTH_SHORT).show()
            return false
        }
        val spanX = stackView.stackInfo.spanX.coerceAtLeast(1)
        val spanY = stackView.stackInfo.spanY.coerceAtLeast(1)
        val removed = stackView.removePageForEject(dragInfo.pageIndex) ?: return false
        val info = LauncherAppWidgetInfo(removed.appWidgetId, component)
        info.title = removed.label
        info.spanX = spanX
        info.spanY = spanY
        info.container = Favorites.CONTAINER_DESKTOP
        launcher.modelWriter.addItemToDatabase(info, Favorites.CONTAINER_DESKTOP, screenId, cellX, cellY)
        launcher.inflateAndBindItemWithAnimation(info)
        Toast.makeText(launcher, R.string.slingshot_stack_ejected, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun widgetTitle(launcher: Launcher, info: LauncherAppWidgetInfo): String {
        info.title?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        val component = info.providerName ?: return ""
        val provider = runCatching {
            WidgetManagerHelper(launcher).findProvider(component, Process.myUserHandle())
        }.getOrNull() ?: return ""
        return runCatching { provider.loadLabel(launcher.packageManager)?.toString() }.getOrNull().orEmpty()
    }

    fun onStackLongClick(v: View, launcher: Launcher): Boolean {
        val info = v.tag as? WidgetStackInfo ?: return false
        if (launcher.isInState(com.android.launcher3.LauncherState.EDIT_MODE)) {
            ItemLongClickListener.beginDrag(v, launcher, info, DragOptions())
            return true
        }
        val stackView = v as? WidgetStackView ?: return false
        WidgetStackEditor.show(launcher, stackView)
        return true
    }

    fun showWidgetLongPressMenu(v: View, launcher: Launcher, itemInfo: com.android.launcher3.model.data.ItemInfo) {
        val popup = PopupMenu(launcher, v)
        popup.menu.add(0, 1, 0, R.string.slingshot_stack_add_to_stack)
        popup.menu.add(0, 2, 1, R.string.slingshot_stack_move_or_resize)
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                1 -> {
                    if (itemInfo is LauncherAppWidgetInfo) {
                        chooseStackForWidget(launcher, v, itemInfo)
                    }
                    true
                }
                2 -> {
                    ItemLongClickListener.beginDrag(v, launcher, itemInfo, DragOptions())
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    /** Called by [WidgetsFullSheet] after the user confirms a multi-selection. */
    fun createStack(launcher: Launcher, items: List<WidgetItem>) {
        val idp = LauncherAppState.getIDP(launcher)
        val valid = items.filter {
            !it.isShortcut && it.widgetInfo != null && it.user == Process.myUserHandle()
        }
        if (valid.size < 2) {
            Toast.makeText(launcher, R.string.slingshot_stack_need_two, Toast.LENGTH_SHORT).show()
            return
        }
        val spanX = valid.maxOf { it.widgetInfo.minSpanX }.coerceIn(2, idp.numColumns)
        val spanY = valid.maxOf { it.widgetInfo.minSpanY }.coerceIn(2, idp.numRows)

        val holder = launcher.appWidgetHolder
        val manager = WidgetManagerHelper(launcher)
        val pages = ArrayList<StackPage>()
        for (item in valid) {
            val provider = item.widgetInfo
            val appWidgetId = holder.allocateAppWidgetId()
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) continue
            val options = WidgetSizes.getWidgetSizeOptions(launcher, provider.provider, spanX, spanY)
            val bound = runCatching {
                manager.bindAppWidgetIdIfAllowed(appWidgetId, provider, options)
            }.getOrDefault(false)
            if (!bound) {
                runCatching { holder.deleteAppWidgetId(appWidgetId) }
                continue
            }
            val state = if (provider.configure != null) {
                StackPageState.NEEDS_SETUP
            } else {
                StackPageState.READY
            }
            pages.add(
                StackPage(
                    appWidgetId = appWidgetId,
                    provider = provider.provider.flattenToString(),
                    label = item.label ?: "",
                    state = state,
                ),
            )
        }
        if (pages.size < 2) {
            pages.forEach { runCatching { holder.deleteAppWidgetId(it.appWidgetId) } }
            Toast.makeText(launcher, R.string.slingshot_stack_cannot_add, Toast.LENGTH_SHORT).show()
            return
        }

        val place = findSpaceForStack(launcher, spanX, spanY)
        if (place == null) {
            pages.forEach { runCatching { holder.deleteAppWidgetId(it.appWidgetId) } }
            Toast.makeText(launcher, R.string.out_of_space, Toast.LENGTH_SHORT).show()
            return
        }

        val stack = WidgetStackInfo()
        stack.spanX = spanX
        stack.spanY = spanY
        launcher.modelWriter.addStackToDatabase(
            stack,
            pages,
            Favorites.CONTAINER_DESKTOP,
            place.first,
            place.second[0],
            place.second[1],
        )
        runCatching {
            val ws = launcher.workspace
            val pageIndex = ws.getPageIndexForScreenId(place.first)
            if (pageIndex >= 0) ws.snapToPage(pageIndex)
        }
    }

    /** Adds the selected widgets to an existing stack. */
    fun addWidgetsToStack(launcher: Launcher, stackInfo: WidgetStackInfo, items: List<WidgetItem>) {
        val view = findStackView(launcher, stackInfo.id)
        val spanX = (view?.stackInfo?.spanX ?: stackInfo.spanX).coerceAtLeast(1)
        val spanY = (view?.stackInfo?.spanY ?: stackInfo.spanY).coerceAtLeast(1)
        val existing = if (view != null) {
            view.pagesSnapshot()
        } else {
            WidgetStackDb.readPages(launcher, stackInfo.id)
        }
        val valid = items.filter {
            !it.isShortcut && it.widgetInfo != null && it.user == Process.myUserHandle()
        }
        val holder = launcher.appWidgetHolder
        val manager = WidgetManagerHelper(launcher)
        val added = ArrayList<StackPage>()
        for (item in valid) {
            val provider = item.widgetInfo
            val appWidgetId = holder.allocateAppWidgetId()
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) continue
            val options = WidgetSizes.getWidgetSizeOptions(launcher, provider.provider, spanX, spanY)
            val bound = runCatching {
                manager.bindAppWidgetIdIfAllowed(appWidgetId, provider, options)
            }.getOrDefault(false)
            if (!bound) {
                runCatching { holder.deleteAppWidgetId(appWidgetId) }
                continue
            }
            added.add(
                StackPage(
                    appWidgetId = appWidgetId,
                    provider = provider.provider.flattenToString(),
                    label = item.label ?: "",
                    state = if (provider.configure != null) StackPageState.NEEDS_SETUP else StackPageState.READY,
                ),
            )
        }
        if (added.isEmpty()) {
            Toast.makeText(launcher, R.string.slingshot_stack_cannot_add, Toast.LENGTH_SHORT).show()
            return
        }
        val all = existing + added
        if (view != null) {
            view.setPages(all)
        } else {
            WidgetStackDb.writePages(launcher, stackInfo.id, all)
        }
        Toast.makeText(launcher, R.string.slingshot_stack_added, Toast.LENGTH_SHORT).show()
    }

    private fun chooseStackForWidget(launcher: Launcher, widgetView: View, widgetInfo: LauncherAppWidgetInfo) {
        val stacks = stackSummaries(launcher)
        if (stacks.isEmpty()) {
            Toast.makeText(launcher, R.string.slingshot_stack_none, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = stacks.map {
            launcher.getString(R.string.slingshot_stack_choose_item, it.label, it.pageCount)
        }.toTypedArray()
        SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_stack_choose)
            .setItems(labels) { _, which ->
                moveWidgetIntoStack(launcher, widgetView, widgetInfo, stacks[which])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun moveWidgetIntoStack(
        launcher: Launcher,
        widgetView: View,
        widgetInfo: LauncherAppWidgetInfo,
        stack: StackSummary,
    ) {
        val view = findStackView(launcher, stack.id)
        val existing = if (view != null) {
            view.pagesSnapshot()
        } else {
            WidgetStackDb.readPages(launcher, stack.id)
        }
        val providerComponent = widgetInfo.providerName
        val providerInfo = providerComponent?.let {
            runCatching { WidgetManagerHelper(launcher).findProvider(it, Process.myUserHandle()) }.getOrNull()
        }
        val label = providerInfo?.let {
            runCatching { it.loadLabel(launcher.packageManager)?.toString() }.getOrNull()
        }?.takeIf { it.isNotBlank() }
            ?: launcher.getString(R.string.slingshot_stack_widget_default)

        val canReuseId = providerComponent != null &&
            providerInfo != null &&
            widgetInfo.isWidgetIdAllocated() &&
            widgetInfo.appWidgetId > 0 &&
            widgetView !is PendingAppWidgetHostView

        if (canReuseId) {
            val page = StackPage(
                appWidgetId = widgetInfo.appWidgetId,
                provider = providerComponent!!.flattenToString(),
                label = label,
                state = StackPageState.READY,
            )
            if (view != null) {
                view.setPages(existing + page)
            } else {
                WidgetStackDb.writePages(launcher, stack.id, existing + page)
            }
            // Remove the old item row without deleting the widget id; the stack now owns it.
            launcher.modelWriter.deleteItemsFromDatabase(
                Collections.singletonList(widgetInfo),
                "moved to stack",
            )
            launcher.workspace.removeWorkspaceItem(widgetView)
            view?.refreshPages()
            Toast.makeText(launcher, R.string.slingshot_stack_added, Toast.LENGTH_SHORT).show()
            return
        }

        // No live view or id to reuse: bind a fresh id for the same provider.
        val holder = launcher.appWidgetHolder
        val manager = WidgetManagerHelper(launcher)
        val appWidgetId = holder.allocateAppWidgetId()
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || providerInfo == null) {
            Toast.makeText(launcher, R.string.slingshot_stack_cannot_add, Toast.LENGTH_SHORT).show()
            return
        }
        val options = WidgetSizes.getWidgetSizeOptions(
            launcher,
            providerInfo.provider,
            stack.spanX.coerceAtLeast(1),
            stack.spanY.coerceAtLeast(1),
        )
        val bound = runCatching {
            manager.bindAppWidgetIdIfAllowed(appWidgetId, providerInfo, options)
        }.getOrDefault(false)
        if (!bound) {
            runCatching { holder.deleteAppWidgetId(appWidgetId) }
            Toast.makeText(launcher, R.string.slingshot_stack_cannot_add, Toast.LENGTH_SHORT).show()
            return
        }
        val page = StackPage(
            appWidgetId = appWidgetId,
            provider = providerInfo.provider.flattenToString(),
            label = label,
            state = if (providerInfo.configure != null) StackPageState.NEEDS_SETUP else StackPageState.READY,
        )
        if (view != null) {
            view.setPages(existing + page)
        } else {
            WidgetStackDb.writePages(launcher, stack.id, existing + page)
        }
        if (widgetView.parent != null) {
            launcher.removeItem(widgetView, widgetInfo, true, "moved to stack")
        }
        Toast.makeText(launcher, R.string.slingshot_stack_added, Toast.LENGTH_SHORT).show()
    }

    fun deleteStack(
        launcher: Launcher,
        stackInfo: WidgetStackInfo,
        holder: LauncherWidgetHolder,
        reason: String?,
    ) {
        val pages = ArrayList<StackPage>()
        runCatching {
            val db = LauncherAppState.getInstance(launcher).model.modelDbController.db
            pages.addAll(WidgetStackDb.readPages(db, stackInfo.id))
            WidgetStackDb.deletePages(db, stackInfo.id)
        }
        stackInfo.pendingPages?.let { pending ->
            pending.forEach { page ->
                if (pages.none { it.appWidgetId == page.appWidgetId }) pages.add(page)
            }
        }
        pages.forEach { page ->
            if (page.isIconGroup && page.groupId > 0) {
                runCatching { app.lawnchair.slingshot.home.IconGroupDb.deleteGroup(launcher, page.groupId) }
            }
            if (page.appWidgetId > 0) {
                runCatching { holder.deleteAppWidgetId(page.appWidgetId) }
            }
        }
        launcher.modelWriter.deleteItemFromDatabase(stackInfo, reason)
    }

    /** Resizes a stack after checking that the new cells are free. */
    fun resizeStack(launcher: Launcher, view: WidgetStackView, newSpanX: Int, newSpanY: Int): Boolean {
        val info = view.stackInfo
        val cellLayout = view.parent?.parent as? com.android.launcher3.CellLayout ?: return false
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

    fun findStackView(launcher: Launcher, stackId: Int): WidgetStackView? =
        stackViews(launcher).firstOrNull { (it.tag as? WidgetStackInfo)?.id == stackId }

    private fun stackViews(launcher: Launcher): List<WidgetStackView> {
        val result = ArrayList<WidgetStackView>()
        val ws = launcher.workspace
        val screens = ws.screenOrder
        for (i in 0 until screens.size()) {
            val layout = ws.getScreenWithId(screens.get(i)) ?: continue
            val container = layout.shortcutsAndWidgets ?: continue
            for (j in 0 until container.childCount) {
                val child = container.getChildAt(j)
                if (child is WidgetStackView && child.tag is WidgetStackInfo) {
                    result.add(child)
                }
            }
        }
        return result
    }

    fun refreshAll(launcher: Launcher) {
        stackViews(launcher).forEach { it.refreshPages() }
    }

    fun onPageConfigured(launcher: Launcher, resultCode: Int) {
        stackViews(launcher).forEach { it.onConfigureResult(resultCode) }
    }

    private fun stackSummaries(launcher: Launcher): List<StackSummary> {
        val result = ArrayList<StackSummary>()
        try {
            val db = LauncherAppState.getInstance(launcher).model.modelDbController.db
            db.query(
                Favorites.TABLE_NAME,
                arrayOf(Favorites._ID, Favorites.TITLE, Favorites.SPANX, Favorites.SPANY),
                Favorites.ITEM_TYPE + " = ?",
                arrayOf(Favorites.ITEM_TYPE_WIDGET_STACK.toString()),
                null,
                null,
                Favorites._ID + " ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    val title = cursor.getString(1) ?: ""
                    val label = title.ifBlank { launcher.getString(R.string.slingshot_stack_title) }
                    val pageCount = WidgetStackDb.readPages(db, id).size
                    result.add(StackSummary(id, label, cursor.getInt(2), cursor.getInt(3), pageCount))
                }
            }
        } catch (_: Throwable) {
            // No stacks if the database is not ready.
        }
        return result
    }

    /** Finds a free block for a (spanX, spanY) stack on the current screen, else any screen. */
    private fun findSpaceForStack(launcher: Launcher, spanX: Int, spanY: Int): Pair<Int, IntArray>? {
        val ws = launcher.workspace
        val screens = ws.screenOrder
        if (screens.isEmpty()) return null
        val coords = IntArray(2)
        val current = ws.currentPage.coerceIn(0, screens.size() - 1)
        val order = ArrayList<Int>()
        order.add(current)
        for (i in 0 until screens.size()) if (i != current) order.add(i)
        for (index in order) {
            val layout = ws.getPageAt(index) as? com.android.launcher3.CellLayout ?: continue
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
