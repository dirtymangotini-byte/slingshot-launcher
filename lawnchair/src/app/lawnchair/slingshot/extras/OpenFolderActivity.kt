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

import android.app.Activity
import android.os.Bundle
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherState
import com.android.launcher3.folder.FolderIcon

/** Tiny invisible bridge for folder search results: opens the matching home screen folder. */
class OpenFolderActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.data?.lastPathSegment?.toLongOrNull()
        if (id != null) openFolder(id)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun openFolder(id: Long) {
        val launcher = LawnchairLauncher.instance ?: return
        val workspace = launcher.workspace
        if (workspace != null) {
            for (pageIndex in 0 until workspace.pageCount) {
                val page = workspace.getPageAt(pageIndex) as? CellLayout ?: continue
                val container = page.shortcutsAndWidgets ?: continue
                for (index in 0 until container.childCount) {
                    val child = container.getChildAt(index)
                    if (child is FolderIcon && child.mInfo?.id?.toLong() == id) {
                        workspace.setCurrentPage(pageIndex)
                        child.performClick()
                        return
                    }
                }
            }
        }
        // Folder may live in the app drawer; open the drawer so the user can reach it.
        runCatching { launcher.stateManager.goToState(LauncherState.ALL_APPS) }
    }
}
