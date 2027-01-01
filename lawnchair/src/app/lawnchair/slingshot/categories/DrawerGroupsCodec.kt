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

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Readable JSON form of the whole drawer layout: tabs, folders, placement, per-app default
 * flag, sort, auto-place rules and hidden default tabs. Pure JVM so it can be tested and used
 * for backup preview and validation.
 */
object DrawerGroupsCodec {
    const val ENTRY = "drawer_groups.json"
    const val VERSION = 1

    data class Snapshot(
        val groups: List<DrawerGroup>,
        val categoryOverrides: Map<String, String> = emptyMap(),
        val sort: CategorySort = CategorySort.NAME,
        val alsoShowInDefault: Set<String> = emptySet(),
        val autoPlaceEnabled: Boolean = false,
        val autoPlaceRules: Map<String, String> = emptyMap(),
        val hiddenDefaults: Set<String> = emptySet(),
    )

    fun encode(snapshot: Snapshot): String {
        val root = buildJsonObject {
            put("version", VERSION)
            putJsonArray("groups") {
                snapshot.groups.forEach { group ->
                    add(
                        buildJsonObject {
                            put("id", group.id)
                            put("name", group.name)
                            put("kind", group.kind.id)
                            put("style", group.style.id)
                            put("showInMainList", group.showInMainList)
                            group.parentId?.let { put("parentId", it) }
                            putJsonArray("appKeys") {
                                group.appKeys.forEach { add(JsonPrimitive(it)) }
                            }
                        },
                    )
                }
            }
            putJsonObject("categoryOverrides") {
                snapshot.categoryOverrides.forEach { (key, value) -> put(key, value) }
            }
            put("sort", snapshot.sort.id)
            putJsonArray("alsoShowInDefault") {
                snapshot.alsoShowInDefault.sorted().forEach { add(JsonPrimitive(it)) }
            }
            put("autoPlaceEnabled", snapshot.autoPlaceEnabled)
            putJsonObject("autoPlaceRules") {
                snapshot.autoPlaceRules.forEach { (key, value) -> put(key, value) }
            }
            putJsonArray("hiddenDefaults") {
                snapshot.hiddenDefaults.sorted().forEach { add(JsonPrimitive(it)) }
            }
        }
        return root.toString()
    }

    fun decode(text: String?): Snapshot? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val root = Json.parseToJsonElement(text).jsonObject
            val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
            if (version != VERSION) return null
            val groups = ArrayList<DrawerGroup>()
            val ids = HashSet<String>()
            root["groups"]?.jsonArray?.forEach { element ->
                val obj = element.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
                if (!ids.add(id)) return@forEach
                val styleId = obj["style"]?.jsonPrimitive?.contentOrNull
                val style = AppGroupStyle.entries.firstOrNull { it.id == styleId } ?: AppGroupStyle.TAB
                val kind = GroupKind.fromId(obj["kind"]?.jsonPrimitive?.contentOrNull)
                val appKeys = obj["appKeys"]?.jsonArray?.mapNotNull {
                    it.jsonPrimitive.contentOrNull?.takeIf { key -> key.isNotBlank() }
                }?.distinct().orEmpty()
                groups += DrawerGroup(
                    id = id,
                    name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    appKeys = appKeys,
                    style = style,
                    showInMainList = obj["showInMainList"]?.jsonPrimitive?.booleanOrNull ?: true,
                    kind = kind,
                    parentId = obj["parentId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                )
            }
            val overrides = LinkedHashMap<String, String>()
            root["categoryOverrides"]?.jsonObject?.forEach { (key, value) ->
                value.jsonPrimitive.contentOrNull?.let { overrides[key] = it }
            }
            val alsoShow = root["alsoShowInDefault"]?.jsonArray?.mapNotNull {
                it.jsonPrimitive.contentOrNull
            }?.toSet().orEmpty()
            val rules = LinkedHashMap<String, String>()
            root["autoPlaceRules"]?.jsonObject?.forEach { (key, value) ->
                value.jsonPrimitive.contentOrNull?.let { rules[key] = it }
            }
            val hidden = root["hiddenDefaults"]?.jsonArray?.mapNotNull {
                it.jsonPrimitive.contentOrNull
            }?.filterNot { it == DrawerGroups.PERSONAL }?.toSet().orEmpty()
            Snapshot(
                // 2.0.45: old backups may still have the Personal tab; merge it into Default.
                groups = DrawerGroups.normalize(DrawerGroups.migrateLegacyPersonal(groups)),
                categoryOverrides = overrides,
                sort = CategorySort.fromId(root["sort"]?.jsonPrimitive?.contentOrNull),
                alsoShowInDefault = alsoShow,
                autoPlaceEnabled = root["autoPlaceEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
                autoPlaceRules = rules,
                hiddenDefaults = hidden,
            )
        }.getOrNull()
    }

    /** Number of tabs and folders for the backup preview; null for broken JSON. */
    fun groupCount(text: String?): Int? = decode(text)?.groups?.size
}
