package terminal

/** The selected serials, or every connected device when none is selected. */
internal suspend fun CommandLauncher.resolveTargets(selectedTarget: List<String>): List<String> =
    selectedTarget.ifEmpty { devicesInfo().map { it.serial } }

internal fun logResults(log: (String) -> Unit, resultList: List<String>) {
    resultList.forEach { if (it.isNotEmpty()) log(it) }
}

internal const val RECORDING_TIMEOUT_SECONDS = 200L
