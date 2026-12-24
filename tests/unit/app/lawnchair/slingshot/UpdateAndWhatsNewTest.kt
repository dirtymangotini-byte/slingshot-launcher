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
package app.lawnchair.slingshot

import app.lawnchair.slingshot.backup.SlingshotBackup
import app.lawnchair.slingshot.update.ReleaseParser
import app.lawnchair.slingshot.whatsnew.WhatsNewParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseParserTest {

    private val releaseJson = """
        {
          "tag_name": "v1.0.0",
          "html_url": "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/tag/v1.0.0",
          "body": "Slingshot 0.2.0\n\nversionCode: 2\n\n- Import more settings",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
            {"name": "slingshot-1.0.0-debug.apk", "browser_download_url": "https://example.com/app.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun `parses release tag build number and apk`() {
        val release = ReleaseParser.parseReleaseJson(releaseJson)!!
        assertEquals("v1.0.0", release.tag)
        assertEquals("1.0.0", release.version)
        assertEquals(3, release.versionCode)
        assertEquals("https://example.com/app.apk", release.apkUrl)
        assertEquals("slingshot-1.0.0-debug.apk", release.apkName)
    }

    @Test
    fun `not found release gives null`() {
        assertNull(ReleaseParser.parseReleaseJson("""{"message":"Not Found"}"""))
    }

    @Test
    fun `compares build numbers first`() {
        assertTrue(ReleaseParser.isNewer(2, "0.1.0", 1, "0.2.0"))
        assertFalse(ReleaseParser.isNewer(1, "9.9.9", 1, "0.1.0"))
        assertFalse(ReleaseParser.isNewer(0, "0.1.0", 1, "0.1.0"))
    }

    @Test
    fun `falls back to version name when release has no build number`() {
        assertTrue(ReleaseParser.isNewer(0, "0.2.0", 1, "0.1.0"))
        assertFalse(ReleaseParser.isNewer(0, "0.1.0", 1, "0.1.0"))
        assertFalse(ReleaseParser.isNewer(0, "0.0.9", 1, "0.1.0"))
        assertEquals(1, ReleaseParser.compareVersions("1.10.0", "1.9.9"))
        assertEquals(-1, ReleaseParser.compareVersions("0.1.0", "0.1.1"))
        assertEquals("slingshot-0.1.0-debug.apk", ReleaseParser.apkAssetName("0.1.0"))
    }
}

class WhatsNewParserTest {
    private val markdown = """
        # Changelog

        ## [0.2.0] - 2026-12-31
        ### Added
        - A new thing
        - Another thing

        ## [0.1.0] - 2026-12-24
        - First release
    """.trimIndent()

    @Test
    fun `parses releases newest first`() {
        val releases = WhatsNewParser.parse(markdown)
        assertEquals(2, releases.size)
        assertEquals("0.2.0", releases[0].version)
        assertEquals("2026-12-31", releases[0].date)
        assertTrue(releases[0].entries.contains("Added"))
        assertTrue(releases[0].entries.contains("A new thing"))
        assertEquals("0.1.0", releases[1].version)
        assertEquals(listOf("First release"), releases[1].entries)
    }

    @Test
    fun `empty markdown gives no releases`() {
        assertTrue(WhatsNewParser.parse("").isEmpty())
    }
}

class SlingshotManifestTest {
    @Test
    fun `manifest round trips and validates`() {
        val json = SlingshotBackup.manifestJson(contents = 3, createdAt = 1234L)
        val manifest = SlingshotBackup.parseManifest(json)
        assertNotNull(manifest)
        assertEquals(SlingshotBackup.FORMAT_NAME, manifest!!.format)
        assertEquals(SlingshotBackup.FORMAT_VERSION, manifest.version)
        assertEquals(3, manifest.contents)
        assertEquals(1234L, manifest.createdAt)
        assertTrue(SlingshotBackup.isSupportedManifest(json))
    }

    @Test
    fun `rejects foreign or newer manifests`() {
        assertNull(SlingshotBackup.parseManifest("""{"format":"other","version":1}"""))
        assertNull(SlingshotBackup.parseManifest("""{"format":"slingshot-backup","version":99}"""))
        assertNull(SlingshotBackup.parseManifest("not json"))
    }

    @Test
    fun `file name uses the extension`() {
        assertTrue(SlingshotBackup.generateFileName().endsWith(".slingshotbackup"))
    }
}
