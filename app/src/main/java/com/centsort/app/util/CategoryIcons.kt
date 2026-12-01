package com.centsort.app.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector

/** Ключи иконок, доступные в пикере категорий (порядок = порядок в сетке). */
val categoryIconKeys: List<String> = listOf(
    // Покупки и еда
    "shopping_cart", "shopping_bag", "restaurant", "local_cafe",
    "fastfood", "inventory_2",
    // Дом и ЖКХ
    "home", "bolt", "water_drop", "wifi", "build",
    // Транспорт и авто
    "directions_car", "local_taxi", "directions_bus",
    "local_gas_station", "flight",
    // Семья, учёба и здоровье
    "favorite", "medical_services", "family_restroom",
    "school", "menu_book", "pets",
    // Досуг, связь и финансы
    "phone_android", "subscriptions", "sports_esports", "movie",
    "fitness_center", "redeem", "checkroom", "spa",
    // Доходы и общее
    "work", "account_balance_wallet", "account_balance",
    "savings", "star", "label"
)

/**
 * Маппинг ключа иконки → ImageVector.
 * Старые ключи из БД (place, create, account_circle, menu) сохранены для совместимости.
 */
fun categoryIcon(iconName: String): ImageVector = when (iconName) {
    // Покупки и еда
    "shopping_cart" -> Icons.Filled.ShoppingCart
    "shopping_bag" -> Icons.Filled.ShoppingBag
    "restaurant" -> Icons.Filled.Restaurant
    "local_cafe" -> Icons.Filled.LocalCafe
    "fastfood" -> Icons.Filled.Fastfood
    "inventory_2" -> Icons.Filled.Inventory2
    // Дом и ЖКХ
    "home" -> Icons.Filled.Home
    "bolt" -> Icons.Filled.Bolt
    "water_drop" -> Icons.Filled.WaterDrop
    "wifi" -> Icons.Filled.Wifi
    "build" -> Icons.Filled.Build
    // Транспорт и авто
    "directions_car" -> Icons.Filled.DirectionsCar
    "local_taxi" -> Icons.Filled.LocalTaxi
    "directions_bus" -> Icons.Filled.DirectionsBus
    "local_gas_station" -> Icons.Filled.LocalGasStation
    "flight" -> Icons.Filled.Flight
    // Семья, учёба и здоровье
    "favorite" -> Icons.Filled.Favorite
    "medical_services" -> Icons.Filled.MedicalServices
    "family_restroom" -> Icons.Filled.FamilyRestroom
    "school" -> Icons.Filled.School
    "menu_book" -> Icons.AutoMirrored.Filled.MenuBook
    "pets" -> Icons.Filled.Pets
    // Досуг, связь и финансы
    "phone_android" -> Icons.Filled.PhoneAndroid
    "subscriptions" -> Icons.Filled.Subscriptions
    "sports_esports" -> Icons.Filled.SportsEsports
    "movie" -> Icons.Filled.Movie
    "fitness_center" -> Icons.Filled.FitnessCenter
    "redeem" -> Icons.Filled.Redeem
    "checkroom" -> Icons.Filled.Checkroom
    "spa" -> Icons.Filled.Spa
    // Доходы и общее
    "work" -> Icons.Filled.Work
    "account_balance_wallet" -> Icons.Filled.AccountBalanceWallet
    "account_balance" -> Icons.Filled.AccountBalance
    "savings" -> Icons.Filled.Savings
    "star" -> Icons.Filled.Star
    "label" -> Icons.AutoMirrored.Filled.Label
    "info" -> Icons.Filled.Info
    // ── Legacy-ключи (старые записи в БД) ──
    "piggy" -> Icons.Filled.Savings
    "place" -> Icons.Filled.Place
    "create", "laptop" -> Icons.Filled.Create
    "account_circle" -> Icons.Filled.AccountCircle
    "menu" -> Icons.Filled.Menu
    else -> Icons.Filled.Info
}
