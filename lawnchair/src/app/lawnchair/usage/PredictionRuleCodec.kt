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
package app.lawnchair.usage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.DayOfWeek

/**
 * Reads and writes the readable `prediction_rules.json` entry inside a `.slingshotbackup` file.
 * The launcher database (`prediction_rules` table) carries the same rows and is the source used
 * after restore. This copy lets a person read the rules and lets restore check them.
 */
object PredictionRuleCodec {
    const val ENTRY = "prediction_rules.json"
    const val VERSION = 1

    fun encode(
        rules: List<PredictionRule>,
        automationRules: List<AutomationRule> = emptyList(),
    ): String {
        val root = buildJsonObject {
            put("version", VERSION)
            put(
                "rules",
                buildJsonArray {
                    rules.sortedBy { it.id }.forEach { rule ->
                        add(
                            buildJsonObject {
                                put("id", rule.id)
                                put("app", rule.appKey)
                                put("type", rule.type.storageKey)
                                rule.place?.let { put("place", it.name.lowercase()) }
                                rule.placeId?.takeIf { it.isNotBlank() }?.let { put("placeId", it) }
                                rule.placeName?.takeIf { it.isNotBlank() }?.let { put("placeName", it) }
                                if (rule.type == PredictionRuleType.TIME_WINDOW) {
                                    put("days", rule.days.sortedBy { it.value }.joinToString(",") { it.name.take(3) })
                                    put("startMinute", rule.startMinute)
                                    put("endMinute", rule.endMinute)
                                }
                                put("enabled", rule.enabled)
                            },
                        )
                    }
                },
            )
            // 2.0.19: custom builder rules. Older builds ignore this extra array.
            put("automationRules", AutomationRuleCodec.encodeArray(automationRules))
        }
        return root.toString()
    }

    /** Returns null when the text is not a valid rules file. Legacy rules only. */
    fun decodeAutomation(text: String): List<AutomationRule>? = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
        if (version < 1 || version > VERSION) return null
        val array = root["automationRules"] as? JsonArray ?: return emptyList()
        AutomationRuleCodec.decodeArray(array)
    }.getOrNull()

    /** Validates the optional custom rules in the backup entry. Older backups mean no custom rules. */
    fun decodeAutomationBackupEntry(text: String?): List<AutomationRule>? =
        if (text == null) emptyList() else decodeAutomation(text)

    /** Returns null when the text is not a valid rules file. Invalid single rules are skipped. */
    fun decode(text: String): List<PredictionRule>? = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
        if (version < 1 || version > VERSION) return null
        val array = root["rules"] as? JsonArray ?: return null
        array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            decodeRule(obj)
        }
    }.getOrNull()

    /**
     * Validates the optional backup entry. Older backups have no rules entry: that is valid and
     * means no rules. A present but broken entry returns null.
     */
    fun decodeBackupEntry(text: String?): List<PredictionRule>? = if (text == null) emptyList() else decode(text)

    fun normalize(rule: PredictionRule): PredictionRule? {
        if (rule.appKey.isBlank()) return null
        return when (rule.type) {
            PredictionRuleType.ALWAYS_SHOW, PredictionRuleType.NEVER_SUGGEST -> rule.copy(
                place = null, placeId = null, placeName = null,
                days = emptySet(), startMinute = 0, endMinute = 0,
            )
            PredictionRuleType.PLACE -> {
                val placeId = rule.placeId?.trim()?.takeIf { it.isNotEmpty() }
                val placeName = rule.placeName?.trim()?.takeIf { it.isNotEmpty() }
                val label = rule.place ?: if (placeId != null) PlaceLabel.OTHER else return null
                rule.copy(
                    place = label,
                    placeId = placeId,
                    placeName = placeName,
                    days = emptySet(), startMinute = 0, endMinute = 0,
                )
            }
            PredictionRuleType.TIME_WINDOW -> {
                if (rule.days.isEmpty()) return null
                if (rule.startMinute !in 0..(24 * 60 - 1)) return null
                if (rule.endMinute !in 1..(24 * 60)) return null
                if (rule.endMinute <= rule.startMinute) return null
                rule.copy(place = null, placeId = null, placeName = null)
            }
        }
    }

    private fun decodeRule(obj: JsonObject): PredictionRule? {
        val app = obj["app"]?.jsonPrimitive?.content ?: return null
        val type = obj["type"]?.jsonPrimitive?.content?.let { PredictionRuleType.fromStorage(it) } ?: return null
        val place = obj["place"]?.jsonPrimitive?.content?.let { value ->
            PlaceLabel.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        }
        val placeId = obj["placeId"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
        val placeName = obj["placeName"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
        val days = obj["days"]?.jsonPrimitive?.content?.split(',')?.mapNotNull { name ->
            DayOfWeek.entries.firstOrNull { it.name.take(3).equals(name.trim(), ignoreCase = true) }
        }?.toSet() ?: emptySet()
        val rule = PredictionRule(
            id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            appKey = app,
            type = type,
            place = place,
            days = days,
            startMinute = obj["startMinute"]?.jsonPrimitive?.intOrNull ?: PredictionRules.DEFAULT_START_MINUTE,
            endMinute = obj["endMinute"]?.jsonPrimitive?.intOrNull ?: PredictionRules.DEFAULT_END_MINUTE,
            enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            placeId = placeId,
            placeName = placeName,
        )
        return normalize(rule)
    }

    fun isValid(text: String): Boolean = decode(text) != null
}
