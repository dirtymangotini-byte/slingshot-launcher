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
package app.lawnchair.slingshot.perf

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import com.android.launcher3.R

/** Performance mode: one switch that turns off launcher state animations and page effects. */
object PerfMode {
    const val PREFS_NAME = SlingshotPerf.PREFS_NAME
    const val KEY_PERF_MODE = "perf_mode"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_PERF_MODE, false)

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PERF_MODE, enabled).apply()
    }

    /** Pure helper used by state transitions and unit tests. */
    fun transitionDuration(originalMs: Int, perfModeEnabled: Boolean): Int =
        if (perfModeEnabled) 0 else originalMs
}

@Composable
fun PerfModePreference() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(PerfMode.isEnabled(context)) }
    SwitchPreference(
        checked = enabled,
        onCheckedChange = {
            enabled = it
            PerfMode.setEnabled(context, it)
        },
        label = stringResource(R.string.slingshot_perf_mode),
        description = stringResource(R.string.slingshot_perf_mode_desc),
    )
}
