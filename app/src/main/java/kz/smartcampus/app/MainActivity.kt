package kz.smartcampus.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.UserRole
import kz.smartcampus.app.navigation.AppNavGraph
import kz.smartcampus.app.navigation.Screen
import kz.smartcampus.app.ui.components.AppBottomBar
import kz.smartcampus.app.ui.theme.SmartCampusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartCampusMainApp()
        }
    }
}

@Composable
fun SmartCampusMainApp() {
    // Состояние темы: по умолчанию темно-синий Navy Blue с золотыми акцентами
    var isDarkTheme by rememberSaveable { mutableStateOf(true) }

    // Профиль текущего студента
    var student by remember { mutableStateOf(StudentProfile()) }

    // Реактивные списки активных броней и истории
    val activeBookings = remember {
        mutableStateListOf<Booking>().apply {
            addAll(SampleData.sampleActiveBookings)
        }
    }

    val historyBookings = remember {
        mutableStateListOf<Booking>().apply {
            addAll(SampleData.sampleHistoryBookings)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    SmartCampusTheme(darkTheme = isDarkTheme) {
        Scaffold(
            bottomBar = {
                if (currentRoute != Screen.Auth.route) {
                    AppBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { screen ->
                            navController.navigate(screen.route) {
                                popUpTo(Screen.Dashboard.route) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AppNavGraph(
                    navController = navController,
                    student = student,
                    activeBookings = activeBookings,
                    historyBookings = historyBookings,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { newTheme ->
                        isDarkTheme = newTheme
                    },
                    onAuthSuccess = { user ->
                        student = StudentProfile(
                            name = user.name,
                            studentId = user.studentId,
                            faculty = student.faculty,
                            specialty = if (user.group.isNotBlank()) "Группа ${user.group}" else student.specialty,
                            email = user.email,
                            isTeacher = user.role == UserRole.TEACHER
                        )
                    },
                    onUpdateProfile = { updated ->
                        student = updated
                        scope.launch {
                            snackbarHostState.showSnackbar("Профиль студента обновлен")
                        }
                    },
                    onAddBooking = { newBooking ->
                        activeBookings.add(0, newBooking)
                        scope.launch {
                            snackbarHostState.showSnackbar("Бронь аудитории ${newBooking.roomNumber} подтверждена!")
                        }
                    },
                    onCheckIn = { booking, time ->
                        val index = activeBookings.indexOfFirst { it.id == booking.id }
                        if (index != -1) {
                            val updated = activeBookings[index].copy(
                                actualCheckIn = time,
                                status = BookingStatus.IN_PROGRESS
                            )
                            activeBookings[index] = updated
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar("Дверь открыта в $time. Check-in зафиксирован.")
                        }
                    },
                    onCheckOut = { booking, time ->
                        val index = activeBookings.indexOfFirst { it.id == booking.id }
                        if (index != -1) {
                            val completed = activeBookings[index].copy(
                                actualCheckOut = time,
                                status = BookingStatus.COMPLETED
                            )
                            activeBookings.removeAt(index)
                            historyBookings.add(0, completed)
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar("Дверь закрыта в $time. Бронирование завершено.")
                        }
                    }
                )
            }
        }
    }
}
