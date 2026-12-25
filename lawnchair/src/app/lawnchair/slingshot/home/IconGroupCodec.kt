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
package app.lawnchair.slingshot.home

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A group as stored in `icon_groups.json` inside a `.slingshotbackup` file. */
data class IconGroupBackup(
    val groupId: Int,
    val title: String,
    val gridSize: Int,
    val apps: List<IconGroupApp>,
)

/**
 * Reads and writes the `icon_groups.json` backup entry. The launcher database in `backup.zip`
 * carries the same rows; this copy is readable, validated on restore and forward compatible.
 * A missing app is kept with its saved label so restore can show a labelled placeholder.
 */
object IconGroupCodec {
    const val ENTRY = "icon_groups.json"
    const val VERSION = 1

    fun encode(groups: List<IconGroupBackup>): String {
        val root = buildJsonObject {
            put("version", VERSION)
            put(
                "groups",
                buildJsonArray {
                    groups.forEach { group ->
                        add(
                            buildJsonObject {
                                put("groupId", group.groupId)
                                put("title", group.title)
                                put("gridSize", group.gridSize)
                                put(
                                    "apps",
                                    buildJsonArray {
                                        group.apps.forEachIndexed { rank, app ->
                                            add(
                                                buildJsonObject {
                                                    put("rank", rank)
                                                    put("component", app.component)
                                                    put("label", app.label)
                                                    put("state", app.state)
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
        }
        return root.toString()
    }

    /** Returns null when the text is not a valid icon groups file. Unknown fields are ignored. */
    fun decode(text: String): List<IconGroupBackup>? = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
        if (version > VERSION) return null
        val groups = root["groups"] as? JsonArray ?: return null
        groups.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val groupId = obj["groupId"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val apps = (obj["apps"] as? JsonArray)?.mapNotNull { appElement ->
                val app = appElement as? JsonObject ?: return@mapNotNull null
                val component = app["component"]?.jsonPrimitive?.content ?: ""
                val label = app["label"]?.jsonPrimitive?.content ?: ""
                if (component.isBlank() && label.isBlank()) return@mapNotNull null
                IconGroupApp(
                    component = component,
                    label = label,
                    state = app["state"]?.jsonPrimitive?.intOrNull ?: IconGroupAppState.READY,
                )
            } ?: emptyList()
            IconGroupBackup(
                groupId = groupId,
                title = obj["title"]?.jsonPrimitive?.content ?: "",
                gridSize = IconGroupRules.normalizeGridPreference(
                    obj["gridSize"]?.jsonPrimitive?.intOrNull ?: IconGroupRules.AUTO_GRID,
                ),
                apps = apps,
            )
        }
    }.getOrNull()

    fun isValid(text: String): Boolean = decode(text) != null
}
