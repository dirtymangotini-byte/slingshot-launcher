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

import kotlin.math.abs

/** State bits stored per stack page in `widget_stack_pages.state`. */
object StackPageState {
    const val READY = 0

    /** The provider is installed and bound, but its configuration activity still has to run. */
    const val NEEDS_SETUP = 1

    /** Restored from a backup: the widget id has to be allocated and bound again. */
    const val NEEDS_BIND = 2
}

/** Page kinds stored in `widget_stack_pages.kind`. */
object StackPageKind {
    const val WIDGET = 0

    /** Slingshot 2.0.7: a home screen icon group shown as a page (apps from `icon_group_apps`). */
    const val ICON_GROUP = 1
}

/** One page of a widget stack. */
data class StackPage(
    val appWidgetId: Int = -1,
    val provider: String = "",
    val label: String = "",
    val state: Int = StackPageState.READY,
    val kind: Int = StackPageKind.WIDGET,
    val groupId: Int = -1,
) {
    val flatProvider: String get() = provider

    val isIconGroup: Boolean get() = kind == StackPageKind.ICON_GROUP
}

/** A page taken out of a stack, and the pages that remain. */
data class StackEject(val page: StackPage, val remaining: List<StackPage>)

/** What a page should show right now. */
enum class StackPageStatus {
    READY,
    NEEDS_BIND,
    NEEDS_SETUP,
    MISSING_PROVIDER,
}

/** Result of looking at a touch on the stack. */
enum class StackGestureDecision {
    /** Not decided yet; keep watching the gesture. */
    WAIT,

    /** The widget keeps the gesture (horizontal, or a vertical scroll inside the widget). */
    IGNORE,

    /** Page the stack. */
    PAGE,
}

/**
 * Pure rules for widget stacks. No Android types are used here so the rules can be tested on the
 * JVM.
 *
 * Touch rule (also shown in the stack editor and in the docs):
 * - A mostly horizontal gesture always goes to the widget, so horizontal sliders and carousels work.
 * - A gesture that starts on a child that can scroll vertically always goes to the widget, so lists
 *   and scroll views keep scrolling. The user can page the stack from any other part of the widget.
 * - A mostly vertical gesture anywhere else pages the stack. Taps and short moves always reach the
 *   widget, so buttons and sliders still work.
 */
object WidgetStackRules {
    /** Vertical gesture must be at least this much larger than the horizontal one to page. */
    const val VERTICAL_DOMINANCE = 1.5f

    /** Fraction of the stack height that commits a page change on release. */
    const val SETTLE_FRACTION = 0.18f

    fun clampPage(index: Int, count: Int): Int = if (count <= 0) 0 else index.coerceIn(0, count - 1)

    /** Wraps around so swiping past the last page returns to the first page. */
    fun advancePage(current: Int, count: Int, delta: Int): Int {
        if (count <= 0) return 0
        return ((clampPage(current, count) + delta) % count + count) % count
    }

    /** Makes a widget page for an existing, live app widget id. Returns null for a bad id or provider. */
    fun pageForWidget(
        appWidgetId: Int,
        provider: String,
        label: String,
        state: Int = StackPageState.READY,
    ): StackPage? {
        if (appWidgetId <= 0 || provider.isBlank()) return null
        return StackPage(
            appWidgetId = appWidgetId,
            provider = provider,
            label = label,
            state = state,
            kind = StackPageKind.WIDGET,
            groupId = -1,
        )
    }

    /** Makes an icon group page that points at an existing `icon_groups` row. */
    fun pageForGroup(groupId: Int, label: String): StackPage? {
        if (groupId <= 0) return null
        return StackPage(
            appWidgetId = -1,
            provider = "",
            label = label,
            state = StackPageState.READY,
            kind = StackPageKind.ICON_GROUP,
            groupId = groupId,
        )
    }

    /**
     * Takes the page at [index] out of a stack. The widget id and icon group row are kept so
     * the page can become a normal home screen item. Returns null for a bad index.
     */
    fun ejectPage(pages: List<StackPage>, index: Int): StackEject? {
        if (index !in pages.indices) return null
        return StackEject(pages[index], removePage(pages, index))
    }

    fun addPage(pages: List<StackPage>, page: StackPage): List<StackPage> = pages + page

    fun removePage(pages: List<StackPage>, index: Int): List<StackPage> {
        if (index !in pages.indices) return pages
        return pages.filterIndexed { i, _ -> i != index }
    }

    /** Moves the page at [from] to [to] and keeps the other pages in order. */
    fun movePage(pages: List<StackPage>, from: Int, to: Int): List<StackPage> {
        if (from !in pages.indices || pages.isEmpty()) return pages
        val target = to.coerceIn(0, pages.size - 1)
        if (target == from) return pages
        val mutable = pages.toMutableList()
        val page = mutable.removeAt(from)
        mutable.add(target, page)
        return mutable
    }

    /** Re-indexes pages and drops pages with no provider, no label and no icon group. */
    fun normalize(pages: List<StackPage>): List<StackPage> =
        pages.filter {
            it.isIconGroup || it.provider.isNotBlank() || it.label.isNotBlank()
        }

    fun pageStatus(
        page: StackPage,
        providerInstalled: Boolean,
        providerHasConfigActivity: Boolean,
    ): StackPageStatus = when {
        !providerInstalled -> StackPageStatus.MISSING_PROVIDER
        page.state and StackPageState.NEEDS_BIND != 0 -> StackPageStatus.NEEDS_BIND
        page.appWidgetId <= 0 -> StackPageStatus.NEEDS_BIND
        page.state and StackPageState.NEEDS_SETUP != 0 -> StackPageStatus.NEEDS_SETUP
        else -> StackPageStatus.READY
    }

    /** Clear a state flag and return the new state value. */
    fun clearState(state: Int, flag: Int): Int = state and flag.inv()

    fun decideGesture(
        dx: Float,
        dy: Float,
        touchSlop: Float,
        startOnVerticalScrollable: Boolean,
    ): StackGestureDecision {
        // Horizontal gesture: the widget's own horizontal scrolling always wins.
        if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) return StackGestureDecision.IGNORE
        if (abs(dy) <= touchSlop) return StackGestureDecision.WAIT
        if (abs(dy) <= abs(dx) * VERTICAL_DOMINANCE) return StackGestureDecision.WAIT
        // Vertical gesture on a widget list or scroll view: the widget keeps it.
        if (startOnVerticalScrollable) return StackGestureDecision.IGNORE
        return StackGestureDecision.PAGE
    }

    /** +1 goes to the next page (swipe up), -1 to the previous page (swipe down). */
    fun pageDelta(dy: Float, velocityY: Float, minFlingVelocity: Float): Int = when {
        dy <= -1f || velocityY <= -minFlingVelocity -> 1
        dy >= 1f || velocityY >= minFlingVelocity -> -1
        else -> 0
    }

    /** True when a drag of [dy] pixels (or a fling) should change the page on release. */
    fun shouldChangePage(
        dy: Float,
        height: Int,
        velocityY: Float,
        minFlingVelocity: Float,
    ): Boolean {
        if (pageDelta(dy, velocityY, minFlingVelocity) == 0) return false
        if (abs(dy) >= height * SETTLE_FRACTION) return true
        return abs(velocityY) >= minFlingVelocity
    }
}

/** Storage for stack pages. The SQLite implementation is [WidgetStackDb]; tests use memory. */
interface WidgetStackStorage {
    fun read(stackId: Int): List<StackPage>
    fun write(stackId: Int, pages: List<StackPage>)
    fun delete(stackId: Int)
}

/** In-memory storage used by unit tests and as a safe fallback. */
class MemoryWidgetStackStorage : WidgetStackStorage {
    private val stacks = LinkedHashMap<Int, MutableList<StackPage>>()

    override fun read(stackId: Int): List<StackPage> = stacks[stackId]?.toList() ?: emptyList()

    override fun write(stackId: Int, pages: List<StackPage>) {
        stacks[stackId] = pages.toMutableList()
    }

    override fun delete(stackId: Int) {
        stacks.remove(stackId)
    }
}

/**
 * Stack page persistence. Page order is the list order and is written as `rank` by the storage.
 * The current page is stored on the stack item itself (`favorites.options`).
 */
class WidgetStackRepository(private val storage: WidgetStackStorage) {
    fun pages(stackId: Int): List<StackPage> = WidgetStackRules.normalize(storage.read(stackId))

    fun savePages(stackId: Int, pages: List<StackPage>) {
        storage.write(stackId, WidgetStackRules.normalize(pages))
    }

    fun addPage(stackId: Int, page: StackPage): List<StackPage> {
        val pages = WidgetStackRules.addPage(pages(stackId), page)
        savePages(stackId, pages)
        return pages
    }

    fun removePage(stackId: Int, index: Int): List<StackPage> {
        val pages = WidgetStackRules.removePage(pages(stackId), index)
        savePages(stackId, pages)
        return pages
    }

    fun movePage(stackId: Int, from: Int, to: Int): List<StackPage> {
        val pages = WidgetStackRules.movePage(pages(stackId), from, to)
        savePages(stackId, pages)
        return pages
    }

    fun delete(stackId: Int) = storage.delete(stackId)
}
