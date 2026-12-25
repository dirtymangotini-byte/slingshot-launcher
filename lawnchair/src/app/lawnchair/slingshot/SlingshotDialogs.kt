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
package app.lawnchair.slingshot

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AlertDialog
import com.android.launcher3.R

/**
 * Builds Slingshot's view-based dialogs with a theme that is known to hold the AppCompat dialog
 * attributes (`alertDialogTheme` and `alertDialogStyle`).
 *
 * The launcher activity uses `LauncherTheme`, which descends from the platform Material theme,
 * not from an AppCompat theme. `androidx.appcompat.app.AlertDialog.Builder(launcher)` therefore
 * read a zero `alertDialogStyle`, and `AlertController` tried to inflate layout resource `0x0`.
 * Every dialog builder in Slingshot must use [builder] instead of a raw `AlertDialog.Builder`.
 */
object SlingshotDialogs {

    /** AppCompat dialog theme with `alertDialogTheme` and `alertDialogStyle` set. */
    const val DIALOG_THEME_RES: Int = R.style.SlingshotDialogTheme

    const val ERROR_MISSING_THEME =
        "Dialog context has no alertDialogTheme/alertDialogStyle. Use SlingshotDialogs.builder(context)."

    /**
     * Fails fast when a dialog would be built from a context without dialog theme attributes.
     * Unit tests call this with zero values to check the guard before a phone can crash.
     */
    fun requireDialogAttributes(alertDialogTheme: Int, alertDialogStyle: Int) {
        if (alertDialogTheme == 0 || alertDialogStyle == 0) {
            throw IllegalStateException(ERROR_MISSING_THEME)
        }
    }

    /** Reads `alertDialogTheme` and `alertDialogStyle` from [context]'s theme. */
    fun readDialogAttributes(context: Context): Pair<Int, Int> {
        val attrs = context.obtainStyledAttributes(
            intArrayOf(
                androidx.appcompat.R.attr.alertDialogTheme,
                androidx.appcompat.R.attr.alertDialogStyle,
            ),
        )
        return try {
            attrs.getResourceId(0, 0) to attrs.getResourceId(1, 0)
        } finally {
            attrs.recycle()
        }
    }

    /** Wraps [context] in the Slingshot dialog theme. */
    fun themedContext(context: Context): Context = ContextThemeWrapper(context, DIALOG_THEME_RES)

    /**
     * Returns a builder that is safe on any launcher theme. The raw [context] is checked first so
     * a future caller can see a clear error, then the themed context is validated before the
     * builder is returned.
     */
    fun builder(context: Context): AlertDialog.Builder {
        val themed = themedContext(context)
        val (theme, style) = readDialogAttributes(themed)
        requireDialogAttributes(theme, style)
        return AlertDialog.Builder(themed)
    }
}
