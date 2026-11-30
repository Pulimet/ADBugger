package model

data class DeepLink(val title: String, val url: String) {
    fun matches(query: String): Boolean =
        query.isBlank() || title.contains(query.trim(), ignoreCase = true) || url.contains(query.trim(), ignoreCase = true)
}
