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
package app.lawnchair.slingshot.categories

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCategoriesTest {

    private data class FakeApp(
        val key: String,
        val label: String,
        val pkg: String,
        val androidCategory: String? = null,
        val installTime: Long = 0L,
    )

    // Category suggestion

    @Test
    fun knownPackagesGetTheirBuiltInCategory() {
        assertEquals(AppCategories.COMMUNICATION, AppCategories.suggest("com.whatsapp"))
        assertEquals(AppCategories.MEDIA, AppCategories.suggest("com.spotify.music"))
        assertEquals(AppCategories.MEDIA, AppCategories.suggest("com.netflix.mediaclient"))
        assertEquals(AppCategories.GAMES, AppCategories.suggest("com.king.candycrushsaga"))
        assertEquals(AppCategories.SHOPPING, AppCategories.suggest("com.amazon.mShop.android.shopping"))
        assertEquals(AppCategories.TRAVEL, AppCategories.suggest("com.google.android.apps.maps"))
        assertEquals(AppCategories.FINANCE, AppCategories.suggest("com.revolut.revolut"))
        assertEquals(AppCategories.FOOD, AppCategories.suggest("com.deliveroo.orderapp"))
        assertEquals(AppCategories.WORK, AppCategories.suggest("com.slack"))
        assertEquals(AppCategories.TOOLS, AppCategories.suggest("com.android.settings"))
        assertEquals(AppCategories.NEWS, AppCategories.suggest("com.guardian"))
        assertEquals(AppCategories.HEALTH, AppCategories.suggest("com.strava"))
    }

    @Test
    fun gamePublisherPrefixGivesGames() {
        assertEquals(AppCategories.GAMES, AppCategories.suggest("com.supercell.somefuturegame"))
        assertEquals(AppCategories.GAMES, AppCategories.suggest("com.king.unknownsaga"))
    }

    @Test
    fun androidCategoryIsUsedWhenPackageIsUnknown() {
        assertEquals(
            AppCategories.GAMES,
            AppCategories.suggest("org.example.unknown", "android.intent.category.APP_GAMES"),
        )
        assertEquals(
            AppCategories.TRAVEL,
            AppCategories.suggest("org.example.unknown", "android.intent.category.APP_MAPS"),
        )
        assertEquals(
            AppCategories.MEDIA,
            AppCategories.suggest("org.example.unknown", "android.intent.category.APP_MUSIC"),
        )
        assertEquals(
            AppCategories.COMMUNICATION,
            AppCategories.suggest("org.example.unknown", "android.intent.category.SOCIAL"),
        )
        assertEquals(
            AppCategories.WORK,
            AppCategories.suggest("org.example.unknown", "android.intent.category.APP_CALENDAR"),
        )
    }

    @Test
    fun packageNameWordsAreAFallback() {
        assertEquals(AppCategories.GAMES, AppCategories.suggest("org.example.puzzlebox"))
        assertEquals(AppCategories.FINANCE, AppCategories.suggest("org.example.mybank"))
        assertEquals(AppCategories.NEWS, AppCategories.suggest("org.example.dailynews"))
        assertEquals(AppCategories.FOOD, AppCategories.suggest("org.example.recipebook"))
        assertEquals(AppCategories.TRAVEL, AppCategories.suggest("org.example.flightfinder"))
        assertEquals(AppCategories.HEALTH, AppCategories.suggest("org.example.workout"))
        assertEquals(AppCategories.MEDIA, AppCategories.suggest("org.example.videoplayer"))
        assertEquals(AppCategories.TOOLS, AppCategories.suggest("org.example.weather"))
    }

    @Test
    fun unknownAppFallsBackToOther() {
        assertEquals(AppCategories.OTHER, AppCategories.suggest("org.example.zzzq"))
        assertEquals(AppCategories.OTHER, AppCategories.suggest("", null))
    }

    @Test
    fun userChoiceBeatsTheSuggestion() {
        assertEquals(
            AppCategories.WORK,
            AppCategories.categoryFor("com.whatsapp", null, AppCategories.WORK),
        )
        assertEquals(
            AppCategories.COMMUNICATION,
            AppCategories.categoryFor("com.whatsapp", null, null),
        )
        assertEquals(
            AppCategories.COMMUNICATION,
            AppCategories.categoryFor("com.whatsapp", null, "  "),
        )
    }

    // Grouping

    @Test
    fun groupingFollowsUserCategoryOrderAndSkipsEmptyOnes() {
        val apps = listOf(
            FakeApp("a", "Amazon", "com.amazon.mShop.android.shopping"),
            FakeApp("b", "WhatsApp", "com.whatsapp"),
            FakeApp("c", "Candy Crush", "com.king.candycrushsaga"),
            FakeApp("d", "Telegram", "org.telegram.messenger"),
            FakeApp("e", "Unknown", "org.example.zzzq"),
        )
        val order = listOf(AppCategories.GAMES, AppCategories.COMMUNICATION, AppCategories.SHOPPING, AppCategories.OTHER)
        val sections = AppCategories.groupAppsByCategory(
            apps = apps,
            categoryOrder = order,
            keyOf = { it.key },
            packageOf = { it.pkg },
            androidCategoryOf = { it.androidCategory },
            overrides = emptyMap(),
        )
        assertEquals(
            listOf(AppCategories.GAMES, AppCategories.COMMUNICATION, AppCategories.SHOPPING, AppCategories.OTHER),
            sections.map { it.categoryId },
        )
        assertEquals(listOf("c"), sections[0].apps.map { it.key })
        assertEquals(listOf("b", "d"), sections[1].apps.map { it.key })
        assertEquals(listOf("a"), sections[2].apps.map { it.key })
        assertEquals(listOf("e"), sections[3].apps.map { it.key })
    }

    @Test
    fun overrideMovesAnAppToAnotherCategory() {
        val apps = listOf(
            FakeApp("wa", "WhatsApp", "com.whatsapp"),
            FakeApp("yt", "YouTube", "com.google.android.youtube"),
        )
        val order = AppCategories.BUILT_IN_ORDER
        val sections = AppCategories.groupAppsByCategory(
            apps = apps,
            categoryOrder = order,
            keyOf = { it.key },
            packageOf = { it.pkg },
            androidCategoryOf = { it.androidCategory },
            overrides = mapOf("yt" to AppCategories.WORK),
        )
        val comm = sections.first { it.categoryId == AppCategories.COMMUNICATION }
        val work = sections.first { it.categoryId == AppCategories.WORK }
        assertEquals(listOf("wa"), comm.apps.map { it.key })
        assertEquals(listOf("yt"), work.apps.map { it.key })
        assertTrue(sections.none { it.categoryId == AppCategories.MEDIA })
    }

    @Test
    fun userCategoryIsUsedInItsOrderPosition() {
        val apps = listOf(
            FakeApp("wa", "WhatsApp", "com.whatsapp"),
            FakeApp("doc", "My Notes", "com.mine.notes"),
        )
        val order = listOf("user:mine", AppCategories.COMMUNICATION, AppCategories.OTHER)
        val sections = AppCategories.groupAppsByCategory(
            apps = apps,
            categoryOrder = order,
            keyOf = { it.key },
            packageOf = { it.pkg },
            androidCategoryOf = { it.androidCategory },
            overrides = mapOf("doc" to "user:mine"),
        )
        assertEquals("user:mine", sections.first().categoryId)
        assertEquals(listOf("doc"), sections.first().apps.map { it.key })
    }

    @Test
    fun removedCategoryFallsBackToOther() {
        val apps = listOf(FakeApp("x", "X", "com.example.x"))
        val sections = AppCategories.groupAppsByCategory(
            apps = apps,
            categoryOrder = listOf(AppCategories.OTHER),
            keyOf = { it.key },
            packageOf = { it.pkg },
            androidCategoryOf = { it.androidCategory },
            overrides = mapOf("x" to "user:gone"),
        )
        assertEquals(listOf(AppCategories.OTHER), sections.map { it.categoryId })
        assertEquals(listOf("x"), sections.first().apps.map { it.key })
    }

    @Test
    fun groupingWithNoAppsIsEmpty() {
        assertTrue(
            AppCategories.groupAppsByCategory(
                apps = emptyList<FakeApp>(),
                categoryOrder = AppCategories.BUILT_IN_ORDER,
                keyOf = { it.key },
                packageOf = { it.pkg },
                androidCategoryOf = { it.androidCategory },
                overrides = emptyMap(),
            ).isEmpty(),
        )
    }

    // Sort orders

    private val sortable = listOf(
        FakeApp("d", "delta", "p.d", installTime = 300L),
        FakeApp("a", "Alpha", "p.a", installTime = 100L),
        FakeApp("b", "beta", "p.b", installTime = 500L),
        FakeApp("c", "Charlie", "p.c", installTime = 200L),
    )

    private fun sorted(
        sort: CategorySort,
        counts: Map<String, Int> = emptyMap(),
        lastUsed: Map<String, Long> = emptyMap(),
    ) = AppCategories.sortApps(
        apps = sortable,
        sort = sort,
        keyOf = { it.key },
        labelOf = { it.label },
        installTimeOf = { it.installTime },
        usageCounts = counts,
        lastUsed = lastUsed,
    ).map { it.key }

    @Test
    fun sortByNameIsCaseInsensitiveAToZ() {
        assertEquals(listOf("a", "b", "c", "d"), sorted(CategorySort.NAME))
    }

    @Test
    fun sortByMostUsedPutsHighestCountFirstAndTiesByName() {
        val counts = mapOf("d" to 5, "a" to 2, "c" to 2, "b" to 9)
        assertEquals(listOf("b", "d", "a", "c"), sorted(CategorySort.MOST_USED, counts = counts))
    }

    @Test
    fun sortByMostUsedWithNoUsageKeepsNameOrder() {
        assertEquals(listOf("a", "b", "c", "d"), sorted(CategorySort.MOST_USED))
    }

    @Test
    fun sortByRecentlyInstalledPutsNewestFirst() {
        assertEquals(listOf("b", "d", "c", "a"), sorted(CategorySort.RECENTLY_INSTALLED))
    }

    @Test
    fun sortByRecentlyUsedPutsLastUsedFirst() {
        val lastUsed = mapOf("a" to 900L, "c" to 1000L, "d" to 700L)
        assertEquals(listOf("c", "a", "d", "b"), sorted(CategorySort.RECENTLY_USED, lastUsed = lastUsed))
    }

    @Test
    fun sortOrdersAreStableWithOneAppOrNone() {
        assertEquals(emptyList<String>(), AppCategories.sortApps(emptyList<FakeApp>(), CategorySort.NAME, { it.key }, { it.label }).map { it.key })
        val one = listOf(FakeApp("x", "X", "p.x"))
        assertEquals(listOf("x"), AppCategories.sortApps(one, CategorySort.MOST_USED, { it.key }, { it.label }).map { it.key })
    }

    @Test
    fun categoryOrderKeepsStoredOrderAndDropsDuplicates() {
        val all = listOf("a", "b", "user:mine")
        assertEquals(
            listOf("b", "a", "user:mine"),
            AppCategoryStore.mergeOrder(listOf("b", "a", "b", "gone"), all),
        )
        assertEquals(
            listOf("a", "b", "user:mine"),
            AppCategoryStore.mergeOrder(listOf("a", "b", "user:mine", "user:mine"), all),
        )
        assertEquals(all, AppCategoryStore.mergeOrder(emptyList(), all))
        val source = File("lawnchair/src/app/lawnchair/slingshot/categories/AppCategoryStore.kt").readText()
        assertTrue(!source.contains("order(context) + id"))
    }

    @Test
    fun `categories default to pages and still filter the drawer when app groups exist`() {
        assertEquals(DrawerGrouping.PAGES, AppCategoryStore.defaultGrouping())
        val store = File("lawnchair/src/app/lawnchair/slingshot/categories/AppCategoryStore.kt").readText()
        assertTrue(store.contains("drawerGroupingDefault" ).not())
        assertTrue(store.contains("fun grouping(context: Context): DrawerGrouping"))
        assertTrue(store.contains("?: defaultGrouping()"))
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        // Custom groups must no longer return early before the category grouping code runs.
        assertTrue(list.contains("catsEnabled && grouping != DrawerGrouping.FLAT"))
        assertTrue(list.contains("addCategoryPages(categoryApps, orderedApps, pos, tabGroups)"))
        assertTrue(list.contains("DrawerTabs.hiddenFromMainList(groups)"))
        assertTrue(list.contains("addGroupTabEntries(entries, tabs)"))
        val journey = File("scripts/ci-feature-journey.py").readText()
        assertTrue(journey.contains("categories filter app drawer"))
        assertTrue(journey.contains("ALL_APPS"))
        assertTrue(journey.contains("wait_text(\"All apps\""))
    }

    @Test
    fun enumIdsRoundTrip() {
        assertEquals(DrawerGrouping.FLAT, DrawerGrouping.fromId("flat"))
        assertEquals(DrawerGrouping.SECTIONS, DrawerGrouping.fromId("sections"))
        assertEquals(DrawerGrouping.PAGES, DrawerGrouping.fromId("pages"))
        assertEquals(DrawerGrouping.FLAT, DrawerGrouping.fromId(null))
        assertEquals(DrawerGrouping.FLAT, DrawerGrouping.fromId("bogus"))
        assertEquals(CategorySort.NAME, CategorySort.fromId("name"))
        assertEquals(CategorySort.MOST_USED, CategorySort.fromId("most_used"))
        assertEquals(CategorySort.RECENTLY_INSTALLED, CategorySort.fromId("recently_installed"))
        assertEquals(CategorySort.RECENTLY_USED, CategorySort.fromId("recently_used"))
        assertEquals(CategorySort.NAME, CategorySort.fromId("bogus"))
    }
}
