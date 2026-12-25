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
package app.lawnchair.slingshot.search

import app.lawnchair.search.algorithms.data.calculator.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitConverterTest {

    @Test
    fun lengthMilesToKm() {
        assertEquals("8.04672 km", UnitConverter.convert("5 miles to km"))
        assertEquals("3.10686 mi", UnitConverter.convert("5 km to miles"))
    }

    @Test
    fun lengthSmallUnits() {
        assertEquals("250 cm", UnitConverter.convert("2.5 m to cm"))
        assertEquals("12 in", UnitConverter.convert("1 ft to in"))
        assertEquals("3 ft", UnitConverter.convert("1 yd to feet"))
        assertEquals("5000 mm", UnitConverter.convert("5 m in mm"))
    }

    @Test
    fun massUnits() {
        assertEquals("22.0462 lb", UnitConverter.convert("10 kg to lb"))
        assertEquals("70.7604 kg", UnitConverter.convert("156 lbs in kg"))
        assertEquals("1000 g", UnitConverter.convert("1 kg = g"))
        assertEquals("16 oz", UnitConverter.convert("1 lb to oz"))
    }

    @Test
    fun volumeUnits() {
        assertEquals("4.22675 cup", UnitConverter.convert("1 l to cups"))
        assertEquals("0.473176 l", UnitConverter.convert("2 cups to l"))
        assertEquals("3.78541 l", UnitConverter.convert("1 gal to l"))
    }

    @Test
    fun timeUnits() {
        assertEquals("90 min", UnitConverter.convert("1.5 hours to minutes"))
        assertEquals("3600 s", UnitConverter.convert("1 h to seconds"))
        assertEquals("14 day", UnitConverter.convert("2 weeks to days"))
    }

    @Test
    fun speedUnits() {
        assertEquals("62.1371 mph", UnitConverter.convert("100 km/h to mph"))
        assertEquals("1.60934 km/h", UnitConverter.convert("1 mph to kph"))
    }

    @Test
    fun dataUnitsBinary() {
        assertEquals("1024 MB", UnitConverter.convert("1 gb to mb"))
        assertEquals("2 GB", UnitConverter.convert("2048 mb to gb"))
        assertEquals("1.5 TB", UnitConverter.convert("1536 gb to tb"))
    }

    @Test
    fun temperatureUnits() {
        assertEquals("212 °F", UnitConverter.convert("100 c to f"))
        assertEquals("0 °C", UnitConverter.convert("32 f to c"))
        assertEquals("100 °C", UnitConverter.convert("373.15 k to c"))
        assertEquals("273.15 K", UnitConverter.convert("0 c to k"))
        assertEquals("-40 °F", UnitConverter.convert("-40 c to f"))
    }

    @Test
    fun arrowsAndSymbols() {
        assertEquals("1000 m", UnitConverter.convert("1 km -> m"))
        assertEquals("1000 m", UnitConverter.convert("1km>m"))
        assertEquals("2.54 cm", UnitConverter.convert("1 inch as cm"))
    }

    @Test
    fun notAConversion() {
        assertNull(UnitConverter.convert(""))
        assertNull(UnitConverter.convert("5 km"))
        assertNull(UnitConverter.convert("5 km to kg"))
        assertNull(UnitConverter.convert("hello to world"))
        assertNull(UnitConverter.convert("5 to 10"))
        assertNull(UnitConverter.convert("2 + 2"))
        assertNull(UnitConverter.convert("10 xyz to m"))
    }

    @Test
    fun caseAndSpacing() {
        assertEquals("8.04672 km", UnitConverter.convert("  5   MILES   to   KM  "))
        assertEquals("2000 m", UnitConverter.convert("2 Kilometers to meters"))
    }
}
