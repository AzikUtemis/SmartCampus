package kz.smartcampus.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val title: String,
    val icon: ImageVector
) {
    data object Auth : Screen(
        route = "auth",
        title = "Авторизация",
        icon = Icons.Rounded.Person
    )

    data object Dashboard : Screen(
        route = "dashboard",
        title = "Главная",
        icon = Icons.Rounded.Home
    )

    data object MapBooking : Screen(
        route = "map_booking?building={building}",
        title = "Карта",
        icon = Icons.Rounded.Map
    ) {
        fun createRoute(building: String? = null): String {
            return if (building != null) "map_booking?building=$building" else "map_booking"
        }
    }

    data object Scanner : Screen(
        route = "scanner",
        title = "QR-сканер",
        icon = Icons.Rounded.QrCodeScanner
    )

    data object History : Screen(
        route = "history",
        title = "История",
        icon = Icons.Rounded.History
    )

    data object Profile : Screen(
        route = "profile",
        title = "Профиль",
        icon = Icons.Rounded.Person
    )

    companion object {
        val bottomNavItems = listOf(
            Dashboard,
            MapBooking,
            Scanner,
            History,
            Profile
        )
    }
}
