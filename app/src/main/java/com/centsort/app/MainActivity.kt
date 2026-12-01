package com.centsort.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.domain.model.ThemeMode
import com.centsort.app.ui.AppGateViewModel
import com.centsort.app.ui.navigation.CentsortRoot
import com.centsort.app.ui.onboarding.OnboardingScreen
import com.centsort.app.ui.security.AppLockCoordinator
import com.centsort.app.ui.security.PinEnterScreen
import androidx.lifecycle.lifecycleScope
import com.centsort.app.data.repository.FamilySyncRepository
import com.centsort.app.ui.theme.CentsortTheme
import com.centsort.app.update.UpdateBus
import com.centsort.app.widget.WidgetDeepLink
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var appLockCoordinator: AppLockCoordinator

    @Inject
    lateinit var familySyncRepository: FamilySyncRepository

    @Inject
    lateinit var updateBus: UpdateBus

    override fun onCreate(savedInstanceState: Bundle?) {
        var splashReady = false
        installSplashScreen().setKeepOnScreenCondition { !splashReady }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)

        if (savedInstanceState == null) {
            parseType(intent)?.let(WidgetDeepLink::send)
            if (intent.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false)) {
                updateBus.requestUpdateDialog()
            }
        }

        setContent {
            val gateViewModel: AppGateViewModel = hiltViewModel()
            val prefs by gateViewModel.userPreferences.collectAsState()
            val isLocked by appLockCoordinator.isLocked.collectAsState()
            var unlockedThisSession by remember { mutableStateOf(false) }

            LaunchedEffect(prefs) {
                if (prefs != null) splashReady = true
            }

            val themeMode = prefs?.themeMode ?: ThemeMode.SYSTEM
            val isDarkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !isDarkTheme
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightNavigationBars = !isDarkTheme
            }

            CentsortTheme(themeMode = themeMode) {
                val backgroundColor by animateColorAsState(
                    targetValue = MaterialTheme.colorScheme.background,
                    label = "themeBackground"
                )
                Surface(
                    color = backgroundColor,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when {
                        prefs == null -> Unit
                        !prefs!!.onboardingCompleted -> {
                            OnboardingScreen(onFinished = { })
                        }
                        prefs!!.pinHash != null && isLocked && !unlockedThisSession -> {
                            PinEnterScreen(
                                onUnlocked = {
                                    appLockCoordinator.unlock()
                                    unlockedThisSession = true
                                }
                            )
                        }
                        else -> {
                            CentsortRoot()
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            runCatching { familySyncRepository.syncFolder() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseType(intent)?.let(WidgetDeepLink::send)
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATE_DIALOG, false)) {
            updateBus.requestUpdateDialog()
        }
    }

    private fun parseType(intent: Intent): TransactionType? {
        return intent.getStringExtra(EXTRA_OPEN_ADD_TRANSACTION)
            ?.let { runCatching { TransactionType.valueOf(it) }.getOrNull() }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TRANSACTION = "open_add_transaction"
        const val EXTRA_OPEN_UPDATE_DIALOG = "open_update_dialog"
    }
}
