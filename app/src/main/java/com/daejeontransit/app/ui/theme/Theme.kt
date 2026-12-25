package com.daejeontransit.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 와이어프레임의 색. 의미가 있는 색만 쓴다. 밝은/어두운 두 세트가 있고 시스템 설정을 따른다.
 * 글자색은 배경 대비 4.5:1 이상, 아이콘 등 글자가 아닌 표시는 3:1 이상으로 맞췄다.
 */
@Immutable
data class TransitPalette(
    val background: Color,
    val surface: Color,
    val ink: Color,
    val subInk: Color,
    /** 꺼진 별표 같은 비활성 아이콘 (글자에는 쓰지 않는다) */
    val faint: Color,
    val divider: Color,
    val track: Color,
    val primary: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    /** 곧 도착, 막차 같은 급한 정보 */
    val urgent: Color,
    val urgentSoft: Color,
    val urgentInk: Color,
    /** 지하철 1호선 표시 */
    val line1: Color,
    val line1Soft: Color,
    val star: Color,
    val starSoft: Color,
    /** 정류장 상세 상단 띠. 위에 흰 글자를 올린다. */
    val header: Color,
)

val LightTransitPalette = TransitPalette(
    background = Color(0xFFF3F4F8),
    surface = Color(0xFFFFFFFF),
    ink = Color(0xFF111827),
    subInk = Color(0xFF5F6673),
    faint = Color(0xFF838A97),
    divider = Color(0xFFEEF0F4),
    track = Color(0xFFE6E8EE),
    primary = Color(0xFF2B50D8),
    onPrimary = Color.White,
    primarySoft = Color(0xFFE8EDFF),
    urgent = Color(0xFFC2410C),
    urgentSoft = Color(0xFFFFF1E8),
    urgentInk = Color(0xFFA93A0A),
    line1 = Color(0xFF0B7A68),
    line1Soft = Color(0xFFE3F6F2),
    star = Color(0xFFF59F00),
    starSoft = Color(0xFFFFF6DB),
    header = Color(0xFF2B50D8),
)

val DarkTransitPalette = TransitPalette(
    background = Color(0xFF111318),
    surface = Color(0xFF1B1E25),
    ink = Color(0xFFEEF0F5),
    subInk = Color(0xFFA6ADBA),
    faint = Color(0xFF747B88),
    divider = Color(0xFF262A32),
    track = Color(0xFF2C3039),
    primary = Color(0xFF8EA6FF),
    onPrimary = Color(0xFF111318),
    primarySoft = Color(0xFF26305A),
    urgent = Color(0xFFFF8F5E),
    urgentSoft = Color(0xFF3A251B),
    urgentInk = Color(0xFFFFB896),
    line1 = Color(0xFF4CC9AE),
    line1Soft = Color(0xFF143832),
    star = Color(0xFFFFC53D),
    starSoft = Color(0xFF3A3016),
    header = Color(0xFF2741A8),
)

/** 두 색 묶음 사이 (0 이면 [a], 1 이면 [b]). 테마를 바꿀 때 색이 부드럽게 이어지게 한다. */
internal fun lerpPalette(a: TransitPalette, b: TransitPalette, f: Float) = when (f) {
    0f -> a
    1f -> b
    else -> TransitPalette(
        background = lerp(a.background, b.background, f),
        surface = lerp(a.surface, b.surface, f),
        ink = lerp(a.ink, b.ink, f),
        subInk = lerp(a.subInk, b.subInk, f),
        faint = lerp(a.faint, b.faint, f),
        divider = lerp(a.divider, b.divider, f),
        track = lerp(a.track, b.track, f),
        primary = lerp(a.primary, b.primary, f),
        onPrimary = lerp(a.onPrimary, b.onPrimary, f),
        primarySoft = lerp(a.primarySoft, b.primarySoft, f),
        urgent = lerp(a.urgent, b.urgent, f),
        urgentSoft = lerp(a.urgentSoft, b.urgentSoft, f),
        urgentInk = lerp(a.urgentInk, b.urgentInk, f),
        line1 = lerp(a.line1, b.line1, f),
        line1Soft = lerp(a.line1Soft, b.line1Soft, f),
        star = lerp(a.star, b.star, f),
        starSoft = lerp(a.starSoft, b.starSoft, f),
        header = lerp(a.header, b.header, f),
    )
}

private val LocalTransitPalette = staticCompositionLocalOf { LightTransitPalette }

/** 화면에서 쓰는 색. 지금 테마(밝게/어둡게)에 맞는 값을 돌려준다. */
object TransitColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.surface
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.ink
    val SubInk: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.subInk
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.faint
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.divider
    val Track: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.track
    val Primary: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.primary
    val OnPrimary: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.onPrimary
    val PrimarySoft: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.primarySoft
    val Urgent: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.urgent
    val UrgentSoft: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.urgentSoft
    val UrgentInk: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.urgentInk
    val Line1: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.line1
    val Line1Soft: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.line1Soft
    val Star: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.star
    val StarSoft: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.starSoft
    val Header: Color @Composable @ReadOnlyComposable get() = LocalTransitPalette.current.header
}

private fun schemeFor(p: TransitPalette, dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.primary,
        onPrimary = p.onPrimary,
        background = p.background,
        onBackground = p.ink,
        surface = p.surface,
        onSurface = p.ink,
        surfaceVariant = p.background,
        onSurfaceVariant = p.subInk,
        outline = p.track,
    )

private fun typographyFor(p: TransitPalette) = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp, color = p.subInk),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
)

private val LightTypography = typographyFor(LightTransitPalette)
private val DarkTypography = typographyFor(DarkTransitPalette)
private val LightScheme = schemeFor(LightTransitPalette, dark = false)
private val DarkScheme = schemeFor(DarkTransitPalette, dark = true)

@Composable
fun TransitTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val f by animateFloatAsState(if (dark) 1f else 0f, tween(350), label = "theme")
    val palette = lerpPalette(LightTransitPalette, DarkTransitPalette, f)
    CompositionLocalProvider(LocalTransitPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = if (dark) DarkTypography else LightTypography,
            content = content,
        )
    }
}
