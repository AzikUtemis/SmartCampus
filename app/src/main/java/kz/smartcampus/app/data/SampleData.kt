package kz.smartcampus.app.data

import kz.smartcampus.app.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object SampleData {

    val sampleStudentProfile = StudentProfile(
        name = "Өтеміс Азамат",
        studentId = "ENU-2104-098",
        faculty = "Факультет информационных технологий",
        specialty = "Информационные системы (IS-31)",
        email = "student@enu.kz"
    )

    val lecturePhotos = listOf(
        R.drawable.img_room_lecture_1,
        R.drawable.img_room_lecture_2,
        R.drawable.img_building_main
    )

    val labPhotos = listOf(
        R.drawable.img_room_lab_1,
        R.drawable.img_room_lab_2,
        R.drawable.img_building_fit
    )

    val officePhotos = listOf(
        R.drawable.img_room_office,
        R.drawable.img_room_lecture_2,
        R.drawable.img_building_main
    )

    val readingPhotos = listOf(
        R.drawable.img_room_reading,
        R.drawable.img_building_library,
        R.drawable.img_room_lecture_1
    )

    fun getPhotosForType(type: RoomType): List<Int> = when (type) {
        RoomType.LECTURE -> lecturePhotos
        RoomType.COMPUTER_LAB -> labPhotos
        RoomType.DEAN_OFFICE -> officePhotos
        RoomType.READING_HALL -> readingPhotos
        RoomType.LABORATORY -> labPhotos
    }

    /**
     * Генерирует помещения для этажа со схематической планировкой для Canvas (стиль 2ГИС).
     * Координаты нормализованы от 0 до 1000 по ширине и от 0 до 600 по высоте.
     */
    fun getRoomsFor(building: BuildingType, floor: Int): List<Room> {
        val rooms = mutableListOf<Room>()
        val baseNumber = floor * 100

        when (building) {
            BuildingType.MAIN -> {
                // Верхний ряд (северное крыло)
                val topNumbers = listOf(1, 3, 5, 7, 9, 11)
                val topWidth = 140f
                val topSpacing = 15f
                val startX = 50f
                topNumbers.forEachIndexed { idx, numOffset ->
                    val num = baseNumber + numOffset
                    val type = when {
                        num % 4 == 0 -> RoomType.DEAN_OFFICE
                        num % 3 == 0 -> RoomType.COMPUTER_LAB
                        else -> RoomType.LECTURE
                    }
                    rooms.add(
                        Room(
                            id = "MAIN-$num",
                            number = num,
                            building = building,
                            floor = floor,
                            type = type,
                            seats = 30 + (num % 5) * 10,
                            computers = if (type == RoomType.COMPUTER_LAB) 25 else 0,
                            sockets = 12 + (num % 4) * 4,
                            extensions = 2 + (num % 3),
                            scheduledHours = when (num % 3) {
                                0 -> setOf(9, 10, 14)
                                1 -> setOf(11, 12, 16)
                                else -> setOf(8, 13, 17)
                            },
                            photos = getPhotosForType(type),
                            bounds = RoomBounds(
                                x = startX + idx * (topWidth + topSpacing),
                                y = 50f,
                                width = topWidth,
                                height = 180f
                            )
                        )
                    )
                }

                // Нижний ряд (южное крыло)
                val bottomNumbers = listOf(2, 4, 6, 8, 10, 12)
                bottomNumbers.forEachIndexed { idx, numOffset ->
                    val num = baseNumber + numOffset
                    val type = when {
                        num % 5 == 0 -> RoomType.READING_HALL
                        num % 2 == 0 -> RoomType.LECTURE
                        else -> RoomType.LABORATORY
                    }
                    rooms.add(
                        Room(
                            id = "MAIN-$num",
                            number = num,
                            building = building,
                            floor = floor,
                            type = type,
                            seats = 24 + (num % 6) * 6,
                            computers = if (type == RoomType.COMPUTER_LAB) 20 else 0,
                            sockets = 10 + (num % 5) * 4,
                            extensions = 3,
                            scheduledHours = setOf(10, 11, 15),
                            photos = getPhotosForType(type),
                            bounds = RoomBounds(
                                x = startX + idx * (topWidth + topSpacing),
                                y = 350f,
                                width = topWidth,
                                height = 180f
                            )
                        )
                    )
                }
            }

            BuildingType.FIT -> {
                // ФИТ: упор на компьютерные классы и хакатон-зоны
                val topNumbers = listOf(1, 2, 3, 4, 5, 6)
                val topWidth = 140f
                val topSpacing = 15f
                val startX = 50f
                topNumbers.forEachIndexed { idx, numOffset ->
                    val num = baseNumber + numOffset
                    val type = if (numOffset % 2 == 1) RoomType.COMPUTER_LAB else RoomType.LABORATORY
                    rooms.add(
                        Room(
                            id = "FIT-$num",
                            number = num,
                            building = building,
                            floor = floor,
                            type = type,
                            seats = 28,
                            computers = 26,
                            sockets = 32,
                            extensions = 4,
                            scheduledHours = when (num % 4) {
                                0 -> setOf(9, 13, 14)
                                1 -> setOf(10, 11)
                                2 -> setOf(14, 15, 16)
                                else -> setOf(8, 12)
                            },
                            photos = getPhotosForType(type),
                            bounds = RoomBounds(
                                x = startX + idx * (topWidth + topSpacing),
                                y = 50f,
                                width = topWidth,
                                height = 180f
                            )
                        )
                    )
                }

                val bottomNumbers = listOf(7, 8, 9, 10, 11, 12)
                bottomNumbers.forEachIndexed { idx, numOffset ->
                    val num = baseNumber + numOffset
                    val type = when (numOffset) {
                        7, 8 -> RoomType.COMPUTER_LAB
                        9 -> RoomType.DEAN_OFFICE
                        else -> RoomType.LECTURE
                    }
                    rooms.add(
                        Room(
                            id = "FIT-$num",
                            number = num,
                            building = building,
                            floor = floor,
                            type = type,
                            seats = 36,
                            computers = if (type == RoomType.COMPUTER_LAB) 30 else 0,
                            sockets = 24,
                            extensions = 2,
                            scheduledHours = setOf(9, 12, 16),
                            photos = getPhotosForType(type),
                            bounds = RoomBounds(
                                x = startX + idx * (topWidth + topSpacing),
                                y = 350f,
                                width = topWidth,
                                height = 180f
                            )
                        )
                    )
                }
            }

            BuildingType.LIBRARY -> {
                // Библиотека: большие залы, тихие зоны и коворкинги
                val roomsData = listOf(
                    Triple(baseNumber + 1, RoomType.READING_HALL, RoomBounds(50f, 50f, 290f, 210f)),
                    Triple(baseNumber + 2, RoomType.COMPUTER_LAB, RoomBounds(360f, 50f, 270f, 210f)),
                    Triple(baseNumber + 3, RoomType.READING_HALL, RoomBounds(650f, 50f, 300f, 210f)),
                    Triple(baseNumber + 4, RoomType.DEAN_OFFICE, RoomBounds(50f, 340f, 200f, 190f)),
                    Triple(baseNumber + 5, RoomType.READING_HALL, RoomBounds(270f, 340f, 360f, 190f)),
                    Triple(baseNumber + 6, RoomType.LECTURE, RoomBounds(650f, 340f, 300f, 190f))
                )
                roomsData.forEach { (num, type, bounds) ->
                    rooms.add(
                        Room(
                            id = "LIB-$num",
                            number = num,
                            building = building,
                            floor = floor,
                            type = type,
                            seats = if (type == RoomType.READING_HALL) 50 else 24,
                            computers = if (type == RoomType.COMPUTER_LAB) 20 else 4,
                            sockets = 40,
                            extensions = 6,
                            scheduledHours = setOf(14, 15),
                            photos = getPhotosForType(type),
                            bounds = bounds
                        )
                    )
                }
            }
        }

        return rooms
    }

    val sampleActiveBookings = listOf(
        Booking(
            id = "b-active-1",
            roomId = "FIT-304",
            roomNumber = 304,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
            dateLabel = "Сегодня",
            startHour = 14,
            duration = 2,
            status = BookingStatus.ACTIVE,
            qrCode = "ENU-FIT-304",
            notes = "Хакатон по мобильной разработке Jetpack Compose"
        ),
        Booking(
            id = "b-active-2",
            roomId = "MAIN-214",
            roomNumber = 214,
            building = BuildingType.MAIN,
            floor = 2,
            roomType = RoomType.LECTURE,
            dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
                Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }.time
            ),
            dateLabel = "Завтра",
            startHour = 10,
            duration = 1,
            status = BookingStatus.ACTIVE,
            qrCode = "ENU-MAIN-214",
            notes = "Подготовка к защите курсового проекта"
        )
    )

    val sampleHistoryBookings = listOf(
        Booking(
            id = "b-hist-1",
            roomId = "FIT-208",
            roomNumber = 208,
            building = BuildingType.FIT,
            floor = 2,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = "2026-10-15",
            dateLabel = "15 окт",
            startHour = 12,
            duration = 2,
            status = BookingStatus.COMPLETED,
            qrCode = "ENU-FIT-208",
            actualCheckIn = "12:02",
            actualCheckOut = "13:58",
            notes = "Лабораторная работа по базам данных"
        ),
        Booking(
            id = "b-hist-2",
            roomId = "LIB-102",
            roomNumber = 102,
            building = BuildingType.LIBRARY,
            floor = 1,
            roomType = RoomType.READING_HALL,
            dateKey = "2026-10-12",
            dateLabel = "12 окт",
            startHour = 16,
            duration = 3,
            status = BookingStatus.COMPLETED,
            qrCode = "ENU-LIB-102",
            actualCheckIn = "16:10",
            actualCheckOut = "19:05",
            notes = "Подготовка к экзамену IELTS"
        ),
        Booking(
            id = "b-hist-3",
            roomId = "MAIN-403",
            roomNumber = 403,
            building = BuildingType.MAIN,
            floor = 4,
            roomType = RoomType.DEAN_OFFICE,
            dateKey = "2026-10-08",
            dateLabel = "08 окт",
            startHour = 15,
            duration = 1,
            status = BookingStatus.COMPLETED,
            qrCode = "ENU-MAIN-403",
            actualCheckIn = "15:00",
            actualCheckOut = "15:45",
            notes = "Согласование заявки на академическую мобильность"
        ),
        Booking(
            id = "b-hist-4",
            roomId = "FIT-412",
            roomNumber = 412,
            building = BuildingType.FIT,
            floor = 4,
            roomType = RoomType.LABORATORY,
            dateKey = "2026-10-02",
            dateLabel = "02 окт",
            startHour = 11,
            duration = 2,
            status = BookingStatus.COMPLETED,
            qrCode = "ENU-FIT-412",
            actualCheckIn = "11:05",
            actualCheckOut = "12:50",
            notes = "Тестирование нейросети на GPU-сервере"
        )
    )
}
