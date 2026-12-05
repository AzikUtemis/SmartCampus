package kz.smartcampus.app.data

import androidx.annotation.DrawableRes

enum class BuildingType(
    val id: String,
    val title: String,
    val shortTitle: String,
    val address: String,
    val floors: Int,
    @DrawableRes val imageRes: Int,
    val description: String
) {
    MAIN(
        id = "main",
        title = "Главный корпус (Главка)",
        shortTitle = "Главка",
        address = "ул. Сатпаева, 2",
        floors = 4,
        imageRes = kz.smartcampus.app.R.drawable.img_building_main,
        description = "Ректорат, актовые залы, исторические аудитории и кафедры естественных наук."
    ),
    FIT(
        id = "fit",
        title = "Факультет Информационных Технологий",
        shortTitle = "ФИТ",
        address = "ул. Пушкина, 11",
        floors = 7,
        imageRes = kz.smartcampus.app.R.drawable.img_building_fit,
        description = "Лаборатории искусственного интеллекта, компьютерные классы и хакатон-зоны."
    ),
    LIBRARY(
        id = "library",
        title = "Научная библиотека «Отырар»",
        shortTitle = "Библиотека",
        address = "ул. Кажымукана, 13",
        floors = 3,
        imageRes = kz.smartcampus.app.R.drawable.img_building_library,
        description = "Тихие читальные залы, коворкинги, мультимедиа-залы и переговорные комнаты."
    )
}

enum class RoomType(val title: String, val badge: String) {
    LECTURE("Лекционная аудитория", "Лекторий"),
    COMPUTER_LAB("Компьютерный класс", "IT-класс"),
    DEAN_OFFICE("Рабочий кабинет деканата", "Офис"),
    READING_HALL("Читальный зал / Коворкинг", "Коворкинг"),
    LABORATORY("Научная лаборатория", "Лаборатория")
}

data class RoomBounds(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
)

data class Room(
    val id: String,
    val number: Int,
    val building: BuildingType,
    val floor: Int,
    val type: RoomType,
    val seats: Int,
    val computers: Int,
    val sockets: Int,
    val extensions: Int,
    val hasProjector: Boolean = true,
    val hasAirConditioning: Boolean = true,
    val isActive: Boolean = true,
    val scheduledHours: Set<Int>,
    val photos: List<Int>,
    val bounds: RoomBounds
)

enum class BookingStatus(val title: String) {
    ACTIVE("Активна"),
    IN_PROGRESS("Идет сейчас"),
    COMPLETED("Завершена"),
    CANCELLED("Отменена")
}

enum class BookingMode(val title: String, val subtitle: String) {
    PERSONAL("Жеке бронь", "Личная бронь (без присоединения)"),
    OPEN("Ашық бронь", "Открытая бронь (тихая учёба и работа)")
}

data class Booking(
    val id: String,
    val roomId: String,
    val roomNumber: Int,
    val building: BuildingType,
    val floor: Int,
    val roomType: RoomType,
    val dateKey: String,
    val dateLabel: String,
    val startHour: Int,
    val duration: Int,
    val status: BookingStatus = BookingStatus.ACTIVE,
    val qrCode: String = "ENU-${building.id.uppercase()}-$roomNumber",
    val actualCheckIn: String? = null,
    val actualCheckOut: String? = null,
    val notes: String = "",
    val userId: String = "",
    val startAt: Long = BookingTimeUtils.computeStartAtMillis(dateKey, startHour),
    val endAt: Long = BookingTimeUtils.computeStartAtMillis(dateKey, startHour) + duration * 3_600_000L,
    val createdAt: Long = 0L,
    val mode: BookingMode = BookingMode.PERSONAL,
    val maxCapacity: Int = 0,
    val participantIds: List<String> = emptyList()
) {
    val timeSlotLabel: String
        get() = String.format("%02d:00 – %02d:00", startHour, startHour + duration)

    val hasConfiguredCapacity: Boolean
        get() = maxCapacity > 0

    val totalParticipantsCount: Int
        get() = 1 + participantIds.distinct().size

    val availableSeats: Int
        get() = if (hasConfiguredCapacity) (maxCapacity - totalParticipantsCount).coerceAtLeast(0) else 0

    val isFull: Boolean
        get() = !hasConfiguredCapacity || totalParticipantsCount >= maxCapacity

    fun isParticipant(uid: String?): Boolean =
        !uid.isNullOrBlank() && uid in participantIds

    fun canUserJoin(uid: String?, nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        mode == BookingMode.OPEN &&
                status == BookingStatus.ACTIVE &&
                endAt > nowMs &&
                !uid.isNullOrBlank() &&
                uid != userId &&
                !isParticipant(uid) &&
                hasConfiguredCapacity &&
                !isFull

    fun canUserLeave(uid: String?, nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        mode == BookingMode.OPEN &&
                status == BookingStatus.ACTIVE &&
                endAt > nowMs &&
                isParticipant(uid)

    fun isOccupyingRoom(): Boolean =
        status == BookingStatus.ACTIVE || status == BookingStatus.IN_PROGRESS

    fun overlaps(intervalStartMs: Long, intervalEndMs: Long): Boolean =
        startAt < intervalEndMs && endAt > intervalStartMs

    fun isExpired(nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        (status == BookingStatus.ACTIVE || status == BookingStatus.IN_PROGRESS) && endAt <= nowMs

    fun isUpcoming(nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        status == BookingStatus.ACTIVE && startAt > nowMs

    fun isCurrent(nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        (status == BookingStatus.ACTIVE || status == BookingStatus.IN_PROGRESS) &&
                startAt <= nowMs && nowMs < endAt

    fun isEffectiveActive(nowMs: Long = BookingTimeUtils.nowMillis()): Boolean =
        (status == BookingStatus.ACTIVE || status == BookingStatus.IN_PROGRESS) && endAt > nowMs

    fun displayStatusTitle(nowMs: Long = BookingTimeUtils.nowMillis()): String = when {
        status == BookingStatus.CANCELLED -> "Отменена"
        status == BookingStatus.COMPLETED -> "Завершена"
        isExpired(nowMs) -> "Время бронирования истекло"
        isCurrent(nowMs) -> if (actualCheckIn != null) "Идет сейчас" else "Идет сейчас (ожидает входа)"
        else -> "Активна"
    }
}

object BookingTimeUtils {
    val ASTANA_TZ: java.util.TimeZone = java.util.TimeZone.getTimeZone("Asia/Astana").let { tz ->
        if (tz.rawOffset == 5 * 3_600_000) tz else java.util.TimeZone.getTimeZone("GMT+05:00")
    }
    private val RU_LOCALE = java.util.Locale.forLanguageTag("ru")

    fun nowMillis(): Long = System.currentTimeMillis()

    fun computeStartAtMillis(dateKey: String, startHour: Int): Long {
        return try {
            val parts = dateKey.split("-")
            val cal = java.util.Calendar.getInstance(ASTANA_TZ)
            cal.clear()
            if (parts.size == 3) {
                cal.set(
                    parts[0].toInt(),
                    parts[1].toInt() - 1,
                    parts[2].toInt(),
                    startHour,
                    0,
                    0
                )
                cal.set(java.util.Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        } catch (_: Exception) {
            0L
        }
    }

    fun computeHourSlot(startAtMillis: Long, hourOffset: Int = 0): Long =
        (startAtMillis / 3_600_000L) + hourOffset

    fun computeWeekSlot(startAtMillis: Long): Long =
        (startAtMillis + 277_200_000L) / 604_800_000L

    fun getUpcomingDays(count: Int = 7): List<Pair<String, String>> {
        val baseCal = java.util.Calendar.getInstance(ASTANA_TZ)
        val keyFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = ASTANA_TZ
        }
        val shortDateFmt = java.text.SimpleDateFormat("dd MMM", RU_LOCALE).apply {
            timeZone = ASTANA_TZ
        }
        val dayFmt = java.text.SimpleDateFormat("EEE, dd MMM", RU_LOCALE).apply {
            timeZone = ASTANA_TZ
        }
        return List(count) { offset ->
            val cal = (baseCal.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.DAY_OF_MONTH, offset)
            }
            val key = keyFmt.format(cal.time)
            val label = when (offset) {
                0 -> "Сегодня, ${shortDateFmt.format(cal.time)}"
                1 -> "Завтра, ${shortDateFmt.format(cal.time)}"
                else -> dayFmt.format(cal.time).replaceFirstChar { it.titlecase(RU_LOCALE) }
            }
            Pair(key, label)
        }
    }

    fun formatDateLabel(dateKey: String, fallback: String = dateKey): String {
        val upcoming = getUpcomingDays(2)
        if (upcoming.isNotEmpty() && upcoming[0].first == dateKey) return upcoming[0].second
        if (upcoming.size > 1 && upcoming[1].first == dateKey) return upcoming[1].second
        val ms = computeStartAtMillis(dateKey, 12)
        if (ms <= 0L) return fallback
        val fmt = java.text.SimpleDateFormat("dd MMM yyyy", RU_LOCALE).apply {
            timeZone = ASTANA_TZ
        }
        return fmt.format(java.util.Date(ms))
    }

    fun defaultInitialDayAndHour(): Pair<Int, Int> {
        val cal = java.util.Calendar.getInstance(ASTANA_TZ)
        val currentHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val nextHour = currentHour + 1
        return if (nextHour <= 19) {
            Pair(0, nextHour.coerceAtLeast(8))
        } else {
            Pair(1, 10)
        }
    }

    /** Возвращает день недели в формате 1..7 (1 = Пн ... 6 = Сб, 7 = Вс) по дате yyyy-MM-dd в Asia/Astana. */
    fun getIsoDayOfWeek(dateKey: String): Int {
        val ms = computeStartAtMillis(dateKey, 12)
        if (ms <= 0L) return 1
        val cal = java.util.Calendar.getInstance(ASTANA_TZ).apply { timeInMillis = ms }
        return when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.MONDAY -> 1
            java.util.Calendar.TUESDAY -> 2
            java.util.Calendar.WEDNESDAY -> 3
            java.util.Calendar.THURSDAY -> 4
            java.util.Calendar.FRIDAY -> 5
            java.util.Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    /** Определяет текущий учебный семестр по календарю: сентябрь–январь -> 1, февраль–август -> 2. */
    fun resolveDefaultSemester(nowMs: Long = nowMillis()): Int {
        val cal = java.util.Calendar.getInstance(ASTANA_TZ).apply { timeInMillis = nowMs }
        val month = cal.get(java.util.Calendar.MONTH)
        return if (month >= java.util.Calendar.SEPTEMBER || month == java.util.Calendar.JANUARY) 1 else 2
    }

    /** Находит ближайший dateKey из списка ближайших 7 дней для заданного дня недели (1..6). */
    fun nextDateKeyForDayOfWeek(
        dayOfWeek: Int,
        upcomingDays: List<Pair<String, String>> = getUpcomingDays(7)
    ): String? = upcomingDays.firstOrNull { getIsoDayOfWeek(it.first) == dayOfWeek }?.first
}

data class FirestoreRoomOverride(
    val id: String,
    val building: BuildingType,
    val floor: Int,
    val number: Int,
    val capacity: Int,
    val pcsCount: Int,
    val hasProjector: Boolean = true,
    val type: RoomType = RoomType.LECTURE,
    val isActive: Boolean = true
)

/** Занятие постоянного расписания из коллекции permanent_schedules/{slotId} (100% совместимо с admin-web AssignedSlot). */
data class PermanentScheduleSlot(
    val sessionId: String,
    val semester: Int,
    val dayOfWeek: Int,
    val dayName: String,
    val slotIndex: Int,
    val startHour: Int,
    val endHour: Int,
    val startMinute: Int,
    val endMinute: Int,
    val timeLabel: String,
    val roomId: String,
    val building: String,
    val floor: Int,
    val roomNumber: Int,
    val roomCapacity: Int = 0,
    val roomPcsCount: Int = 0,
    val roomType: String = "",
    val discipline: String,
    val sessionType: String,
    val course: Int = 1,
    val level: String = "bachelor",
    val groupName: String,
    val groupTokens: List<String> = emptyList(),
    val subgroupIndex: Int? = null,
    val students: Int = 0,
    val effectiveStudents: Int = 0,
    val teacher: String,
    val isLocked: Boolean = false
) {
    val sessionTypeTitle: String
        get() = when (sessionType.lowercase(java.util.Locale.ROOT)) {
            "lecture" -> "Лекция"
            "practice" -> "Практика"
            "lab" -> "Лаб."
            else -> sessionType
        }

    val sessionBadge: String
        get() = if (subgroupIndex != null && subgroupIndex > 0) {
            "$sessionTypeTitle • п/$subgroupIndex"
        } else {
            sessionTypeTitle
        }

    fun overlaps(targetDayOfWeek: Int, reqStartHour: Int, reqDuration: Int): Boolean {
        if (dayOfWeek != targetDayOfWeek) return false
        val effectiveEnd = if (endHour > startHour) endHour else (startHour + 1)
        return startHour < (reqStartHour + reqDuration) && effectiveEnd > reqStartHour
    }
}

/** Сводка ставки и кредитов преподавателя из коллекции staff/{teacherId}. */
data class StaffWorkloadSummary(
    val id: String,
    val fullName: String,
    val shortName: String = "",
    val position: String = "",
    val category: String = "main",
    val fte: Double = 1.0,
    val fteNorm: Double = 0.0,
    val autumnClassroom: Double = 0.0,
    val autumnNonClassroom: Double = 0.0,
    val autumnTotal: Double = 0.0,
    val springClassroom: Double = 0.0,
    val springNonClassroom: Double = 0.0,
    val springTotal: Double = 0.0,
    val totalCredits: Double = 0.0,
    val effectiveFte: Double = 0.0,
    val overtimeCredits: Double = 0.0,
    val isOverloaded: Boolean = false,
    val email: String? = null
)

/** Элемент нагрузки дисциплины из коллекции teaching_loads/{loadId}. */
data class TeachingLoadItem(
    val id: String,
    val semester: Int = 1,
    val discipline: String = "",
    val groupName: String = "",
    val specialty: String = "",
    val students: Int = 0,
    val classroomCredits: Double = 0.0,
    val nonClassroomCredits: Double = 0.0,
    val totalCredits: Double = 0.0,
    val teacherAllocations: Map<String, Double> = emptyMap()
)

/** Документ согласования педнагрузки из коллекции workload_acknowledgments/{teacherId}. */
data class WorkloadAcknowledgmentDoc(
    val teacherId: String,
    val teacherName: String,
    val status: String, // "CONFIRMED" | "CHANGE_REQUESTED"
    val comment: String = "",
    val updatedAt: Long = 0L,
    val updatedByUid: String = "",
    val updatedByEmail: String = ""
)

data class StudentProfile(
    val name: String = "",
    val studentId: String = "",
    val faculty: String = "Факультет информационных технологий",
    val specialty: String = "Информационные системы",
    val email: String = "",
    val isTeacher: Boolean = false,
    val role: String = UserRole.STUDENT.name,
    val teacherId: String = "",
    val activeBookingsCount: Int = 0,
    val totalHoursUsed: Double = 0.0
)

enum class UserRole(val title: String) {
    STUDENT("Студент"),
    TEACHER("Преподаватель")
}

/** Данные пользователя, возвращаемые после успешной авторизации. */
data class UserData(
    val name: String = "",
    val email: String = "",
    val role: UserRole = UserRole.STUDENT,
    val group: String = "",
    val studentId: String = "",
    val teacherId: String = ""
)

/**
 * Возвращает инициалы: первые буквы первых двух слов имени в верхнем регистре.
 * "Өтеміс Азамат" -> "ӨА"; одно слово -> одна буква.
 */
fun getInitials(name: String): String =
    name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().toString() }
        .uppercase(java.util.Locale.ROOT)
