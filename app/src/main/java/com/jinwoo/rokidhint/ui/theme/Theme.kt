package com.jinwoo.rokidhint.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.jinwoo.rokidhint.core.AppTheme
import com.jinwoo.rokidhint.core.CueCategory

/**
 * 로키드 힌트의 두 가지 다크 팔레트.
 *
 * - 프리미엄 다크(기본): 딥 그라파이트 #0D1017 · 보더리스 카드 #161B24 · 아이스 블루 #60A5FA
 * - 파스텔 핑크 다크(동동 감성): 설정 탭 테마 스위치로 전환
 */
data class RokidPalette(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardRaised: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
)

val PremiumDarkPalette = RokidPalette(
    background = Color(0xFF0D1017),
    surface = Color(0xFF12161E),
    card = Color(0xFF161B24),
    cardRaised = Color(0xFF1D2330),
    border = Color(0xFF202634),
    borderStrong = Color(0xFF2C3546),
    textPrimary = Color(0xFFF5F7FB),
    textSecondary = Color(0xFF98A2B5),
    textTertiary = Color(0xFF6B7588),
    accent = Color(0xFF60A5FA),
    accentSoft = Color(0x2660A5FA),
    accentBorder = Color(0x6660A5FA),
    onAccent = Color(0xFF081426),
    success = Color(0xFF34D399),
    successSoft = Color(0x2634D399),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x26FBBF24),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x26F87171),
)

val PastelPinkDarkPalette = RokidPalette(
    background = Color(0xFF150E14),
    surface = Color(0xFF1F1420),
    card = Color(0xFF2B1B2B),
    cardRaised = Color(0xFF352235),
    border = Color(0xFF412C40),
    borderStrong = Color(0xFF573B55),
    textPrimary = Color(0xFFFFF1F7),
    textSecondary = Color(0xFFD0AEC2),
    textTertiary = Color(0xFF9A7C8F),
    accent = Color(0xFFFF9EC4),
    accentSoft = Color(0x2BFF9EC4),
    accentBorder = Color(0x73FF9EC4),
    onAccent = Color(0xFF3A0F23),
    success = Color(0xFF86EFAC),
    successSoft = Color(0x2686EFAC),
    warning = Color(0xFFFCD34D),
    warningSoft = Color(0x26FCD34D),
    danger = Color(0xFFFF7A90),
    dangerSoft = Color(0x26FF7A90),
)

val LocalRokidPalette = staticCompositionLocalOf { PremiumDarkPalette }

object RokidTheme {
    val colors: RokidPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalRokidPalette.current
}

fun paletteFor(theme: AppTheme): RokidPalette = when (theme) {
    AppTheme.PREMIUM_DARK -> PremiumDarkPalette
    AppTheme.PASTEL_PINK_DARK -> PastelPinkDarkPalette
}

/** 7대 카테고리 색 — 뱃지·테두리·점에만 쓴다. */
fun cueCategoryColor(category: CueCategory): Color = when (category) {
    CueCategory.KNOWLEDGE -> Color(0xFF60A5FA)
    CueCategory.EXPRESSION -> Color(0xFFA78BFA)
    CueCategory.VERIFY -> Color(0xFFFBBF24)
    CueCategory.UNDERSTAND -> Color(0xFF2DD4BF)
    CueCategory.MEMORY -> Color(0xFFF472B6)
    CueCategory.CALCULATION -> Color(0xFFFB923C)
    CueCategory.ACTION -> Color(0xFF34D399)
}

@Composable
fun RokidHintTheme(
    theme: AppTheme = AppTheme.PREMIUM_DARK,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(theme)
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        secondary = palette.accent,
        onSecondary = palette.onAccent,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.card,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.cardRaised,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.textTertiary,
        error = palette.danger,
        onError = palette.onAccent,
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = palette.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = palette.background.toArgb()
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    CompositionLocalProvider(LocalRokidPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
            content = content,
        )
    }
}
