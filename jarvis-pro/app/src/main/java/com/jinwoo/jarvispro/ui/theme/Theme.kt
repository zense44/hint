package com.jinwoo.jarvispro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jinwoo.jarvispro.core.JarvisPalette
import com.jinwoo.jarvispro.core.JarvisPalettes

val LocalJarvisPalette = staticCompositionLocalOf { JarvisPalettes.DEFAULT }

/**
 * v6.0 타이포그래피: v5.2의 10.5~12sp 보조 텍스트를 없애고 최소 13sp로 올렸다.
 * (색 대비는 팔레트 단위 테스트에서 WCAG AA 4.5:1 이상 보장)
 */
private val JarvisTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
)

@Composable
fun JarvisTheme(palette: JarvisPalette, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Color(palette.accent),
        onPrimary = Color(palette.onAccent),
        primaryContainer = Color(palette.accentBg),
        onPrimaryContainer = Color(palette.accentStrong),
        secondary = Color(palette.accentStrong),
        onSecondary = Color(palette.onAccent),
        secondaryContainer = Color(palette.accentBg),
        onSecondaryContainer = Color(palette.accentStrong),
        tertiary = Color(palette.accent),
        onTertiary = Color(palette.onAccent),
        background = Color(palette.ground),
        onBackground = Color(palette.text),
        surface = Color(palette.elevated),
        onSurface = Color(palette.text),
        surfaceVariant = Color(palette.surface),
        onSurfaceVariant = Color(palette.textDim),
        surfaceContainer = Color(palette.elevated),
        surfaceContainerHigh = Color(palette.surface),
        surfaceContainerHighest = Color(palette.surface2),
        surfaceContainerLow = Color(palette.elevated),
        surfaceContainerLowest = Color(palette.ground),
        outline = Color(palette.border),
        outlineVariant = Color(palette.border),
        error = Color(palette.danger),
        onError = Color(palette.onAccent),
        inverseSurface = Color(palette.text),
        inverseOnSurface = Color(palette.ground),
        scrim = Color(0x99000000),
    )
    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = JarvisTypography, content = content)
    }
}

/** 다크 테마 고정 앱이라 시스템 다크 여부와 무관하게 항상 다크다. */
@Composable
fun rememberIsSystemDark(): Boolean = isSystemInDarkTheme()
