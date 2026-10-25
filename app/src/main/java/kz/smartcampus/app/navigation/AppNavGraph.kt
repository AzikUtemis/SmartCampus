package kz.smartcampus.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.UserData
import kz.smartcampus.app.ui.screens.AuthScreen
import kz.smartcampus.app.ui.screens.DashboardScreen
import kz.smartcampus.app.ui.screens.HistoryScreen
import kz.smartcampus.app.ui.screens.MapBookingScreen
import kz.smartcampus.app.ui.screens.ProfileScreen
import kz.smartcampus.app.ui.screens.QrScannerScreen

@Composable
fun AppNavGraph(
    navController: NavHostController,
    student: StudentProfile,
    activeBookings: List<Booking>,
    historyBookings: List<Booking>,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onUpdateProfile: (StudentProfile) -> Unit,
    onAuthSuccess: (UserData) -> Unit,
    onAddBooking: (Booking) -> Unit,
    onCheckIn: (Booking, String) -> Unit,
    onCheckOut: (Booking, String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Auth.route,
        modifier = modifier,
        enterTransition = { fadeIn(animationSpec = tween(300)) },
        exitTransition = { fadeOut(animationSpec = tween(300)) },
        popEnterTransition = { fadeIn(animationSpec = tween(300)) },
        popExitTransition = { fadeOut(animationSpec = tween(300)) }
    ) {
        composable(Screen.Auth.route) {
            AuthScreen(
                onAuthSuccess = { user ->
                    onAuthSuccess(user)
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.Dashboard.route) {
            DashboardScreen(
                student = student,
                activeBookings = activeBookings,
                onSelectBuilding = { building ->
                    navController.navigate(Screen.MapBooking.createRoute(building.id)) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToScanner = {
                    navController.navigate(Screen.Scanner.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToHistory = {
                    navController.navigate(Screen.History.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(
            route = Screen.MapBooking.route,
            arguments = listOf(
                navArgument("building") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val buildingId = backStackEntry.arguments?.getString("building")
            val building = when (buildingId) {
                "fit" -> BuildingType.FIT
                "library" -> BuildingType.LIBRARY
                else -> BuildingType.MAIN
            }

            MapBookingScreen(
                initialBuilding = building,
                onBookRoom = { booking ->
                    onAddBooking(booking)
                }
            )
        }

        composable(Screen.Scanner.route) {
            QrScannerScreen(
                activeBookings = activeBookings,
                onCheckIn = onCheckIn,
                onCheckOut = onCheckOut
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                bookings = activeBookings + historyBookings
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                student = student,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onUpdateProfile = onUpdateProfile
            )
        }
    }
}
