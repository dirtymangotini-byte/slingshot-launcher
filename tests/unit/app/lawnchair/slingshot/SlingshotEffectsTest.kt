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
package app.lawnchair.slingshot

import app.lawnchair.slingshot.effects.SlingshotEffects
import app.lawnchair.slingshot.effects.SlingshotEffects.CARD_STACK
import app.lawnchair.slingshot.effects.SlingshotEffects.CUBE
import app.lawnchair.slingshot.effects.SlingshotEffects.SIMPLE
import app.lawnchair.slingshot.effects.SlingshotEffects.STACK
import app.lawnchair.slingshot.effects.SlingshotEffects.ZOOM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlingshotEffectsTest {

    @Test
    fun `simple effect leaves pages and drawer rows alone`() {
        assertTrue(SlingshotEffects.homeTransform(SIMPLE, 0.5f).isIdentity)
        assertTrue(SlingshotEffects.homeTransform(SIMPLE, 1f).isIdentity)
        assertTrue(SlingshotEffects.drawerTransform(SIMPLE, 0.5f).isIdentity)
        assertTrue(SlingshotEffects.drawerTransform("unknown", 1f).isIdentity)
    }

    @Test
    fun `centred page has no transform and side pages are scaled or turned`() {
        for (effect in SlingshotEffects.HOME_EFFECTS) {
            val centre = SlingshotEffects.homeTransform(effect, 0f)
            assertEquals(1f, centre.scaleX, 0.0001f)
            assertEquals(1f, centre.scaleY, 0.0001f)
            assertEquals(1f, centre.alpha, 0.0001f)
            assertEquals(0f, centre.translationY, 0.0001f)
            assertEquals(0f, centre.rotationY, 0.0001f)
        }
        val zoom = SlingshotEffects.homeTransform(ZOOM, 1f)
        assertEquals(0.75f, zoom.scaleX, 0.0001f)
        assertEquals(0.5f, zoom.alpha, 0.0001f)

        val stack = SlingshotEffects.homeTransform(STACK, 1f)
        assertEquals(0.88f, stack.scaleY, 0.0001f)
        assertEquals(-0.10f, stack.translationY, 0.0001f)
        assertEquals(0.10f, SlingshotEffects.homeTransform(STACK, -1f).translationY, 0.0001f)

        val cube = SlingshotEffects.homeTransform(CUBE, 0.5f)
        assertEquals(-30f, cube.rotationY, 0.0001f)
        assertEquals(30f, SlingshotEffects.homeTransform(CUBE, -0.5f).rotationY, 0.0001f)

        val cards = SlingshotEffects.homeTransform(CARD_STACK, 1f)
        assertEquals(0.92f, cards.scaleX, 0.0001f)
        assertTrue(cards.translationY > 0f)
    }

    @Test
    fun `home effects clamp large progress values`() {
        assertEquals(
            SlingshotEffects.homeTransform(ZOOM, 1f),
            SlingshotEffects.homeTransform(ZOOM, 5f),
        )
        assertEquals(
            SlingshotEffects.homeTransform(CUBE, -1f),
            SlingshotEffects.homeTransform(CUBE, -9f),
        )
    }

    @Test
    fun `drawer rows move turn and fade away from the centre`() {
        for (effect in SlingshotEffects.DRAWER_EFFECTS) {
            assertTrue(SlingshotEffects.drawerTransform(effect, 0f).isIdentity)
        }
        val zoom = SlingshotEffects.drawerTransform(ZOOM, 1f)
        assertEquals(0.8f, zoom.scaleX, 0.0001f)
        assertEquals(0.6f, zoom.alpha, 0.0001f)

        val cube = SlingshotEffects.drawerTransform(CUBE, 0.5f)
        assertEquals(22.5f, cube.rotationX, 0.0001f)
        assertEquals(0.85f, cube.alpha, 0.0001f)

        val cards = SlingshotEffects.drawerTransform(CARD_STACK, 1f)
        assertEquals(0.9f, cards.scaleY, 0.0001f)
        assertEquals(0.08f, cards.translationY, 0.0001f)

        val stack = SlingshotEffects.drawerTransform(STACK, -1f)
        assertEquals(0.85f, stack.scaleX, 0.0001f)
        assertEquals(0.65f, stack.alpha, 0.0001f)
        assertEquals(
            SlingshotEffects.drawerTransform(STACK, -1f),
            SlingshotEffects.drawerTransform(STACK, -4f),
        )
    }

    @Test
    fun `effect names and cycling follow the setting order`() {
        assertEquals("Simple", SlingshotEffects.homeEffectName(SIMPLE))
        assertEquals("Zoom", SlingshotEffects.homeEffectName(ZOOM))
        assertEquals("Stack", SlingshotEffects.homeEffectName(STACK))
        assertEquals("Cube", SlingshotEffects.homeEffectName(CUBE))
        assertEquals("Card stack", SlingshotEffects.homeEffectName(CARD_STACK))
        assertEquals("Card stack", SlingshotEffects.drawerEffectName(CARD_STACK))

        assertEquals(ZOOM, SlingshotEffects.nextEffect(SIMPLE, drawer = false))
        assertEquals(CUBE, SlingshotEffects.nextEffect(ZOOM, drawer = true))
        assertEquals(CARD_STACK, SlingshotEffects.nextEffect(CUBE, drawer = true))
        assertEquals(STACK, SlingshotEffects.nextEffect(CARD_STACK, drawer = true))
        assertEquals(SIMPLE, SlingshotEffects.nextEffect(STACK, drawer = true))
        assertEquals(SIMPLE, SlingshotEffects.nextEffect(CARD_STACK, drawer = false))
        assertEquals(SIMPLE, SlingshotEffects.nextEffect("garbage", drawer = false))
    }

    @Test
    fun `nova scroll effects map to slingshot effects`() {
        assertEquals(SIMPLE, SlingshotEffects.resolveNovaHomeEffect("SIMPLE"))
        assertEquals(SIMPLE, SlingshotEffects.resolveNovaHomeEffect("none"))
        assertEquals(ZOOM, SlingshotEffects.resolveNovaHomeEffect("ZOOM"))
        assertEquals(STACK, SlingshotEffects.resolveNovaHomeEffect("STACK"))
        assertEquals(CUBE, SlingshotEffects.resolveNovaHomeEffect("CUBE"))
        assertEquals(CARD_STACK, SlingshotEffects.resolveNovaHomeEffect("CARDSTACK"))
        assertNull(SlingshotEffects.resolveNovaHomeEffect("REVOLVING_DOOR"))
        assertNull(SlingshotEffects.resolveNovaHomeEffect(null))

        assertEquals(SIMPLE, SlingshotEffects.resolveNovaDrawerEffect("SIMPLE"))
        assertEquals(ZOOM, SlingshotEffects.resolveNovaDrawerEffect("ZOOM"))
        assertEquals(CUBE, SlingshotEffects.resolveNovaDrawerEffect("CUBE"))
        assertEquals(CARD_STACK, SlingshotEffects.resolveNovaDrawerEffect("CARD_STACK"))
        assertEquals(STACK, SlingshotEffects.resolveNovaDrawerEffect("STACK"))
        assertNull(SlingshotEffects.resolveNovaDrawerEffect("FLIP"))
        assertFalse(SlingshotEffects.isKnownHomeEffect("flip"))
        assertTrue(SlingshotEffects.isKnownDrawerEffect(CARD_STACK))
    }
}
