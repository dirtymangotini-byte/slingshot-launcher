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
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity
import app.lawnchair.ui.preferences.PreferenceActivity
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings.Favorites
import com.android.launcher3.R
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.model.data.WorkspaceItemInfo

/**
 * A normal 1x1 home screen shortcut item that opens the message centre. It is a legacy shortcut
 * row in `favorites`, so it is included in backups and restored with the other home screen items.
 */
object MessageCentreShortcut {

    const val SETTINGS_URI = "lawnchair://settings/slingshot-message-centre"
    val ITEM_TYPE: Int = Favorites.ITEM_TYPE_SHORTCUT

    fun createIntent(context: Context): Intent =
        Intent(context, SlingshotMessagesActivity::class.java)

    fun createSettingsIntent(context: Context): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(SETTINGS_URI)).apply {
            setClassName(context.packageName, PreferenceActivity::class.java.name)
        }

    fun open(context: Context) {
        // 2.0.22: jump to the message centre home page when it is shown.
        if (SlingshotHomePages.openMessages(context)) return
        val intent = createIntent(context)
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openSettings(context: Context) {
        val intent = createSettingsIntent(context)
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun createItem(context: Context): WorkspaceItemInfo {
        val info = WorkspaceItemInfo()
        info.itemType = ITEM_TYPE
        info.title = context.getString(R.string.slingshot_message_shortcut)
        info.intent = createIntent(context)
        info.bitmap = loadIcon(context)
        return info
    }

    /** Places the shortcut at the first free cell, adding a page when the home screen is full. */
    fun place(launcher: Launcher): Boolean {
        val place = IconGroupActions.findFreeCell(launcher, 1, 1)
        if (place == null) {
            Toast.makeText(launcher, R.string.slingshot_message_shortcut_out_of_space, Toast.LENGTH_SHORT).show()
            return false
        }
        val item = createItem(launcher)
        launcher.modelWriter.addItemToDatabase(
            item,
            Favorites.CONTAINER_DESKTOP,
            place.first,
            place.second[0],
            place.second[1],
        )
        launcher.inflateAndBindItemWithAnimation(item)
        Toast.makeText(launcher, R.string.slingshot_message_shortcut_added, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun loadIcon(context: Context): BitmapInfo {
        val drawable = context.getDrawable(R.drawable.ic_message) ?: context.getDrawable(R.mipmap.ic_launcher_home)
        if (drawable != null) {
            runCatching {
                LauncherIcons.obtain(context).use { icons ->
                    BitmapInfo(icons.createIconBitmap(drawable, 1f), 0)
                }
            }.getOrNull()?.let { return it }
        }
        return BitmapInfo(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), 0)
    }
}
