package com.centsort.app.ui.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.update.GitHubUpdateManager
import com.centsort.app.update.UpdateBus
import com.centsort.app.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private class FakeManager(context: Context) : GitHubUpdateManager(context) {
        var result: UpdateCheckResult = UpdateCheckResult.UpToDate
        override suspend fun checkForUpdates(): UpdateCheckResult = result
    }

    private lateinit var manager: FakeManager
    private lateinit var bus: UpdateBus
    private lateinit var viewModel: UpdateViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        manager = FakeManager(context)
        bus = UpdateBus()
        viewModel = UpdateViewModel(manager, bus, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `manual check with UpToDate emits notice`() = runTest {
        manager.result = UpdateCheckResult.UpToDate
        val notice = async(start = CoroutineStart.UNDISPATCHED) { viewModel.notices.first() }
        viewModel.checkForUpdates(isManual = true)
        assertTrue(notice.await() is UpdateNotice.UpToDate)
    }

    @Test
    fun `manual check with CheckFailed emits notice with detail`() = runTest {
        manager.result = UpdateCheckResult.CheckFailed("HTTP 500")
        val notice = async(start = CoroutineStart.UNDISPATCHED) { viewModel.notices.first() }
        viewModel.checkForUpdates(isManual = true)
        val result = notice.await()
        assertTrue(result is UpdateNotice.CheckFailed)
        assertEquals("HTTP 500", (result as UpdateNotice.CheckFailed).detail)
    }

    @Test
    fun `non-manual check with UpToDate emits no notice`() = runTest {
        manager.result = UpdateCheckResult.UpToDate
        viewModel.checkForUpdates(isManual = false)
        val emitted = withTimeoutOrNull(200) { viewModel.notices.first() }
        assertEquals(null, emitted)
        assertEquals(false, viewModel.isChecking.value)
    }

    @Test
    fun `manual check with UpdateAvailable shows dialog via bus`() = runTest {
        manager.result = UpdateCheckResult.UpdateAvailable(
            version = "9.9.9",
            changelog = "notes",
            apkUrl = "https://example.com/app.apk"
        )
        viewModel.checkForUpdates(isManual = true)
        val update = bus.available.value
        assertEquals("9.9.9", update?.version)
        assertEquals("https://example.com/app.apk", update?.apkUrl)
    }
}
