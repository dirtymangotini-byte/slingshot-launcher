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
package app.lawnchair.search.algorithms.data.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale

/**
 * Offline unit conversion for the search bar, like Nova's Micro Results and Smart Search's
 * unit conversions. Pure Kotlin: no network, no Android classes, runs in JVM tests.
 *
 * Accepts queries such as "5 km to miles", "10 kg in lb", "100 f to c" or "2 gb = mb".
 * Returns the converted value and the unit symbol, or null when the query is not a conversion
 * or the two units measure different things.
 */
object UnitConverter {

    private enum class Dimension { LENGTH, MASS, VOLUME, TIME, SPEED, DATA, TEMPERATURE }

    private class Unit(
        val dimension: Dimension,
        val symbol: String,
        val toBase: (Double) -> Double,
        val fromBase: (Double) -> Double,
    )

    private fun linear(dimension: Dimension, symbol: String, factor: Double) =
        Unit(dimension, symbol, { it * factor }, { it / factor })

    private val units: Map<String, Unit> = buildMap {
        fun add(unit: Unit, vararg names: String) {
            names.forEach { put(it, unit) }
        }

        // Length, base metre.
        add(linear(Dimension.LENGTH, "mm", 0.001), "mm", "millimeter", "millimeters", "millimetre", "millimetres")
        add(linear(Dimension.LENGTH, "cm", 0.01), "cm", "centimeter", "centimeters", "centimetre", "centimetres")
        add(linear(Dimension.LENGTH, "m", 1.0), "m", "meter", "meters", "metre", "metres")
        add(linear(Dimension.LENGTH, "km", 1000.0), "km", "kilometer", "kilometers", "kilometre", "kilometres")
        add(linear(Dimension.LENGTH, "in", 0.0254), "in", "inch", "inches")
        add(linear(Dimension.LENGTH, "ft", 0.3048), "ft", "foot", "feet")
        add(linear(Dimension.LENGTH, "yd", 0.9144), "yd", "yard", "yards")
        add(linear(Dimension.LENGTH, "mi", 1609.344), "mi", "mile", "miles")

        // Mass, base gram.
        add(linear(Dimension.MASS, "mg", 0.001), "mg", "milligram", "milligrams")
        add(linear(Dimension.MASS, "g", 1.0), "g", "gram", "grams")
        add(linear(Dimension.MASS, "kg", 1000.0), "kg", "kilogram", "kilograms")
        add(linear(Dimension.MASS, "oz", 28.349523125), "oz", "ounce", "ounces")
        add(linear(Dimension.MASS, "lb", 453.59237), "lb", "lb", "lbs", "pound", "pounds")
        add(linear(Dimension.MASS, "st", 6350.29318), "st", "stone", "stones")
        add(linear(Dimension.MASS, "t", 1_000_000.0), "t", "tonne", "tonnes", "ton", "tons")

        // Volume, base litre. US customary measures.
        add(linear(Dimension.VOLUME, "ml", 0.001), "ml", "milliliter", "milliliters", "millilitre", "millilitres")
        add(linear(Dimension.VOLUME, "cl", 0.01), "cl", "centiliter", "centiliters", "centilitre", "centilitres")
        add(linear(Dimension.VOLUME, "l", 1.0), "l", "liter", "liters", "litre", "litres")
        add(linear(Dimension.VOLUME, "tsp", 0.00492892159375), "tsp", "teaspoon", "teaspoons")
        add(linear(Dimension.VOLUME, "tbsp", 0.01478676478125), "tbsp", "tablespoon", "tablespoons")
        add(linear(Dimension.VOLUME, "cup", 0.2365882365), "cup", "cup", "cups")
        add(linear(Dimension.VOLUME, "pt", 0.473176473), "pt", "pint", "pints")
        add(linear(Dimension.VOLUME, "qt", 0.946352946), "qt", "quart", "quarts")
        add(linear(Dimension.VOLUME, "gal", 3.785411784), "gal", "gallon", "gallons")
        add(linear(Dimension.VOLUME, "m³", 1000.0), "m³", "m3", "cubic meter", "cubic meters")

        // Time, base second.
        add(linear(Dimension.TIME, "ms", 0.001), "ms", "millisecond", "milliseconds")
        add(linear(Dimension.TIME, "s", 1.0), "s", "sec", "secs", "second", "seconds")
        add(linear(Dimension.TIME, "min", 60.0), "min", "minute", "minutes")
        add(linear(Dimension.TIME, "h", 3600.0), "h", "hr", "hrs", "hour", "hours")
        add(linear(Dimension.TIME, "day", 86400.0), "day", "days")
        add(linear(Dimension.TIME, "week", 604800.0), "week", "weeks", "wk")
        add(linear(Dimension.TIME, "year", 31_557_600.0), "year", "years", "yr", "yrs")

        // Speed, base metre per second.
        add(linear(Dimension.SPEED, "m/s", 1.0), "m/s", "mps")
        add(linear(Dimension.SPEED, "km/h", 1.0 / 3.6), "km/h", "kmh", "kph")
        add(linear(Dimension.SPEED, "mph", 0.44704), "mph")
        add(linear(Dimension.SPEED, "kn", 1852.0 / 3600.0), "kn", "kt", "knot", "knots")

        // Data, base byte, binary multiples (1 KB = 1024 B).
        add(linear(Dimension.DATA, "B", 1.0), "b", "byte", "bytes")
        add(linear(Dimension.DATA, "KB", 1024.0), "kb", "kib")
        add(linear(Dimension.DATA, "MB", 1048576.0), "mb", "mib")
        add(linear(Dimension.DATA, "GB", 1073741824.0), "gb", "gib")
        add(linear(Dimension.DATA, "TB", 1099511627776.0), "tb", "tib")

        // Temperature, base degree Celsius.
        add(
            Unit(Dimension.TEMPERATURE, "°C", { it }, { it }),
            "c", "°c", "celsius", "centigrade",
        )
        add(
            Unit(Dimension.TEMPERATURE, "°F", { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
            "f", "°f", "fahrenheit",
        )
        add(
            Unit(Dimension.TEMPERATURE, "K", { it - 273.15 }, { it + 273.15 }),
            "k", "kelvin",
        )
    }

    private val NUMBER_AT_START = Regex("""^([+-]?(?:\d+(?:\.\d+)?|\.\d+))\s*(.*)$""")
    private val SEPARATOR = Regex("""\s*(?:->|=>|>|=|\bto\b|\bin\b|\bas\b)\s*""")

    /** Returns "3.10686 mi" for "5 km to miles", or null when the query is not a conversion. */
    fun convert(query: String): String? {
        val text = query.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")
        if (text.isEmpty()) return null
        val numberMatch = NUMBER_AT_START.matchEntire(text) ?: return null
        val value = numberMatch.groupValues[1].toDoubleOrNull() ?: return null
        val rest = numberMatch.groupValues[2]
        val separator = SEPARATOR.find(rest) ?: return null
        val fromName = rest.substring(0, separator.range.first).trim()
        val toName = rest.substring(separator.range.last + 1).trim()
        val from = units[fromName] ?: return null
        val to = units[toName] ?: return null
        if (from.dimension != to.dimension) return null
        val converted = to.fromBase(from.toBase(value))
        if (converted.isNaN() || converted.isInfinite()) return null
        return "${format(converted)} ${to.symbol}"
    }

    private fun format(value: Double): String {
        if (value == 0.0) return "0"
        val abs = kotlin.math.abs(value)
        val rounded = BigDecimal.valueOf(value).round(MathContext(6)).stripTrailingZeros()
        return if (abs >= 1e15 || abs < 1e-6) rounded.toString() else rounded.toPlainString()
    }
}
