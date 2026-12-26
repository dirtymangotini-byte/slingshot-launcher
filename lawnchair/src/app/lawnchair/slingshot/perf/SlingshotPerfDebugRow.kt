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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

/**
 * Debug-build only row: shows the last measured home resume time and whether the 300+ app
 * smoke fixture is enabled. Release builds render nothing.
 */
@Composable
fun SlingshotPerfDebugRow() {
    if (!BuildConfig.DEBUG) return
    val context = LocalContext.current
    val timing = remember { SlingshotPerf.lastResume(context) }
    val fixture = remember { SlingshotPerf.isFixtureEnabled(context) }
    val resumeText = SlingshotPerf.formatLastResume(timing) +
        if (timing.milliseconds >= 0L) {
            " (" + stringResource(
                if (timing.cold) R.string.slingshot_perf_debug_cold else R.string.slingshot_perf_debug_warm,
            ) + ")"
        } else {
            ""
        }
    val fixtureText = stringResource(
        if (fixture) R.string.slingshot_perf_debug_on else R.string.slingshot_perf_debug_off,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.slingshot_perf_debug_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.slingshot_perf_debug_resume, resumeText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.slingshot_perf_debug_fixture, fixtureText),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
