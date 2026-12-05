package kz.smartcampus.app.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.Room
import kz.smartcampus.app.data.RoomType
import kz.smartcampus.app.data.SampleData
import java.util.Locale
import java.util.UUID

enum class AiIntent {
    SEARCH_ROOMS,
    FIND_OPEN_BOOKINGS,
    CAMPUS_INFO,
    CLARIFY
}

enum class RoomAvailabilityKind {
    FREE,
    OPEN_JOINABLE,
    OWN_ACTIVE
}

data class RoomSearchCriteria(
    val rawQuery: String,
    val intent: AiIntent = AiIntent.SEARCH_ROOMS,
    val building: BuildingType? = null,
    val floor: Int? = null,
    val roomNumber: Int? = null,
    val roomTypes: Set<RoomType> = emptySet(),
    val minSeats: Int? = null,
    val needsComputers: Boolean = false,
    val minComputers: Int? = null,
    val minSockets: Int? = null,
    val needsProjector: Boolean = false,
    val needsAirConditioning: Boolean = false,
    val onlyOpenJoinable: Boolean = false,
    val dateKey: String,
    val dateLabel: String,
    val dateExplicitlySpecified: Boolean = false,
    val startHour: Int,
    val timeExplicitlySpecified: Boolean = false,
    val requestedDuration: Int = 1,
    val effectiveDuration: Int = 1,
    val durationCappedForStudent: Boolean = false
)

data class RoomRecommendation(
    val room: Room,
    val dateKey: String,
    val dateLabel: String,
    val startHour: Int,
    val duration: Int,
    val availabilityKind: RoomAvailabilityKind,
    val openBooking: Booking? = null,
    val availableSeatsInOpen: Int = 0,
    val maxCapacityInOpen: Int = 0,
    val equipmentSummary: List<String>
) {
    val timeSlotLabel: String
        get() = String.format(Locale.US, "%02d:00 – %02d:00", startHour, startHour + duration)
}

data class AiMapFilter(
    val building: BuildingType?,
    val floor: Int?,
    val dateKey: String,
    val startHour: Int,
    val duration: Int,
    val totalCount: Int
)

data class DeterministicSearchResult(
    val criteria: RoomSearchCriteria,
    val freeRooms: List<RoomRecommendation>,
    val openJoinableRooms: List<RoomRecommendation>,
    val totalFreeMatchingCount: Int,
    val totalOpenMatchingCount: Int,
    val hasStudentWeeklyLimitConflict: Boolean,
    val requestedRoomBusyStatus: String? = null,
    val clarificationHint: String? = null
) {
    val totalMatchingRoomsCount: Int
        get() = when {
            criteria.onlyOpenJoinable || criteria.intent == AiIntent.FIND_OPEN_BOOKINGS ->
                if (totalOpenMatchingCount > 0) totalOpenMatchingCount else totalFreeMatchingCount
            else ->
                totalOpenMatchingCount + totalFreeMatchingCount
        }

    val isTargetedQuery: Boolean
        get() = criteria.roomNumber != null || totalMatchingRoomsCount <= 2

    val combinedRecommendations: List<RoomRecommendation>
        get() {
            val limit = if (isTargetedQuery) 2 else 3
            return when {
                criteria.onlyOpenJoinable || criteria.intent == AiIntent.FIND_OPEN_BOOKINGS ->
                    (openJoinableRooms.take(limit) + freeRooms).distinctBy { it.room.id }.take(limit)
                hasStudentWeeklyLimitConflict && openJoinableRooms.isNotEmpty() ->
                    (openJoinableRooms.take(2) + freeRooms).distinctBy { it.room.id }.take(limit)
                else ->
                    (openJoinableRooms.take(1) + freeRooms).distinctBy { it.room.id }.take(limit)
            }
        }
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val recommendations: List<RoomRecommendation> = emptyList(),
    val suggestedFollowUps: List<String> = emptyList(),
    val aiEngineBadge: String? = null,
    val errorBanner: String? = null,
    val showAllOnMapFilter: AiMapFilter? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

object CampusRoomSearchEngine {

    val quickPromptExamples: List<String> = listOf(
        "Свободные компьютерные классы в ФИТ на сегодня",
        "Есть ли открытые брони (Ашық бронь), чтобы присоединиться?",
        "Тихий читальный зал в Библиотеке на завтра в 14:00",
        "Лекционная аудитория с проектором на 40 человек в Главном корпусе",
        "Кабинет с розетками и ПК на 3 этаже ФИТ",
        "Какие лимиты бронирования для студентов и преподавателей?"
    )

    fun buildEquipmentList(room: Room): List<String> = buildList {
        if (room.computers > 0) {
            add("${room.computers} ПК (Core i7)")
        }
        if (room.hasProjector) {
            add("Проектор / Экран")
        }
        add("${room.sockets} розеток")
        if (room.extensions > 0) {
            add("${room.extensions} удлин.")
        }
        if (room.hasAirConditioning) {
            add("Кондиционер")
        }
        if (room.type == RoomType.READING_HALL) {
            add("Тихая зона • Wi-Fi 6")
        }
    }

    /**
     * Детерминированный парсер пользовательского запроса на русском языке.
     */
    fun parseQuery(
        query: String,
        isTeacher: Boolean,
        upcomingDays: List<Pair<String, String>> = BookingTimeUtils.getUpcomingDays(7),
        defaultDayAndHour: Pair<Int, Int> = BookingTimeUtils.defaultInitialDayAndHour()
    ): RoomSearchCriteria {
        val ruLocale = Locale.forLanguageTag("ru")
        val q = query.trim().lowercase(ruLocale)
        val safeDays = if (upcomingDays.isNotEmpty()) upcomingDays else listOf("2026-11-08" to "Сегодня")

        // 1. Определение корпуса
        val building: BuildingType? = when {
            q.contains("фит") || q.contains("fit") || q.contains("пушкин") ||
                q.contains("информационн") || q.contains("ит-корпус") || q.contains("айти") -> BuildingType.FIT
            q.contains("библиотек") || q.contains("отырар") || q.contains("кажымукан") ||
                q.contains("library") -> BuildingType.LIBRARY
            q.contains("главк") || q.contains("главн") || q.contains("сатпаев") ||
                q.contains("main") -> BuildingType.MAIN
            else -> null
        }

        // 2. Определение конкретного номера кабинета (например, 304, 101, 113, 414)
        val roomNumRegex = Regex("""(?:кабинет|аудитори[яюие]|комнат[ауые]|зал|лаб\w*|№|#)\s*([1-7](?:0[1-9]|1[0-9]|2[0-9]))\b|\b([1-7](?:0[1-9]|1[0-9]|2[0-9]))\s*(?:кабинет|аудитори|комнат)""")
        val standaloneRoomRegex = Regex("""\b([1-7](?:0[1-9]|1[0-9]|2[0-9]))\b""")
        val explicitRoomMatch = roomNumRegex.find(q)
        val roomNumber: Int? = explicitRoomMatch?.let {
            (it.groupValues[1].ifEmpty { it.groupValues[2] }).toIntOrNull()
        } ?: run {
            // Только если не предшествует слово "на X человек/мест"
            val m = standaloneRoomRegex.find(q)
            val candidate = m?.groupValues?.get(1)?.toIntOrNull()
            if (candidate != null && !q.contains("$candidate чел") && !q.contains("$candidate мест")) {
                candidate
            } else null
        }

        // 3. Определение этажа
        val floorRegex = Regex("""([1-7])\s*(?:-й|-го|-м|-ом)?\s*этаж|этаж\s*([1-7])""")
        val parsedFloor = floorRegex.find(q)?.let {
            (it.groupValues[1].ifEmpty { it.groupValues[2] }).toIntOrNull()
        } ?: roomNumber?.let { it / 100 }

        // 4. Определение типа аудитории и оборудования
        val roomTypes = mutableSetOf<RoomType>()
        var needsComputers = false
        var minComputers: Int? = null
        var minSockets: Int? = null
        var needsProjector = false
        var needsAirConditioning = false

        if (q.contains("компьютер") || q.contains("пк") || q.contains("pc") ||
            q.contains("it-класс") || q.contains("айти") || q.contains("программир") || q.contains("core i7")
        ) {
            needsComputers = true
            roomTypes.add(RoomType.COMPUTER_LAB)
        }
        val pcCountMatch = Regex("""(\d{1,2})\s*(?:пк|компьютер\w*)""").find(q)
        if (pcCountMatch != null) {
            minComputers = pcCountMatch.groupValues[1].toIntOrNull()
            needsComputers = true
        }

        if (q.contains("проектор") || q.contains("экран") || q.contains("презентац") || q.contains("интерактивн") || q.contains("доск")) {
            needsProjector = true
        }
        if (q.contains("розетк") || q.contains("зарядк") || q.contains("удлинител") || q.contains("ноутбук")) {
            val socketMatch = Regex("""(\d{1,2})\s*розет""").find(q)
            minSockets = socketMatch?.groupValues?.get(1)?.toIntOrNull() ?: 16
        }
        if (q.contains("кондиционер") || q.contains("прохлад") || q.contains("вентиляц")) {
            needsAirConditioning = true
        }
        if (q.contains("тих") || q.contains("читальн") || q.contains("коворкинг") || q.contains("шумоизоляц")) {
            roomTypes.add(RoomType.READING_HALL)
        }
        if (q.contains("лекци") || q.contains("лекторий") || q.contains("поток")) {
            roomTypes.add(RoomType.LECTURE)
        }
        if (q.contains("лаборатор") || q.contains("научн") || q.contains("хакатон")) {
            roomTypes.add(RoomType.LABORATORY)
        }
        if (q.contains("деканат") || q.contains("офис")) {
            roomTypes.add(RoomType.DEAN_OFFICE)
        }

        // 5. Вместимость
        val seatsRegex = Regex("""(?:на|для|от|минимум|вместимост\w*)\s*(\d{1,3})\s*(?:чел\w*|мест\w*|студент\w*|участник\w*)|(\d{1,3})\s*(?:мест\w*|человек|студент\w*)""")
        val minSeats = seatsRegex.find(q)?.let {
            (it.groupValues[1].ifEmpty { it.groupValues[2] }).toIntOrNull()
        }

        // 6. Открытые бронирования (Ашық бронь)
        val mentionsOpen = q.contains("ашық") || q.contains("ашык") ||
            q.contains("открыт") || q.contains("присоедин") ||
            q.contains("совместн") || q.contains("без лимит") || q.contains("к кому")

        // 7. Дата
        var dayIndex = defaultDayAndHour.first.coerceIn(0, safeDays.lastIndex)
        var dateExplicit = false
        when {
            q.contains("послезавтра") -> {
                dayIndex = 2.coerceAtMost(safeDays.lastIndex)
                dateExplicit = true
            }
            q.contains("завтра") -> {
                dayIndex = 1.coerceAtMost(safeDays.lastIndex)
                dateExplicit = true
            }
            q.contains("сегодня") || q.contains("сейчас") || q.contains("текущ") -> {
                dayIndex = 0
                dateExplicit = true
            }
            else -> {
                val weekdayTokens = listOf(
                    "пн" to listOf("понедельник", "в пн"),
                    "вт" to listOf("вторник", "во вт"),
                    "ср" to listOf("сред", "в ср"),
                    "чт" to listOf("четверг", "в чт"),
                    "пт" to listOf("пятниц", "в пт"),
                    "сб" to listOf("суббот", "в сб"),
                    "вс" to listOf("воскресень", "в вс")
                )
                for ((shortDay, words) in weekdayTokens) {
                    if (words.any { q.contains(it) }) {
                        val foundIdx = safeDays.indexOfFirst {
                            it.second.lowercase(ruLocale).startsWith(shortDay)
                        }
                        if (foundIdx >= 0) {
                            dayIndex = foundIdx
                            dateExplicit = true
                        }
                        break
                    }
                }
            }
        }
        val selectedDateKey = safeDays[dayIndex].first
        val selectedDateLabel = safeDays[dayIndex].second

        // 8. Время начала и длительность
        var startHour = defaultDayAndHour.second.coerceIn(8, 19)
        var timeExplicit = false
        var requestedDuration = 1

        val rangeMatch = Regex("""(?:с\s*)?(\d{1,2})(?::00)?\s*(?:до|[-–—])\s*(\d{1,2})(?::00)?""").find(q)
        val singleHourMatch = Regex("""(?:в|на|к|с)\s*(\d{1,2})(?::00|\s*час\w*)|\b(\d{1,2}):00\b""").find(q)

        if (rangeMatch != null) {
            val h1 = rangeMatch.groupValues[1].toIntOrNull()
            val h2 = rangeMatch.groupValues[2].toIntOrNull()
            if (h1 != null && h1 in 8..19) {
                startHour = h1
                timeExplicit = true
                if (h2 != null && h2 > h1) {
                    requestedDuration = (h2 - h1).coerceIn(1, 6)
                }
            }
        } else if (singleHourMatch != null) {
            val h = (singleHourMatch.groupValues[1].ifEmpty { singleHourMatch.groupValues[2] }).toIntOrNull()
            if (h != null && h in 8..19) {
                startHour = h
                timeExplicit = true
            }
        } else {
            when {
                q.contains("утром") || q.contains("с утра") -> {
                    startHour = 9
                    timeExplicit = true
                }
                q.contains("после обеда") || q.contains("днем") || q.contains("днём") || q.contains("в обед") -> {
                    startHour = 14
                    timeExplicit = true
                }
                q.contains("вечером") || q.contains("под вечер") -> {
                    startHour = 17
                    timeExplicit = true
                }
            }
        }

        // Проверка явного указания длительности ("на 2 часа", "на 3 часа", "120 минут")
        val durationHoursMatch = Regex("""на\s*(\d)\s*час|(\d)\s*часа""").find(q)
        if (durationHoursMatch != null) {
            val d = (durationHoursMatch.groupValues[1].ifEmpty { durationHoursMatch.groupValues[2] }).toIntOrNull()
            if (d != null && d >= 1) {
                requestedDuration = d
            }
        } else if (q.contains("120 мин")) {
            requestedDuration = 2
        } else if (q.contains("180 мин")) {
            requestedDuration = 3
        }

        val maxAllowedDuration = if (isTeacher) 3 else 1
        val effectiveDuration = requestedDuration
            .coerceIn(1, maxAllowedDuration)
            .coerceAtMost((20 - startHour).coerceAtLeast(1))
        val durationCappedForStudent = !isTeacher && requestedDuration > 1

        // 9. Определение намерения (Intent)
        val isGreetingOnly = q in setOf(
            "привет", "здравствуйте", "здравствуй", "салем", "сәлем",
            "помощь", "help", "старт", "start", "что ты умеешь", "кто ты", "ассистент"
        )
        val isFaqQuestion = (q.contains("как работает") || q.contains("какие лимит") ||
            q.contains("правила") || q.contains("что такое ашық") || q.contains("что такое жеке") ||
            q.contains("чем отличается") || q.contains("сколько раз в неделю") ||
            q.contains("как отменить") || q.contains("qr") || q.contains("сканер")) &&
            !q.contains("найди") && !q.contains("покажи") && !q.contains("свободн") && roomNumber == null

        val hasAnySearchFilter = building != null || parsedFloor != null || roomNumber != null ||
            roomTypes.isNotEmpty() || minSeats != null || needsComputers || minSockets != null ||
            needsProjector || needsAirConditioning || mentionsOpen || dateExplicit || timeExplicit ||
            q.contains("свободн") || q.contains("найди") || q.contains("покажи") ||
            q.contains("кабинет") || q.contains("аудитори") || q.contains("комнат") ||
            q.contains("зал") || q.contains("где ") || q.contains("какие ")

        val intent = when {
            isGreetingOnly -> AiIntent.CLARIFY
            isFaqQuestion -> AiIntent.CAMPUS_INFO
            mentionsOpen -> AiIntent.FIND_OPEN_BOOKINGS
            hasAnySearchFilter -> AiIntent.SEARCH_ROOMS
            else -> AiIntent.CLARIFY
        }

        return RoomSearchCriteria(
            rawQuery = query,
            intent = intent,
            building = building,
            floor = parsedFloor,
            roomNumber = roomNumber,
            roomTypes = roomTypes,
            minSeats = minSeats,
            needsComputers = needsComputers,
            minComputers = minComputers,
            minSockets = minSockets,
            needsProjector = needsProjector,
            needsAirConditioning = needsAirConditioning,
            onlyOpenJoinable = mentionsOpen,
            dateKey = selectedDateKey,
            dateLabel = selectedDateLabel,
            dateExplicitlySpecified = dateExplicit,
            startHour = startHour,
            timeExplicitlySpecified = timeExplicit,
            requestedDuration = requestedDuration,
            effectiveDuration = effectiveDuration,
            durationCappedForStudent = durationCappedForStudent
        )
    }

    /**
     * Полностью детерминированный поиск аудиторий по реальным моделям SampleData и Firestore-бронированиям.
     * ИИ никогда не выдумывает аудитории и не влияет на расчёт доступности.
     */
    fun searchRooms(
        criteria: RoomSearchCriteria,
        allBookings: List<Booking>,
        currentUserId: String?,
        isTeacher: Boolean,
        nowMs: Long = BookingTimeUtils.nowMillis(),
        roomsById: Map<String, Room> = SampleData.allRoomsById,
        permanentSchedules: List<PermanentScheduleSlot> = emptyList()
    ): DeterministicSearchResult {
        val intervalStartMs = BookingTimeUtils.computeStartAtMillis(criteria.dateKey, criteria.startHour)
        val intervalEndMs = intervalStartMs + criteria.effectiveDuration * 3_600_000L
        val targetDayOfWeek = BookingTimeUtils.getIsoDayOfWeek(criteria.dateKey)
        val defaultSemester = BookingTimeUtils.resolveDefaultSemester(nowMs)
        val activeSchedules = if (permanentSchedules.any { it.semester == defaultSemester }) {
            permanentSchedules.filter { it.semester == defaultSemester }
        } else {
            permanentSchedules
        }

        // Проверка недельного лимита студента на создание новой брони
        val targetWeekSlot = BookingTimeUtils.computeWeekSlot(intervalStartMs)
        val hasStudentWeeklyLimitConflict = !isTeacher && !currentUserId.isNullOrBlank() &&
            allBookings.any {
                it.userId == currentUserId &&
                    it.status != BookingStatus.CANCELLED &&
                    BookingTimeUtils.computeWeekSlot(it.startAt) == targetWeekSlot
            }

        // Активные бронирования и пары постоянного расписания на выбранный интервал
        val overlappingBookings = allBookings.filter {
            it.isOccupyingRoom() && it.overlaps(intervalStartMs, intervalEndMs)
        }
        val overlappingSchedules = activeSchedules.filter {
            it.overlaps(targetDayOfWeek, criteria.startHour, criteria.effectiveDuration)
        }

        // Если запросили конкретный кабинет, проверим его статус сразу (ремонт, расписание пар, бронь)
        var requestedRoomBusyStatus: String? = null
        if (criteria.roomNumber != null) {
            val matchingNumberRooms = roomsById.values.filter {
                it.number == criteria.roomNumber &&
                    (criteria.building == null || it.building == criteria.building)
            }
            if (matchingNumberRooms.isEmpty()) {
                requestedRoomBusyStatus = "Кабинет №${criteria.roomNumber} не найден в схеме корпусов SmartCampus."
            } else {
                val busyDescriptions = matchingNumberRooms.mapNotNull { r ->
                    if (!r.isActive) {
                        "Кабинет ${r.number} (${r.building.shortTitle}) временно закрыт на ремонт и недоступен."
                    } else {
                        val sched = overlappingSchedules.firstOrNull { it.roomId == r.id }
                        if (sched != null) {
                            "В кабинете ${r.number} (${r.building.shortTitle}) в ${sched.timeLabel} идёт занятие по расписанию: «${sched.discipline}» (${sched.sessionBadge}), группа ${sched.groupName}, преп. ${sched.teacher}."
                        } else {
                            val b = overlappingBookings.firstOrNull { it.roomId == r.id }
                            if (b != null) {
                                val isOwn = currentUserId != null && (b.userId == currentUserId || b.isParticipant(currentUserId))
                                when {
                                    isOwn -> "Кабинет ${r.number} (${r.building.shortTitle}) в ${b.timeSlotLabel} уже забронирован вами."
                                    b.canUserJoin(currentUserId, nowMs) ->
                                        "Кабинет ${r.number} (${r.building.shortTitle}) в ${b.timeSlotLabel} открыт в режиме «Ашық бронь» (свободно ${b.availableSeats} из ${b.maxCapacity} мест — можно присоединиться!)."
                                    else -> "Кабинет ${r.number} (${r.building.shortTitle}) занят в интервале ${b.timeSlotLabel}."
                                }
                            } else null
                        }
                    }
                }
                if (busyDescriptions.isNotEmpty()) {
                    requestedRoomBusyStatus = busyDescriptions.joinToString(" ")
                }
            }
        }

        // Фильтрация аудиторий по характеристикам (исключаем кабинеты на ремонте isActive == false)
        val candidateRooms = roomsById.values.filter { room ->
            room.isActive &&
                (criteria.building == null || room.building == criteria.building) &&
                (criteria.floor == null || room.floor == criteria.floor) &&
                (criteria.roomNumber == null || room.number == criteria.roomNumber) &&
                (criteria.roomTypes.isEmpty() || room.type in criteria.roomTypes) &&
                (criteria.minSeats == null || room.seats >= criteria.minSeats) &&
                (!criteria.needsComputers || room.computers > 0) &&
                (criteria.minComputers == null || room.computers >= criteria.minComputers) &&
                (criteria.minSockets == null || room.sockets >= criteria.minSockets) &&
                (!criteria.needsProjector || room.hasProjector) &&
                (!criteria.needsAirConditioning || room.hasAirConditioning)
        }

        val freeRecs = mutableListOf<RoomRecommendation>()
        val openRecs = mutableListOf<RoomRecommendation>()

        // Также проверяем все активные OPEN-бронирования (на случай если пользователь просто спросил "где есть открытые брони?")
        val openBookingsPool = if (criteria.intent == AiIntent.FIND_OPEN_BOOKINGS && !criteria.timeExplicitlySpecified) {
            allBookings.filter {
                it.canUserJoin(currentUserId, nowMs) &&
                    (!criteria.dateExplicitlySpecified || it.dateKey == criteria.dateKey)
            }
        } else {
            overlappingBookings.filter { it.canUserJoin(currentUserId, nowMs) }
        }

        openBookingsPool.forEach { booking ->
            val room = roomsById[booking.roomId] ?: return@forEach
            if (!room.isActive) return@forEach
            val bDayOfWeek = BookingTimeUtils.getIsoDayOfWeek(booking.dateKey)
            val blockedBySchedule = activeSchedules.any {
                it.roomId == room.id && it.overlaps(bDayOfWeek, booking.startHour, booking.duration)
            }
            if (blockedBySchedule) return@forEach
            val matchesFilters = (criteria.building == null || room.building == criteria.building) &&
                (criteria.floor == null || room.floor == criteria.floor) &&
                (criteria.roomNumber == null || room.number == criteria.roomNumber) &&
                (criteria.roomTypes.isEmpty() || room.type in criteria.roomTypes) &&
                (criteria.minSeats == null || room.seats >= criteria.minSeats) &&
                (!criteria.needsComputers || room.computers > 0)
            if (matchesFilters) {
                openRecs.add(
                    RoomRecommendation(
                        room = room,
                        dateKey = booking.dateKey,
                        dateLabel = BookingTimeUtils.formatDateLabel(booking.dateKey, booking.dateLabel),
                        startHour = booking.startHour,
                        duration = booking.duration,
                        availabilityKind = RoomAvailabilityKind.OPEN_JOINABLE,
                        openBooking = booking,
                        availableSeatsInOpen = booking.availableSeats,
                        maxCapacityInOpen = booking.maxCapacity,
                        equipmentSummary = buildEquipmentList(room)
                    )
                )
            }
        }

        candidateRooms.forEach { room ->
            val roomBooking = overlappingBookings.firstOrNull { it.roomId == room.id }
            val scheduledLesson = overlappingSchedules.firstOrNull { it.roomId == room.id }
            if (roomBooking == null && scheduledLesson == null) {
                freeRecs.add(
                    RoomRecommendation(
                        room = room,
                        dateKey = criteria.dateKey,
                        dateLabel = criteria.dateLabel,
                        startHour = criteria.startHour,
                        duration = criteria.effectiveDuration,
                        availabilityKind = RoomAvailabilityKind.FREE,
                        equipmentSummary = buildEquipmentList(room)
                    )
                )
            }
        }

        // Сортировка: сначала наиболее подходящие по вместимости и компьютерам
        val sortedFree = freeRecs.sortedWith(
            compareByDescending<RoomRecommendation> { if (criteria.needsComputers) it.room.computers else 0 }
                .thenBy { it.room.building.ordinal }
                .thenBy { it.room.floor }
                .thenBy { it.room.number }
        )

        val sortedOpen = openRecs
            .distinctBy { it.openBooking?.id ?: it.room.id }
            .sortedBy { it.openBooking?.startAt ?: 0L }

        // Подсказка об уточнении параметров, если дата или время были выбраны по умолчанию
        val missingParts = buildList {
            if (!criteria.dateExplicitlySpecified) add("дату (выбрано: ${criteria.dateLabel})")
            if (!criteria.timeExplicitlySpecified) add("время (выбрано: ${String.format(Locale.US, "%02d:00", criteria.startHour)})")
            if (criteria.building == null && criteria.roomNumber == null) add("корпус (Главка, ФИТ или Библиотека)")
        }
        val clarificationHint = if (missingParts.isNotEmpty() && criteria.intent == AiIntent.SEARCH_ROOMS) {
            "По умолчанию проверен ближайший слот — вы можете уточнить ${missingParts.joinToString(", ")}."
        } else null

        return DeterministicSearchResult(
            criteria = criteria,
            freeRooms = sortedFree,
            openJoinableRooms = sortedOpen,
            totalFreeMatchingCount = sortedFree.size,
            totalOpenMatchingCount = sortedOpen.size,
            hasStudentWeeklyLimitConflict = hasStudentWeeklyLimitConflict,
            requestedRoomBusyStatus = requestedRoomBusyStatus,
            clarificationHint = clarificationHint
        )
    }

    /**
     * Формирует достоверный локальный ответ по результатам детерминированного поиска
     * (используется как основа и как надёжный fallback при отсутствии сети/квоты Gemini).
     */
    fun buildDeterministicReplyText(
        result: DeterministicSearchResult,
        isTeacher: Boolean
    ): String {
        val c = result.criteria

        if (c.intent == AiIntent.CLARIFY) {
            return buildString {
                appendLine("Здравствуйте! Я **AI-ассистент SmartCampus ЕНУ**.")
                appendLine()
                appendLine("Я помогу подобрать свободную аудиторию или открытую бронь по реальным данным кампуса. Напишите или уточните параметры:")
                appendLine("• **Корпус и этаж:** Главный корпус (Главка), ФИТ или Библиотека «Отырар»;")
                appendLine("• **Дата и время:** например, *«сегодня в 15:00»* или *«завтра с 10:00»*;")
                appendLine("• **Оборудование и вместимость:** ПК, проектор, розетки, тихая зона, число мест;")
                appendLine("• **Режим:** личная (*Жеке бронь*) или открытая для присоединения (*Ашық бронь*).")
            }.trim()
        }

        if (c.intent == AiIntent.CAMPUS_INFO) {
            return buildString {
                appendLine("**Правила и возможности SmartCampus ЕНУ:**")
                appendLine()
                appendLine("1. **Два режима бронирования:**")
                appendLine("   • **Жеке бронь (PERSONAL)** — личная бронь аудитории без возможности присоединения других пользователей.")
                appendLine("   • **Ашық бронь (OPEN)** — открытая бронь для тихой учёбы и совместной работы, к которой могут присоединяться другие студенты в пределах вместимости кабинета.")
                appendLine("2. **Лимиты бронирования:**")
                appendLine("   • **Студенты:** длительность **1 час (60 мин)**, создание до **1 брони в неделю**. Присоединение к чужим открытым броням (*Ашық бронь*) **не расходует** недельный лимит!")
                appendLine("   • **Преподаватели:** длительность **1, 2 или 3 часа (60–180 мин)**, без недельного лимита.")
                appendLine("3. **Корпуса:** Главный корпус (4 этажа), ФИТ (7 этажей), Научная библиотека «Отырар» (3 этажа) — всего 150 аудиторий.")
                appendLine("4. **Подтверждение и отмена:**")
                appendLine("   • Нажмите на карточку кабинета в чате или на карте, чтобы открыть окно подтверждения брони.")
                appendLine("   • Отменить будущую бронь или посмотреть историю можно в разделе **«Профиль → История бронирований»**.")
            }.trim()
        }

        return buildString {
            if (c.durationCappedForStudent) {
                appendLine("ℹ️ *Для студентов максимальная длительность брони составляет 1 час (для преподавателей — до 3 часов). Поиск выполнен на 1 час.*")
                appendLine()
            }

            if (result.hasStudentWeeklyLimitConflict) {
                appendLine("⚠️ **Недельный лимит студента:** у вас уже есть созданная бронь на этой неделе. Вы можете **без лимита присоединиться к открытой брони (Ашық бронь)** или выбрать дату на следующей неделе.")
                appendLine()
            }

            if (result.requestedRoomBusyStatus != null) {
                appendLine(result.requestedRoomBusyStatus)
                appendLine()
            }

            val bldText = c.building?.title ?: "все корпуса (Главка, ФИТ, Библиотека)"
            val floorText = c.floor?.let { ", $it этаж" } ?: ""
            val slotText = String.format(Locale.US, "%02d:00–%02d:00", c.startHour, c.startHour + c.effectiveDuration)

            if (c.intent == AiIntent.FIND_OPEN_BOOKINGS || c.onlyOpenJoinable) {
                if (result.totalOpenMatchingCount > 0) {
                    appendLine("Найдено **${result.totalOpenMatchingCount}** открытых аудиторий (**Ашық бронь**), к которым можно присоединиться без расхода недельного лимита:")
                } else {
                    appendLine("На выбранное время ($slotText, ${c.dateLabel}) активных открытых броней (**Ашық бронь**) от других студентов пока нет.")
                    if (result.totalFreeMatchingCount > 0 && !result.hasStudentWeeklyLimitConflict) {
                        appendLine("Но найдено **${result.totalFreeMatchingCount}** полностью свободных аудиторий — вы можете сами создать **Ашық бронь** для совместной учёбы:")
                    }
                }
            } else {
                if (result.totalFreeMatchingCount > 0 || result.totalOpenMatchingCount > 0) {
                    appendLine("По вашему запросу (**$bldText$floorText**, **${c.dateLabel}**, **$slotText**) найдено:")
                    appendLine("• Свободных аудиторий: **${result.totalFreeMatchingCount}**")
                    if (result.totalOpenMatchingCount > 0) {
                        appendLine("• Открытых броней (Ашық бронь, можно присоединиться без лимита): **${result.totalOpenMatchingCount}**")
                    }
                    appendLine()
                    appendLine("Ниже показаны лучшие варианты. Нажмите **«Открыть карточку кабинета»**, чтобы проверить детали и подтвердить бронирование:")
                } else {
                    appendLine("К сожалению, на **${c.dateLabel} ($slotText)** в выбранной категории (**$bldText$floorText**) свободных аудиторий не найдено.")
                    appendLine("Попробуйте выбрать соседний час, другой этаж или корпус.")
                }
            }

            if (result.clarificationHint != null) {
                appendLine()
                appendLine("💡 *${result.clarificationHint}*")
            }
        }.trim()
    }

    fun buildSuggestedFollowUps(result: DeterministicSearchResult): List<String> {
        val c = result.criteria
        return when (c.intent) {
            AiIntent.CLARIFY -> listOf(
                "Свободные компьютерные классы в ФИТ на сегодня",
                "Есть ли открытые брони (Ашық бронь)?",
                "Тихий читальный зал в Библиотеке завтра в 14:00"
            )
            AiIntent.CAMPUS_INFO -> listOf(
                "Найди свободную аудиторию в Главном корпусе",
                "Покажи открытые брони (Ашық бронь)",
                "Компьютерный класс в ФИТ на завтра в 10:00"
            )
            else -> buildList {
                if (c.building != BuildingType.FIT) add("Покажи варианты в корпусе ФИТ")
                if (c.building != BuildingType.LIBRARY) add("Тихие залы в Библиотеке")
                if (!c.onlyOpenJoinable) add("Где есть открытые брони (Ашық бронь)?")
                val nextHour = (c.startHour + 1).coerceIn(8, 19)
                if (nextHour != c.startHour) {
                    add("Проверить этот же запрос на ${String.format(Locale.US, "%02d:00", nextHour)}")
                }
            }.take(3)
        }
    }
}

/**
 * Сервис взаимодействия с Firebase AI Logic (Gemini Developer API — бесплатный уровень GoogleAI).
 * Гарантирует отсутствие утечки персональных данных и запрещает ИИ придумывать аудитории.
 */
object CampusGeminiService {

    private const val TAG = "CampusAiAssistant"

    const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
    const val REQUEST_TIMEOUT_MS = 12_000L
    const val MAX_PROMPT_ROOMS = 3

    val modelCandidates: List<String> = listOf(PRIMARY_MODEL)

    private fun safeLogDebug(message: String) {
        try {
            Log.d(TAG, message)
        } catch (_: Throwable) {
            // Ignore in local JVM unit tests where android.util.Log is unmocked
        }
    }

    private fun safeLogWarn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: Throwable) {
            // Ignore in local JVM unit tests where android.util.Log is unmocked
        }
    }

    /**
     * Формирует обезличенный компактный промпт для Gemini только с реальными найденными аудиториями (до 3).
     * Никакие персональные данные других пользователей (userId, email, имена, список участников) в промпт НЕ передаются.
     */
    internal fun buildPrivacySafePrompt(
        userQuery: String,
        isTeacher: Boolean,
        searchResult: DeterministicSearchResult
    ): String {
        val c = searchResult.criteria
        val roleTitle = if (isTeacher) {
            "Преподаватель (1–3 ч, без недельного лимита)"
        } else {
            "Студент (1 ч, 1 бронь/нед, Ашық бронь без лимита)"
        }
        val quotaState = if (searchResult.hasStudentWeeklyLimitConflict) {
            "Недельный лимит студента ИСЧЕРПАН — доступно только присоединение к Ашық бронь или бронь на другую неделю."
        } else {
            "Лимит на создание брони доступен."
        }

        val promptRooms = searchResult.combinedRecommendations.take(MAX_PROMPT_ROOMS)
        val recommendationsSummary = if (promptRooms.isEmpty()) {
            "Подходящих свободных или открытых аудиторий на указанный слот НЕ НАЙДЕНО."
        } else {
            promptRooms.joinToString("\n") { rec ->
                val statusDesc = when (rec.availabilityKind) {
                    RoomAvailabilityKind.OPEN_JOINABLE ->
                        "АШЫҚ БРОНЬ (свободно ${rec.availableSeatsInOpen}/${rec.maxCapacityInOpen} мест)"
                    RoomAvailabilityKind.FREE ->
                        "СВОБОДНА"
                    RoomAvailabilityKind.OWN_ACTIVE ->
                        "Ваша бронь"
                }
                val highlights = buildList {
                    if (rec.room.computers > 0) add("${rec.room.computers} ПК")
                    if (rec.room.hasProjector) add("проектор")
                    if (rec.room.hasAirConditioning) add("кондиционер")
                }.joinToString(", ").ifEmpty { "базовое оснащение" }
                "- Каб. ${rec.room.number} (ID: ${rec.room.id}), ${rec.room.building.shortTitle}, ${rec.room.floor} эт., ${rec.room.type.badge}, $highlights, $statusDesc"
            }
        }

        return """
Ты — AI-ассистент SmartCampus ЕНУ. Отвечай по делу за 2–4 короткие фразы на русском языке (допустимы «Жеке бронь», «Ашық бронь»).

ПРАВИЛА:
1. Не выдумывай аудитории и статусы — опирайся только на список поиска ниже.
2. Коротко объясни, почему выбраны именно эти аудитории под запрос (оборудование, корпус/этаж или Ашық бронь при исчерпанном лимите).
3. НЕ переписывай сухие характеристики (розетки, удлинители, время и полный перечень оснащения), которые уже видны на карточке под сообщением.
4. Если дата, время или корпус взяты по умолчанию, кратко отметь, что их можно уточнить. Если лимит студента исчерпан — рекомендуй «Ашық бронь».

КОНТЕКСТ:
- Роль: $roleTitle
- Лимит: $quotaState
- Поиск: ${c.dateLabel} (${c.dateKey}), ${String.format(Locale.US, "%02d:00–%02d:00", c.startHour, c.startHour + c.effectiveDuration)}, корпус=${c.building?.shortTitle ?: "любой"}, этаж=${c.floor ?: "любой"}, всего свободных=${searchResult.totalFreeMatchingCount}, открытых Ашық бронь=${searchResult.totalOpenMatchingCount}.
${searchResult.requestedRoomBusyStatus?.let { "- Запрошенный кабинет: $it" } ?: ""}

ЛУЧШИЕ ВАРИАНТЫ (до $MAX_PROMPT_ROOMS):
$recommendationsSummary

ЗАПРОС: "$userQuery"
""".trimIndent()
    }

    suspend fun generateAssistantReply(
        userQuery: String,
        isTeacher: Boolean,
        allBookings: List<Booking>,
        currentUserId: String?,
        nowMs: Long = BookingTimeUtils.nowMillis(),
        roomsById: Map<String, Room> = SampleData.allRoomsById,
        permanentSchedules: List<PermanentScheduleSlot> = emptyList(),
        onChunk: (String) -> Unit = {}
    ): AiChatMessage {
        // 1. Детерминированный разбор запроса и поиск реальных аудиторий в Kotlin
        val criteria = CampusRoomSearchEngine.parseQuery(
            query = userQuery,
            isTeacher = isTeacher
        )
        val searchResult = CampusRoomSearchEngine.searchRooms(
            criteria = criteria,
            allBookings = allBookings,
            currentUserId = currentUserId,
            isTeacher = isTeacher,
            nowMs = nowMs,
            roomsById = roomsById,
            permanentSchedules = permanentSchedules
        )
        val fallbackText = CampusRoomSearchEngine.buildDeterministicReplyText(searchResult, isTeacher)
        val followUps = CampusRoomSearchEngine.buildSuggestedFollowUps(searchResult)
        val isRoomSearchIntent = criteria.intent == AiIntent.SEARCH_ROOMS || criteria.intent == AiIntent.FIND_OPEN_BOOKINGS
        val cards = if (isRoomSearchIntent) {
            searchResult.combinedRecommendations
        } else {
            emptyList()
        }
        val showAllOnMapFilter = if (isRoomSearchIntent && searchResult.totalMatchingRoomsCount > 3) {
            AiMapFilter(
                building = criteria.building ?: cards.firstOrNull()?.room?.building,
                floor = criteria.floor,
                dateKey = criteria.dateKey,
                startHour = criteria.startHour,
                duration = criteria.effectiveDuration,
                totalCount = searchResult.totalMatchingRoomsCount
            )
        } else {
            null
        }

        // 2. Потоковая генерация ответа через Firebase AI Logic (Gemini Developer API) с жёстким таймаутом 12 сек
        val prompt = buildPrivacySafePrompt(
            userQuery = userQuery,
            isTeacher = isTeacher,
            searchResult = searchResult
        )

        var lastError: Throwable? = null
        for (modelName in modelCandidates) {
            val startMs = System.currentTimeMillis()
            var ttftMs: Long? = null
            val accumulated = StringBuilder()
            try {
                val model = Firebase.ai(backend = GenerativeBackend.googleAI())
                    .generativeModel(
                        modelName = modelName,
                        generationConfig = generationConfig {
                            temperature = 0.25f
                            maxOutputTokens = 350
                        },
                        requestOptions = RequestOptions(REQUEST_TIMEOUT_MS)
                    )
                withTimeout(REQUEST_TIMEOUT_MS) {
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            if (ttftMs == null) {
                                ttftMs = System.currentTimeMillis() - startMs
                            }
                            accumulated.append(delta)
                            onChunk(delta)
                        }
                    }
                }
                val totalMs = System.currentTimeMillis() - startMs
                val aiText = accumulated.toString().trim()
                if (aiText.isNotBlank()) {
                    safeLogDebug("model=$modelName ttftMs=${ttftMs ?: -1} totalMs=$totalMs chars=${aiText.length}")
                    return AiChatMessage(
                        isUser = false,
                        text = aiText,
                        recommendations = cards,
                        suggestedFollowUps = followUps,
                        aiEngineBadge = "Gemini 3.5 Flash Lite • Firebase AI Logic",
                        showAllOnMapFilter = showAllOnMapFilter
                    )
                }
            } catch (e: TimeoutCancellationException) {
                lastError = e
                val totalMs = System.currentTimeMillis() - startMs
                safeLogWarn("model=$modelName ttftMs=${ttftMs ?: -1} totalMs=$totalMs errorClass=${e.javaClass.simpleName}")
                val partialText = accumulated.toString().trim()
                if (partialText.isNotBlank()) {
                    return AiChatMessage(
                        isUser = false,
                        text = partialText,
                        recommendations = cards,
                        suggestedFollowUps = followUps,
                        aiEngineBadge = "Gemini 3.5 Flash Lite • Firebase AI Logic",
                        showAllOnMapFilter = showAllOnMapFilter
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                val totalMs = System.currentTimeMillis() - startMs
                safeLogWarn("model=$modelName ttftMs=${ttftMs ?: -1} totalMs=$totalMs errorClass=${e.javaClass.simpleName}")
                // Важно: не скрывать ошибки аутентификации, App Check или конфигурации проекта переключением модели.
                if (isAuthAppCheckOrConfigError(e)) {
                    break
                }
            }
        }

        // 3. Безопасный детерминированный ответ при ошибке сети, таймауте, квоте или ошибке авторизации/App Check
        val errorNote = classifyAiError(lastError)
        return AiChatMessage(
            isUser = false,
            text = fallbackText,
            recommendations = cards,
            suggestedFollowUps = followUps,
            aiEngineBadge = "SmartCampus Search • Точный поиск по базе",
            errorBanner = errorNote,
            showAllOnMapFilter = showAllOnMapFilter
        )
    }

    /**
     * Определяет, относится ли ошибка к проверке подлинности App Check, авторизации пользователя
     * или неверной конфигурации проекта в Firebase Console. При таких ошибках переключение модели
     * блокируется, чтобы не маскировать системную причину сбоя.
     */
    fun isAuthAppCheckOrConfigError(error: Throwable): Boolean {
        val msg = (error.message ?: "").lowercase(Locale.US)
        val causeMsg = (error.cause?.message ?: "").lowercase(Locale.US)
        val combined = "$msg $causeMsg"
        val className = error.javaClass.name.lowercase(Locale.US)
        return combined.contains("app check") ||
            combined.contains("appcheck") ||
            combined.contains("play integrity") ||
            combined.contains("integrity token") ||
            combined.contains("permission_denied") ||
            combined.contains("permission denied") ||
            combined.contains("403") ||
            combined.contains("unauthenticated") ||
            combined.contains("401") ||
            combined.contains("api has not been used") ||
            combined.contains("api not enabled") ||
            combined.contains("api key") ||
            combined.contains("apikey") ||
            combined.contains("invalid api key") ||
            className.contains("appcheck") ||
            className.contains("auth")
    }

    /**
     * Классифицирует ошибку для понятного информирования пользователя и разработчика.
     */
    fun classifyAiError(error: Throwable?): String? {
        if (error == null) return null
        val msg = (error.message ?: "").lowercase(Locale.US)
        val causeMsg = (error.cause?.message ?: "").lowercase(Locale.US)
        val combined = "$msg $causeMsg"
        val className = error.javaClass.name.lowercase(Locale.US)
        return when {
            combined.contains("app check") || combined.contains("appcheck") ||
                combined.contains("play integrity") || className.contains("appcheck") ->
                "Ошибка проверки Firebase App Check: убедитесь, что debug-токен зарегистрирован в Firebase Console."
            combined.contains("unauthenticated") || combined.contains("401") ->
                "Ошибка аутентификации: для доступа к Firebase AI Logic требуется авторизованный сеанс пользователя."
            combined.contains("403") || combined.contains("permission_denied") ||
                combined.contains("api has not been used") || combined.contains("api not enabled") ||
                combined.contains("api key") || combined.contains("apikey") ->
                "Ошибка конфигурации проекта: включите Firebase AI Logic (Gemini Developer API) в Firebase Console."
            error is TimeoutCancellationException || combined.contains("timeout") ->
                "Превышено время ожидания ответа Gemini (12 сек) — показан точный результат поиска SmartCampus."
            combined.contains("unable to resolve host") || combined.contains("network") ||
                combined.contains("sockettimeout") || combined.contains("connect") ->
                "Нет соединения с облаком Gemini — результат сформирован локальным поиском по актуальным данным Firestore."
            combined.contains("429") || combined.contains("quota") ||
                combined.contains("resource_exhausted") || combined.contains("rate limit") ->
                "Достигнут лимит запросов Gemini API — показан точный результат детерминированного поиска."
            combined.contains("not found") || combined.contains("404") ->
                "Модель Gemini недоступна для данного проекта — показан точный результат детерминированного поиска."
            else ->
                "Облачная генерация Gemini временно недоступна (${error.javaClass.simpleName}) — показан точный результат поиска SmartCampus."
        }
    }
}

