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
    data class CheckFailed(val detail: String? = null) : UpdateCheckResult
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

/**
 * Парсит JSON ответа GitHub Releases/latest. Возвращает null при невалидном JSON.
 * [preferredAbis] — `Build.SUPPORTED_ABIS` устройства: из нескольких .apk-ассетов
 * релиза (ABI splits) выбирается подходящий под устройство.
 */
internal fun parseGitHubRelease(
    json: String,
    preferredAbis: List<String> = emptyList()
): ParsedRelease? {
    return try {
        val root = JSONObject(json)
        val tag = root.optString("tag_name", "")
        val version = tag.removePrefix("v").removePrefix("V")
        if (version.isBlank()) return null
        val name = root.optString("name", "")
        val changelog = root.optString("body", "")
        val apkAssets = mutableListOf<Pair<String, String>>()
        val assets = root.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url", "")
                    if (url.isNotBlank()) apkAssets.add(assetName to url)
                }
            }
        }
        val apkUrl = selectApkAsset(apkAssets, preferredAbis)
        ParsedRelease(version = version, name = name, changelog = changelog, apkUrl = apkUrl)
    } catch (_: Exception) {
        null
    }
}

/**
 * Выбор APK-ассета под устройство:
 * 1) имя файла содержит поддерживаемый ABI (`app-arm64-v8a-release.apk`);
 * 2) универсальный APK (`app-release.apk` / `universal`);
 * 3) первый найденный .apk (крайний fallback).
 */
private fun selectApkAsset(
    assets: List<Pair<String, String>>,
    preferredAbis: List<String>
): String? {
    if (assets.isEmpty()) return null
    for (abi in preferredAbis) {
        assets.firstOrNull { it.first.contains(abi, ignoreCase = true) }
            ?.let { return it.second }
    }
    assets.firstOrNull {
        it.first.equals("app-release.apk", ignoreCase = true) ||
            it.first.contains("universal", ignoreCase = true)
    }?.let { return it.second }
    return assets.first().second
}
