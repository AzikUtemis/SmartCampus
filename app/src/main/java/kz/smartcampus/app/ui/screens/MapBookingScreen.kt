package kz.smartcampus.app.ui.screens

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.Room
import kz.smartcampus.app.data.RoomType
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.components.GoldButton
import kz.smartcampus.app.ui.theme.Gold400
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapBookingScreen(
    initialBuilding: BuildingType = BuildingType.MAIN,
    onBookRoom: (Booking) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark
    val scope = rememberCoroutineScope()

    var selectedBuilding by remember { mutableStateOf(initialBuilding) }
    var selectedFloor by remember { mutableIntStateOf(1) }
    var selectedRoom by remember { mutableStateOf<Room?>(null) }
    var bookingSuccessMessage by remember { mutableStateOf<String?>(null) }

    // Загрузка комнат для текущего корпуса и этажа
    val rooms = remember(selectedBuilding, selectedFloor) {
        SampleData.getRoomsFor(selectedBuilding, selectedFloor)
    }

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
                        // Пересчет координат нажатия в систему координат чертежа (0..1000, 0..600)
                        val canvasCenterX = size.width / 2f
                        val canvasCenterY = size.height / 2f

                        // Базовые координаты до применения масштаба и сдвига
                        val blueprintWidth = 1050f
                        val blueprintHeight = 580f
                        val blueprintOriginX = canvasCenterX - blueprintWidth / 2f
                        val blueprintOriginY = canvasCenterY - blueprintHeight / 2f

                        val transformedTapX = (tapOffset.x - offsetX - canvasCenterX) / scale + canvasCenterX
                        val transformedTapY = (tapOffset.y - offsetY - canvasCenterY) / scale + canvasCenterY

                        val relativeX = transformedTapX - blueprintOriginX
                        val relativeY = transformedTapY - blueprintOriginY

                        // Поиск нажатой комнаты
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

            // Центр чертежа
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

            // Зоны лестниц и лифтов по краям
            val utilityPaint = Paint().apply {
                color = if (isDark) 0xFF5A82C2.toInt() else 0xFF64748B.toInt()
                textSize = 14f
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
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

            // Отрисовка всех комнат на чертеже
            rooms.forEach { room ->
                val rx = bpX + room.bounds.x
                val ry = bpY + room.bounds.y
                val rw = room.bounds.width
                val rh = room.bounds.height
                val isSelected = selectedRoom?.id == room.id
                val isBusy = room.scheduledHours.contains(12) // текущий час

                // Цвет заливки кабинета
                val fillColor = when {
                    isSelected -> ext.gold.copy(alpha = 0.35f)
                    isBusy -> ext.roomBusy
                    else -> ext.roomFree
                }

                // Заливка кабинета
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(rx, ry),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(14f, 14f)
                )

                // Граница кабинета (золотая при выборе)
                val borderColor = if (isSelected) ext.gold else ext.roomBorder.copy(alpha = 0.6f)
                val borderWidth = if (isSelected) 3.5f else 1.5f

                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(rx, ry),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(14f, 14f),
                    style = Stroke(width = borderWidth)
                )

                // Дверной проем (штрих в сторону коридора)
                val doorY = if (ry < bpY + 240f) ry + rh else ry
                drawLine(
                    color = ext.gold,
                    start = Offset(rx + rw / 2f - 16f, doorY),
                    end = Offset(rx + rw / 2f + 16f, doorY),
                    strokeWidth = 3f
                )

                // Текст номера аудитории
                drawContext.canvas.nativeCanvas.apply {
                    val numberPaint = Paint().apply {
                        color = if (isSelected) {
                            if (isDark) 0xFFFDF2D0.toInt() else 0xFF0A1A3A.toInt()
                        } else {
                            if (isDark) 0xFFF7F9FD.toInt() else 0xFF0C1938.toInt()
                        }
                        textSize = 28f
                        isFakeBoldText = true
                        isAntiAlias = true
                        textAlign = Paint.Align.CENTER
                    }

                    val typePaint = Paint().apply {
                        color = if (isSelected) {
                            0xFFD4AF37.toInt()
                        } else {
                            if (isDark) 0xFFBDC8DD.toInt() else 0xFF5A667A.toInt()
                        }
                        textSize = 15f
                        isAntiAlias = true
                        textAlign = Paint.Align.CENTER
                    }

                    // Номер
                    drawText("${room.number}", rx + rw / 2f, ry + rh / 2f - 4f, numberPaint)
                    // Тип (кратко)
                    drawText(room.type.badge, rx + rw / 2f, ry + rh / 2f + 24f, typePaint)
                }

                // Индикатор доступности (зеленый / оранжевый)
                val dotColor = if (isBusy) ext.statusBusy else ext.statusFree
                drawCircle(
                    color = dotColor,
                    radius = 5f,
                    center = Offset(rx + rw - 14f, ry + 14f)
                )
            }
        }

        // -------------------------------------------------------------------
        // 2. Верхняя панель: выбор корпуса и этажа
        // -------------------------------------------------------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter)
        ) {
            // Выбор корпуса (Tabs / Chips)
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = 12.dp
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Интерактивная карта кампуса",
                        color = ext.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BuildingType.values().forEach { bld ->
                            val isSel = bld == selectedBuilding
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSel) ext.gold else if (isDark) Color(0x331E3A70) else Color(0xFFE8EEF8)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSel) ext.gold else Color.Transparent,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedBuilding = bld
                                        if (selectedFloor > bld.floors) {
                                            selectedFloor = 1
                                        }
                                        selectedRoom = null
                                    }
                                    .padding(vertical = 8.dp),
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

                    Spacer(modifier = Modifier.height(10.dp))

                    // Этажи
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Этаж:",
                            color = ext.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        (1..selectedBuilding.floors).forEach { f ->
                            val isFlSel = f == selectedFloor
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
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
                                    }
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$f",
                                    color = if (isFlSel) Gold950 else ext.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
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

        // Подсказка внизу карты
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 85.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xCC071228))
                .border(1.dp, ext.gold.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Нажмите на кабинет для бронирования • Зум 2 пальцами",
                color = Color(0xFFF7F9FD),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // -------------------------------------------------------------------
        // 4. ModalBottomSheet при клике на кабинет (Стиль 2ГИС)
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
                    onDismiss = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            showBottomSheet = false
                            selectedRoom = null
                        }
                    },
                    onBook = { dateKey, dateLabel, hour, duration ->
                        val booking = Booking(
                            id = "b-${System.currentTimeMillis()}",
                            roomId = room.id,
                            roomNumber = room.number,
                            building = room.building,
                            floor = room.floor,
                            roomType = room.type,
                            dateKey = dateKey,
                            dateLabel = dateLabel,
                            startHour = hour,
                            duration = duration,
                            notes = "Забронировано через 2ГИС-карту"
                        )
                        onBookRoom(booking)
                        bookingSuccessMessage = "Кабинет ${room.number} успешно забронирован на $hour:00!"
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            showBottomSheet = false
                            selectedRoom = null
                        }
                    }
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
    onDismiss: () -> Unit,
    onBook: (dateKey: String, dateLabel: String, hour: Int, duration: Int) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var selectedDayIndex by remember { mutableIntStateOf(0) }
    var selectedHour by remember { mutableIntStateOf(10) }
    var selectedDuration by remember { mutableIntStateOf(1) }

    val daysList = remember {
        List(5) { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, offset) }
            val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            val label = when (offset) {
                0 -> "Сегодня"
                1 -> "Завтра"
                else -> SimpleDateFormat("dd MMM, EEE", Locale("ru")).format(cal.time)
            }
            Pair(key, label)
        }
    }

    val isSlotBusy = room.scheduledHours.contains(selectedHour)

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

        // -------------------------------------------------------------------
        // Горизонтальная лента фотографий (LazyRow со скругленными углами)
        // -------------------------------------------------------------------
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

        // Тип кабинета и статус доступности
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
                        .background(if (isSlotBusy) ext.statusBusy else ext.statusFree)
                )
                Text(
                    text = if (isSlotBusy) "Занято по расписанию" else "Свободно для брони",
                    color = if (isSlotBusy) ext.statusBusy else ext.statusFree,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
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
            ParamChip(icon = Icons.Rounded.EventSeat, text = "${room.seats} мест", modifier = Modifier.weight(1f))
            if (room.computers > 0) {
                ParamChip(icon = Icons.Rounded.Computer, text = "${room.computers} ПК", modifier = Modifier.weight(1f))
            }
            ParamChip(icon = Icons.Rounded.Power, text = "${room.sockets} розеток", modifier = Modifier.weight(1f))
            ParamChip(icon = Icons.Rounded.Videocam, text = "Проектор", modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Выбор даты
        Text(
            text = "Дата бронирования",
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
            daysList.forEachIndexed { index, (key, label) ->
                val isSelected = index == selectedDayIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) ext.gold else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
                        .border(1.dp, if (isSelected) ext.gold else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { selectedDayIndex = index }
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
                val isBusy = room.scheduledHours.contains(hour)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isHourSelected -> ext.gold
                                isBusy -> if (isDark) Color(0x33F59E0B) else Color(0x22F59E0B)
                                else -> if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                            }
                        )
                        .border(
                            1.dp,
                            if (isHourSelected) ext.gold else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedHour = hour }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = String.format("%02d:00", hour),
                        color = if (isHourSelected) Gold950 else ext.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isHourSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Длительность
        Text(
            text = "Длительность",
            color = ext.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1, 2, 3).forEach { duration ->
                val isDurSelected = duration == selectedDuration
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDurSelected) ext.gold else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
                        .clickable { selectedDuration = duration }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "$duration ч",
                        color = if (isDurSelected) Gold950 else ext.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Основная золотая кнопка 'Забронировать'
        GoldButton(
            text = if (isSlotBusy) "Время занято по расписанию" else "Забронировать аудиторию",
            enabled = !isSlotBusy,
            onClick = {
                val (key, label) = daysList[selectedDayIndex]
                onBook(key, label, selectedHour, selectedDuration)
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
