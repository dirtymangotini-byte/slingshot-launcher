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
package app.lawnchair.slingshot.stack

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A stack as stored in `widget_stacks.json` inside a `.slingshotbackup` file. */
data class StackBackup(
    val stackId: Int,
    val currentPage: Int,
    val pages: List<StackPage>,
)

/**
 * Reads and writes the `widget_stacks.json` backup entry. The launcher database in `backup.zip`
 * carries the same rows; this copy is readable, validated on restore and forward compatible.
 */
object WidgetStackCodec {
    const val ENTRY = "widget_stacks.json"

    /** Version 2 (Slingshot 2.0.14): stacks can hold widget and icon group pages added by drag. */
    const val VERSION = 2

    fun encode(stacks: List<StackBackup>): String {
        val root = buildJsonObject {
            put("version", VERSION)
            put(
                "stacks",
                buildJsonArray {
                    stacks.forEach { stack ->
                        add(
                            buildJsonObject {
                                put("stackId", stack.stackId)
                                put("currentPage", stack.currentPage)
                                put(
                                    "pages",
                                    buildJsonArray {
                                        stack.pages.forEachIndexed { rank, page ->
                                            add(
                                                buildJsonObject {
                                                    put("rank", rank)
                                                    put("appWidgetId", page.appWidgetId)
                                                    put("provider", page.provider)
                                                    put("label", page.label)
                                                    put("state", page.state)
                                                    put("kind", page.kind)
                                                    put("groupId", page.groupId)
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

    /** Returns null when the text is not a valid stacks file. Unknown fields are ignored. */
    fun decode(text: String): List<StackBackup>? = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
        if (version > VERSION) return null
        val stacks = root["stacks"] as? JsonArray ?: return null
        stacks.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val stackId = obj["stackId"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val currentPage = obj["currentPage"]?.jsonPrimitive?.intOrNull ?: 0
            val pages = (obj["pages"] as? JsonArray)?.mapNotNull { pageElement ->
                val page = pageElement as? JsonObject ?: return@mapNotNull null
                StackPage(
                    appWidgetId = page["appWidgetId"]?.jsonPrimitive?.intOrNull ?: -1,
                    provider = page["provider"]?.jsonPrimitive?.content ?: "",
                    label = page["label"]?.jsonPrimitive?.content ?: "",
                    state = page["state"]?.jsonPrimitive?.intOrNull ?: StackPageState.READY,
                    kind = page["kind"]?.jsonPrimitive?.intOrNull ?: StackPageKind.WIDGET,
                    groupId = page["groupId"]?.jsonPrimitive?.intOrNull ?: -1,
                )
            } ?: emptyList()
            StackBackup(stackId, currentPage, pages)
        }
    }.getOrNull()

    fun isValid(text: String): Boolean = decode(text) != null
}
