package com.centsort.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.data.datastore.SettingsDataStore
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.ThemeMode
import com.centsort.app.ui.AppGateViewModel
import com.centsort.app.ui.quickadd.QuickAddSheet
import com.centsort.app.ui.security.AppLockCoordinator
import com.centsort.app.ui.security.PinEnterScreen
import com.centsort.app.ui.theme.CentsortTheme
import com.centsort.app.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class QuickAddActivity : AppCompatActivity() {

    @Inject
    lateinit var appLockCoordinator: AppLockCoordinator

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var widgetUpdater: WidgetUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        window.setBackgroundDrawableResource(android.R.color.transparent)

        val initialType = parseType(intent) ?: TransactionType.EXPENSE

        setContent {
            val gateViewModel: AppGateViewModel = hiltViewModel()
            val prefs by gateViewModel.userPreferences.collectAsState()
            val isLocked by appLockCoordinator.isLocked.collectAsState()
            var unlockedThisSession by remember { mutableStateOf(false) }

            val themeMode = prefs?.themeMode ?: ThemeMode.SYSTEM

            CentsortTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color.Transparent
                ) {
                    when {
                        prefs == null -> Unit
                        prefs!!.pinHash != null && isLocked && !unlockedThisSession -> {
                            PinEnterScreen(
                                onUnlocked = {
                                    appLockCoordinator.unlock()
                                    unlockedThisSession = true
                                }
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                QuickAddSheet(
                                    initialType = initialType,
                                    onDismiss = { finish() },
                                    onSaved = {
                                        // Мгновенно обновляем виджеты до закрытия окна
                                        widgetUpdater.refreshAll()
                                        finish()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleInstance reuses the same instance — update type if changed
        parseType(intent)?.let { type ->
            // Recreate content with new type by finishing and restarting
            finish()
            startActivity(Intent(this, QuickAddActivity::class.java).apply {
                putExtra(EXTRA_TRANSACTION_TYPE, type.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            })
        }
    }

    private fun parseType(intent: Intent): TransactionType? {
        return intent.getStringExtra(EXTRA_TRANSACTION_TYPE)
            ?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() }
    }

    companion object {
        const val EXTRA_TRANSACTION_TYPE = "transaction_type"
    }
}
