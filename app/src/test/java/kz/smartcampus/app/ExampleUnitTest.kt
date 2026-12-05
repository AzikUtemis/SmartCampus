package kz.smartcampus.app

import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.RoomType
import kz.smartcampus.app.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun roomsHaveNoFakeBusyStatusesByDefault() {
        BuildingType.values().forEach { building ->
            for (floor in 1..building.floors) {
                val rooms = SampleData.getRoomsFor(building, floor)
                assertTrue(rooms.isNotEmpty())
                rooms.forEach { room ->
                    assertTrue(
                        "Room ${room.id} should not have fake scheduledHours",
                        room.scheduledHours.isEmpty()
                    )
                }
            }
        }
    }

    @Test
    fun astanaTimestampMatchesFirestoreRuleInvariants() {
        val dateKey = "2026-11-05"
        for (hour in 8..19) {
            val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, hour)
            assertEquals(0L, startAt % 3_600_000L)
            val ruleComputedHour = ((startAt + 18_000_000L) / 3_600_000L) % 24L
            assertEquals(hour.toLong(), ruleComputedHour)
        }
    }

    @Test
    fun bookingOverlapAndAdjacentSlotCalculation() {
        val dateKey = "2026-11-05"
        // Teacher booking 10:00 - 12:00 (2 hours)
        val booking = Booking(
            id = "b-1",
            roomId = "FIT-304",
            roomNumber = 304,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Завтра",
            startHour = 10,
            duration = 2,
            status = BookingStatus.ACTIVE
        )

        // 09:00 - 10:00 (adjacent before) -> free
        val slot9to10Start = BookingTimeUtils.computeStartAtMillis(dateKey, 9)
        assertFalse(booking.overlaps(slot9to10Start, slot9to10Start + 3_600_000L))

        // 10:00 - 11:00 -> busy
        val slot10to11Start = BookingTimeUtils.computeStartAtMillis(dateKey, 10)
        assertTrue(booking.overlaps(slot10to11Start, slot10to11Start + 3_600_000L))

        // 11:00 - 12:00 -> busy (second hour of 2-hour booking)
        val slot11to12Start = BookingTimeUtils.computeStartAtMillis(dateKey, 11)
        assertTrue(booking.overlaps(slot11to12Start, slot11to12Start + 3_600_000L))

        // 12:00 - 13:00 (adjacent after) -> free (room is not blocked for the whole day!)
        val slot12to13Start = BookingTimeUtils.computeStartAtMillis(dateKey, 12)
        assertFalse(booking.overlaps(slot12to13Start, slot12to13Start + 3_600_000L))

        // Same hour on next day -> free
        val nextDay10Start = BookingTimeUtils.computeStartAtMillis("2026-11-06", 10)
        assertFalse(booking.overlaps(nextDay10Start, nextDay10Start + 3_600_000L))
    }

    @Test
    fun cancelledBookingFreesRoomOccupancy() {
        val dateKey = "2026-11-05"
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 14)
        val endAt = startAt + 3_600_000L

        val active = Booking(
            id = "b-2",
            roomId = "MAIN-101",
            roomNumber = 101,
            building = BuildingType.MAIN,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = dateKey,
            dateLabel = "05 ноя",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE
        )
        assertTrue(active.isOccupyingRoom() && active.overlaps(startAt, endAt))

        val cancelled = active.copy(status = BookingStatus.CANCELLED)
        assertFalse(cancelled.isOccupyingRoom())
    }

    @Test
    fun weekSlotGroupsMondayThroughSundayInAstana() {
        // 2026-11-02 is Monday, 2026-11-08 is Sunday, 2026-11-09 is next Monday
        val monStart = BookingTimeUtils.computeStartAtMillis("2026-11-02", 8)
        val wedStart = BookingTimeUtils.computeStartAtMillis("2026-11-04", 15)
        val sunEnd = BookingTimeUtils.computeStartAtMillis("2026-11-08", 19)
        val nextMonStart = BookingTimeUtils.computeStartAtMillis("2026-11-09", 8)

        val weekMon = BookingTimeUtils.computeWeekSlot(monStart)
        val weekWed = BookingTimeUtils.computeWeekSlot(wedStart)
        val weekSun = BookingTimeUtils.computeWeekSlot(sunEnd)
        val weekNextMon = BookingTimeUtils.computeWeekSlot(nextMonStart)

        assertEquals(weekMon, weekWed)
        assertEquals(weekMon, weekSun)
        assertEquals(weekMon + 1L, weekNextMon)
    }

    @Test
    fun slotIdGenerationMatchesFirestoreRuleInvariants() {
        val testUid = "user_abc_123"
        val roomId = "FIT-301"
        val dateKey = "2026-11-05"

        // Verify dateKey regex in firestore.rules
        assertTrue(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")))

        // 1-hour student booking at 10:00
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 10)
        val expectedHourSlot = startAt / 3_600_000L
        val expectedWeekSlot = (startAt + 277_200_000L) / 604_800_000L

        // Hour slot ID format
        val hourSlotId = "${roomId}_$expectedHourSlot"
        assertEquals("${roomId}_${BookingTimeUtils.computeHourSlot(startAt, 0)}", hourSlotId)

        // Week slot ID format
        val weekSlotId = "WEEK_${testUid}_$expectedWeekSlot"
        assertEquals("WEEK_${testUid}_${BookingTimeUtils.computeWeekSlot(startAt)}", weekSlotId)

        // Teacher 3-hour booking generates exactly 3 slots
        val duration = 3
        val teacherSlotIds = (0 until duration).map { offset ->
            "${roomId}_${BookingTimeUtils.computeHourSlot(startAt, offset)}"
        }
        assertEquals(3, teacherSlotIds.size)
        assertEquals("${roomId}_$expectedHourSlot", teacherSlotIds[0])
        assertEquals("${roomId}_${expectedHourSlot + 1}", teacherSlotIds[1])
        assertEquals("${roomId}_${expectedHourSlot + 2}", teacherSlotIds[2])
    }

    @Test
    fun mapAvailabilityPartitionsOwnOtherAndFreeRooms() {
        val myUid = "user_me"
        val otherUid = "user_other"
        val dateKey = "2026-11-08"
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 10)
        val endAt = startAt + 3_600_000L

        val myBooking = Booking(
            id = "b-my",
            roomId = "FIT-301",
            roomNumber = 301,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 10,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = myUid,
            startAt = startAt,
            endAt = endAt
        )

        val otherBooking = Booking(
            id = "b-other",
            roomId = "FIT-302",
            roomNumber = 302,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 10,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = otherUid,
            startAt = startAt,
            endAt = endAt
        )

        val allBookings = listOf(myBooking, otherBooking)
        val userBookings = listOf(myBooking)

        // Partition calculation as in MapBookingScreen
        val currentIntervalBookings = allBookings.filter {
            it.isOccupyingRoom() && it.overlaps(startAt, endAt)
        }
        val myBookedRoomIds = currentIntervalBookings
            .filter { b -> b.userId == myUid || userBookings.any { ub -> ub.id == b.id } }
            .map { it.roomId }
            .toSet()
        val otherBusyRoomIds = currentIntervalBookings
            .filter { b -> b.roomId !in myBookedRoomIds }
            .map { it.roomId }
            .toSet()

        // Room FIT-301 -> my booking (Green)
        assertTrue(myBookedRoomIds.contains("FIT-301"))
        assertFalse(otherBusyRoomIds.contains("FIT-301"))

        // Room FIT-302 -> other booking (Red)
        assertTrue(otherBusyRoomIds.contains("FIT-302"))
        assertFalse(myBookedRoomIds.contains("FIT-302"))

        // Room FIT-303 -> free (Blue)
        assertFalse(myBookedRoomIds.contains("FIT-303"))
        assertFalse(otherBusyRoomIds.contains("FIT-303"))

        // If my booking is cancelled, room is freed
        val cancelledBooking = myBooking.copy(status = BookingStatus.CANCELLED)
        val updatedBookings = listOf(cancelledBooking, otherBooking)
        val updatedIntervalBookings = updatedBookings.filter {
            it.isOccupyingRoom() && it.overlaps(startAt, endAt)
        }
        val updatedMyBookedRoomIds = updatedIntervalBookings
            .filter { b -> b.userId == myUid }
            .map { it.roomId }
            .toSet()

        assertFalse(updatedMyBookedRoomIds.contains("FIT-301"))
    }

    @Test
    fun bookingModesPartitionGreenRedYellowAndFreeRooms() {
        val myUid = "user_me"
        val otherUid = "user_other"
        val dateKey = "2026-11-08"
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 12)
        val endAt = startAt + 3_600_000L

        // Legacy booking without explicit mode defaults to PERSONAL
        val myPersonal = Booking(
            id = "b-personal-me",
            roomId = "FIT-301",
            roomNumber = 301,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 12,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = myUid,
            startAt = startAt,
            endAt = endAt
        )
        assertEquals(BookingMode.PERSONAL, myPersonal.mode)

        val otherPersonal = myPersonal.copy(
            id = "b-personal-other",
            roomId = "FIT-302",
            roomNumber = 302,
            userId = otherUid
        )

        val myOpen = myPersonal.copy(
            id = "b-open-me",
            roomId = "FIT-303",
            roomNumber = 303,
            userId = myUid,
            mode = BookingMode.OPEN,
            maxCapacity = 20
        )

        val otherOpen = myPersonal.copy(
            id = "b-open-other",
            roomId = "FIT-304",
            roomNumber = 304,
            userId = otherUid,
            mode = BookingMode.OPEN,
            maxCapacity = 25
        )

        val currentIntervalBookings = listOf(myPersonal, otherPersonal, myOpen, otherOpen).filter {
            it.isOccupyingRoom() && it.overlaps(startAt, endAt)
        }

        // Yellow: OPEN bookings for ALL users (both owner and other users)
        val openBookedRoomIds = currentIntervalBookings
            .filter { it.mode == BookingMode.OPEN }
            .map { it.roomId }
            .toSet()

        // Green: own PERSONAL booking
        val myPersonalBookedRoomIds = currentIntervalBookings
            .filter { it.mode == BookingMode.PERSONAL && it.userId == myUid }
            .map { it.roomId }
            .toSet()

        // Red: other user's PERSONAL booking
        val otherPersonalBusyRoomIds = currentIntervalBookings
            .filter { it.roomId !in openBookedRoomIds && it.roomId !in myPersonalBookedRoomIds }
            .map { it.roomId }
            .toSet()

        assertTrue(openBookedRoomIds.contains("FIT-303")) // My OPEN -> Yellow
        assertTrue(openBookedRoomIds.contains("FIT-304")) // Other OPEN -> Yellow
        assertTrue(myPersonalBookedRoomIds.contains("FIT-301")) // My PERSONAL -> Green
        assertTrue(otherPersonalBusyRoomIds.contains("FIT-302")) // Other PERSONAL -> Red
        assertFalse((openBookedRoomIds + myPersonalBookedRoomIds + otherPersonalBusyRoomIds).contains("FIT-305")) // Free -> Blue
    }

    @Test
    fun openBookingJoinLeaveCapacityAndWeeklyLimitRules() {
        val ownerUid = "user_owner"
        val studentA = "user_student_a"
        val studentB = "user_student_b"
        val studentC = "user_student_c"
        val dateKey = "2026-11-10"
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 14)
        val endAt = startAt + 3_600_000L
        val nowBeforeEnd = startAt - 60_000L

        // Open booking with maxCapacity = 3 (1 owner + up to 2 joined participants)
        val openBooking = Booking(
            id = "b-open-1",
            roomId = "LIB-101",
            roomNumber = 101,
            building = BuildingType.LIBRARY,
            floor = 1,
            roomType = RoomType.READING_HALL,
            dateKey = dateKey,
            dateLabel = "Завтра",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = ownerUid,
            startAt = startAt,
            endAt = endAt,
            mode = BookingMode.OPEN,
            maxCapacity = 3,
            participantIds = emptyList()
        )

        // 1. Owner cannot join their own open booking
        assertFalse(openBooking.canUserJoin(ownerUid, nowBeforeEnd))

        // 2. Student A can join (1/3 occupied -> 2/3 after join)
        assertEquals(1, openBooking.totalParticipantsCount)
        assertTrue(openBooking.canUserJoin(studentA, nowBeforeEnd))

        val afterAJoined = openBooking.copy(participantIds = listOf(studentA))
        assertEquals(2, afterAJoined.totalParticipantsCount)
        assertTrue(afterAJoined.isParticipant(studentA))

        // 3. Duplicate join is forbidden for Student A, but Student A can leave
        assertFalse(afterAJoined.canUserJoin(studentA, nowBeforeEnd))
        assertTrue(afterAJoined.canUserLeave(studentA, nowBeforeEnd))

        // 4. Student B can join (reaches maxCapacity 3/3)
        assertTrue(afterAJoined.canUserJoin(studentB, nowBeforeEnd))
        val afterBJoined = afterAJoined.copy(participantIds = listOf(studentA, studentB))
        assertEquals(3, afterBJoined.totalParticipantsCount)
        assertTrue(afterBJoined.isFull)

        // 5. Student C cannot join when capacity is full (3/3)
        assertFalse(afterBJoined.canUserJoin(studentC, nowBeforeEnd))

        // 6. Unconfigured capacity (maxCapacity <= 0) blocks joining explicitly
        val unconfiguredBooking = openBooking.copy(maxCapacity = 0)
        assertFalse(unconfiguredBooking.hasConfiguredCapacity)
        assertFalse(unconfiguredBooking.canUserJoin(studentA, nowBeforeEnd))

        // 7. Cancelled or ended open booking cannot be joined
        val cancelledOpen = openBooking.copy(status = BookingStatus.CANCELLED)
        assertFalse(cancelledOpen.canUserJoin(studentA, nowBeforeEnd))
        assertFalse(openBooking.canUserJoin(studentA, endAt + 1_000L))

        // 8. Joining an OPEN booking does not consume studentA's weekly creation limit
        // (studentA's owned bookings list remains empty)
        val allCampus = listOf(afterAJoined)
        val studentAOwnedBookings = allCampus.filter { it.userId == studentA }
        val targetWeekSlot = BookingTimeUtils.computeWeekSlot(startAt)
        val hasWeeklyLimitConflict = studentAOwnedBookings.any {
            it.status != BookingStatus.CANCELLED &&
                    BookingTimeUtils.computeWeekSlot(it.startAt) == targetWeekSlot
        }
        assertFalse(hasWeeklyLimitConflict)
    }

    @Test
    fun canonicalRoomCapacityMatchesAllSampleDataRoomsAndRejectsForgery() {
        fun rulesCanonicalCapacity(building: String, roomId: String, roomNumber: Int, floor: Int): Int {
            val numOffset = roomNumber - (floor * 100)
            return when {
                building == "MAIN" && floor in 1..4 && numOffset in 1..12 && roomId == "MAIN-$roomNumber" ->
                    if (numOffset % 2 == 1) 30 + (roomNumber % 5) * 10 else 24 + (roomNumber % 6) * 6
                building == "FIT" && floor in 1..7 && numOffset in 1..12 && roomId == "FIT-$roomNumber" ->
                    if (numOffset <= 6) 28 else 36
                building == "LIBRARY" && floor in 1..3 && numOffset in 1..6 && roomId == "LIB-$roomNumber" ->
                    if (numOffset % 2 == 1) 50 else 24
                else -> -1
            }
        }

        val allRooms = SampleData.allRoomsById.values
        assertEquals(150, allRooms.size)

        allRooms.forEach { room ->
            val expectedRuleCap = rulesCanonicalCapacity(room.building.name, room.id, room.number, room.floor)
            assertEquals("Mismatch for room ${room.id}", room.seats, expectedRuleCap)
            assertEquals(room.seats, SampleData.getVerifiedCapacity(room.id))
            assertEquals(room.seats, SampleData.getVerifiedCapacity(room.id, room.seats))
            // Forged capacities must be rejected (returns 0)
            assertEquals(0, SampleData.getVerifiedCapacity(room.id, room.seats + 1))
            assertEquals(0, SampleData.getVerifiedCapacity(room.id, 500))
            assertEquals(0, SampleData.getVerifiedCapacity(room.id, 0))
            assertEquals(0, SampleData.getVerifiedCapacity(room.id, -10))
        }

        // Unknown room IDs must be rejected
        assertEquals(0, SampleData.getVerifiedCapacity("FAKE-999"))
        assertEquals(-1, rulesCanonicalCapacity("FIT", "FIT-999", 999, 9))
        assertEquals(-1, rulesCanonicalCapacity("MAIN", "FIT-101", 101, 1))
    }

    @Test
    fun bookingExpirationLogicAndDisplayStatus() {
        val dateKey = "2026-11-05"
        val startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 14)
        val endAt = startAt + 3_600_000L // 14:00 - 15:00

        val booking = Booking(
            id = "test-exp-1",
            roomId = "FIT-201",
            roomNumber = 201,
            building = BuildingType.FIT,
            floor = 2,
            roomType = RoomType.LECTURE,
            dateKey = dateKey,
            dateLabel = "05 ноя",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE,
            startAt = startAt,
            endAt = endAt
        )

        val beforeStart = startAt - 100_000L
        val duringBooking = startAt + 1_800_000L // 14:30
        val afterEnd = endAt + 1_000L // 15:00:01

        // 1. Before start: upcoming & active
        assertTrue(booking.isUpcoming(beforeStart))
        assertFalse(booking.isExpired(beforeStart))
        assertFalse(booking.isCurrent(beforeStart))
        assertTrue(booking.isEffectiveActive(beforeStart))
        assertEquals("Активна", booking.displayStatusTitle(beforeStart))

        // 2. During booking: current & active
        assertFalse(booking.isUpcoming(duringBooking))
        assertFalse(booking.isExpired(duringBooking))
        assertTrue(booking.isCurrent(duringBooking))
        assertTrue(booking.isEffectiveActive(duringBooking))
        assertEquals("Идет сейчас (ожидает входа)", booking.displayStatusTitle(duringBooking))

        val withCheckIn = booking.copy(actualCheckIn = "14:05")
        assertEquals("Идет сейчас", withCheckIn.displayStatusTitle(duringBooking))

        // 3. After end: expired, no longer effective active, UI shows "Время бронирования истекло"
        assertFalse(booking.isUpcoming(afterEnd))
        assertTrue(booking.isExpired(afterEnd))
        assertFalse(booking.isCurrent(afterEnd))
        assertFalse(booking.isEffectiveActive(afterEnd))
        assertEquals("Время бронирования истекло", booking.displayStatusTitle(afterEnd))

        // 4. Cancelled booking: never effective active
        val cancelled = booking.copy(status = BookingStatus.CANCELLED)
        assertFalse(cancelled.isEffectiveActive(beforeStart))
        assertFalse(cancelled.isEffectiveActive(duringBooking))
        assertFalse(cancelled.isEffectiveActive(afterEnd))
        assertEquals("Отменена", cancelled.displayStatusTitle(beforeStart))

        // 5. Completed booking
        val completed = booking.copy(status = BookingStatus.COMPLETED)
        assertFalse(completed.isEffectiveActive(beforeStart))
        assertEquals("Завершена", completed.displayStatusTitle(afterEnd))
    }

    @Test
    fun expiredBookingsExcludedFromDashboardActiveAndMoveToHistory() {
        val now = 1_700_000_000_000L

        val pastBooking = Booking(
            id = "b-past",
            roomId = "FIT-101",
            roomNumber = 101,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-04",
            dateLabel = "Вчера",
            startHour = 10,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = "user-1",
            startAt = now - 7_200_000L,
            endAt = now - 3_600_000L // ended 1 hour ago
        )

        val futureBooking = Booking(
            id = "b-future",
            roomId = "FIT-102",
            roomNumber = 102,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-05",
            dateLabel = "Сегодня",
            startHour = 16,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = "user-1",
            startAt = now + 3_600_000L, // starts in 1 hour
            endAt = now + 7_200_000L
        )

        val allUserBookings = listOf(pastBooking, futureBooking)

        // Active bookings filter in MainActivity/Dashboard
        val activeBookings = allUserBookings.filter { it.isEffectiveActive(now) }
        assertEquals(1, activeBookings.size)
        assertEquals("b-future", activeBookings.first().id)

        // History bookings filter
        val historyBookings = allUserBookings.filter { !it.isEffectiveActive(now) }
        assertEquals(1, historyBookings.size)
        assertEquals("b-past", historyBookings.first().id)
        assertTrue(historyBookings.first().isExpired(now))
    }

    @Test
    fun dashboardUsedHoursCalculatedOnlyForStartedBookings() {
        val now = 1_700_000_000_000L

        val pastBooking1 = Booking(
            id = "b-1",
            roomId = "FIT-101",
            roomNumber = 101,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-04",
            dateLabel = "Вчера",
            startHour = 10,
            duration = 2, // 2h
            status = BookingStatus.ACTIVE,
            userId = "user-1",
            startAt = now - 10_000_000L,
            endAt = now - 2_800_000L
        )

        val inProgressBooking = Booking(
            id = "b-2",
            roomId = "FIT-102",
            roomNumber = 102,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-05",
            dateLabel = "Сегодня",
            startHour = 12,
            duration = 1, // 1h
            status = BookingStatus.IN_PROGRESS,
            userId = "user-1",
            startAt = now - 1_800_000L,
            endAt = now + 1_800_000L
        )

        val futureBooking = Booking(
            id = "b-3",
            roomId = "FIT-103",
            roomNumber = 103,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-06",
            dateLabel = "Завтра",
            startHour = 14,
            duration = 3, // 3h in future!
            status = BookingStatus.ACTIVE,
            userId = "user-1",
            startAt = now + 10_000_000L,
            endAt = now + 20_800_000L
        )

        val cancelledBooking = Booking(
            id = "b-4",
            roomId = "FIT-104",
            roomNumber = 104,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-04",
            dateLabel = "Вчера",
            startHour = 8,
            duration = 2,
            status = BookingStatus.CANCELLED,
            userId = "user-1",
            startAt = now - 20_000_000L,
            endAt = now - 12_800_000L
        )

        val userBookings = listOf(pastBooking1, inProgressBooking, futureBooking, cancelledBooking)

        // Computation rule implemented in MainActivity:
        val realUsedHours = userBookings
            .filter { it.startAt <= now && it.status != BookingStatus.CANCELLED }
            .sumOf { it.duration }

        // pastBooking1 (2) + inProgressBooking (1) = 3 hours (future and cancelled excluded)
        assertEquals(3, realUsedHours)
    }

    @Test
    fun userInvolvedBookingsIncludesOwnedAndJoinedOpenBookings() {
        val currentUserId = "student-alice"

        val ownedPersonal = Booking(
            id = "b-owned-personal",
            roomId = "FIT-101",
            roomNumber = 101,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-05",
            dateLabel = "Сегодня",
            startHour = 10,
            duration = 1,
            userId = currentUserId,
            mode = BookingMode.PERSONAL
        )

        val joinedOpen = Booking(
            id = "b-joined-open",
            roomId = "FIT-102",
            roomNumber = 102,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-05",
            dateLabel = "Сегодня",
            startHour = 12,
            duration = 1,
            userId = "student-bob", // created by Bob
            mode = BookingMode.OPEN,
            maxCapacity = 10,
            participantIds = listOf("student-carol", currentUserId) // Alice joined!
        )

        val strangerBooking = Booking(
            id = "b-stranger",
            roomId = "FIT-103",
            roomNumber = 103,
            building = BuildingType.FIT,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = "2026-11-05",
            dateLabel = "Сегодня",
            startHour = 14,
            duration = 1,
            userId = "student-dave",
            mode = BookingMode.OPEN,
            maxCapacity = 10,
            participantIds = listOf("student-eve")
        )

        val allCampus = listOf(ownedPersonal, joinedOpen, strangerBooking)

        // Filter implemented in MainActivity
        val userInvolved = allCampus.filter { it.userId == currentUserId || it.isParticipant(currentUserId) }

        assertEquals(2, userInvolved.size)
        assertTrue(userInvolved.any { it.id == "b-owned-personal" })
        assertTrue(userInvolved.any { it.id == "b-joined-open" })
        assertFalse(userInvolved.any { it.id == "b-stranger" })

        // Check distinction
        val owned = userInvolved.first { it.id == "b-owned-personal" }
        assertEquals(currentUserId, owned.userId)
        assertFalse(owned.isParticipant(currentUserId))

        val joined = userInvolved.first { it.id == "b-joined-open" }
        assertTrue(joined.userId != currentUserId)
        assertTrue(joined.isParticipant(currentUserId))
        assertEquals(3, joined.totalParticipantsCount) // Bob + Carol + Alice
        assertEquals(7, joined.availableSeats) // 10 - 3 = 7
    }

    @Test
    fun bottomNavigationReplacesHistoryWithAiChatAndSupportsDeepLinkToRoomCard() {
        val navItems = kz.smartcampus.app.navigation.Screen.bottomNavItems
        assertEquals(5, navItems.size)
        assertEquals(kz.smartcampus.app.navigation.Screen.Dashboard, navItems[0])
        assertEquals(kz.smartcampus.app.navigation.Screen.MapBooking, navItems[1])
        assertEquals(kz.smartcampus.app.navigation.Screen.Scanner, navItems[2])
        assertEquals(kz.smartcampus.app.navigation.Screen.AiChat, navItems[3])
        assertEquals(kz.smartcampus.app.navigation.Screen.Profile, navItems[4])
        assertEquals("AI чат", kz.smartcampus.app.navigation.Screen.AiChat.title)

        val deepLinkRoute = kz.smartcampus.app.navigation.Screen.MapBooking.createRoute(
            building = "fit",
            floor = 3,
            roomId = "FIT-304",
            dateKey = "2026-11-08",
            startHour = 14,
            duration = 1
        )
        assertTrue(deepLinkRoute.contains("building=fit"))
        assertTrue(deepLinkRoute.contains("floor=3"))
        assertTrue(deepLinkRoute.contains("roomId=FIT-304"))
        assertTrue(deepLinkRoute.contains("dateKey=2026-11-08"))
        assertTrue(deepLinkRoute.contains("startHour=14"))
    }

    @Test
    fun aiAssistantParsesRussianQueriesAndEnforcesStudentAndTeacherLimits() {
        val sampleDays = listOf(
            "2026-11-08" to "Сегодня, 08 ноя",
            "2026-11-09" to "Завтра, 09 ноя",
            "2026-11-10" to "Послезавтра, 10 ноя"
        )

        // 1. Student asks for a computer lab in FIT on floor 3 tomorrow from 14:00 to 16:00 (2 hours)
        val studentCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Найди компьютерный класс с ПК на 3 этаже в ФИТ на завтра с 14:00 до 16:00",
            isTeacher = false,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        assertEquals(kz.smartcampus.app.ai.AiIntent.SEARCH_ROOMS, studentCriteria.intent)
        assertEquals(BuildingType.FIT, studentCriteria.building)
        assertEquals(3, studentCriteria.floor)
        assertTrue(studentCriteria.needsComputers)
        assertTrue(RoomType.COMPUTER_LAB in studentCriteria.roomTypes)
        assertEquals("2026-11-09", studentCriteria.dateKey)
        assertTrue(studentCriteria.dateExplicitlySpecified)
        assertEquals(14, studentCriteria.startHour)
        assertTrue(studentCriteria.timeExplicitlySpecified)
        assertEquals(2, studentCriteria.requestedDuration)
        assertEquals(1, studentCriteria.effectiveDuration) // capped to 1h for student!
        assertTrue(studentCriteria.durationCappedForStudent)

        // 2. Teacher asks for the same 2-hour slot -> allowed 2h!
        val teacherCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Найди компьютерный класс с ПК на 3 этаже в ФИТ на завтра с 14:00 до 16:00",
            isTeacher = true,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        assertEquals(2, teacherCriteria.effectiveDuration)
        assertFalse(teacherCriteria.durationCappedForStudent)

        // 3. Query about open bookings (Ашық бронь)
        val openCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Есть ли открытые брони (Ашық бронь), чтобы присоединиться?",
            isTeacher = false,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        assertEquals(kz.smartcampus.app.ai.AiIntent.FIND_OPEN_BOOKINGS, openCriteria.intent)
        assertTrue(openCriteria.onlyOpenJoinable)

        // 4. Query about rules / limits
        val faqCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Какие лимиты бронирования для студентов и преподавателей?",
            isTeacher = false,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        assertEquals(kz.smartcampus.app.ai.AiIntent.CAMPUS_INFO, faqCriteria.intent)
    }

    @Test
    fun deterministicSearchRespectsBookingsOpenSeatsAndPrivacySafePrompt() {
        val dateKey = "2026-11-08"
        val startAt14 = BookingTimeUtils.computeStartAtMillis(dateKey, 14)
        val endAt15 = startAt14 + 3_600_000L
        val nowMs = startAt14 - 3_600_000L // 13:00

        // FIT-301 is busy with a PERSONAL booking by someone else
        val personalBusy = Booking(
            id = "b-personal-301",
            roomId = "FIT-301",
            roomNumber = 301,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = "secret-owner-uid-999",
            notes = "Private personal note",
            startAt = startAt14,
            endAt = endAt15,
            mode = BookingMode.PERSONAL
        )

        // FIT-303 is an OPEN booking with 28 maxCapacity and 2 participants (3 total -> 25 seats free)
        val openJoinable = Booking(
            id = "b-open-303",
            roomId = "FIT-303",
            roomNumber = 303,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = "secret-creator-uid-777",
            notes = "Secret creator note",
            startAt = startAt14,
            endAt = endAt15,
            mode = BookingMode.OPEN,
            maxCapacity = 28,
            participantIds = listOf("secret-part-1", "secret-part-2")
        )

        // Current student already has a booking earlier this week -> weekly limit conflict!
        val currentStudentUid = "student-current-uid"
        val existingStudentBookingSameWeek = Booking(
            id = "b-own-earlier",
            roomId = "MAIN-101",
            roomNumber = 101,
            building = BuildingType.MAIN,
            floor = 1,
            roomType = RoomType.LECTURE,
            dateKey = dateKey,
            dateLabel = "Сегодня",
            startHour = 9,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = currentStudentUid,
            startAt = BookingTimeUtils.computeStartAtMillis(dateKey, 9),
            endAt = BookingTimeUtils.computeStartAtMillis(dateKey, 10),
            mode = BookingMode.PERSONAL
        )

        val criteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Компьютерный класс в ФИТ на 3 этаже сегодня в 14:00",
            isTeacher = false,
            upcomingDays = listOf(dateKey to "Сегодня, 08 ноя"),
            defaultDayAndHour = 0 to 14
        )

        val result = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = criteria,
            allBookings = listOf(personalBusy, openJoinable, existingStudentBookingSameWeek),
            currentUserId = currentStudentUid,
            isTeacher = false,
            nowMs = nowMs
        )

        // Weekly limit conflict detected for student
        assertTrue(result.hasStudentWeeklyLimitConflict)

        // FIT-301 must NOT be in freeRooms or openJoinableRooms
        assertFalse(result.freeRooms.any { it.room.id == "FIT-301" })
        assertFalse(result.openJoinableRooms.any { it.room.id == "FIT-301" })

        // FIT-303 MUST be in openJoinableRooms with 25 available seats out of 28
        val openRec = result.openJoinableRooms.firstOrNull { it.room.id == "FIT-303" }
        assertTrue(openRec != null)
        assertEquals(25, openRec!!.availableSeatsInOpen)
        assertEquals(28, openRec.maxCapacityInOpen)

        // FIT-305 (another computer lab on floor 3) MUST be in freeRooms
        assertTrue(result.freeRooms.any { it.room.id == "FIT-305" })

        // Verify privacy: prompt sent to Gemini NEVER contains secret UIDs or private notes
        val prompt = kz.smartcampus.app.ai.CampusGeminiService.buildPrivacySafePrompt(
            userQuery = criteria.rawQuery,
            isTeacher = false,
            searchResult = result
        )
        assertFalse(prompt.contains("secret-owner-uid-999"))
        assertFalse(prompt.contains("secret-creator-uid-777"))
        assertFalse(prompt.contains("secret-part-1"))
        assertFalse(prompt.contains("Private personal note"))
        assertFalse(prompt.contains("Secret creator note"))
        assertTrue(prompt.contains("FIT-303"))
    }

    @Test
    fun firebaseAiModelConfigurationAndAppCheckFallbackIntegrity() {
        // 1. Primary model configuration & timeout
        assertEquals("gemini-3.5-flash-lite", kz.smartcampus.app.ai.CampusGeminiService.PRIMARY_MODEL)
        assertEquals(12_000L, kz.smartcampus.app.ai.CampusGeminiService.REQUEST_TIMEOUT_MS)

        val candidates = kz.smartcampus.app.ai.CampusGeminiService.modelCandidates
        assertEquals(listOf("gemini-3.5-flash-lite"), candidates)

        // 2. Ensure slow/obsolete models are completely removed from default path
        assertFalse(candidates.contains("gemini-3.8-flash"))
        assertFalse(candidates.contains("gemini-2.0-flash"))
        assertFalse(candidates.contains("gemini-2.5-flash"))

        // 3. Auth, App Check and Config errors must block model fallback and be classified accurately
        val appCheckError = IllegalStateException("Firebase App Check failed: invalid debug token")
        assertTrue(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(appCheckError))
        val appCheckBanner = kz.smartcampus.app.ai.CampusGeminiService.classifyAiError(appCheckError)
        assertTrue(appCheckBanner != null && appCheckBanner.contains("App Check"))

        val configError = RuntimeException("PERMISSION_DENIED: Firebase AI Logic API has not been used in project")
        assertTrue(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(configError))
        val configBanner = kz.smartcampus.app.ai.CampusGeminiService.classifyAiError(configError)
        assertTrue(configBanner != null && configBanner.contains("Firebase Console"))

        val authError = SecurityException("Unauthenticated: 401 Unauthorized user session")
        assertTrue(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(authError))
        val authBanner = kz.smartcampus.app.ai.CampusGeminiService.classifyAiError(authError)
        assertTrue(authBanner != null && authBanner.contains("аутентификации"))

        // Generic "firebaseai" mention without auth/401/403/api-key must NOT be misclassified as fatal auth/config
        val genericSdkError = RuntimeException("firebaseai transient error")
        assertFalse(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(genericSdkError))

        // 4. Quota (429) or transient not-found (404) should NOT be flagged as fatal auth/AppCheck
        val quotaError = RuntimeException("RESOURCE_EXHAUSTED: 429 Rate limit exceeded")
        assertFalse(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(quotaError))
        val quotaBanner = kz.smartcampus.app.ai.CampusGeminiService.classifyAiError(quotaError)
        assertTrue(quotaBanner != null && quotaBanner.contains("лимит"))

        val notFoundError = RuntimeException("404 Model not found")
        assertFalse(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(notFoundError))

        val networkError = java.net.UnknownHostException("Unable to resolve host")
        assertFalse(kz.smartcampus.app.ai.CampusGeminiService.isAuthAppCheckOrConfigError(networkError))
    }

    @Test
    fun smartCardLimitAndCompactPromptForBroadAndTargetedQueries() {
        val sampleDays = listOf(
            "2026-12-05" to "Сегодня, 05 дек",
            "2026-12-06" to "Завтра, 06 дек"
        )
        val tomorrowKey = "2026-12-06"
        val startAt14 = BookingTimeUtils.computeStartAtMillis(tomorrowKey, 14)
        val endAt15 = startAt14 + 3_600_000L
        val nowMs = startAt14 - 86_400_000L

        // 1. Broad query without bookings -> max 3 FREE cards, totalMatchingRoomsCount > 3, prompt has 3 rooms
        val broadCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "свободные завтра в 14:00",
            isTeacher = false,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        val broadResult = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = broadCriteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs
        )
        assertFalse(broadResult.isTargetedQuery)
        assertTrue(broadResult.totalMatchingRoomsCount > 3)
        assertEquals(3, broadResult.combinedRecommendations.size)
        assertTrue(
            broadResult.combinedRecommendations.all {
                it.availabilityKind == kz.smartcampus.app.ai.RoomAvailabilityKind.FREE
            }
        )

        val broadPrompt = kz.smartcampus.app.ai.CampusGeminiService.buildPrivacySafePrompt(
            userQuery = broadCriteria.rawQuery,
            isTeacher = false,
            searchResult = broadResult
        )
        val promptRoomLines = broadPrompt.lines().count { it.startsWith("- Каб. ") }
        assertEquals(3, promptRoomLines)

        // 2. Broad query with 2 OPEN bookings -> max 3 cards: 1 OPEN + 2 FREE
        val open1 = Booking(
            id = "b-open-1",
            roomId = "FIT-301",
            roomNumber = 301,
            building = BuildingType.FIT,
            floor = 3,
            roomType = RoomType.COMPUTER_LAB,
            dateKey = tomorrowKey,
            dateLabel = "Завтра",
            startHour = 14,
            duration = 1,
            status = BookingStatus.ACTIVE,
            userId = "owner-1",
            startAt = startAt14,
            endAt = endAt15,
            mode = BookingMode.OPEN,
            maxCapacity = 28
        )
        val open2 = open1.copy(id = "b-open-2", roomId = "FIT-302", roomNumber = 302, userId = "owner-2")
        val broadWithOpenResult = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = broadCriteria,
            allBookings = listOf(open1, open2),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs
        )
        assertEquals(3, broadWithOpenResult.combinedRecommendations.size)
        assertEquals(
            1,
            broadWithOpenResult.combinedRecommendations.count {
                it.availabilityKind == kz.smartcampus.app.ai.RoomAvailabilityKind.OPEN_JOINABLE
            }
        )
        assertEquals(
            2,
            broadWithOpenResult.combinedRecommendations.count {
                it.availabilityKind == kz.smartcampus.app.ai.RoomAvailabilityKind.FREE
            }
        )

        // 3. Targeted query with room number -> isTargetedQuery = true, max 1-2 cards
        val targetedCriteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Кабинет 304 в ФИТ завтра в 14:00",
            isTeacher = false,
            upcomingDays = sampleDays,
            defaultDayAndHour = 0 to 10
        )
        val targetedResult = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = targetedCriteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs
        )
        assertTrue(targetedResult.isTargetedQuery)
        assertEquals(1, targetedResult.combinedRecommendations.size)
        assertEquals("FIT-304", targetedResult.combinedRecommendations.first().room.id)
    }

    @Test
    fun sprint3FirestoreRoomMergeAndScheduleConflictInAiSearch() {
        // 1. ISO weekday mapping in Asia/Astana (1 = Mon .. 6 = Sat, 7 = Sun)
        assertEquals(1, BookingTimeUtils.getIsoDayOfWeek("2026-11-02")) // Monday
        assertEquals(6, BookingTimeUtils.getIsoDayOfWeek("2026-11-07")) // Saturday
        assertEquals(7, BookingTimeUtils.getIsoDayOfWeek("2026-11-08")) // Sunday

        // 2. Merge Firestore room overrides onto SampleData (adds FIT-113, FIT-414, disables FIT-305)
        val overrides = mapOf(
            "FIT-113" to kz.smartcampus.app.data.FirestoreRoomOverride(
                id = "FIT-113",
                building = BuildingType.FIT,
                floor = 1,
                number = 113,
                capacity = 32,
                pcsCount = 16,
                hasProjector = true,
                type = RoomType.COMPUTER_LAB,
                isActive = true
            ),
            "FIT-414" to kz.smartcampus.app.data.FirestoreRoomOverride(
                id = "FIT-414",
                building = BuildingType.FIT,
                floor = 4,
                number = 414,
                capacity = 30,
                pcsCount = 0,
                hasProjector = true,
                type = RoomType.LECTURE,
                isActive = true
            ),
            "FIT-305" to kz.smartcampus.app.data.FirestoreRoomOverride(
                id = "FIT-305",
                building = BuildingType.FIT,
                floor = 3,
                number = 305,
                capacity = 28,
                pcsCount = 28,
                hasProjector = true,
                type = RoomType.COMPUTER_LAB,
                isActive = false // Under maintenance!
            )
        )
        val merged = SampleData.mergeWithFirestoreRooms(overrides)
        assertEquals(152, merged.size)
        assertTrue(merged.containsKey("FIT-113"))
        assertTrue(merged.containsKey("FIT-414"))
        assertFalse(merged.getValue("FIT-305").isActive)

        val fitFloor1Rooms = SampleData.getMergedRoomsFor(BuildingType.FIT, 1, merged)
        assertEquals(13, fitFloor1Rooms.size)
        // Ensure recomputed bounds on a 13-room floor never overlap horizontally on the same row
        val topRow = fitFloor1Rooms.filter { it.bounds.y < 0.5f }.sortedBy { it.bounds.x }
        for (i in 0 until topRow.lastIndex) {
            assertTrue(
                "Adjacent rooms on FIT floor 1 should not overlap",
                topRow[i].bounds.x + topRow[i].bounds.width <= topRow[i + 1].bounds.x + 0.0001f
            )
        }

        // 3. Permanent schedule slot on Monday (2026-11-02) 14:00-15:00 in FIT-304
        val monDateKey = "2026-11-02"
        val nowMs = BookingTimeUtils.computeStartAtMillis(monDateKey, 10)
        val scheduledSlot = kz.smartcampus.app.data.PermanentScheduleSlot(
            sessionId = "sem1-s1",
            semester = 1,
            dayOfWeek = 1,
            dayName = "Пн",
            slotIndex = 7,
            startHour = 14,
            endHour = 15,
            startMinute = 0,
            endMinute = 50,
            timeLabel = "14:00 - 14:50",
            roomId = "FIT-304",
            building = "FIT",
            floor = 3,
            roomNumber = 304,
            roomCapacity = 28,
            roomPcsCount = 28,
            roomType = "COMPUTER_LAB",
            discipline = "Алгоритмы и структуры данных",
            sessionType = "lab",
            course = 2,
            level = "bachelor",
            groupName = "ИС-21",
            students = 24,
            effectiveStudents = 24,
            teacher = "Иванов И.И."
        )

        // Broad search on floor 3 FIT on Monday 14:00 excludes both FIT-304 (scheduled) and FIT-305 (inactive)
        val floor3Criteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Свободные аудитории на 3 этаже в ФИТ сегодня в 14:00",
            isTeacher = false,
            upcomingDays = listOf(monDateKey to "Сегодня, 02 ноя"),
            defaultDayAndHour = 0 to 14
        )
        val floor3Search = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = floor3Criteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs,
            roomsById = merged,
            permanentSchedules = listOf(scheduledSlot)
        )
        assertFalse(floor3Search.freeRooms.any { it.room.id == "FIT-304" })
        assertFalse(floor3Search.freeRooms.any { it.room.id == "FIT-305" })

        // Targeted query for room 304 reports exact scheduled lesson details
        val room304Criteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Свободна ли 304 в ФИТ сегодня в 14:00?",
            isTeacher = false,
            upcomingDays = listOf(monDateKey to "Сегодня, 02 ноя"),
            defaultDayAndHour = 0 to 14
        )
        val room304Search = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = room304Criteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs,
            roomsById = merged,
            permanentSchedules = listOf(scheduledSlot)
        )
        assertTrue(room304Search.requestedRoomBusyStatus?.contains("Алгоритмы и структуры данных") == true)
        assertTrue(room304Search.requestedRoomBusyStatus?.contains("ИС-21") == true)
        assertTrue(room304Search.requestedRoomBusyStatus?.contains("Иванов И.И.") == true)

        // Targeted query for new room 113 parses 113 and finds FIT-113 as free!
        val room113Criteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Кабинет 113 в ФИТ сегодня в 14:00",
            isTeacher = false,
            upcomingDays = listOf(monDateKey to "Сегодня, 02 ноя"),
            defaultDayAndHour = 0 to 14
        )
        assertEquals(113, room113Criteria.roomNumber)
        val room113Search = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = room113Criteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs,
            roomsById = merged,
            permanentSchedules = listOf(scheduledSlot)
        )
        assertEquals(1, room113Search.freeRooms.size)
        assertEquals("FIT-113", room113Search.freeRooms.first().room.id)

        // Targeted query for disabled room 305 reports maintenance ("на ремонте")
        val room305Criteria = kz.smartcampus.app.ai.CampusRoomSearchEngine.parseQuery(
            query = "Кабинет 305 в ФИТ сегодня в 14:00",
            isTeacher = false,
            upcomingDays = listOf(monDateKey to "Сегодня, 02 ноя"),
            defaultDayAndHour = 0 to 14
        )
        val room305Search = kz.smartcampus.app.ai.CampusRoomSearchEngine.searchRooms(
            criteria = room305Criteria,
            allBookings = emptyList(),
            currentUserId = "student-1",
            isTeacher = false,
            nowMs = nowMs,
            roomsById = merged,
            permanentSchedules = listOf(scheduledSlot)
        )
        assertTrue(room305Search.requestedRoomBusyStatus?.contains("ремонт") == true)
    }
}
