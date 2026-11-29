package com.centsort.app.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector

val categoryIconKeys: List<String> = listOf(
    "shopping_cart", "home", "favorite", "place", "star", "create",
    "account_circle", "menu", "info"
)

fun categoryIcon(iconName: String): ImageVector = when (iconName) {
    "shopping_cart" -> Icons.Filled.ShoppingCart
    "home" -> Icons.Filled.Home
    "favorite" -> Icons.Filled.Favorite
    "star", "work" -> Icons.Filled.Star
    "create", "laptop" -> Icons.Filled.Create
    "place", "directions_car" -> Icons.Filled.Place
    "account_circle" -> Icons.Filled.AccountCircle
    "menu" -> Icons.Filled.Menu
    "info" -> Icons.Filled.Info
    else -> Icons.Filled.Info
}
