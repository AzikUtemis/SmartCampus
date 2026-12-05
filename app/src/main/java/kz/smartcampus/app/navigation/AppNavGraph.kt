package kz.smartcampus.app.navigation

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
import kz.smartcampus.app.ai.AiChatMessage
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.Room
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StaffWorkloadSummary
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.TeachingLoadItem
import kz.smartcampus.app.data.UserData
import kz.smartcampus.app.data.WorkloadAcknowledgmentDoc
import kz.smartcampus.app.ui.screens.AiChatScreen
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
    allCampusBookings: List<Booking>,
    activeBookings: List<Booking>,
    historyBookings: List<Booking>,
    roomsById: Map<String, Room> = SampleData.allRoomsById,
    permanentSchedules: List<PermanentScheduleSlot> = emptyList(),
    teacherStaffSummary: StaffWorkloadSummary? = null,
    teacherLoads: List<TeachingLoadItem> = emptyList(),
    teacherAcknowledgment: WorkloadAcknowledgmentDoc? = null,
    aiChatMessages: MutableList<AiChatMessage>? = null,
    onClearAiChat: (() -> Unit)? = null,
    onSubmitWorkloadAck: (status: String, comment: String) -> Unit = { _, _ -> },
    isDarkTheme: Boolean,
    currentTimeMs: Long = kz.smartcampus.app.data.BookingTimeUtils.nowMillis(),
    onToggleTheme: (Boolean) -> Unit,
    onUpdateProfile: (StudentProfile) -> Unit,
    onAuthSuccess: (UserData) -> Unit,
    onAddBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit,
    onCancelBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit,
    onCheckIn: (Booking, String) -> Unit,
    onCheckOut: (Booking, String) -> Unit,
    onJoinOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onLeaveOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onSignOut: () -> Unit = {},
    startDestination: String = if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null) Screen.Dashboard.route else Screen.Auth.route,
    modifier: Modifier = Modifier
) {
    val combinedUserBookings = (activeBookings + historyBookings)
        .distinctBy { it.id }
        .sortedByDescending { it.startAt }

    val teacherMatchName = teacherStaffSummary?.fullName?.takeIf { it.isNotBlank() } ?: student.name
    val teacherOwnSchedules = if (student.isTeacher && teacherMatchName.isNotBlank()) {
        permanentSchedules.filter {
            it.teacher.equals(teacherMatchName.trim(), ignoreCase = true) ||
                it.teacher.equals(student.name.trim(), ignoreCase = true)
        }
    } else {
        emptyList()
    }
    val freeRoomsNowCount = roomsById.values.count { it.isActive }

    NavHost(
        navController = navController,
        startDestination = startDestination,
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
                currentUserId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
                currentTimeMs = currentTimeMs,
                freeRoomsCountNow = freeRoomsNowCount,
                teacherSchedules = teacherOwnSchedules,
                teacherStaffSummary = teacherStaffSummary,
                teacherLoads = teacherLoads,
                teacherAcknowledgment = teacherAcknowledgment,
                onOpenScheduledSlotOnMap = { slot ->
                    val targetBuildingId = when (slot.building.uppercase(java.util.Locale.ROOT)) {
                        "FIT" -> BuildingType.FIT.id
                        "LIBRARY" -> BuildingType.LIBRARY.id
                        else -> BuildingType.MAIN.id
                    }
                    val targetDateKey = BookingTimeUtils.nextDateKeyForDayOfWeek(slot.dayOfWeek)
                    navController.navigate(
                        Screen.MapBooking.createRoute(
                            building = targetBuildingId,
                            floor = slot.floor,
                            roomId = slot.roomId,
                            dateKey = targetDateKey,
                            startHour = slot.startHour.coerceIn(8, 19),
                            duration = 1
                        )
                    ) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                    }
                },
                onSubmitWorkloadAck = onSubmitWorkloadAck,
                onSelectBuilding = { building ->
                    navController.navigate(Screen.MapBooking.createRoute(building = building.id)) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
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
                    navController.navigate(Screen.Profile.route) {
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
                },
                navArgument("floor") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("roomId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("dateKey") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("startHour") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("duration") {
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
            val initialFloor = backStackEntry.arguments?.getString("floor")?.toIntOrNull()
            val initialRoomId = backStackEntry.arguments?.getString("roomId")
            val initialDateKey = backStackEntry.arguments?.getString("dateKey")
            val initialStartHour = backStackEntry.arguments?.getString("startHour")?.toIntOrNull()
            val initialDuration = backStackEntry.arguments?.getString("duration")?.toIntOrNull()

            MapBookingScreen(
                initialBuilding = building,
                initialFloor = initialFloor,
                initialRoomId = initialRoomId,
                initialDateKey = initialDateKey,
                initialStartHour = initialStartHour,
                initialDuration = initialDuration,
                allBookings = allCampusBookings,
                userBookings = combinedUserBookings,
                roomsById = roomsById,
                permanentSchedules = permanentSchedules,
                isTeacher = student.isTeacher,
                currentUserId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
                onBookRoom = { booking, onResult ->
                    onAddBooking(booking, onResult)
                },
                onJoinOpenBooking = onJoinOpenBooking,
                onLeaveOpenBooking = onLeaveOpenBooking
            )
        }

        composable(Screen.Scanner.route) {
            QrScannerScreen(
                activeBookings = activeBookings,
                onCheckIn = onCheckIn,
                onCheckOut = onCheckOut
            )
        }

        composable(Screen.AiChat.route) {
            AiChatScreen(
                student = student,
                allBookings = allCampusBookings,
                currentUserId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
                currentTimeMs = currentTimeMs,
                roomsById = roomsById,
                permanentSchedules = permanentSchedules,
                messages = aiChatMessages,
                onClearChat = onClearAiChat,
                onOpenRoomCard = { rec ->
                    navController.navigate(
                        Screen.MapBooking.createRoute(
                            building = rec.room.building.id,
                            floor = rec.room.floor,
                            roomId = rec.room.id,
                            dateKey = rec.dateKey,
                            startHour = rec.startHour,
                            duration = rec.duration
                        )
                    ) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                    }
                },
                onShowAllOnMap = { filter ->
                    navController.navigate(
                        Screen.MapBooking.createRoute(
                            building = filter.building?.id,
                            floor = filter.floor,
                            roomId = null,
                            dateKey = filter.dateKey,
                            startHour = filter.startHour,
                            duration = filter.duration
                        )
                    ) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                bookings = combinedUserBookings,
                currentUserId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
                currentTimeMs = currentTimeMs,
                onCancelBooking = onCancelBooking
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                student = student,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onUpdateProfile = onUpdateProfile,
                bookings = combinedUserBookings,
                currentUserId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
                currentTimeMs = currentTimeMs,
                onCancelBooking = onCancelBooking,
                onSignOut = onSignOut
            )
        }
    }
}
