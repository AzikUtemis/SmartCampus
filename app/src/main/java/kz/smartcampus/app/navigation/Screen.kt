package kz.smartcampus.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
        route = "map_booking?building={building}&floor={floor}&roomId={roomId}&dateKey={dateKey}&startHour={startHour}&duration={duration}",
        title = "Карта",
        icon = Icons.Rounded.Map
    ) {
        fun createRoute(
            building: String? = null,
            floor: Int? = null,
            roomId: String? = null,
            dateKey: String? = null,
            startHour: Int? = null,
            duration: Int? = null
        ): String {
            val params = buildList {
                if (building != null) add("building=$building")
                if (floor != null) add("floor=$floor")
                if (roomId != null) add("roomId=$roomId")
                if (dateKey != null) add("dateKey=$dateKey")
                if (startHour != null) add("startHour=$startHour")
                if (duration != null) add("duration=$duration")
            }
            return if (params.isNotEmpty()) {
                "map_booking?${params.joinToString("&")}"
            } else {
                "map_booking"
            }
        }
    }

    data object Scanner : Screen(
        route = "scanner",
        title = "QR-сканер",
        icon = Icons.Rounded.QrCodeScanner
    )

    data object AiChat : Screen(
        route = "ai_chat",
        title = "AI чат",
        icon = Icons.Rounded.AutoAwesome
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
        val bottomNavItems: List<Screen> by lazy {
            listOf(
                Dashboard,
                MapBooking,
                Scanner,
                AiChat,
                Profile
            )
        }
    }
}
