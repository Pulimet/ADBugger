package model

/** Hotspot input checks and tolerant parsers for the network status card. */
object NetworkStatus {
    val securityModes = listOf("open", "wpa2", "wpa3")

    fun validateHotspot(ssid: String, security: String, passphrase: String): String? = when {
        ssid.isBlank() -> "Enter a network name"
        security !in securityModes -> "Unknown security mode"
        security != "open" && passphrase.length !in 8..63 -> "The passphrase needs 8 to 63 characters"
        else -> null
    }

    fun parseWifiEnabled(lines: List<String>): Boolean? = lines.firstNotNullOfOrNull {
        when {
            it.contains("Wi-Fi is enabled", true) -> true
            it.contains("Wi-Fi is disabled", true) -> false
            else -> null
        }
    }

    fun parseMobileData(lines: List<String>): Boolean? = lines.firstOrNull()?.trim()?.let {
        when (it) { "1" -> true; "0" -> false; else -> null }
    }

    /** Pulls the registration state and operator out of `dumpsys telephony.registry`. */
    fun parseTelephony(lines: List<String>): String {
        val text = lines.joinToString("\n")
        val state = Regex("mServiceState=(\\d)|mVoiceRegState=(\\d)").find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
        val operator = Regex("mOperatorAlphaLong=([^,}\\s]+(?: [^,}\\s]+)*)").find(text)?.groupValues?.get(1)
        val stateText = when (state) { "0" -> "In service"; "1" -> "Out of service"; "2" -> "Emergency only"; "3" -> "Radio off"; else -> "Unknown" }
        return listOfNotNull(stateText, operator?.takeIf { it.isNotBlank() && it != "null" }).joinToString(", ")
    }
}
