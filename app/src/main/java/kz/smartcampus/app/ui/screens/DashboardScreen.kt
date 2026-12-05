package kz.smartcampus.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CorporateFare
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StaffWorkloadSummary
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.TeachingLoadItem
import kz.smartcampus.app.data.WorkloadAcknowledgmentDoc
import kz.smartcampus.app.data.getInitials
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun DashboardScreen(
    student: StudentProfile,
    activeBookings: List<Booking>,
    currentUserId: String? = null,
    currentTimeMs: Long = kz.smartcampus.app.data.BookingTimeUtils.nowMillis(),
    freeRoomsCountNow: Int = 38,
    teacherSchedules: List<PermanentScheduleSlot> = emptyList(),
    teacherStaffSummary: StaffWorkloadSummary? = null,
    teacherLoads: List<TeachingLoadItem> = emptyList(),
    teacherAcknowledgment: WorkloadAcknowledgmentDoc? = null,
    onOpenScheduledSlotOnMap: (PermanentScheduleSlot) -> Unit = {},
    onSubmitWorkloadAck: (status: String, comment: String) -> Unit = { _, _ -> },
    onSelectBuilding: (BuildingType) -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val isDark = SmartCampusTheme.isDark
    val ext = SmartCampusTheme.extendedColors
    val scrollState = rememberScrollState()

    val nextBooking = activeBookings.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 16.dp)
    ) {
        // -------------------------------------------------------------------
        // 1. Шапка с профилем студента
        // -------------------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Аватар студента с золотым кольцом
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(2.dp, ext.gold, CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1E3A70), Color(0xFF0A1A3A))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = getInitials(student.name),
                            color = ext.gold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }

                    Column {
                        Text(
                            text = "С возвращением 👋",
                            color = ext.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = student.name,
                            color = ext.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Иконка уведомлений с индикатором
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
                        .border(
                            1.dp,
                            if (isDark) Color(0x22D4AF37) else Color(0x22000000),
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = ext.gold,
                                contentColor = Gold950
                            ) {
                                Text("2", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Уведомления",
                            tint = ext.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // -------------------------------------------------------------------
        // 2. Карточка с текущими активными бронями / расписанием
        // -------------------------------------------------------------------
        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (nextBooking != null) {
                ActiveBookingCard(
                    booking = nextBooking,
                    currentUserId = currentUserId,
                    currentTimeMs = currentTimeMs,
                    onOpenQr = onNavigateToScanner
                )
            } else {
                NoActiveBookingCard(onFindRoom = { onSelectBuilding(BuildingType.MAIN) })
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // -------------------------------------------------------------------
        // 3. Статистика в виде бейджей
        // -------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                title = "Свободно комнат",
                value = "$freeRoomsCountNow",
                subtitle = "на всех этажах",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "Активных броней",
                value = "${activeBookings.size}",
                subtitle = "в расписании",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = "Часов брони",
                value = "${student.totalHoursUsed}ч",
                subtitle = "в этом месяце",
                modifier = Modifier.weight(1f)
            )
        }

        if (student.isTeacher) {
            Spacer(modifier = Modifier.height(22.dp))
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                TeacherWorkloadAndScheduleSection(
                    student = student,
                    schedules = teacherSchedules,
                    staffSummary = teacherStaffSummary,
                    loads = teacherLoads,
                    acknowledgment = teacherAcknowledgment,
                    currentTimeMs = currentTimeMs,
                    onOpenScheduledSlotOnMap = onOpenScheduledSlotOnMap,
                    onSubmitWorkloadAck = onSubmitWorkloadAck
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // -------------------------------------------------------------------
        // 4. Горизонтальный скролл (LazyRow) с карточками корпусов ЕНУ
        // -------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Учебные корпуса ЕНУ",
                    color = ext.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Выберите корпус для открытия интерактивной карты",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(BuildingType.values()) { building ->
                BuildingPhotoCard(
                    building = building,
                    onClick = { onSelectBuilding(building) }
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // -------------------------------------------------------------------
        // 5. Быстрые действия
        // -------------------------------------------------------------------
        Text(
            text = "Быстрые сервисы",
            color = ext.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickActionItem(
                title = "Открыть карту",
                subtitle = "Интерактивный чертеж",
                icon = Icons.Rounded.CorporateFare,
                onClick = { onSelectBuilding(BuildingType.MAIN) },
                modifier = Modifier.weight(1f)
            )
            QuickActionItem(
                title = "Сканер двери",
                subtitle = "Вход по QR-коду",
                icon = Icons.Rounded.QrCode,
                onClick = onNavigateToScanner,
                modifier = Modifier.weight(1f)
            )
            QuickActionItem(
                title = "Моя история",
                subtitle = "Все бронирования",
                icon = Icons.Rounded.CalendarToday,
                onClick = onNavigateToHistory,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ActiveBookingCard(
    booking: Booking,
    currentUserId: String? = null,
    currentTimeMs: Long = kz.smartcampus.app.data.BookingTimeUtils.nowMillis(),
    onOpenQr: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val isExpired = booking.isExpired(currentTimeMs)
    val isCurrent = booking.isCurrent(currentTimeMs)
    val isParticipant = currentUserId != null && booking.userId != currentUserId && booking.isParticipant(currentUserId)

    val statusColor = when {
        isExpired -> Color(0xFFF59E0B)
        isCurrent -> ext.gold
        else -> ext.statusFree
    }
    val statusText = when {
        isExpired -> "ВРЕМЯ ИСТЕКЛО"
        isCurrent -> "ИДЕТ СЕЙЧАС"
        else -> "БРОНЬ АКТИВНА"
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevation = 12.dp
    ) {
        // Декоративный золотистый градиент в фоне
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ext.gold.copy(alpha = if (isDark) 0.15f else 0.10f),
                            Color.Transparent
                        ),
                        radius = 450f
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Статус и режим бронирования
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Основной статус
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(statusColor.copy(alpha = 0.18f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }

                        // Бейдж открытой брони или участия
                        if (booking.mode == BookingMode.OPEN) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0x26F59E0B))
                                    .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (isParticipant) "Ашық • Участник" else "Ашық бронь",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text(
                        text = booking.dateLabel,
                        color = ext.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Номер аудитории и корпус
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Кабинет ${booking.roomNumber}",
                            color = ext.textPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${booking.building.shortTitle} • ${booking.floor} этаж • ${booking.roomType.badge}",
                            color = ext.gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Время слота
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = booking.timeSlotLabel,
                            color = ext.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${booking.duration} часа",
                            color = ext.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                // Кнопка перехода к QR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ext.gold.copy(alpha = 0.22f),
                                    ext.gold.copy(alpha = 0.12f)
                                )
                            )
                        )
                        .border(1.dp, ext.gold.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isExpired, onClick = onOpenQr)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpired) Icons.Rounded.AccessTime else Icons.Rounded.QrCode,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isExpired) "Время бронирования истекло" else "QR-ключ для двери: ${booking.qrCode}",
                            color = ext.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!isExpired) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoActiveBookingCard(onFindRoom: () -> Unit) {
    val ext = SmartCampusTheme.extendedColors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onFindRoom
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Нет активных броней",
                color = ext.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Выберите аудиторию или читальный зал на карте кампуса для учебы или проектов.",
                color = ext.textSecondary,
                fontSize = 13.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Забронировать кабинет",
                    color = ext.gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ext.gold,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        elevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                color = ext.gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                color = ext.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 14.sp
            )
            Text(
                text = subtitle,
                color = ext.textSecondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun BuildingPhotoCard(
    building: BuildingType,
    onClick: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    GlassCard(
        modifier = Modifier
            .width(260.dp)
            .height(230.dp),
        shape = RoundedCornerShape(22.dp),
        onClick = onClick,
        elevation = 10.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Фотография корпуса
            Image(
                painter = painterResource(id = building.imageRes),
                contentDescription = building.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Градиентное затемнение снизу для читаемости текста
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0x66040A18),
                                Color(0xE6040A18)
                            ),
                            startY = 60f
                        )
                    )
            )

            // Бейдж с количеством этажей сверху
            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC071228))
                    .border(1.dp, ext.gold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${building.floors} этажа",
                    color = ext.gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Информация о корпусе внизу карточки
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = building.shortTitle,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = building.address,
                        color = Color(0xFFBDC8DD),
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Открыть чертеж",
                        color = ext.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionItem(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        elevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.gold.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ext.gold,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                color = ext.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = ext.textSecondary,
                fontSize = 11.sp,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun TeacherWorkloadAndScheduleSection(
    student: StudentProfile,
    schedules: List<PermanentScheduleSlot>,
    staffSummary: StaffWorkloadSummary?,
    loads: List<TeachingLoadItem>,
    acknowledgment: WorkloadAcknowledgmentDoc?,
    currentTimeMs: Long,
    onOpenScheduledSlotOnMap: (PermanentScheduleSlot) -> Unit,
    onSubmitWorkloadAck: (status: String, comment: String) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val defaultSem = remember(currentTimeMs) { BookingTimeUtils.resolveDefaultSemester(currentTimeMs) }
    var selectedSem by remember(defaultSem) { mutableIntStateOf(defaultSem) }
    val hasBothSemesters = schedules.any { it.semester == 1 } && schedules.any { it.semester == 2 }

    val displayedSchedules = remember(schedules, selectedSem, hasBothSemesters) {
        val semFiltered = if (hasBothSemesters) {
            schedules.filter { it.semester == selectedSem }
        } else {
            schedules
        }
        semFiltered.sortedWith(compareBy<PermanentScheduleSlot> { it.dayOfWeek }.thenBy { it.slotIndex })
    }

    var showCommentField by remember { mutableStateOf(false) }
    var commentDraft by remember(acknowledgment?.comment) {
        mutableStateOf(acknowledgment?.comment ?: "")
    }
    var localAckMessage by remember { mutableStateOf<String?>(null) }

    val teacherDisplayName = staffSummary?.fullName?.takeIf { it.isNotBlank() } ?: student.name
    val computedLoadsCredits = remember(loads, teacherDisplayName) {
        loads.sumOf { item ->
            item.teacherAllocations[teacherDisplayName]
                ?: item.teacherAllocations.entries
                    .firstOrNull { it.key.equals(teacherDisplayName, ignoreCase = true) }
                    ?.value
                ?: 0.0
        }
    }

    val totalCredits = staffSummary?.totalCredits?.takeIf { it > 0.0 } ?: computedLoadsCredits
    val fteVal = staffSummary?.fte ?: 1.0
    val autumnCredits = staffSummary?.autumnTotal ?: 0.0
    val springCredits = staffSummary?.springTotal ?: 0.0

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Заголовок блока
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Мои занятия и нагрузка",
                            color = ext.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = staffSummary?.position?.takeIf { it.isNotBlank() } ?: "Кабинет преподавателя",
                            color = ext.gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (hasBothSemesters) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf(1, 2).forEach { sem ->
                            val isSel = selectedSem == sem
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 54.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) ext.gold else Color.Transparent)
                                    .clickable { selectedSem = sem }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$sem сем.",
                                    color = if (isSel) Gold950 else ext.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Краткая сводка кредитов из staff / teaching_loads
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniMetricChip(
                    label = "Ставка",
                    value = String.format(java.util.Locale.US, "%.2f", fteVal),
                    modifier = Modifier.weight(1f)
                )
                MiniMetricChip(
                    label = "Осень / Весна",
                    value = String.format(java.util.Locale.US, "%.1f / %.1f", autumnCredits, springCredits),
                    modifier = Modifier.weight(1f)
                )
                MiniMetricChip(
                    label = "Всего кр.",
                    value = String.format(java.util.Locale.US, "%.2f", totalCredits),
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(
                color = if (isDark) Color(0x1FFFFFFF) else Color(0x14000000),
                thickness = 1.dp
            )

            // Список пар преподавателя из permanent_schedules
            if (displayedSchedules.isEmpty()) {
                Text(
                    text = "Постоянное расписание для вашего профиля пока не опубликовано в веб-админке.",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
            } else {
                Text(
                    text = "Расписание занятий (${displayedSchedules.size}) • Нажмите, чтобы открыть на карте",
                    color = ext.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayedSchedules.take(8).forEach { slot ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isDark) Color(0x281E3A70) else Color(0xFFF1F5F9))
                                .border(1.dp, ext.gold.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                .clickable { onOpenScheduledSlotOnMap(slot) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${slot.dayName} • ${slot.timeLabel} • ${slot.sessionBadge}",
                                    color = ext.gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = slot.discipline,
                                    color = ext.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2
                                )
                                Text(
                                    text = "${slot.groupName} • ${slot.effectiveStudents} студ.",
                                    color = ext.textSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ext.gold.copy(alpha = 0.20f))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = slot.roomId,
                                    color = ext.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                color = if (isDark) Color(0x1FFFFFFF) else Color(0x14000000),
                thickness = 1.dp
            )

            // Согласование нагрузки (workload_acknowledgments)
            val ackStatusText = when (acknowledgment?.status) {
                "CONFIRMED" -> "Статус: Ознакомлен и согласен"
                "CHANGE_REQUESTED" -> "Статус: Запрос на правку отправлен"
                "RESOLVED" -> "Статус: Запрос обработан методистом"
                else -> "Статус согласования: Ожидает подтверждения"
            }
            val ackColor = when (acknowledgment?.status) {
                "CONFIRMED" -> Color(0xFF10B981)
                "CHANGE_REQUESTED" -> Color(0xFFF59E0B)
                "RESOLVED" -> Color(0xFF38BDF8)
                else -> ext.textSecondary
            }

            Text(
                text = ackStatusText,
                color = ackColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            if (student.teacherId.isBlank()) {
                Text(
                    text = "Для отправки согласования требуется привязка email в разделе «Аккаунты ППС» веб-портала.",
                    color = ext.textSecondary,
                    fontSize = 11.sp
                )
            } else {
                if (acknowledgment?.status == "CONFIRMED" && !showCommentField) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1F10B981))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Ознакомлен и согласен",
                                color = Color(0xFF10B981),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Изменить",
                            color = ext.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showCommentField = true }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                } else if (acknowledgment?.status == "CHANGE_REQUESTED" && !showCommentField) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1AF59E0B))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RateReview,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Запрос отправлен",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Изменить запрос",
                                color = ext.gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showCommentField = true }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        if (acknowledgment.comment.isNotBlank()) {
                            Text(
                                text = acknowledgment.comment,
                                color = ext.textPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0x2410B981))
                                .border(1.dp, Color(0xFF10B981), RoundedCornerShape(11.dp))
                                .clickable {
                                    onSubmitWorkloadAck("CONFIRMED", "")
                                    showCommentField = false
                                    localAckMessage = "Подтверждение нагрузки сохранено"
                                }
                                .padding(vertical = 9.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Согласен",
                                color = Color(0xFF10B981),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0x24F59E0B))
                                .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(11.dp))
                                .clickable {
                                    showCommentField = !showCommentField
                                }
                                .padding(vertical = 9.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RateReview,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Запрос на правку",
                                color = Color(0xFFF59E0B),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (showCommentField) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text("Комментарий по нагрузке или расписанию...", fontSize = 12.sp)
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.gold,
                            unfocusedBorderColor = ext.gold.copy(alpha = 0.35f),
                            focusedTextColor = ext.textPrimary,
                            unfocusedTextColor = ext.textPrimary
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(ext.gold)
                                .clickable(enabled = commentDraft.isNotBlank()) {
                                    onSubmitWorkloadAck("CHANGE_REQUESTED", commentDraft.trim())
                                    showCommentField = false
                                    localAckMessage = "Запрос на правку отправлен"
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Отправить методисту",
                                color = Gold950,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0x2410B981))
                                .border(1.dp, Color(0xFF10B981), RoundedCornerShape(11.dp))
                                .clickable {
                                    onSubmitWorkloadAck("CONFIRMED", "")
                                    showCommentField = false
                                    localAckMessage = "Подтверждение нагрузки сохранено"
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Согласен",
                                color = Color(0xFF10B981),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                localAckMessage?.let {
                    Text(text = it, color = ext.gold, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun MiniMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDark) Color(0x281E3A70) else Color(0xFFEEF2F8))
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Column {
            Text(text = label, color = ext.textSecondary, fontSize = 10.sp)
            Text(text = value, color = ext.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
