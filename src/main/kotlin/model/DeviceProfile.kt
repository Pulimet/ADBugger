package model

/** A named group of target serials that can be selected in one step. */
data class DeviceProfile(val name: String, val serials: List<String>) {
    fun encode() = serials.joinToString(",")

    companion object {
        fun decode(name: String, text: String) = DeviceProfile(name, text.split(",").filter { it.isNotBlank() })

        /** The profile after [current] in name order, wrapping around. Starts with the first when none is active. */
        fun next(profiles: List<DeviceProfile>, current: DeviceProfile?): DeviceProfile? {
            if (profiles.isEmpty()) return null
            val sorted = profiles.sortedBy { it.name.lowercase() }
            val index = sorted.indexOfFirst { it.name == current?.name }
            return sorted[(index + 1) % sorted.size]
        }
    }
}
