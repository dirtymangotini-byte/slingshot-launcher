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

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.slingshot.categories.SlingshotFlowerLayoutManager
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
    private val flowerManager = SlingshotFlowerLayoutManager(activityContext)
    private val categoryPager = apps as? CategoryPager

    /** A list that can change the category shown on a category page. */
    interface CategoryPager {
        fun selectCategory(categoryId: String)
    }

    /** The layout manager for the main drawer: flower grid when on, normal grid otherwise. */
    fun resolveLayoutManager(profile: DeviceProfile): RecyclerView.LayoutManager {
        if (prefs.flowerGrid.get()) {
            flowerManager.columns = (profile.numShownAllAppsColumns + 1).coerceAtLeast(3)
            flowerManager.iconRowHeightPx = profile.allAppsProfile.cellHeightPx
            return flowerManager
        }
        return super.getLayoutManager()
    }

    override fun setAppsPerRow(appsPerRow: Int) {
        super.setAppsPerRow(appsPerRow)
        flowerManager.columns = (appsPerRow + 1).coerceAtLeast(3)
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
            else -> super.onBindViewHolder(holder, position)
        }
    }

    private fun bindUsageRow(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? SlingshotRowAdapterItem ?: return
        val title = holder.itemView.findViewById<TextView>(R.id.slingshot_row_title)
        val container = holder.itemView.findViewById<LinearLayout>(R.id.slingshot_row_apps)
        title.text = item.rowTitle
        container.removeAllViews()

        val profile = mActivityContext.deviceProfile
        val cellHeight = profile.allAppsProfile.cellHeightPx
        val iconLayout = if (profile.inv.enableTwoLinesInAllApps) {
            R.layout.all_apps_icon_twoline
        } else {
            R.layout.all_apps_icon
        }
        item.apps.forEach { app ->
            val icon = mLayoutInflater.inflate(iconLayout, container, false) as BubbleTextView
            icon.setLongPressTimeoutFactor(1f)
            icon.setOnClickListener(mOnIconClickListener)
            icon.setOnLongClickListener(mOnIconLongClickListener)
            icon.setOnFocusChangeListener(mIconFocusListener)
            icon.layoutParams = LinearLayout.LayoutParams(0, cellHeight, 1f)
            icon.reset()
            icon.applyFromApplicationInfo(app)
            container.addView(icon)
        }
    }

    private fun bindCategoryHeader(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? CategoryHeaderAdapterItem ?: return
        val title = holder.itemView.findViewById<TextView>(R.id.slingshot_category_title)
        title.text = item.title
    }

    private fun bindCategoryBar(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        val item = mApps.adapterItems.getOrNull(position) as? CategoryBarAdapterItem ?: return
        val container = holder.itemView.findViewById<LinearLayout>(R.id.slingshot_category_bar_items)
        container.removeAllViews()
        val context = mActivityContext
        val accent = resolveColor(context, android.R.attr.colorAccent, Color.WHITE)
        val textColor = resolveColor(context, android.R.attr.textColorPrimary, Color.WHITE)
        item.entries.forEach { (id, label) ->
            val selected = id == item.selectedId
            val chip = TextView(context)
            chip.text = label
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            chip.setTextColor(if (selected) Color.WHITE else textColor)
            chip.gravity = Gravity.CENTER
            chip.setPadding(
                (14 * context.resources.displayMetrics.density).toInt(),
                (7 * context.resources.displayMetrics.density).toInt(),
                (14 * context.resources.displayMetrics.density).toInt(),
                (7 * context.resources.displayMetrics.density).toInt(),
            )
            val bg = GradientDrawable().apply {
                cornerRadius = 20f * context.resources.displayMetrics.density
                setColor(if (selected) accent else 0x22FFFFFF)
            }
            chip.background = bg
            chip.isClickable = true
            chip.setOnClickListener {
                if (!selected) categoryPager?.selectCategory(id)
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.marginEnd = (8 * context.resources.displayMetrics.density).toInt()
            container.addView(chip, lp)
        }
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
    ) : AdapterItem(VIEW_TYPE_SLINGSHOT_ROW) {

        override fun isSameAs(other: AdapterItem?): Boolean =
            other is SlingshotRowAdapterItem && other.rowTitle == rowTitle

        override fun isContentSame(other: AdapterItem?): Boolean {
            if (other !is SlingshotRowAdapterItem) return false
            return rowTitle == other.rowTitle &&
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

        /** Full-width category header. */
        const val VIEW_TYPE_CATEGORY_HEADER = 1 shl 14

        /** Full-width category tab bar. */
        const val VIEW_TYPE_CATEGORY_BAR = 1 shl 15
    }
}
