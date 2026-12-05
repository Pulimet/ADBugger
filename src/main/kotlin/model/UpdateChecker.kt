package model

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class UpdateInfo(val version: String, val url: String)

object UpdateChecker {
    const val RELEASES_PAGE = "https://github.com/Pulimet/ADBugger/releases/latest"
    const val BREW_COMMAND = "brew upgrade --cask Pulimet/tap/adbugger"
    private const val LATEST_API = "https://api.github.com/repos/Pulimet/ADBugger/releases/latest"

    private val client: HttpClient by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build() }

    /** Only release pages of this project on github.com are ever opened in the browser. */
    fun isTrustedReleaseUrl(url: String): Boolean = runCatching {
        val uri = URI.create(url)
        uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null && uri.port == -1 &&
            uri.path.startsWith("/Pulimet/ADBugger/releases")
    }.getOrDefault(false)

    /** Returns the newer release, or null when up to date, offline, or the response is unusable. */
    fun check(currentVersion: String, fetch: (String) -> Pair<Int, String> = ::httpGet): UpdateInfo? = runCatching {
        val (status, body) = fetch(LATEST_API)
        if (status == 200) parse(body, currentVersion) else null
    }.getOrNull()

    private fun httpGet(url: String): Pair<Int, String> {
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("Accept", "application/vnd.github+json")
            .timeout(Duration.ofSeconds(10))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        return response.statusCode() to response.body()
    }

    fun parse(json: String, currentVersion: String): UpdateInfo? {
        if (Regex("\"prerelease\"\\s*:\\s*true").containsMatchIn(json)) return null
        val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1) ?: return null
        val latest = tag.removePrefix("v")
        if (!isNewer(latest, currentVersion)) return null
        val url = Regex("\"html_url\"\\s*:\\s*\"(https://github\\.com/[^\"]*/releases/tag/[^\"]+)\"")
            .find(json)?.groupValues?.get(1) ?.takeIf(::isTrustedReleaseUrl) ?: RELEASES_PAGE
        return UpdateInfo(latest, url)
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = numbers(candidate) ?: return false
        val b = numbers(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }

    private fun numbers(version: String): List<Int>? =
        version.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }
}
