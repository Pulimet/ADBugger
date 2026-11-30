package model

/** A message for the tray icon. [id] changes for every notice so the same text can be shown twice. */
data class TrayNotice(val id: Int, val title: String, val message: String, val isError: Boolean)
