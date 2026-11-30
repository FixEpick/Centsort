package com.centsort.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.centsort.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GitHubUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val GITHUB_REPO = "FixEpick/Centsort"
        private const val API_URL =
            "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
        private const val TIMEOUT_MS = 10_000
        private const val APK_FILE_NAME = "centsort-update.apk"
        private const val APK_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    }

    val isRepoConfigured: Boolean
        get() = !GITHUB_REPO.contains("YOUR_GITHUB_USERNAME")

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val connection = URL(API_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "Centsort-Android")
            connection.requestMethod = "GET"
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                return@withContext UpdateCheckResult.CheckFailed
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val release = parseGitHubRelease(body) ?: return@withContext UpdateCheckResult.CheckFailed
            val apkUrl = release.apkUrl ?: return@withContext UpdateCheckResult.UpToDate
            if (!isNewerVersion(release.version, BuildConfig.VERSION_NAME)) {
                return@withContext UpdateCheckResult.UpToDate
            }
            UpdateCheckResult.UpdateAvailable(
                version = release.version,
                changelog = release.changelog.ifBlank { release.name },
                apkUrl = apkUrl
            )
        } catch (_: Exception) {
            UpdateCheckResult.CheckFailed
        }
    }

    /** Скачивает APK в cacheDir/updates/, эмитит прогресс 0..100. */
    fun downloadApk(apkUrl: String): Flow<Int> = flow {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, APK_FILE_NAME)
        try {
            val connection = URL(apkUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "Centsort-Android")
            val total = connection.contentLengthLong.coerceAtLeast(0L)
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    var downloaded = 0L
                    var lastPercent = -1
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                emit(percent)
                            }
                        }
                    }
                    output.flush()
                }
            }
            connection.disconnect()
            emit(100)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun downloadedApkFile(): File = File(context.cacheDir, "updates/$APK_FILE_NAME")

    /** Удаляет скачанные APK старше недели — кэш обновлений в cacheDir. */
    fun cleanupStaleApks() {
        val dir = File(context.cacheDir, "updates")
        val cutoff = System.currentTimeMillis() - APK_MAX_AGE_MS
        dir.listFiles { f -> f.isFile && f.extension.equals("apk", ignoreCase = true) }
            ?.filter { it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun installDownloadedApk() {
        val file = downloadedApkFile()
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
