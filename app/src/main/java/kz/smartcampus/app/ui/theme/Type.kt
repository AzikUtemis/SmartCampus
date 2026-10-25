package kz.smartcampus.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Brand = FontFamily.SansSerif

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    spacing: Double = 0.0
) = TextStyle(
    fontFamily = Brand,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp
)

// Полная типографическая шкала Material 3 в строгом корпоративном стиле:
// плотные заголовки, спокойный основной текст, разреженные подписи.
val SmartCampusTypography = Typography(
    displayLarge = style(57, 64, FontWeight.Bold, -0.25),
    displayMedium = style(45, 52, FontWeight.Bold),
    displaySmall = style(36, 44, FontWeight.Bold, -0.5),
    headlineLarge = style(32, 40, FontWeight.SemiBold, -0.25),
    headlineMedium = style(28, 36, FontWeight.SemiBold, -0.25),
    headlineSmall = style(24, 32, FontWeight.SemiBold),
    titleLarge = style(22, 28, FontWeight.SemiBold),
    titleMedium = style(16, 24, FontWeight.SemiBold, 0.15),
    titleSmall = style(14, 20, FontWeight.Medium, 0.1),
    bodyLarge = style(16, 24, FontWeight.Normal, 0.3),
    bodyMedium = style(14, 20, FontWeight.Normal, 0.2),
    bodySmall = style(12, 16, FontWeight.Normal, 0.3),
    labelLarge = style(14, 20, FontWeight.SemiBold, 0.2),
    labelMedium = style(12, 16, FontWeight.Medium, 0.5),
    labelSmall = style(11, 16, FontWeight.Medium, 1.0),
)