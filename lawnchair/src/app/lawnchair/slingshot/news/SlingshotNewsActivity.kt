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

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.lawnchair.ui.theme.EdgeToEdge
import app.lawnchair.ui.theme.LawnchairTheme
import com.android.launcher3.R

/**
 * The news panel. It opens as a page to the right of the home screen: swipe the last home page
 * left, swipe in from the left edge, or use the "Open news panel" gesture or shortcut.
 */
class SlingshotNewsActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_ADD_SOURCE = "slingshot_add_news_source"

        /** Opens the panel when the news setting is on. Returns true when it opened. */
        @JvmStatic
        @JvmOverloads
        fun open(context: Context, addSource: Boolean = false): Boolean {
            if (!NewsStore.isEnabled(context)) {
                Toast.makeText(context, context.getString(R.string.slingshot_news_off), Toast.LENGTH_SHORT).show()
                return false
            }
            // 2.0.30: load fresh stories in the background; the panel shows cached stories now.
            NewsBackgroundRefresh.refreshNow(context)
            // 2.0.22: when News is a home page, gestures and shortcuts jump straight to it.
            if (!addSource && app.lawnchair.slingshot.home.SlingshotHomePages.openNews(context)) {
                return true
            }
            val intent = Intent(context, SlingshotNewsActivity::class.java)
            intent.putExtra(EXTRA_ADD_SOURCE, addSource)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val addSource = intent.getBooleanExtra(EXTRA_ADD_SOURCE, false)
        setContent {
            LawnchairTheme {
                EdgeToEdge()
                NewsPanel(
                    onClose = { finish() },
                    startWithSourcePicker = addSource,
                    finishOnPickerDone = addSource,
                )
            }
        }
    }
}
