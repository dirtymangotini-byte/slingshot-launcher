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
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.R
import com.android.launcher3.allapps.AllAppsGridAdapter
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.search.SearchAdapterProvider
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.views.ActivityContext

/**
 * App drawer adapter with two extra full-width rows at the top: "Most used" and "Predicted".
 * The rows use the same icon layout and click handlers as the normal drawer grid.
 */
class SlingshotAllAppsAdapter<T>(
    activityContext: T,
    inflater: LayoutInflater,
    apps: AlphabeticalAppsList<T>,
    adapterProvider: SearchAdapterProvider<*>,
) : AllAppsGridAdapter<T>(activityContext, inflater, apps, adapterProvider)
    where T : Context, T : ActivityContext {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BaseAllAppsAdapter.ViewHolder {
        if (viewType == VIEW_TYPE_SLINGSHOT_ROW) {
            val view = mLayoutInflater.inflate(R.layout.slingshot_all_apps_row, parent, false)
            return BaseAllAppsAdapter.ViewHolder(view)
        }
        return super.onCreateViewHolder(parent, viewType)
    }

    override fun onBindViewHolder(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        if (holder.itemViewType != VIEW_TYPE_SLINGSHOT_ROW) {
            super.onBindViewHolder(holder, position)
            return
        }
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

    companion object {
        /** Not used by the base adapter or the search provider. Full-width row. */
        const val VIEW_TYPE_SLINGSHOT_ROW = 1 shl 11
    }
}
