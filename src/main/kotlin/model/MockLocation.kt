package model

data class MockLocation(val name: String, val lat: Double, val lon: Double)

/** Input checks for mock location coordinates. */
object MockLocations {
    val presets = listOf(
        MockLocation("New York", 40.7128, -74.0060),
        MockLocation("London", 51.5074, -0.1278),
        MockLocation("Tokyo", 35.6762, 139.6503),
        MockLocation("Sydney", -33.8688, 151.2093),
        MockLocation("Tel Aviv", 32.0853, 34.7818),
    )

    fun parseLat(text: String) = text.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }

    fun parseLon(text: String) = text.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }

    fun format(value: Double) = value.toString()
}
