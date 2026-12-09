package terminal.ios

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import utils.ShellQuote

/** Pure builders for `xcrun devicectl` commands (real iOS devices). */
object DevicectlCommands {
    // "-" makes devicectl print the JSON to stdout instead of a file
    fun listDevices() = "xcrun devicectl list devices -j -"

    fun deviceDetails(udid: String) = "xcrun devicectl device info details --device ${ShellQuote.single(udid)} -j -"

    fun reboot(udid: String) = "xcrun devicectl device reboot --device ${ShellQuote.single(udid)}"

    private fun dev(udid: String) = ShellQuote.single(udid)

    fun listApps(udid: String, includeAll: Boolean) =
        "xcrun devicectl device info apps --device ${dev(udid)}${if (includeAll) " --include-all-apps" else ""} -j -"

    fun processes(udid: String) = "xcrun devicectl device info processes --device ${dev(udid)} -j -"

    fun launch(udid: String, bundleId: String, args: List<String> = emptyList(), env: Map<String, String> = emptyMap()): String {
        val envJson = if (env.isEmpty()) "" else {
            " --environment-variables " + ShellQuote.single(JsonObject(env.mapValues { JsonPrimitive(it.value) }).toString())
        }
        return "xcrun devicectl device process launch --device ${dev(udid)} --terminate-existing$envJson " +
            ShellQuote.single(bundleId) + args.joinToString("") { " " + ShellQuote.single(it) }
    }

    fun terminate(udid: String, pid: Int) = "xcrun devicectl device process terminate --device ${dev(udid)} --pid $pid"

    fun uninstall(udid: String, bundleId: String) =
        "xcrun devicectl device uninstall app --device ${dev(udid)} ${ShellQuote.single(bundleId)}"

    fun install(udid: String, path: String) = "xcrun devicectl device install app --device ${dev(udid)} ${ShellQuote.single(path)}"

    fun openUrl(udid: String, url: String) = "xcrun devicectl device process openURL --device ${dev(udid)} ${ShellQuote.single(url)}"

    fun listFiles(udid: String, bundleId: String) =
        "xcrun devicectl device info files --device ${dev(udid)} --domain-type appDataContainer " +
            "--domain-identifier ${ShellQuote.single(bundleId)} -j -"

    /** Copies one file or folder out of the app data container. Development-signed apps only. */
    fun copyFrom(udid: String, bundleId: String, source: String, destination: String) =
        "xcrun devicectl device copy from --device ${dev(udid)} --domain-type appDataContainer " +
            "--domain-identifier ${ShellQuote.single(bundleId)} --source ${ShellQuote.single(source)} " +
            "--destination ${ShellQuote.single(destination)}"

    fun screenshot(udid: String, file: String) =
        "xcrun devicectl device capture screenshot --device ${dev(udid)} --destination ${ShellQuote.single(file)}"

    /** The text goes through a temporary file because devicectl copies files to the pasteboard. */
    fun pasteboardCopy(udid: String, text: String) =
        "f=\$(mktemp) && printf %s ${ShellQuote.single(text)} > \"\$f\" && " +
            "xcrun devicectl device pasteboard copy --device ${dev(udid)} --type public.utf8-plain-text --file \"\$f\"; " +
            "rc=\$?; rm -f \"\$f\"; exit \$rc"

    fun pasteboardPaste(udid: String) = "xcrun devicectl device pasteboard paste --device ${dev(udid)} --quiet"

    /** Gathers a sysdiagnose into [destination]. It takes several minutes. */
    fun sysdiagnose(udid: String, destination: String) =
        "xcrun devicectl device sysdiagnose --device ${dev(udid)} --destination ${ShellQuote.single(destination)}"
}
