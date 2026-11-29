package com.centsort.app.update

import org.json.JSONObject

/** Результат проверки обновлений. */
sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val version: String,
        val changelog: String,
        val apkUrl: String
    ) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult
    data object CheckFailed : UpdateCheckResult
}

/** Распарсенный релиз GitHub (без сети — чистая функция для тестов). */
internal data class ParsedRelease(
    val version: String,
    val name: String,
    val changelog: String,
    val apkUrl: String?
)

/** Сравнение semver "major.minor.patch"; возвращает true, если [candidate] новее [current]. */
internal fun isNewerVersion(candidate: String, current: String): Boolean {
    val c = parseVersion(candidate) ?: return false
    val b = parseVersion(current) ?: return false
    for (i in 0 until 3) {
        if (c[i] != b[i]) return c[i] > b[i]
    }
    return false
}

private fun parseVersion(raw: String): IntArray? {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V")
    val parts = cleaned.split(".")
    if (parts.size < 3) return null
    val nums = parts.take(3).map { part ->
        part.takeWhile { it.isDigit() }.toIntOrNull() ?: return null
    }
    return intArrayOf(nums[0], nums[1], nums[2])
}

/** Парсит JSON ответа GitHub Releases/latest. Возвращает null при невалидном JSON. */
internal fun parseGitHubRelease(json: String): ParsedRelease? {
    return try {
        val root = JSONObject(json)
        val tag = root.optString("tag_name", "")
        val version = tag.removePrefix("v").removePrefix("V")
        if (version.isBlank()) return null
        val name = root.optString("name", "")
        val changelog = root.optString("body", "")
        var apkUrl: String? = null
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                        .takeIf { it.isNotBlank() }
                    if (apkUrl != null) break
                }
            }
        }
        ParsedRelease(version = version, name = name, changelog = changelog, apkUrl = apkUrl)
    } catch (_: Exception) {
        null
    }
}
