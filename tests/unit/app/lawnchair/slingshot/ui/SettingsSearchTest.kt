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

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
        // Runtime R ids are real in unit tests, so check one known slingshot row by id.
        assertTrue(entries.any { it.title == com.android.launcher3.R.string.slingshot_show_most_used })
        assertTrue(entries.any { it.destination == SettingDestination.NOVA_IMPORT })
    }

    @Test
    fun `prediction data and app rule rows are in settings search`() {
        val rows = SlingshotSearchRegistry.entries.map { entry ->
            Triple(
                entry.title,
                entry.description,
                entry.destination,
            )
        }
        val requiredTitles = listOf(
            com.android.launcher3.R.string.slingshot_prediction_data_title to "Prediction data",
            com.android.launcher3.R.string.slingshot_prediction_predictions_search to "Predictions",
            com.android.launcher3.R.string.slingshot_app_rules_title to "App rules",
            com.android.launcher3.R.string.slingshot_app_rule_never_suggest to "Never suggest app",
            com.android.launcher3.R.string.slingshot_app_rule_always_show to "Always show app",
        )
        requiredTitles.forEach { (id, name) ->
            val row = rows.firstOrNull { it.first == id }
            assertNotNull("$name is missing from settings search", row)
            assertEquals(SettingDestination.APP_DRAWER, row?.third)
            assertNotNull("$name must have a plain description", row?.second)
        }
    }

    private val stringFields: Map<String, Int> by lazy {
        val clazz = Class.forName("com.android.launcher3.R\$string")
        clazz.declaredFields
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType }
            .associate { field ->
                field.isAccessible = true
                field.name to field.getInt(null)
            }
    }

    private fun assertValidString(id: Int, part: String, destination: SettingDestination, validIds: Set<Int>) {
        assertNotEquals("$part resource is zero for $destination", 0, id)
        assertTrue("$part resource $id is not a string resource for $destination", id in validIds)
    }

    @Test
    fun `every search index string resource is non-zero and resolvable`() {
        assertTrue("R.string has no fields", stringFields.isNotEmpty())
        assertTrue("R.string contains zero ids", stringFields.values.none { it == 0 })
        val validIds = stringFields.values.toSet()
        val entries = SlingshotSearchRegistry.entries
        assertTrue(entries.size > 40)
        entries.forEach { entry ->
            assertValidString(entry.title, "title", entry.destination, validIds)
            entry.description?.let { assertValidString(it, "description", entry.destination, validIds) }
            assertValidString(entry.group, "group", entry.destination, validIds)
        }
    }

    @Test
    fun `settings screens use only non-zero and resolvable string resources`() {
        val validIds = stringFields.values.toSet()
        val files = listOf(
            "lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt",
            "lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt",
        )
        var checked = 0
        for (path in files) {
            val file = File(path)
            assertTrue("Missing ${file.path}", file.isFile)
            for (match in Regex("R\\.string\\.([A-Za-z0-9_]+)").findAll(file.readText())) {
                checked++
                val name = match.groupValues[1]
                val id = stringFields[name]
                assertNotNull("Unknown string resource $name in ${file.name}", id)
                assertNotEquals("Zero string resource $name in ${file.name}", 0, id)
                assertTrue("Unresolvable string resource $name in ${file.name}", id in validIds)
            }
        }
        assertTrue("Expected many string resources in settings", checked > 100)
    }

    @Test
    fun `bad entries and zero ids are skipped without calling getString`() {
        val validTitle = stringFields.getValue("slingshot_dock")
        val validGroup = stringFields.getValue("slingshot_home_screen")
        val good = SearchEntryRes(validTitle, null, validGroup, SettingDestination.DOCK)
        val badTitle = SearchEntryRes(0, null, validGroup, SettingDestination.DOCK)
        val badGroup = SearchEntryRes(validTitle, null, 0, SettingDestination.DOCK)
        val badDescription = SearchEntryRes(validTitle, 0, validGroup, SettingDestination.DOCK)
        val unresolvedTitle = SearchEntryRes(Int.MAX_VALUE, null, validGroup, SettingDestination.DOCK)
        val resolved = ArrayList<Int>()
        val settings = buildSearchableSettings(
            listOf(badTitle, badGroup, badDescription, unresolvedTitle, good),
        ) { id ->
            resolved += id
            if (id == 0) throw AssertionError("resolve called with resource id 0")
            if (id == Int.MAX_VALUE) throw IllegalArgumentException("unknown resource id")
            "text-$id"
        }
        assertFalse("resolve was called with resource id 0", resolved.contains(0))
        // The bad description row stays with an empty description; the good row stays too.
        assertEquals(2, settings.size)
        for (setting in settings) {
            assertEquals("text-$validTitle", setting.title)
            assertEquals("", setting.description)
            assertEquals("text-$validGroup", setting.group)
            assertEquals(SettingDestination.DOCK, setting.destination)
        }
    }

    @Test
    fun `reading mode, open stories and article text rows are in settings search`() {
        val required = listOf(
            com.android.launcher3.R.string.slingshot_news_reading_mode to "Reading mode",
            com.android.launcher3.R.string.slingshot_news_open_stories_in_slingshot to "Open stories in Slingshot",
            com.android.launcher3.R.string.slingshot_news_clear_article_text to "Clear saved article text",
        )
        required.forEach { (id, name) ->
            val row = SlingshotSearchRegistry.entries.firstOrNull { it.title == id }
            assertNotNull("$name is missing from settings search", row)
            assertEquals(SettingDestination.NEWS, row?.destination)
            assertNotNull("$name must have a plain description", row?.description)
        }
    }

    @Test
    fun `small wins rows are in settings search`() {
        val required = listOf(
            com.android.launcher3.R.string.slingshot_pure_black_title to "Pure black dark theme",
            com.android.launcher3.R.string.slingshot_ultra_immersive_title to "Ultra immersive",
            com.android.launcher3.R.string.slingshot_dark_schedule_title to "Dark theme schedule",
            com.android.launcher3.R.string.slingshot_folder_swipe_title to "Swipe up on a folder",
            com.android.launcher3.R.string.slingshot_face_down_title to "Face-down screen off",
            com.android.launcher3.R.string.slingshot_letter_index_title to "Drawer letter index",
        )
        required.forEach { (id, name) ->
            val row = SlingshotSearchRegistry.entries.firstOrNull { it.title == id }
            assertNotNull("$name is missing from settings search", row)
            assertNotNull("$name must have a plain description", row?.description)
        }
        val ids = SlingshotSearchRegistry.entries.map { it.title }
        val versionSource = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        val added = listOf(
            "slingshot_pure_black_title",
            "slingshot_ultra_immersive_title",
            "slingshot_dark_schedule_title",
            "slingshot_folder_swipe_title",
            "slingshot_face_down_title",
            "slingshot_letter_index_title",
        )
        added.forEach { key -> assertTrue("Missing search row $key", versionSource.contains("R.string.$key") && ids.isNotEmpty()) }
    }

    @Test
    fun `2_0_14 popup widget and stack drag rows are in settings search`() {
        val required = listOf(
            com.android.launcher3.R.string.slingshot_popup_widget to "Popup widget",
            com.android.launcher3.R.string.slingshot_stack_drag_widget_title to "Drag a widget into a stack",
            com.android.launcher3.R.string.slingshot_stack_drag_group_title to "Drag an icon group into a stack",
        )
        required.forEach { (id, name) ->
            val row = SlingshotSearchRegistry.entries.firstOrNull { it.title == id }
            assertNotNull("$name is missing from settings search", row)
            assertNotNull("$name must have a plain description", row?.description)
        }
        val versionSource = File("lawnchair/src/app/lawnchair/slingshot/ui/SettingsSearch.kt").readText()
        listOf(
            "slingshot_popup_widget",
            "slingshot_stack_drag_widget_title",
            "slingshot_stack_drag_group_title",
        ).forEach { key -> assertTrue("Missing search row $key", versionSource.contains("R.string.$key")) }
    }
}
