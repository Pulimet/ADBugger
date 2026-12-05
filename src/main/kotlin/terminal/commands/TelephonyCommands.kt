package terminal.commands

/** Telephony helpers. Texts are single-quoted for the device shell, numbers are restricted to dial characters. */
object TelephonyCommands {
    const val SMS_PROVIDER = "com.android.providers.telephony"
    const val CONTACTS_PROVIDER = "com.android.providers.contacts"
    const val END_CALL = "input keyevent KEYCODE_ENDCALL"

    private val numberPattern = Regex("^\\+?[0-9][0-9 ()-]{2,19}$")

    /** Returns the number without separators, or null when it is not a plausible phone number. */
    fun normalizeNumber(input: String): String? {
        val trimmed = input.trim()
        if (!numberPattern.matches(trimmed)) return null
        return trimmed.filter { it.isDigit() || it == '+' }
    }

    fun call(number: String) = "am start -a android.intent.action.CALL -d tel:$number"

    fun addContact(name: String, number: String) =
        "am start -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact" +
            " -e name ${FileCommands.quote(name)} -e phone $number"

    /** Opens the default messaging app with the draft filled in; the user still taps send. */
    fun composeSms(number: String, body: String) =
        "am start -a android.intent.action.SENDTO -d sms:$number --es sms_body ${FileCommands.quote(body)} --ez exit_on_sent true"

    fun clearMessages() = PmCommands.getClearDataCommand(SMS_PROVIDER)
    fun clearContacts() = PmCommands.getClearDataCommand(CONTACTS_PROVIDER)
}
