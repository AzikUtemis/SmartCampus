package kz.smartcampus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingMode
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun HistoryScreen(
    bookings: List<Booking>,
    currentUserId: String? = null,
    currentTimeMs: Long = BookingTimeUtils.nowMillis(),
    onCancelBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) }
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var selectedFilter by remember { mutableStateOf("Все") }

    val filteredList = remember(bookings, selectedFilter, currentTimeMs) {
        when (selectedFilter) {
            "Активные" -> bookings.filter { it.isEffectiveActive(currentTimeMs) }
            "Завершенные" -> bookings.filter {
                !it.isEffectiveActive(currentTimeMs) && it.status != BookingStatus.CANCELLED
            }
            "Отмененные" -> bookings.filter { it.status == BookingStatus.CANCELLED }
            else -> bookings
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Заголовок экрана
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "История бронирований",
                color = ext.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Сравнение запланированного и фактического времени по QR-сканеру",
                color = ext.textSecondary,
                fontSize = 12.sp
            )
        }

        // Фильтры (Chips)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Все", "Активные", "Завершенные", "Отмененные").forEach { filter ->
                val isSelected = filter == selectedFilter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) ext.gold
                            else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                        )
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = filter,
                        color = if (isSelected) Gold950 else ext.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Список бронирований
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Записей пока нет",
                    color = ext.textSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredList, key = { it.id }) { booking ->
                    BookingHistoryCard(
                        booking = booking,
                        currentUserId = currentUserId,
                        currentTimeMs = currentTimeMs,
                        onCancelBooking = onCancelBooking
                    )
                }
            }
        }
    }
}

@Composable
internal fun BookingHistoryCard(
    booking: Booking,
    currentUserId: String?,
    currentTimeMs: Long,
    onCancelBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var isCancelling by remember { mutableStateOf(false) }

    val isOwner = currentUserId != null && booking.userId == currentUserId
    val isParticipant = currentUserId != null && booking.userId != currentUserId && booking.isParticipant(currentUserId)

    val isCancelled = booking.status == BookingStatus.CANCELLED
    val isCompleted = booking.status == BookingStatus.COMPLETED
    val isExpired = booking.isExpired(currentTimeMs)
    val isCurrent = booking.isCurrent(currentTimeMs)
    val canCancel = isOwner && booking.status == BookingStatus.ACTIVE && booking.startAt > currentTimeMs

    val (statusTitle, badgeBg, badgeColor) = when {
        isCancelled -> Triple(
            "Отменена",
            Color(0x22EF4444),
            Color(0xFFEF4444)
        )
        isCompleted -> Triple(
            "Завершена",
            ext.statusFree.copy(alpha = 0.18f),
            ext.statusFree
        )
        isExpired -> Triple(
            "Время бронирования истекло",
            Color(0x26F59E0B),
            Color(0xFFF59E0B)
        )
        isCurrent -> Triple(
            "Идет сейчас",
            ext.gold.copy(alpha = 0.22f),
            ext.gold
        )
        else -> Triple(
            "Активна",
            ext.statusFree.copy(alpha = 0.18f),
            ext.statusFree
        )
    }

    val formattedDate = remember(booking.dateKey, booking.dateLabel) {
        BookingTimeUtils.formatDateLabel(booking.dateKey, booking.dateLabel)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Верхняя строка: Аудитория и Статус
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = "Кабинет ${booking.roomNumber}",
                        color = ext.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${booking.building.title} • ${booking.floor} эт. • ${booking.roomType.badge}",
                        color = ext.gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Статус-бейдж
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusTitle,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Бейджи: Режим (OPEN/PERSONAL) и Роль (Создатель / Участник)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (booking.mode == BookingMode.OPEN) {
                    // Режим OPEN
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x26F59E0B))
                            .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Ашық бронь",
                            color = Color(0xFFF59E0B),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    // Режим PERSONAL
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDark) Color(0x221E3A70) else Color(0xFFEEF2F8))
                            .border(
                                1.dp,
                                if (isDark) Color(0x443B82F6) else Color(0x333B82F6),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = ext.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Жеке бронь",
                            color = ext.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Роль: Организатор vs Участник
                if (isOwner) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.gold.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Вы создатель",
                            color = ext.gold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (isParticipant) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x2638BDF8))
                            .border(1.dp, Color(0x5538BDF8), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Вы участник",
                            color = Color(0xFF38BDF8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Информация об участниках для OPEN-броней
            if (booking.mode == BookingMode.OPEN) {
                val isDone = isExpired || isCompleted || isCancelled
                val participantsText = if (isDone) {
                    "На момент завершения: ${booking.totalParticipantsCount} из ${booking.maxCapacity} мест"
                } else {
                    "Участники: ${booking.totalParticipantsCount} из ${booking.maxCapacity} мест (свободно ${booking.availableSeats})"
                }
                Text(
                    text = participantsText,
                    color = if (isDone) ext.textSecondary else ext.gold,
                    fontSize = 11.sp,
                    fontWeight = if (isDone) FontWeight.Normal else FontWeight.SemiBold
                )
            }

            HorizontalDivider(
                color = if (isDark) Color(0x1AFFFFFF) else Color(0x0E000000),
                thickness = 1.dp
            )

            // Запланированное время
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
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = ext.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Запланировано:",
                        color = ext.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "$formattedDate, ${booking.timeSlotLabel}",
                    color = ext.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Фактическое время по сканеру
            val factText = when {
                booking.actualCheckIn != null && booking.actualCheckOut != null ->
                    "${booking.actualCheckIn} – ${booking.actualCheckOut}"
                booking.actualCheckIn != null ->
                    "Вход: ${booking.actualCheckIn} (В процессе)"
                isCancelled ->
                    "Бронь отменена"
                isExpired ->
                    "Время истекло (без отметки по QR)"
                else ->
                    "Ожидает сканирования двери"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isCompleted) ext.gold.copy(alpha = 0.10f)
                        else if (isDark) Color(0x181E3A70) else Color(0xFFF1F5F9)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isExpired && booking.actualCheckIn == null) Icons.Rounded.AccessTime else Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = if (isExpired && booking.actualCheckIn == null) ext.textSecondary else ext.gold,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Факт по сканеру:",
                        color = if (isExpired && booking.actualCheckIn == null) ext.textSecondary else ext.gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = factText,
                    color = ext.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (booking.notes.isNotBlank()) {
                Text(
                    text = "Цель: ${booking.notes}",
                    color = ext.textSecondary,
                    fontSize = 11.sp
                )
            }

            // Кнопка отмены будущего бронирования создателем
            if (canCancel) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x1AEF4444))
                        .border(1.dp, Color(0x44EF4444), RoundedCornerShape(8.dp))
                        .clickable(enabled = !isCancelling) {
                            isCancelling = true
                            onCancelBooking(booking) {
                                isCancelling = false
                            }
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isCancelling) "Отмена бронирования..." else "Отменить бронирование",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
