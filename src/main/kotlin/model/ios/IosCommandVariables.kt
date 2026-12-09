package model.ios

import utils.ShellQuote

/** Placeholders of the "iOS command" custom button: `${udid}` (each target) and `${bundle}` (the selected app). */
object IosCommandVariables {
    const val UDID = "\${udid}"
    const val BUNDLE = "\${bundle}"

    fun usesBundle(command: String) = BUNDLE in command

    /** Returns null when a value is unsafe for a shell command or the bundle id is needed but missing. */
    fun expand(command: String, udid: String, bundleId: String?): String? {
        if (!ShellQuote.isSafeSerial(udid)) return null
        if (usesBundle(command) && (bundleId == null || !IosBundleId.isValid(bundleId))) return null
        return command.replace(UDID, udid).replace(BUNDLE, bundleId.orEmpty())
    }
}
