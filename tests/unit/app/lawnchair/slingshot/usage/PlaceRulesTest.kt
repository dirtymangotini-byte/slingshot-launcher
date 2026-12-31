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
package app.lawnchair.slingshot.usage

import app.lawnchair.usage.AutomationRule
import app.lawnchair.usage.AutomationRuleCodec
import app.lawnchair.usage.AutomationRules
import app.lawnchair.usage.ConditionType
import app.lawnchair.usage.GeoPoint
import app.lawnchair.usage.LaunchEvent
import app.lawnchair.usage.Place
import app.lawnchair.usage.PlaceAccess
import app.lawnchair.usage.PlaceAccessState
import app.lawnchair.usage.PlaceBook
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PredictionRule
import app.lawnchair.usage.PredictionRuleCodec
import app.lawnchair.usage.PredictionRuleType
import app.lawnchair.usage.PredictionRules
import app.lawnchair.usage.RuleActionType
import app.lawnchair.usage.RuleCondition
import app.lawnchair.usage.RuleEvalContext
import app.lawnchair.usage.SlingshotUsage
import app.lawnchair.usage.UsageEdits
import app.lawnchair.usage.UsageSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PlaceRulesTest {

    private val zone = ZoneId.of("UTC")
    private val hour = 3_600_000L

    // Saturday 2026-12-26 12:00 UTC: not work time and not night time.
    private val sat12 = ZonedDateTime.of(2026, 12, 26, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val homeNight = ZonedDateTime.of(2026, 12, 22, 23, 0, 0, 0, zone).toInstant().toEpochMilli()

    // Home, then two nearby but separate places: about 222 m between each pair.
    private val home = GeoPoint(51.5000, -0.1200)
    private val gym = GeoPoint(51.5020, -0.1200)
    private val tesco = GeoPoint(51.5040, -0.1200)

    private fun eventsAt(point: GeoPoint, key: String, count: Int = 3): List<LaunchEvent> =
        (0 until count).map { index ->
            LaunchEvent(key, sat12 - (index + 1) * hour, point.latitude, point.longitude)
        }

    private fun homeEvents(count: Int = 2): List<LaunchEvent> =
        (0 until count).map { index ->
            LaunchEvent("maps", homeNight + index * hour, home.latitude, home.longitude)
        }

    private fun learnedThreePlaces(): List<Place> {
        // Home gets night launches. Gym and Tesco are ordinary places at Saturday noon.
        val events = homeEvents() + eventsAt(gym, "fit") + eventsAt(tesco, "shop")
        return SlingshotUsage.learnPlaces(events, zone)
    }

    @Test
    fun `learning keeps separate clusters with their own id and name`() {
        val places = learnedThreePlaces()
        assertEquals(3, places.size)
        assertEquals(3, places.map { it.id }.toSet().size)
        assertEquals(3, places.map { it.name }.toSet().size)
        assertTrue(places.any { it.label == PlaceLabel.HOME && it.name == "Home" })
        assertTrue(places.any { it.label == PlaceLabel.OTHER && it.name == "Place 1" })
        assertTrue(places.any { it.label == PlaceLabel.OTHER && it.name == "Place 2" })
        val gymPlace = places.first { it.name == "Place 1" }
        val tescoPlace = places.first { it.name == "Place 2" }
        assertNotEquals(gymPlace.id, tescoPlace.id)
        assertEquals(3, gymPlace.launches)
        assertEquals(sat12 - hour, gymPlace.lastLaunch)
    }

    @Test
    fun `two nearby but different places stay separate`() {
        val places = SlingshotUsage.learnPlaces(eventsAt(gym, "fit") + eventsAt(tesco, "shop"), zone)
        assertEquals(2, places.size)
        val gymPlace = SlingshotUsage.nearestPlace(places, gym.latitude, gym.longitude)
        val tescoPlace = SlingshotUsage.nearestPlace(places, tesco.latitude, tesco.longitude)
        assertNotNull(gymPlace)
        assertNotNull(tescoPlace)
        assertNotEquals(gymPlace!!.id, tescoPlace!!.id)
        assertTrue(SlingshotUsage.distanceMeters(gym.latitude, gym.longitude, tesco.latitude, tesco.longitude) > 150.0)
        // Each location finds only its own learned place.
        assertEquals(gymPlace.id, SlingshotUsage.nearestPlace(places, gym.latitude, gym.longitude)?.id)
        assertEquals(tescoPlace.id, SlingshotUsage.nearestPlace(places, tesco.latitude, tesco.longitude)?.id)
    }

    @Test
    fun `a rule bound to one place does not fire at another place`() {
        val events = eventsAt(gym, "fit") + eventsAt(tesco, "shop")
        val places = SlingshotUsage.learnPlaces(events, zone)
        val gymPlace = SlingshotUsage.nearestPlace(places, gym.latitude, gym.longitude)!!
        val tescoPlace = SlingshotUsage.nearestPlace(places, tesco.latitude, tesco.longitude)!!
        val gymRule = PredictionRule(
            id = 1,
            appKey = "fit",
            type = PredictionRuleType.PLACE,
            place = PlaceLabel.OTHER,
            placeId = gymPlace.id,
            placeName = "Gym",
        )
        val atGym = PredictionRules.predict(
            events = events,
            visibleKeys = setOf("fit"),
            nowMillis = sat12,
            zone = zone,
            currentLocation = gym,
            rules = listOf(gymRule),
            limit = 5,
        )
        assertEquals("fit", atGym.first().key)
        assertTrue(atGym.first().pinned)
        assertEquals("Pinned: at Gym", atGym.first().reason)

        val atTesco = PredictionRules.predict(
            events = events,
            visibleKeys = setOf("fit"),
            nowMillis = sat12,
            zone = zone,
            currentLocation = tesco,
            rules = listOf(gymRule),
            limit = 5,
        )
        assertFalse(atTesco.any { it.pinned })

        // Custom rules use the same place id matching.
        val condition = RuleCondition.place(gymPlace.copy(name = "Gym"))
        val rule = AutomationRule(
            id = 1,
            conditions = listOf(condition),
            action = RuleActionType.SUGGEST,
            actionApps = listOf("fit"),
        )
        val gymContext = RuleEvalContext(
            nowMillis = sat12,
            zone = zone,
            place = PlaceLabel.OTHER,
            placeId = gymPlace.id,
            placeName = "Gym",
        )
        assertTrue(AutomationRules.evaluate(rule, gymContext).matched)
        assertEquals(
            "At Gym: suggest fit",
            AutomationRules.describeRule(rule).replaceFirstChar { it.uppercase() },
        )
        val tescoContext = gymContext.copy(placeId = tescoPlace.id, placeName = "Tesco")
        assertFalse(AutomationRules.evaluate(rule, tescoContext).matched)
        assertTrue(AutomationRules.evaluate(rule, tescoContext).explanation().contains("Tesco"))
    }

    @Test
    fun `old OTHER rules still match the generic other place signal`() {
        val events = homeEvents() + eventsAt(gym, "fit") + eventsAt(tesco, "shop")
        val places = SlingshotUsage.learnPlaces(events, zone)
        val homePlace = SlingshotUsage.nearestPlace(places, home.latitude, home.longitude)!!
        val gymPlace = SlingshotUsage.nearestPlace(places, gym.latitude, gym.longitude)!!
        val tescoPlace = SlingshotUsage.nearestPlace(places, tesco.latitude, tesco.longitude)!!

        // Old simple rule: place "OTHER" with no place id.
        val oldRule = PredictionRule(
            id = 1,
            appKey = "fit",
            type = PredictionRuleType.PLACE,
            place = PlaceLabel.OTHER,
        )
        assertTrue(SlingshotUsage.placeMatches(oldRule.place, oldRule.placeId, gymPlace))
        assertTrue(SlingshotUsage.placeMatches(oldRule.place, oldRule.placeId, tescoPlace))
        assertFalse(SlingshotUsage.placeMatches(oldRule.place, oldRule.placeId, homePlace))
        val atGym = PredictionRules.predict(events, setOf("fit"), sat12, zone, gym, listOf(oldRule), 5)
        assertEquals("Pinned: at another place", atGym.first().reason)
        val atTesco = PredictionRules.predict(events, setOf("fit"), sat12, zone, tesco, listOf(oldRule), 5)
        assertTrue(atTesco.any { it.key == "fit" && it.pinned })
        val atHome = PredictionRules.predict(events, setOf("fit"), sat12, zone, home, listOf(oldRule), 5)
        assertFalse(atHome.any { it.pinned })

        // Old custom rule: place "other".
        val oldCondition = RuleCondition.place(PlaceLabel.OTHER)
        assertTrue(
            AutomationRules.conditionMatches(
                oldCondition,
                RuleEvalContext(place = PlaceLabel.OTHER, placeId = gymPlace.id, placeName = "Gym"),
            ).first,
        )
        assertTrue(
            AutomationRules.conditionMatches(
                oldCondition,
                RuleEvalContext(place = PlaceLabel.OTHER, placeId = tescoPlace.id, placeName = "Tesco"),
            ).first,
        )
        assertFalse(AutomationRules.conditionMatches(oldCondition, RuleEvalContext(place = PlaceLabel.HOME)).first)

        // Old saved JSON still loads as the same OTHER rule.
        val oldSimpleJson = """{"version":1,"rules":[{"id":7,"app":"fit","type":"place","place":"other","enabled":true}]}"""
        val decoded = PredictionRuleCodec.decode(oldSimpleJson)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.size)
        assertEquals(PlaceLabel.OTHER, decoded[0].place)
        assertNull(decoded[0].placeId)
        val oldCustomJson = """{"type":"place","place":"other"}"""
        val oldCustom = AutomationRuleCodec.decodeCondition(Json.parseToJsonElement(oldCustomJson).jsonObject)
        assertNotNull(oldCustom)
        assertEquals(ConditionType.PLACE, oldCustom!!.type)
        assertEquals(PlaceLabel.OTHER, oldCustom.place)
        assertTrue(oldCustom.placeId.isBlank())
    }

    @Test
    fun `rename and forget work for a named place and Home stays tied to its cluster`() {
        val places = learnedThreePlaces()
        val homePlace = places.first { it.label == PlaceLabel.HOME }
        val gymPlace = places.first { it.name == "Place 1" }
        val tescoPlace = places.first { it.name == "Place 2" }

        var book = PlaceBook()
        book = book.rename(gymPlace.id, "Gym")
        book = book.rename(tescoPlace.id, "Tesco")
        assertEquals("Gym", book.nameOf(gymPlace))
        assertEquals("Tesco", book.nameOf(tescoPlace))
        assertEquals("Home", book.nameOf(homePlace))
        val named = book.applyTo(places)
        assertEquals("Tesco", named.first { it.id == tescoPlace.id }.name)

        // Renaming Home keeps the same id and label, so it stays the learned Home cluster.
        book = book.rename(homePlace.id, "My flat")
        val renamedHome = book.applyTo(places).first { it.id == homePlace.id }
        assertEquals("My flat", renamedHome.name)
        assertEquals(PlaceLabel.HOME, renamedHome.label)
        assertEquals(homePlace.id, renamedHome.id)

        // A blank name goes back to the automatic name.
        book = book.rename(gymPlace.id, "   ")
        assertEquals("Place 1", book.nameOf(gymPlace))

        // Forget removes the custom name and only that place's launch events.
        book = book.rename(gymPlace.id, "Gym")
        book = book.forget(gymPlace.id)
        assertEquals("Place 1", book.nameOf(gymPlace))
        assertEquals("Tesco", book.nameOf(tescoPlace))
        val snapshot = UsageSnapshot(
            counts = mapOf("fit" to 3, "shop" to 3, "maps" to 2),
            lastLaunch = mapOf("fit" to sat12, "shop" to sat12),
            events = eventsAt(gym, "fit") + eventsAt(tesco, "shop") + homeEvents(),
        )
        val afterForget = UsageEdits.forgetPlace(snapshot, gymPlace.id, zone)
        val remainingPlaces = SlingshotUsage.learnPlaces(afterForget.events, zone)
        assertFalse(remainingPlaces.any { it.id == gymPlace.id })
        assertTrue(remainingPlaces.any { it.id == tescoPlace.id })
        assertTrue(remainingPlaces.any { it.id == homePlace.id })
        assertEquals(5, afterForget.events.size)
        assertEquals(3, afterForget.counts["fit"])
    }

    @Test
    fun `no permission state asks for location and names the missing permission`() {
        val noPermission = PlaceAccess.state(
            locationPrefOn = true,
            permissionGranted = false,
            locationSettingOn = true,
        )
        assertEquals(PlaceAccessState.NEED_PERMISSION, noPermission)
        assertTrue(noPermission.needsLocation)
        assertEquals(
            PlaceAccessState.NEED_LOCATION_SWITCH,
            PlaceAccess.state(locationPrefOn = false, permissionGranted = true, locationSettingOn = true),
        )
        assertEquals(
            PlaceAccessState.NEED_ANDROID_LOCATION,
            PlaceAccess.state(locationPrefOn = true, permissionGranted = true, locationSettingOn = false),
        )
        val ready = PlaceAccess.state(locationPrefOn = true, permissionGranted = true, locationSettingOn = true)
        assertEquals(PlaceAccessState.READY, ready)
        assertFalse(ready.needsLocation)
    }
}
