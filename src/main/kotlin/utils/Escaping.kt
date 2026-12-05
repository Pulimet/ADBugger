package utils

object Escaping {
    fun escapeForAdbShellInputText(text: String): String {
        return text
            .replace("\\", "\\\\\\\\")
            .replace("\"", "\\\\\\\"")
            .replace("`", "\\\\\\`")
            .replace("$", "\\\\\\$")
            .replace("'", "\\'")
            .replace("&", "\\&")
            .replace("*", "\\*")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace("<", "\\<")
            .replace(">", "\\>")
            .replace(";", "\\;")
            .replace("|", "\\|")
            .replace("~", "\\~")
            .replace("¬", "\\¬")
            .replace("{", "\\{")
            .replace("^", "\\^")
            .replace("!", "\\!")
            .replace("#", "\\#")
            .replace("?", "\\?")
            .replace("[", "\\[")
            .replace("]", "\\]")
            .replace("}", "\\}")
            .replace(" ", "%s")
    }

    /** Escaped text wrapped for the host shell, shared by live typing and macro recording. */
    fun inputTextArgument(text: String) = "\"${escapeForAdbShellInputText(text)}\""

    /** `input text` can only type ASCII; other characters are dropped or garbled by the device. */
    fun hasUntypeableCharacters(text: String) = text.any { it.code > 126 || (it.code < 32 && it != '\t') }
}
