package kz.smartcampus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingStatus
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.data.getInitials
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.components.GoldButton
import kz.smartcampus.app.ui.theme.Gold400
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun ProfileScreen(
    student: StudentProfile,
    isDarkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onUpdateProfile: (StudentProfile) -> Unit,
    bookings: List<Booking> = emptyList(),
    currentUserId: String? = null,
    currentTimeMs: Long = BookingTimeUtils.nowMillis(),
    onCancelBooking: (Booking, onResult: (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onSignOut: () -> Unit = {}
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark
    val scrollState = rememberScrollState()

    var showEditDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var notificationsEnabled by remember { mutableStateOf(true) }
    var autoCheckInEnabled by remember { mutableStateOf(true) }
    var selectedHistoryFilter by remember { mutableStateOf("Все") }
    var isHistoryExpanded by remember { mutableStateOf(true) }

    val filteredHistoryList = remember(bookings, selectedHistoryFilter, currentTimeMs) {
        when (selectedHistoryFilter) {
            "Активные" -> bookings.filter { it.isEffectiveActive(currentTimeMs) }
            "Завершенные" -> bookings.filter {
                !it.isEffectiveActive(currentTimeMs) && it.status != BookingStatus.CANCELLED
            }
            "Отмененные" -> bookings.filter { it.status == BookingStatus.CANCELLED }
            else -> bookings
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Заголовок
        Text(
            text = "Профиль и Настройки",
            color = ext.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        // -------------------------------------------------------------------
        // 1. Карточка студента с аватаром и кнопкой редактирования
        // -------------------------------------------------------------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        Box(
                            modifier = Modifier
                                .size(64.dp)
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
                                fontSize = 22.sp
                            )
                        }

                        Column {
                            Text(
                                text = student.name,
                                color = ext.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ID: ${student.studentId}",
                                color = ext.gold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Кнопка редактирования данных
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ext.gold.copy(alpha = 0.16f))
                            .clickable { showEditDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Редактировать",
                            tint = ext.gold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = if (isDark) Color(0x22FFFFFF) else Color(0x11000000))

                ProfileInfoRow(
                    icon = Icons.Rounded.School,
                    title = "Факультет",
                    value = student.faculty
                )
                ProfileInfoRow(
                    icon = Icons.Rounded.Person,
                    title = "Специальность",
                    value = student.specialty
                )
                ProfileInfoRow(
                    icon = Icons.Rounded.Email,
                    title = "Корпоративная почта",
                    value = student.email
                )
            }
        }

        // -------------------------------------------------------------------
        // 2. Раздел «История бронирований» (фильтры, история и отмена)
        // -------------------------------------------------------------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isHistoryExpanded = !isHistoryExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.gold.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = ext.gold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "История бронирований",
                                color = ext.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Всего записей: ${bookings.size} • управление и отмена",
                                color = ext.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Icon(
                        imageVector = if (isHistoryExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = ext.gold
                    )
                }

                if (isHistoryExpanded) {
                    // Фильтры (Chips)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Все", "Активные", "Завершенные", "Отмененные").forEach { filter ->
                            val isSelected = filter == selectedHistoryFilter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) ext.gold
                                        else if (isDark) Color(0x331E3A70) else Color(0xFFEEF2F8)
                                    )
                                    .clickable { selectedHistoryFilter = filter }
                                    .padding(horizontal = 13.dp, vertical = 6.dp)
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

                    if (filteredHistoryList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Записей в этой категории пока нет",
                                color = ext.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            filteredHistoryList.forEach { booking ->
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
        }

        // -------------------------------------------------------------------
        // 3. Переключатель темы (Navy Blue Dark / Clean Light)
        // -------------------------------------------------------------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.gold.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = ext.gold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Оформление темы",
                                color = ext.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isDarkTheme) "Тёмная тема (Navy & Gold)" else "Светлая тема (Clean Light)",
                                color = ext.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = { onToggleTheme(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Gold950,
                            checkedTrackColor = ext.gold,
                            uncheckedThumbColor = ext.gold,
                            uncheckedTrackColor = Color(0xFFCBD5E1)
                        )
                    )
                }

                Text(
                    text = "Переключатель меняет темно-синий Navy фон на чистый светлый фон, сохраняя благородные золотые акценты.",
                    color = ext.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        // -------------------------------------------------------------------
        // 3. Дополнительные настройки кампуса
        // -------------------------------------------------------------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Настройки системы",
                    color = ext.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Уведомления о бронированиях",
                            color = ext.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Напоминать за 15 минут до начала",
                            color = ext.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { notificationsEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Gold950,
                            checkedTrackColor = ext.gold
                        )
                    )
                }

                HorizontalDivider(color = if (isDark) Color(0x22FFFFFF) else Color(0x11000000))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Быстрый вход через QR",
                            color = ext.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Автоматическая фиксация check-in",
                            color = ext.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = autoCheckInEnabled,
                        onCheckedChange = { autoCheckInEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Gold950,
                        )
                    )
                }
            }
        }

        // -------------------------------------------------------------------
        // 4. Выход из аккаунта (Шығу)
        // -------------------------------------------------------------------
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showLogoutDialog = true },
            elevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x22EF4444)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "Шығу / Выход",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Шығу / Выйти из аккаунта",
                        color = Color(0xFFEF4444),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Сессияны аяқтап, жүйеден шығу",
                        color = ext.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Версия
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Smart Campus ENU • Версия 2.4.0 (2026)",
                color = ext.textSecondary.copy(alpha = 0.6f),
                fontSize = 11.sp
            )
        }
    }

    // Диалог подтверждения выхода
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = if (isDark) Color(0xFF0E2248) else Color.White,
            title = {
                Text(
                    text = "Жүйеден шығу",
                    color = ext.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Аккаунттан шығуды растайсыз ба? Қайта кіру үшін корпоративтік пошта мен құпия сөз қажет болады.",
                    color = ext.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onSignOut()
                    }
                ) {
                    Text(
                        text = "Шығу",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Болдырмау", color = ext.textSecondary)
                }
            }
        )
    }

    // Диалог редактирования профиля
    if (showEditDialog) {
        EditProfileDialog(
            currentStudent = student,
            onDismiss = { showEditDialog = false },
            onSave = { updated ->
                onUpdateProfile(updated)
                showEditDialog = false
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String
) {
    val ext = SmartCampusTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ext.gold,
            modifier = Modifier.size(18.dp)
        )
        Column {
            Text(
                text = title,
                color = ext.textSecondary,
                fontSize = 11.sp
            )
            Text(
                text = value,
                color = ext.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun EditProfileDialog(
    currentStudent: StudentProfile,
    onDismiss: () -> Unit,
    onSave: (StudentProfile) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    var name by remember { mutableStateOf(currentStudent.name) }
    var email by remember { mutableStateOf(currentStudent.email) }
    var specialty by remember { mutableStateOf(currentStudent.specialty) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (isDark) Color(0xFF0E2248) else Color.White,
        title = {
            Text(
                text = "Редактирование профиля",
                color = ext.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Имя и Фамилия") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.gold,
                        focusedLabelColor = ext.gold
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.gold,
                        focusedLabelColor = ext.gold
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specialty,
                    onValueChange = { specialty = it },
                    label = { Text("Специальность и группа") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.gold,
                        focusedLabelColor = ext.gold
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            GoldButton(
                text = "Сохранить",
                height = 42.dp,
                onClick = {
                    onSave(
                        currentStudent.copy(
                            name = name.trim(),
                            email = email.trim(),
                            specialty = specialty.trim()
                        )
                    )
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = ext.textSecondary)
            }
        }
    )
}
