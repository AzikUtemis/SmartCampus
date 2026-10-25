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
    val notes: String = ""
) {
    val timeSlotLabel: String
        get() = String.format("%02d:00 – %02d:00", startHour, startHour + duration)
}

data class StudentProfile(
    val name: String = "Өтеміс Азамат",
    val studentId: String = "ENU-2104-098",
    val faculty: String = "Факультет информационных технологий",
    val specialty: String = "Информационные системы (IS-31)",
    val email: String = "student@enu.kz",
    val isTeacher: Boolean = false,
    val activeBookingsCount: Int = 2,
    val totalHoursUsed: Double = 18.5
)

enum class UserRole(val title: String) {
    STUDENT("Студент"),
    TEACHER("Преподаватель")
}

/** Данные пользователя, возвращаемые после успешной авторизации. */
data class UserData(
    val name: String = "Өтеміс Азамат",
    val email: String = "student@enu.kz",
    val role: UserRole = UserRole.STUDENT,
    val group: String = "",
    val studentId: String = ""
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
