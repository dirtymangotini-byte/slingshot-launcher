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
package app.lawnchair.slingshot.settings

import kotlin.math.roundToInt

/**
 * Rules for the folder background colour on the home screen. Pure Java/Kotlin so the JVM tests
 * can cover the default colours, opacity and readable label contrast.
 *
 * 0 means "no custom colour": follow the app theme. In the dark theme the default is a dark
 * neutral, never white. A custom colour keeps the chosen colour, and the label colour is picked
 * from the result so it stays readable on dark, light and coloured backgrounds.
 */
object FolderBackground {
    const val DEFAULT_LIGHT = 0xFFF3F0F5.toInt()
    const val DEFAULT_DARK = 0xFF1C1C1E.toInt()
    const val PURE_BLACK = 0xFF000000.toInt()
    const val LABEL_DARK = 0xFF1F1F1F.toInt()
    const val LABEL_LIGHT = 0xFFF2F2F2.toInt()

    /** True when the app is in its dark theme (manual choice, system or the dark schedule). */
    fun effectiveDark(themeChoice: String, systemDark: Boolean, values: SmallWinsValues, nowMinute: Int): Boolean =
        DarkSchedule.effectiveDark(themeChoice, systemDark, values, nowMinute)

    /** Simple 0..1 brightness for contrast checks. Not a full colour model, enough for text. */
    fun brightness(color: Int): Float {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    /**
     * Final folder background colour. [themeColor] is the app theme default; in the dark theme
     * a light fallback colour is replaced so a folder is never white on a dark home screen.
     */
    fun resolvedColor(customColor: Int, isDark: Boolean, pureBlack: Boolean, themeColor: Int): Int {
        if (customColor != 0) return customColor
        if (isDark) {
            if (pureBlack) return PURE_BLACK
            return if (brightness(themeColor) <= 0.5f) themeColor else DEFAULT_DARK
        }
        return if (themeColor == 0) DEFAULT_LIGHT else themeColor
    }

    /** Applies opacity 0..1 to the alpha channel of an opaque colour. */
    fun withOpacity(color: Int, opacity: Float): Int {
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }

    /** Dark or light label colour with the higher contrast against [backgroundColor]. */
    fun labelColor(backgroundColor: Int): Int {
        val dark = contrastRatio(LABEL_DARK, backgroundColor)
        val light = contrastRatio(LABEL_LIGHT, backgroundColor)
        return if (dark >= light) LABEL_DARK else LABEL_LIGHT
    }

    /** WCAG contrast ratio between two opaque colours (1..21). */
    fun contrastRatio(first: Int, second: Int): Float {
        val a = relativeLuminance(first)
        val b = relativeLuminance(second)
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun relativeLuminance(color: Int): Float {
        fun channel(value: Int): Float {
            val c = value / 255f
            return if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        val r = channel((color shr 16) and 0xFF)
        val g = channel((color shr 8) and 0xFF)
        val b = channel(color and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }
}
