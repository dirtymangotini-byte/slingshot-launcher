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
package app.lawnchair.slingshot.whatsnew

/** Pure parser for the repository's CHANGELOG.md (Keep a Changelog layout). */
data class ReleaseNotes(val version: String, val date: String, val entries: List<String>)

object WhatsNewParser {
    private val heading = Regex("^##\\s+\\[?([^\\]\\s]+)]?(?:\\s+-\\s+(.*))?\\s*$")

    fun parse(markdown: String): List<ReleaseNotes> {
        val releases = ArrayList<ReleaseNotes>()
        var currentVersion: String? = null
        var currentDate: String = ""
        val entries = ArrayList<String>()
        fun flush() {
            val version = currentVersion ?: return
            releases += ReleaseNotes(version, currentDate, entries.toList())
            entries.clear()
        }
        for (rawLine in markdown.lineSequence()) {
            val line = rawLine.trim()
            val match = heading.matchEntire(line)
            if (match != null) {
                flush()
                currentVersion = match.groupValues[1]
                currentDate = match.groupValues[2].trim()
                continue
            }
            if (currentVersion == null) continue
            if (line.startsWith("- ") || line.startsWith("* ")) {
                entries += line.substring(2).trim()
            } else if (line.startsWith("### ")) {
                entries += line.removePrefix("### ").trim()
            }
        }
        flush()
        return releases
    }
}
