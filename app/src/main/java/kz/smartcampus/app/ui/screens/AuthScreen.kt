package kz.smartcampus.app.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kz.smartcampus.app.data.UserData
import kz.smartcampus.app.data.UserRole
import kz.smartcampus.app.ui.components.GlassCard
import kz.smartcampus.app.ui.components.GoldButton
import kz.smartcampus.app.ui.theme.SmartCampusTheme

enum class AuthMode(val title: String) {
    LOGIN("Вход"),
    REGISTER("Регистрация")
}

/**
 * Состояние и валидация экрана авторизации.
 * Вся логика проверки полей находится здесь, UI только отображает ошибки.
 */
class AuthState {
    var mode by mutableStateOf(AuthMode.LOGIN)
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var passwordVisible by mutableStateOf(false)
    var fullName by mutableStateOf("")
    var role by mutableStateOf(UserRole.STUDENT)
    var group by mutableStateOf("")

    var emailError by mutableStateOf<String?>(null)
    var passwordError by mutableStateOf<String?>(null)
    var fullNameError by mutableStateOf<String?>(null)
    var groupError by mutableStateOf<String?>(null)

    /** Общая ошибка сервера (неверный пароль, пользователь уже существует и т.д.) */
    var serverError by mutableStateOf<String?>(null)
    var isLoading by mutableStateOf(false)

    fun switchMode(newMode: AuthMode) {
        mode = newMode
        clearErrors()
    }

    fun clearErrors() {
        emailError = null
        passwordError = null
        fullNameError = null
        groupError = null
        serverError = null
    }

    private fun validateEmail(): Boolean {
        val value = email.trim().lowercase()
        emailError = when {
            value.isEmpty() -> "Введите корпоративную почту"
            !value.endsWith("@enu.kz") || value.removeSuffix("@enu.kz").isBlank() ->
                "Почта должна быть в домене @enu.kz"
            else -> null
        }
        return emailError == null
    }

    private fun validatePassword(): Boolean {
        passwordError = when {
            password.isEmpty() -> "Введите пароль"
            password.length < 6 -> "Минимум 6 символов"
            else -> null
        }
        return passwordError == null
    }

    fun validateLogin(): Boolean {
        serverError = null
        val emailOk = validateEmail()
        val passOk = validatePassword()
        return emailOk && passOk
    }

    fun validateRegistration(): Boolean {
        serverError = null
        fullNameError = if (fullName.trim().length < 2) "Введите ФИО" else null
        groupError = if (role == UserRole.STUDENT && group.isBlank()) "Укажите группу" else null
        val emailOk = validateEmail()
        val passOk = validatePassword()
        return fullNameError == null && groupError == null && emailOk && passOk
    }

    /** Формирует UserData после успешной авторизации/регистрации. */
    fun buildUserData(): UserData {
        // TODO (Backend): для входа — заменить на данные пользователя из ответа сервера
        //  (имя, роль, группа, studentId), а не собирать их локально.
        val isRegister = mode == AuthMode.REGISTER
        val login = email.trim().lowercase().substringBefore("@")
        return UserData(
            name = if (isRegister) fullName.trim() else if (email.trim().lowercase() == DEMO_EMAIL) DEMO_NAME else login,
            email = email.trim().lowercase(),
            role = if (isRegister) role else UserRole.STUDENT,
            group = if (isRegister && role == UserRole.STUDENT) group.trim() else "",
            studentId = if (email.trim().lowercase() == DEMO_EMAIL) DEMO_ID else "ENU-$login"
        )
    }

    companion object {
        const val DEMO_EMAIL = "student@enu.kz"
        const val DEMO_NAME = "Өтеміс Азамат"
        const val DEMO_GROUP = "IS-31"
        const val DEMO_ID = "ENU-2104-098"
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: (UserData) -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val state = remember { AuthState() }
    val scope = rememberCoroutineScope()

    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    fun submit() {
        val valid = if (state.mode == AuthMode.LOGIN) state.validateLogin() else state.validateRegistration()
        if (!valid) return

        state.isLoading = true
        state.serverError = null

        val email = state.email.trim().lowercase()
        val password = state.password

        if (state.mode == AuthMode.LOGIN) {
            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        val uid = task.result?.user?.uid
                        if (uid != null) {
                            val userRef = firestore.collection("users").document(uid)
                            userRef.get()
                                .addOnSuccessListener { doc ->
                                    val existingRoleStr = doc.getString("role") ?: UserRole.STUDENT.name
                                    val existingIsTeacher = (doc.getBoolean("isTeacher") == true) ||
                                            (existingRoleStr == UserRole.TEACHER.name)
                                    val existingTeacherId = doc.getString("teacherId") ?: ""
                                    val baseName = doc.getString("name") ?: email.substringBefore("@")
                                    val group = doc.getString("group") ?: ""
                                    val studentId = doc.getString("studentId") ?: "ENU-${email.substringBefore("@")}"

                                    fun finishLogin(
                                        finalName: String,
                                        finalRole: UserRole,
                                        finalTeacherId: String
                                    ) {
                                        state.isLoading = false
                                        onAuthSuccess(
                                            UserData(
                                                name = finalName,
                                                email = email,
                                                role = finalRole,
                                                group = group,
                                                studentId = studentId,
                                                teacherId = finalTeacherId
                                            )
                                        )
                                    }

                                    if (!doc.exists()) {
                                        // Проверяем приглашение преподавателя перед созданием профиля
                                        firestore.collection("teacher_invites").document(email).get()
                                            .addOnSuccessListener { invDoc ->
                                                val invTeacherId = invDoc.getString("teacherId")?.trim().orEmpty()
                                                val invName = invDoc.getString("fullName")?.takeIf { it.isNotBlank() } ?: baseName
                                                if (invDoc.exists() && invTeacherId.isNotEmpty()) {
                                                    val teacherDoc = hashMapOf<String, Any>(
                                                        "uid" to uid,
                                                        "name" to invName,
                                                        "email" to email,
                                                        "role" to UserRole.TEACHER.name,
                                                        "group" to "",
                                                        "studentId" to studentId,
                                                        "faculty" to "Факультет информационных технологий",
                                                        "specialty" to "Кафедра ТИИ",
                                                        "isTeacher" to true,
                                                        "teacherId" to invTeacherId
                                                    )
                                                    userRef.set(teacherDoc)
                                                        .addOnCompleteListener {
                                                            finishLogin(invName, UserRole.TEACHER, invTeacherId)
                                                        }
                                                } else {
                                                    val fallbackDoc = hashMapOf<String, Any>(
                                                        "uid" to uid,
                                                        "name" to baseName,
                                                        "email" to email,
                                                        "role" to UserRole.STUDENT.name,
                                                        "group" to group,
                                                        "studentId" to studentId,
                                                        "faculty" to "Факультет информационных технологий",
                                                        "specialty" to if (group.isNotBlank()) "Группа $group" else "Информационные системы",
                                                        "isTeacher" to false
                                                    )
                                                    userRef.set(fallbackDoc)
                                                        .addOnCompleteListener {
                                                            finishLogin(baseName, UserRole.STUDENT, "")
                                                        }
                                                }
                                            }
                                            .addOnFailureListener {
                                                val fallbackDoc = hashMapOf<String, Any>(
                                                    "uid" to uid,
                                                    "name" to baseName,
                                                    "email" to email,
                                                    "role" to UserRole.STUDENT.name,
                                                    "group" to group,
                                                    "studentId" to studentId,
                                                    "faculty" to "Факультет информационных технологий",
                                                    "specialty" to "Информационные системы",
                                                    "isTeacher" to false
                                                )
                                                userRef.set(fallbackDoc)
                                                    .addOnCompleteListener {
                                                        finishLogin(baseName, UserRole.STUDENT, "")
                                                    }
                                            }
                                    } else if (existingRoleStr == UserRole.STUDENT.name && !existingIsTeacher) {
                                        // Безопасная однократная активация роли TEACHER при наличии teacher_invites/{email}
                                        firestore.collection("teacher_invites").document(email).get()
                                            .addOnSuccessListener { invDoc ->
                                                val invTeacherId = invDoc.getString("teacherId")?.trim().orEmpty()
                                                val invName = invDoc.getString("fullName")?.takeIf { it.isNotBlank() } ?: baseName
                                                if (invDoc.exists() && invTeacherId.isNotEmpty()) {
                                                    userRef.update(
                                                        mapOf(
                                                            "role" to UserRole.TEACHER.name,
                                                            "isTeacher" to true,
                                                            "teacherId" to invTeacherId
                                                        )
                                                    ).addOnSuccessListener {
                                                        finishLogin(invName, UserRole.TEACHER, invTeacherId)
                                                    }.addOnFailureListener {
                                                        finishLogin(baseName, UserRole.STUDENT, "")
                                                    }
                                                } else {
                                                    finishLogin(baseName, UserRole.STUDENT, "")
                                                }
                                            }
                                            .addOnFailureListener {
                                                finishLogin(baseName, UserRole.STUDENT, "")
                                            }
                                    } else {
                                        val finalRole = if (existingIsTeacher) UserRole.TEACHER else UserRole.STUDENT
                                        finishLogin(baseName, finalRole, existingTeacherId)
                                    }
                                }
                                .addOnFailureListener { e ->
                                    state.isLoading = false
                                    state.serverError = "Профильді жүктеу қатесі / Ошибка загрузки: ${e.localizedMessage ?: "Белгісіз қате"}"
                                }
                        } else {
                            state.isLoading = false
                            state.serverError = "Сессия табылмады / Сессия не найдена"
                        }
                    } else {
                        state.isLoading = false
                        val ex = task.exception
                        state.serverError = when (ex) {
                            is FirebaseAuthInvalidUserException,
                            is FirebaseAuthInvalidCredentialsException ->
                                "Қате email немесе құпия сөз / Неверная почта или пароль"
                            else -> ex?.localizedMessage ?: "Кіру қатесі / Ошибка авторизации"
                        }
                    }
                }
        } else {
            val fullName = state.fullName.trim()
            val group = state.group.trim()
            val studentId = "ENU-${email.substringBefore("@")}"
            val specialty = if (group.isNotBlank()) "Группа $group" else "Информационные системы"

            auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        val uid = task.result?.user?.uid
                        if (uid != null) {
                            val userRef = firestore.collection("users").document(uid)
                            firestore.collection("teacher_invites").document(email).get()
                                .addOnCompleteListener { invTask ->
                                    val invDoc = if (invTask.isSuccessful) invTask.result else null
                                    val invTeacherId = invDoc?.getString("teacherId")?.trim().orEmpty()
                                    val hasInvite = invDoc != null && invDoc.exists() && invTeacherId.isNotEmpty()
                                    val resolvedName = if (hasInvite) {
                                        invDoc?.getString("fullName")?.takeIf { it.isNotBlank() } ?: fullName
                                    } else fullName
                                    val assignedRole = if (hasInvite) UserRole.TEACHER else UserRole.STUDENT

                                    val userDoc = hashMapOf<String, Any>(
                                        "uid" to uid,
                                        "name" to resolvedName,
                                        "email" to email,
                                        "role" to assignedRole.name,
                                        "group" to if (hasInvite) "" else group,
                                        "studentId" to studentId,
                                        "faculty" to "Факультет информационных технологий",
                                        "specialty" to if (hasInvite) "Кафедра ТИИ" else specialty,
                                        "isTeacher" to hasInvite
                                    )
                                    if (hasInvite) {
                                        userDoc["teacherId"] = invTeacherId
                                    }
                                    userRef.set(userDoc)
                                        .addOnSuccessListener {
                                            state.isLoading = false
                                            onAuthSuccess(
                                                UserData(
                                                    name = resolvedName,
                                                    email = email,
                                                    role = assignedRole,
                                                    group = group,
                                                    studentId = studentId,
                                                    teacherId = if (hasInvite) invTeacherId else ""
                                                )
                                            )
                                        }
                                        .addOnFailureListener { e ->
                                            state.isLoading = false
                                            state.serverError = "Профильді сақтау қатесі: ${e.localizedMessage ?: "Белгісіз қате"}"
                                        }
                                }
                        } else {
                            state.isLoading = false
                            state.serverError = "Пайдаланушы идентификаторы табылмады"
                        }
                    } else {
                        state.isLoading = false
                        val ex = task.exception
                        state.serverError = when (ex) {
                            is FirebaseAuthUserCollisionException ->
                                "Бұл email тіркелген / Пользователь с такой почтой уже существует"
                            is FirebaseAuthWeakPasswordException ->
                                "Құпия сөз тым әлсіз (кемінде 6 таңба) / Пароль слишком простой"
                            is FirebaseAuthInvalidCredentialsException ->
                                "Қате format / Неверный формат данных"
                            else -> ex?.localizedMessage ?: "Тіркелу қатесі / Ошибка регистрации"
                        }
                    }
                }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF050E24), Color(0xFF0A1A3A), Color(0xFF0E2248))
                )
            )
    ) {
        // Золотое свечение на фоне
        Box(
            modifier = Modifier
                .size(320.dp)
                .align(Alignment.TopEnd)
                .background(
                    Brush.radialGradient(listOf(Color(0x33D4AF37), Color.Transparent)),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(2.dp, ext.gold, CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF1E3A70), Color(0xFF0A1A3A)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.School, null, tint = ext.gold, modifier = Modifier.size(38.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Smart Campus", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Умное бронирование аудиторий ЕНУ",
                    color = Color(0xFFB8C4DA),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = Color(0xCC0E2248),
                elevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AuthTabs(state)

                    if (state.mode == AuthMode.REGISTER) {
                        AuthField(
                            value = state.fullName,
                            onValueChange = { state.fullName = it; state.fullNameError = null },
                            label = "ФИО",
                            icon = Icons.Rounded.Person,
                            error = state.fullNameError
                        )
                    }

                    AuthField(
                        value = state.email,
                        onValueChange = { state.email = it; state.emailError = null },
                        label = "Корпоративная почта",
                        placeholder = "student@enu.kz",
                        icon = Icons.Rounded.Email,
                        error = state.emailError,
                        keyboardType = KeyboardType.Email
                    )

                    if (state.mode == AuthMode.REGISTER) {
                        RoleSelector(state)

                        if (state.role == UserRole.STUDENT) {
                            AuthField(
                                value = state.group,
                                onValueChange = { state.group = it; state.groupError = null },
                                label = "Группа",
                                placeholder = "IS-31",
                                icon = Icons.Rounded.Group,
                                error = state.groupError
                            )
                        }
                    }

                    AuthField(
                        value = state.password,
                        onValueChange = { state.password = it; state.passwordError = null },
                        label = "Пароль",
                        icon = Icons.Rounded.Lock,
                        error = state.passwordError,
                        keyboardType = KeyboardType.Password,
                        visualTransformation = if (state.passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailing = {
                            IconButton(onClick = { state.passwordVisible = !state.passwordVisible }) {
                                Icon(
                                    imageVector = if (state.passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (state.passwordVisible) "Скрыть пароль" else "Показать пароль",
                                    tint = ext.gold
                                )
                            }
                        }
                    )

                    state.serverError?.let {
                        Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp)
                    }

                    GoldButton(
                        text = if (state.mode == AuthMode.LOGIN) "Войти" else "Создать аккаунт",
                        onClick = ::submit,
                        isLoading = state.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthTabs(state: AuthState) {
    val ext = SmartCampusTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x33000000))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AuthMode.values().forEach { mode ->
            val selected = state.mode == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) ext.gold else Color.Transparent)
                    .clickable { state.switchMode(mode) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.title,
                    color = if (selected) Color(0xFF0A1A3A) else Color(0xFFB8C4DA),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun RoleSelector(state: AuthState) {
    val ext = SmartCampusTheme.extendedColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Роль", color = Color(0xFFB8C4DA), fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UserRole.values().forEach { role ->
                val selected = state.role == role
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            1.dp,
                            if (selected) ext.gold else Color(0x33FFFFFF),
                            RoundedCornerShape(12.dp)
                        )
                        .background(if (selected) Color(0x22D4AF37) else Color.Transparent)
                        .clickable { state.role = role; state.groupError = null }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Badge, null,
                        tint = if (selected) ext.gold else Color(0xFFB8C4DA),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        role.title,
                        color = if (selected) ext.gold else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    error: String?,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null
) {
    val ext = SmartCampusTheme.extendedColors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = Color(0x66FFFFFF)) } },
        leadingIcon = { Icon(icon, null, tint = ext.gold) },
        trailingIcon = trailing,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = ext.gold,
            unfocusedBorderColor = Color(0x44FFFFFF),
            focusedLabelColor = ext.gold,
            unfocusedLabelColor = Color(0xFFB8C4DA),
            cursorColor = ext.gold,
            errorTextColor = Color.White
        )
    )
}
