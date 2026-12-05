package utils

import java.io.File

/** Where exported files go: the Desktop when it exists, otherwise the home directory. */
object ExportDir {
    fun resolve(home: File = File(System.getProperty("user.home"))): File {
        val desktop = File(home, "Desktop")
        return if (desktop.isDirectory) desktop else home
    }

    /** Returns [name] in [dir], or a numbered variant when it already exists. */
    fun uniqueFile(dir: File, name: String): File {
        var file = File(dir, name)
        if (!file.exists()) return file
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var i = 1
        while (file.exists()) file = File(dir, "${base}_${i++}$ext")
        return file
    }
}
