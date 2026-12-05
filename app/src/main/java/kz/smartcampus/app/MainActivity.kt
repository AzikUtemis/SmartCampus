package kz.smartcampus.app

import android.content.pm.ApplicationInfo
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kz.smartcampus.app.ai.AiChatMessage
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.FirestoreRoomOverride
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.RoomType
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StaffWorkloadSummary
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.TeachingLoadItem
import kz.smartcampus.app.data.UserRole
import kz.smartcampus.app.data.WorkloadAcknowledgmentDoc
import kz.smartcampus.app.navigation.AppNavGraph
import kz.smartcampus.app.navigation.Screen
import kz.smartcampus.app.ui.components.AppBottomBar
import kz.smartcampus.app.ui.screens.buildAiWelcomeMessage
import kz.smartcampus.app.ui.theme.SmartCampusTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initFirebaseAppCheck()
        enableEdgeToEdge()
        setContent {
            SmartCampusMainApp()
        }
    }

    private fun initFirebaseAppCheck() {
        try {
            FirebaseApp.initializeApp(this)
            val appCheck = FirebaseAppCheck.getInstance()
            val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (isDebuggable) {
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            } else {
                appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
            }
        } catch (_: Exception) {
            // Безопасное игнорирование повторной инициализации
        }
    }
}

private fun DocumentSnapshot.toBookingOrNull(): Booking? {
    return try {
        val id = getString("id") ?: id
        val roomId = getString("roomId") ?: return null
        val roomNumber = getLong("roomNumber")?.toInt() ?: return null
        val buildingStr = getString("building") ?: BuildingType.MAIN.name
        val building = BuildingType.values().firstOrNull { it.name == buildingStr } ?: BuildingType.MAIN
        val floor = getLong("floor")?.toInt() ?: 1
        val roomTypeStr = getString("roomType") ?: RoomType.LECTURE.name
        val roomType = RoomType.values().firstOrNull { it.name == roomTypeStr } ?: RoomType.LECTURE
        val dateKey = getString("dateKey") ?: return null
        val dateLabel = getString("dateLabel") ?: dateKey
        val startHour = getLong("startHour")?.toInt() ?: return null
        val duration = getLong("duration")?.toInt() ?: 1
        val statusStr = getString("status") ?: BookingStatus.ACTIVE.name
        val status = BookingStatus.values().firstOrNull { it.name == statusStr } ?: BookingStatus.ACTIVE
        val qrCode = getString("qrCode") ?: "ENU-${building.id.uppercase()}-$roomNumber"
        val actualCheckIn = getString("actualCheckIn")
        val actualCheckOut = getString("actualCheckOut")
        val notes = getString("notes") ?: ""
        val userId = getString("userId") ?: ""
        val startAt = getLong("startAt") ?: BookingTimeUtils.computeStartAtMillis(dateKey, startHour)
        val endAt = getLong("endAt") ?: (startAt + duration * 3_600_000L)
        val createdAt = getLong("createdAt") ?: 0L
        val modeStr = getString("mode") ?: BookingMode.PERSONAL.name
        val mode = BookingMode.values().firstOrNull { it.name == modeStr } ?: BookingMode.PERSONAL
        val rawMaxCapacity = getLong("maxCapacity")?.toInt()
        val canonicalRoom = SampleData.getRoomById(roomId)
        val isRoomMetadataConsistent = canonicalRoom != null &&
                canonicalRoom.number == roomNumber &&
                canonicalRoom.building == building &&
                canonicalRoom.floor == floor
        val maxCapacity = if (mode == BookingMode.OPEN) {
            if (isRoomMetadataConsistent && rawMaxCapacity != null) {
                SampleData.getVerifiedCapacity(roomId, rawMaxCapacity)
            } else {
                0
            }
        } else {
            rawMaxCapacity?.takeIf { it >= 0 } ?: 0
        }
        val participantIds = (get("participantIds") as? List<*>)
            ?.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
            ?.distinct()
            ?: emptyList()

        Booking(
            id = id,
            roomId = roomId,
            roomNumber = roomNumber,
            building = building,
            floor = floor,
            roomType = roomType,
            dateKey = dateKey,
            dateLabel = dateLabel,
            startHour = startHour,
            duration = duration,
            status = status,
            qrCode = qrCode,
            actualCheckIn = actualCheckIn,
            actualCheckOut = actualCheckOut,
            notes = notes,
            userId = userId,
            startAt = startAt,
            endAt = endAt,
            createdAt = createdAt,
            mode = mode,
            maxCapacity = maxCapacity,
            participantIds = participantIds
        )
    } catch (_: Exception) {
        null
    }
}

private fun DocumentSnapshot.toFirestoreRoomOverrideOrNull(): FirestoreRoomOverride? {
    return try {
        val roomId = getString("id")?.takeIf { it.isNotBlank() }
            ?: getString("roomId")?.takeIf { it.isNotBlank() }
            ?: id
        val buildingStr = getString("building")?.uppercase(Locale.ROOT) ?: BuildingType.FIT.name
        val building = BuildingType.values().firstOrNull { it.name == buildingStr } ?: BuildingType.FIT
        val floor = (get("floor") as? Number)?.toInt() ?: 1
        val number = (get("number") as? Number)?.toInt() ?: return null
        val capacity = (get("capacity") as? Number)?.toInt() ?: 30
        val pcsCount = (get("pcsCount") as? Number)?.toInt() ?: 0
        val hasProjector = getBoolean("hasProjector") ?: true
        val typeStr = getString("type")?.uppercase(Locale.ROOT) ?: RoomType.LECTURE.name
        val type = RoomType.values().firstOrNull { it.name == typeStr } ?: RoomType.LECTURE
        val isActive = getBoolean("isActive") != false

        FirestoreRoomOverride(
            id = roomId,
            building = building,
            floor = floor,
            number = number,
            capacity = capacity,
            pcsCount = pcsCount,
            hasProjector = hasProjector,
            type = type,
            isActive = isActive
        )
    } catch (_: Exception) {
        null
    }
}

private fun DocumentSnapshot.toPermanentScheduleOrNull(): PermanentScheduleSlot? {
    return try {
        val sessionId = getString("sessionId")?.takeIf { it.isNotBlank() } ?: id
        val semester = (get("semester") as? Number)?.toInt() ?: 1
        val dayOfWeek = (get("dayOfWeek") as? Number)?.toInt() ?: return null
        val dayName = getString("dayName") ?: ""
        val slotIndex = (get("slotIndex") as? Number)?.toInt() ?: 1
        val startHour = (get("startHour") as? Number)?.toInt() ?: return null
        val endHour = (get("endHour") as? Number)?.toInt() ?: (startHour + 1)
        val startMinute = (get("startMinute") as? Number)?.toInt() ?: 0
        val endMinute = (get("endMinute") as? Number)?.toInt() ?: 50
        val timeLabel = getString("timeLabel")?.takeIf { it.isNotBlank() }
            ?: String.format(Locale.US, "%02d:%02d - %02d:%02d", startHour, startMinute, startHour, endMinute)
        val roomId = getString("roomId")?.takeIf { it.isNotBlank() } ?: return null
        val building = getString("building") ?: "FIT"
        val floor = (get("floor") as? Number)?.toInt() ?: 1
        val roomNumber = (get("roomNumber") as? Number)?.toInt() ?: 0
        val roomCapacity = (get("roomCapacity") as? Number)?.toInt() ?: 0
        val roomPcsCount = (get("roomPcsCount") as? Number)?.toInt() ?: 0
        val roomType = getString("roomType") ?: ""
        val discipline = getString("discipline")?.takeIf { it.isNotBlank() } ?: return null
        val sessionType = getString("sessionType") ?: "lecture"
        val course = (get("course") as? Number)?.toInt() ?: 1
        val level = getString("level") ?: "bachelor"
        val groupName = getString("groupName") ?: ""
        val groupTokens = (get("groupTokens") as? List<*>)
            ?.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
            ?: emptyList()
        val subgroupIndex = (get("subgroupIndex") as? Number)?.toInt()
        val students = (get("students") as? Number)?.toInt() ?: 0
        val effectiveStudents = (get("effectiveStudents") as? Number)?.toInt() ?: students
        val teacher = getString("teacher") ?: ""
        val isLocked = getBoolean("isLocked") == true

        PermanentScheduleSlot(
            sessionId = sessionId,
            semester = semester,
            dayOfWeek = dayOfWeek,
            dayName = dayName,
            slotIndex = slotIndex,
            startHour = startHour,
            endHour = endHour,
            startMinute = startMinute,
            endMinute = endMinute,
            timeLabel = timeLabel,
            roomId = roomId,
            building = building,
            floor = floor,
            roomNumber = roomNumber,
            roomCapacity = roomCapacity,
            roomPcsCount = roomPcsCount,
            roomType = roomType,
            discipline = discipline,
            sessionType = sessionType,
            course = course,
            level = level,
            groupName = groupName,
            groupTokens = groupTokens,
            subgroupIndex = subgroupIndex,
            students = students,
            effectiveStudents = effectiveStudents,
            teacher = teacher,
            isLocked = isLocked
        )
    } catch (_: Exception) {
        null
    }
}

private fun DocumentSnapshot.toStaffSummaryOrNull(): StaffWorkloadSummary? {
    return try {
        val staffId = getString("id")?.takeIf { it.isNotBlank() } ?: id
        val fullName = getString("fullName")?.takeIf { it.isNotBlank() } ?: return null
        StaffWorkloadSummary(
            id = staffId,
            fullName = fullName,
            shortName = getString("shortName") ?: "",
            position = getString("position") ?: "",
            category = getString("category") ?: "main",
            fte = (get("fte") as? Number)?.toDouble() ?: 1.0,
            fteNorm = (get("fteNorm") as? Number)?.toDouble() ?: 0.0,
            autumnClassroom = (get("autumnClassroom") as? Number)?.toDouble() ?: 0.0,
            autumnNonClassroom = (get("autumnNonClassroom") as? Number)?.toDouble() ?: 0.0,
            autumnTotal = (get("autumnTotal") as? Number)?.toDouble() ?: 0.0,
            springClassroom = (get("springClassroom") as? Number)?.toDouble() ?: 0.0,
            springNonClassroom = (get("springNonClassroom") as? Number)?.toDouble() ?: 0.0,
            springTotal = (get("springTotal") as? Number)?.toDouble() ?: 0.0,
            totalCredits = (get("totalCredits") as? Number)?.toDouble() ?: 0.0,
            effectiveFte = (get("effectiveFte") as? Number)?.toDouble() ?: 0.0,
            overtimeCredits = (get("overtimeCredits") as? Number)?.toDouble() ?: 0.0,
            isOverloaded = getBoolean("isOverloaded") == true,
            email = getString("email")?.takeIf { it.isNotBlank() }
        )
    } catch (_: Exception) {
        null
    }
}

private fun DocumentSnapshot.toTeachingLoadOrNull(): TeachingLoadItem? {
    return try {
        val loadId = getString("id")?.takeIf { it.isNotBlank() } ?: id
        val discipline = getString("discipline")?.takeIf { it.isNotBlank() } ?: return null
        val rawAlloc = get("teacherAllocations") as? Map<*, *>
        val allocations = rawAlloc?.mapNotNull { (k, v) ->
            val key = (k as? String)?.takeIf { it.isNotBlank() }
            val num = (v as? Number)?.toDouble()
            if (key != null && num != null) key to num else null
        }?.toMap() ?: emptyMap()

        TeachingLoadItem(
            id = loadId,
            semester = (get("semester") as? Number)?.toInt() ?: 1,
            discipline = discipline,
            groupName = getString("groupName") ?: "",
            specialty = getString("specialty") ?: "",
            students = (get("students") as? Number)?.toInt() ?: 0,
            classroomCredits = (get("classroomCredits") as? Number)?.toDouble() ?: 0.0,
            nonClassroomCredits = (get("nonClassroomCredits") as? Number)?.toDouble() ?: 0.0,
            totalCredits = (get("totalCredits") as? Number)?.toDouble() ?: 0.0,
            teacherAllocations = allocations
        )
    } catch (_: Exception) {
        null
    }
}

private fun DocumentSnapshot.toWorkloadAckOrNull(): WorkloadAcknowledgmentDoc? {
    return try {
        val teacherId = getString("teacherId")?.takeIf { it.isNotBlank() } ?: id
        val status = getString("status")?.takeIf { it.isNotBlank() } ?: return null
        WorkloadAcknowledgmentDoc(
            teacherId = teacherId,
            teacherName = getString("teacherName") ?: "",
            status = status,
            comment = getString("comment") ?: "",
            updatedAt = (get("updatedAt") as? Number)?.toLong() ?: 0L,
            updatedByUid = getString("updatedByUid") ?: "",
            updatedByEmail = getString("updatedByEmail") ?: ""
        )
    } catch (_: Exception) {
        null
    }
}

@Composable
fun SmartCampusMainApp() {
    var isDarkTheme by rememberSaveable { mutableStateOf(true) }

    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUid = firebaseAuth.currentUser?.uid
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    // Профиль текущего студента
    var student by remember {
        val currentUser = auth.currentUser
        val initialProfile = if (currentUser != null) {
            val email = currentUser.email ?: ""
            val login = if (email.contains("@")) email.substringBefore("@") else email
            StudentProfile(
                name = currentUser.displayName?.takeIf { it.isNotBlank() } ?: login,
                studentId = if (login.isNotBlank()) "ENU-$login" else "",
                email = email,
                faculty = "Факультет информационных технологий",
                specialty = "Информационные системы",
                isTeacher = false
            )
        } else {
            StudentProfile()
        }
        mutableStateOf(initialProfile)
    }

    // Текущее системное время с автоматическим тикером раз в секунду и синхронизацией при возвращении из фона
    var currentTimeMs by remember { mutableLongStateOf(BookingTimeUtils.nowMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentTimeMs = BookingTimeUtils.nowMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1000L)
            currentTimeMs = BookingTimeUtils.nowMillis()
        }
    }

    // Реактивный список всех броней кампуса из Firestore
    val allCampusBookings = remember { mutableStateListOf<Booking>() }

    // Реактивные коллекции веб-админки (Спринт 3): rooms, permanent_schedules, staff, teaching_loads, workload_acknowledgments
    val firestoreRoomOverrides = remember { mutableStateMapOf<String, FirestoreRoomOverride>() }
    val permanentSchedules = remember { mutableStateListOf<PermanentScheduleSlot>() }
    val staffSummaries = remember { mutableStateListOf<StaffWorkloadSummary>() }
    val teachingLoads = remember { mutableStateListOf<TeachingLoadItem>() }
    var teacherAcknowledgment by remember { mutableStateOf<WorkloadAcknowledgmentDoc?>(null) }

    // Поднятое (hoisted) состояние истории AI-чата, сохраняющееся при переключении вкладок
    val aiChatMessages = remember { mutableStateListOf<AiChatMessage>() }

    val mergedRoomsById = remember(firestoreRoomOverrides.toMap()) {
        SampleData.mergeWithFirestoreRooms(firestoreRoomOverrides.toMap())
    }

    // Однократная безопасная активация роли TEACHER по инвайту teacher_invites/{email.lowercase()}
    fun checkAndActivateTeacherInvite(uid: String, rawEmail: String) {
        val emailLower = rawEmail.trim().lowercase(Locale.ROOT)
        if (emailLower.isBlank()) return
        firestore.collection("teacher_invites").document(emailLower).get()
            .addOnSuccessListener { inviteDoc ->
                if (!inviteDoc.exists()) return@addOnSuccessListener
                val invTeacherId = inviteDoc.getString("teacherId")?.trim().orEmpty()
                if (invTeacherId.isBlank()) return@addOnSuccessListener
                val invFullName = inviteDoc.getString("fullName")?.trim().orEmpty()

                val updates = mutableMapOf<String, Any>(
                    "role" to UserRole.TEACHER.name,
                    "isTeacher" to true,
                    "teacherId" to invTeacherId
                )
                if (invFullName.isNotBlank()) {
                    updates["name"] = invFullName
                }
                firestore.collection("users").document(uid)
                    .update(updates)
                    .addOnSuccessListener {
                        student = student.copy(
                            name = invFullName.ifBlank { student.name },
                            isTeacher = true,
                            role = UserRole.TEACHER.name,
                            teacherId = invTeacherId
                        )
                    }
            }
    }

    // Загрузка реального профиля из Firestore при запуске или смене пользователя
    LaunchedEffect(currentUid) {
        val uid = currentUid ?: return@LaunchedEffect
        firestore.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    val name = doc.getString("name") ?: auth.currentUser?.email?.substringBefore("@") ?: "Студент"
                    val studentId = doc.getString("studentId") ?: "ENU-${auth.currentUser?.email?.substringBefore("@") ?: ""}"
                    val faculty = doc.getString("faculty") ?: student.faculty
                    val specialty = doc.getString("specialty") ?: student.specialty
                    val email = doc.getString("email") ?: auth.currentUser?.email ?: ""
                    val docRole = doc.getString("role") ?: UserRole.STUDENT.name
                    val docTeacherId = doc.getString("teacherId") ?: ""
                    val isTeacher = (doc.getBoolean("isTeacher") == true) ||
                            (docRole == UserRole.TEACHER.name)
                    student = student.copy(
                        name = name,
                        studentId = studentId,
                        faculty = faculty,
                        specialty = specialty,
                        email = email,
                        isTeacher = isTeacher,
                        role = docRole,
                        teacherId = docTeacherId
                    )
                    if (docRole == UserRole.STUDENT.name && !isTeacher) {
                        checkAndActivateTeacherInvite(uid, auth.currentUser?.email ?: email)
                    }
                }
            }
    }

    // Синхронизация коллекций Firestore в реальном времени (bookings, rooms, permanent_schedules, staff, teaching_loads)
    DisposableEffect(currentUid) {
        val uid = currentUid
        if (uid == null) {
            allCampusBookings.clear()
            firestoreRoomOverrides.clear()
            permanentSchedules.clear()
            staffSummaries.clear()
            teachingLoads.clear()
            teacherAcknowledgment = null
            onDispose { }
        } else {
            val bookingsReg = firestore.collection("bookings")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { it.toBookingOrNull() }
                    allCampusBookings.clear()
                    allCampusBookings.addAll(parsed)
                }

            val roomsReg = firestore.collection("rooms")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { it.toFirestoreRoomOverrideOrNull() }
                    firestoreRoomOverrides.clear()
                    parsed.forEach { override ->
                        firestoreRoomOverrides[override.id] = override
                    }
                }

            val schedulesReg = firestore.collection("permanent_schedules")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { it.toPermanentScheduleOrNull() }
                    permanentSchedules.clear()
                    permanentSchedules.addAll(parsed)
                }

            val staffReg = firestore.collection("staff")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { it.toStaffSummaryOrNull() }
                    staffSummaries.clear()
                    staffSummaries.addAll(parsed)
                }

            val loadsReg = firestore.collection("teaching_loads")
                .addSnapshotListener { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    val parsed = snapshot.documents.mapNotNull { it.toTeachingLoadOrNull() }
                    teachingLoads.clear()
                    teachingLoads.addAll(parsed)
                }

            onDispose {
                bookingsReg.remove()
                roomsReg.remove()
                schedulesReg.remove()
                staffReg.remove()
                loadsReg.remove()
            }
        }
    }

    // Реактивная подписка на согласование педнагрузки текущего преподавателя (workload_acknowledgments/{teacherId})
    DisposableEffect(currentUid, student.isTeacher, student.teacherId) {
        val uid = currentUid
        val tid = student.teacherId.trim()
        if (uid == null || !student.isTeacher || tid.isBlank()) {
            teacherAcknowledgment = null
            onDispose { }
        } else {
            val ackReg = firestore.collection("workload_acknowledgments").document(tid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) return@addSnapshotListener
                    teacherAcknowledgment = if (snapshot != null && snapshot.exists()) {
                        snapshot.toWorkloadAckOrNull()
                    } else {
                        null
                    }
                }
            onDispose {
                ackReg.remove()
            }
        }
    }

    val resolvedTeacherStaffSummary = remember(
        student.isTeacher,
        student.teacherId,
        student.email,
        student.name,
        staffSummaries.toList()
    ) {
        if (!student.isTeacher) {
            null
        } else {
            val byId = student.teacherId.takeIf { it.isNotBlank() }?.let { tid ->
                staffSummaries.firstOrNull { it.id == tid }
            }
            val byEmail = student.email.takeIf { it.isNotBlank() }?.let { em ->
                staffSummaries.firstOrNull { it.email?.equals(em.trim(), ignoreCase = true) == true }
            }
            val byName = student.name.takeIf { it.isNotBlank() }?.let { nm ->
                staffSummaries.firstOrNull { it.fullName.equals(nm.trim(), ignoreCase = true) }
            }
            byId ?: byEmail ?: byName
        }
    }

    val resolvedTeacherLoads = remember(
        student.isTeacher,
        resolvedTeacherStaffSummary,
        student.name,
        teachingLoads.toList()
    ) {
        if (!student.isTeacher) {
            emptyList()
        } else {
            val matchName = resolvedTeacherStaffSummary?.fullName?.trim().orEmpty()
            val profileName = student.name.trim()
            teachingLoads.filter { load ->
                load.teacherAllocations.keys.any { key ->
                    (matchName.isNotBlank() && key.equals(matchName, ignoreCase = true)) ||
                        (profileName.isNotBlank() && key.equals(profileName, ignoreCase = true))
                }
            }
        }
    }

    // Все бронирования пользователя: созданные им (userId == uid) + открытые брони, к которым присоединился
    val userInvolvedBookings = remember(allCampusBookings.toList(), currentUid) {
        val uid = currentUid ?: return@remember emptyList<Booking>()
        allCampusBookings.filter { it.userId == uid || it.isParticipant(uid) }
    }

    // Только актуальные активные бронирования (endAt > currentTimeMs)
    val activeBookings = remember(userInvolvedBookings, currentTimeMs) {
        userInvolvedBookings
            .filter { it.isEffectiveActive(currentTimeMs) }
            .sortedBy { it.startAt }
    }

    // История бронирований (завершенные, отмененные или просроченные endAt <= currentTimeMs)
    val historyBookings = remember(userInvolvedBookings, currentTimeMs) {
        userInvolvedBookings
            .filter { !it.isEffectiveActive(currentTimeMs) }
            .sortedByDescending { it.startAt }
    }

    // Статистика студента: активные брони и фактически использованные часы (только начавшиеся/завершенные)
    LaunchedEffect(userInvolvedBookings, activeBookings, currentTimeMs) {
        val uid = currentUid ?: return@LaunchedEffect
        val myCreated = userInvolvedBookings.filter { it.userId == uid }
        val usedHours = myCreated
            .filter { it.status != BookingStatus.CANCELLED && it.startAt <= currentTimeMs }
            .sumOf { it.duration }
            .toDouble()

        student = student.copy(
            activeBookingsCount = activeBookings.size,
            totalHoursUsed = usedHours
        )
    }

    val initialRoute = remember {
        if (auth.currentUser != null) Screen.Dashboard.route else Screen.Auth.route
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: initialRoute

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    SmartCampusTheme(darkTheme = isDarkTheme) {
        Scaffold(
            bottomBar = {
                if (currentRoute != Screen.Auth.route) {
                    AppBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { screen ->
                            val targetRoute = if (screen is Screen.MapBooking) {
                                Screen.MapBooking.createRoute()
                            } else {
                                screen.route
                            }
                            navController.navigate(targetRoute) {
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
                    allCampusBookings = allCampusBookings,
                    activeBookings = activeBookings,
                    historyBookings = historyBookings,
                    roomsById = mergedRoomsById,
                    permanentSchedules = permanentSchedules,
                    teacherStaffSummary = resolvedTeacherStaffSummary,
                    teacherLoads = resolvedTeacherLoads,
                    teacherAcknowledgment = teacherAcknowledgment,
                    aiChatMessages = aiChatMessages,
                    onClearAiChat = {
                        aiChatMessages.clear()
                        aiChatMessages.add(buildAiWelcomeMessage(student))
                    },
                    onSubmitWorkloadAck = { status, comment ->
                        val uid = auth.currentUser?.uid
                        val tid = student.teacherId.trim()
                        if (uid == null || !student.isTeacher || tid.isBlank()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Профиль преподавателя не привязан к teacherId")
                            }
                            return@AppNavGraph
                        }
                        if (status != "CONFIRMED" && status != "CHANGE_REQUESTED") {
                            return@AppNavGraph
                        }
                        val teacherName = resolvedTeacherStaffSummary?.fullName?.takeIf { it.isNotBlank() }
                            ?: student.name
                        val payload = mapOf(
                            "teacherId" to tid,
                            "teacherName" to teacherName,
                            "status" to status,
                            "comment" to comment.trim(),
                            "updatedAt" to BookingTimeUtils.nowMillis(),
                            "updatedByUid" to uid,
                            "updatedByEmail" to (auth.currentUser?.email ?: student.email)
                        )
                        firestore.collection("workload_acknowledgments").document(tid)
                            .set(payload)
                            .addOnSuccessListener {
                                val msg = if (status == "CONFIRMED") {
                                    "Педнагрузка подтверждена (CONFIRMED)"
                                } else {
                                    "Запрос на корректировку отправлен методисту"
                                }
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                            .addOnFailureListener { e ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(e.message ?: "Ошибка сохранения статуса нагрузки")
                                }
                            }
                    },
                    isDarkTheme = isDarkTheme,
                    currentTimeMs = currentTimeMs,
                    onToggleTheme = { newTheme ->
                        isDarkTheme = newTheme
                    },
                    onAuthSuccess = { user ->
                        val uid = auth.currentUser?.uid
                        currentUid = uid
                        aiChatMessages.clear()
                        student = StudentProfile(
                            name = user.name,
                            studentId = user.studentId,
                            faculty = student.faculty,
                            specialty = if (user.group.isNotBlank()) "Группа ${user.group}" else student.specialty,
                            email = user.email,
                            isTeacher = user.role == UserRole.TEACHER,
                            role = user.role.name,
                            teacherId = user.teacherId
                        )
                        if (uid != null) {
                            firestore.collection("users").document(uid).get()
                                .addOnSuccessListener { doc ->
                                    if (doc.exists()) {
                                        val docRole = doc.getString("role") ?: user.role.name
                                        val docTeacherId = doc.getString("teacherId") ?: user.teacherId
                                        val isTeacher = (doc.getBoolean("isTeacher") == true) ||
                                                (docRole == UserRole.TEACHER.name)
                                        val emailVal = doc.getString("email") ?: user.email
                                        student = student.copy(
                                            name = doc.getString("name") ?: user.name,
                                            studentId = doc.getString("studentId") ?: user.studentId,
                                            faculty = doc.getString("faculty") ?: student.faculty,
                                            specialty = doc.getString("specialty") ?: student.specialty,
                                            email = emailVal,
                                            isTeacher = isTeacher,
                                            role = docRole,
                                            teacherId = docTeacherId
                                        )
                                        if (docRole == UserRole.STUDENT.name && !isTeacher) {
                                            checkAndActivateTeacherInvite(uid, auth.currentUser?.email ?: emailVal)
                                        }
                                    }
                                }
                        }
                    },
                    onUpdateProfile = { updated ->
                        student = updated
                        val uid = auth.currentUser?.uid
                        if (uid != null) {
                            firestore.collection("users").document(uid)
                                .update(
                                    mapOf(
                                        "name" to updated.name,
                                        "faculty" to updated.faculty,
                                        "specialty" to updated.specialty
                                    )
                                )
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar("Профиль жаңартылды / Профиль студента обновлен")
                        }
                    },
                    onSignOut = {
                        auth.signOut()
                        currentUid = null
                        student = StudentProfile()
                        allCampusBookings.clear()
                        aiChatMessages.clear()
                        teacherAcknowledgment = null
                        navController.navigate(Screen.Auth.route) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                        scope.launch {
                            snackbarHostState.showSnackbar("Жүйеден сәтті шықтыңыз / Вы вышли из системы")
                        }
                    },
                    startDestination = initialRoute,
                    onAddBooking = { newBooking, onResult ->
                        val uid = auth.currentUser?.uid
                        if (uid == null) {
                            onResult(Result.failure(IllegalStateException("Сессия не найдена. Войдите заново.")))
                            return@AppNavGraph
                        }

                        val now = BookingTimeUtils.nowMillis()
                        if (newBooking.startAt <= now) {
                            onResult(Result.failure(IllegalStateException("Нельзя забронировать аудиторию в прошлом времени")))
                            return@AppNavGraph
                        }

                        val targetRoom = mergedRoomsById[newBooking.roomId] ?: SampleData.getRoomById(newBooking.roomId)
                        if (targetRoom == null ||
                            targetRoom.number != newBooking.roomNumber ||
                            targetRoom.building != newBooking.building ||
                            targetRoom.floor != newBooking.floor
                        ) {
                            onResult(Result.failure(IllegalStateException("Аудитория не найдена в справочнике кампуса")))
                            return@AppNavGraph
                        }

                        if (!targetRoom.isActive) {
                            onResult(Result.failure(IllegalStateException("Аудитория ${newBooking.roomNumber} временно закрыта на ремонт")))
                            return@AppNavGraph
                        }

                        val defaultSem = BookingTimeUtils.resolveDefaultSemester(newBooking.startAt)
                        val activeSemSchedules = if (permanentSchedules.any { it.semester == defaultSem }) {
                            permanentSchedules.filter { it.semester == defaultSem }
                        } else {
                            permanentSchedules.toList()
                        }
                        val bookingDayOfWeek = BookingTimeUtils.getIsoDayOfWeek(newBooking.dateKey)
                        val conflictingClass = activeSemSchedules.firstOrNull {
                            it.roomId == newBooking.roomId &&
                                it.overlaps(bookingDayOfWeek, newBooking.startHour, newBooking.duration)
                        }
                        if (conflictingClass != null) {
                            onResult(
                                Result.failure(
                                    IllegalStateException(
                                        "В это время идёт занятие по расписанию: ${conflictingClass.discipline} (${conflictingClass.groupName})"
                                    )
                                )
                            )
                            return@AppNavGraph
                        }

                        val canonicalCapacity = SampleData.getVerifiedCapacity(newBooking.roomId)
                        if (newBooking.mode == BookingMode.OPEN && canonicalCapacity < 2) {
                            onResult(Result.failure(IllegalStateException("Вместимость не настроена")))
                            return@AppNavGraph
                        }

                        val userRef = firestore.collection("users").document(uid)
                        val roomRef = firestore.collection("rooms").document(newBooking.roomId)
                        val bookingRef = firestore.collection("bookings").document(newBooking.id)
                        val slotRefs = (0 until newBooking.duration).map { offset ->
                            val hourSlot = BookingTimeUtils.computeHourSlot(newBooking.startAt, offset)
                            firestore.collection("room_slots").document("${newBooking.roomId}_$hourSlot")
                        }
                        val weekSlot = BookingTimeUtils.computeWeekSlot(newBooking.startAt)
                        val weekLockRef = firestore.collection("room_slots").document("WEEK_${uid}_$weekSlot")

                        firestore.runTransaction { transaction ->
                            val userSnap = transaction.get(userRef)
                            val isTeacher = (userSnap.getBoolean("isTeacher") == true) ||
                                    (userSnap.getString("role") == UserRole.TEACHER.name)

                            if (!isTeacher && newBooking.duration > 1) {
                                throw IllegalStateException("Студентам доступно бронирование максимум на 60 минут")
                            }
                            if (isTeacher && (newBooking.duration < 1 || newBooking.duration > 3)) {
                                throw IllegalStateException("Преподавателям доступно бронирование до 180 минут")
                            }

                            val verifiedOpenCapacity = if (newBooking.mode == BookingMode.OPEN) {
                                val roomSnap = transaction.get(roomRef)
                                val firestoreRoomCap = if (roomSnap.exists()) roomSnap.getLong("capacity")?.toInt() else null
                                val verified = SampleData.getVerifiedCapacity(newBooking.roomId, firestoreRoomCap)
                                if (verified < 2) {
                                    throw IllegalStateException("Вместимость не настроена")
                                }
                                verified
                            } else {
                                0
                            }

                            val slotSnaps = slotRefs.map { transaction.get(it) }
                            if (slotSnaps.any { it.exists() }) {
                                throw IllegalStateException("Аудитория ${newBooking.roomNumber} уже забронирована на это время")
                            }

                            if (!isTeacher) {
                                val weekSnap = transaction.get(weekLockRef)
                                if (weekSnap.exists()) {
                                    throw IllegalStateException("Лимит для студентов: не более 1 бронирования в неделю")
                                }
                            }

                            val createdAt = BookingTimeUtils.nowMillis()

                            slotRefs.forEachIndexed { offset, ref ->
                                val hourSlot = BookingTimeUtils.computeHourSlot(newBooking.startAt, offset)
                                transaction.set(
                                    ref,
                                    mapOf(
                                        "slotId" to ref.id,
                                        "roomId" to newBooking.roomId,
                                        "userId" to uid,
                                        "bookingId" to newBooking.id,
                                        "hourSlot" to hourSlot,
                                        "startAt" to (newBooking.startAt + offset * 3_600_000L),
                                        "endAt" to (newBooking.startAt + (offset + 1) * 3_600_000L),
                                        "createdAt" to createdAt
                                    )
                                )
                            }

                            if (!isTeacher) {
                                transaction.set(
                                    weekLockRef,
                                    mapOf(
                                        "slotId" to weekLockRef.id,
                                        "userId" to uid,
                                        "bookingId" to newBooking.id,
                                        "weekSlot" to weekSlot,
                                        "createdAt" to createdAt
                                    )
                                )
                            }

                            transaction.set(
                                bookingRef,
                                mapOf(
                                    "id" to newBooking.id,
                                    "roomId" to newBooking.roomId,
                                    "roomNumber" to targetRoom.number,
                                    "building" to targetRoom.building.name,
                                    "floor" to targetRoom.floor,
                                    "roomType" to targetRoom.type.name,
                                    "userId" to uid,
                                    "userName" to student.name,
                                    "dateKey" to newBooking.dateKey,
                                    "dateLabel" to newBooking.dateLabel,
                                    "startHour" to newBooking.startHour,
                                    "duration" to newBooking.duration,
                                    "startAt" to newBooking.startAt,
                                    "endAt" to newBooking.endAt,
                                    "status" to BookingStatus.ACTIVE.name,
                                    "createdAt" to createdAt,
                                    "qrCode" to newBooking.qrCode,
                                    "actualCheckIn" to newBooking.actualCheckIn,
                                    "actualCheckOut" to newBooking.actualCheckOut,
                                    "notes" to newBooking.notes,
                                    "mode" to newBooking.mode.name,
                                    "maxCapacity" to verifiedOpenCapacity,
                                    "participantIds" to emptyList<String>()
                                )
                            )
                        }.addOnSuccessListener {
                            onResult(Result.success(Unit))
                            scope.launch {
                                snackbarHostState.showSnackbar("Бронь аудитории ${newBooking.roomNumber} (${newBooking.mode.title}) подтверждена!")
                            }
                        }.addOnFailureListener { e ->
                            val msg = e.message ?: "Ошибка бронирования"
                            onResult(Result.failure(IllegalStateException(msg)))
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                    onJoinOpenBooking = { booking, onResult ->
                        val uid = auth.currentUser?.uid
                        if (uid == null) {
                            onResult(Result.failure(IllegalStateException("Сессия не найдена. Войдите заново.")))
                            return@AppNavGraph
                        }

                        val bookingRef = firestore.collection("bookings").document(booking.id)
                        firestore.runTransaction { transaction ->
                            val bookingSnap = transaction.get(bookingRef)
                            if (!bookingSnap.exists()) {
                                throw IllegalStateException("Бронирование не найдено")
                            }
                            val statusStr = bookingSnap.getString("status") ?: ""
                            if (statusStr != BookingStatus.ACTIVE.name) {
                                throw IllegalStateException("Эта бронь уже не активна")
                            }
                            val modeStr = bookingSnap.getString("mode") ?: BookingMode.PERSONAL.name
                            if (modeStr != BookingMode.OPEN.name) {
                                throw IllegalStateException("К личной брони (Жеке бронь) нельзя присоединиться")
                            }
                            val ownerId = bookingSnap.getString("userId") ?: ""
                            if (ownerId == uid) {
                                throw IllegalStateException("Вы уже являетесь создателем этой открытой брони")
                            }
                            val endAt = bookingSnap.getLong("endAt") ?: 0L
                            if (endAt <= BookingTimeUtils.nowMillis()) {
                                throw IllegalStateException("Время этой открытой брони уже завершилось")
                            }
                            val roomId = bookingSnap.getString("roomId") ?: ""
                            val roomNumber = bookingSnap.getLong("roomNumber")?.toInt() ?: -1
                            val buildingStr = bookingSnap.getString("building") ?: ""
                            val floor = bookingSnap.getLong("floor")?.toInt() ?: -1
                            val canonicalRoom = SampleData.getRoomById(roomId)
                            if (canonicalRoom == null ||
                                canonicalRoom.number != roomNumber ||
                                canonicalRoom.building.name != buildingStr ||
                                canonicalRoom.floor != floor
                            ) {
                                throw IllegalStateException("Вместимость не настроена")
                            }

                            val docMaxCapacity = bookingSnap.getLong("maxCapacity")?.toInt()
                            val roomSnap = transaction.get(firestore.collection("rooms").document(roomId))
                            val firestoreRoomCap = if (roomSnap.exists()) roomSnap.getLong("capacity")?.toInt() else null
                            val verifiedCapacity = SampleData.getVerifiedCapacity(roomId, docMaxCapacity)
                            if (verifiedCapacity < 2 || (firestoreRoomCap != null && firestoreRoomCap != verifiedCapacity)) {
                                throw IllegalStateException("Вместимость не настроена")
                            }

                            val rawParticipants = (bookingSnap.get("participantIds") as? List<*>)
                                ?.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
                                ?: emptyList()
                            val currentParticipants = rawParticipants.distinct()

                            if (uid in currentParticipants) {
                                throw IllegalStateException("Вы уже присоединились к этой открытой брони")
                            }
                            if (1 + currentParticipants.size >= verifiedCapacity) {
                                throw IllegalStateException("Свободных мест больше нет ($verifiedCapacity / $verifiedCapacity)")
                            }

                            transaction.update(bookingRef, "participantIds", currentParticipants + uid)
                        }.addOnSuccessListener {
                            onResult(Result.success(Unit))
                            scope.launch {
                                snackbarHostState.showSnackbar("Вы присоединились к открытой брони ауд. ${booking.roomNumber}!")
                            }
                        }.addOnFailureListener { e ->
                            val msg = e.message ?: "Ошибка присоединения к открытой брони"
                            onResult(Result.failure(IllegalStateException(msg)))
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                    onLeaveOpenBooking = { booking, onResult ->
                        val uid = auth.currentUser?.uid
                        if (uid == null) {
                            onResult(Result.failure(IllegalStateException("Сессия не найдена. Войдите заново.")))
                            return@AppNavGraph
                        }

                        val bookingRef = firestore.collection("bookings").document(booking.id)
                        firestore.runTransaction { transaction ->
                            val bookingSnap = transaction.get(bookingRef)
                            if (!bookingSnap.exists()) {
                                throw IllegalStateException("Бронирование не найдено")
                            }
                            val statusStr = bookingSnap.getString("status") ?: ""
                            if (statusStr != BookingStatus.ACTIVE.name) {
                                throw IllegalStateException("Эта бронь уже не активна")
                            }
                            val modeStr = bookingSnap.getString("mode") ?: BookingMode.PERSONAL.name
                            if (modeStr != BookingMode.OPEN.name) {
                                throw IllegalStateException("Это не открытая бронь")
                            }
                            val endAt = bookingSnap.getLong("endAt") ?: 0L
                            if (endAt <= BookingTimeUtils.nowMillis()) {
                                throw IllegalStateException("Время этой открытой брони уже завершилось")
                            }
                            val currentParticipants = (bookingSnap.get("participantIds") as? List<*>)
                                ?.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
                                ?.distinct()
                                ?: emptyList()

                            if (uid !in currentParticipants) {
                                throw IllegalStateException("Вы не числитесь среди участников этой брони")
                            }

                            transaction.update(
                                bookingRef,
                                "participantIds",
                                currentParticipants.filterNot { it == uid }
                            )
                        }.addOnSuccessListener {
                            onResult(Result.success(Unit))
                            scope.launch {
                                snackbarHostState.showSnackbar("Вы вышли из открытой брони ауд. ${booking.roomNumber}")
                            }
                        }.addOnFailureListener { e ->
                            val msg = e.message ?: "Ошибка выхода из открытой брони"
                            onResult(Result.failure(IllegalStateException(msg)))
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                    onCancelBooking = { booking, onResult ->
                        val uid = auth.currentUser?.uid
                        if (uid == null) {
                            onResult(Result.failure(IllegalStateException("Необходима авторизация")))
                            return@AppNavGraph
                        }

                        if (booking.startAt <= BookingTimeUtils.nowMillis()) {
                            val msg = "Нельзя отменить уже начавшееся или прошедшее бронирование"
                            onResult(Result.failure(IllegalStateException(msg)))
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                            return@AppNavGraph
                        }

                        val bookingRef = firestore.collection("bookings").document(booking.id)
                        val slotRefs = (0 until booking.duration).map { offset ->
                            val hourSlot = BookingTimeUtils.computeHourSlot(booking.startAt, offset)
                            firestore.collection("room_slots").document("${booking.roomId}_$hourSlot")
                        }
                        val weekSlot = BookingTimeUtils.computeWeekSlot(booking.startAt)
                        val weekLockRef = firestore.collection("room_slots").document("WEEK_${uid}_$weekSlot")

                        firestore.runTransaction { transaction ->
                            val bookingSnap = transaction.get(bookingRef)
                            if (!bookingSnap.exists()) {
                                throw IllegalStateException("Бронирование не найдено")
                            }
                            if (bookingSnap.getString("userId") != uid) {
                                throw IllegalStateException("Нет прав для отмены чужого бронирования")
                            }
                            if (bookingSnap.getString("status") != BookingStatus.ACTIVE.name) {
                                throw IllegalStateException("Бронирование уже не активно")
                            }

                            val slotSnaps = slotRefs.map { transaction.get(it) }
                            val weekSnap = transaction.get(weekLockRef)

                            transaction.update(bookingRef, "status", BookingStatus.CANCELLED.name)

                            slotSnaps.forEach { snap ->
                                if (snap.exists() && snap.getString("bookingId") == booking.id) {
                                    transaction.delete(snap.reference)
                                }
                            }
                            if (weekSnap.exists() && weekSnap.getString("bookingId") == booking.id) {
                                transaction.delete(weekLockRef)
                            }
                        }.addOnSuccessListener {
                            onResult(Result.success(Unit))
                            scope.launch {
                                snackbarHostState.showSnackbar("Бронирование кабинета ${booking.roomNumber} отменено, слот освобожден")
                            }
                        }.addOnFailureListener { e ->
                            val msg = e.message ?: "Ошибка отмены бронирования"
                            onResult(Result.failure(IllegalStateException(msg)))
                            scope.launch {
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                    onCheckIn = { booking, time ->
                        firestore.collection("bookings").document(booking.id)
                            .update(
                                mapOf(
                                    "actualCheckIn" to time,
                                    "status" to BookingStatus.IN_PROGRESS.name
                                )
                            )
                            .addOnSuccessListener {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Дверь открыта в $time. Check-in зафиксирован.")
                                }
                            }
                    },
                    onCheckOut = { booking, time ->
                        firestore.collection("bookings").document(booking.id)
                            .update(
                                mapOf(
                                    "actualCheckOut" to time,
                                    "status" to BookingStatus.COMPLETED.name
                                )
                            )
                            .addOnSuccessListener {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Дверь закрыта в $time. Бронирование завершено.")
                                }
                            }
                    }
                )
            }
        }
    }
}
