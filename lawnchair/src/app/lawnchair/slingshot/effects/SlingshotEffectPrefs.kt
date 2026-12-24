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
package app.lawnchair.slingshot.effects

import android.content.Context
import android.content.SharedPreferences

/**
 * Slingshot's own small preferences file. It holds the home page effect and the app drawer
 * scroll effect, so the launcher views and the Nova import can read and write them without
 * depending on each other. All data stays on the device.
 */
object SlingshotEffectPrefs {
    const val PREFS_NAME = "slingshot_prefs"
    const val KEY_HOME_EFFECT = "home_effect"
    const val KEY_DRAWER_EFFECT = "drawer_effect"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @JvmStatic
    fun homeEffect(context: Context): String {
        val value = prefs(context).getString(KEY_HOME_EFFECT, SlingshotEffects.SIMPLE)
        return if (value != null && SlingshotEffects.isKnownHomeEffect(value)) value else SlingshotEffects.SIMPLE
    }

    @JvmStatic
    fun drawerEffect(context: Context): String {
        val value = prefs(context).getString(KEY_DRAWER_EFFECT, SlingshotEffects.SIMPLE)
        return if (value != null && SlingshotEffects.isKnownDrawerEffect(value)) value else SlingshotEffects.SIMPLE
    }

    @JvmStatic
    fun setHomeEffect(context: Context, effect: String) {
        if (!SlingshotEffects.isKnownHomeEffect(effect)) return
        prefs(context).edit().putString(KEY_HOME_EFFECT, effect).apply()
    }

    @JvmStatic
    fun setDrawerEffect(context: Context, effect: String) {
        if (!SlingshotEffects.isKnownDrawerEffect(effect)) return
        prefs(context).edit().putString(KEY_DRAWER_EFFECT, effect).apply()
    }

    @JvmStatic
    fun nextHomeEffect(context: Context): String {
        val next = SlingshotEffects.nextEffect(homeEffect(context), drawer = false)
        setHomeEffect(context, next)
        return next
    }

    @JvmStatic
    fun nextDrawerEffect(context: Context): String {
        val next = SlingshotEffects.nextEffect(drawerEffect(context), drawer = true)
        setDrawerEffect(context, next)
        return next
    }
}
