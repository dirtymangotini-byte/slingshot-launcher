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
package app.lawnchair.gestures.handlers

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.lawnchair.LawnchairLauncher

/** Opens the Slingshot settings screen. Used for imported Nova Settings shortcuts and gestures. */
class OpenSlingshotSettingsHandler(context: Context) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SLINGSHOT_SETTINGS_URI)).apply {
            setClassName(context, "app.lawnchair.ui.preferences.PreferenceActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        const val SLINGSHOT_SETTINGS_URI = "lawnchair://settings/slingshot"
    }
}
