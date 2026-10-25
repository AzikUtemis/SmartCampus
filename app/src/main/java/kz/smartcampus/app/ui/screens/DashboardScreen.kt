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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kz.smartcampus.app.data.BuildingType
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.getInitials
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun DashboardScreen(
    student: StudentProfile,
    activeBookings: List<Booking>,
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
            .padding(bottom = 90.dp)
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
                value = "38",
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
    onOpenQr: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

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
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Статус
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(ext.statusFree.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ext.statusFree)
                        )
                        Text(
                            text = "БРОНЬ АКТИВНА",
                            color = ext.statusFree,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Text(
                        text = booking.dateLabel,
                        color = ext.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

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
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${booking.building.shortTitle} • ${booking.floor} этаж • ${booking.roomType.badge}",
                            color = ext.gold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Время
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = booking.timeSlotLabel,
                            color = ext.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${booking.duration} часа",
                            color = ext.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Кнопка быстрого перехода к QR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ext.gold.copy(alpha = 0.22f),
                                    ext.gold.copy(alpha = 0.12f)
                                )
                            )
                        )
                        .border(1.dp, ext.gold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenQr)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "QR-ключ для двери: ${booking.qrCode}",
                            color = ext.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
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
