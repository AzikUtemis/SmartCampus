package kz.smartcampus.app.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.Room
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.components.GoldButton
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapBookingScreen(
    initialBuilding: BuildingType = BuildingType.MAIN,
    initialFloor: Int? = null,
    initialRoomId: String? = null,
    initialDateKey: String? = null,
    initialStartHour: Int? = null,
    initialDuration: Int? = null,
    allBookings: List<Booking> = emptyList(),
    userBookings: List<Booking> = emptyList(),
    roomsById: Map<String, Room> = SampleData.allRoomsById,
    permanentSchedules: List<PermanentScheduleSlot> = emptyList(),
    isTeacher: Boolean = false,
    currentUserId: String? = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
    onBookRoom: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit,
    onJoinOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onLeaveOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> }
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark
    val scope = rememberCoroutineScope()

    val preselectedRoom = remember(initialRoomId, roomsById) {
        initialRoomId?.let { roomsById[it] ?: SampleData.allRoomsById[it] }
    }
    var selectedBuilding by remember(initialBuilding, preselectedRoom?.id) {
        mutableStateOf(preselectedRoom?.building ?: initialBuilding)
    }
    var selectedFloor by remember(initialBuilding, initialFloor, preselectedRoom?.id) {
        val targetBld = preselectedRoom?.building ?: initialBuilding
        val targetFl = preselectedRoom?.floor ?: initialFloor ?: 1
        mutableIntStateOf(targetFl.coerceIn(1, targetBld.floors))
    }
    var selectedRoom by remember(initialRoomId) { mutableStateOf(preselectedRoom) }

    LaunchedEffect(roomsById, initialRoomId) {
        val currentSel = selectedRoom
        if (currentSel != null) {
            roomsById[currentSel.id]?.let { updated -> selectedRoom = updated }
        } else if (initialRoomId != null) {
            roomsById[initialRoomId]?.let { found ->
                selectedBuilding = found.building
                selectedFloor = found.floor.coerceIn(1, found.building.floors)
                selectedRoom = found
            }
        }
    }

    val daysList = remember { BookingTimeUtils.getUpcomingDays(7) }
    val initialSlot = remember { BookingTimeUtils.defaultInitialDayAndHour() }
    var selectedDayIndex by remember(initialDateKey) {
        val matchedIdx = initialDateKey?.let { key ->
            daysList.indexOfFirst { it.first == key }.takeIf { it >= 0 }
        }
        mutableIntStateOf(matchedIdx ?: initialSlot.first.coerceIn(0, daysList.lastIndex))
    }
    var selectedHour by remember(initialStartHour) {
        mutableIntStateOf((initialStartHour ?: initialSlot.second).coerceIn(8, 19))
    }
    var selectedDuration by remember(initialDuration, isTeacher) {
        val maxDur = if (isTeacher) 3 else 1
        mutableIntStateOf((initialDuration ?: 1).coerceIn(1, maxDur))
    }

    LaunchedEffect(isTeacher) {
        if (!isTeacher && selectedDuration > 1) {
            selectedDuration = 1
        }
    }

    val selectedDateKey = daysList[selectedDayIndex].first
    val selectedDateLabel = daysList[selectedDayIndex].second
    val selectedStartAt = remember(selectedDateKey, selectedHour) {
        BookingTimeUtils.computeStartAtMillis(selectedDateKey, selectedHour)
    }
    val selectedEndAt = remember(selectedStartAt, selectedDuration) {
        selectedStartAt + selectedDuration * 3_600_000L
    }

    // Загрузка комнат для текущего корпуса и этажа (с учётом синхронизированных rooms из Firestore)
    val rooms = remember(selectedBuilding, selectedFloor, roomsById) {
        SampleData.getMergedRoomsFor(selectedBuilding, selectedFloor, roomsById)
    }

    val selectedDayOfWeek = remember(selectedDateKey) {
        BookingTimeUtils.getIsoDayOfWeek(selectedDateKey)
    }
    val defaultSemester = remember { BookingTimeUtils.resolveDefaultSemester() }
    val activeSemesterSchedules = if (permanentSchedules.any { it.semester == defaultSemester }) {
        permanentSchedules.filter { it.semester == defaultSemester }
    } else {
        permanentSchedules
    }

    // Недоступные аудитории (isActive == false -> На ремонте)
    val inactiveRoomIds = rooms.filter { !it.isActive }.map { it.id }.toSet()

    // Пары из permanent_schedules на выбранный день недели (Пн–Сб) и интервал
    val currentScheduledRoomIds = activeSemesterSchedules
        .filter { it.overlaps(selectedDayOfWeek, selectedHour, selectedDuration) }
        .map { it.roomId }
        .toSet() - inactiveRoomIds

    // Реальная занятость аудиторий на выбранный интервал времени.
    // Вычисляется напрямую при рекомпозиции (без обёртки в remember с key=allBookings),
    // чтобы изменения SnapshotStateList немедленно обновляли Compose UI без задержек.
    val currentIntervalBookings = allBookings.filter {
        it.isOccupyingRoom() && it.overlaps(selectedStartAt, selectedEndAt)
    }
    // Ашық бронь (OPEN) — жёлтая для всех пользователей, включая создателя
    val openBookedRoomIds = currentIntervalBookings
        .filter { b -> b.mode == BookingMode.OPEN && b.roomId !in inactiveRoomIds && b.roomId !in currentScheduledRoomIds }
        .map { it.roomId }
        .toSet()
    // Жеке бронь (PERSONAL) собственная — зелёная
    val myPersonalBookedRoomIds = currentIntervalBookings
        .filter { b ->
            b.roomId !in inactiveRoomIds && b.roomId !in currentScheduledRoomIds &&
            b.mode == BookingMode.PERSONAL && (
                    (currentUserId != null && b.userId.isNotBlank() && b.userId == currentUserId) ||
                            userBookings.any { ub -> ub.id == b.id }
                    )
        }
        .map { it.roomId }
        .toSet()
    // Жеке бронь (PERSONAL) чужая — красная
    val otherPersonalBusyRoomIds = currentIntervalBookings
        .filter { b ->
            b.roomId !in inactiveRoomIds &&
                    b.roomId !in currentScheduledRoomIds &&
                    b.roomId !in openBookedRoomIds &&
                    b.roomId !in myPersonalBookedRoomIds
        }
        .map { it.roomId }
        .toSet()
    val allBusyRoomIds = inactiveRoomIds + currentScheduledRoomIds + openBookedRoomIds + myPersonalBookedRoomIds + otherPersonalBusyRoomIds

    val isIntervalInPast = selectedStartAt <= BookingTimeUtils.nowMillis()
    val freeRoomsCount = rooms.count { it.id !in allBusyRoomIds }

    // Состояние панорамирования и масштаба для чертежа Canvas
    var scale by remember { mutableFloatStateOf(1.0f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(0.5f, 3.5f)
        offsetX += offsetChange.x
        offsetY += offsetChange.y
    }

    // Modal Bottom Sheet в стиле 2ГИС
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var showBottomSheet by remember { mutableStateOf(false) }

    LaunchedEffect(selectedRoom) {
        if (selectedRoom != null) {
            showBottomSheet = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ext.mapBackground)
    ) {
        // -------------------------------------------------------------------
        // 1. Полноэкранный интерактивный чертеж этажа (Canvas с transformable)
        // -------------------------------------------------------------------
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxSize()
                .transformable(state = transformState)
                .pointerInput(rooms) {
                    detectTapGestures { tapOffset ->
                        val canvasCenterX = size.width / 2f
                        val canvasCenterY = size.height / 2f

                        val blueprintWidth = 1050f
                        val blueprintHeight = 580f
                        val blueprintOriginX = canvasCenterX - blueprintWidth / 2f
                        val blueprintOriginY = canvasCenterY - blueprintHeight / 2f

                        val transformedTapX = (tapOffset.x - offsetX - canvasCenterX) / scale + canvasCenterX
                        val transformedTapY = (tapOffset.y - offsetY - canvasCenterY) / scale + canvasCenterY

                        val relativeX = transformedTapX - blueprintOriginX
                        val relativeY = transformedTapY - blueprintOriginY

                        val clicked = rooms.firstOrNull { room ->
                            relativeX >= room.bounds.x &&
                                    relativeX <= room.bounds.x + room.bounds.width &&
                                    relativeY >= room.bounds.y &&
                                    relativeY <= room.bounds.y + room.bounds.height
                        }

                        if (clicked != null) {
                            selectedRoom = clicked
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        ) {
            val canvasW = size.width
            val canvasH = size.height

            val bpW = 1050f
            val bpH = 580f
            val bpX = (canvasW - bpW) / 2f
            val bpY = (canvasH - bpH) / 2f

            // Сетка чертежа (Grid в стиле архитектурного САПР)
            val gridStep = 40f
            var gx = 0f
            while (gx < canvasW) {
                drawLine(
                    color = ext.mapGrid,
                    start = Offset(gx, 0f),
                    end = Offset(gx, canvasH),
                    strokeWidth = 1f
                )
                gx += gridStep
            }
            var gy = 0f
            while (gy < canvasH) {
                drawLine(
                    color = ext.mapGrid,
                    start = Offset(0f, gy),
                    end = Offset(canvasW, gy),
                    strokeWidth = 1f
                )
                gy += gridStep
            }

            // Внешние несущие стены здания
            drawRoundRect(
                color = ext.mapWall.copy(alpha = 0.25f),
                topLeft = Offset(bpX - 10f, bpY - 10f),
                size = Size(bpW + 20f, bpH + 20f),
                cornerRadius = CornerRadius(24f, 24f),
                style = Stroke(width = 6f)
            )

            // Коридор (главная продольная артерия этажа)
            drawRoundRect(
                color = ext.mapCorridor,
                topLeft = Offset(bpX + 40f, bpY + 240f),
                size = Size(bpW - 80f, 100f),
                cornerRadius = CornerRadius(12f, 12f)
            )

            drawRoundRect(
                color = ext.mapWall.copy(alpha = 0.4f),
                topLeft = Offset(bpX + 40f, bpY + 240f),
                size = Size(bpW - 80f, 100f),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 2f)
            )

            // Текст коридора
            drawContext.canvas.nativeCanvas.apply {
                val corridorPaint = Paint().apply {
                    color = if (isDark) 0xFF7EA3DC.toInt() else 0xFF4A5873.toInt()
                    textSize = 22f
                    isAntiAlias = true
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.2f
                }
                drawText(
                    "КОРИДОР  •  ${selectedBuilding.shortTitle.uppercase()}  •  ${selectedFloor} ЭТАЖ",
                    bpX + bpW / 2f,
                    bpY + 298f,
                    corridorPaint
                )
            }

            // Лестница слева
            drawRoundRect(
                color = ext.roomService,
                topLeft = Offset(bpX + 10f, bpY + 240f),
                size = Size(26f, 100f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Лестница справа
            drawRoundRect(
                color = ext.roomService,
                topLeft = Offset(bpX + bpW - 36f, bpY + 240f),
                size = Size(26f, 100f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Отрисовка всех комнат на чертеже с динамической занятостью из Firestore
            rooms.forEach { room ->
                val rx = bpX + room.bounds.x
                val ry = bpY + room.bounds.y
                val rw = room.bounds.width
                val rh = room.bounds.height
                val isSelected = selectedRoom?.id == room.id
                val isInactive = !room.isActive || room.id in inactiveRoomIds
                val isScheduledClass = !isInactive && room.id in currentScheduledRoomIds
                val isOpenBooking = room.id in openBookedRoomIds
                val isMyPersonalBooking = room.id in myPersonalBookedRoomIds
                val isOtherPersonalBooking = room.id in otherPersonalBusyRoomIds

                val fillColor = when {
                    isSelected -> ext.gold.copy(alpha = 0.35f)
                    isInactive -> if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0) // Серый — На ремонте
                    isScheduledClass -> if (isDark) Color(0xFF2D1B4E) else Color(0xFFEDE9FE) // Фиолетовый — Занятие по расписанию
                    isOpenBooking -> if (isDark) Color(0xFF3D3112) else Color(0xFFFEF3C7) // Жёлтый для открытой брони (Ашық бронь)
                    isMyPersonalBooking -> if (isDark) Color(0xFF0F3826) else Color(0xFFD1FAE5) // Зелёный для собственной личной брони (Жеке бронь)
                    isOtherPersonalBooking -> ext.roomBusy // Красный для чужой личной брони
                    else -> ext.roomFree // Синий для свободных аудиторий
                }

                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(rx, ry),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(14f, 14f)
                )

                val borderColor = when {
                    isSelected -> ext.gold
                    isInactive -> Color(0xFF64748B)
                    isScheduledClass -> Color(0xFF8B5CF6)
                    isOpenBooking -> Color(0xFFF59E0B)
                    isMyPersonalBooking -> Color(0xFF10B981)
                    isOtherPersonalBooking -> Color(0xFFEF4444).copy(alpha = 0.7f)
                    else -> ext.roomBorder.copy(alpha = 0.6f)
                }
                val borderWidth = if (isSelected) 3.5f else 1.5f

                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(rx, ry),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(14f, 14f),
                    style = Stroke(width = borderWidth)
                )

                val doorY = if (ry < bpY + 240f) ry + rh else ry
                drawLine(
                    color = ext.gold,
                    start = Offset(rx + rw / 2f - 16f, doorY),
                    end = Offset(rx + rw / 2f + 16f, doorY),
                    strokeWidth = 3f
                )

                drawContext.canvas.nativeCanvas.apply {
                    val numberPaint = Paint().apply {
                        color = when {
                            isSelected -> if (isDark) 0xFFFDF2D0.toInt() else 0xFF0A1A3A.toInt()
                            isInactive -> if (isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt()
                            isScheduledClass -> if (isDark) 0xFFEDE9FE.toInt() else 0xFF4C1D95.toInt()
                            isOpenBooking -> if (isDark) 0xFFFEF3C7.toInt() else 0xFF78350F.toInt()
                            isMyPersonalBooking -> if (isDark) 0xFFD1FAE5.toInt() else 0xFF065F46.toInt()
                            isOtherPersonalBooking -> if (isDark) 0xFFFEE2E2.toInt() else 0xFF991B1B.toInt()
                            else -> if (isDark) 0xFFF7F9FD.toInt() else 0xFF0C1938.toInt()
                        }
                        textSize = 28f
                        isFakeBoldText = true
                        isAntiAlias = true
                        textAlign = Paint.Align.CENTER
                    }

                    val typePaint = Paint().apply {
                        color = when {
                            isSelected -> 0xFFD4AF37.toInt()
                            isInactive -> if (isDark) 0xFF64748B.toInt() else 0xFF64748B.toInt()
                            isScheduledClass -> if (isDark) 0xFFC4B5FD.toInt() else 0xFF7C3AED.toInt()
                            isOpenBooking -> if (isDark) 0xFFFBBF24.toInt() else 0xFFD97706.toInt()
                            isMyPersonalBooking -> if (isDark) 0xFF34D399.toInt() else 0xFF059669.toInt()
                            isOtherPersonalBooking -> if (isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
                            else -> if (isDark) 0xFFBDC8DD.toInt() else 0xFF5A667A.toInt()
                        }
                        textSize = 15f
                        isAntiAlias = true
                        textAlign = Paint.Align.CENTER
                    }

                    val subLabel = when {
                        isInactive -> "Ремонт"
                        isScheduledClass -> "Пара"
                        else -> room.type.badge
                    }
                    drawText("${room.number}", rx + rw / 2f, ry + rh / 2f - 4f, numberPaint)
                    drawText(subLabel, rx + rw / 2f, ry + rh / 2f + 24f, typePaint)
                }

                val dotColor = when {
                    isInactive -> Color(0xFF64748B)
                    isScheduledClass -> Color(0xFF8B5CF6)
                    isOpenBooking -> Color(0xFFF59E0B)
                    isMyPersonalBooking -> Color(0xFF10B981)
                    isOtherPersonalBooking -> Color(0xFFEF4444)
                    else -> ext.statusFree
                }
                drawCircle(
                    color = dotColor,
                    radius = 5f,
                    center = Offset(rx + rw - 14f, ry + 14f)
                )
            }
        }

        // -------------------------------------------------------------------
        // 2. Верхняя панель: выбор корпуса, этажа, даты, времени и длительности
        // -------------------------------------------------------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .align(Alignment.TopCenter)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = 12.dp
            ) {
                Column(modifier = Modifier.padding(11.dp)) {
                    // Заголовок + индикатор доступности на выбранный интервал
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Интерактивная карта кампуса",
                            color = ext.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isIntervalInPast) Color(0x22EF4444)
                                    else if (freeRoomsCount > 0) ext.statusFree.copy(alpha = 0.16f)
                                    else ext.statusBusy.copy(alpha = 0.16f)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isIntervalInPast) Color(0xFFEF4444)
                                        else if (freeRoomsCount > 0) ext.statusFree
                                        else ext.statusBusy
                                    )
                            )
                            Text(
                                text = if (isIntervalInPast) {
                                    "В прошлом"
                                } else {
                                    "Свободно: $freeRoomsCount/${rooms.size}"
                                },
                                color = if (isIntervalInPast) Color(0xFFEF4444)
                                else if (freeRoomsCount > 0) ext.statusFree
                                else ext.statusBusy,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    // Выбор корпуса
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BuildingType.values().forEach { bld ->
                            val isSel = bld == selectedBuilding
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSel) ext.gold else if (isDark) Color(0x331E3A70) else Color(0xFFE8EEF8)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSel) ext.gold else Color.Transparent,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        selectedBuilding = bld
                                        if (selectedFloor > bld.floors) {
                                            selectedFloor = 1
                                        }
                                        selectedRoom = null
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bld.shortTitle,
                                    color = if (isSel) Gold950 else ext.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    // Этажи + выбор длительности
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Этаж:",
                                color = ext.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            (1..selectedBuilding.floors).forEach { f ->
                                val isFlSel = f == selectedFloor
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isFlSel) ext.gold else if (isDark) Color(0x22FFFFFF) else Color(0xFFEEF2F8)
                                        )
                                        .border(
                                            1.dp,
                                            if (isFlSel) ext.gold else ext.textSecondary.copy(alpha = 0.2f),
                                            CircleShape
                                        )
                                        .clickable {
                                            selectedFloor = f
                                            selectedRoom = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$f",
                                        color = if (isFlSel) Gold950 else ext.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Компактный переключатель длительности (60м для студента, до 180м для преподавателя)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val durations = if (isTeacher) listOf(1, 2, 3) else listOf(1)
                            durations.forEach { dur ->
                                val isDurSel = dur == selectedDuration
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isDurSel) ext.gold.copy(alpha = 0.22f)
                                            else if (isDark) Color(0x22FFFFFF) else Color(0xFFEEF2F8)
                                        )
                                        .border(
                                            1.dp,
                                            if (isDurSel) ext.gold else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedDuration = dur }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${dur * 60}м",
                                        color = if (isDurSel) ext.gold else ext.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    // Компактная строка выбора даты (Asia/Astana)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(13.dp)
                        )
                        daysList.forEachIndexed { idx, (_, label) ->
                            val isDaySel = idx == selectedDayIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (isDaySel) ext.gold
                                        else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                                    )
                                    .clickable { selectedDayIndex = idx }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isDaySel) Gold950 else ext.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (isDaySel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Компактная строка выбора времени начала (Asia/Astana)
                    val nowMs = BookingTimeUtils.nowMillis()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(13.dp)
                        )
                        (8..19).forEach { hour ->
                            val isHourSel = hour == selectedHour
                            val slotMs = BookingTimeUtils.computeStartAtMillis(selectedDateKey, hour)
                            val isPastHour = slotMs <= nowMs
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        when {
                                            isHourSel -> ext.gold
                                            isPastHour -> if (isDark) Color(0x18FFFFFF) else Color(0xFFE2E8F0)
                                            else -> if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                                        }
                                    )
                                    .clickable { selectedHour = hour }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = String.format("%02d:00", hour),
                                    color = when {
                                        isHourSel -> Gold950
                                        isPastHour -> ext.textSecondary.copy(alpha = 0.5f)
                                        else -> ext.textPrimary
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (isHourSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // -------------------------------------------------------------------
        // 3. Плавающие кнопки управления зумом (AutoCAD / 2ГИС)
        // -------------------------------------------------------------------
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MapControlFab(
                icon = Icons.Rounded.Add,
                onClick = { scale = (scale * 1.25f).coerceAtMost(3.5f) }
            )
            MapControlFab(
                icon = Icons.Rounded.Remove,
                onClick = { scale = (scale / 1.25f).coerceAtLeast(0.5f) }
            )
            MapControlFab(
                icon = Icons.Rounded.CenterFocusStrong,
                onClick = {
                    scale = 1.0f
                    offsetX = 0f
                    offsetY = 0f
                }
            )
        }

        // -------------------------------------------------------------------
        // 4. Нижняя панель: Компактная легенда цветов + подсказка выбранного интервала
        // -------------------------------------------------------------------
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 85.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Компактная легенда цветов
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) Color(0xDD071228) else Color(0xEEFFFFFF))
                    .border(1.dp, ext.gold.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MapLegendItem(color = Color(0xFF10B981), label = "Своя")
                MapLegendItem(color = Color(0xFFF59E0B), label = "Ашық")
                MapLegendItem(color = Color(0xFF8B5CF6), label = "Пара")
                MapLegendItem(color = Color(0xFFEF4444), label = "Занято")
                MapLegendItem(color = if (isDark) Color(0xFF5A82C2) else Color(0xFF3B82F6), label = "Свободно")
            }

            // Подсказка выбранного интервала
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isDark) Color(0xCC071228) else Color(0xDDFFFFFF))
                    .border(1.dp, ext.gold.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = String.format(
                        "%s • %02d:00–%02d:00 (Астана) • Нажмите на кабинет",
                        selectedDateLabel,
                        selectedHour,
                        selectedHour + selectedDuration
                    ),
                    color = ext.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // -------------------------------------------------------------------
        // 5. ModalBottomSheet при клике на кабинет (Стиль 2ГИС)
        // -------------------------------------------------------------------
        if (showBottomSheet && selectedRoom != null) {
            val room = selectedRoom!!
            ModalBottomSheet(
                onDismissRequest = {
                    showBottomSheet = false
                    selectedRoom = null
                },
                sheetState = sheetState,
                containerColor = if (isDark) Color(0xFF0A1A3A) else Color.White,
                scrimColor = Color(0x99000000)
            ) {
                RoomDetailBottomSheetContent(
                    room = room,
                    daysList = daysList,
                    selectedDayIndex = selectedDayIndex,
                    onSelectDayIndex = { selectedDayIndex = it },
                    selectedHour = selectedHour,
                    onSelectHour = { selectedHour = it },
                    selectedDuration = selectedDuration,
                    onSelectDuration = { selectedDuration = it },
                    isTeacher = isTeacher,
                    allBookings = allBookings,
                    userBookings = userBookings,
                    permanentSchedules = activeSemesterSchedules,
                    currentUserId = currentUserId,
                    onDismiss = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            showBottomSheet = false
                            selectedRoom = null
                        }
                    },
                    onBook = { booking, onResult ->
                        onBookRoom(booking) { result ->
                            onResult(result)
                            if (result.isSuccess) {
                                scope.launch { sheetState.hide() }.invokeOnCompletion {
                                    showBottomSheet = false
                                    selectedRoom = null
                                }
                            }
                        }
                    },
                    onJoinOpenBooking = onJoinOpenBooking,
                    onLeaveOpenBooking = onLeaveOpenBooking
                )
            }
        }
    }
}

@Composable
private fun MapControlFab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDark) Color(0xCC0E2248) else Color(0xEEFFFFFF))
            .border(1.dp, ext.gold.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ext.gold,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun RoomDetailBottomSheetContent(
    room: Room,
    daysList: List<Pair<String, String>>,
    selectedDayIndex: Int,
    onSelectDayIndex: (Int) -> Unit,
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
    selectedDuration: Int,
    onSelectDuration: (Int) -> Unit,
    isTeacher: Boolean,
    allBookings: List<Booking>,
    userBookings: List<Booking>,
    permanentSchedules: List<PermanentScheduleSlot> = emptyList(),
    currentUserId: String? = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid,
    onDismiss: () -> Unit,
    onBook: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit,
    onJoinOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onLeaveOpenBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> }
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var isSubmitting by remember { mutableStateOf(false) }
    var isParticipantActionSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedMode by remember { mutableStateOf(BookingMode.PERSONAL) }

    val (selectedDateKey, selectedDateLabel) = daysList[selectedDayIndex]
    val selectedDayOfWeek = remember(selectedDateKey) {
        BookingTimeUtils.getIsoDayOfWeek(selectedDateKey)
    }
    val selectedStartAt = remember(selectedDateKey, selectedHour) {
        BookingTimeUtils.computeStartAtMillis(selectedDateKey, selectedHour)
    }
    val selectedEndAt = remember(selectedStartAt, selectedDuration) {
        selectedStartAt + selectedDuration * 3_600_000L
    }

    val nowMs = BookingTimeUtils.nowMillis()
    val isInPast = selectedStartAt <= nowMs
    val isRoomInactive = !room.isActive

    // Проверка занятия по постоянному учебному расписанию (permanent_schedules)
    val overlappingScheduleSlots = permanentSchedules.filter {
        it.roomId == room.id && it.overlaps(selectedDayOfWeek, selectedHour, selectedDuration)
    }
    val currentScheduledSlot = overlappingScheduleSlots.firstOrNull()
    val isScheduledClass = currentScheduledSlot != null

    // Реальные активные бронирования этой аудитории на выбранный интервал.
    // Вычисляется напрямую без remember(allBookings), чтобы Compose мгновенно рекомпоновал состояние.
    val overlappingRoomBookings = allBookings.filter {
        it.roomId == room.id && it.isOccupyingRoom() && it.overlaps(selectedStartAt, selectedEndAt)
    }
    val currentRoomOpenBooking = overlappingRoomBookings.firstOrNull { it.mode == BookingMode.OPEN }
    val currentRoomMyBooking = overlappingRoomBookings.firstOrNull {
        (currentUserId != null && it.userId.isNotBlank() && it.userId == currentUserId) ||
                userBookings.any { ub -> ub.id == it.id }
    }
    val currentRoomOtherBooking = if (currentRoomMyBooking == null) {
        overlappingRoomBookings.firstOrNull()
    } else null

    val isOpenBooking = !isRoomInactive && !isScheduledClass && currentRoomOpenBooking != null
    val isMyBooking = !isRoomInactive && !isScheduledClass && currentRoomMyBooking != null
    val isOtherBooking = !isRoomInactive && !isScheduledClass && currentRoomOtherBooking != null
    val isSlotBusy = isRoomInactive || isScheduledClass || isOpenBooking || isMyBooking || isOtherBooking

    val isRoomCapacityConfigured = room.seats > 0
    val hasUnconfiguredOpenCapacityForCreate = selectedMode == BookingMode.OPEN && !isRoomCapacityConfigured

    // Проверка недельного лимита для студента (максимум 1 созданное бронирование в неделю;
    // только бронирования, созданные самим студентом: it.userId == currentUserId).
    val selectedWeekSlot = BookingTimeUtils.computeWeekSlot(selectedStartAt)
    val hasStudentWeeklyLimitConflict = !isTeacher && !isMyBooking && userBookings.any {
        it.status != BookingStatus.CANCELLED &&
                (currentUserId == null || it.userId == currentUserId) &&
                BookingTimeUtils.computeWeekSlot(it.startAt) == selectedWeekSlot
    }

    LaunchedEffect(selectedDayIndex, selectedHour, selectedDuration, room.id, selectedMode) {
        errorMessage = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
    ) {
        // Заголовок и кнопка закрытия
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Аудитория ${room.number}",
                    color = ext.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${room.building.title} • ${room.floor} этаж",
                    color = ext.gold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    tint = ext.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Горизонтальная лента фотографий
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(room.photos) { photoRes ->
                Box(
                    modifier = Modifier
                        .width(260.dp)
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, ext.gold.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = photoRes),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Тип кабинета и динамический статус доступности на выбранный интервал
        val statusColor = when {
            isRoomInactive -> Color(0xFF64748B)
            isScheduledClass -> Color(0xFF8B5CF6)
            isInPast -> Color(0xFFEF4444)
            isOpenBooking -> Color(0xFFF59E0B)
            isMyBooking -> Color(0xFF10B981)
            isOtherBooking -> Color(0xFFEF4444)
            else -> ext.statusFree
        }
        val statusText = when {
            isRoomInactive -> "На ремонте (недоступна)"
            isScheduledClass -> "Занятие по расписанию"
            isInPast -> "Время в прошлом"
            isOpenBooking -> "Ашық бронь (Открытая бронь)"
            isMyBooking -> "Жеке бронь (Ваша бронь)"
            isOtherBooking -> "Занято (Жеке бронь)"
            else -> "Свободно для брони"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.gold.copy(alpha = 0.18f))
                    .border(1.dp, ext.gold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = room.type.title,
                    color = ext.gold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 0. Карточка пары из постоянного расписания кафедры (permanent_schedules)
        if (currentScheduledSlot != null && !isRoomInactive) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) Color(0x288B5CF6) else Color(0x188B5CF6))
                    .border(1.5.dp, Color(0xFF8B5CF6), RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF8B5CF6))
                            )
                            Text(
                                text = "Занятие по расписанию • ${currentScheduledSlot.sessionBadge}",
                                color = if (isDark) Color(0xFFC4B5FD) else Color(0xFF6D28D9),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${currentScheduledSlot.dayName} • ${currentScheduledSlot.timeLabel}",
                            color = ext.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    HorizontalDivider(color = Color(0x338B5CF6), thickness = 1.dp)

                    Text(
                        text = currentScheduledSlot.discipline,
                        color = ext.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Учебная группа", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = "${currentScheduledSlot.groupName} (${currentScheduledSlot.effectiveStudents} ст.)",
                                color = ext.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                            Text(text = "Преподаватель", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = currentScheduledSlot.teacher,
                                color = ext.gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 1. Карточка открытой брони (Ашық бронь — жёлтая) с присоединением/выходом и контролем вместимости
        if (currentRoomOpenBooking != null && !isScheduledClass && !isRoomInactive) {
            val isOwnerOfOpen = (currentUserId != null && currentRoomOpenBooking.userId.isNotBlank() && currentRoomOpenBooking.userId == currentUserId) ||
                    userBookings.any { ub -> ub.id == currentRoomOpenBooking.id }
            val isJoined = currentRoomOpenBooking.isParticipant(currentUserId)
            val canJoinNow = currentRoomOpenBooking.canUserJoin(currentUserId, nowMs)
            val canLeaveNow = currentRoomOpenBooking.canUserLeave(currentUserId, nowMs)

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) Color(0x26F59E0B) else Color(0x1FF59E0B))
                    .border(1.5.dp, Color(0xFFF59E0B), RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B))
                            )
                            Text(
                                text = "Ашық бронь • Открытая бронь",
                                color = Color(0xFFF59E0B),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Тихая учёба и работа",
                            color = ext.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    HorizontalDivider(color = Color(0x33F59E0B), thickness = 1.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(text = "Дата и время слота", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = "${currentRoomOpenBooking.dateLabel} • ${currentRoomOpenBooking.timeSlotLabel}",
                                color = ext.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "Участники и вместимость", color = ext.textSecondary, fontSize = 11.sp)
                            if (currentRoomOpenBooking.hasConfiguredCapacity) {
                                Text(
                                    text = "${currentRoomOpenBooking.totalParticipantsCount} / ${currentRoomOpenBooking.maxCapacity} мест",
                                    color = if (currentRoomOpenBooking.isFull) Color(0xFFEF4444) else Color(0xFFF59E0B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    text = "Вместимость не настроена",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    when {
                        isOwnerOfOpen -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Вы создатель этой открытой брони",
                                    color = Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Код: ${currentRoomOpenBooking.qrCode}",
                                    color = ext.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        isJoined -> {
                            Text(
                                text = "Вы участвуете в этой открытой брони (лимит недели не расходуется)",
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (canLeaveNow) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isDark) Color(0x33EF4444) else Color(0x22EF4444))
                                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isParticipantActionSubmitting) {
                                            isParticipantActionSubmitting = true
                                            errorMessage = null
                                            onLeaveOpenBooking(currentRoomOpenBooking) { result ->
                                                isParticipantActionSubmitting = false
                                                result.onFailure { err ->
                                                    errorMessage = err.message ?: "Ошибка выхода из открытой брони"
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isParticipantActionSubmitting) "Обновление..." else "Выйти из открытой брони",
                                        color = Color(0xFFEF4444),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        !currentRoomOpenBooking.hasConfiguredCapacity -> {
                            Text(
                                text = "Вместимость не настроена — присоединение к брони недоступно",
                                color = Color(0xFFEF4444),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        currentRoomOpenBooking.isFull -> {
                            Text(
                                text = "Свободных мест больше нет (${currentRoomOpenBooking.maxCapacity} / ${currentRoomOpenBooking.maxCapacity})",
                                color = Color(0xFFEF4444),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        canJoinNow -> {
                            Text(
                                text = "Присоединение к открытой брони не расходует ваш недельный лимит",
                                color = ext.textSecondary,
                                fontSize = 11.sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF59E0B))
                                    .clickable(enabled = !isParticipantActionSubmitting) {
                                        isParticipantActionSubmitting = true
                                        errorMessage = null
                                        onJoinOpenBooking(currentRoomOpenBooking) { result ->
                                            isParticipantActionSubmitting = false
                                            result.onFailure { err ->
                                                errorMessage = err.message ?: "Ошибка присоединения к открытой брони"
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isParticipantActionSubmitting) "Подтверждение в Firestore..." else "Присоединиться к открытой брони",
                                    color = Gold950,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = "Присоединение к этой открытой брони сейчас недоступно",
                                color = ext.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // 2. Блок с информацией о личной брони (Жеке бронь) текущего пользователя
        if (currentRoomMyBooking != null && currentRoomMyBooking.mode == BookingMode.PERSONAL) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) Color(0x1F10B981) else Color(0x1510B981))
                    .border(1.5.dp, Color(0xFF10B981), RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                        )
                        Text(
                            text = "Жеке бронь • Информация о вашей личной брони",
                            color = Color(0xFF10B981),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(color = Color(0x3310B981), thickness = 1.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(text = "Аудитория", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = "Кабинет ${currentRoomMyBooking.roomNumber} (${room.building.shortTitle}, ${room.floor} эт.)",
                                color = ext.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "Дата", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = currentRoomMyBooking.dateLabel,
                                color = ext.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(text = "Время слота", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = currentRoomMyBooking.timeSlotLabel,
                                color = ext.gold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "Код доступа", color = ext.textSecondary, fontSize = 11.sp)
                            Text(
                                text = currentRoomMyBooking.qrCode,
                                color = ext.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Параметры кабинета
        Text(
            text = "Оснащение аудитории",
            color = ext.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ParamChip(
                icon = Icons.Rounded.EventSeat,
                text = if (isRoomCapacityConfigured) "${room.seats} мест" else "Вместимость не настроена",
                modifier = Modifier.weight(1f)
            )
            if (room.computers > 0) {
                ParamChip(icon = Icons.Rounded.Computer, text = "${room.computers} ПК", modifier = Modifier.weight(1f))
            }
            ParamChip(icon = Icons.Rounded.Power, text = "${room.sockets} розеток", modifier = Modifier.weight(1f))
            ParamChip(icon = Icons.Rounded.Videocam, text = "Проектор", modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Выбор режима бронирования: Жеке бронь (PERSONAL) / Ашық бронь (OPEN)
        Text(
            text = "Режим бронирования",
            color = ext.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BookingMode.values().forEach { modeOption ->
                val isModeSelected = selectedMode == modeOption
                val modeAccentColor = if (modeOption == BookingMode.OPEN) Color(0xFFF59E0B) else ext.gold
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isModeSelected) modeAccentColor.copy(alpha = 0.2f)
                            else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                        )
                        .border(
                            width = if (isModeSelected) 1.5.dp else 1.dp,
                            color = if (isModeSelected) modeAccentColor else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedMode = modeOption }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (modeOption == BookingMode.OPEN) Color(0xFFF59E0B)
                                        else Color(0xFF10B981)
                                    )
                            )
                            Text(
                                text = modeOption.title,
                                color = if (isModeSelected) modeAccentColor else ext.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = modeOption.subtitle,
                            color = ext.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        if (selectedMode == BookingMode.OPEN) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isRoomCapacityConfigured) {
                    "Открытая бронь: другие студенты смогут присоединиться (вместимость: ${room.seats} мест)"
                } else {
                    "Вместимость не настроена — создание открытой брони недоступно"
                },
                color = if (isRoomCapacityConfigured) Color(0xFFF59E0B) else Color(0xFFEF4444),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Выбор даты (Asia/Astana)
        Text(
            text = "Дата бронирования (Asia/Astana)",
            color = ext.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            daysList.forEachIndexed { index, (_, label) ->
                val isSelected = index == selectedDayIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) ext.gold else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
                        .border(1.dp, if (isSelected) ext.gold else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { onSelectDayIndex(index) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Gold950 else ext.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Время начала
        Text(
            text = "Время начала (слоты)",
            color = ext.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (8..19).forEach { hour ->
                val isHourSelected = hour == selectedHour
                val hourStartMs = BookingTimeUtils.computeStartAtMillis(selectedDateKey, hour)
                val hourEndMs = hourStartMs + 3_600_000L
                val isHourPast = hourStartMs <= nowMs
                val isHourScheduled = permanentSchedules.any {
                    it.roomId == room.id && it.overlaps(selectedDayOfWeek, hour, 1)
                }
                val isHourBusy = isHourScheduled || allBookings.any {
                    it.roomId == room.id && it.isOccupyingRoom() && it.overlaps(hourStartMs, hourEndMs)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isHourSelected -> ext.gold
                                isHourBusy -> if (isDark) Color(0x33F59E0B) else Color(0x22F59E0B)
                                isHourPast -> if (isDark) Color(0x18FFFFFF) else Color(0xFFE2E8F0)
                                else -> if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                isHourSelected -> ext.gold
                                isHourBusy -> ext.statusBusy.copy(alpha = 0.5f)
                                else -> Color.Transparent
                            },
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectHour(hour) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = String.format("%02d:00", hour),
                        color = when {
                            isHourSelected -> Gold950
                            isHourBusy -> ext.statusBusy
                            isHourPast -> ext.textSecondary.copy(alpha = 0.5f)
                            else -> ext.textPrimary
                        },
                        fontSize = 12.sp,
                        fontWeight = if (isHourSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Длительность с учётом роли (студент — до 60 мин, преподаватель — до 180 мин)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Длительность",
                color = ext.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isTeacher) "Лимит преподавателя: до 180 мин" else "Лимит студента: до 60 мин (1 раз/нед)",
                color = ext.textSecondary,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1, 2, 3).forEach { duration ->
                val isDurSelected = duration == selectedDuration
                val isAllowedForRole = isTeacher || duration == 1
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isDurSelected -> ext.gold
                                !isAllowedForRole -> if (isDark) Color(0x18FFFFFF) else Color(0xFFE2E8F0)
                                else -> if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                            }
                        )
                        .clickable {
                            if (isAllowedForRole) {
                                onSelectDuration(duration)
                            } else {
                                errorMessage = "Студентам доступно бронирование до 60 минут (преподавателям — до 180 минут)"
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!isAllowedForRole) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = ext.textSecondary.copy(alpha = 0.6f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = "${duration * 60} мин ($duration ч)",
                            color = when {
                                isDurSelected -> Gold950
                                !isAllowedForRole -> ext.textSecondary.copy(alpha = 0.6f)
                                else -> ext.textPrimary
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Отображение ошибки или предупреждения о конфликте
        val activeWarningOrError = errorMessage ?: when {
            isRoomInactive -> "Аудитория ${room.number} временно закрыта на ремонт и недоступна для бронирования"
            isScheduledClass -> "Слот заблокирован: в аудитории ${room.number} идёт плановое учебное занятие кафедры"
            isInPast -> "Нельзя забронировать аудиторию в прошлом времени (выберите будущий слот)"
            isOpenBooking -> null
            isMyBooking -> null
            isOtherBooking -> "Конфликт расписания: аудитория ${room.number} уже забронирована другим пользователем на выбранный интервал"
            hasUnconfiguredOpenCapacityForCreate -> "Вместимость не настроена"
            hasStudentWeeklyLimitConflict -> "Лимит исчерпан: студенту доступно не более 1 активного/завершённого бронирования в неделю"
            else -> null
        }

        if (activeWarningOrError != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x22EF4444))
                    .border(1.dp, Color(0x66EF4444), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = activeWarningOrError,
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val canBook = !isRoomInactive && !isScheduledClass && !isInPast && !isSlotBusy && !hasStudentWeeklyLimitConflict && !hasUnconfiguredOpenCapacityForCreate && !isSubmitting
        val buttonText = when {
            isSubmitting -> "Подтверждение в Firestore..."
            isRoomInactive -> "Недоступна (На ремонте)"
            isScheduledClass -> "Занято парой по расписанию"
            isInPast -> "Время уже прошло"
            isMyBooking -> "Аудитория уже забронирована вами"
            isOpenBooking -> "Слот занят открытой бронью (Ашық бронь)"
            isOtherBooking -> "Время занято другим пользователем"
            hasUnconfiguredOpenCapacityForCreate -> "Вместимость не настроена"
            hasStudentWeeklyLimitConflict -> "Лимит 1 бронь в неделю исчерпан"
            else -> "Забронировать (${selectedMode.title})"
        }

        GoldButton(
            text = buttonText,
            enabled = canBook,
            onClick = {
                val now = BookingTimeUtils.nowMillis()
                if (selectedStartAt <= now) {
                    errorMessage = "Выбранное время уже прошло"
                    return@GoldButton
                }
                if (selectedMode == BookingMode.OPEN && room.seats <= 0) {
                    errorMessage = "Вместимость не настроена"
                    return@GoldButton
                }
                isSubmitting = true
                errorMessage = null

                val booking = Booking(
                    id = "b-$now-${room.id}",
                    roomId = room.id,
                    roomNumber = room.number,
                    building = room.building,
                    floor = room.floor,
                    roomType = room.type,
                    dateKey = selectedDateKey,
                    dateLabel = selectedDateLabel,
                    startHour = selectedHour,
                    duration = selectedDuration,
                    status = BookingStatus.ACTIVE,
                    notes = "Забронировано через интерактивную карту (${selectedMode.title})",
                    startAt = selectedStartAt,
                    endAt = selectedEndAt,
                    createdAt = now,
                    mode = selectedMode,
                    maxCapacity = room.seats,
                    participantIds = emptyList()
                )
                onBook(booking) { result ->
                    isSubmitting = false
                    result.onFailure { err ->
                        errorMessage = err.message ?: "Ошибка сохранения бронирования в Firestore"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ParamChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ext.gold,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = ext.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MapLegendItem(color: Color, label: String) {
    val ext = SmartCampusTheme.extendedColors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = ext.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
