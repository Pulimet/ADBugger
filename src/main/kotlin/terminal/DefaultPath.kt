package terminal

import utils.PlatformX
import java.io.File

object DefaultPath {
    fun getPlatformToolsDefaultPath(): String {
        return if (PlatformX.isWindows) {
            "${System.getProperty("user.home")}\\AppData\\Local\\Android\\sdk\\platform-tools"
        } else {
            "~/Library/Android/sdk/platform-tools/"
        }
    }

    fun getEmulatorDefaultPath(): String {
        return if (PlatformX.isWindows) {
            "${System.getProperty("user.home")}\\AppData\\Local\\Android\\sdk\\emulator"
        } else {
            "~/Library/Android/sdk/emulator/"
        }
    }

    private fun expandHome(path: String) =
        if (path.startsWith("~")) System.getProperty("user.home") + path.substring(1) else path

    // The SDK root is the parent of the emulator directory
    fun getSdkRoot(emulatorPath: String): File {
        val dir = File(expandHome(emulatorPath)).absoluteFile
        return dir.parentFile ?: dir
    }

    fun getAvdManagerPath(emulatorPath: String): String {
        val root = getSdkRoot(emulatorPath)
        val candidates = listOf(File(root, "cmdline-tools/latest/bin"), File(root, "tools/bin"))
        return (candidates.firstOrNull { it.isDirectory } ?: candidates.first()).path + File.separator
    }

    // Installed images look like system-images/android-34/google_apis/arm64-v8a
    fun getInstalledSystemImages(emulatorPath: String): List<String> {
        fun File.subDirs() = listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        return File(getSdkRoot(emulatorPath), "system-images").subDirs().flatMap { api ->
            api.subDirs().flatMap { vendor ->
                vendor.subDirs().map { abi -> "system-images;${api.name};${vendor.name};${abi.name}" }
            }
        }
    }
}