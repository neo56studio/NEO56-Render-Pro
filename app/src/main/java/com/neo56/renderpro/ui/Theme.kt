package com.neo56.renderpro.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Paper = Color(0xFFFBFAF8)
val Ink = Color(0xFF161A21)
val Muted = Color(0xFF8A8F98)
val Faint = Color(0xFF9AA0A8)
val Line = Color(0xFFECE8E0)
val ChipBg = Color(0xFFF1EFE9)
val Cyan = Color(0xFF19B8D6)
val Violet = Color(0xFF7B6CF0)
val Pink = Color(0xFFF05FA8)

val NeoGradient = Brush.horizontalGradient(listOf(Cyan, Violet, Pink))

private val scheme = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    secondary = Cyan,
    background = Paper,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = ChipBg,
    onSurfaceVariant = Color(0xFF555B64),
    outline = Line,
    error = Color(0xFFC93B84)
)

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, color = Muted),
    labelSmall = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
)

@Composable
fun NeoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
