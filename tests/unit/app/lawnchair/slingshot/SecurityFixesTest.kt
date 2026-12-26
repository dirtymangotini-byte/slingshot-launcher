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

import app.lawnchair.slingshot.backup.SlingshotArchiveReader
import app.lawnchair.slingshot.backup.ZipBudget
import app.lawnchair.slingshot.backup.ZipEntryInfo
import app.lawnchair.slingshot.backup.ZipLimits
import app.lawnchair.slingshot.backup.ZipSafety
import app.lawnchair.slingshot.backup.ZipSafetyException
import app.lawnchair.slingshot.nova.NovaBackupArchive
import app.lawnchair.slingshot.nova.NovaPrefsException
import app.lawnchair.slingshot.nova.NovaPrefsParser
import app.lawnchair.slingshot.update.ReleaseInfo
import app.lawnchair.slingshot.update.ReleaseParser
import app.lawnchair.slingshot.update.UpdateProgress
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NovaPrefsSecurityTest {

    @Test
    fun `normal nova xml subset still parses`() {
        val xml = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="desktop_grid">6x5 subgrid</string>
                <int name="dock_grid_cols" value="5" />
                <boolean name="drawer_fastscroll" value="true" />
                <set name="flags"><string>a</string></set>
            </map>
        """.trimIndent()
        val prefs = NovaPrefsParser.parse(xml.byteInputStream())
        assertEquals("6x5 subgrid", prefs.string("desktop_grid"))
        assertEquals(5, prefs.int("dock_grid_cols"))
        assertEquals(true, prefs.boolean("drawer_fastscroll"))
    }

    @Test
    fun `external entity payload is rejected`() {
        val xml = """
            <?xml version="1.0"?>
            <!DOCTYPE map [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <map><string name="leak">&xxe;</string></map>
        """.trimIndent()
        try {
            NovaPrefsParser.parse(xml.byteInputStream())
            fail("XXE payload must be rejected")
        } catch (e: NovaPrefsException) {
            assertTrue(e.message!!.contains("DTD", ignoreCase = true) || e.message!!.contains("entity", ignoreCase = true))
        }
    }

    @Test
    fun `doctype without entity is rejected`() {
        val xml = "<!DOCTYPE map><map><string name=\"a\">b</string></map>"
        try {
            NovaPrefsParser.parse(xml.byteInputStream())
            fail("DOCTYPE must be rejected")
        } catch (e: NovaPrefsException) {
            assertTrue(e.message!!.contains("DTD"))
        }
    }

    @Test
    fun `non map root and unknown tags are rejected`() {
        for (xml in listOf(
            "<html><string name=\"a\">b</string></html>",
            "<map><object name=\"a\" value=\"b\" /></map>",
        )) {
            try {
                NovaPrefsParser.parse(xml.byteInputStream())
                fail("Unsupported XML must be rejected: $xml")
            } catch (e: NovaPrefsException) {
                assertNotNull(e.message)
            }
        }
    }

    @Test
    fun `oversized nova xml is rejected before parsing`() {
        val bytes = ByteArray(NovaPrefsParser.MAX_BYTES.toInt() + 1) { ' '.code.toByte() }
        try {
            NovaPrefsParser.parse(ByteArrayInputStream(bytes))
            fail("Oversized nova.xml must be rejected")
        } catch (e: NovaPrefsException) {
            assertTrue(e.message!!.contains("larger"))
        }
    }
}

class UpdateSecurityTest {

    private val releaseJson = """
        {
          "tag_name": "v1.0.0",
          "html_url": "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/tag/v1.0.0",
          "body": "Slingshot 1.0.0\n\nversionCode: 3\n",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
            {
              "name": "slingshot-1.0.0-debug.apk",
              "browser_download_url": "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1.0.0/slingshot-1.0.0-debug.apk",
              "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `parses asset digest and keeps old releases with no digest`() {
        val release = ReleaseParser.parseReleaseJson(releaseJson)!!
        assertEquals(
            "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            release.apkDigest,
        )
        assertNull(ReleaseParser.digestProblem(release.apkDigest))
        assertNull(ReleaseParser.parseReleaseJson("""{"tag_name":"v1","body":"","assets":[]}""")!!.apkDigest)
        assertNotNull(ReleaseParser.digestProblem(null))
        assertNotNull(ReleaseParser.digestProblem("md5:1234"))
    }

    @Test
    fun `download URL must be this app's https GitHub releases path`() {
        val good = "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1.0.0/slingshot-1.0.0-debug.apk"
        assertNull(ReleaseParser.downloadUrlProblem(good))
        val bad = listOf(
            null,
            "",
            "http://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1/a.apk",
            "https://evil.example/dirtymangotini-byte/slingshot-launcher/releases/download/v1/a.apk",
            "https://github.com/other-owner/slingshot-launcher/releases/download/v1/a.apk",
            "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/tag/v1.0.0",
            "https://user@github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1/a.apk",
            "not a url",
        )
        for (url in bad) {
            assertNotNull("Must refuse $url", ReleaseParser.downloadUrlProblem(url))
        }
    }

    @Test
    fun `redirects must stay on https GitHub hosts`() {
        val start = "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1/a.apk"
        assertNull(ReleaseParser.redirectProblem(start, "https://release-assets.githubusercontent.com/abc?sig=1"))
        assertNull(ReleaseParser.redirectProblem(start, "https://objects.githubusercontent.com/abc"))
        assertNotNull(ReleaseParser.redirectProblem(start, "http://release-assets.githubusercontent.com/abc"))
        assertNotNull(ReleaseParser.redirectProblem(start, "https://evil.example/a.apk"))
        assertNotNull(ReleaseParser.redirectProblem(start, "https://github.com.evil.example/a.apk"))
        assertNotNull(ReleaseParser.redirectProblem(start, null))
        assertNotNull(ReleaseParser.redirectProblem(start, "//evil.example/a.apk"))
    }

    @Test
    fun `file digest mismatch is refused and a matching file passes`() {
        val file = File.createTempFile("slingshot-digest", ".apk")
        try {
            file.writeBytes("update apk bytes".toByteArray())
            val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
            val digest = "sha256:$hash"
            assertEquals(hash, ReleaseParser.parseSha256Digest(digest))
            assertNull(ReleaseParser.fileDigestProblem(file, digest))
            val wrong = "sha256:" + "0".repeat(64)
            val message = ReleaseParser.fileDigestProblem(file, wrong)
            assertNotNull(message)
            assertTrue(message!!.contains("SHA-256"))
            assertNotNull(ReleaseParser.fileDigestProblem(file, null))
            assertNotNull(ReleaseParser.fileDigestProblem(file, "sha256:xyz"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `release info carries digest for download checks`() {
        val release = ReleaseInfo(
            tag = "v1.0.0",
            version = "1.0.0",
            versionCode = 3,
            apkUrl = "https://github.com/dirtymangotini-byte/slingshot-launcher/releases/download/v1.0.0/a.apk",
            apkName = "../../evil.apk",
            body = "versionCode: 3",
            htmlUrl = "",
            apkDigest = "sha256:" + "a".repeat(64),
        )
        assertNull(ReleaseParser.downloadUrlProblem(release.apkUrl))
        assertNull(ReleaseParser.digestProblem(release.apkDigest))
        assertEquals("slingshot-1.0.0-debug.apk", ReleaseParser.apkAssetName(release.version))
    }

    @Test
    fun `progress callback runs on the dispatcher thread, not the caller thread`() {
        val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "update-main-test") }
        val dispatcher = executor.asCoroutineDispatcher()
        try {
            var callbackThread = ""
            var callbackValue = -1
            runBlocking {
                UpdateProgress.deliver(
                    onProgress = {
                        callbackThread = Thread.currentThread().name
                        callbackValue = it
                    },
                    percent = 42,
                    dispatcher = dispatcher,
                )
            }
            assertTrue(callbackThread.startsWith("update-main-test"))
            assertEquals(42, callbackValue)
            assertEquals(50, UpdateProgress.percent(5, 10))
            assertNull(UpdateProgress.percent(5, 0))
        } finally {
            dispatcher.close()
            executor.shutdownNow()
        }
    }
}

class ZipSafetyTest {

    private fun zipFile(entries: List<Pair<String, ByteArray>>): File {
        val file = File.createTempFile("zip-safe", ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun entry(
        name: String,
        size: Long = 0,
        directory: Boolean = false,
        symlink: Boolean = false,
        encrypted: Boolean = false,
    ) = ZipEntryInfo(name, size, 0, directory, symlink, encrypted)

    @Test
    fun `entry names reject absolute paths, dot dot and drive paths`() {
        assertTrue(ZipSafety.isSafeEntryName("manifest.json"))
        assertTrue(ZipSafety.isSafeEntryName("folder/backup.zip"))
        assertTrue(ZipSafety.isSafeEntryName("folder/../backup.zip".replace("..", "x")))
        for (bad in listOf(
            "../evil.txt",
            "folder/../../evil.txt",
            "folder\\..\\evil.txt",
            "/etc/passwd",
            "\\windows\\evil",
            "C:/evil.txt",
            "entry\u0000name",
            "",
        )) {
            assertFalse("Must reject $bad", ZipSafety.isSafeEntryName(bad))
        }
    }

    @Test
    fun `entries reject symlinks, encryption, too many and oversized totals`() {
        assertThrowsZip { ZipSafety.validateEntries(listOf(entry("link", symlink = true))) }
        assertThrowsZip { ZipSafety.validateEntries(listOf(entry("secret", encrypted = true))) }
        val many = (0..ZipSafety.MAX_ENTRIES).map { entry("f$it") }
        assertThrowsZip { ZipSafety.validateEntries(many) }
        assertThrowsZip {
            ZipSafety.validateEntries(
                listOf(entry("big", size = 101)),
                ZipLimits(maxEntries = 10, maxEntryBytes = 100, maxTotalBytes = 1000),
            )
        }
        assertThrowsZip {
            ZipSafety.validateEntries(
                listOf(entry("a", size = 80), entry("b", size = 80)),
                ZipLimits(maxEntries = 10, maxEntryBytes = 100, maxTotalBytes = 100),
            )
        }
    }

    @Test
    fun `bounded copy stops before writing past the limit`() {
        val output = ByteArrayOutputStream()
        val input = ByteArrayInputStream(ByteArray(200_000) { 1 })
        try {
            ZipSafety.copyLimited(input, output, 1000, ZipBudget(10_000))
            fail("Copy past the entry limit must stop")
        } catch (e: ZipSafetyException) {
            assertTrue(e.message!!.contains("larger"))
        }
        assertTrue(output.size() <= 1000)
        val budget = ZipBudget(100)
        val output2 = ByteArrayOutputStream()
        try {
            ZipSafety.copyLimited(ByteArrayInputStream(ByteArray(150)), output2, 150, budget)
            fail("Copy past the total budget must stop")
        } catch (e: ZipSafetyException) {
            assertTrue(e.message!!.contains("too large"))
        }
        assertTrue(budget.usedBytes <= 100)
    }

    @Test
    fun `slingshot archive reader accepts a valid backup`() {
        val archive = zipFile(
            listOf(
                "manifest.json" to """{"format":"slingshot-backup","version":1}""".toByteArray(),
                "widget_stacks.json" to "[]".toByteArray(),
                "backup.zip" to "PAYLOAD".toByteArray(),
            ),
        )
        val payload = File.createTempFile("slingshot-payload", ".zip")
        try {
            val contents = SlingshotArchiveReader.read(archive, payload)
            assertTrue(contents.manifestJson!!.contains("slingshot-backup"))
            assertEquals("[]", contents.stacksJson)
            assertEquals(7L, contents.payloadBytes)
            assertEquals("PAYLOAD", payload.readText())
        } finally {
            archive.delete()
            payload.delete()
        }
    }

    @Test
    fun `slingshot archive reader rejects traversal, absolute paths, symlinks and oversized manifest`() {
        for (badName in listOf("../evil.txt", "folder/../../evil.txt", "/etc/passwd")) {
            val archive = zipFile(
                listOf(
                    "manifest.json" to "{}".toByteArray(),
                    "backup.zip" to "x".toByteArray(),
                    badName to "evil".toByteArray(),
                ),
            )
            val payload = File.createTempFile("slingshot-payload", ".zip")
            try {
                try {
                    SlingshotArchiveReader.read(archive, payload)
                    fail("Must reject $badName")
                } catch (e: ZipSafetyException) {
                    assertTrue(e.message!!.contains("unsafe path"))
                }
            } finally {
                archive.delete()
                payload.delete()
            }
        }

        val big = zipFile(
            listOf(
                "manifest.json" to ByteArray((ZipSafety.MAX_MANIFEST_BYTES + 1).toInt()) { ' '.code.toByte() },
                "backup.zip" to "x".toByteArray(),
            ),
        )
        val payload = File.createTempFile("slingshot-payload", ".zip")
        try {
            try {
                SlingshotArchiveReader.read(big, payload)
                fail("Oversized manifest must be rejected")
            } catch (e: ZipSafetyException) {
                assertTrue(e.message!!.contains("too large"))
            }
        } finally {
            big.delete()
            payload.delete()
        }

        val symlinkZip = zipFile(
            listOf(
                "manifest.json" to "{}".toByteArray(),
                "link" to "target".toByteArray(),
            ),
        )
        try {
            markEntrySymlink(symlinkZip, "link")
            try {
                SlingshotArchiveReader.read(symlinkZip, File.createTempFile("slingshot-payload", ".zip"))
                fail("Symlink entry must be rejected")
            } catch (e: ZipSafetyException) {
                assertTrue(e.message!!.contains("symbolic link"))
            }
            try {
                NovaBackupArchive.listEntries(symlinkZip)
                fail("Nova archive reader must reject symlink entries")
            } catch (e: ZipSafetyException) {
                assertTrue(e.message!!.contains("symbolic link"))
            }
        } finally {
            symlinkZip.delete()
        }
    }

    @Test
    fun `nova archive rejects traversal and too many entries`() {
        val bad = zipFile(listOf("nova.db" to "db".toByteArray(), "../nova.xml" to "x".toByteArray()))
        try {
            try {
                NovaBackupArchive.listEntries(bad)
                fail("Traversal name must be rejected")
            } catch (e: ZipSafetyException) {
                assertTrue(e.message!!.contains("unsafe path"))
            }
        } finally {
            bad.delete()
        }
        val many = zipFile((0..ZipSafety.MAX_ENTRIES).map { "f$it" to ByteArray(0) })
        try {
            try {
                NovaBackupArchive.listEntries(many)
                fail("Too many entries must be rejected")
            } catch (e: ZipSafetyException) {
                assertTrue(e.message!!.contains("too many entries"))
            }
        } finally {
            many.delete()
        }
    }

    private fun markEntrySymlink(zip: File, name: String) {
        RandomAccessFile(zip, "rw").use { raf ->
            val bytes = ByteArray(raf.length().toInt())
            raf.seek(0)
            raf.readFully(bytes)
            var p = 0
            var patched = false
            while (p + 46 < bytes.size) {
                if (u32(bytes, p) == 0x02014B50L) {
                    val madeBy = u16(bytes, p + 4)
                    val nameLen = u16(bytes, p + 28)
                    val extraLen = u16(bytes, p + 30)
                    val commentLen = u16(bytes, p + 32)
                    val entryName = String(bytes, p + 46, nameLen, Charsets.UTF_8)
                    if (entryName == name) {
                        // Mark as made on Unix and set the external file mode to S_IFLNK | 0777.
                        raf.seek((p + 4).toLong())
                        raf.write((0x0300 or (madeBy and 0xFF)).toByte().toInt())
                        raf.write(0x03)
                        raf.seek((p + 38).toLong())
                        val mode = 0xA1FFL shl 16
                        raf.write((mode and 0xFF).toInt())
                        raf.write(((mode ushr 8) and 0xFF).toInt())
                        raf.write(((mode ushr 16) and 0xFF).toInt())
                        raf.write(((mode ushr 24) and 0xFF).toInt())
                        patched = true
                        break
                    }
                    p += 46 + nameLen + extraLen + commentLen
                } else {
                    p++
                }
            }
            assertTrue("Central directory entry $name must be patched", patched)
        }
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)

    private fun assertThrowsZip(block: () -> Unit) {
        try {
            block()
            fail("Expected ZipSafetyException")
        } catch (e: ZipSafetyException) {
            assertNotNull(e.message)
        }
    }
}
