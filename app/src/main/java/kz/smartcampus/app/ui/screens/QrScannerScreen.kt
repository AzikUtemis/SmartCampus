package kz.smartcampus.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.components.GoldButton
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun QrScannerScreen(
    activeBookings: List<Booking>,
    onCheckIn: (Booking, String) -> Unit,
    onCheckOut: (Booking, String) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    // Симулированное состояние сканирования
    var scannedCode by remember { mutableStateOf<String?>("ENU-FIT-304") }
    var isFlashOn by remember { mutableStateOf(false) }
    var doorStatus by remember { mutableStateOf<String?>("Замок закрыт") }
    var isDoorUnlocked by remember { mutableStateOf(false) }

    // Анимация лазерного луча сканера
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 240f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laserY"
    )

    // Проверка соответствия QR-кода активной брони студента
    val matchedBooking = activeBookings.firstOrNull { it.qrCode == scannedCode }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDark) Navy950 else Color(0xFF0F1A2C))
    ) {
        // -------------------------------------------------------------------
        // 1. Camera Preview Placeholder (Имитация видоискателя камеры)
        // -------------------------------------------------------------------
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // Фон видоискателя с легким шумом/градиентом
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                if (isFlashOn) Color(0x33D4AF37) else Color(0x111E3A70),
                                Color(0xFF030712)
                            )
                        )
                    )
            )

            // Квадратная область сканирования с золотыми углами
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, ext.gold.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .background(Color(0x1A000000)),
                contentAlignment = Alignment.TopCenter
            ) {
                // Анимированный золотой лазерный луч
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .offset(y = laserY.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ext.gold,
                                    Color.White,
                                    ext.gold,
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Иконка замка в центре видоискателя
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDoorUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (isDoorUnlocked) ext.statusFree else ext.gold.copy(alpha = 0.6f),
                        modifier = Modifier.size(54.dp)
                    )
                }
            }

            // Текст-подсказка сверху
            Text(
                text = "Наведите камеру на QR-код на двери аудитории",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 40.dp)
            )

            // Кнопка фонарика справа сверху
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 32.dp, end = 20.dp)
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (isFlashOn) ext.gold else Color(0x44FFFFFF))
                    .clickable { isFlashOn = !isFlashOn },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FlashOn,
                    contentDescription = "Фонарик",
                    tint = if (isFlashOn) Navy950 else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // -------------------------------------------------------------------
        // 2. Демо-селектор QR кодов (для удобного тестирования студентом)
        // -------------------------------------------------------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 80.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Демо-тест замка двери:",
                color = ext.gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Pair("ENU-FIT-304", "FIT-304 (Ваша)"),
                    Pair("ENU-MAIN-214", "MAIN-214 (Завтра)"),
                    Pair("ENU-LIB-102", "LIB-102 (Чужая)")
                ).forEach { (code, label) ->
                    val isSel = scannedCode == code
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) ext.gold else Color(0x441E3A70))
                            .clickable {
                                scannedCode = code
                                isDoorUnlocked = false
                                doorStatus = "Замок закрыт"
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (isSel) Gold950 else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // -------------------------------------------------------------------
        // 3. Нижняя панель: статус совпадения и кнопки 'Открыть' / 'Закрыть'
        // -------------------------------------------------------------------
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .padding(bottom = 70.dp)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = if (isDark) Color(0xF20A1A3A) else Color(0xF7FFFFFF),
                elevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (matchedBooking != null) {
                        // QR совпал с активной бронью!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = ext.statusFree,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "БРОНЬ ПОДТВЕРЖДЕНА",
                                        color = ext.statusFree,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp
                                    )
                                }
                                Text(
                                    text = "Кабинет ${matchedBooking.roomNumber}",
                                    color = ext.textPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${matchedBooking.building.shortTitle} • ${matchedBooking.timeSlotLabel}",
                                    color = ext.gold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Статус замка
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isDoorUnlocked) ext.statusFree.copy(alpha = 0.15f)
                                        else Color(0x22F59E0B)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = doorStatus ?: "Ожидание",
                                    color = if (isDoorUnlocked) ext.statusFree else ext.gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Фактическое время использования
                        if (matchedBooking.actualCheckIn != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x1A5A82C2))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Фактический вход: ${matchedBooking.actualCheckIn}",
                                    color = ext.textPrimary,
                                    fontSize = 12.sp
                                )
                                if (matchedBooking.actualCheckOut != null) {
                                    Text(
                                        text = "Выход: ${matchedBooking.actualCheckOut}",
                                        color = ext.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        // Кнопки управления дверью
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GoldButton(
                                text = "Открыть кабинет",
                                icon = Icons.Rounded.LockOpen,
                                onClick = {
                                    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                                    onCheckIn(matchedBooking, time)
                                    isDoorUnlocked = true
                                    doorStatus = "Открыто в $time"
                                },
                                modifier = Modifier.weight(1f)
                            )

                            GoldButton(
                                text = "Закрыть кабинет",
                                icon = Icons.Rounded.Lock,
                                enabled = isDoorUnlocked,
                                onClick = {
                                    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                                    onCheckOut(matchedBooking, time)
                                    isDoorUnlocked = false
                                    doorStatus = "Завершено в $time"
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        // QR не совпадает
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "QR-код: ${scannedCode ?: "Ожидание..."}",
                                color = ext.gold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Для этой аудитории нет активной брони на текущее время. Забронируйте её на карте.",
                                color = ext.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
