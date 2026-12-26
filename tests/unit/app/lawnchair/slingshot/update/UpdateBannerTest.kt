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
package app.lawnchair.slingshot.update

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateBannerTest {

    private val goodUrl =
        "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v2.0.28/slingshot-2.0.28-debug.apk"
    private val goodDigest = "sha256:" + "a".repeat(64)

    private fun release(
        version: String = "2.0.28",
        code: Int = 42,
        apkUrl: String? = goodUrl,
        digest: String? = goodDigest,
    ) = ReleaseInfo(
        tag = "v$version",
        version = version,
        versionCode = code,
        apkUrl = apkUrl,
        apkName = "slingshot-$version-debug.apk",
        body = "versionCode: $code",
        htmlUrl = "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/tag/v$version",
        apkDigest = digest,
    )

    private fun status(
        release: ReleaseInfo? = release(),
        newer: Boolean = true,
        currentCode: Int = 41,
        currentName: String = "2.0.27",
    ) = SlingshotUpdater.UpdateStatus(release, newer, currentCode, currentName)

    @Test
    fun `newer named release with a usable apk shows the banner`() {
        assertNotNull(UpdateBannerPolicy.releaseFor(status()))
    }

    @Test
    fun `current build hides the banner`() {
        assertNull(UpdateBannerPolicy.releaseFor(status(newer = false)))
        assertNull(UpdateBannerPolicy.releaseFor(null))
        assertNull(UpdateBannerPolicy.releaseFor(status(release = null)))
    }

    @Test
    fun `a build or release the check cannot name hides the banner`() {
        // Installed build cannot be named.
        assertNull(UpdateBannerPolicy.releaseFor(status(currentCode = 0)))
        assertNull(UpdateBannerPolicy.releaseFor(status(currentName = " ")))
        // Release has no build number or version name.
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(code = 0))))
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(version = ""))))
    }

    @Test
    fun `a release the download flow refuses hides the banner`() {
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(apkUrl = null))))
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(apkUrl = "https://example.com/app.apk"))))
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(digest = null))))
        assertNull(UpdateBannerPolicy.releaseFor(status(release = release(digest = "md5:1234"))))
    }

    @Test
    fun `settings banner is placed under search above the area rows and reuses the update flow`() {
        val settings = File("lawnchair/src/app/lawnchair/slingshot/ui/SlingshotSettings.kt").readText()
        val bannerIndex = settings.indexOf("SlingshotUpdateBanner(onOpenUpdate")
        val appearanceIndex = settings.indexOf("R.string.slingshot_area_appearance")
        val searchIndex = settings.indexOf("OutlinedTextField(")
        assertTrue("banner not found", bannerIndex >= 0)
        assertTrue("banner is not below the search box", bannerIndex > searchIndex)
        assertTrue("banner is not above Appearance", appearanceIndex > bannerIndex)
        assertTrue(settings.contains("navController.navigate(SlingshotUpdate)"))
        assertTrue(settings.contains("SlingshotUpdater.cached(context)"))
        assertTrue(settings.contains("SlingshotUpdater.checkCached(context, force = false)"))
        assertTrue(settings.contains("SlingshotUpdater.checkCached(context, force = true)"))
        assertTrue(settings.contains("SlingshotUpdater.download(context, release)"))
        assertTrue(settings.contains("SlingshotUpdater.install(context, file)"))
        assertTrue(settings.contains("SlingshotUpdater.openInstallPermissionSettings(context)"))
        assertTrue(settings.contains("UpdateBannerPolicy.releaseFor(current)"))
        val updater = File("lawnchair/src/app/lawnchair/slingshot/update/SlingshotUpdater.kt").readText()
        assertTrue(updater.contains("CACHE_TTL_MS = 6 * 60 * 60 * 1000L"))
        assertTrue(updater.contains("fun checkCached("))
        assertTrue(updater.contains("fun cached(context: Context)"))
        assertTrue(updater.contains("slingshot_update_cache"))
        val strings = File("lawnchair/res/values/slingshot_strings.xml").readText()
        assertTrue(strings.contains("name=\"slingshot_update_banner_title\""))
        assertTrue(strings.contains("name=\"slingshot_update_banner_desc\""))
        assertFalse(updater.contains("SLINGSHOT_BUG_REPORT_TOKEN"))
    }
}
