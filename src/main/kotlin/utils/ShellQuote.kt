package utils

/** Quoting and validation for values that end up inside shell command strings. */
object ShellQuote {
    private val SERIAL = Regex("[A-Za-z0-9._:\\-\\[\\]]+")
    private val COMPONENT = Regex("[A-Za-z0-9._$/]+")

    /** POSIX single quotes. */
    fun single(value: String) = "'" + value.replace("'", "'\\''") + "'"

    /** Windows cmd double quotes. */
    fun windows(value: String) = "\"" + value.replace("\"", "\\\"") + "\""

    /** Quotes for the host shell of the current platform. */
    fun host(value: String) = if (PlatformX.isWindows) windows(value) else single(value)

    /** Device serials and ip:port targets only contain these characters; anything else could inject shell syntax. */
    fun isSafeSerial(serial: String) = SERIAL.matches(serial)

    /** Activity and component names such as com.a/.B or com.a.B$Inner. */
    fun isSafeComponent(value: String) = COMPONENT.matches(value)
}
