package terminal.commands

/** Device shell scripts for the file explorer. With [runAs] set, they run inside that debuggable app's sandbox. */
object FileCommands {
    const val TEMP_DIR = "/data/local/tmp"

    /** Single quotes for the device shell. */
    fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"

    private fun prefix(runAs: String?) = if (runAs.isNullOrBlank()) "" else "run-as $runAs "

    // The trailing slash makes ls follow a symlink to a folder
    fun list(path: String, runAs: String?) = "${prefix(runAs)}ls -la ${quote(path.trimEnd('/') + "/")}"

    fun delete(path: String, runAs: String?) = "${prefix(runAs)}rm -rf ${quote(path)}"

    fun makeDirectory(path: String, runAs: String?) = "${prefix(runAs)}mkdir -p ${quote(path)}"

    /** Copies an app file to a place the shell user can pull from. */
    fun copyOut(path: String, temp: String, runAs: String) = "run-as $runAs cat ${quote(path)} > ${quote(temp)}"

    /** Copies a pushed file from [temp] into the app sandbox. */
    fun copyIn(temp: String, path: String, runAs: String) = "cat ${quote(temp)} | run-as $runAs sh -c ${quote("cat > " + quote(path))}"

    fun removeTemp(temp: String) = "rm -f ${quote(temp)}"

    fun tempName(name: String, stamp: Long) = "$TEMP_DIR/adbugger_${stamp}_${name.filter { it.isLetterOrDigit() || it == '.' }}"
}
