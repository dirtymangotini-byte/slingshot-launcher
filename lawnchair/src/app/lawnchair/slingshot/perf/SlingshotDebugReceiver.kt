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

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.util.Log
import app.lawnchair.LawnchairApp
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.home.IconGroupApp
import app.lawnchair.slingshot.home.IconGroupAppState
import app.lawnchair.slingshot.home.IconGroupEditor
import app.lawnchair.slingshot.home.IconGroupPicker
import app.lawnchair.slingshot.home.IconGroupRules
import app.lawnchair.slingshot.home.IconGroupView
import app.lawnchair.slingshot.news.NewsStore
import app.lawnchair.slingshot.news.SlingshotNewsActivity
import com.android.launcher3.BuildConfig
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.IconGroupInfo
import com.android.launcher3.util.PackageUserKey
import java.util.Locale

/**
 * Debug-only test hooks for the CI emulator smoke test. In release builds every command is
 * ignored (and the receiver does nothing). It adds no permissions and only drives the normal
 * Slingshot UI paths.
 *
 * Usage:
 * adb shell am broadcast -a app.lawnchair.slingshot.DEBUG --es command <cmd> \
 *   -n com.mangotini.slingshot.debug/app.lawnchair.slingshot.perf.SlingshotDebugReceiver
 */
class SlingshotDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val command = intent.getStringExtra("command")?.trim().orEmpty()
        Log.i(TAG, "SlingshotSmoke: command=$command")
        try {
            when (command) {
                "perf_fixture" -> enablePerfFixture(context)
                "open_folder" -> openFolder(context)
                "open_icon_group_dialog" -> openIconGroupDialog(context)
                "open_icon_group_picker" -> openIconGroupPicker(context)
                "open_news" -> openNews(context)
                "test_reply" -> Log.i(TAG, "SlingshotSmoke: test_reply handled")
                else -> throw IllegalArgumentException("unknown command: $command")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "SlingshotSmoke: $command failed: ${t.javaClass.simpleName}: ${t.message}", t)
        }
    }

    private fun launcher(): LawnchairLauncher =
        LawnchairApp.launcher ?: error("launcher is not running")

    private fun realApps(context: Context): List<AppInfo> {
        val store = launcher().getAppsView()?.appsStore ?: error("no app drawer store")
        return store.apps.filter { app ->
            val pkg = app.componentName?.packageName.orEmpty()
            !pkg.startsWith(FIXTURE_PACKAGE)
        }
    }

    private fun enablePerfFixture(context: Context) {
        val launcher = launcher()
        val store = launcher.getAppsView()?.appsStore ?: error("no app drawer store")
        val existing = store.apps.toList()
        val real = existing.filter { app ->
            val pkg = app.componentName?.packageName.orEmpty()
            !pkg.startsWith(FIXTURE_PACKAGE)
        }
        check(real.isNotEmpty()) { "no real apps to copy an icon from" }
        val base = real.first()
        val synthetic = (1..FIXTURE_COUNT).map { index ->
            val title = String.format(Locale.US, "AAA Perf App %03d", index)
            val component = ComponentName(FIXTURE_PACKAGE, "PerfApp$index")
            AppInfo(
                component,
                title,
                base.user,
                AppInfo.makeLaunchIntent(component),
            ).also { app ->
                app.bitmap = base.bitmap
                app.uid = base.uid
                app.sectionName = "A"
            }
        }
        val combined = (real + synthetic).sortedWith(AppInfo.COMPONENT_KEY_COMPARATOR)
        store.setApps(combined.toTypedArray(), 0, emptyMap<PackageUserKey, Int>(), false)
        SlingshotPerf.setFixtureEnabled(context, true)
        Log.i(TAG, "SlingshotSmoke: perf_fixture enabled count=$FIXTURE_COUNT total=${combined.size}")
    }

    private fun openNews(context: Context) {
        val launcher = launcher()
        // News is off by default. Turn it on for the debug smoke check so the panel opens.
        if (!NewsStore.isEnabled(context)) NewsStore.setEnabled(context, true)
        val opened = SlingshotNewsActivity.open(launcher)
        check(opened) { "SlingshotNewsActivity.open returned false" }
        Log.i(TAG, "SlingshotSmoke: open_news shown")
    }

    private fun openIconGroupPicker(context: Context) {
        val launcher = launcher()
        val launcherApps = launcher.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: error("no LauncherApps service")
        val activities = launcherApps.getActivityList(null, Process.myUserHandle())
        check(activities.isNotEmpty()) { "no installed apps for the picker" }
        IconGroupPicker.pickApps(launcher) { }
        Log.i(TAG, "SlingshotSmoke: open_icon_group_picker shown")
    }

    private fun openIconGroupDialog(context: Context) {
        val launcher = launcher()
        val launcherApps = launcher.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: error("no LauncherApps service")
        val activities = launcherApps.getActivityList(null, Process.myUserHandle())
        val apps = activities.take(2).map { info ->
            IconGroupApp(
                component = info.componentName.flattenToString(),
                label = (info.label ?: info.componentName.className).toString(),
                state = IconGroupAppState.READY,
            )
        }
        check(apps.size >= IconGroupRules.MIN_APPS) { "need two installed apps for an icon group dialog" }
        val info = IconGroupInfo().apply {
            title = launcher.getString(R.string.slingshot_icon_group_title)
            spanX = 1
            spanY = 1
            options = IconGroupRules.AUTO_GRID
            pendingApps = apps
        }
        val view = IconGroupView(launcher, info, info.id)
        IconGroupEditor.show(launcher, view)
        Log.i(TAG, "SlingshotSmoke: open_icon_group_dialog shown")
    }

    private fun openFolder(context: Context) {
        val launcher = launcher()
        val workspace = launcher.workspace
        launcher.closeOpenViews()
        if (launcher.stateManager.currentStableState != LauncherState.NORMAL) {
            launcher.stateManager.goToState(LauncherState.NORMAL, false)
        }
        val screens = workspace.screenOrder
        val pageCount = screens.size()
        check(pageCount > 0) { "workspace has no pages" }
        val pageIndex = workspace.currentPage.coerceIn(0, pageCount - 1)
        val layout = workspace.getPageAt(pageIndex) as? CellLayout
            ?: error("current page is not a CellLayout")

        val existing = findFolderIcon(layout)
        if (existing != null) {
            // Wait for the folder icon layout pass before animating; a zero size crashes.
            existing.postDelayed({
                try {
                    existing.folder.animateOpen()
                    Log.i(TAG, "SlingshotSmoke: open_folder shown")
                } catch (t: Throwable) {
                    Log.e(TAG, "SlingshotSmoke: open_folder failed: ${t.javaClass.simpleName}: ${t.message}", t)
                }
            }, 400)
            return
        }

        val apps = realApps(context)
        check(apps.size >= 2) { "need two apps to create a smoke folder" }
        val coords = IntArray(2)
        check(layout.findCellForSpan(coords, 1, 1)) { "no free cell for the smoke folder" }
        val screenId = workspace.getScreenIdForPageIndex(pageIndex)
        val folderIcon = launcher.addFolder(
            layout,
            Favorites.CONTAINER_DESKTOP,
            screenId,
            coords[0],
            coords[1],
        )
        folderIcon.onTitleChanged("Smoke folder")
        val folder = folderIcon.folder
        apps.take(2).forEach { app ->
            val item = app.makeWorkspaceItem(launcher)
            if (item.title.isNullOrBlank()) item.title = app.title
            folder.addFolderContent(item)
        }
        // Let the new folder icon get its first layout pass before it animates open.
        // animateOpen() reads the icon size and divides by it; a zero size crashes.
        folderIcon.postDelayed({
            try {
                folder.animateOpen()
                Log.i(TAG, "SlingshotSmoke: open_folder shown")
            } catch (t: Throwable) {
                Log.e(TAG, "SlingshotSmoke: open_folder failed: ${t.javaClass.simpleName}: ${t.message}", t)
            }
        }, 400)
    }

    private fun findFolderIcon(layout: CellLayout): FolderIcon? {
        val container = layout.shortcutsAndWidgets ?: return null
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is FolderIcon) return child
        }
        return null
    }

    companion object {
        const val TAG = "SlingshotSmoke"
        const val ACTION = "app.lawnchair.slingshot.DEBUG"
        const val FIXTURE_PACKAGE = "a.a.perf.fixture"
        const val FIXTURE_COUNT = 320
    }
}
