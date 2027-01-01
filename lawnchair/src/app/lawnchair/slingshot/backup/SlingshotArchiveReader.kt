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

import java.io.File
import java.io.OutputStream
import java.util.zip.ZipFile

/**
 * Reads the readable entries of a `.slingshotbackup` archive with strict ZIP limits. Pure JVM so
 * malicious archives can be tested without Android. Throws [ZipSafetyException] on an unsafe
 * archive, and lets IO errors propagate.
 */
object SlingshotArchiveReader {

    data class Contents(
        val manifestJson: String?,
        val stacksJson: String?,
        val groupsJson: String?,
        val rulesJson: String?,
        val smallWinsJson: String?,
        val freePlacementJson: String?,
        val drawerGroupsJson: String?,
        val payloadBytes: Long,
    )

    private const val MANIFEST = "manifest.json"
    private const val STACKS = "widget_stacks.json"
    private const val GROUPS = "icon_groups.json"
    private const val RULES = "prediction_rules.json"
    private const val SMALL_WINS = "small_wins.json"
    private const val FREE_PLACEMENT = "free_placement.json"
    private const val DRAWER_GROUPS = "drawer_groups.json"
    private const val PAYLOAD = "backup.zip"

    private object DiscardOutput : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private val limits = ZipLimits(
        maxEntries = ZipSafety.MAX_ENTRIES,
        maxEntryBytes = ZipSafety.MAX_PAYLOAD_BYTES,
        maxTotalBytes = ZipSafety.MAX_PAYLOAD_BYTES,
    )

    fun read(archive: File, payload: File): Contents {
        val entries = ZipSafety.validateArchive(archive, limits)
        for (entry in entries) {
            if (entry.directory) continue
            val cap = when (entry.name) {
                MANIFEST -> ZipSafety.MAX_MANIFEST_BYTES
                STACKS, GROUPS, RULES, SMALL_WINS, FREE_PLACEMENT, DRAWER_GROUPS -> ZipSafety.MAX_JSON_BYTES
                else -> ZipSafety.MAX_PAYLOAD_BYTES
            }
            if (entry.size > cap) {
                throw ZipSafetyException("Backup archive entry is too large: ${entry.name}")
            }
        }
        var manifest: String? = null
        var stacks: String? = null
        var groups: String? = null
        var rules: String? = null
        var smallWins: String? = null
        var freePlacement: String? = null
        var drawerGroups: String? = null
        var payloadBytes = 0L
        val budget = ZipBudget(ZipSafety.MAX_PAYLOAD_BYTES)
        payload.outputStream().use { payloadOut ->
            ZipFile(archive).use { zip ->
                val all = zip.entries()
                while (all.hasMoreElements()) {
                    val entry = all.nextElement()
                    if (entry.isDirectory) continue
                    val cap = when (entry.name) {
                        MANIFEST -> ZipSafety.MAX_MANIFEST_BYTES
                        STACKS, GROUPS, RULES, SMALL_WINS, FREE_PLACEMENT, DRAWER_GROUPS -> ZipSafety.MAX_JSON_BYTES
                        PAYLOAD -> ZipSafety.MAX_PAYLOAD_BYTES
                        else -> ZipSafety.MAX_PAYLOAD_BYTES
                    }
                    zip.getInputStream(entry).use { input ->
                        when (entry.name) {
                            MANIFEST -> manifest = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            STACKS -> stacks = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            GROUPS -> groups = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            RULES -> rules = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            SMALL_WINS -> smallWins = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            FREE_PLACEMENT -> freePlacement = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            DRAWER_GROUPS -> drawerGroups = String(ZipSafety.readLimited(input, cap, budget), Charsets.UTF_8)
                            PAYLOAD -> payloadBytes += ZipSafety.copyLimited(input, payloadOut, cap, budget)
                            // Unknown entries are still unpacked through the budget so a ZIP bomb
                            // cannot hide behind an entry name the reader does not use.
                            else -> ZipSafety.copyLimited(input, DiscardOutput, cap, budget)
                        }
                    }
                }
            }
        }
        if (payloadBytes == 0L) payload.delete()
        return Contents(manifest, stacks, groups, rules, smallWins, freePlacement, drawerGroups, payloadBytes)
    }
}
