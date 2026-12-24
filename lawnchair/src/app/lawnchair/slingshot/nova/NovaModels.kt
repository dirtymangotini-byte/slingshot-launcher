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
package app.lawnchair.slingshot.nova

/** One row of Nova's `favorites` table, read without any Android dependency. */
data class NovaFavoriteRow(
    val id: Int,
    val title: String?,
    val intent: String?,
    val container: Int,
    val screen: Int,
    val cellX: Double,
    val cellY: Double,
    val spanX: Double,
    val spanY: Double,
    val itemType: Int,
    val appWidgetProvider: String?,
    val icon: ByteArray?,
    val appWidgetId: Int = -1,
    val profileId: Long = -1,
    val rank: Int = 0,
    val options: Int = 0,
    /** Nova per-icon swipe actions (same `Label$#Intent;...;end` format as gestures). */
    val flingUpIntent: String? = null,
    val flingDownIntent: String? = null,
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = id
}

/** One row for Lawnchair's `favorites` table. */
data class LawnchairFavoriteRow(
    val id: Int,
    val title: String?,
    val intent: String?,
    val container: Int,
    val screen: Int,
    val cellX: Int,
    val cellY: Int,
    val spanX: Int,
    val spanY: Int,
    val itemType: Int,
    val appWidgetProvider: String?,
    val icon: ByteArray?,
    val rank: Int,
    val options: Int,
    val deepShortcutPackage: String? = null,
    val deepShortcutId: String? = null,
)

/** One per-app icon swipe action decoded from a Nova favorites row. */
data class NovaSwipeAction(
    /** Flattened component, e.g. `com.android.chrome/com.google.android.apps.chrome.Main`. */
    val component: String,
    /** Serialized Lawnchair gesture handler for swipe up, or null. */
    val upHandler: String? = null,
    /** Serialized Lawnchair gesture handler for swipe down, or null. */
    val downHandler: String? = null,
)

/** One drawer group header read from Nova's `drawer_groups` table. */
data class NovaDrawerGroupRow(
    val id: Int,
    val title: String,
    val groupType: String,
    val hideApps: Boolean,
    /** Nova `drawer_groups.flags`; bit 128 marks a smart folder Nova made itself. */
    val flags: Int = 0,
)

/** Nova `drawer_groups.flags` bit for a smart folder that Nova generated itself. */
const val NOVA_AUTO_FOLDER_FLAG = 128

/** One Nova drawer tab or drawer folder, ready to import as an Slingshot drawer folder. */
data class NovaDrawerTab(
    val title: String,
    val groupType: String,
    /** Flattened components (`pkg/cls`) of the apps in this tab or folder. */
    val components: List<String>,
)

/**
 * Result of mapping Nova rows to Lawnchair rows.
 * Every skipped item is counted so the import report can be honest.
 */
data class NovaLayoutResult(
    val rows: List<LawnchairFavoriteRow>,
    val appCount: Int,
    val widgetCount: Int,
    val folderCount: Int,
    val shortcutCount: Int,
    val deepShortcutCount: Int,
    val skippedNovaOwn: Int,
    val skippedUnknown: Int,
    val skippedDrawerGroup: Int,
    /** Nova Settings and Nova Actions shortcuts that now point at Slingshot. */
    val mappedNovaShortcuts: Int = 0,
    /** Per-app icon swipe actions found in the Nova rows. */
    val swipeActions: List<NovaSwipeAction> = emptyList(),
)
