package store

import kotlinx.coroutines.launch
import model.AnimationScale
import model.Simulation
import terminal.commands.SimulationCommands

interface DeviceTimeOps : StoreContext {
    fun setLocale(tag: String) {
        if (Simulation.isValidLocale(tag.trim())) runOnSelected(listOf(SimulationCommands.getSetLocale(tag.trim())))
        else log("Invalid locale \"$tag\", use a tag like en-US")
    }

    fun setTimeZone(id: String) {
        if (Simulation.isValidTimeZone(id.trim())) runOnSelected(SimulationCommands.getSetTimeZone(id.trim()))
        else log("Invalid time zone \"$id\", use an id like Europe/Paris")
    }

    fun setDateTime(text: String) {
        val millis = Simulation.parseDate(text)
        if (millis != null) runOnSelected(SimulationCommands.getSetTime(millis))
        else log("Invalid date \"$text\", use ${Simulation.DATE_PATTERN}")
    }

    fun restoreAutoTime() = runOnSelected(SimulationCommands.getAutoTimeOn())

    fun setBatteryLevel(text: String) {
        val level = Simulation.parseBatteryLevel(text)
        if (level != null) runOnSelected(listOf(SimulationCommands.getBatteryLevel(level)))
        else log("Invalid battery level \"$text\", use 0 to 100")
    }

    fun batteryUnplug() = runOnSelected(listOf(SimulationCommands.getBatteryUnplug()))

    fun batteryReset() = runOnSelected(listOf(SimulationCommands.getBatteryReset()))

    fun setAnimationScale(scale: String) {
        launch { AnimationScale.commands(scale).forEach { terminal.runShell(state.selectedTargetsList, it) } }
    }

    fun onGpsOn() {
        launch { terminal.onGpsOn(state.selectedTargetsList) }
    }

    fun onGpsOff() {
        launch { terminal.onGpsOff(state.selectedTargetsList) }
    }

    fun onRotationAutoTurnOn() {
        launch { terminal.onRotationAutoTurnOn(state.selectedTargetsList) }
    }

    fun onRotationAutoTurnOff() {
        launch { terminal.onRotationAutoTurnOff(state.selectedTargetsList) }
    }

    fun onRotationLandscape() {
        launch { terminal.onRotationLandscape(state.selectedTargetsList) }
    }

    fun onRotationPortrait() {
        launch { terminal.onRotationPortrait(state.selectedTargetsList) }
    }

    fun onRotationPortraitUpSideDown() {
        launch { terminal.onRotationPortraitUpSideDown(state.selectedTargetsList) }
    }

    fun onRotationLandscapeUpSideDow() {
        launch { terminal.onRotationLandscapeUpSideDow(state.selectedTargetsList) }
    }

    fun onGetDeviceProps() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get device properties")
            return
        }
        launch {
            val props = terminal.getDeviceProps(state.selectedTargetsList[0])
            setState { copy(deviceProps = props) }
        }
    }

    fun onGetDeviceFeatures() {
        if (state.selectedTargetsList.size != 1) {
            log("Please select only one target to get device features")
            return
        }
        launch {
            val features = terminal.getDeviceFeatures(state.selectedTargetsList[0])
                .map { it.trim().removePrefix("feature:") }
                .filter { it.isNotEmpty() }
                .sorted()
            setState { copy(deviceFeatures = features) }
        }
    }
}
