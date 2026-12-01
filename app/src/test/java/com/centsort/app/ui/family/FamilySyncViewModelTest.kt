package com.centsort.app.ui.family

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.centsort.app.data.datastore.FamilySettings
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.family.DiscoveredDevice
import com.centsort.app.data.family.FamilyMergeReport
import com.centsort.app.data.family.FamilyP2pManager
import com.centsort.app.data.family.FamilySyncEngine
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.repository.FamilySyncMethod
import com.centsort.app.data.repository.FamilySyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
class FamilySyncViewModelTest {

    private class FakeRepository(
        context: Context,
        db: CentsortDatabase,
        dataStore: SettingsDataStore
    ) : FamilySyncRepository(
        context, db, dataStore, FamilySyncEngine(db), FamilyP2pManager(context)
    ) {
        private val _settings = MutableStateFlow(
            FamilySettings(
                enabled = true,
                authorName = null,
                password = null,
                syncMethod = "folder",
                folderUri = null,
                seenFiles = emptySet()
            )
        )
        override val settings = _settings

        var syncP2PCalls = 0
        var syncP2PError: Throwable? = null

        override suspend fun saveSettings(
            enabled: Boolean,
            authorName: String?,
            password: String?,
            method: FamilySyncMethod
        ) {
            _settings.value = _settings.value.copy(
                enabled = enabled,
                authorName = authorName,
                password = password,
                syncMethod = method.value
            )
        }

        override suspend fun setFolderUri(uri: String?) {}
        override suspend fun exportToFolder() = Result.success(Unit)
        override suspend fun importFromFolder() = Result.success(FamilyMergeReport())
        override suspend fun exportToFile(uri: Uri) = Result.success(Unit)
        override suspend fun importFromFile(uri: Uri) = Result.success(FamilyMergeReport())
        override suspend fun discoverDevices(): List<DiscoveredDevice> = emptyList()

        override suspend fun syncP2P(): Result<FamilyMergeReport> {
            syncP2PCalls++
            syncP2PError?.let { return Result.failure(it) }
            return Result.success(FamilyMergeReport())
        }
    }

    private lateinit var context: Context
    private lateinit var db: CentsortDatabase
    private lateinit var repository: FakeRepository
    private lateinit var viewModel: FamilyBudgetViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CentsortDatabase::class.java).build()
        repository = FakeRepository(context, db, SettingsDataStore(context))
        viewModel = FamilyBudgetViewModel(context, repository, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `method switch to P2P updates uiState`() = runTest {
        viewModel.onMethodChange(FamilySyncMethod.P2P)
        val state = viewModel.uiState.first { it.syncMethod == FamilySyncMethod.P2P }
        assertEquals(FamilySyncMethod.P2P, state.syncMethod)
    }

    @Test
    fun `sync with blank credentials shows hint and does not call repository`() = runTest {
        viewModel.onSyncNow()
        val state = viewModel.uiState.first { it.statusMessage != null }
        assertEquals("credentials_missing", state.statusMessage)
        assertEquals(0, repository.syncP2PCalls)
    }

    @Test
    fun `syncP2P exception does not crash and reports error`() = runTest {
        viewModel.onAuthorChange("Mom")
        viewModel.onPasswordChange("secret")
        repository.syncP2PError = IllegalArgumentException("author name required")
        viewModel.onMethodChange(FamilySyncMethod.P2P)
        // Ждём пока uiState отразит введённые креды
        viewModel.uiState.first {
            it.authorName == "Mom" && it.password == "secret" &&
                it.syncMethod == FamilySyncMethod.P2P
        }
        viewModel.onSyncNow()
        val state = viewModel.uiState.first { it.statusMessage == "sync_error" }
        assertEquals("sync_error", state.statusMessage)
        assertTrue(repository.syncP2PCalls > 0)
    }
}
