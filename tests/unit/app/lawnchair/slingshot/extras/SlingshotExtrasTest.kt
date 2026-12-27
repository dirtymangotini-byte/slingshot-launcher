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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingshotExtrasTest {

    private fun placement(
        id: Int,
        screen: Int = 0,
        x: Int = 0,
        y: Int = 0,
        provider: String = "app.widget/.Main",
    ) = WidgetPlacement(
        container = -100,
        screen = screen,
        cellX = x,
        cellY = y,
        spanX = 2,
        spanY = 2,
        provider = provider,
        widgetId = id,
    )

    @Test
    fun `restore in place keeps only widgets in the same cell span and provider`() {
        val backup = listOf(
            placement(101, screen = 0, x = 0, y = 0),
            placement(102, screen = 0, x = 2, y = 0),
            placement(103, screen = 1, x = 0, y = 0, provider = "other.widget/.Main"),
        )
        val current = listOf(
            placement(501, screen = 0, x = 0, y = 0),
            placement(502, screen = 0, x = 2, y = 1),
            placement(503, screen = 1, x = 0, y = 0, provider = "other.widget/.Main"),
        )
        val mapping = RestoreInPlacePolicy.mapping(backup, current)
        assertEquals(mapOf(101 to 501, 103 to 503), mapping)
    }

    @Test
    fun `restore in place never maps onto an id that another backup widget keeps`() {
        val backup = listOf(placement(1, x = 0), placement(2, x = 2))
        val current = listOf(placement(2, x = 0), placement(9, x = 2))
        val mapping = RestoreInPlacePolicy.mapping(backup, current)
        assertEquals(mapOf(2 to 9), mapping)
        assertFalse(mapping.containsKey(1))
    }

    @Test
    fun `adaptive layout has separate cover inner and landscape defaults`() {
        val set = AdaptiveLayouts.defaults()
        assertEquals(LayoutMode.COVER, AdaptiveLayouts.modeFor(600, 900, folded = true))
        assertEquals(LayoutMode.INNER, AdaptiveLayouts.modeFor(700, 900, folded = false))
        assertEquals(LayoutMode.LANDSCAPE, AdaptiveLayouts.modeFor(1200, 800, folded = false))
        assertEquals(GridSpec(4, 5), set.cover)
        assertEquals(GridSpec(5, 5), set.inner)
        assertEquals(GridSpec(6, 5), set.landscape)
        assertEquals(GridSpec(6, 5), AdaptiveLayouts.specFor(1200, 800, folded = false))
    }

    @Test
    fun `centre page normalise keeps known values and defaults to home`() {
        assertEquals(CentrePage.HOME, CentrePage.normalise(null))
        assertEquals(CentrePage.APP_DRAWER, CentrePage.normalise(CentrePage.APP_DRAWER))
        assertEquals(CentrePage.SEARCH, CentrePage.normalise(CentrePage.SEARCH))
        assertEquals("-703", CentrePage.normalise("-703"))
    }

    @Test
    fun `manual drawer order puts saved apps first and new apps last by name`() {
        val apps = listOf("Cal", "Alpha", "Zed", "Beta")
        val saved = listOf("Zed", "Alpha")
        val sorted = ManualOrderStore.applyOrder(apps, saved, { it }) { it }
        assertEquals(listOf("Zed", "Alpha", "Beta", "Cal"), sorted)
    }

    @Test
    fun `private space uses the normal hidden profiles permission`() {
        assertEquals("android.permission.ACCESS_HIDDEN_PROFILES", PrivateSpaceSupport.PERMISSION)
        val manifest = File("lawnchair/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.ACCESS_HIDDEN_PROFILES"))
        assertFalse(manifest.contains("WAKE_LOCK"))
    }

    @Test
    fun `android 17 widget safety - popup only adds a non touch block and staged restore stays`() {
        val popup = File("src/com/android/launcher3/popup/PopupContainerWithArrow.java").readText()
        val addIndex = popup.indexOf("NotificationPreviews.addToPopupSheet(this, itemInfo)")
        val showIndex = popup.indexOf("show();", addIndex)
        assertTrue("notification block is added before the sheet shows", addIndex > 0 && showIndex > addIndex)

        val extrasDir = File("lawnchair/src/app/lawnchair/slingshot/extras")
        val extrasSource = extrasDir.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertFalse("no widget host changes in extras", extrasSource.contains("AppWidgetHost"))
        assertFalse("no wake locks in extras", extrasSource.contains("WAKE_LOCK"))

        val backup = File("lawnchair/src/app/lawnchair/slingshot/backup/SlingshotBackup.kt").readText()
        val patchIndex = backup.indexOf("RestoreInPlacePatcher.patchPayload(context, payload, restoreInPlace)")
        val stagedIndex = backup.indexOf("backup.restore(contents)", patchIndex)
        assertTrue("in-place patch runs before the normal staged restore", patchIndex > 0 && stagedIndex > patchIndex)
        assertTrue("staged restore is still used", backup.contains("LawnchairBackup(context, Uri.EMPTY, payload)"))
    }

    @Test
    fun `stickers and theme packs travel in their own backup entries`() {
        val backup = File("lawnchair/src/app/lawnchair/slingshot/backup/SlingshotBackup.kt").readText()
        assertTrue(backup.contains("StickerStore.ENTRY"))
        assertTrue(backup.contains("StickerStore.writeFiles(context, zip)"))
        assertEquals("slingshot-theme", ThemePack.FORMAT_NAME)
        assertEquals("slingshottheme", ThemePack.EXTENSION)
        assertEquals("application/zip", ThemePack.MIME_TYPE)
    }
}
