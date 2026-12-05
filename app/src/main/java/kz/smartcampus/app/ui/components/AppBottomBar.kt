package kz.smartcampus.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kz.smartcampus.app.navigation.Screen
import kz.smartcampus.app.ui.theme.Gold950
import kz.smartcampus.app.ui.theme.Navy950
import kz.smartcampus.app.ui.theme.SmartCampusTheme

@Composable
fun AppBottomBar(
    currentRoute: String?,
    onNavigate: (Screen) -> Unit
) {
    val isDark = SmartCampusTheme.isDark
    val ext = SmartCampusTheme.extendedColors

    val barBg = if (isDark) {
        Color(0xF2071228) // Deep translucent navy
    } else {
        Color(0xF7FFFFFF) // Crisp translucent light
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                spotColor = if (isDark) ext.gold.copy(alpha = 0.3f) else Color(0x33000000)
            ),
        color = barBg,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Тонкая золотая полоса-акцент сверху
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ext.gold.copy(alpha = 0.4f),
                                ext.gold,
                                ext.gold.copy(alpha = 0.4f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Screen.bottomNavItems.forEach { screen ->
                    val isSelected = when (screen) {
                        is Screen.MapBooking -> currentRoute?.startsWith("map_booking") == true
                        is Screen.Profile -> currentRoute == Screen.Profile.route || currentRoute == Screen.History.route
                        else -> currentRoute == screen.route
                    }

                    if (screen is Screen.Scanner) {
                        // Центральная кнопка сканера с золотым акцентом
                        ScannerNavItem(
                            isSelected = isSelected,
                            onClick = { onNavigate(screen) }
                        )
                    } else {
                        StandardNavItem(
                            screen = screen,
                            isSelected = isSelected,
                            onClick = { onNavigate(screen) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StandardNavItem(
    screen: Screen,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDark = SmartCampusTheme.isDark
    val ext = SmartCampusTheme.extendedColors

    val iconColor by animateColorAsState(
        targetValue = if (isSelected) ext.gold else if (isDark) Color(0xFF7E8EA8) else Color(0xFF64748B),
        label = "iconColor"
    )

    val textColor by animateColorAsState(
        targetValue = if (isSelected) ext.gold else if (isDark) Color(0xFF7E8EA8) else Color(0xFF64748B),
        label = "textColor"
    )

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = screen.icon,
                contentDescription = screen.title,
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = screen.title,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )

        // Точечный индикатор активности
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (isSelected) ext.gold else Color.Transparent)
        )
    }
}

@Composable
private fun ScannerNavItem(
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val ext = SmartCampusTheme.extendedColors
    val isDark = SmartCampusTheme.isDark

    val glowScale by animateDpAsState(
        targetValue = if (isSelected) 54.dp else 48.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "scannerScale"
    )

    Column(
        modifier = Modifier
            .offset(y = (-6).dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(glowScale)
                .shadow(
                    elevation = 12.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x66D4AF37),
                    spotColor = ext.gold
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF7E2A0),
                            Color(0xFFD4AF37),
                            Color(0xFF9C7C22)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Screen.Scanner.icon,
                contentDescription = Screen.Scanner.title,
                tint = Navy950,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = Screen.Scanner.title,
            color = if (isSelected) ext.gold else if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
