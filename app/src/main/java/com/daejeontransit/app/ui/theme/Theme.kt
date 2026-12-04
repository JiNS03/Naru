package com.daejeontransit.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 와이어프레임의 색. 의미가 있는 색만 쓴다. */
object TransitColors {
    val Background = Color(0xFFF3F4F8)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF111827)
    val SubInk = Color(0xFF5F6673)
    val Faint = Color(0xFFA3A9B6)
    val Divider = Color(0xFFEEF0F4)
    val Track = Color(0xFFE6E8EE)
    val Primary = Color(0xFF2B50D8)
    val PrimarySoft = Color(0xFFE8EDFF)
    /** 곧 도착, 막차 같은 급한 정보 */
    val Urgent = Color(0xFFD9480F)
    val UrgentSoft = Color(0xFFFFF1E8)
    val UrgentInk = Color(0xFFA93A0A)
    /** 지하철 1호선 표시 */
    val Line1 = Color(0xFF0B7A68)
    val Line1Soft = Color(0xFFE3F6F2)
    val Star = Color(0xFFF59F00)
    val StarSoft = Color(0xFFFFF6DB)
}

private val scheme = lightColorScheme(
    primary = TransitColors.Primary,
    onPrimary = Color.White,
    background = TransitColors.Background,
    onBackground = TransitColors.Ink,
    surface = TransitColors.Surface,
    onSurface = TransitColors.Ink,
    surfaceVariant = TransitColors.Background,
    onSurfaceVariant = TransitColors.SubInk,
    outline = TransitColors.Track,
)

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp, color = TransitColors.SubInk),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
)

@Composable
fun TransitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
