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
package app.lawnchair.slingshot.news

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.runBlocking

/** Pure rules for the background News refresh. */
object NewsRefreshPolicy {
    /** JobScheduler runs periodic jobs at 15 minutes or slower. */
    const val MIN_PERIOD_MINUTES = 15

    fun periodMinutes(refreshMinutes: Int): Int = refreshMinutes.coerceAtLeast(MIN_PERIOD_MINUTES)

    fun shouldSchedule(newsEnabled: Boolean): Boolean = newsEnabled
}

/**
 * Slingshot 2.0.30: loads and refreshes the enabled News feeds in the background and saves them
 * in the normal on-phone cache, so the News page shows cached stories at once and never waits
 * for the network. One periodic JobScheduler job runs on the chosen refresh interval; a one-shot
 * job warms the cache when the launcher starts, when News is turned on, and when the News page
 * opens. Only feed addresses leave the phone, the same as before.
 */
object NewsBackgroundRefresh {

    const val JOB_ID = 0x5A40
    const val JOB_ID_NOW = 0x5A41

    /** Schedules or cancels the periodic background refresh for the current News setting. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!NewsRefreshPolicy.shouldSchedule(NewsStore.isEnabled(app))) {
            runCatching {
                scheduler.cancel(JOB_ID)
                scheduler.cancel(JOB_ID_NOW)
            }
            return
        }
        val period = NewsRefreshPolicy.periodMinutes(NewsStore.refreshMinutes(app))
        val info = JobInfo.Builder(JOB_ID, ComponentName(app, NewsRefreshJobService::class.java))
            .setPeriodic(period * 60_000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(info) }
            .onFailure { Log.w(NewsStore.TAG, "Could not schedule background news refresh: $it") }
    }

    /** Starts one background refresh now. The page still reads the cache at once. */
    fun refreshNow(context: Context) {
        val app = context.applicationContext
        if (!NewsRefreshPolicy.shouldSchedule(NewsStore.isEnabled(app))) return
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val info = JobInfo.Builder(JOB_ID_NOW, ComponentName(app, NewsRefreshJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(0L)
            .setOverrideDeadline(0L)
            .build()
        runCatching { scheduler.schedule(info) }
            .onFailure { Log.w(NewsStore.TAG, "Could not start background news refresh: $it") }
    }
}

/** Runs the background fetch off the main thread and saves the feeds in the cache. */
class NewsRefreshJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext
        Thread {
            try {
                runBlocking { NewsStore.refreshAll(app, force = false) }
            } catch (t: Throwable) {
                Log.w(NewsStore.TAG, "Background news refresh failed: ${t.javaClass.simpleName} ${t.message ?: ""}")
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}

/** Re-schedules the background refresh after a reboot or an app update. */
class NewsRefreshBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val app = context.applicationContext
                NewsBackgroundRefresh.schedule(app)
                NewsBackgroundRefresh.refreshNow(app)
            }
        }
    }
}
