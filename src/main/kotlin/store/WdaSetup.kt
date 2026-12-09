package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import model.ios.IosState
import model.ios.IosTarget
import model.ios.WdaConfig
import model.ios.WdaDefaults
import model.ios.WdaParsers
import terminal.ios.IosTerminal
import terminal.ios.WdaCommands
import java.io.File
import java.time.Instant

object WdaSetup {
    fun defaultRoot() = File(System.getProperty("user.home"), ".adbugger/wda").absolutePath

    /** The checkout of WebDriverAgent: the configured folder, or the pinned tag in the ADBugger folder. */
    fun projectDir(config: WdaConfig, root: String = defaultRoot()) = config.path.ifEmpty { "$root/${config.tag}/WebDriverAgent" }
}

/** Gets WebDriverAgent onto a device: clone, signed build, signing expiry and the device checklist. */
class WdaBuilder(
    private val terminal: IosTerminal,
    private val scope: CoroutineScope,
    private val config: () -> WdaConfig,
    private val update: (IosState.() -> IosState) -> Unit,
    private val log: (String) -> Unit,
    private val root: String = WdaSetup.defaultRoot(),
    private val exists: (String) -> Boolean = { File(it).exists() },
    private val now: () -> Instant = { Instant.now() },
) {
    fun loadIdentities() {
        scope.launch {
            val result = terminal.run(WdaCommands.LIST_IDENTITIES, IosTerminal.TOOL_TIMEOUT_SECONDS)
            update { copy(wdaIdentities = WdaParsers.signingIdentities(result.output)) }
        }
    }

    fun checkDevice(target: IosTarget) {
        scope.launch {
            val developerMode = if (target.isSimulator) Status.OK
            else WdaParsers.developerMode(terminal.deviceDetails(target.udid).output)
            update { copy(wdaDeveloperMode = developerMode) }
            readExpiry(target)
        }
    }

    private suspend fun readExpiry(target: IosTarget) {
        if (target.isSimulator) return update { copy(wdaSigning = "") }
        val cfg = config()
        val file = WdaCommands.profilePath(WdaCommands.derivedData(root, cfg.tag, cfg.teamId))
        val expiry = if (exists(file)) WdaParsers.profileExpiry(terminal.run(WdaCommands.readProfile(file), IosTerminal.TOOL_TIMEOUT_SECONDS).output) else null
        update { copy(wdaSigning = if (exists(file)) WdaParsers.expiryMessage(expiry, now()) else "Not built for this team yet") }
    }

    /** Builds WebDriverAgent for [target], cloning it first when needed, and streams the build output. */
    fun build(target: IosTarget) {
        val cfg = config()
        if (!target.isSimulator && (cfg.teamId.isBlank() || cfg.bundlePrefix.isBlank())) {
            return log("Enter a Team ID and a bundle id prefix before building WebDriverAgent for a real device")
        }
        update { copy(isWdaBuilding = true, wdaBuildLog = emptyList()) }
        scope.launch {
            try {
                val project = WdaSetup.projectDir(cfg, root)
                if (!exists(project)) {
                    emit("Cloning WebDriverAgent ${cfg.tag}")
                    val code = terminal.stream(WdaCommands.clone(WdaDefaults.REPO, cfg.tag, project), ::emit)
                    if (code != 0) return@launch emit("Clone failed (code $code). Is git installed and the network reachable?")
                }
                val derived = WdaCommands.derivedData(root, cfg.tag, if (target.isSimulator) "" else cfg.teamId)
                val code = terminal.stream(
                    WdaCommands.build(project, target.udid, derived, target.isSimulator, cfg.teamId, cfg.bundlePrefix), ::emit,
                )
                emit(if (code == 0) "Build succeeded" else "Build failed (code $code). Unlock the device and enable Developer Mode")
                if (code == 0) readExpiry(target)
            } finally {
                update { copy(isWdaBuilding = false) }
            }
        }
    }

    private fun emit(line: String) {
        if (line.isBlank()) return
        update { copy(wdaBuildLog = (wdaBuildLog + line).takeLast(MAX_LOG_LINES)) }
    }

    private companion object {
        const val MAX_LOG_LINES = 500
    }
}
