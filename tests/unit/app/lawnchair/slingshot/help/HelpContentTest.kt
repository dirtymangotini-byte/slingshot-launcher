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
package app.lawnchair.slingshot.help

import app.lawnchair.slingshot.ui.SearchEntryRes
import app.lawnchair.slingshot.ui.SettingDestination
import app.lawnchair.slingshot.ui.SlingshotSearchRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpContentTest {

    private val stringFields: Map<String, Int> by lazy {
        val clazz = Class.forName("com.android.launcher3.R\$string")
        clazz.declaredFields
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType }
            .associate { field ->
                field.isAccessible = true
                field.name to field.getInt(null)
            }
    }

    @Test
    fun `simple mode hides only advanced search rows`() {
        val title = com.android.launcher3.R.string.slingshot_dock
        val group = com.android.launcher3.R.string.slingshot_settings_label
        val core = SearchEntryRes(title, null, group, SettingDestination.DOCK)
        val advanced = SearchEntryRes(title, null, group, SettingDestination.PAGE_EFFECTS, advanced = true)
        val entries = listOf(core, advanced, core.copy(destination = SettingDestination.HOME_SCREEN))

        assertEquals(3, SimpleMode.filterSearchEntries(entries, simpleMode = false).size)
        val filtered = SimpleMode.filterSearchEntries(entries, simpleMode = true)
        assertEquals(2, filtered.size)
        assertTrue(filtered.none { it.advanced })
        assertTrue(filtered.any { it.destination == SettingDestination.DOCK })
        assertTrue(filtered.any { it.destination == SettingDestination.HOME_SCREEN })
    }

    @Test
    fun `simple mode filters real advanced rows and keeps core destinations`() {
        val entries = SlingshotSearchRegistry.entries
        val normal = SimpleMode.filterSearchEntries(entries, simpleMode = false)
        val simple = SimpleMode.filterSearchEntries(entries, simpleMode = true)
        assertEquals(entries.size, normal.size)
        assertTrue("Simple mode should hide some advanced rows", simple.size < normal.size)
        val hidden = entries.filter { it.advanced }
        assertTrue(hidden.any { it.title == com.android.launcher3.R.string.slingshot_free_placement })
        assertTrue(hidden.any { it.title == com.android.launcher3.R.string.slingshot_app_rules_title })
        assertTrue(hidden.any { it.title == com.android.launcher3.R.string.slingshot_drawer_effect })
        assertTrue(hidden.any { it.title == com.android.launcher3.R.string.slingshot_integrations_messages })
        val coreDestinations = listOf(
            SettingDestination.HOME_SCREEN,
            SettingDestination.APP_DRAWER,
            SettingDestination.FOLDERS,
            SettingDestination.DOCK,
            SettingDestination.ICON_STYLE,
            SettingDestination.GESTURES,
            SettingDestination.NEWS,
            SettingDestination.BACKUP,
            SettingDestination.ABOUT,
            SettingDestination.SIMPLE_MODE,
            SettingDestination.NOVA_HELP,
            SettingDestination.YOUR_DATA,
            SettingDestination.OEM_GESTURES,
        )
        coreDestinations.forEach { destination ->
            assertTrue("$destination should stay in Simple mode", simple.any { it.destination == destination })
        }
    }

    @Test
    fun `new settings have search entries and simple mode keeps its own row`() {
        val entries = SlingshotSearchRegistry.entries
        assertTrue(entries.any { it.destination == SettingDestination.SIMPLE_MODE })
        assertTrue(entries.any { it.destination == SettingDestination.NOVA_HELP })
        assertTrue(entries.any { it.destination == SettingDestination.YOUR_DATA })
        assertTrue(entries.any { it.destination == SettingDestination.OEM_GESTURES })
        val simpleModeRow = entries.firstOrNull { it.destination == SettingDestination.SIMPLE_MODE }
        assertNotNull(simpleModeRow)
        assertFalse("Simple mode must not hide itself", simpleModeRow!!.advanced)
    }

    @Test
    fun `help content is populated and every string resource resolves`() {
        val valid = stringFields.values.toSet()
        fun check(id: Int, label: String) {
            assertTrue("$label is zero", id != 0)
            assertTrue("$label is not a valid string resource: $id", id in valid)
        }
        val ids = buildList {
            add(NovaHelpContent.intro)
            addAll(NovaHelpContent.headings)
            NovaHelpContent.imports.forEach { add(it.title); add(it.body) }
            NovaHelpContent.doesNotImport.forEach { add(it.title); add(it.body) }
            addAll(NovaHelpContent.manual)

            add(YourDataContent.intro)
            add(YourDataContent.statement)
            add(YourDataContent.network.title)
            add(YourDataContent.network.body)
            YourDataContent.permissions.forEach { add(it.title); add(it.body) }
            addAll(YourDataContent.onPhone)
            add(YourDataContent.services.title)
            add(YourDataContent.services.body)
            addAll(YourDataContent.headings)

            add(OemGestureContent.intro)
            add(OemGestureContent.general)
            addAll(OemGestureContent.headings)
            OemGestureContent.samsung.forEach { add(it.title); add(it.body) }
            OemGestureContent.oneplus.forEach { add(it.title); add(it.body) }
            OemGestureContent.xiaomi.forEach { add(it.title); add(it.body) }
        }
        ids.forEachIndexed { index, id -> check(id, "help string $index") }
        assertTrue(NovaHelpContent.imports.size >= 4)
        assertTrue(NovaHelpContent.doesNotImport.size >= 3)
        assertTrue(NovaHelpContent.manual.size >= 4)
        assertTrue(YourDataContent.permissions.size >= 8)
        assertTrue(YourDataContent.onPhone.size >= 3)
        assertTrue(OemGestureContent.samsung.size >= 3)
        assertTrue(OemGestureContent.oneplus.size >= 3)
        assertTrue(OemGestureContent.xiaomi.size >= 3)
    }

    @Test
    fun `deep links and help screens are wired for the smoke test`() {
        val routes = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceRoutes.kt").readText()
        val nav = File("lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt").readText()
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt").readText()
        val screens = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotHelpScreens.kt").readText()
        val slugs = listOf(
            "slingshot-simple-mode" to "SlingshotSimpleMode",
            "slingshot-nova-help" to "SlingshotNovaHelp",
            "slingshot-your-data" to "SlingshotYourData",
            "slingshot-oem-gestures" to "SlingshotOemGestures",
            "slingshot-whats-new" to "SlingshotWhatsNew",
            "slingshot-update" to "SlingshotUpdate",
            "slingshot-icon-style" to "SlingshotIconStyle",
            "slingshot-page-effects" to "SlingshotPageEffects",
            "slingshot-news" to "SlingshotNews",
            "slingshot-integrations" to "SlingshotIntegrations",
            "slingshot-categories" to "SlingshotCategories",
            "slingshot-dock-search" to "SlingshotDockSearch",
            "slingshot-backup" to "SlingshotBackup",
        )
        slugs.forEach { (slug, route) ->
            assertTrue("Missing deep link slug $slug", routes.contains(slug))
            assertTrue("Route $route is not a deep link", routes.contains("data object $route : PreferenceRoute, PreferenceDeepLink"))
            assertTrue("Missing composable for $route", nav.contains("composable<$route>"))
        }
        assertTrue(screens.contains("fun SlingshotNovaHelpPreference"))
        assertTrue(screens.contains("fun SlingshotYourDataPreference"))
        assertTrue(screens.contains("fun SlingshotOemGesturesPreference"))
        assertTrue(screens.contains("fun SlingshotSimpleModePreference"))
        assertTrue(settings.contains("SlingshotNovaHelp"))
        assertTrue(settings.contains("SlingshotYourData"))
        assertTrue(settings.contains("SlingshotOemGestures"))
        assertTrue(settings.contains("SlingshotSimpleMode"))
    }
}
