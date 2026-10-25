package kz.smartcampus.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Базовая палитра (Navy Blue & Noble Gold)
// ---------------------------------------------------------------------------

// Navy Dark — основной фон и поверхности
val Navy950 = Color(0xFF040A18)
val Navy925 = Color(0xFF071228)
val Navy900 = Color(0xFF0A1A3A) // Основной фон (Background / Surface Dark)
val Navy875 = Color(0xFF0E2248)
val Navy850 = Color(0xFF132B59)
val Navy800 = Color(0xFF1A386D)
val Navy750 = Color(0xFF224580)
val Navy700 = Color(0xFF2B5394)
val Navy600 = Color(0xFF3D67A8)
val Navy500 = Color(0xFF5A82C2)
val Navy400 = Color(0xFF7EA3DC)
val Navy200 = Color(0xFFB5CDF2)

// Clean Light — чистый светлый фон для светлой темы
val LightBg = Color(0xFFF5F7FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEBF0F8)
val LightSurfaceContainer = Color(0xFFF0F4FA)
val LightBorder = Color(0xFFDCE4F0)
val LightTextHigh = Color(0xFF0C1938)
val LightTextMedium = Color(0xFF4A5873)
val LightTextLow = Color(0xFF7E8EA8)

// Gold — благородный золотой акцент (кнопки, активные элементы, свечения)
val Gold100 = Color(0xFFFDF2D0)
val Gold200 = Color(0xFFF7E2A0)
val Gold300 = Color(0xFFEFCF6D)
val Gold400 = Color(0xFFE5BC3B) // Главный золотой акцент
val Gold500 = Color(0xFFD4AF37) // Классический благородный золотой
val Gold600 = Color(0xFFB88E1F)
val Gold700 = Color(0xFF8F6C12)
val Gold800 = Color(0xFF5E4507)
val Gold950 = Color(0xFF2A1E02)

// Текстовые цвета для Dark
val TextHigh = Color(0xFFF7F9FD)
val TextMedium = Color(0xFFBDC8DD)
val TextLow = Color(0xFF8092B0)
val Silver = Color(0xFFC8D3E5)

// Статусы
val StatusFree = Color(0xFF38D39F)
val StatusBusy = Color(0xFFF59E0B)
val StatusUnavailable = Color(0xFFEF4444)
val StatusInfo = Color(0xFF3B82F6)

// ---------------------------------------------------------------------------
// Градиенты для Glassmorphism и золотых кнопок
// ---------------------------------------------------------------------------

val GoldGradient = Brush.horizontalGradient(
    colors = listOf(Color(0xFFF4D068), Color(0xFFD4AF37), Color(0xFFB88E1F))
)

val GoldGlowGradient = Brush.radialGradient(
    colors = listOf(Color(0x66D4AF37), Color(0x00D4AF37))
)

val NavyGlassDark = Color(0xCC0E2248)
val NavyGlassDarkBorder = Color(0x33D4AF37) // Тонкий золотой отблеск на гранях
val NavyGlassLight = Color(0xE6FFFFFF)
val NavyGlassLightBorder = Color(0x33D4AF37)

// ---------------------------------------------------------------------------
// Расширенные семантические токены
// ---------------------------------------------------------------------------

@Immutable
data class ExtendedColors(
    val gold: Color,
    val goldLight: Color,
    val goldDeep: Color,
    val goldGlow: Color,
    val glassBackground: Color,
    val glassBorder: Color,
    val statusFree: Color,
    val statusBusy: Color,
    val statusUnavailable: Color,
    val mapBackground: Color,
    val mapGrid: Color,
    val mapWall: Color,
    val mapCorridor: Color,
    val roomFree: Color,
    val roomBusy: Color,
    val roomSelected: Color,
    val roomBorder: Color,
    val roomService: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val cardBackground: Color
)

val DarkExtendedColors = ExtendedColors(
    gold = Gold400,
    goldLight = Gold200,
    goldDeep = Gold600,
    goldGlow = Color(0x40D4AF37),
    glassBackground = Color(0xB311264F),
    glassBorder = Color(0x33F7E2A0),
    statusFree = StatusFree,
    statusBusy = StatusBusy,
    statusUnavailable = StatusUnavailable,
    mapBackground = Color(0xFF071228),
    mapGrid = Color(0x1A7EA3DC),
    mapWall = Color(0xFF3D67A8),
    mapCorridor = Color(0xFF0E2248),
    roomFree = Color(0xFF163466),
    roomBusy = Color(0xFF2A1C30),
    roomSelected = Color(0xFFD4AF37),
    roomBorder = Color(0xFF5A82C2),
    roomService = Color(0xFF102347),
    textPrimary = TextHigh,
    textSecondary = TextMedium,
    cardBackground = Color(0xFF0E2248)
)

val LightExtendedColors = ExtendedColors(
    gold = Gold500,
    goldLight = Gold300,
    goldDeep = Gold700,
    goldGlow = Color(0x26D4AF37),
    glassBackground = Color(0xEBFFFFFF),
    glassBorder = Color(0x40D4AF37),
    statusFree = Color(0xFF10B981),
    statusBusy = Color(0xFFF59E0B),
    statusUnavailable = Color(0xFFEF4444),
    mapBackground = Color(0xFFE8EEF8),
    mapGrid = Color(0x265A82C2),
    mapWall = Color(0xFF1A386D),
    mapCorridor = Color(0xFFFFFFFF),
    roomFree = Color(0xFFE1EAF7),
    roomBusy = Color(0xFFFDE8E8),
    roomSelected = Color(0xFFD4AF37),
    roomBorder = Color(0xFF9CB7E0),
    roomService = Color(0xFFD1DFEE),
    textPrimary = LightTextHigh,
    textSecondary = LightTextMedium,
    cardBackground = Color(0xFFFFFFFF)
)