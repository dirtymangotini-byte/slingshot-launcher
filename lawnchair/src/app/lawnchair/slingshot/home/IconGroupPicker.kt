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

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.widget.Toast
import app.lawnchair.slingshot.SlingshotDialogs
import com.android.launcher3.Launcher
import com.android.launcher3.R

/** Multi-select app picker used to create an icon group or add apps to one. */
object IconGroupPicker {

    private data class PickableApp(val component: String, val label: String)

    fun pickApps(
        launcher: Launcher,
        excludeComponents: Set<String> = emptySet(),
        minCount: Int = IconGroupRules.MIN_APPS,
        onPicked: (List<IconGroupApp>) -> Unit,
    ) {
        val launcherApps = launcher.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val activities = try {
            launcherApps?.getActivityList(null, Process.myUserHandle()) ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
        val pickable = activities
            .filter { it.componentName.flattenToString() !in excludeComponents }
            .map {
                PickableApp(
                    component = it.componentName.flattenToString(),
                    label = (it.label ?: it.applicationInfo.loadLabel(launcher.packageManager)?.toString() ?: "").toString(),
                )
            }
            .distinctBy { it.component }
            .sortedBy { it.label.lowercase() }

        if (pickable.isEmpty()) {
            Toast.makeText(launcher, R.string.slingshot_icon_group_no_apps, Toast.LENGTH_SHORT).show()
            return
        }

        val checked = BooleanArray(pickable.size)
        val labels = pickable.map { it.label.ifBlank { it.component } }.toTypedArray()
        val builder = SlingshotDialogs.builder(launcher)
            .setTitle(R.string.slingshot_icon_group_pick_title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.slingshot_icon_group_pick_confirm) { _, _ ->
                val picked = pickable.indices
                    .filter { checked[it] }
                    .map {
                        IconGroupApp(
                            component = pickable[it].component,
                            label = pickable[it].label,
                            state = IconGroupAppState.READY,
                        )
                    }
                if (picked.size < minCount) {
                    Toast.makeText(launcher, R.string.slingshot_icon_group_need_two, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                onPicked(picked)
            }
        builder.show()
    }
}
