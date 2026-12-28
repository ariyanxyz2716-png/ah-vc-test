package com.ah.vcam.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

object Spacing {
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
}

private val Dark = darkColorScheme(
    primary = Color(0xFF8AB4FF), onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF17396E), onPrimaryContainer = Color(0xFFD8E2FF),
    secondary = Color(0xFF5EE0C1), onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF1F4A42), onSecondaryContainer = Color(0xFFB9F5E6),
    background = Color(0xFF0B0F17), onBackground = Color(0xFFE3E7F0),
    surface = Color(0xFF0B0F17), onSurface = Color(0xFFE3E7F0),
    surfaceVariant = Color(0xFF1B2232), onSurfaceVariant = Color(0xFFBCC4D6),
    surfaceContainer = Color(0xFF121826), surfaceContainerHigh = Color(0xFF192032),
    surfaceContainerHighest = Color(0xFF20283C),
)

private val Light = lightColorScheme(
    primary = Color(0xFF2457B8), onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E2FF), onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF006B57), onSecondary = Color.White,
    secondaryContainer = Color(0xFFB9F5E6), onSecondaryContainer = Color(0xFF002019),
)

private val Type = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun AhTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) { "DARK" -> true; "LIGHT" -> false; else -> isSystemInDarkTheme() }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = Type,
        shapes = Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
        content = content,
    )
}
