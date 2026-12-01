package com.centsort.app.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateCheckResult
import com.centsort.app.update.UpdateNotifications
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoUpdateEngineTest {

    private class FakeManager(context: Context) : GitHubUpdateManager(context) {
        var result: UpdateCheckResult = UpdateCheckResult.UpToDate
        var downloadCalls = 0
        var downloadResult = true

        override suspend fun checkForUpdates(): UpdateCheckResult = result

        override suspend fun downloadApkToFile(
            apkUrl: String,
            target: File,
            onProgress: suspend (Int) -> Unit
        ): Boolean {
            downloadCalls++
            if (downloadResult) {
                target.parentFile?.mkdirs()
                target.writeBytes(ByteArray(1024) { 1 })
            }
            return downloadResult
        }
    }

    private lateinit var context: Context
    private lateinit var manager: FakeManager
    private lateinit var dataStore: SettingsDataStore
    private lateinit var engine: AutoUpdateEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = FakeManager(context)
        dataStore = SettingsDataStore(context)
        engine = AutoUpdateEngine(manager, dataStore, UpdateNotifications(context))
        // Чистим кэш между тестами
        File(context.cacheDir, "updates").deleteRecursively()
    }

    @Test
    fun `skips when auto download disabled`() = runTest {
        dataStore.setAutoDownloadUpdates(false)
        manager.result = UpdateCheckResult.UpdateAvailable("9.9.9", "notes", "https://x/a.apk")
        assertEquals(AutoUpdateResult.SKIPPED, engine.run())
        assertEquals(0, manager.downloadCalls)
    }

    @Test
    fun `downloads and caches when update available`() = runTest {
        manager.result = UpdateCheckResult.UpdateAvailable("9.9.9", "notes", "https://x/a.apk")
        assertEquals(AutoUpdateResult.READY, engine.run())
        assertEquals(1, manager.downloadCalls)
        val cached = dataStore.getCachedUpdate()
        assertEquals("9.9.9", cached?.first)
        assertEquals(true, cached?.second?.let { File(it).exists() })
    }

    @Test
    fun `reuses cached apk without re-downloading`() = runTest {
        manager.result = UpdateCheckResult.UpdateAvailable("9.9.9", "notes", "https://x/a.apk")
        assertEquals(AutoUpdateResult.READY, engine.run())
        assertEquals(AutoUpdateResult.READY, engine.run())
        assertEquals(1, manager.downloadCalls)
    }

    @Test
    fun `returns FAILED on download error`() = runTest {
        manager.result = UpdateCheckResult.UpdateAvailable("9.9.9", "notes", "https://x/a.apk")
        manager.downloadResult = false
        assertEquals(AutoUpdateResult.FAILED, engine.run())
    }

    @Test
    fun `skips when up to date`() = runTest {
        manager.result = UpdateCheckResult.UpToDate
        assertEquals(AutoUpdateResult.SKIPPED, engine.run())
        assertEquals(0, manager.downloadCalls)
    }
}
