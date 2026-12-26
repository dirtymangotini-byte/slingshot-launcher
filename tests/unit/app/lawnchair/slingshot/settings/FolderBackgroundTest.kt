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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderBackgroundTest {

    @Test
    fun `dark theme default is dark and never white`() {
        val dark = FolderBackground.resolvedColor(0, isDark = true, pureBlack = false, themeColor = 0xFFFFFFFF.toInt())
        assertEquals(FolderBackground.DEFAULT_DARK, dark)
        assertTrue(FolderBackground.brightness(dark) < 0.25f)
        val fromDarkTheme = FolderBackground.resolvedColor(0, isDark = true, pureBlack = false, themeColor = 0xFF1C1C1E.toInt())
        assertEquals(0xFF1C1C1E.toInt(), fromDarkTheme)
        assertFalse(fromDarkTheme == android.graphics.Color.WHITE)
    }

    @Test
    fun `pure black dark uses black and light theme keeps the theme colour`() {
        assertEquals(
            FolderBackground.PURE_BLACK,
            FolderBackground.resolvedColor(0, isDark = true, pureBlack = true, themeColor = 0xFF202020.toInt()),
        )
        assertEquals(
            0xFFF3F0F5.toInt(),
            FolderBackground.resolvedColor(0, isDark = false, pureBlack = false, themeColor = 0xFFF3F0F5.toInt()),
        )
        assertEquals(
            FolderBackground.DEFAULT_LIGHT,
            FolderBackground.resolvedColor(0, isDark = false, pureBlack = false, themeColor = 0),
        )
    }

    @Test
    fun `custom colour wins in both themes and keeps its colour`() {
        val custom = 0xFF3366CC.toInt()
        assertEquals(custom, FolderBackground.resolvedColor(custom, isDark = true, pureBlack = false, themeColor = 0xFF1C1C1E.toInt()))
        assertEquals(custom, FolderBackground.resolvedColor(custom, isDark = false, pureBlack = true, themeColor = 0xFFF3F0F5.toInt()))
    }

    @Test
    fun `opacity sets the alpha channel and clamps`() {
        val colour = 0xFF3366CC.toInt()
        assertEquals(0xFF3366CC.toInt(), FolderBackground.withOpacity(colour, 1f))
        assertEquals(0x003366CC, FolderBackground.withOpacity(colour, 0f))
        assertEquals(0x803366CC.toInt(), FolderBackground.withOpacity(colour, 0.5f))
        assertEquals(0xFF3366CC.toInt(), FolderBackground.withOpacity(colour, 2f))
        assertEquals(0x003366CC, FolderBackground.withOpacity(colour, -1f))
    }

    @Test
    fun `labels stay readable on dark light and custom colours`() {
        val backgrounds = listOf(
            FolderBackground.DEFAULT_DARK,
            FolderBackground.DEFAULT_LIGHT,
            FolderBackground.PURE_BLACK,
            0xFFEF5350.toInt(),
            0xFFFFEE58.toInt(),
            0xFF42A5F5.toInt(),
            0xFF3366CC.toInt(),
            0xFF777777.toInt(),
        )
        for (background in backgrounds) {
            val label = FolderBackground.labelColor(background)
            val ratio = FolderBackground.contrastRatio(label, background)
            assertTrue("Low contrast ${ratio} for ${Integer.toHexString(background)}", ratio >= 4.0f)
            assertEquals(label, FolderBackground.labelColor(background))
        }
        assertEquals(FolderBackground.LABEL_LIGHT, FolderBackground.labelColor(FolderBackground.DEFAULT_DARK))
        assertEquals(FolderBackground.LABEL_DARK, FolderBackground.labelColor(FolderBackground.DEFAULT_LIGHT))
    }

    @Test
    fun `folder dark check follows manual theme system dark and dark schedule`() {
        val values = SmallWinsValues(darkScheduleEnabled = true, darkScheduleStartMinute = 20 * 60, darkScheduleEndMinute = 7 * 60)
        assertFalse(FolderBackground.effectiveDark("light", systemDark = true, values = values, nowMinute = 23 * 60))
        assertTrue(FolderBackground.effectiveDark("dark", systemDark = false, values = values, nowMinute = 12 * 60))
        assertTrue(FolderBackground.effectiveDark("system", systemDark = false, values = values, nowMinute = 22 * 60))
        assertTrue(FolderBackground.effectiveDark("system", systemDark = true, values = SmallWinsValues(), nowMinute = 12 * 60))
    }

    @Test
    fun `folder settings screen exposes colour opacity and per-folder override`() {
        val folderPrefs = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/FolderPreferences.kt").readText()
        assertTrue(folderPrefs.contains("ColorPreference(preference = prefs2.folderColor)"))
        assertTrue(folderPrefs.contains("prefs2.folderBackgroundOpacity.getAdapter()"))
        assertTrue(folderPrefs.contains("prefs2.folderPreviewBackgroundOpacity.getAdapter()"))
        val utils = File("lawnchair/src/app/lawnchair/util/LawnchairUtils.kt").readText()
        assertTrue(utils.contains("FolderBackground.resolvedColor"))
        assertTrue(utils.contains("FolderBackground.effectiveDark"))
        val colourList = File("lawnchair/src/app/lawnchair/ui/preferences/components/colorpreference/ColorPreferenceModelList.kt").readText()
        assertTrue(colourList.contains("R.string.slingshot_folder_background_color"))
        val folder = File("src/com/android/launcher3/folder/Folder.java").readText()
        assertTrue(folder.contains("folderForegroundColor"))
        val preview = File("src/com/android/launcher3/folder/PreviewBackground.java").readText()
        assertTrue(preview.contains("fi.mInfo.folderColor != 0"))
        assertTrue(preview.contains("withOpacity"))
        val customize = File("lawnchair/src/app/lawnchair/override/CustomizeDialog.kt").readText()
        assertTrue(customize.contains("onFolderColorChange"))
        assertTrue(customize.contains("FolderColorRow"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("slingshot_folder_background_color"))
        assertTrue(strings.contains("Use folder setting"))
        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("R.string.slingshot_folder_background_color"))
    }
}
