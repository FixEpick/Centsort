package com.centsort.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.centsort.app.data.local.model.TransactionType
import com.centsort.app.ui.accounts.AccountsScreen
import com.centsort.app.ui.batchimport.BatchImportScreen
import com.centsort.app.ui.budgets.BudgetsScreen
import com.centsort.app.ui.categories.CategoriesScreen
import com.centsort.app.ui.family.FamilyBudgetScreen
import com.centsort.app.ui.goals.GoalsScreen
import com.centsort.app.ui.home.HomeScreen
import com.centsort.app.ui.receipt.draft.DraftReceiptScreen
import com.centsort.app.ui.recurring.RecurringPaymentsScreen
import com.centsort.app.ui.scanner.ScannerScreen
import com.centsort.app.ui.settings.AboutScreen
import com.centsort.app.ui.settings.SettingsScreen
import com.centsort.app.ui.statistics.StatisticsScreen
import com.centsort.app.ui.transfer.TransferScreen

@Composable
fun CentsortNavHost(
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = BottomNavItem.HOME.route,
        modifier = modifier.background(MaterialTheme.colorScheme.background)
    ) {
        composable(BottomNavItem.HOME.route) {
            HomeScreen(
                snackbarHostState = snackbarHostState,
                onBudgetClick = { yearMonth ->
                    navController.navigate("budgets/${yearMonth.year}/${yearMonth.monthValue}")
                },
                onScanClick = { navController.navigate("scan") },
                onTransferClick = { navController.navigate("transfer") },
                onRecurringClick = { navController.navigate("recurring") },
                onGoalsClick = { navController.navigate("goals") }
            )
        }
        composable(BottomNavItem.STATISTICS.route) { StatisticsScreen() }
        composable(BottomNavItem.CATEGORIES.route) {
            CategoriesScreen(
                onOpenBudgets = { yearMonth ->
                    navController.navigate("budgets/${yearMonth.year}/${yearMonth.monthValue}")
                }
            )
        }
        composable(BottomNavItem.SETTINGS.route) {
            SettingsScreen(
                onAboutClick = { navController.navigate("about") },
                onAccountsClick = { navController.navigate("accounts") },
                onRecurringClick = { navController.navigate("recurring") },
                onGoalsClick = { navController.navigate("goals") },
                onFamilyClick = { navController.navigate("family") }
            )
        }
        composable("about") {
            AboutScreen(onBack = { navController.popBackStack() })
        }
        composable("accounts") {
            AccountsScreen(onBack = { navController.popBackStack() })
        }
        composable("recurring") {
            RecurringPaymentsScreen(onBack = { navController.popBackStack() })
        }
        composable("goals") {
            GoalsScreen(onBack = { navController.popBackStack() })
        }
        composable("family") {
            FamilyBudgetScreen(onBack = { navController.popBackStack() })
        }
        composable("transfer") {
            TransferScreen(onBack = { navController.popBackStack() })
        }
        composable("budgets/{year}/{month}") {
            BudgetsScreen(onBack = { navController.popBackStack() })
        }
        composable("scan") {
            ScannerScreen(
                onScanned = { receiptId ->
                    navController.navigate("receipt/draft/$receiptId") {
                        popUpTo("scan") { inclusive = true }
                    }
                },
                onCancel = { navController.popBackStack() },
                onBatchImport = { navController.navigate("batch_import") }
            )
        }
        composable("batch_import") {
            BatchImportScreen(
                onDone = {
                    navController.navigate(BottomNavItem.HOME.route) {
                        popUpTo(BottomNavItem.HOME.route) { inclusive = true }
                    }
                },
                onCancel = { navController.popBackStack() }
            )
        }
        composable(
            route = "receipt/draft/{receiptId}",
            arguments = listOf(navArgument("receiptId") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("receiptId") ?: return@composable
            DraftReceiptScreen(
                receiptId = id,
                onSaved = {
                    navController.navigate(BottomNavItem.HOME.route) {
                        popUpTo(BottomNavItem.HOME.route) { inclusive = true }
                    }
                },
                onCancel = { navController.popBackStack(BottomNavItem.HOME.route, inclusive = false) }
            )
        }
    }
}
