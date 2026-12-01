package com.centsort.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.centsort.app.ui.home.components.PendingDeleteBar
import com.centsort.app.ui.update.UpdateDialog
import com.centsort.app.ui.update.UpdateViewModel

@Composable
fun CentsortRoot(
    viewModel: RootViewModel = hiltViewModel(),
    updateViewModel: UpdateViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val showBottomBar = currentRoute in setOf("home", "statistics", "categories", "settings")
    val pendingDelete by viewModel.pendingDelete.collectAsStateWithLifecycle()
    val availableUpdate by updateViewModel.available.collectAsStateWithLifecycle()
    val updateDialogRequests by updateViewModel.updateDialogRequests.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        updateViewModel.installEvents.collect { event ->
            snackbarHostState.showSnackbar(event.message)
        }
    }

    LaunchedEffect(updateDialogRequests) {
        if (updateDialogRequests > 0) updateViewModel.checkForUpdates(isManual = false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = { if (showBottomBar) CentsortBottomBar(navController) },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            CentsortNavHost(
                navController = navController,
                snackbarHostState = snackbarHostState,
                modifier = Modifier.padding(innerPadding)
            )
        }

        pendingDelete?.let { state ->
            PendingDeleteBar(
                deadlineMillis = state.deadlineMillis,
                onUndo = state.onUndo,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }

        availableUpdate?.let { update ->
            UpdateDialog(update = update, viewModel = updateViewModel)
        }
    }
}
