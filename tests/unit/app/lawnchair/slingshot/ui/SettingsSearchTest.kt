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
package app.lawnchair.slingshot.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    private val sample = listOf(
        SearchableSetting(
            title = "Show most used apps",
            description = "Row at the top of the app drawer, ranked by how often you open apps.",
            group = "App drawer",
            destination = SettingDestination.APP_DRAWER,
        ),
        SearchableSetting(
            title = "Home screen grid",
            description = "",
            group = "Home screen",
            destination = SettingDestination.HOME_SCREEN,
        ),
        SearchableSetting(
            title = "Dock pages",
            description = "Number of dock pages",
            group = "Dock",
            destination = SettingDestination.DOCK,
        ),
        SearchableSetting(
            title = "Icon theme",
            description = "Apply an icon pack to the home screen, dock and drawer",
            group = "Icon style",
            destination = SettingDestination.ICON_STYLE,
        ),
    )

    @Test
    fun `empty query returns nothing so the normal list is shown`() {
        assertTrue(filterSettings(sample, "").isEmpty())
        assertTrue(filterSettings(sample, "   ").isEmpty())
    }

    @Test
    fun `matches title across groups and keeps the group`() {
        val grid = filterSettings(sample, "grid")
        assertEquals(1, grid.size)
        assertEquals("Home screen grid", grid[0].title)
        assertEquals("Home screen", grid[0].group)
        assertEquals(SettingDestination.HOME_SCREEN, grid[0].destination)

        val dock = filterSettings(sample, "DOCK PAGES")
        assertEquals(listOf("Dock pages"), dock.map { it.title })
        assertEquals("Dock", dock[0].group)
    }

    @Test
    fun `matches description as well as title`() {
        // "ranked" appears only in the description of the most used row.
        val ranked = filterSettings(sample, "ranked")
        assertEquals(listOf("Show most used apps"), ranked.map { it.title })
        assertEquals("App drawer", ranked[0].group)

        // "icon pack" is only in the Icon theme description.
        val iconPack = filterSettings(sample, "icon pack")
        assertEquals(listOf("Icon theme"), iconPack.map { it.title })

        // "drawer" matches the most used title/description and the Icon theme description.
        val drawer = filterSettings(sample, "drawer")
        assertEquals(
            listOf("Show most used apps", "Icon theme"),
            drawer.map { it.title },
        )
    }

    @Test
    fun `every word must match and unknown queries return nothing`() {
        assertEquals(listOf("Dock pages"), filterSettings(sample, "dock number").map { it.title })
        assertTrue(filterSettings(sample, "dock grid").isEmpty())
        assertTrue(filterSettings(sample, "nothing like this").isEmpty())
    }

    @Test
    fun `registry covers all destinations with title, group and optional description`() {
        val entries = SlingshotSearchRegistry.entries
        assertTrue(entries.size > 40)
        // Every settings screen has searchable rows; none of the destinations is without entries.
        for (destination in SettingDestination.entries) {
            assertTrue("No settings for $destination", entries.any { it.destination == destination })
        }
        // Every row points at a title and a group resource; many rows have a description resource.
        entries.forEach { entry ->
            assertNotNull(entry.title)
            assertNotNull(entry.group)
        }
        assertTrue(entries.count { it.description != null } >= 20)
        // Resource ids are 0 under plain JVM unit tests, so check one known slingshot row by name.
        assertTrue(entries.any { it.title == com.android.launcher3.R.string.slingshot_show_most_used })
        assertTrue(entries.any { it.destination == SettingDestination.NOVA_IMPORT })
    }
}
