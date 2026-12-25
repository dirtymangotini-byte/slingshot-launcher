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
package app.lawnchair.slingshot.crash

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.android.launcher3.R

/**
 * Opens from the crash notification. Plain Android views only (no Compose, no Dagger, no
 * preferences), so it opens reliably after the launcher process died. Shows the crash text with a
 * Copy button and a Close button.
 */
class SlingshotCrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashText = intent.getStringExtra(EXTRA_TEXT)
            ?: SlingshotCrashCapture.readCrashText(this)
            ?: getString(R.string.slingshot_crash_empty)
        val pad = dp(16)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.WHITE)
        }

        root.addView(
            TextView(this).apply {
                setText(getString(R.string.slingshot_crash_screen_title))
                setTextColor(0xFF111111.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTypeface(getTypeface(), Typeface.BOLD)
            },
        )
        root.addView(
            TextView(this).apply {
                setText(getString(R.string.slingshot_crash_saved_hint))
                setTextColor(0xFF444444.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(4), 0, dp(8))
            },
        )

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(
            Button(this).apply {
                setText(R.string.slingshot_crash_copy)
                setAllCaps(false)
                setOnClickListener {
                    val clipboard = getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText(getString(R.string.slingshot_crash_screen_title), crashText),
                    )
                    Toast.makeText(
                        this@SlingshotCrashActivity,
                        R.string.slingshot_crash_copied,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
        buttons.addView(
            Button(this).apply {
                setText(R.string.slingshot_crash_close)
                setAllCaps(false)
                setOnClickListener { finish() }
            },
        )
        root.addView(buttons)

        val body = TextView(this).apply {
            setText(crashText)
            setTextColor(0xFF111111.toInt())
            setBackgroundColor(0xFFF2F2F2.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.MONOSPACE)
            setTextIsSelectable(true)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val scroll = ScrollView(this).apply {
            addView(
                body,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        setContentView(root)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).toInt()

    companion object {
        const val EXTRA_TEXT = "slingshot_crash_text"
    }
}
