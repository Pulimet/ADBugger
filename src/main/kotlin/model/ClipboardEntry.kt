package model

// A named piece of text (for example the login of one test user) kept in the shared buffer
data class ClipboardEntry(val label: String, val text: String)
