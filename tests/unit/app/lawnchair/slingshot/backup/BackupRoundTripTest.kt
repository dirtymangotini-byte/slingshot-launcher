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
package app.lawnchair.slingshot.backup

import app.lawnchair.backup.BackupPreview
import app.lawnchair.slingshot.home.FreePlacementCodec
import app.lawnchair.slingshot.home.FreePlacementRecord
import app.lawnchair.slingshot.home.IconGroupApp
import app.lawnchair.slingshot.home.IconGroupAppState
import app.lawnchair.slingshot.home.IconGroupBackup
import app.lawnchair.slingshot.home.IconGroupCodec
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.slingshot.settings.SmallWinsValues
import app.lawnchair.slingshot.stack.StackBackup
import app.lawnchair.slingshot.stack.StackPage
import app.lawnchair.slingshot.stack.StackPageKind
import app.lawnchair.slingshot.stack.StackPageState
import app.lawnchair.slingshot.stack.WidgetStackCodec
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleCodec
import app.lawnchair.usage.PredictionRuleType
import java.io.File
import java.time.DayOfWeek
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip test over the readable backup entries and archive reader. It exports a fixture,
 * wipes the in-memory values, reads the archive and compares every field.
 *
 * Android SQLite (`favorites`, `icon_groups`, `widget_stack_pages`, `prediction_rules`) and the
 * staged file swap in `LawnchairBackup.applyPendingRestore` are not run on the JVM. The
 * [HomeLayoutFixture] part below only models those launcher rows in memory; it does not replace
 * an on-device database restore test.
 */
class BackupRoundTripTest {

    private data class HomeRow(
        val id: Int,
        val container: Int,
        val screen: Int,
        val cellX: Int,
        val cellY: Int,
        val spanX: Int,
        val spanY: Int,
        val itemType: Int,
        val title: String,
        val component: String?,
        val folderColor: Int = 0,
        val folderSort: Int = 0,
        val subgridX: Int = 0,
        val subgridY: Int = 0,
        val freeX: Int = 0,
        val freeY: Int = 0,
        val freeW: Int = 0,
        val freeH: Int = 0,
    )

    private data class HomeLayoutFixture(
        val pages: Int,
        val rows: List<HomeRow>,
    )

    private fun fixtureLayout() = HomeLayoutFixture(
        pages = 3,
        rows = listOf(
            HomeRow(1, -100, 0, 0, 0, 1, 1, 0, "Phone", "com.example.phone/.Main"),
            HomeRow(2, -100, 0, 1, 0, 2, 2, 2, "Tools", null, folderColor = -1234, folderSort = 1, subgridX = 1),
            HomeRow(3, 2, 0, 0, 0, 1, 1, 0, "Maps", "com.example.maps/.Main"),
            HomeRow(
                id = 4,
                container = 2,
                screen = 0,
                cellX = 1,
                cellY = 0,
                spanX = 1,
                spanY = 1,
                itemType = 6,
                title = "Contact: Sam",
                component = "com.example.contacts/.ContactShortcut",
                subgridX = 1,
                subgridY = 1,
                freeX = 1200,
                freeY = 3400,
                freeW = 1800,
                freeH = 2200,
            ),
            HomeRow(5, -100, 2, 3, 4, 2, 1, 6, "Chat with Sam", "com.example.chat/.Shortcut", freeX = 6000, freeY = 7000, freeW = 2000, freeH = 1400),
            HomeRow(6, -100, 1, 0, 0, 1, 1, 0, "Camera", "com.example.camera/.Main"),
            HomeRow(7, -101, 0, 2, 0, 1, 1, 0, "Browser", "com.example.browser/.Main"),
        ),
    )

    private fun fixtureStacks() = listOf(
        StackBackup(
            stackId = 10,
            currentPage = 1,
            pages = listOf(
                StackPage(
                    appWidgetId = 77,
                    provider = "com.example.widget/.Provider",
                    label = "Weather",
                    state = StackPageState.NEEDS_BIND,
                    kind = StackPageKind.WIDGET,
                    groupId = -1,
                ),
                StackPage(
                    appWidgetId = -1,
                    provider = "",
                    label = "Tools group",
                    state = StackPageState.READY,
                    kind = StackPageKind.ICON_GROUP,
                    groupId = 21,
                ),
            ),
        ),
        StackBackup(
            stackId = 11,
            currentPage = 0,
            pages = listOf(
                StackPage(appWidgetId = 78, provider = "com.example.clock/.Provider", label = "Clock"),
            ),
        ),
    )

    private fun fixtureGroups() = listOf(
        IconGroupBackup(
            groupId = 21,
            title = "Tools group",
            gridSize = 3,
            apps = listOf(
                IconGroupApp("com.example.maps/.Main", "Maps", IconGroupAppState.READY),
                IconGroupApp("com.example.gone/.Main", "Gone", IconGroupAppState.MISSING),
            ),
        ),
    )

    // Non-time rules are stored normalized (start and end minutes are 0), as the database does.
    private fun fixtureRules() = listOf(
        PredictionRule(1L, "com.example.phone", PredictionRuleType.ALWAYS_SHOW, startMinute = 0, endMinute = 0, enabled = true),
        PredictionRule(2L, "com.example.games", PredictionRuleType.NEVER_SUGGEST, startMinute = 0, endMinute = 0, enabled = false),
        PredictionRule(3L, "com.example.chat", PredictionRuleType.PLACE, place = PlaceLabel.WORK, startMinute = 0, endMinute = 0),
        PredictionRule(
            id = 4L,
            appKey = "com.example.maps",
            type = PredictionRuleType.TIME_WINDOW,
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            startMinute = 7 * 60,
            endMinute = 9 * 60,
            enabled = true,
        ),
    )

    private fun fixtureFree() = listOf(
        FreePlacementRecord(4, 0, 2, 1200, 3400, 1800, 2200),
        FreePlacementRecord(5, 2, -100, 6000, 7000, 2000, 1400),
    )

    private fun fixtureSmallWins() = SmallWinsValues(
        pureBlackDark = true,
        ultraImmersive = true,
        darkScheduleEnabled = true,
        darkScheduleStartMinute = 21 * 60 + 15,
        darkScheduleEndMinute = 6 * 60 + 45,
        folderSwipeUpExpanded = true,
        faceDownScreenOff = true,
        drawerLetterIndex = true,
    )

    private fun writeArchive(
        dir: File,
        stacksJson: String,
        groupsJson: String,
        rulesJson: String,
        smallWinsJson: String,
        freeJson: String,
    ): File {
        val archive = File(dir, "fixture.slingshotbackup")
        ZipOutputStream(archive.outputStream().buffered()).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            put("manifest.json", """{"format":"slingshot-backup","version":1,"appVersion":"2.0.15","versionCode":29,"createdAt":1790000000000,"contents":3}""".toByteArray())
            put("widget_stacks.json", stacksJson.toByteArray())
            put("icon_groups.json", groupsJson.toByteArray())
            put("prediction_rules.json", rulesJson.toByteArray())
            put("small_wins.json", smallWinsJson.toByteArray())
            put("free_placement.json", freeJson.toByteArray())
            put("backup.zip", "not-a-real-payload".toByteArray())
        }
        return archive
    }

    @Test
    fun `fixture exports wipes and restores every field through the readable backup codecs`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "slingshot-backup-test-${System.nanoTime()}")
        dir.mkdirs()
        try {
            var layout: HomeLayoutFixture? = fixtureLayout()
            var stacks: List<StackBackup>? = fixtureStacks()
            var groups: List<IconGroupBackup>? = fixtureGroups()
            var rules: List<PredictionRule>? = fixtureRules()
            var free: List<FreePlacementRecord>? = fixtureFree()
            var smallWins: SmallWinsValues? = fixtureSmallWins()

            // Export the fixture with the real JSON entry codecs and archive layout.
            val archive = writeArchive(
                dir = dir,
                stacksJson = WidgetStackCodec.encode(stacks!!),
                groupsJson = IconGroupCodec.encode(groups!!),
                rulesJson = PredictionRuleCodec.encode(rules!!),
                smallWinsJson = SmallWinsSettings.encodeJson(smallWins!!),
                freeJson = FreePlacementCodec.encode(free!!),
            )
            val exportedLayout = layout!!.copy(rows = layout!!.rows.toList())

            // Wipe every in-memory value.
            layout = null
            stacks = null
            groups = null
            rules = null
            free = null
            smallWins = null

            // Restore from the archive only.
            val payload = File(dir, "payload.zip")
            val contents = SlingshotArchiveReader.read(archive, payload)
            val manifest = SlingshotBackup.parseManifest(contents.manifestJson ?: "")
            assertNotNull(manifest)
            assertEquals("2.0.15", manifest!!.appVersion)
            assertEquals(29, manifest.versionCode)
            assertEquals(3, manifest.contents)

            val restoredStacks = WidgetStackCodec.decode(contents.stacksJson ?: "")
            val restoredGroups = IconGroupCodec.decode(contents.groupsJson ?: "")
            val restoredRules = PredictionRuleCodec.decodeBackupEntry(contents.rulesJson)
            val restoredFree = FreePlacementCodec.decode(contents.freePlacementJson ?: "")
            val restoredSmallWins = SmallWinsSettings.decodeJson(contents.smallWinsJson)
            layout = exportedLayout

            // Compare stack pages including widget and icon group pages added by drag.
            assertEquals(fixtureStacks(), restoredStacks)
            assertEquals(2, restoredStacks!!.size)
            assertEquals(StackPageKind.WIDGET, restoredStacks[0].pages[0].kind)
            assertEquals(77, restoredStacks[0].pages[0].appWidgetId)
            assertEquals(StackPageState.NEEDS_BIND, restoredStacks[0].pages[0].state)
            assertEquals(1, restoredStacks[0].currentPage)
            assertEquals(StackPageKind.ICON_GROUP, restoredStacks[0].pages[1].kind)
            assertEquals(21, restoredStacks[0].pages[1].groupId)

            // Compare icon groups, order, grid size and missing-app state.
            assertEquals(fixtureGroups(), restoredGroups)
            assertEquals(2, restoredGroups!![0].apps.size)
            assertEquals("com.example.maps/.Main", restoredGroups[0].apps[0].component)
            assertEquals("Gone", restoredGroups[0].apps[1].label)
            assertEquals(IconGroupAppState.MISSING, restoredGroups[0].apps[1].state)
            assertEquals(3, restoredGroups[0].gridSize)

            // Compare all prediction rule fields.
            assertEquals(fixtureRules(), restoredRules)
            assertEquals(PredictionRuleType.TIME_WINDOW, restoredRules!![3].type)
            assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), restoredRules[3].days)
            assertEquals(PlaceLabel.WORK, restoredRules[2].place)
            assertFalse(restoredRules[1].enabled)

            // Compare every free position and size field.
            assertEquals(fixtureFree(), restoredFree)
            assertEquals(1200, restoredFree!![0].freeX)
            assertEquals(3400, restoredFree[0].freeY)
            assertEquals(1800, restoredFree[0].freeW)
            assertEquals(2200, restoredFree[0].freeH)
            assertEquals(2, restoredFree[1].screenId)

            // Compare every small setting field.
            assertEquals(fixtureSmallWins(), restoredSmallWins)

            // Compare the in-memory launcher layout fixture field by field (pages, folders,
            // shortcuts, contact shortcuts, subgrid offsets and free fields).
            val restoredLayout = layout!!
            assertEquals(exportedLayout.pages, restoredLayout.pages)
            assertEquals(exportedLayout.rows.size, restoredLayout.rows.size)
            exportedLayout.rows.zip(restoredLayout.rows).forEach { (expected, actual) ->
                assertEquals(expected.id, actual.id)
                assertEquals(expected.container, actual.container)
                assertEquals(expected.screen, actual.screen)
                assertEquals(expected.cellX, actual.cellX)
                assertEquals(expected.cellY, actual.cellY)
                assertEquals(expected.spanX, actual.spanX)
                assertEquals(expected.spanY, actual.spanY)
                assertEquals(expected.itemType, actual.itemType)
                assertEquals(expected.title, actual.title)
                assertEquals(expected.component, actual.component)
                assertEquals(expected.folderColor, actual.folderColor)
                assertEquals(expected.folderSort, actual.folderSort)
                assertEquals(expected.subgridX, actual.subgridX)
                assertEquals(expected.subgridY, actual.subgridY)
                assertEquals(expected.freeX, actual.freeX)
                assertEquals(expected.freeY, actual.freeY)
                assertEquals(expected.freeW, actual.freeW)
                assertEquals(expected.freeH, actual.freeH)
            }
            assertEquals(3, restoredLayout.pages)
            assertEquals(1, restoredLayout.rows.count { it.itemType == 2 })
            assertEquals(2, restoredLayout.rows.count { it.container == 2 })
            assertEquals(2, restoredLayout.rows.count { it.itemType == 6 })
            assertEquals(2, restoredLayout.rows.count { it.freeW > 0 && it.freeH > 0 })

            // Preview counts from the readable entries match the fixture.
            val preview = BackupPreview.fromReadable(
                stacksJson = contents.stacksJson,
                groupsJson = contents.groupsJson,
                rulesJson = contents.rulesJson,
                freePlacementJson = contents.freePlacementJson,
                smallWinsJson = contents.smallWinsJson,
            )
            assertEquals(2, preview.widgetStacks)
            assertEquals(3, preview.stackPages)
            assertEquals(1, preview.iconGroups)
            assertEquals(2, preview.freePlaced)
            assertEquals(4, preview.predictionRules)
            assertEquals(1, preview.settingsFiles)
            assertNull(preview.pages) // The launcher database is not parsed in this JVM test.
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `broken readable entries give unknown counts instead of wrong zero or a crash`() {
        val preview = BackupPreview.fromReadable(
            stacksJson = "{not json",
            groupsJson = "{\"version\":99,\"groups\":[]}",
            rulesJson = "not json",
            freePlacementJson = "[]",
            smallWinsJson = null,
        )
        assertNull(preview.widgetStacks)
        assertNull(preview.stackPages)
        assertNull(preview.iconGroups)
        assertNull(preview.freePlaced)
        assertNull(preview.predictionRules)
        assertNull(preview.settingsFiles)
        assertFalse(preview.layoutCountsAvailable)
    }

    @Test
    fun `settings entries include all settings files and exclude on-phone learned and cached data`() {
        assertTrue(BackupPreview.isSettingsEntry("slingshot_prefs.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_free_placement.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_integrations.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_live_cards.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_groups.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_app_categories.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_small_wins.xml"))
        assertTrue(BackupPreview.isSettingsEntry("com.android.launcher3.prefs.xml"))
        assertTrue(BackupPreview.isSettingsEntry("slingshot_future_setting.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_usage.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_news_articles.xml"))
        assertFalse(BackupPreview.isSettingsEntry("slingshot_crash_notify.xml"))
        assertFalse(BackupPreview.isSettingsEntry("launcher.db"))
    }
}
