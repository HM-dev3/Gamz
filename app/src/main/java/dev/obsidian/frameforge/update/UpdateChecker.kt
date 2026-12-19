package dev.obsidian.frameforge.update

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val tag: String,
    val releaseUrl: String,
    val apkUrl: String,
    val changelog: List<String>,
    val prerelease: Boolean
)

object UpdateChecker {

    const val VERSION_JSON_URL = "https://raw.githubusercontent.com/HM-dev3/Gamz/main/version.json"
    const val RELEASES_API_URL = "https://api.github.com/repos/HM-dev3/Gamz/releases?per_page=5"
    private const val USER_AGENT = "GameZ-Android"
    private const val TAG = "GameZUpdate"
    private const val TIMEOUT_MS = 6000
    private val VERSION_PATTERN = Regex("""(\d+\.\d+(?:\.\d+)?(?:-[0-9A-Za-z.-]+)?)""")

    fun fetchLatest(): UpdateInfo? {
        val primaryBody = fetchText(
            VERSION_JSON_URL,
            mapOf("Accept" to "application/json", "User-Agent" to USER_AGENT)
        )
        if (primaryBody != null) {
            val parsed = parseVersionJson(primaryBody)
            if (parsed != null) {
                return parsed
            }
        }
        val fallbackBody = fetchText(
            RELEASES_API_URL,
            mapOf("Accept" to "application/vnd.github+json", "User-Agent" to USER_AGENT)
        )
        if (fallbackBody != null) {
            return parseReleasesJson(fallbackBody)
        }
        return null
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean =
        compareVersions(remoteVersion, currentVersion) > 0

    fun isNewer(remote: UpdateInfo, currentVersion: String, currentVersionCode: Int): Boolean {
        val versionOrder = compareVersions(remote.versionName, currentVersion)
        if (versionOrder != 0) {
            return versionOrder > 0
        }
        return remote.versionCode > 0 && currentVersionCode > 0 && remote.versionCode > currentVersionCode
    }

    fun compareVersions(a: String, b: String): Int {
        val first = parseSemver(a)
        val second = parseSemver(b)
        for (index in 0..2) {
            val result = first.core[index].compareTo(second.core[index])
            if (result != 0) {
                return result
            }
        }
        val preFirst = first.prerelease
        val preSecond = second.prerelease
        if (preFirst.isEmpty() && preSecond.isEmpty()) {
            return 0
        }
        if (preFirst.isEmpty()) {
            return 1
        }
        if (preSecond.isEmpty()) {
            return -1
        }
        val shared = minOf(preFirst.size, preSecond.size)
        for (index in 0 until shared) {
            val left = preFirst[index]
            val right = preSecond[index]
            val leftNumber = left.toIntOrNull()
            val rightNumber = right.toIntOrNull()
            val result = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (result != 0) {
                return result
            }
        }
        return preFirst.size.compareTo(preSecond.size)
    }

    fun parseVersionJson(body: String): UpdateInfo? = runCatching {
        val root = JSONObject(body)
        val versionName = normalizeVersion(root.optString("versionName"))
        if (versionName.isBlank()) {
            return@runCatching null
        }
        val changelog = mutableListOf<String>()
        val entries = root.optJSONArray("changelog")
        if (entries != null) {
            for (index in 0 until entries.length()) {
                val line = entries.optString(index).trim()
                if (line.isNotEmpty()) {
                    changelog.add(line)
                }
            }
        }
        UpdateInfo(
            versionName = versionName,
            versionCode = root.optInt("versionCode", 0),
            tag = root.optString("tag").trim().ifBlank { "v$versionName" },
            releaseUrl = root.optString("releaseUrl").trim(),
            apkUrl = root.optString("apkUrl").trim(),
            changelog = changelog,
            prerelease = root.optBoolean("prerelease", versionName.contains('-'))
        )
    }.getOrNull()

    fun parseReleasesJson(body: String): UpdateInfo? = runCatching {
        val releases = JSONArray(body)
        var best: UpdateInfo? = null
        for (index in 0 until releases.length()) {
            val release = releases.optJSONObject(index) ?: continue
            if (release.optBoolean("draft", false)) {
                continue
            }
            val tag = release.optString("tag_name").trim()
            val title = release.optString("name").trim()
            val versionName = extractVersion(tag).ifBlank { extractVersion(title) }
            if (versionName.isBlank()) {
                continue
            }
            var apkUrl = ""
            val assets = release.optJSONArray("assets")
            if (assets != null) {
                for (assetIndex in 0 until assets.length()) {
                    val asset = assets.optJSONObject(assetIndex) ?: continue
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url").trim()
                        if (apkUrl.isNotBlank()) {
                            break
                        }
                    }
                }
            }
            val changelog = mutableListOf<String>()
            release.optString("body").lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("<!--") }
                .map { it.removePrefix("- ").removePrefix("* ").trim() }
                .filter {
                    it.isNotEmpty() &&
                        !it.lowercase().startsWith("sha-256") &&
                        !it.lowercase().startsWith("sha256")
                }
                .take(3)
                .forEach { changelog.add(it) }
            val candidate = UpdateInfo(
                versionName = versionName,
                versionCode = 0,
                tag = tag.ifBlank { "v$versionName" },
                releaseUrl = release.optString("html_url").trim(),
                apkUrl = apkUrl,
                changelog = changelog,
                prerelease = release.optBoolean("prerelease", versionName.contains('-'))
            )
            val currentBest = best
            if (currentBest == null || compareVersions(candidate.versionName, currentBest.versionName) > 0) {
                best = candidate
            }
        }
        best
    }.getOrNull()

    private fun extractVersion(raw: String): String {
        val match = VERSION_PATTERN.find(raw) ?: return ""
        return normalizeVersion(match.groupValues[1])
    }

    private fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").trim()

    private fun fetchText(url: String, headers: Map<String, String>): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            if (connection.responseCode !in 200..299) {
                return null
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (error: Exception) {
            Log.d(TAG, "update fetch failed url=$url error=${error.javaClass.simpleName}")
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private data class Semver(val core: List<Int>, val prerelease: List<String>)

    private fun parseSemver(raw: String): Semver {
        val cleaned = raw.trim().trimStart('v', 'V').substringBefore('+')
        val main = cleaned.substringBefore('-')
        val prerelease = if (cleaned.contains('-')) {
            cleaned.substringAfter('-').split('.').filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        val parts = main.split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val core = listOf(
            parts.getOrElse(0) { 0 },
            parts.getOrElse(1) { 0 },
            parts.getOrElse(2) { 0 }
        )
        return Semver(core, prerelease)
    }
}
