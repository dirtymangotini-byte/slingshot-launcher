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
package app.lawnchair.slingshot.bugcapture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import android.view.accessibility.AccessibilityEvent
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

/**
 * 2.0.23: debug-only floating bug button. The service does nothing in release builds.
 * When enabled in Android accessibility settings on a debug build, a small orange BUG button
 * sits above every app. A tap takes a screenshot and opens the small note sheet. Each tap adds
 * the new screen to the pending capture session until the user sends or cancels it.
 */
class DebugBugAccessibilityService : AccessibilityService() {
    private var overlay: TextView? = null
    private var windowManager: WindowManager? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (!BuildConfig.DEBUG) {
            runCatching { disableSelf() }
            return
        }
        Log.i("SlingshotBugCapture", "Floating bug button service connected")
        showButton()
    }

    private fun showButton() {
        if (overlay != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()
        val button = TextView(this).apply {
            text = "BUG"
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(230, 81, 0))
            }
            elevation = 8 * density
            contentDescription = getString(R.string.slingshot_bug_button_label)
        }
        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (8 * density).toInt()
            y = (280 * density).toInt()
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        button.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (dx * dx + dy * dy > slop * slop) moved = true
                    if (moved) {
                        lp.x = startX - dx.toInt()
                        lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(button, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == MotionEvent.ACTION_UP && !moved) capture()
                    true
                }
                else -> false
            }
        }
        params = lp
        overlay = button
        val added = runCatching { wm.addView(button, lp) }
        if (added.isFailure) {
            overlay = null
            Log.w("SlingshotBugCapture", "Could not show the floating bug button", added.exceptionOrNull())
        }
    }

    private fun capture() {
        if (!BuildConfig.DEBUG) return
        // The overlay sits above the note sheet. A tap there must not screenshot the sheet.
        if (BugCaptureUiState.sheetVisible) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Toast.makeText(this, "Bug screenshot needs Android 11 or newer", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                        buffer.close()
                        if (bitmap == null) {
                            Toast.makeText(
                                this@DebugBugAccessibilityService,
                                "Could not save the screenshot",
                                Toast.LENGTH_SHORT,
                            ).show()
                            return
                        }
                        val time = System.currentTimeMillis()
                        val file = BugCaptureStore.screenshotFile(this@DebugBugAccessibilityService, time)
                        val saved = runCatching {
                            file.outputStream().use { out ->
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                        }.getOrDefault(false)
                        bitmap.recycle()
                        if (!saved) return
                        val context = this@DebugBugAccessibilityService
                        // Add this screen to the pending capture session for one issue.
                        val pending = BugCapturePending.add(context, file.absolutePath, time)
                        if (pending.isEmpty()) return
                        val intent = Intent(context, BugCaptureActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(BugCaptureActivity.EXTRA_TIME, time)
                        }
                        startActivity(intent)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.w("SlingshotBugCapture", "takeScreenshot failed: $errorCode")
                        Toast.makeText(
                            this@DebugBugAccessibilityService,
                            "Could not take a screenshot",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }.onFailure { Log.w("SlingshotBugCapture", "Screenshot request failed", it) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        overlay?.let { view -> runCatching { windowManager?.removeView(view) } }
        overlay = null
        super.onDestroy()
    }
}
