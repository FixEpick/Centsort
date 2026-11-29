package com.centsort.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.centsort.app.R

enum class BottomNavItem(
    val route: String,
    @StringRes val titleRes: Int,
    val icon: ImageVector
) {
    HOME("home", R.string.tab_home, Icons.Filled.Home),
    // TODO: icon — BarChart есть только в material-icons-extended
    STATISTICS("statistics", R.string.tab_statistics, Icons.Filled.DateRange),
    // TODO: icon — Category есть только в material-icons-extended
    CATEGORIES("categories", R.string.tab_categories, Icons.AutoMirrored.Filled.List),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings)
}
