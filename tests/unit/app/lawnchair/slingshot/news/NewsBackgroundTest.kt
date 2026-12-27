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
package app.lawnchair.slingshot.news

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsBackgroundTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `refresh period is never faster than the job scheduler minimum`() {
        assertEquals(15, NewsRefreshPolicy.periodMinutes(5))
        assertEquals(15, NewsRefreshPolicy.periodMinutes(15))
        assertEquals(30, NewsRefreshPolicy.periodMinutes(30))
        assertEquals(60, NewsRefreshPolicy.periodMinutes(60))
        assertTrue(NewsRefreshPolicy.shouldSchedule(true))
        assertFalse(NewsRefreshPolicy.shouldSchedule(false))
    }

    @Test
    fun `news refreshes in the background and caches feeds before the page opens`() {
        val refresh = source("lawnchair/src/app/lawnchair/slingshot/news/NewsBackgroundRefresh.kt")
        assertTrue(refresh.contains("JobScheduler"))
        assertTrue(refresh.contains("setPeriodic"))
        assertTrue(refresh.contains("setPersisted(true)"))
        assertTrue(refresh.contains("NewsStore.refreshAll(app, force = false)"))
        assertFalse("Background refresh must not wake a lock", refresh.contains("newWakeLock"))
        val store = source("lawnchair/src/app/lawnchair/slingshot/news/NewsStore.kt")
        assertTrue(store.contains("suspend fun refreshAll"))
        assertTrue(store.contains("NewsBackgroundRefresh.schedule(app)"))
        assertTrue(store.contains("NewsBackgroundRefresh.refreshNow(app)"))
        assertTrue(store.contains("enabledSources(app)"))
        // Only feed addresses leave the phone: no new endpoint is added.
        assertTrue(store.contains("httpGet(source.url)"))
        val panel = source("lawnchair/src/app/lawnchair/slingshot/news/NewsPanel.kt")
        val cachedLine = panel.indexOf("feed = NewsStore.cached(context, source.id)")
        val fetchLine = panel.indexOf("val result = NewsStore.fetch(context, source, force = force && first)")
        assertTrue("Panel must load cached news first", cachedLine in 0 until fetchLine)
        assertTrue(panel.contains("loading = feed == null"))
        assertTrue(panel.contains("NewsBackgroundRefresh.refreshNow(context)"))
        val home = source("lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt")
        assertTrue(home.contains("NewsBackgroundRefresh.refreshNow(context)"))
        val app = source("lawnchair/src/app/lawnchair/LawnchairApp.kt")
        assertTrue(app.contains("NewsBackgroundRefresh.schedule(this)"))
        assertTrue(app.contains("NewsBackgroundRefresh.refreshNow(this)"))
        val manifest = source("lawnchair/AndroidManifest.xml")
        assertTrue(manifest.contains("NewsRefreshJobService"))
        assertTrue(manifest.contains("BIND_JOB_SERVICE"))
        assertTrue(manifest.contains("NewsRefreshBootReceiver"))
        assertTrue(manifest.contains("RECEIVE_BOOT_COMPLETED") || source("AndroidManifest-common.xml").contains("RECEIVE_BOOT_COMPLETED"))
    }

    @Test
    fun `fresh cache is still served without a network load`() {
        val source = NewsSource(id = "google:topic:top", name = "Top", url = "https://example.org/rss")
        val now = 10_000_000L
        val fresh = CachedFeed(
            sourceId = source.id,
            fetchedAt = now - 60_000L,
            items = listOf(NewsItem(title = "Cached", link = "https://example.org/a", source = "Top")),
            imagesChecked = true,
            imagesVersion = NewsStore.IMAGE_RESOLVER_VERSION,
        )
        var loads = 0
        val result = NewsStore.fetchOutcome(source, fresh, force = false, now = now, intervalMinutes = 15) {
            loads++
            ""
        }
        assertEquals(0, loads)
        assertTrue(result.fromCache)
        assertEquals("Cached", result.items.single().title)
    }
}
