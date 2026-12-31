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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.DayOfWeek

/**
 * JSON for the custom prediction rules. The same objects are stored in the small
 * `prediction_automation_rules` table and in the readable `prediction_rules.json` backup entry.
 * Older builds ignore the extra `automationRules` array, so backups stay compatible both ways.
 */
object AutomationRuleCodec {

    fun encodeRule(rule: AutomationRule): JsonObject = buildJsonObject {
        put("id", rule.id)
        put("name", rule.name)
        put("enabled", rule.enabled)
        put("priority", rule.priority)
        put("action", rule.action.storageKey)
        put("actionApps", buildJsonArray { rule.actionApps.forEach { add(JsonPrimitive(it)) } })
        put(
            "conditions",
            buildJsonArray {
                rule.conditions.forEach { condition -> add(encodeCondition(condition)) }
            },
        )
    }

    fun encodeArray(rules: List<AutomationRule>): JsonArray = buildJsonArray {
        AutomationRules.ordered(rules).forEach { add(encodeRule(it)) }
    }

    fun encodeRuleText(rule: AutomationRule): String = encodeRule(rule).toString()

    fun decodeRuleText(text: String?): AutomationRule? = runCatching {
        text?.let { decodeRule(Json.parseToJsonElement(it).jsonObject) }
    }.getOrNull()

    fun decodeArray(array: JsonArray): List<AutomationRule> =
        array.mapNotNull { element -> (element as? JsonObject)?.let { decodeRule(it) } }

    fun decodeRule(obj: JsonObject): AutomationRule? {
        val action = RuleActionType.fromStorage(obj["action"]?.jsonPrimitive?.contentOrNull) ?: return null
        val apps = (obj["actionApps"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: return null
        val conditionArray = obj["conditions"] as? JsonArray ?: return null
        val conditions = conditionArray.mapNotNull { element ->
            (element as? JsonObject)?.let { decodeCondition(it) }
        }
        if (conditions.size != conditionArray.size) return null
        val rule = AutomationRule(
            id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            priority = obj["priority"]?.jsonPrimitive?.intOrNull ?: 0,
            conditions = conditions,
            action = action,
            actionApps = apps,
        )
        return AutomationRules.normalize(rule)
    }

    private fun encodeCondition(condition: RuleCondition): JsonObject = buildJsonObject {
        put("type", condition.type.storageKey)
        when (condition.type) {
            ConditionType.TIME_RANGE -> put(
                "ranges",
                buildJsonArray {
                    condition.timeRanges.forEach { range ->
                        add(
                            buildJsonObject {
                                put("start", range.startMinute)
                                put("end", range.endMinute)
                            },
                        )
                    }
                },
            )
            ConditionType.DAYS -> put(
                "days",
                buildJsonArray {
                    condition.days.sortedBy { it.value }.forEach { add(JsonPrimitive(it.name.take(3))) }
                },
            )
            ConditionType.PLACE -> {
                put("place", condition.place?.name?.lowercase().orEmpty())
                if (condition.placeId.isNotBlank()) {
                    put("placeId", condition.placeId)
                    put("placeName", condition.placeName)
                }
            }
            ConditionType.WIFI, ConditionType.BLUETOOTH -> {
                put("option", condition.option)
                put("device", condition.device)
            }
            ConditionType.CHARGING -> {
                put("option", condition.option)
                put("number", condition.number)
            }
            ConditionType.AUDIO, ConditionType.RINGER, ConditionType.ACTIVITY,
            ConditionType.SCREEN, ConditionType.ROTATION,
            -> put("option", condition.option)
            ConditionType.AFTER_APP -> {
                put("app", condition.appKey)
                put("minutes", condition.minutes)
            }
            ConditionType.CALENDAR -> Unit
        }
    }

    fun decodeCondition(obj: JsonObject): RuleCondition? {
        val type = ConditionType.fromStorage(obj["type"]?.jsonPrimitive?.contentOrNull) ?: return null
        val condition = when (type) {
            ConditionType.TIME_RANGE -> {
                val array = obj["ranges"] as? JsonArray ?: return null
                val ranges = array.mapNotNull { element ->
                    val range = element as? JsonObject ?: return@mapNotNull null
                    val start = range["start"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    val end = range["end"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    TimeRange(start, end)
                }
                if (ranges.size != array.size) return null
                RuleCondition(ConditionType.TIME_RANGE, timeRanges = ranges)
            }
            ConditionType.DAYS -> {
                val days = when (val raw = obj["days"]) {
                    is JsonArray -> raw.mapNotNull { element ->
                        parseDay(element.jsonPrimitive.contentOrNull)
                    }.toSet()
                    is JsonPrimitive -> raw.contentOrNull?.split(',')?.mapNotNull { parseDay(it.trim()) }?.toSet().orEmpty()
                    else -> emptySet()
                }
                RuleCondition(ConditionType.DAYS, days = days)
            }
            ConditionType.PLACE -> {
                val value = obj["place"]?.jsonPrimitive?.contentOrNull
                val placeId = obj["placeId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val placeName = obj["placeName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val label = PlaceLabel.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                    ?: if (placeId.isNotBlank()) PlaceLabel.OTHER else return null
                RuleCondition(
                    ConditionType.PLACE,
                    place = label,
                    placeId = placeId,
                    placeName = placeName,
                )
            }
            ConditionType.WIFI, ConditionType.BLUETOOTH -> RuleCondition(
                type,
                option = obj["option"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                device = obj["device"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
            ConditionType.CHARGING -> RuleCondition(
                type,
                option = obj["option"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                number = obj["number"]?.jsonPrimitive?.intOrNull ?: 20,
            )
            ConditionType.AUDIO, ConditionType.RINGER, ConditionType.ACTIVITY,
            ConditionType.SCREEN, ConditionType.ROTATION,
            -> RuleCondition(type, option = obj["option"]?.jsonPrimitive?.contentOrNull.orEmpty())
            ConditionType.AFTER_APP -> RuleCondition(
                type,
                appKey = obj["app"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                minutes = obj["minutes"]?.jsonPrimitive?.intOrNull ?: 5,
            )
            ConditionType.CALENDAR -> RuleCondition(type)
        }
        return AutomationRules.normalizeCondition(condition)
    }

    private fun parseDay(name: String?): DayOfWeek? {
        if (name.isNullOrBlank()) return null
        return DayOfWeek.entries.firstOrNull {
            it.name.equals(name, ignoreCase = true) || it.name.take(3).equals(name.take(3), ignoreCase = true)
        }
    }
}
