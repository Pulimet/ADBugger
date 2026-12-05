package store

import java.io.File
import kotlinx.coroutines.launch
import model.AppData
import model.AppDataState
import model.BugReport
import pref.preference
import store.AppStore.Companion.BACKUP_RETENTION_DAYS
import store.AppStore.Companion.PACKAGE_NONE

interface AppDataOps : StoreContext {
    // App data

    fun appDataPackage(): String? {
        val pkg = state.selectedPackage
        if (pkg == PACKAGE_NONE || pkg.isBlank()) {
            log("Select a package first")
            return null
        }
        return pkg
    }

    /** Lists the preference files and databases of the selected package (debuggable apps only). */
    fun loadAppData() {
        val pkg = appDataPackage() ?: return
        launch {
            val serial = terminal.resolveTargets(state.selectedTargetsList).firstOrNull()
            if (serial == null) {
                log("No device connected")
                return@launch
            }
            setState { copy(appData = AppDataState(serial = serial, packageName = pkg, loading = true)) }
            val prefs = terminal.listFiles(serial, AppData.dir(pkg, "shared_prefs"), pkg)
            val dbs = terminal.listFiles(serial, AppData.dir(pkg, "databases"), pkg)
            val error = if (prefs.isSuccess || dbs.isSuccess) null else prefs.lines.firstOrNull() ?: "Cannot read $pkg (is it debuggable?)"
            setState {
                copy(
                    appData = appData.copy(
                        prefsFiles = AppData.fileNames(prefs.lines, ".xml"),
                        databases = AppData.fileNames(dbs.lines).filter { !it.endsWith("-journal") },
                        loading = false,
                        error = error,
                    )
                )
            }
        }
    }

    fun openPrefsFile(name: String) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        launch {
            val result = terminal.readAppFile(data.serial, data.packageName, AppData.dir(data.packageName, "shared_prefs") + "/" + name)
            setState {
                copy(
                    appData = appData.copy(
                        openFile = name,
                        prefs = if (result.isSuccess) AppData.parsePrefs(result.output.joinToString("\n")) else emptyList(),
                        error = if (result.isSuccess) null else result.lines.firstOrNull() ?: "Cannot read $name",
                    )
                )
            }
        }
    }

    fun appDataFolder(serial: String, pkg: String) = utils.SafeFiles.privateDir(File(filesDir, "${BugReport.safeName(serial)}/$pkg"))

    fun pullDatabase(name: String) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        val dir = appDataFolder(data.serial, data.packageName)
        launch {
            // The write-ahead log holds the newest rows, so it is pulled next to the database
            val names = listOf(name, "$name-wal", "$name-shm")
            var pulled = 0
            for ((i, file) in names.withIndex()) {
                val remote = AppData.dir(data.packageName, "databases") + "/" + file
                val result = terminal.pullFile(data.serial, remote, File(dir, file).absolutePath, data.packageName)
                if (result.isSuccess) pulled++ else if (i == 0) {
                    log("Cannot pull $name: ${result.lines.firstOrNull().orEmpty()}")
                    return@launch
                }
            }
            log("Pulled $name ($pulled file${if (pulled == 1) "" else "s"}) to ${dir.absolutePath}")
        }
    }

    fun backupAppData() {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        val dir = utils.SafeFiles.privateDir(File(appDataFolder(data.serial, data.packageName), "backups")).also { utils.SafeFiles.purgeOlderThan(it, BACKUP_RETENTION_DAYS) }
        val file = File(dir, "${data.packageName}_${java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))}.tar")
        launch {
            val result = terminal.backupApp(data.serial, data.packageName, file.absolutePath)
            if (result.isSuccess && file.length() > 0) {
                log("Backed up ${data.packageName} to ${file.absolutePath}")
            } else {
                file.delete()
                log("Cannot back up ${data.packageName}: ${result.lines.firstOrNull() ?: "no data (is it debuggable?)"}")
            }
        }
    }

    fun restoreAppData(archive: File) {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        if (!archive.isFile) {
            log("Not a file: ${archive.name}")
            return
        }
        launch {
            val result = terminal.restoreApp(data.serial, data.packageName, archive.absolutePath)
            log(if (result.isSuccess) "Restored ${data.packageName} from ${archive.name}" else "Cannot restore: ${result.lines.firstOrNull().orEmpty()}")
            loadAppData()
        }
    }

    fun openAppDataFolder() {
        val data = state.appData.takeIf { it.serial.isNotEmpty() } ?: return
        folderOpener(appDataFolder(data.serial, data.packageName))
    }
}
