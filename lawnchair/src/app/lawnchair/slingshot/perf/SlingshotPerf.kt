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
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import com.android.launcher3.BuildConfig

/**
 * Fast return-home timing and debug state. All values stay in a private preferences file.
 *
 * A cold start is measured from Application attach to the first frame drawn after the first
 * launcher onResume. A warm resume is measured from Launcher.onPause to the first frame drawn
 * after the next onResume. This is a proxy for "home is usable" that works on every device
 * without platform tracing.
 */
object SlingshotPerf {
    const val TAG = "SlingshotPerf"
    const val PREFS_NAME = "slingshot_perf"
    const val KEY_LAST_RESUME_MS = "last_resume_ms"
    const val KEY_LAST_RESUME_COLD = "last_resume_cold"
    const val KEY_FIXTURE = "perf_fixture"

    data class TimingToken(val cold: Boolean, val startUptime: Long)

    data class LastResume(val milliseconds: Long, val cold: Boolean)

    @Volatile
    private var processStartUptime: Long = 0L

    @Volatile
    private var coldResumePending: Boolean = true

    @Volatile
    private var pauseUptime: Long = 0L

    @Volatile
    private var appLaunchStartUptime: Long = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Called once from Application.attachBaseContext. The first call in a process wins. */
    @JvmStatic
    fun markProcessStart() {
        if (processStartUptime == 0L) {
            processStartUptime = SystemClock.uptimeMillis()
            coldResumePending = true
            pauseUptime = 0L
        }
    }

    /** Called from Launcher.onResume. The returned token is finished at the first draw. */
    @JvmStatic
    fun onResumeStarted(): TimingToken {
        if (processStartUptime == 0L) markProcessStart()
        val cold = coldResumePending
        val start = when {
            cold -> processStartUptime
            pauseUptime > 0L -> pauseUptime
            else -> SystemClock.uptimeMillis()
        }
        return TimingToken(cold, start)
    }

    /** Called after the first frame following onResume. Writes prefs and logs one line. */
    @JvmStatic
    fun onFirstDrawAfterResume(context: Context, token: TimingToken) {
        val elapsed = (SystemClock.uptimeMillis() - token.startUptime).coerceAtLeast(0L)
        if (token.cold) coldResumePending = false
        pauseUptime = 0L
        prefs(context).edit()
            .putLong(KEY_LAST_RESUME_MS, elapsed)
            .putBoolean(KEY_LAST_RESUME_COLD, token.cold)
            .apply()
        Log.i(TAG, "launch_to_usable_ms=$elapsed cold=${token.cold}")
    }

    /** Called from Launcher.onPause so the next warm resume is measured from leaving home. */
    @JvmStatic
    fun onPause() {
        pauseUptime = SystemClock.uptimeMillis()
        val launchStart = appLaunchStartUptime
        if (launchStart > 0L) {
            appLaunchStartUptime = 0L
            logTiming("app_launch", launchStart)
        }
    }

    /** Debug timing is on in debug builds so release builds do no timing log work. */
    @JvmStatic
    fun isTimingEnabled(): Boolean = BuildConfig.DEBUG

    /**
     * Logs one debug timing line: `SlingshotPerf: <name>_ms=<number> [detail]`. The emulator
     * timing check (scripts/ci-perf-check.py) reads these lines.
     */
    @JvmStatic
    @JvmOverloads
    fun logTiming(name: String, startUptime: Long, detail: String = "") {
        if (!BuildConfig.DEBUG) return
        val elapsed = (SystemClock.uptimeMillis() - startUptime).coerceAtLeast(0L)
        Log.i(TAG, if (detail.isEmpty()) "${name}_ms=$elapsed" else "${name}_ms=$elapsed $detail")
    }

    /** Logs [name] when [view] draws its next frame, to time an action to the visible result. */
    @JvmStatic
    @JvmOverloads
    fun logOnNextDraw(view: View, name: String, startUptime: Long, detail: String = "") {
        if (!BuildConfig.DEBUG) return
        val observer = view.viewTreeObserver ?: return
        val listener = object : ViewTreeObserver.OnDrawListener {
            private var handled = false

            override fun onDraw() {
                if (handled) return
                handled = true
                view.post {
                    runCatching { view.viewTreeObserver.removeOnDrawListener(this) }
                    logTiming(name, startUptime, detail)
                }
            }
        }
        observer.addOnDrawListener(listener)
    }

    /** Logs [name] from Launcher.onPause, to show how long the launcher was in the background. */
    @JvmStatic
    fun logSincePause(name: String) {
        if (!BuildConfig.DEBUG) return
        val paused = pauseUptime
        if (paused > 0L) logTiming(name, paused)
    }

    /** Logs [name] from the start of the process, to split up a cold start. */
    @JvmStatic
    @JvmOverloads
    fun logProcessTiming(name: String, detail: String = "") {
        if (!BuildConfig.DEBUG || processStartUptime == 0L) return
        logTiming(name, processStartUptime, detail)
    }

    /** Called when an app icon click starts a launch; onPause logs the launcher part. */
    @JvmStatic
    fun markAppLaunchStart() {
        if (!BuildConfig.DEBUG) return
        appLaunchStartUptime = SystemClock.uptimeMillis()
        Log.i(TAG, "app_launch_start")
    }

    @JvmStatic
    fun lastResume(context: Context): LastResume {
        val p = prefs(context)
        return LastResume(
            milliseconds = p.getLong(KEY_LAST_RESUME_MS, -1L),
            cold = p.getBoolean(KEY_LAST_RESUME_COLD, false),
        )
    }

    @JvmStatic
    fun isFixtureEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_FIXTURE, false)

    @JvmStatic
    fun setFixtureEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FIXTURE, enabled).apply()
    }

    /** Text for the debug row. Missing timing is shown as a dash, not as 0 ms. */
    fun formatLastResume(timing: LastResume): String =
        if (timing.milliseconds < 0L) "-" else "${timing.milliseconds} ms"
}
