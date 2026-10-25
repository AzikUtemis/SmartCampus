package kz.smartcampus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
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
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun HistoryScreen(
    bookings: List<Booking>
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var selectedFilter by remember { mutableStateOf("Все") }

    val filteredList = remember(bookings, selectedFilter) {
        when (selectedFilter) {
            "Активные" -> bookings.filter { it.status == BookingStatus.ACTIVE }
            "Завершенные" -> bookings.filter { it.status == BookingStatus.COMPLETED }
            else -> bookings
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 85.dp)
    ) {
        // Заголовок экрана
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = "История бронирований",
                color = ext.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Сравнение запланированного и фактического времени по QR-сканеру",
                color = ext.textSecondary,
                fontSize = 13.sp
            )
        }

        // Фильтры (Chips)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf("Все", "Активные", "Завершенные").forEach { filter ->
                val isSelected = filter == selectedFilter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) ext.gold
                            else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                        )
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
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

        Spacer(modifier = Modifier.height(14.dp))

        // Список бронирований
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Записей пока нет",
                    color = ext.textSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(filteredList, key = { it.id }) { booking ->
                    BookingHistoryCard(booking = booking)
                }
            }
        }
    }
}

@Composable
private fun BookingHistoryCard(booking: Booking) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val isCompleted = booking.status == BookingStatus.COMPLETED

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Верхняя строка: Аудитория, Корпус, Статус
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Кабинет ${booking.roomNumber}",
                        color = ext.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${booking.building.title} • ${booking.roomType.badge}",
                        color = ext.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Статус-бейдж
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isCompleted) ext.statusFree.copy(alpha = 0.18f)
                            else ext.gold.copy(alpha = 0.18f)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = booking.status.title,
                        color = if (isCompleted) ext.statusFree else ext.gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(
                color = if (isDark) Color(0x22FFFFFF) else Color(0x11000000),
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
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Запланировано:",
                        color = ext.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "${booking.dateLabel}, ${booking.timeSlotLabel}",
                    color = ext.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Фактическое время (по QR-сканеру)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isCompleted) ext.gold.copy(alpha = 0.12f)
                        else if (isDark) Color(0x221E3A70) else Color(0xFFF1F5F9)
                    )
                    .border(
                        1.dp,
                        if (isCompleted) ext.gold.copy(alpha = 0.35f) else Color.Transparent,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Факт по сканеру:",
                        color = ext.gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (booking.actualCheckIn != null && booking.actualCheckOut != null) {
                        "${booking.actualCheckIn} – ${booking.actualCheckOut}"
                    } else if (booking.actualCheckIn != null) {
                        "Вход: ${booking.actualCheckIn} (В процессе)"
                    } else {
                        "Еще не сканировался"
                    },
                    color = ext.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (booking.notes.isNotBlank()) {
                Text(
                    text = "Цель: ${booking.notes}",
                    color = ext.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}
