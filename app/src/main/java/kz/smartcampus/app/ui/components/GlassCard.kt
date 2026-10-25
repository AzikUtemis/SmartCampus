package kz.smartcampus.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 8.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = SmartCampusTheme.isDark
    val ext = SmartCampusTheme.extendedColors

    val resolvedBg = backgroundColor ?: if (isDark) {
        Color(0xCC0E2248)
    } else {
        Color(0xF0FFFFFF)
    }

    val resolvedBorder = borderColor ?: if (isDark) {
        Color(0x33D4AF37) // благородный золотой микроблеск на гранях
    } else {
        Color(0x33D4AF37)
    }

    val borderStroke = BorderStroke(
        width = borderWidth,
        brush = Brush.linearGradient(
            colors = listOf(
                resolvedBorder,
                resolvedBorder.copy(alpha = 0.05f),
                resolvedBorder
            )
        )
    )

    Surface(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (isDark) Color(0x66000000) else Color(0x1A0A1A3A),
                spotColor = if (isDark) ext.gold.copy(alpha = 0.25f) else Color(0x260A1A3A)
            ),
        shape = shape,
        color = resolvedBg,
        border = borderStroke
    ) {
        val clickModifier = if (onClick != null) {
            Modifier.clickable(onClick = onClick)
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .clip(shape)
                .then(clickModifier)
        ) {
            content()
        }
    }
}
