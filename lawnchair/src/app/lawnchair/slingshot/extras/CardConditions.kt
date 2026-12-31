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
package app.lawnchair.slingshot.extras

import android.content.Context
import android.content.SharedPreferences
import app.lawnchair.usage.AutomationRule
import app.lawnchair.usage.AutomationRuleStore
import app.lawnchair.usage.AutomationRules
import app.lawnchair.usage.RuleSignals
import app.lawnchair.usage.UsageStore

/**
 * Slingshot 2.0.33: an optional "When" condition on each Combo and Live card. The condition is
 * an id of a rule from the existing local rule builder. Zero means "always", so cards without
 * a condition behave exactly as before and the renderer never needs a wake lock.
 */
object CardConditions {
    private const val PREFS = "slingshot_card_conditions"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(widgetId: Int, cardKey: String) = "when_${widgetId}_$cardKey"

    fun ruleId(context: Context, widgetId: Int, cardKey: String): Long =
        prefs(context).getLong(key(widgetId, cardKey), 0L)

    fun setRuleId(context: Context, widgetId: Int, cardKey: String, ruleId: Long) {
        val editor = prefs(context).edit()
        if (ruleId <= 0L) editor.remove(key(widgetId, cardKey)) else editor.putLong(key(widgetId, cardKey), ruleId)
        editor.apply()
    }

    fun removeWidget(context: Context, widgetId: Int) {
        val prefix = "when_${widgetId}_"
        val editor = prefs(context).edit()
        prefs(context).all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    /** Rules from the existing local rule builder that can be used as a card condition. */
    fun availableRules(context: Context): List<AutomationRule> =
        runCatching { AutomationRuleStore.getInstance(context).rules }.getOrDefault(emptyList())

    /**
     * Keeps the cards whose condition matches now. A missing or disabled rule shows the card,
     * so a deleted rule can never make a card disappear without a way back.
     */
    fun <T> visible(
        context: Context,
        widgetId: Int,
        items: Collection<T>,
        keyOf: (T) -> String,
    ): List<T> {
        val p = prefs(context)
        val prefix = "when_${widgetId}_"
        if (p.all.keys.none { it.startsWith(prefix) }) return items.toList()
        val rules = availableRules(context)
        if (rules.isEmpty()) return items.toList()
        val usage = UsageStore.getInstance(context)
        val now = System.currentTimeMillis()
        val currentPlace = if (AutomationRules.needsPlace(rules)) {
            RuleSignals.currentPlaceModel(context, usage.getEvents(), now)
        } else {
            null
        }
        val evalContext = RuleSignals.collect(
            context = context,
            rules = rules.filter { it.enabled },
            recentApps = usage.getLastLaunch(),
            nowMillis = now,
            place = currentPlace?.label,
            placeId = currentPlace?.id,
            placeName = currentPlace?.name,
        )
        return items.filter { item ->
            val id = p.getLong(key(widgetId, keyOf(item)), 0L)
            if (id <= 0L) {
                true
            } else {
                val rule = rules.firstOrNull { it.id == id }
                rule == null || !rule.enabled || AutomationRules.evaluate(rule, evalContext).matched
            }
        }
    }
}
