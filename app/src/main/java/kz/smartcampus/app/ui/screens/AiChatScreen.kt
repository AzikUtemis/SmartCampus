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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kz.smartcampus.app.ai.AiChatMessage
import kz.smartcampus.app.ai.AiMapFilter
import kz.smartcampus.app.ai.CampusGeminiService
import kz.smartcampus.app.ai.CampusRoomSearchEngine
import kz.smartcampus.app.ai.RoomAvailabilityKind
import kz.smartcampus.app.ai.RoomRecommendation
import kz.smartcampus.app.data.Booking
import kz.smartcampus.app.data.BookingTimeUtils
import kz.smartcampus.app.data.PermanentScheduleSlot
import kz.smartcampus.app.data.Room
import kz.smartcampus.app.data.SampleData
import kz.smartcampus.app.data.StudentProfile
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.SmartCampusTheme
import java.util.UUID

fun buildAiWelcomeMessage(student: StudentProfile): AiChatMessage {
    val roleNote = if (student.isTeacher) {
        "Вам доступен режим **Преподавателя** (бронирование от 1 до 3 часов, без недельного лимита)."
    } else {
        "Вам доступен режим **Студента** (личная или открытая бронь на 1 час до 1 раза в неделю, а присоединение к **Ашық бронь** — без лимита)."
    }
    val displayName = student.name.ifBlank { "Пользователь" }
    return AiChatMessage(
        id = "welcome-msg",
        isUser = false,
        text = "Приветствую, **$displayName**! Я **AI-ассистент SmartCampus ЕНУ**.\n\n" +
            "$roleNote\n\n" +
            "Напишите, какую аудиторию вы ищете (корпус, этаж, дата, время, вместимость, наличие ПК или проектора), или выберите готовый пример ниже:",
        suggestedFollowUps = CampusRoomSearchEngine.quickPromptExamples.take(4),
        aiEngineBadge = "SmartCampus AI • Gemini 3.5 Flash Lite"
    )
}

@Composable
fun AiChatScreen(
    student: StudentProfile,
    allBookings: List<Booking>,
    currentUserId: String?,
    currentTimeMs: Long = BookingTimeUtils.nowMillis(),
    roomsById: Map<String, Room> = SampleData.allRoomsById,
    permanentSchedules: List<PermanentScheduleSlot> = emptyList(),
    messages: MutableList<AiChatMessage>? = null,
    onClearChat: (() -> Unit)? = null,
    onOpenRoomCard: (RoomRecommendation) -> Unit,
    onShowAllOnMap: (AiMapFilter) -> Unit = {}
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current

    var inputText by rememberSaveable { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var streamingMessageId by remember { mutableStateOf<String?>(null) }

    val welcomeMessage = remember(student.name, student.isTeacher) {
        buildAiWelcomeMessage(student)
    }

    val fallbackLocalMessages = remember {
        mutableStateListOf(welcomeMessage)
    }
    val chatMessages = messages ?: fallbackLocalMessages

    LaunchedEffect(welcomeMessage, chatMessages.isEmpty()) {
        if (chatMessages.isEmpty()) {
            chatMessages.add(welcomeMessage)
        } else if (chatMessages.size == 1 && chatMessages[0].id == "welcome-msg") {
            chatMessages[0] = welcomeMessage
        }
    }

    fun sendQuery(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty() || isGenerating) return
        inputText = ""
        focusManager.clearFocus()

        val userMsg = AiChatMessage(
            isUser = true,
            text = query
        )
        chatMessages.add(userMsg)
        isGenerating = true
        streamingMessageId = null

        val assistantMsgId = UUID.randomUUID().toString()
        var hasAddedStreamingBubble = false

        scope.launch {
            val reply = try {
                CampusGeminiService.generateAssistantReply(
                    userQuery = query,
                    isTeacher = student.isTeacher,
                    allBookings = allBookings,
                    currentUserId = currentUserId,
                    nowMs = currentTimeMs,
                    roomsById = roomsById,
                    permanentSchedules = permanentSchedules,
                    onChunk = { chunk ->
                        if (!hasAddedStreamingBubble) {
                            hasAddedStreamingBubble = true
                            streamingMessageId = assistantMsgId
                            chatMessages.add(
                                AiChatMessage(
                                    id = assistantMsgId,
                                    isUser = false,
                                    text = chunk,
                                    aiEngineBadge = "Gemini 3.5 Flash Lite • печатает..."
                                )
                            )
                        } else {
                            val idx = chatMessages.indexOfLast { it.id == assistantMsgId }
                            if (idx >= 0) {
                                chatMessages[idx] = chatMessages[idx].copy(
                                    text = chatMessages[idx].text + chunk
                                )
                            }
                        }
                    }
                )
            } finally {
                streamingMessageId = null
                isGenerating = false
            }

            if (hasAddedStreamingBubble) {
                val idx = chatMessages.indexOfLast { it.id == assistantMsgId }
                if (idx >= 0) {
                    chatMessages[idx] = reply.copy(id = assistantMsgId)
                } else {
                    chatMessages.add(reply)
                }
            } else {
                chatMessages.add(reply)
            }
        }
    }

    LaunchedEffect(chatMessages.size, isGenerating, streamingMessageId) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // -------------------------------------------------------------------
        // 1. Шапка AI-ассистента
        // -------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(ext.gold, Color(0xFFB38728))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Gold950,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "AI Ассистент",
                            color = ext.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ext.gold.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (student.isTeacher) "Преподаватель" else "Студент",
                                color = ext.gold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "Поиск свободных и открытых аудиторий по базе кампуса",
                        color = ext.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            if (chatMessages.size > 1) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDark) Color(0x281E3A70) else Color(0xFFEEF2F8))
                        .border(1.dp, ext.gold.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !isGenerating) {
                            if (onClearChat != null) {
                                onClearChat()
                            } else {
                                chatMessages.clear()
                                chatMessages.add(welcomeMessage)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Очистить чат",
                        tint = ext.gold,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Очистить чат",
                        color = ext.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // -------------------------------------------------------------------
        // 2. Быстрые примеры запросов (горизонтальный скролл)
        // -------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CampusRoomSearchEngine.quickPromptExamples.forEach { sample ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDark) Color(0x281E3A70) else Color(0xFFEEF2F8))
                        .border(
                            1.dp,
                            ext.gold.copy(alpha = 0.30f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(enabled = !isGenerating) { sendQuery(sample) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = sample,
                        color = ext.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // -------------------------------------------------------------------
        // 3. Лента переписки
        // -------------------------------------------------------------------
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(chatMessages, key = { it.id }) { msg ->
                if (msg.isUser) {
                    UserChatBubble(message = msg)
                } else {
                    AssistantChatBubble(
                        message = msg,
                        isGenerating = isGenerating,
                        onOpenRoomCard = onOpenRoomCard,
                        onShowAllOnMap = onShowAllOnMap,
                        onSelectFollowUp = { followUp -> sendQuery(followUp) }
                    )
                }
            }

            if (isGenerating && streamingMessageId == null) {
                item(key = "generating-indicator") {
                    GeneratingIndicatorBubble()
                }
            }
        }

        // -------------------------------------------------------------------
        // 4. Панель ввода сообщения
        // -------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) Color(0xCC071228) else Color(0xF5FFFFFF))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Кабинет с ПК в ФИТ завтра в 14:00...",
                        color = ext.textSecondary,
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = { sendQuery(inputText) }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ext.gold,
                    unfocusedBorderColor = if (isDark) Color(0x33D4AF37) else Color(0xFFCBD5E1),
                    focusedTextColor = ext.textPrimary,
                    unfocusedTextColor = ext.textPrimary,
                    cursorColor = ext.gold,
                    focusedContainerColor = if (isDark) Color(0x33102347) else Color(0xFFF8FAFC),
                    unfocusedContainerColor = if (isDark) Color(0x22102347) else Color(0xFFF8FAFC)
                )
            )

            val canSend = inputText.trim().isNotEmpty() && !isGenerating
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (canSend) {
                            Brush.linearGradient(listOf(ext.gold, Color(0xFFB38728)))
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    ext.gold.copy(alpha = 0.25f),
                                    ext.gold.copy(alpha = 0.15f)
                                )
                            )
                        }
                    )
                    .clickable(enabled = canSend) { sendQuery(inputText) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Отправить",
                    tint = if (canSend) Gold950 else ext.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun UserChatBubble(message: AiChatMessage) {
    val ext = SmartCampusTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 4.dp
                    )
                )
                .background(
                    Brush.linearGradient(
                        listOf(ext.gold, Color(0xFFC29B2E))
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = message.text,
                color = Gold950,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun AssistantChatBubble(
    message: AiChatMessage,
    isGenerating: Boolean,
    onOpenRoomCard: (RoomRecommendation) -> Unit,
    onShowAllOnMap: (AiMapFilter) -> Unit,
    onSelectFollowUp: (String) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val formattedText = remember(message.text) {
        parseSimpleMarkdown(message.text)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 4.dp
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (message.aiEngineBadge != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = message.aiEngineBadge,
                            color = ext.gold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = formattedText,
                    color = ext.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                if (message.errorBanner != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDark) Color(0x22F59E0B) else Color(0x1AF59E0B))
                            .border(1.dp, Color(0x44F59E0B), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = message.errorBanner,
                            color = ext.textSecondary,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        // Карточки найденных аудиторий
        if (message.recommendations.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                message.recommendations.forEach { rec ->
                    AiRoomRecommendationCard(
                        rec = rec,
                        onOpenRoomCard = { onOpenRoomCard(rec) }
                    )
                }
            }
        }

        // Компактная кнопка перехода к полному списку на карте, если найдено > 3 аудиторий
        val mapFilter = message.showAllOnMapFilter
        if (mapFilter != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.gold.copy(alpha = 0.14f))
                    .border(1.dp, ext.gold.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                    .clickable { onShowAllOnMap(mapFilter) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Показать все (${mapFilter.totalCount}) на карте",
                        color = ext.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ext.gold,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Быстрые кнопки уточнения запроса
        if (message.suggestedFollowUps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                message.suggestedFollowUps.forEach { followUp ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDark) Color(0x221E3A70) else Color(0xFFEEF2F8))
                            .border(1.dp, ext.gold.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .clickable(enabled = !isGenerating) { onSelectFollowUp(followUp) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = followUp,
                            color = ext.gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiRoomRecommendationCard(
    rec: RoomRecommendation,
    onOpenRoomCard: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val isOpenJoinable = rec.availabilityKind == RoomAvailabilityKind.OPEN_JOINABLE
    val badgeBg = if (isOpenJoinable) Color(0x26F59E0B) else ext.statusFree.copy(alpha = 0.18f)
    val badgeColor = if (isOpenJoinable) Color(0xFFF59E0B) else ext.statusFree
    val badgeText = if (isOpenJoinable) {
        "Ашық бронь • Свободно ${rec.availableSeatsInOpen}/${rec.maxCapacityInOpen}"
    } else {
        "Свободна"
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevation = 5.dp
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Заголовок кабинета и статус
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ext.gold.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isOpenJoinable) Icons.Rounded.Groups else Icons.Rounded.MeetingRoom,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Кабинет ${rec.room.number}",
                            color = ext.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${rec.room.building.shortTitle} • ${rec.room.floor} этаж • ${rec.room.type.title}",
                            color = ext.gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(
                color = if (isDark) Color(0x1AFFFFFF) else Color(0x0E000000),
                thickness = 1.dp
            )

            // Дата, время и вместимость
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = ext.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${rec.dateLabel} • ${rec.timeSlotLabel}",
                        color = ext.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventSeat,
                        contentDescription = null,
                        tint = ext.gold,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${rec.room.seats} мест",
                        color = ext.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Оборудование (чипы)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rec.equipmentSummary.forEach { eq ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDark) Color(0x221E3A70) else Color(0xFFEEF2F8))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = eq,
                            color = ext.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Кнопка перехода к существующей карточке помещения на карте для подтверждения
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                ext.gold.copy(alpha = 0.24f),
                                ext.gold.copy(alpha = 0.12f)
                            )
                        )
                    )
                    .border(1.dp, ext.gold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenRoomCard)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isOpenJoinable) {
                        "Открыть карточку кабинета (присоединиться без лимита)"
                    } else {
                        "Открыть карточку кабинета для бронирования"
                    },
                    color = ext.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ext.gold,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun GeneratingIndicatorBubble() {
    val ext = SmartCampusTheme.extendedColors
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        elevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = ext.gold,
                strokeWidth = 2.dp
            )
            Text(
                text = "ИИ проверяет расписание Firestore и подбирает аудитории...",
                color = ext.textSecondary,
                fontSize = 12.sp
            )
        }
    }
}

private fun parseSimpleMarkdown(raw: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = raw.length
    while (i < n) {
        if (i + 1 < n && raw[i] == '*' && raw[i + 1] == '*') {
            val end = raw.indexOf("**", i + 2)
            if (end != -1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(raw.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (raw[i] == '*') {
            val end = raw.indexOf('*', i + 1)
            if (end != -1 && end > i + 1 && !raw.substring(i + 1, end).contains('\n')) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(raw.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        append(raw[i])
        i++
    }
}

