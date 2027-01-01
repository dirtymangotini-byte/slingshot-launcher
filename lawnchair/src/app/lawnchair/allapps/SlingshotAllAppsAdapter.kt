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
package app.lawnchair.allapps

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.slingshot.SlingshotDialogs
import app.lawnchair.ui.preferences.PreferenceActivity
import app.lawnchair.ui.preferences.navigation.SlingshotOrganiseDrawer
import app.lawnchair.slingshot.categories.AppCategories
import app.lawnchair.slingshot.categories.CategorySort
import app.lawnchair.slingshot.categories.GroupStore
import app.lawnchair.slingshot.extras.ManualOrderStore
import app.lawnchair.slingshot.categories.CategoryDrop
import app.lawnchair.slingshot.categories.DrawerTabOrder
import app.lawnchair.slingshot.categories.SlingshotFlowerLayoutManager
import app.lawnchair.slingshot.extras.AppStates
import com.android.launcher3.BubbleTextView
import com.android.launcher3.DeviceProfile
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsGridAdapter
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.search.SearchAdapterProvider
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.views.ActivityContext

/**
 * App drawer adapter with extra full-width rows:
 * - "Most used" and "Predicted" rows at the top (1.2.0).
 * - Category header rows and the category bar (1.9.0).
 * It also hands out the flower grid layout manager when the flower grid setting is on.
 */
class SlingshotAllAppsAdapter<T>(
    activityContext: T,
    inflater: LayoutInflater,
    apps: AlphabeticalAppsList<T>,
    adapterProvider: SearchAdapterProvider<*>,
) : AllAppsGridAdapter<T>(activityContext, inflater, apps, adapterProvider)
    where T : Context, T : ActivityContext {

    private val prefs = PreferenceManager.getInstance(activityContext)
    private val categoryPager = apps as? CategoryPager

    // Nullable because the parent constructor calls setAppsPerRow() before this field is
    // initialized. It is created in the init block right after the parent constructor.
    private var flowerManager: SlingshotFlowerLayoutManager? = null

    init {
        val manager = SlingshotFlowerLayoutManager(activityContext)
        manager.columns = SlingshotFlowerLayoutManager.columnsForAppsPerRow(
            activityContext.getDeviceProfile().numShownAllAppsColumns,
        )
        flowerManager = manager
    }

    /** Slingshot: drag apps onto a category header or tab to move them (2.0.1). */
    private var categoryMoveMode = false

    /** Moves one tab chip to the place of another chip in the shared tab order. */
    private fun startTabDrag(view: View, tabId: String, title: String) {
        val clip = ClipData.newPlainText(TAB_DRAG_LABEL, tabId)
        view.startDragAndDrop(clip, View.DragShadowBuilder(view), title, 0)
        Toast.makeText(mActivityContext, R.string.slingshot_tab_drag_hint, Toast.LENGTH_SHORT).show()
    }

    /** Drop target for a tab chip: a dragged tab moves here; a dragged app changes category here. */
    private fun attachTabDropListener(view: View, tabId: String, label: String, categoryId: String?) {
        view.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> {
                    val clipLabel = event.clipDescription?.label?.toString()
                    clipLabel == TAB_DRAG_LABEL || clipLabel == CATEGORY_DRAG_LABEL
                }
                DragEvent.ACTION_DRAG_ENTERED -> {
                    view.alpha = 0.6f
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    view.alpha = 1f
                    true
                }
                DragEvent.ACTION_DROP -> {
                    view.alpha = 1f
                    val which = event.clipDescription?.label?.toString()
                    val itemText = event.clipData?.getItemAt(0)?.text?.toString()
                    when {
                        which == TAB_DRAG_LABEL -> {
                            if (!itemText.isNullOrBlank() && itemText != tabId) {
                                GroupStore.moveTabTo(mActivityContext, itemText, tabId)
                                @Suppress("NotifyDataSetChanged")
                                notifyDataSetChanged()
                                Toast.makeText(
                                    mActivityContext,
                                    mActivityContext.getString(R.string.slingshot_tab_moved, label),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            true
                        }
                        which == CATEGORY_DRAG_LABEL -> {
                            if (categoryId != null && CategoryDrop.applyDrop(mActivityContext, itemText, categoryId)) {
                                val appTitle = (event.localState as? String)?.takeIf { it.isNotBlank() }
                                    ?: itemText.orEmpty()
                                val categoryLabel = GroupStore.group(mActivityContext, categoryId)
                                    ?.let { GroupStore.label(mActivityContext, it) } ?: categoryId
                                Toast.makeText(
                                    mActivityContext,
                                    mActivityContext.getString(
                                        R.string.slingshot_category_drag_moved,
                                        appTitle,
                                        categoryLabel,
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                categoryMoveMode = false
                                @Suppress("NotifyDataSetChanged")
                                notifyDataSetChanged()
                            }
                            true
                        }
                        else -> false
                    }
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    view.alpha = 1f
                    true
                }
                else -> true
            }
        }
    }

    private fun toggleCategoryMoveMode() {
        categoryMoveMode = !categoryMoveMode
        val message = if (categoryMoveMode) {
            R.string.slingshot_category_drag_hint
        } else {
            R.string.slingshot_category_drag_off
        }
        Toast.makeText(mActivityContext, message, Toast.LENGTH_SHORT).show()
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    private fun startCategoryDrag(view: View, componentKey: String, title: String) {
        val clip = ClipData.newPlainText(CATEGORY_DRAG_LABEL, componentKey)
        view.startDragAndDrop(clip, View.DragShadowBuilder(view), title, 0)
    }

    /** Slingshot 2.0.33: long press in Custom sort enters edit mode, then drag reorders. */
    private var manualMoveMode = false

    private fun startManualDrag(view: View, componentKey: String, title: String) {
        val clip = ClipData.newPlainText(MANUAL_DRAG_LABEL, componentKey)
        view.startDragAndDrop(clip, View.DragShadowBuilder(view), title, 0)
    }

    private fun attachManualDropListener(view: View, targetKey: String) {
        view.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    view.alpha = 0.6f
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    view.alpha = 1f
                    true
                }
                DragEvent.ACTION_DROP -> {
                    view.alpha = 1f
                    val fromKey = event.clipData?.getItemAt(0)?.text?.toString()
                    if (!fromKey.isNullOrBlank()) {
                        val allKeys = mApps.adapterItems.mapNotNull {
                            (it.itemInfo as? AppInfo)?.toComponentKey()?.toString()
                        }.distinct()
                        ManualOrderStore.move(mActivityContext, fromKey, targetKey, allKeys)
                        @Suppress("NotifyDataSetChanged")
                        notifyDataSetChanged()
                        Toast.makeText(mActivityContext, R.string.slingshot_manual_order_moved, Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    view.alpha = 1f
                    true
                }
                else -> true
            }
        }
    }

    private fun attachCategoryDropListener(view: View, categoryId: String, title: String) {
        view.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    view.alpha = 0.6f
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    view.alpha = 1f
                    true
                }
                DragEvent.ACTION_DROP -> {
                    view.alpha = 1f
                    val key = event.clipData?.getItemAt(0)?.text?.toString()
                    if (CategoryDrop.applyDrop(mActivityContext, key, categoryId)) {
                        val appTitle = (event.localState as? String)?.takeIf { it.isNotBlank() } ?: key.orEmpty()
                        val label = GroupStore.group(mActivityContext, categoryId)
                            ?.let { GroupStore.label(mActivityContext, it) } ?: categoryId
                        Toast.makeText(
                            mActivityContext,
                            mActivityContext.getString(R.string.slingshot_category_drag_moved, appTitle, label),
                            Toast.LENGTH_SHORT,
                        ).show()
                        categoryMoveMode = false
                        @Suppress("NotifyDataSetChanged")
                        notifyDataSetChanged()
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    view.alpha = 1f
                    true
                }
                else -> false
            }
        }
    }

    /** A list that can change the category shown on a category page. */
    interface CategoryPager {
        fun selectCategory(categoryId: String)
    }

    /** The layout manager for the main drawer: flower grid when on, normal grid otherwise. */
    fun resolveLayoutManager(profile: DeviceProfile): RecyclerView.LayoutManager {
        val manager = flowerManager
        if (prefs.flowerGrid.get() && manager != null) {
            manager.columns = SlingshotFlowerLayoutManager.columnsForAppsPerRow(profile.numShownAllAppsColumns)
            manager.iconRowHeightPx = profile.allAppsProfile.cellHeightPx
            return manager
        }
        return super.getLayoutManager()
    }

    override fun setAppsPerRow(appsPerRow: Int) {
        super.setAppsPerRow(appsPerRow)
        // AllAppsGridAdapter's constructor calls this before our fields exist, so
        // flowerManager can still be null here. The init block then applies the same
        // column count. Later calls (for example on a grid change) update it directly.
        flowerManager?.columns = SlingshotFlowerLayoutManager.columnsForAppsPerRow(appsPerRow)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseAllAppsAdapter.ViewHolder {
        when (viewType) {
            VIEW_TYPE_SLINGSHOT_ROW -> {
                val view = mLayoutInflater.inflate(R.layout.slingshot_all_apps_row, parent, false)
                return BaseAllAppsAdapter.ViewHolder(view)
            }
            VIEW_TYPE_CATEGORY_HEADER -> {
                val view = mLayoutInflater.inflate(R.layout.slingshot_category_header, parent, false)
                return BaseAllAppsAdapter.ViewHolder(view)
            }
            VIEW_TYPE_CATEGORY_BAR -> {
                val view = mLayoutInflater.inflate(R.layout.slingshot_category_bar, parent, false)
                return BaseAllAppsAdapter.ViewHolder(view)
            }
        }
        return super.onCreateViewHolder(parent, viewType)
    }

    override fun onBindViewHolder(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        when (holder.itemViewType) {
            VIEW_TYPE_SLINGSHOT_ROW -> bindUsageRow(holder, position)
            VIEW_TYPE_CATEGORY_HEADER -> bindCategoryHeader(holder, position)
            VIEW_TYPE_CATEGORY_BAR -> bindCategoryBar(holder, position)
            else -> {
                super.onBindViewHolder(holder, position)
                // In drag mode, a long press on an app starts a category drag instead of the
                // normal popup menu. Outside drag mode the normal long-press menu stays.
                if (holder.itemViewType == BaseAllAppsAdapter.VIEW_TYPE_ICON) {
                    // Slingshot 2.0.33: cloud badge on archived apps, grey paused apps.
                    val boundApp = mApps.adapterItems.getOrNull(position)?.itemInfo as? AppInfo
                    val icon = holder.itemView as? BubbleTextView
                    if (boundApp != null && icon != null) {
                        icon.alpha = AppStates.iconAlpha(boundApp)
                        AppStates.cloudBadge(boundApp)?.let { cloud ->
                            icon.text = "${boundApp.title} $cloud"
                        }
                    }
                    val sort = GroupStore.sort(mActivityContext)
                    if (sort == CategorySort.CUSTOM) {
                        categoryMoveMode = false
                        if (boundApp != null) {
                            val key = boundApp.toComponentKey().toString()
                            val title = boundApp.title?.toString().orEmpty()
                            holder.itemView.setOnLongClickListener { view ->
                                if (!manualMoveMode) {
                                    manualMoveMode = true
                                    Toast.makeText(mActivityContext, R.string.slingshot_manual_order_edit_hint, Toast.LENGTH_SHORT).show()
                                } else {
                                    startManualDrag(view, key, title)
                                }
                                true
                            }
                            attachManualDropListener(holder.itemView, key)
                        }
                    } else if (categoryMoveMode) {
                        manualMoveMode = false
                        if (boundApp != null) {
                            val key = boundApp.toComponentKey().toString()
                            val title = boundApp.title?.toString().orEmpty()
                            holder.itemView.setOnLongClickListener { view ->
                                startCategoryDrag(view, key, title)
                                true
                            }
                        }
                    } else {
                        manualMoveMode = false
                        holder.itemView.setOnLongClickListener(mOnIconLongClickListener)
                    }
                }
            }
        }
    }

    private fun bindUsageRow(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? SlingshotRowAdapterItem ?: return
        val title = holder.itemView.findViewById<TextView>(R.id.slingshot_row_title)
        val container = holder.itemView.findViewById<LinearLayout>(R.id.slingshot_row_apps)
        title.text = item.rowTitle
        val action = holder.itemView.findViewById<TextView>(R.id.slingshot_row_action)
        if (item.actionLabel != null && item.onAction != null) {
            action.text = item.actionLabel
            action.visibility = View.VISIBLE
            action.setOnClickListener {
                runCatching { item.onAction.invoke() }
            }
        } else {
            action.text = ""
            action.visibility = View.GONE
            action.setOnClickListener(null)
        }
        container.removeAllViews()

        val profile = mActivityContext.deviceProfile
        val cellHeight = profile.allAppsProfile.cellHeightPx
        val iconLayout = if (profile.inv.enableTwoLinesInAllApps) {
            R.layout.all_apps_icon_twoline
        } else {
            R.layout.all_apps_icon
        }
        item.apps.forEachIndexed { index, app ->
            val cell = LinearLayout(mActivityContext)
            cell.orientation = LinearLayout.VERTICAL
            cell.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val icon = mLayoutInflater.inflate(iconLayout, cell, false) as BubbleTextView
            icon.setLongPressTimeoutFactor(1f)
            icon.setOnClickListener(mOnIconClickListener)
            icon.setOnLongClickListener(mOnIconLongClickListener)
            icon.setOnFocusChangeListener(mIconFocusListener)
            icon.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, cellHeight)
            icon.reset()
            icon.applyFromApplicationInfo(app)
            icon.alpha = AppStates.iconAlpha(app)
            AppStates.cloudBadge(app)?.let { cloud -> icon.text = "${app.title} $cloud" }
            cell.addView(icon)
            // 2.0.23: no explanatory line under predicted or most-used apps.
            container.addView(cell)
        }
    }

    private fun bindCategoryHeader(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? CategoryHeaderAdapterItem ?: return
        val title = holder.itemView.findViewById<TextView>(R.id.slingshot_category_title)
        title.text = item.title
        holder.itemView.setOnLongClickListener {
            toggleCategoryMoveMode()
            true
        }
        attachCategoryDropListener(holder.itemView, item.categoryId, item.title)
    }

    private fun bindCategoryBar(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? CategoryBarAdapterItem ?: return
        val container = holder.itemView.findViewById<LinearLayout>(R.id.slingshot_category_bar_items)
        container.removeAllViews()
        val context = mActivityContext
        val accent = resolveColor(context, android.R.attr.colorAccent, Color.WHITE)
        val textColor = resolveColor(context, android.R.attr.textColorPrimary, Color.WHITE)
        val density = context.resources.displayMetrics.density
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var selectedChip: View? = null
        item.entries.forEach { (id, label) ->
            val selected = id == item.selectedId
            val chip = TextView(context)
            chip.text = label
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            chip.setTextColor(if (selected) Color.WHITE else textColor)
            // Selected state uses bold text and a screen reader label as well as colour.
            chip.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            chip.gravity = Gravity.CENTER
            chip.isSelected = selected
            chip.contentDescription = if (selected) {
                context.getString(R.string.slingshot_tab_selected, label)
            } else {
                label
            }
            chip.setPadding(
                (14 * density).toInt(),
                (10 * density).toInt(),
                (14 * density).toInt(),
                (10 * density).toInt(),
            )
            chip.minimumHeight = (48 * density).toInt()
            chip.minimumWidth = (48 * density).toInt()
            val bg = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(if (selected) accent else 0x22FFFFFF)
            }
            chip.background = bg
            chip.isClickable = true
            chip.setOnClickListener {
                if (!selected) categoryPager?.selectCategory(id)
            }
            val categoryId = if (id in AppCategories.BUILT_IN_ORDER) id else null
            attachTabDropListener(chip, id, label, categoryId)
            // Long-press and release keeps the old "drag apps onto a category" mode.
            // Long-press and drag moves the tab to a new place in the shared tab order.
            var downX = 0f
            var downY = 0f
            var longPressed = false
            var dragging = false
            chip.setOnLongClickListener {
                longPressed = true
                dragging = false
                chip.parent?.requestDisallowInterceptTouchEvent(true)
                true
            }
            chip.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        longPressed = false
                        dragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (longPressed && !dragging) {
                            val dx = event.rawX - downX
                            val dy = event.rawY - downY
                            if (dx * dx + dy * dy > touchSlop * touchSlop) {
                                dragging = true
                                longPressed = false
                                view.isPressed = false
                                view.parent?.requestDisallowInterceptTouchEvent(false)
                                startTabDrag(view, id, label)
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                        if (longPressed && !dragging && event.actionMasked == MotionEvent.ACTION_UP) {
                            toggleCategoryMoveMode()
                        }
                        longPressed = false
                    }
                }
                false
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.marginEnd = (8 * density).toInt()
            container.addView(chip, lp)
            if (selected) selectedChip = chip
        }
        // Fixed overflow / quick jump chip with a searchable tab list and Add tab entry.
        val overflow = holder.itemView.findViewById<TextView>(R.id.slingshot_category_bar_overflow)
        if (overflow != null) {
            overflow.setTextColor(textColor)
            overflow.contentDescription = context.getString(R.string.slingshot_tabs_dialog_title)
            overflow.background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(0x22FFFFFF)
            }
            overflow.isClickable = true
            overflow.setOnClickListener { showTabsDialog(item.entries, item.selectedId) }
        }

        // Scroll the tab row so the selected tab is shown after a swipe or a tab change.
        val scroller = holder.itemView.findViewById<android.widget.HorizontalScrollView>(
            R.id.slingshot_category_bar_scroller,
        )
        if (scroller != null) {
            scroller.isHorizontalFadingEdgeEnabled = true
            scroller.fadingEdgeLength = (24 * density).toInt()
        }
        val target = selectedChip
        if (scroller != null && target != null) {
            scroller.post {
                val visibleStart = scroller.scrollX
                val visibleEnd = scroller.scrollX + scroller.width -
                    scroller.paddingLeft - scroller.paddingRight
                if (target.left < visibleStart || target.right > visibleEnd) {
                    val left = target.left - (scroller.width - target.width) / 2
                    scroller.smoothScrollTo(left.coerceAtLeast(0), 0)
                }
            }
        }
    }

    /** Searchable overflow tab list for quick jumps, with an Add tab entry. */
    private fun showTabsDialog(entries: List<Pair<String, String>>, selectedId: String) {
        val context = mActivityContext
        val density = context.resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * density).toInt(), pad, 0)
        }
        val search = EditText(context).apply {
            hint = context.getString(R.string.slingshot_tabs_search)
            isSingleLine = true
            contentDescription = context.getString(R.string.slingshot_tabs_search)
        }
        content.addView(search)
        val rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val rows = ArrayList<Triple<TextView, String, String>>()
        entries.forEach { (id, label) ->
            val row = TextView(context).apply {
                text = if (id == selectedId) "\u2713 $label" else label
                textSize = 16f
                setPadding(0, (12 * density).toInt(), 0, (12 * density).toInt())
                minimumHeight = (48 * density).toInt()
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                contentDescription = if (id == selectedId) {
                    context.getString(R.string.slingshot_tab_selected, label)
                } else {
                    label
                }
            }
            rows += Triple(row, id, label)
            rowsContainer.addView(row)
        }
        val scroll = ScrollView(context).apply { addView(rowsContainer) }
        content.addView(scroll)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim()?.lowercase().orEmpty()
                rows.forEach { (row, _, label) ->
                    row.visibility = if (query.isEmpty() || label.lowercase().contains(query)) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                }
            }
        })
        val dialog = SlingshotDialogs.builder(context)
            .setTitle(R.string.slingshot_tabs_dialog_title)
            .setView(content)
            .setPositiveButton(R.string.slingshot_tabs_add) { _, _ ->
                val intent = PreferenceActivity.createIntent(context, SlingshotOrganiseDrawer).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { context.startActivity(intent) }
            }
            .setNegativeButton(R.string.slingshot_groups_cancel, null)
            .create()
        rows.forEach { (row, id, _) ->
            row.setOnClickListener {
                if (id != selectedId) categoryPager?.selectCategory(id)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun resolveColor(context: Context, attr: Int, fallback: Int): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(attr, tv, true)) {
            if (tv.resourceId != 0) context.getColor(tv.resourceId) else tv.data
        } else {
            fallback
        }
    }

    /** Adapter item for one full-width usage row. */
    class SlingshotRowAdapterItem(
        val rowTitle: String,
        val apps: List<AppInfo>,
        val reasons: List<String> = emptyList(),
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null,
    ) : AdapterItem(VIEW_TYPE_SLINGSHOT_ROW) {

        override fun isSameAs(other: AdapterItem?): Boolean =
            other is SlingshotRowAdapterItem && other.rowTitle == rowTitle

        override fun isContentSame(other: AdapterItem?): Boolean {
            if (other !is SlingshotRowAdapterItem) return false
            return rowTitle == other.rowTitle &&
                actionLabel == other.actionLabel &&
                reasons == other.reasons &&
                apps.map { it.componentName to it.user } ==
                other.apps.map { it.componentName to it.user }
        }
    }

    /** One full-width category section header in the drawer. */
    class CategoryHeaderAdapterItem(
        val categoryId: String,
        val title: String,
    ) : AdapterItem(VIEW_TYPE_CATEGORY_HEADER) {

        override fun isSameAs(other: AdapterItem?): Boolean = other is CategoryHeaderAdapterItem

        override fun isContentSame(other: AdapterItem?): Boolean =
            other is CategoryHeaderAdapterItem && other.categoryId == categoryId && other.title == title
    }

    /** The full-width category bar at the top of a category page. */
    class CategoryBarAdapterItem(
        val entries: List<Pair<String, String>>,
        val selectedId: String,
    ) : AdapterItem(VIEW_TYPE_CATEGORY_BAR) {

        override fun isSameAs(other: AdapterItem?): Boolean = other is CategoryBarAdapterItem

        override fun isContentSame(other: AdapterItem?): Boolean =
            other is CategoryBarAdapterItem && other.entries == entries && other.selectedId == selectedId
    }

    companion object {
        /** Full-width usage row. */
        const val VIEW_TYPE_SLINGSHOT_ROW = 1 shl 12
        const val PREDICTION_DATA_URI = "lawnchair://settings/slingshot-predictions"

        /** Opens the Slingshot prediction data screen from the Predicted row. */
        fun openPredictionData(context: Context) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PREDICTION_DATA_URI)).apply {
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        /** Full-width category header. */
        const val VIEW_TYPE_CATEGORY_HEADER = 1 shl 14

        /** Full-width category tab bar. */
        const val VIEW_TYPE_CATEGORY_BAR = 1 shl 15

        private const val CATEGORY_DRAG_LABEL = "slingshot_category"
        private const val TAB_DRAG_LABEL = "slingshot_tab"
        private const val MANUAL_DRAG_LABEL = "slingshot_manual_drawer_order"
    }
}
