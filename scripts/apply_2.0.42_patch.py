#!/usr/bin/env python3
"""Apply the Slingshot 2.0.42 edits to an existing checkout."""

from pathlib import Path


def rep(path, pairs):
    p = Path(path)
    s = p.read_text()
    for a, b in pairs:
        if a not in s:
            raise SystemExit(f"missing {a!r} in {path}")
        s = s.replace(a, b)
    p.write_text(s)


rep("lawnchair/src/app/lawnchair/usage/SlingshotUsage.kt", [(
    """    /** Time decay: 1.0 at the launch time, 0.5 after 72 hours. */
    fun recencyWeight(ageMillis: Long): Double {""",
    """    /**
     * Predicted row overlap rule: when Most used and Predicted are both shown, an app that is
     * already in Most used is not repeated in Predicted. [candidates] is the ranked prediction
     * list and [excluded] holds the apps Most used shows. The first [limit] apps that are not
     * excluded are returned. Fewer apps come back when there are not enough other candidates.
     */
    fun predictedWithoutOverlap(
        candidates: List<String>,
        excluded: Set<String>,
        limit: Int,
    ): List<String> {
        if (limit <= 0) return emptyList()
        val result = ArrayList<String>(minOf(limit, candidates.size))
        for (key in candidates) {
            if (key in excluded || key in result) continue
            result.add(key)
            if (result.size == limit) break
        }
        return result
    }

    /** Time decay: 1.0 at the launch time, 0.5 after 72 hours. */
    fun recencyWeight(ageMillis: Long): Double {""",
)])

rep("lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt", [
    (
        "import app.lawnchair.usage.LocationSignal\nimport app.lawnchair.usage.UsageStore",
        "import app.lawnchair.usage.LocationSignal\nimport app.lawnchair.usage.SlingshotUsage\nimport app.lawnchair.usage.UsageStore",
    ),
    (
        """        if (prefs.showMostUsedApps.get()) {
            val limit = prefs.mostUsedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val keys = usageStore.getMostUsed(visibleKeys, limit)
            val apps = keys.mapNotNull { keyToApp[it] }
            if (apps.isNotEmpty()) {
                mAdapterItems.add(
                    SlingshotAllAppsAdapter.SlingshotRowAdapterItem(
                        context.getString(R.string.slingshot_drawer_most_used),
                        apps,
                    ),
                )
                position++
            }
        }

        if (prefs.showPredictedApps.get()) {
            val limit = prefs.predictedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val location = if (prefs.usageLocationEnabled.get()) {
                LocationSignal.currentLocation(context)
            } else {
                null
            }
            val items = usageStore.getPredictedItems(
                visibleKeys = visibleKeys,
                limit = limit,
                nowMillis = System.currentTimeMillis(),
                location = location,
            )
            val shown = items.mapNotNull { item -> keyToApp[item.key]?.let { item to it } }
            val apps = shown.map { it.second }
            if (apps.isNotEmpty()) {""",
        """        var mostUsedKeys = emptySet<String>()
        if (prefs.showMostUsedApps.get()) {
            val limit = prefs.mostUsedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            val keys = usageStore.getMostUsed(visibleKeys, limit)
            val apps = keys.mapNotNull { keyToApp[it] }
            if (apps.isNotEmpty()) {
                mostUsedKeys = keys.toSet()
                mAdapterItems.add(
                    SlingshotAllAppsAdapter.SlingshotRowAdapterItem(
                        context.getString(R.string.slingshot_drawer_most_used),
                        apps,
                    ),
                )
                position++
            }
        }

        if (prefs.showPredictedApps.get()) {
            val limit = prefs.predictedAppCount.get().coerceIn(1, MAX_ROW_APPS)
            // 2.0.42: display-time only. When Most used is shown too, Predicted leaves those
            // apps out and asks for enough ranked candidates to fill the same number of slots.
            val excludedKeys = if (prefs.showMostUsedApps.get()) mostUsedKeys else emptySet()
            val location = if (prefs.usageLocationEnabled.get()) {
                LocationSignal.currentLocation(context)
            } else {
                null
            }
            val items = usageStore.getPredictedItems(
                visibleKeys = visibleKeys,
                limit = limit + excludedKeys.size,
                nowMillis = System.currentTimeMillis(),
                location = location,
            )
            val itemByKey = items.associateBy { it.key }
            val rankedKeys = SlingshotUsage.predictedWithoutOverlap(
                candidates = items.map { it.key },
                excluded = excludedKeys,
                limit = limit,
            )
            val shown = rankedKeys.mapNotNull { key ->
                itemByKey[key]?.let { item -> keyToApp[key]?.let { item to it } }
            }
            val apps = shown.map { it.second }
            if (apps.isNotEmpty()) {""",
    ),
])

rep("tests/unit/app/lawnchair/slingshot/usage/SlingshotUsageTest.kt", [(
    """    @Test
    fun `distance helper is zero for the same point and about 150 m for a small offset`() {""",
    """    @Test
    fun `predicted overlap drops several most used apps and fills the slots with the next ranked apps`() {
        val candidates = listOf("chrome", "gmail", "maps", "photos", "camera", "calendar", "clock")
        val excluded = setOf("chrome", "gmail", "maps")
        val shown = SlingshotUsage.predictedWithoutOverlap(candidates, excluded, 4)
        assertEquals(listOf("photos", "camera", "calendar", "clock"), shown)
        assertEquals(4, shown.size)
        assertFalse(shown.any { it in excluded })
    }

    @Test
    fun `predicted overlap shows fewer apps when there are not enough other candidates`() {
        val candidates = listOf("chrome", "gmail", "maps")
        val excluded = setOf("chrome", "gmail", "photos")
        val shown = SlingshotUsage.predictedWithoutOverlap(candidates, excluded, 4)
        assertEquals(listOf("maps"), shown)
        assertEquals(shown.size, shown.toSet().size)
        assertEquals(
            emptyList<String>(),
            SlingshotUsage.predictedWithoutOverlap(candidates, setOf("chrome", "gmail", "maps"), 4),
        )
    }

    @Test
    fun `predicted overlap keeps the full ranked list when most used is off`() {
        val candidates = listOf("chrome", "maps", "camera")
        assertEquals(candidates, SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 3))
        assertEquals(listOf("chrome", "maps"), SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 2))
        assertEquals(emptyList<String>(), SlingshotUsage.predictedWithoutOverlap(candidates, emptySet(), 0))
    }

    @Test
    fun `distance helper is zero for the same point and about 150 m for a small offset`() {""",
)])

rep("tests/unit/app/lawnchair/slingshot/usage/SingleUsageSourceTest.kt", [(
    """        val recorder = File("lawnchair/src/app/lawnchair/usage/UsageStore.kt").readText()
        assertTrue(recorder.contains("UsageStore.getInstance(appContext).recordLaunch(key, timestamp, location)"))
    }
}""",
    """        val recorder = File("lawnchair/src/app/lawnchair/usage/UsageStore.kt").readText()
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
}""",
)])

rep("build.gradle", [
    ('final def version = "2.0.41"', 'final def version = "2.0.42"'),
    ("versionCode 55", "versionCode 56"),
])
rep(".github/workflows/slingshot-build-release.yml", [
    ("VERSION: 2.0.41", "VERSION: 2.0.42"),
    ("BUILD_NUMBER: 55", "BUILD_NUMBER: 56"),
    ("out/slingshot-2.0.41-debug.apk", "out/slingshot-2.0.42-debug.apk"),
])
rep(".github/workflows/verify-bug-capture.yml", [
    ("slingshot-2.0.41-debug.apk", "slingshot-2.0.42-debug.apk"),
])
rep(".github/workflows/verify-news-fixes.yml", [
    ("slingshot-2.0.41-debug.apk", "slingshot-2.0.42-debug.apk"),
])
for sh in ["scripts/ci-bug-capture-flow.sh", "scripts/ci-drawer-screenshots.sh", "scripts/ci-news-fixes-check.sh"]:
    rep(sh, [("slingshot-2.0.41-debug.apk", "slingshot-2.0.42-debug.apk")])
rep("tests/unit/app/lawnchair/slingshot/bugcapture/BugCaptureTest.kt", [
    ("VERSION: 2.0.41", "VERSION: 2.0.42"),
    ("BUILD_NUMBER: 55", "BUILD_NUMBER: 56"),
    ('gradle.contains("version = \\"2.0.41\\"")', 'gradle.contains("version = \\"2.0.42\\"")'),
    ('gradle.contains("versionCode 55")', 'gradle.contains("versionCode 56")'),
])
rep("tests/unit/app/lawnchair/slingshot/news/NewsFeedSortTest.kt", [
    ("version 2 0 41", "version 2 0 42"),
    ("VERSION: 2.0.41", "VERSION: 2.0.42"),
    ("BUILD_NUMBER: 55", "BUILD_NUMBER: 56"),
    ('gradle.contains("version = \\"2.0.41\\"")', 'gradle.contains("version = \\"2.0.42\\"")'),
    ('gradle.contains("versionCode 55")', 'gradle.contains("versionCode 56")'),
    ("out/slingshot-2.0.41-debug.apk", "out/slingshot-2.0.42-debug.apk"),
])

sec = """## [2.0.42] - 2026-12-31

Slingshot 2.0.42 stops the app drawer from showing the same app twice when Most used and Predicted are both on. Launcher database schema is still 39. The slingshot backup format is still 1. No new permission is added.

### Fixed
- **No repeated app in Most used and Predicted**: when both rows show at the same time, an app in Most used is left out of Predicted. Predicted fills the free slot with the next app in its ranked list, so the row keeps the same number of apps. If there are not enough other apps, Predicted shows fewer apps and never repeats one. Stored usage and prediction data do not change, so turning one row off shows its full list again.
- **Row icons keep the visible app**: tap, long press and drag on an icon in either row use the app shown at that slot. Folders in the drawer are unchanged.

versionCode: 56
build: 56

"""
for path in ["CHANGELOG.md", "lawnchair/assets/CHANGELOG.md"]:
    p = Path(path)
    s = p.read_text()
    if "## [2.0.42]" not in s:
        p.write_text(sec + s)

print("patch applied")
