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
package app.lawnchair.slingshot.extras

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.pm.UserCache
import com.android.launcher3.model.data.ItemInfoWithIcon

/** Android 15+ Private Space helpers. The base launcher already shows the drawer section. */
object PrivateSpaceSupport {
    const val PERMISSION = "android.permission.ACCESS_HIDDEN_PROFILES"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Finds the Private Space user handle, if the phone has Private Space turned on. */
    fun privateUser(context: Context): UserHandle? {
        if (Build.VERSION.SDK_INT < 35) return null
        val um = context.getSystemService(UserManager::class.java) ?: return null
        return runCatching {
            UserCache.INSTANCE.get(context).userProfiles
                .firstOrNull { user ->
                    um.javaClass.methods.any { m ->
                        m.name == "isPrivateProfile" &&
                            m.parameterTypes.size == 1 &&
                            m.parameterTypes[0] == UserHandle::class.java &&
                            runCatching { m.invoke(um, user) as? Boolean == true }.getOrDefault(false)
                    }
                }
        }.getOrNull()
    }

    /** True while the Private Space is locked or hidden. */
    fun isLocked(context: Context): Boolean {
        val user = privateUser(context) ?: return false
        val um = context.getSystemService(UserManager::class.java) ?: return false
        return runCatching { um.isQuietModeEnabled(user) }.getOrDefault(false)
    }

    /** While locked, private apps never reach the local search results. */
    fun filterSearchApps(context: Context, apps: List<AppInfo>): List<AppInfo> {
        if (Build.VERSION.SDK_INT < 35) return apps
        val user = privateUser(context) ?: return apps
        if (!isLocked(context)) return apps
        return apps.filterNot { it.user == user }
    }

    /** Plain description of the current state for the settings screen. */
    fun stateText(context: Context): String {
        if (Build.VERSION.SDK_INT < 35) return "Private Space needs Android 15 or newer."
        val user = privateUser(context) ?: return "Private Space is not set up on this phone."
        return if (isLocked(context)) {
            "Private Space is locked. Its apps are hidden from the drawer and from search."
        } else {
            "Private Space is unlocked. Its apps show in their own drawer section."
        }
    }
}

/** Archived and paused app labels. */
object AppStates {
    fun isPaused(info: ItemInfoWithIcon): Boolean {
        val paused = ItemInfoWithIcon.FLAG_DISABLED_QUIET_USER or
            ItemInfoWithIcon.FLAG_DISABLED_SUSPENDED
        return (info.runtimeStatusFlags and paused) != 0
    }

    fun cloudBadge(info: ItemInfoWithIcon): String? = if (info.isArchived()) "\u2601" else null

    fun iconAlpha(info: ItemInfoWithIcon): Float = when {
        info.isArchived() -> 0.7f
        isPaused(info) -> 0.4f
        else -> 1f
    }
}

/** Tablet and foldable layout model. Real window switching still needs a foldable device. */
enum class LayoutMode { COVER, INNER, LANDSCAPE }

data class GridSpec(val columns: Int, val rows: Int)

data class AdaptiveLayoutSet(
    val cover: GridSpec = GridSpec(4, 5),
    val inner: GridSpec = GridSpec(5, 5),
    val landscape: GridSpec = GridSpec(6, 5),
) {
    fun specFor(mode: LayoutMode): GridSpec = when (mode) {
        LayoutMode.COVER -> cover
        LayoutMode.INNER -> inner
        LayoutMode.LANDSCAPE -> landscape
    }
}

object AdaptiveLayouts {
    fun defaults(): AdaptiveLayoutSet = AdaptiveLayoutSet()

    fun modeFor(widthDp: Int, heightDp: Int, folded: Boolean): LayoutMode = when {
        widthDp > heightDp -> LayoutMode.LANDSCAPE
        folded -> LayoutMode.COVER
        else -> LayoutMode.INNER
    }

    fun specFor(widthDp: Int, heightDp: Int, folded: Boolean, set: AdaptiveLayoutSet = defaults()) =
        set.specFor(modeFor(widthDp, heightDp, folded))
}

/** Centre page choices for home screen parking. */
object CentrePage {
    const val HOME = "home"
    const val APP_DRAWER = "app_drawer"
    const val SEARCH = "search"

    fun normalise(value: String?): String = when (value) {
        APP_DRAWER, SEARCH, HOME -> value!!
        else -> if (value.isNullOrBlank()) HOME else value
    }
}

/** One home screen widget placement, used by Restore in place. */
data class WidgetPlacement(
    val container: Int,
    val screen: Int,
    val cellX: Int,
    val cellY: Int,
    val spanX: Int,
    val spanY: Int,
    val provider: String,
    val widgetId: Int,
)

object RestoreInPlacePolicy {
    private fun key(p: WidgetPlacement): String =
        "${p.container}:${p.screen}:${p.cellX}:${p.cellY}:${p.spanX}:${p.spanY}:${p.provider}"

    /**
     * Matches backup widget ids with widget ids that are already bound on this phone at the same
     * place and provider. Only one-to-one matches are returned, and a target id is never reused
     * twice or collides with another widget id that stays from the backup.
     */
    fun mapping(backup: List<WidgetPlacement>, current: List<WidgetPlacement>): Map<Int, Int> {
        val backupIds = backup.map { it.widgetId }.toSet()
        val usedTargets = HashSet<Int>()
        val result = LinkedHashMap<Int, Int>()
        val currentByKey = current.groupBy { key(it) }
        for (item in backup) {
            if (item.widgetId in result) continue
            val match = currentByKey[key(item)].orEmpty()
                .firstOrNull { it.widgetId !in usedTargets && it.widgetId !in backupIds }
                ?: continue
            usedTargets += match.widgetId
            result[item.widgetId] = match.widgetId
        }
        return result
    }
}

/** State of the optional in-place restore checkbox. */
object RestoreInPlace {
    @Volatile
    var lastMappedCount: Int = 0
}
