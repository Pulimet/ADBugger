package store

import java.io.File
import kotlinx.coroutines.launch
import model.DeepLink
import model.ios.IosApp
import model.ios.IosAppFiles
import model.ios.IosAppParser
import model.ios.IosBundleId
import model.ios.IosInstallCheck
import model.ios.IosLaunchSpec
import model.ios.IosPrivacyParser
import model.ios.IosTarget
import pref.DeepLinkStore
import terminal.ios.DevicectlCommands
import terminal.ios.IosTerminal
import terminal.ios.SimctlCommands

/** iOS apps: list, launch, stop, install, deep links, app data and simulator permissions. */
interface IosAppOps : IosSimulatorOps {
    val iosDeepLinkStore: DeepLinkStore
    var iosFavoriteAppsPref: List<String>
    var iosSelectedAppPref: String

    fun loadIosAppPrefs() =
        updateIos { copy(favoriteApps = iosFavoriteAppsPref, selectedApp = iosSelectedAppPref, savedDeepLinks = iosDeepLinkStore.loadAll()) }

    private fun failure(title: String, output: List<String>) =
        log("$title failed: ${output.lastOrNull { it.isNotBlank() }.orEmpty()}")

    private val selectedIosApp: IosApp? get() = state.ios.apps.firstOrNull { it.bundleId == state.ios.selectedApp }

    /** The one target that app lists and app data come from. */
    private fun appTargetOrLog(): IosTarget? = infoIosTarget.also { if (it == null) log("Connect or boot an iOS target first") }

    private fun selectedBundleOrLog(): String? =
        state.ios.selectedApp.takeIf { IosBundleId.isValid(it) }.also { if (it == null) log("Select an app first") }

    fun refreshIosApps() {
        val terminal = iosTerminal ?: return
        val target = infoIosTarget ?: return
        if (state.ios.isLoadingApps) return
        updateIos { copy(isLoadingApps = true) }
        launch {
            val result = if (target.isSimulator) {
                terminal.run(SimctlCommands.listApps(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS)
            } else {
                terminal.run(DevicectlCommands.listApps(target.udid, includeAll = true), IosTerminal.LIST_TIMEOUT_SECONDS)
            }
            if (!result.isSuccess) log("Could not list apps on ${target.name}")
            val apps = when {
                !result.isSuccess -> state.ios.apps
                target.isSimulator -> IosAppParser.parseSimulatorApps(result.output)
                else -> IosAppParser.parseDeviceApps(result.output)
            }
            updateIos { copy(apps = apps, isLoadingApps = false) }
        }
    }

    fun selectIosApp(bundleId: String) {
        val value = if (state.ios.selectedApp == bundleId) "" else bundleId
        updateIos { copy(selectedApp = value, appFiles = emptyList(), appFilesNote = "", openFileName = "", openFileContent = "") }
        iosSelectedAppPref = value
    }

    fun toggleIosFavorite(bundleId: String) {
        val list = if (bundleId in state.ios.favoriteApps) state.ios.favoriteApps - bundleId else state.ios.favoriteApps + bundleId
        updateIos { copy(favoriteApps = list) }
        iosFavoriteAppsPref = list
    }

    /** Runs [action] for every target the app is meant for, one after another. */
    private fun forEachAppTarget(title: String, action: suspend (IosTerminal, IosTarget) -> Unit) {
        val terminal = iosTerminal ?: return
        val targets = resolveIosTargets()
        if (targets.isEmpty()) {
            log("Connect or boot an iOS target first")
            return
        }
        if (state.ios.isAppBusy) return
        updateIos { copy(isAppBusy = true) }
        launch {
            try {
                targets.forEach { action(terminal, it) }
            } catch (e: java.io.IOException) {
                log("$title failed: ${e.message}")
            } finally {
                updateIos { copy(isAppBusy = false) }
            }
        }
    }

    private suspend fun runLogged(terminal: IosTerminal, title: String, command: String): Boolean {
        val result = terminal.run(command, IosTerminal.ACTION_TIMEOUT_SECONDS)
        if (!result.isSuccess) failure(title, result.output)
        return result.isSuccess
    }

    private suspend fun stopApp(terminal: IosTerminal, target: IosTarget, bundleId: String, app: IosApp?): Boolean {
        if (target.isSimulator) {
            // A stopped app makes terminate fail, which is fine
            terminal.run(SimctlCommands.terminate(target.udid, bundleId), IosTerminal.ACTION_TIMEOUT_SECONDS)
            return true
        }
        val processes = terminal.run(DevicectlCommands.processes(target.udid), IosTerminal.LIST_TIMEOUT_SECONDS)
        val pid = app?.let { IosAppParser.pidOf(it, IosAppParser.parseProcesses(processes.output)) } ?: return true
        return runLogged(terminal, "Stop", DevicectlCommands.terminate(target.udid, pid))
    }

    private fun launchCommand(target: IosTarget, bundleId: String, args: List<String>, env: Map<String, String>) =
        if (target.isSimulator) SimctlCommands.launch(target.udid, bundleId, args, env)
        else DevicectlCommands.launch(target.udid, bundleId, args, env)

    fun launchIosApp(argsText: String = "", envText: String = "") {
        val bundle = selectedBundleOrLog() ?: return
        val spec = IosLaunchSpec.parse(argsText, envText)
        if (spec.error != null) {
            log(spec.error)
            return
        }
        forEachAppTarget("Launch") { terminal, target ->
            runLogged(terminal, "Launch", launchCommand(target, bundle, spec.args, spec.env))
        }
    }

    fun stopIosApp() {
        val bundle = selectedBundleOrLog() ?: return
        forEachAppTarget("Stop") { terminal, target -> stopApp(terminal, target, bundle, selectedIosApp) }
    }

    fun restartIosApp() {
        val bundle = selectedBundleOrLog() ?: return
        forEachAppTarget("Restart") { terminal, target ->
            if (stopApp(terminal, target, bundle, selectedIosApp)) {
                runLogged(terminal, "Restart", launchCommand(target, bundle, emptyList(), emptyMap()))
            }
        }
    }

    fun uninstallIosApp() {
        val bundle = selectedBundleOrLog() ?: return
        forEachAppTarget("Uninstall") { terminal, target ->
            val command = if (target.isSimulator) SimctlCommands.uninstall(target.udid, bundle) else DevicectlCommands.uninstall(target.udid, bundle)
            runLogged(terminal, "Uninstall", command)
        }
        updateIos { copy(selectedApp = "") }
        iosSelectedAppPref = ""
        refreshAppsLater()
    }

    private fun refreshAppsLater() = launch {
        // forEachAppTarget finishes first because it holds the busy flag
        while (state.ios.isAppBusy) kotlinx.coroutines.delay(100)
        refreshIosApps()
    }

    /** Stops every user app on the selected targets, except the favorites. */
    fun stopAllIosUserApps() {
        val keep = state.ios.favoriteApps.toSet()
        val apps = state.ios.apps.filter { !it.isSystem && it.bundleId !in keep }
        forEachAppTarget("Stop all") { terminal, target ->
            apps.forEach { stopApp(terminal, target, it.bundleId, it) }
        }
    }

    /** Simulator only: wipes Documents, Library and tmp of the app after stopping it. */
    fun clearIosAppData() {
        val bundle = selectedBundleOrLog() ?: return
        val container = selectedIosApp?.dataContainer.orEmpty()
        if (!container.contains("/CoreSimulator/Devices/")) {
            log("Clear data works on simulators only")
            return
        }
        forEachAppTarget("Clear data") { terminal, target ->
            if (!target.isSimulator) return@forEachAppTarget
            stopApp(terminal, target, bundle, selectedIosApp)
            val paths = listOf("Documents", "Library", "tmp").joinToString(" ") { utils.ShellQuote.single("$container/$it") }
            runLogged(terminal, "Clear data", "find $paths -mindepth 1 -delete")
        }
    }

    // Install

    fun installIosApp(path: String) {
        val terminal = iosTerminal ?: return
        val targets = resolveIosTargets()
        if (targets.isEmpty()) {
            log("Connect or boot an iOS target first")
            return
        }
        if (state.ios.isAppBusy) return
        updateIos { copy(isAppBusy = true) }
        launch {
            try {
                for (target in targets) {
                    val platforms = if (target.isSimulator && path.trimEnd('/').endsWith(".app")) {
                        val result = terminal.run(SimctlCommands.supportedPlatforms(path.trimEnd('/')), IosTerminal.TOOL_TIMEOUT_SECONDS)
                        IosInstallCheck.platforms(result.output)
                    } else {
                        emptyList()
                    }
                    val error = IosInstallCheck.validate(path, target.isSimulator, platforms)
                    if (error != null) {
                        log("${target.name}: $error")
                        continue
                    }
                    val command = if (target.isSimulator) SimctlCommands.install(target.udid, path) else DevicectlCommands.install(target.udid, path)
                    if (runLogged(terminal, "Install on ${target.name}", command)) log("Installed on ${target.name}")
                }
            } finally {
                updateIos { copy(isAppBusy = false) }
                refreshIosApps()
            }
        }
    }

    // Deep links

    fun openIosDeepLink(url: String) {
        val link = url.trim()
        if (link.isEmpty()) {
            log("Please enter deep link url")
            return
        }
        forEachAppTarget("Open link") { terminal, target ->
            runLogged(terminal, "Open link", if (target.isSimulator) SimctlCommands.openUrl(target.udid, link) else DevicectlCommands.openUrl(target.udid, link))
        }
    }

    fun saveIosDeepLink(link: DeepLink, replacedTitle: String? = null): Boolean {
        val trimmed = DeepLink(link.title.trim(), link.url.trim())
        if (trimmed.title.isEmpty() || trimmed.url.isEmpty() || !iosDeepLinkStore.save(trimmed)) {
            log("Deep link needs a title and a url that fit")
            return false
        }
        if (replacedTitle != null && replacedTitle != trimmed.title) iosDeepLinkStore.delete(replacedTitle)
        updateIos { copy(savedDeepLinks = iosDeepLinkStore.loadAll()) }
        return true
    }

    fun deleteIosDeepLink(title: String) {
        iosDeepLinkStore.delete(title)
        updateIos { copy(savedDeepLinks = iosDeepLinkStore.loadAll()) }
    }

    // Permissions (simulator)

    fun loadIosPrivacyServices() {
        val terminal = iosTerminal ?: return
        launch {
            val result = terminal.run(SimctlCommands.PRIVACY_HELP, IosTerminal.TOOL_TIMEOUT_SECONDS)
            updateIos { copy(privacyServices = IosPrivacyParser.parseServices(result.output)) }
        }
    }

    /** [action] is grant, revoke or reset. */
    fun iosPrivacy(action: String, service: String, bundleId: String?) {
        if (action !in setOf("grant", "revoke", "reset") || !SimctlCommands.isValidId(service)) return
        if (bundleId != null && !IosBundleId.isValid(bundleId)) {
            log("Invalid bundle id")
            return
        }
        if (action != "reset" && bundleId == null) {
            log("Select an app first")
            return
        }
        val sims = resolveIosTargets().filter { it.isSimulator }
        if (sims.isEmpty()) {
            log("Permissions can be changed on simulators only")
            return
        }
        launch {
            sims.forEach { runLogged(iosTerminal ?: return@launch, "Permission $action", SimctlCommands.privacy(it.udid, action, service, bundleId)) }
        }
    }

    // App data

    private fun dataDir(target: IosTarget, bundle: String) =
        utils.SafeFiles.privateDir(File(filesDir, "ios/${model.BugReport.safeName(target.udid)}/$bundle"))

    fun loadIosAppData() {
        val terminal = iosTerminal ?: return
        val target = appTargetOrLog() ?: return
        val bundle = selectedBundleOrLog() ?: return
        launch {
            if (target.isSimulator) {
                val container = selectedIosApp?.dataContainer.orEmpty().ifEmpty {
                    terminal.run(SimctlCommands.dataContainer(target.udid, bundle), IosTerminal.TOOL_TIMEOUT_SECONDS).output.firstOrNull().orEmpty().trim()
                }
                val result = if (container.isEmpty()) null else terminal.run(SimctlCommands.listDataFiles(container), IosTerminal.LIST_TIMEOUT_SECONDS)
                val files = IosAppFiles.interesting(result?.output.orEmpty().filter { it.isNotBlank() })
                updateIos { copy(appFiles = files, appFilesNote = if (result?.isSuccess == true) "" else "Could not read the data container", openFileName = "", openFileContent = "") }
            } else {
                val result = terminal.run(DevicectlCommands.listFiles(target.udid, bundle), IosTerminal.LIST_TIMEOUT_SECONDS)
                val files = if (result.isSuccess) IosAppFiles.interesting(IosAppFiles.devicePaths(result.output)) else emptyList()
                val note = if (result.isSuccess) "" else "Only development-signed apps expose their data on a real device"
                updateIos { copy(appFiles = files, appFilesNote = note, openFileName = "", openFileContent = "") }
            }
        }
    }

    fun openIosAppFile(entry: IosAppFiles.Entry) {
        val terminal = iosTerminal ?: return
        val container = selectedIosApp?.dataContainer.orEmpty()
        if (container.isEmpty() || entry.kind != IosAppFiles.Kind.PREFERENCE || ".." in entry.path.split('/')) return
        launch {
            val result = terminal.run(SimctlCommands.plistToJson("$container/${entry.path}"), IosTerminal.TOOL_TIMEOUT_SECONDS)
            updateIos { copy(openFileName = entry.name, openFileContent = result.output.joinToString("\n")) }
        }
    }

    /** Copies the whole data container (simulator) or the Documents folder (real device) to the local files folder. */
    fun pullIosAppData() {
        val target = appTargetOrLog() ?: return
        val bundle = selectedBundleOrLog() ?: return
        val dir = dataDir(target, bundle)
        forEachAppTarget("Pull") { terminal, t ->
            if (t.udid != target.udid) return@forEachAppTarget
            if (t.isSimulator) {
                val container = selectedIosApp?.dataContainer.orEmpty()
                if (container.isEmpty()) return@forEachAppTarget
                runCatching { File(container).copyRecursively(dir, overwrite = true) }
                    .onFailure { log("Pull failed: ${it.message}") }
            } else {
                // devicectl copies the contents of a folder, so the folder name is added to match the simulator layout
                val documents = File(dir, "Documents").also { it.mkdirs() }
                runLogged(terminal, "Pull", DevicectlCommands.copyFrom(t.udid, bundle, "Documents", documents.absolutePath))
            }
            log("Pulled app data to ${dir.absolutePath}")
            folderOpener(dir)
        }
    }

    /** Simulator only: a tar.gz of the data container. */
    fun backupIosAppData() {
        val target = appTargetOrLog() ?: return
        val bundle = selectedBundleOrLog() ?: return
        val container = selectedIosApp?.dataContainer.orEmpty()
        if (!target.isSimulator || container.isEmpty()) {
            log("Backup works on simulators only")
            return
        }
        val file = File(dataDir(target, bundle), "backup_${System.currentTimeMillis()}.tar.gz")
        forEachAppTarget("Backup") { terminal, _ ->
            if (runLogged(terminal, "Backup", "tar -czf ${utils.ShellQuote.single(file.absolutePath)} -C ${utils.ShellQuote.single(container)} .")) {
                log("Backup saved to ${file.absolutePath}")
            }
        }
    }

    /** Simulator only: stops the app, then unpacks [backup] over its data container. */
    fun restoreIosAppData(backup: File) {
        val bundle = selectedBundleOrLog() ?: return
        val container = selectedIosApp?.dataContainer.orEmpty()
        if (!container.contains("/CoreSimulator/Devices/") || !backup.isFile) {
            log("Restore works on simulators with a backup file only")
            return
        }
        forEachAppTarget("Restore") { terminal, target ->
            if (!target.isSimulator) return@forEachAppTarget
            stopApp(terminal, target, bundle, selectedIosApp)
            runLogged(terminal, "Restore", "tar -xzf ${utils.ShellQuote.single(backup.absolutePath)} -C ${utils.ShellQuote.single(container)}")
        }
    }
}
