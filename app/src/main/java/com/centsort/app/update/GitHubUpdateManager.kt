package com.centsort.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.centsort.app.BuildConfig
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class GitHubUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val GITHUB_REPO = "FixEpick/Centsort"
        private const val API_URL =
            "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 5 * 60_000
        private const val APK_FILE_NAME = "centsort-update.apk"
        private const val APK_PART_SUFFIX = ".part"
        private const val APK_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        private const val TAG = "GitHubUpdate"

        /** APK предзагруженного обновления: cacheDir/updates/centsort-<version>.apk */
        fun preloadedApkName(version: String) = "centsort-$version.apk"
    }

    val isRepoConfigured: Boolean
        get() = !GITHUB_REPO.contains("YOUR_GITHUB_USERNAME")

    open suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val connection = URL(API_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "Centsort-Android")
            connection.requestMethod = "GET"
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                return@withContext UpdateCheckResult.CheckFailed("HTTP $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val release = parseGitHubRelease(
                body,
                Build.SUPPORTED_ABIS.toList()
            ) ?: return@withContext UpdateCheckResult.CheckFailed("invalid release response")
            val apkUrl = release.apkUrl ?: return@withContext UpdateCheckResult.UpToDate
            if (!isNewerVersion(release.version, BuildConfig.VERSION_NAME)) {
                return@withContext UpdateCheckResult.UpToDate
            }
            UpdateCheckResult.UpdateAvailable(
                version = release.version,
                changelog = release.changelog.ifBlank { release.name },
                apkUrl = apkUrl
            )
        } catch (e: Exception) {
            Log.e(TAG, "checkForUpdates failed", e)
            UpdateCheckResult.CheckFailed("${e.javaClass.simpleName}: ${e.message ?: "unknown"}")
        }
    }

    /**
     * Скачивает APK в cacheDir/updates/ потоково (буфер 64 КБ),
     * эмитит прогресс 0..100. Пишет во временный *.part и переименовывает
     * в целевой файл только после полной загрузки.
     */
    fun downloadApk(apkUrl: String): Flow<Int> = flow {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, APK_FILE_NAME)
        downloadToFile(apkUrl, target) { emit(it) }
        emit(100)
    }.flowOn(Dispatchers.IO)

    /** Фоновая загрузка APK конкретной версии (для AutoUpdateWorker). */
    open suspend fun downloadApkToFile(
        apkUrl: String,
        target: File,
        onProgress: suspend (Int) -> Unit = {}
    ): Boolean =
        withContext(Dispatchers.IO) {
            try {
                downloadToFile(apkUrl, target, onProgress)
                true
            } catch (e: Exception) {
                Log.e(TAG, "downloadApkToFile failed: ${e.javaClass.simpleName}: ${e.message}", e)
                false
            }
        }

    /** Файл предзагруженного обновления конкретной версии. */
    fun preloadedApkFile(version: String): File =
        File(context.cacheDir, "updates/${preloadedApkName(version)}")

    fun isApkDownloaded(version: String): Boolean =
        preloadedApkFile(version).let { it.exists() && it.length() > 0L }

    private suspend fun downloadToFile(
        apkUrl: String,
        target: File,
        onProgress: suspend (Int) -> Unit
    ) {
        val dir = target.parentFile ?: context.cacheDir
        dir.mkdirs()
        val part = File(dir, target.name + APK_PART_SUFFIX)
        part.delete()
        try {
            // Проверка свободного места: APK ~95 МБ + запас
            val required = 256L * 1024 * 1024
            if (dir.usableSpace < required) {
                throw java.io.IOException("not enough free space")
            }

            val connection = URL(apkUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "Centsort-Android")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                throw java.io.IOException("HTTP $code")
            }
            val total = connection.contentLengthLong.coerceAtLeast(0L)
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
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
                                onProgress(percent)
                            }
                        }
                    }
                    output.flush()
                    // Контроль целостности: Content-Length известен — сверяем
                    if (total > 0 && downloaded != total) {
                        throw java.io.IOException(
                            "incomplete download: $downloaded/$total bytes"
                        )
                    }
                }
            }
            connection.disconnect()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
        } catch (e: Exception) {
            part.delete()
            target.delete()
            Log.e(TAG, "downloadToFile failed: ${e.javaClass.simpleName}: ${e.message}", e)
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
        installApk(downloadedApkFile())
    }

    /**
     * Установка APK через системный PackageInstaller.Session.
     * Статус приходит в [UpdateInstallReceiver]; при сбое создания сессии —
     * fallback на ACTION_VIEW + FileProvider.
     */
    fun installApk(file: File) {
        if (!file.exists() || file.length() == 0L) {
            Log.e(TAG, "installApk: apk missing or empty")
            return
        }
        try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(
                    PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                )
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                val size = file.length()
                session.openWrite("update.apk", 0, size).use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
                val statusIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    putExtra(UpdateInstallReceiver.EXTRA_APK_PATH, file.absolutePath)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    statusIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                session.commit(pendingIntent.intentSender)
            }
        } catch (e: Exception) {
            Log.e(TAG, "installApk session failed, fallback to ACTION_VIEW", e)
            installViaViewIntent(file)
        }
    }

    private fun installViaViewIntent(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
