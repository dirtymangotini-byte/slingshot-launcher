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

import kotlin.math.abs

/** One view transform for a page or a drawer row. Translations are fractions of the view size. */
data class EffectTransform(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val translationY: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val alpha: Float = 1f,
) {
    val isIdentity: Boolean
        get() = scaleX == 1f && scaleY == 1f && translationY == 0f &&
            rotationX == 0f && rotationY == 0f && alpha == 1f
}

/**
 * Pure animation math for Slingshot's home screen page effects and vertical app drawer scroll
 * effects. The views just read [EffectTransform] and set the matching properties, so the look of
 * every effect is defined and tested here.
 *
 * For the home screen, `progress` is how far a page sits from the centre of the screen
 * (0 = fully shown, 1 = one full page width away). For the drawer, `offset` is where a row sits
 * relative to the centre of the list (0 = centre, 1 = one half list height away).
 */
object SlingshotEffects {
    const val SIMPLE = "simple"
    const val ZOOM = "zoom"
    const val STACK = "stack"
    const val CUBE = "cube"
    const val CARD_STACK = "card_stack"

    /** Effects for the home screen pages, in the order the setting cycles through them. */
    val HOME_EFFECTS = listOf(SIMPLE, ZOOM, STACK, CUBE, CARD_STACK)

    /** Effects for the vertical app drawer, in the order the setting cycles through them. */
    val DRAWER_EFFECTS = listOf(SIMPLE, ZOOM, CUBE, CARD_STACK, STACK)

    fun homeEffectName(effect: String): String = when (effect) {
        ZOOM -> "Zoom"
        STACK -> "Stack"
        CUBE -> "Cube"
        CARD_STACK -> "Card stack"
        else -> "Simple"
    }

    fun drawerEffectName(effect: String): String = when (effect) {
        ZOOM -> "Zoom"
        CUBE -> "Cube"
        CARD_STACK -> "Card stack"
        STACK -> "Stack"
        else -> "Simple"
    }

    fun isKnownHomeEffect(effect: String): Boolean = effect in HOME_EFFECTS

    fun isKnownDrawerEffect(effect: String): Boolean = effect in DRAWER_EFFECTS

    /** The next effect when the user taps an effect setting. */
    fun nextEffect(effect: String, drawer: Boolean): String {
        val list = if (drawer) DRAWER_EFFECTS else HOME_EFFECTS
        val index = list.indexOf(effect)
        return list[(index + 1) % list.size]
    }

    /**
     * Nova `scroll_effect` values (Nova's home page transitions) to Slingshot effects.
     * Returns null for a Nova effect Slingshot does not have.
     */
    fun resolveNovaHomeEffect(raw: String?): String? = when (raw?.trim()?.uppercase()) {
        "NONE", "SIMPLE" -> SIMPLE
        "ZOOM", "ZOOMFADE", "ZOOM_FADE" -> ZOOM
        "STACK", "TABLET" -> STACK
        "CUBE" -> CUBE
        "CARDSTACK", "CARD_STACK" -> CARD_STACK
        else -> null
    }

    /**
     * Nova `drawer_scroll_effect` values (vertical app drawer scroll effects) to Slingshot effects.
     * Returns null for a Nova effect Slingshot does not have.
     */
    fun resolveNovaDrawerEffect(raw: String?): String? = when (raw?.trim()?.uppercase()) {
        "NONE", "SIMPLE" -> SIMPLE
        "ZOOM", "ZOOMFADE", "ZOOM_FADE" -> ZOOM
        "CUBE" -> CUBE
        "CARDSTACK", "CARD_STACK" -> CARD_STACK
        "STACK", "TABLET" -> STACK
        else -> null
    }

    /**
     * Transform for one home screen page. `progress` is the page's offset from the centre of the
     * screen in page widths: 0 when fully shown, -1 and 1 for the pages on each side.
     */
    fun homeTransform(effect: String, progress: Float): EffectTransform {
        val p = progress.coerceIn(-1f, 1f)
        val d = abs(p)
        return when (effect) {
            ZOOM -> EffectTransform(
                scaleX = 1f - 0.25f * d,
                scaleY = 1f - 0.25f * d,
                alpha = 1f - 0.5f * d,
            )
            STACK -> EffectTransform(
                scaleX = 1f - 0.12f * d,
                scaleY = 1f - 0.12f * d,
                translationY = -0.10f * p,
                alpha = 1f,
            )
            CUBE -> EffectTransform(
                rotationY = -60f * p,
                alpha = 1f,
            )
            CARD_STACK -> EffectTransform(
                scaleX = 1f - 0.08f * d,
                scaleY = 1f - 0.08f * d,
                translationY = 0.03f * p,
                alpha = 1f,
            )
            else -> EffectTransform()
        }
    }

    /**
     * Transform for one row in the vertical app drawer. `offset` is the row's offset from the
     * centre of the list in half list heights: 0 in the middle, plus or minus 1 at the edges.
     */
    fun drawerTransform(effect: String, offset: Float): EffectTransform {
        val t = offset.coerceIn(-1f, 1f)
        val d = abs(t)
        return when (effect) {
            ZOOM -> EffectTransform(
                scaleX = 1f - 0.20f * d,
                scaleY = 1f - 0.20f * d,
                alpha = 1f - 0.40f * d,
            )
            CUBE -> EffectTransform(
                rotationX = 45f * t,
                alpha = 1f - 0.30f * d,
            )
            CARD_STACK -> EffectTransform(
                scaleX = 1f - 0.10f * d,
                scaleY = 1f - 0.10f * d,
                translationY = 0.08f * t,
                alpha = 1f,
            )
            STACK -> EffectTransform(
                scaleX = 1f - 0.15f * d,
                scaleY = 1f - 0.15f * d,
                alpha = 1f - 0.35f * d,
            )
            else -> EffectTransform()
        }
    }
}
