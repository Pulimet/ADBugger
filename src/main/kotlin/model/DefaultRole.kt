package model

enum class DefaultRole(val label: String, val roleId: String) {
    SMS("SMS", "android.app.role.SMS"),
    BROWSER("Browser", "android.app.role.BROWSER"),
    HOME("Home", "android.app.role.HOME"),
    DIALER("Dialer", "android.app.role.DIALER"),
    ASSISTANT("Assistant", "android.app.role.ASSISTANT");

    companion object {
        /** A component looks like com.app/.Activity, a plain package name is a role holder. */
        fun isComponent(value: String) = value.contains('/')

        fun parseHolders(lines: List<String>) = lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("[") }
    }
}
