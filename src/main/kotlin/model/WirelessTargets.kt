package model

object WirelessTargets {
    private val hostPort = Regex("^[\\w.\\-\\[\\]:]+:\\d{2,5}$")

    /** True for `ip:port` and mDNS wireless debugging serials, false for USB and emulators. */
    fun isNetworkSerial(serial: String): Boolean =
        !serial.startsWith("emulator-") && (hostPort.matches(serial) || serial.contains("_adb-tls-connect."))

    fun count(serials: Collection<String>) = serials.count(::isNetworkSerial)
}
