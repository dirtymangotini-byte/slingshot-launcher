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
package app.lawnchair.slingshot.usage

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleUsageSourceTest {

    @Test
    fun `old Lawnchair and system suggestion path is deleted`() {
        listOf(
            "LawnchairAppPredictor.kt",
            "LawnchairPredictionEngine.kt",
            "LawnchairPredictionManager.kt",
            "LawnchairPredictionStore.kt",
            "PredictionMode.kt",
            "PredictionAppKey.kt",
            "PredictionEventResolver.kt",
            "UsageStatsRanker.kt",
        ).forEach { name ->
            assertFalse("Old predictor file still exists: $name", File("lawnchair/src/app/lawnchair/predictions/$name").exists())
        }
        assertFalse(File("lawnchair/src/app/lawnchair/ui/preferences/destinations/DismissedPredictionAppsPreferences.kt").exists())
        val delegate = File("lawnchair/src/app/lawnchair/predictions/LawnchairModelDelegate.kt").readText()
        listOf("LawnchairAppPredictor", "SystemPredictor", "PredictionMode", "enableGlobalPrediction").forEach {
            assertFalse("Old predictor still in delegate: $it", delegate.contains(it))
        }
        assertTrue(delegate.contains("PredictedContainerInfo(mHotseatPredictionState.containerId, emptyList())"))
        val row = File("quickstep/src/com/android/launcher3/appprediction/PredictionRowView.java").readText()
        assertFalse(row.contains("getShowSuggestedAppsInDrawer"))
        assertTrue(row.contains("setVisibility(GONE)"))
        assertTrue(row.contains("public boolean hasVisibleContent() {\n        return false;"))
        val prefs2 = File("lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt").readText()
        listOf("enableGlobalPrediction", "predictionMode", "showSuggestedAppsInDrawer", "PredictionMode").forEach {
            assertFalse("Old prediction preference still exists: $it", prefs2.contains(it))
        }
        val predictionsUi = File("lawnchair/src/app/lawnchair/ui/preferences/destinations/PredictionsPreferences.kt").readText()
        listOf("LawnchairPredictor", "SystemPredictor", "LawnchairPredictionManager").forEach {
            assertFalse("Old predictions UI still references $it", predictionsUi.contains(it))
        }
    }

    @Test
    fun `most used and predicted rows use one UsageStore source and no explanation text`() {
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        assertTrue(list.contains("usageStore.getMostUsed(visibleKeys, limit)"))
        assertTrue(list.contains("usageStore.getPredictedItems("))
        assertFalse(list.contains("reasons = shown.map"))
        val adapter = File("lawnchair/src/app/lawnchair/allapps/SlingshotAllAppsAdapter.kt").readText()
        assertFalse(adapter.contains("reasonView"))
        assertFalse(adapter.contains("val reason = item.reasons"))
        val rules = File("lawnchair/src/app/lawnchair/usage/PredictionRules.kt").readText()
        assertFalse(rules.contains("You open this at"))
        assertFalse(rules.contains("Based on your recent use"))
        val usage = File("lawnchair/src/app/lawnchair/usage/UsageStore.kt").readText()
        assertTrue(usage.contains("fun recordLaunch("))
        assertTrue(usage.contains("fun getMostUsed("))
        assertTrue(usage.contains("fun getPredictedItems("))
        assertTrue(usage.contains("PREFS_NAME = \"slingshot_usage\""))
        val recorder = File("lawnchair/src/app/lawnchair/usage/UsageStore.kt").readText()
        assertTrue(recorder.contains("UsageStore.getInstance(appContext).recordLaunch(key, timestamp, location)"))
    }

    @Test
    fun `most used and predicted rows share apps only at display time and fill the free slots`() {
        val list = File("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt").readText()
        assertTrue(list.contains("SlingshotUsage.predictedWithoutOverlap("))
        assertTrue(list.contains("limit = limit + excludedKeys.size"))
        assertTrue(list.contains("if (prefs.showMostUsedApps.get()) mostUsedKeys else emptySet()"))
        val usage = File("lawnchair/src/app/lawnchair/usage/SlingshotUsage.kt").readText()
        assertTrue(usage.contains("fun predictedWithoutOverlap("))
        val store = File("lawnchair/src/app/lawnchair/usage/UsageStore.kt").readText()
        assertFalse(store.contains("mostUsedKeys"))
        assertFalse(store.contains("predictedWithoutOverlap"))
        val adapter = File("lawnchair/src/app/lawnchair/allapps/SlingshotAllAppsAdapter.kt").readText()
        assertTrue(adapter.contains("item.apps.forEachIndexed { index, app ->"))
        assertTrue(adapter.contains("icon.applyFromApplicationInfo(app)"))
        assertTrue(adapter.contains("icon.setOnClickListener(mOnIconClickListener)"))
        assertTrue(adapter.contains("icon.setOnLongClickListener(mOnIconLongClickListener)"))
    }

    @Test
    fun `places screen is event driven accessible and asks for location permission`() {
        val places = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotPlacesSettings.kt").readText()
        assertTrue(places.contains("PlaceAccess.state("))
        assertTrue(places.contains("R.string.slingshot_places_need_location"))
        assertTrue(places.contains("RequestPermission()"))
        assertTrue(places.contains("heightIn(min = 48.dp)"))
        assertTrue(places.contains("contentDescription = rowLabel"))
        assertTrue(places.contains("contentDescription = mapLabel"))
        assertTrue(places.contains("R.string.slingshot_places_row_label"))
        assertTrue(places.contains("usageStore.addListener(listener)"))
        assertFalse(places.contains("delay("))
        val builder = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotRuleBuilder.kt").readText()
        assertTrue(builder.contains("PlaceStore.getInstance(context).apply("))
        assertTrue(builder.contains("placeId = learned.id"))
        assertTrue(builder.contains("placeName = learned.name"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        listOf(
            "slingshot_places_title",
            "slingshot_places_desc",
            "slingshot_places_need_location",
            "slingshot_places_allow_location",
            "slingshot_places_rename",
            "slingshot_places_forget",
            "slingshot_places_row_label",
            "slingshot_places_launches",
            "slingshot_places_distance_here_m",
        ).forEach { key -> assertTrue("Missing string $key", strings.contains("name=\"$key\"")) }
    }
}
