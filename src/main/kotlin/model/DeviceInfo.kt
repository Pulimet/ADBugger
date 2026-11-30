package model

/** A short summary of one device, read with a single shell script and shown on the Targets page. */
data class DeviceInfo(
    val model: String = "",
    val androidVersion: String = "",
    val resolution: String = "",
    val density: String = "",
    val battery: String = "",
    val storage: String = "",
    val ip: String = "",
) {
    companion object {
        const val SCRIPT_TIMEOUT_SECONDS = 15L

        /** Prints one `key=value` line per fact; wm prints the override last when the size or density was changed. */
        val SCRIPT = listOf(
            "echo \"model=$(getprop ro.product.manufacturer) $(getprop ro.product.model)\"",
            "echo \"android=$(getprop ro.build.version.release)|$(getprop ro.build.version.sdk)\"",
            "echo \"size=$(wm size | tail -n 1)\"",
            "echo \"density=$(wm density | tail -n 1)\"",
            "echo \"battery=$(dumpsys battery | grep -m 1 ' level')\"",
            "echo \"storage=$(df /data | tail -n 1)\"",
            "echo \"ip=$(ip -f inet addr show wlan0 | grep -m 1 inet)\"",
        ).joinToString("; ")

        fun parse(lines: List<String>): DeviceInfo {
            val values = lines.mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index).trim() to line.substring(index + 1).trim()
            }.toMap()
            val (release, sdk) = values["android"].orEmpty().split("|").let { it.first() to it.getOrElse(1) { "" } }
            return DeviceInfo(
                model = values["model"].orEmpty().trim(),
                androidVersion = if (release.isBlank()) "" else if (sdk.isBlank()) release else "$release (API $sdk)",
                resolution = Regex("(\\d+x\\d+)").find(values["size"].orEmpty())?.value.orEmpty(),
                density = Regex("(\\d+)\\s*$").find(values["density"].orEmpty())?.groupValues?.get(1)
                    ?.let { "$it dpi" }.orEmpty(),
                battery = Regex("level:\\s*(\\d+)").find(values["battery"].orEmpty())?.groupValues?.get(1)
                    ?.let { "$it%" }.orEmpty(),
                storage = storage(values["storage"].orEmpty()),
                ip = Regex("inet\\s+([\\d.]+)").find(values["ip"].orEmpty())?.groupValues?.get(1).orEmpty(),
            )
        }

        /** `df` columns: filesystem, 1K-blocks, used, available, use%, mount point. */
        private fun storage(line: String): String {
            val columns = line.trim().split(Regex("\\s+"))
            val total = columns.getOrNull(1)?.toLongOrNull() ?: return ""
            val used = columns.getOrNull(2)?.toLongOrNull() ?: return ""
            return "${gigabytes(used)} of ${gigabytes(total)}"
        }

        private fun gigabytes(kilobytes: Long) = "%.1f GB".format(java.util.Locale.US, kilobytes / 1024.0 / 1024.0)
    }

    val isEmpty get() = this == DeviceInfo()

    /** Label and value pairs for the card, skipping facts the device did not report. */
    fun rows(): List<Pair<String, String>> = listOf(
        "Model" to model,
        "Android" to androidVersion,
        "Resolution" to resolution,
        "Density" to density,
        "Battery" to battery,
        "Storage" to storage,
        "IP" to ip,
    ).filter { it.second.isNotBlank() }
}
