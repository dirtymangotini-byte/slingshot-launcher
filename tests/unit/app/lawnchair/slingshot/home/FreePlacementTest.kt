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

import app.lawnchair.slingshot.backup.SlingshotArchiveReader
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreePlacementTest {

    @Test
    fun `free geometry converts page pixels to permille and back`() {
        assertEquals(0, FreePlacementGeometry.permilleOf(0f, 1000f))
        assertEquals(5000, FreePlacementGeometry.permilleOf(500f, 1000f))
        assertEquals(10000, FreePlacementGeometry.permilleOf(1200f, 1000f))
        assertEquals(500f, FreePlacementGeometry.pixelsOf(5000, 1000f), 0.01f)
        assertEquals(0f, FreePlacementGeometry.pixelsOf(100, 0f), 0.01f)
        assertEquals(10000, FreePlacementGeometry.clampPermille(99999))
        assertEquals(0, FreePlacementGeometry.clampPermille(-5))
        // A zero width or height means "not free", so a normal grid item stays on the grid.
        assertFalse(FreePlacementGeometry.isFree(100, 100, 0, 0))
        assertFalse(FreePlacementGeometry.isFree(100, 100, 1000, 0))
        assertTrue(FreePlacementGeometry.isFree(100, 100, 1000, 1000))
    }

    @Test
    fun `snap pulls an item to another item edge and shows a guide`() {
        // Neighbour spans x 200..400, y 200..400. Dragged item is 100 wide at x 193..293.
        val result = FreePlacementGeometry.snapRect(
            left = 193f, top = 50f, right = 293f, bottom = 150f,
            others = floatArrayOf(200f, 200f, 400f, 400f),
            pageW = 1000f, pageH = 1000f, tolerance = 10f,
        )
        assertEquals(200f, result.left, 0.01f)
        assertEquals(300f, result.right, 0.01f)
        assertTrue(result.snappedX)
        assertTrue(result.verticalGuides.any { kotlin.math.abs(it - 200f) < 0.01f })
        assertEquals(50f, result.top, 0.01f)
    }

    @Test
    fun `snap pulls an item to the page centre`() {
        // Item centre x is 495; page centre is 500.
        val result = FreePlacementGeometry.snapRect(
            left = 445f, top = 300f, right = 545f, bottom = 400f,
            others = floatArrayOf(),
            pageW = 1000f, pageH = 1000f, tolerance = 10f,
        )
        assertEquals(450f, result.left, 0.01f)
        assertTrue(result.snappedX)
        assertTrue(result.verticalGuides.any { kotlin.math.abs(it - 500f) < 0.01f })
    }

    @Test
    fun `snap makes equal gaps between two neighbours on both axes`() {
        // Two neighbours in a row: 100..200 and 600..700. An item 100 wide at 345 sits
        // 145 from the left one and 155 from the right one. Equal gaps put it at 350.
        val horizontal = FreePlacementGeometry.snapRect(
            left = 345f, top = 100f, right = 445f, bottom = 200f,
            others = floatArrayOf(100f, 100f, 200f, 200f, 600f, 100f, 700f, 200f),
            pageW = 1000f, pageH = 1000f, tolerance = 10f,
        )
        assertEquals(350f, horizontal.left, 0.01f)
        assertTrue(horizontal.snappedX)
        assertTrue(horizontal.verticalGuides.any { kotlin.math.abs(it - 275f) < 0.01f })
        assertTrue(horizontal.verticalGuides.any { kotlin.math.abs(it - 525f) < 0.01f })

        // Same check on the Y axis.
        val vertical = FreePlacementGeometry.snapRect(
            left = 100f, top = 345f, right = 200f, bottom = 445f,
            others = floatArrayOf(100f, 100f, 200f, 200f, 100f, 600f, 200f, 700f),
            pageW = 1000f, pageH = 1000f, tolerance = 10f,
        )
        assertEquals(350f, vertical.top, 0.01f)
        assertTrue(vertical.snappedY)
        assertTrue(vertical.horizontalGuides.any { kotlin.math.abs(it - 275f) < 0.01f })
    }

    @Test
    fun `snap leaves the item alone when no guide is in range`() {
        val result = FreePlacementGeometry.snapRect(
            left = 321f, top = 123f, right = 421f, bottom = 223f,
            others = floatArrayOf(200f, 400f, 300f, 500f),
            pageW = 1000f, pageH = 1000f, tolerance = 8f,
        )
        assertEquals(321f, result.left, 0.01f)
        assertEquals(123f, result.top, 0.01f)
        assertFalse(result.snappedX)
        assertFalse(result.snappedY)
        assertEquals(0, result.verticalGuides.size)
        assertEquals(0, result.horizontalGuides.size)
    }

    @Test
    fun `resize stays inside the allowed size range and on the page`() {
        val small = FreePlacementGeometry.resizeWidth(60f, 0.5f, 1000f, 40f)
        assertEquals(40f, FreePlacementGeometry.pixelsOf(small, 1000f), 1f)
        val large = FreePlacementGeometry.resizeWidth(800f, 2f, 1000f, 40f)
        assertEquals(1000f, FreePlacementGeometry.pixelsOf(large, 1000f), 1f)
        val normal = FreePlacementGeometry.resizeWidth(100f, 1.3f, 1000f, 40f)
        assertEquals(130f, FreePlacementGeometry.pixelsOf(normal, 1000f), 1f)
        assertEquals(0, FreePlacementGeometry.resizeWidth(100f, 1f, 0f, 40f))
    }

    @Test
    fun `free placement backup codec round trips positions and sizes`() {
        val records = listOf(
            FreePlacementRecord(1, 0, -100, 1234, 2345, 1500, 1800),
            FreePlacementRecord(9, 2, -100, 8000, 7000, 1200, 1200),
        )
        val json = FreePlacementCodec.encode(records)
        assertTrue(json.contains("\"version\":1"))
        assertEquals(records, FreePlacementCodec.decode(json))
        assertNull(FreePlacementCodec.decode("not json"))
        assertNull(FreePlacementCodec.decode("""{"version":99,"items":[]}"""))
        // Values outside the page range are clamped on read.
        val clamped = FreePlacementCodec.decode(
            """{"version":1,"items":[{"id":4,"screen":0,"container":-100,"freeX":-20,"freeY":99999,"freeW":5000,"freeH":5000}]}""",
        )!!
        assertEquals(0, clamped[0].freeX)
        assertEquals(10000, clamped[0].freeY)
    }

    @Test
    fun `slingshot archive reader reads free placement entry`() {
        val archive = File.createTempFile("free-archive", ".zip")
        val payload = File.createTempFile("free-payload", ".zip")
        try {
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("""{"format":"slingshot-backup","version":1}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("backup.zip"))
                zip.write("PAYLOAD".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("free_placement.json"))
                zip.write(
                    """{"version":1,"items":[{"id":1,"screen":0,"container":-100,"freeX":100,"freeY":200,"freeW":3000,"freeH":4000}]}"""
                        .toByteArray(),
                )
                zip.closeEntry()
            }
            val contents = SlingshotArchiveReader.read(archive, payload)
            val records = FreePlacementCodec.decode(contents.freePlacementJson!!)!!
            assertEquals(1, records.size)
            assertEquals(3000, records[0].freeW)
            assertEquals(4000, records[0].freeH)
        } finally {
            archive.delete()
            payload.delete()
        }
    }

    @Test
    fun `free placement schema and settings are wired and off by default`() {
        val schema = File("res/raw/downgrade_schema.json").readText()
        assertTrue(schema.contains("\"version\" : 39"))
        assertTrue(schema.contains("\"downgrade_to_38\" : []"))
        assertTrue(schema.contains("\"downgrade_to_37\" : []"))

        val db = File("src/com/android/launcher3/model/DatabaseHelper.java").readText()
        assertTrue(db.contains("SCHEMA_VERSION = 39"))
        assertTrue(db.contains("Favorites.FREE_X"))
        assertTrue(db.contains("Favorites.FREE_H"))

        val prefs = File("lawnchair/src/app/lawnchair/slingshot/home/FreePlacement.kt").readText()
        assertTrue(prefs.contains("getBoolean(KEY_ENABLED, false)"))
        assertTrue(prefs.contains("getBoolean(KEY_GUIDES, true)"))

        val layout = File("src/com/android/launcher3/ShortcutAndWidgetContainer.java").readText()
        assertTrue(layout.contains("FreePlacementGeometry.isFree"))
        assertTrue(layout.contains("FreePlacementPrefs.isEnabled"))

        val workspace = File("src/com/android/launcher3/Workspace.java").readText()
        assertTrue(workspace.contains("applyFreePlacementOnDrop"))
        assertTrue(workspace.contains("applyFreeDragGuides"))

        val homePrefs = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/HomeScreenPreferences.kt").readText()
        assertTrue(homePrefs.contains("slingshot_free_placement"))
        assertTrue(homePrefs.contains("slingshot_free_guides"))

        val search = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        assertTrue(search.contains("slingshot_free_placement"))
        assertTrue(search.contains("slingshot_free_resize_action"))
        assertNotNull(Class.forName("app.lawnchair.slingshot.home.FreePlacementActions"))
    }
}
