package terminal

import terminal.commands.Commands
import terminal.commands.ForwardReverseCommands
import terminal.process.ProcessCreation

class NetworkTerminal(private val launcher: CommandLauncher, private val log: (String) -> Unit) {
    // ========>>> launcher.runAdbCommand
    suspend fun reversePort(portFrom: Int, portTo: Int) {
        launcher.devicesInfo().forEach { device ->
            val resultList =
                launcher.runAdbCommand(
                    device.serial,
                    ForwardReverseCommands.adbReverse(portFrom, portTo)
                )
            logResults(log, resultList)
        }
    }

    suspend fun forwardPort(portFrom: Int, portTo: Int) {
        launcher.devicesInfo().forEach { device ->
            val resultList =
                launcher.runAdbCommand(
                    device.serial,
                    ForwardReverseCommands.adbForward(portFrom, portTo)
                )
            logResults(log, resultList)
        }
    }

    suspend fun reverseList(selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ForwardReverseCommands.adbReverseList(),
            printResults = true
        )
    }

    suspend fun forwardList(selectedTarget: List<String>) {
        launcher.runAdb(
            selectedTarget,
            ForwardReverseCommands.adbForwardList(),
            printResults = true
        )
    }

    suspend fun forwardListClear(selectedTarget: List<String>) {
        launcher.runAdb(selectedTarget, ForwardReverseCommands.adbForwardListClear())
    }

    suspend fun reverseListClear(selectedTarget: List<String>) {
        launcher.runAdb(selectedTarget, ForwardReverseCommands.adbReverseListClear())
    }

    suspend fun startAdbServer() {
        launcher.run(Commands.getAdbStartServer(), printResults = true)
    }

    suspend fun killAdbServer() {
        launcher.run(Commands.getAdbKillServer(), printResults = true)
    }

    suspend fun adbUsb(selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, Commands.getAdbUsb(), printResults = true)
    }

    suspend fun adbTcpIp(port: String, selectedTargetsList: List<String>) {
        launcher.runAdb(selectedTargetsList, Commands.getAdbTcpIp(port), printResults = true)
    }

    suspend fun disconnectAll() {
        launcher.run(Commands.getAdbDisconnectAll(), printResults = true)
    }

    suspend fun adbConnect(ip: String, port: String) {
        launcher.run(
            Commands.getAdbConnect(ip, port),
            printResults = true,
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        )
    }

    suspend fun adbDisconnect(ip: String, port: String) {
        launcher.run(Commands.getAdbDisconnect(ip, port), printResults = true)
    }

    suspend fun adbPair(ip: String, port: String, code: String) {
        launcher.run(
            Commands.getAdbPair(ip, port, code),
            printResults = true,
            timeoutSeconds = ProcessCreation.NETWORK_TIMEOUT_SECONDS
        )
    }

    suspend fun getDeviceIp(selectedTargetsList: List<String>) {
        launcher.runAdbShell(selectedTargetsList, Commands.getDeviceIp(), printResults = true)
    }
}
