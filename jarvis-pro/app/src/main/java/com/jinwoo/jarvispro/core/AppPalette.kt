package com.jinwoo.jarvispro.core

/**
 * 화면 테마 팔레트 (순수 Kotlin · JVM 단위 테스트 대상, 색은 ARGB Long).
 *
 * - 파스텔 핑크 다크(기본): ground #120E14 · elevated #1D1520 · 포인트 #F7B6CF
 * - 모노크롬 다크: 설정 스위치로 전환
 *
 * 모든 본문/보조 텍스트 색은 배경 대비 WCAG AA(4.5:1) 이상을 단위 테스트로 보장한다.
 */
data class JarvisPalette(
    val id: String,
    val label: String,
    val description: String,
    val ground: Long,
    val elevated: Long,
    val surface: Long,
    val surface2: Long,
    val border: Long,
    val text: Long,
    val textDim: Long,
    val textMuted: Long,
    val accent: Long,
    val accentStrong: Long,
    val onAccent: Long,
    val accentBg: Long,
    val danger: Long,
    val success: Long,
    val warning: Long,
)

object JarvisPalettes {
    val PASTEL_PINK_DARK = JarvisPalette(
        id = "pastel_pink_dark",
        label = "파스텔 핑크 다크",
        description = "딥 플럼 · 파스텔 핑크 포인트 (기본)",
        ground = 0xFF120E14,
        elevated = 0xFF1D1520,
        surface = 0xFF251B2A,
        surface2 = 0xFF2E2235,
        border = 0xFF3A2C42,
        text = 0xFFFDF2F8,
        textDim = 0xFFD4C0CF,
        textMuted = 0xFFB5A1B3,
        accent = 0xFFF7B6CF,
        accentStrong = 0xFFFBCFE8,
        onAccent = 0xFF24101C,
        accentBg = 0xFF2E1C28,
        danger = 0xFFFF8FA3,
        success = 0xFF7EE0B8,
        warning = 0xFFF2C9A0,
    )

    val MONOCHROME_DARK = JarvisPalette(
        id = "monochrome_dark",
        label = "모노크롬 다크",
        description = "딥 그라파이트 · 화이트 포인트",
        ground = 0xFF0B0B0D,
        elevated = 0xFF151518,
        surface = 0xFF1C1C21,
        surface2 = 0xFF26262D,
        border = 0xFF34343E,
        text = 0xFFF5F5F7,
        textDim = 0xFFC9C9D1,
        textMuted = 0xFFA3A3AE,
        accent = 0xFFE8E8EE,
        accentStrong = 0xFFFFFFFF,
        onAccent = 0xFF111114,
        accentBg = 0xFF26262D,
        danger = 0xFFFF8A8A,
        success = 0xFF7EE0B8,
        warning = 0xFFE5C07B,
    )

    val ALL: List<JarvisPalette> = listOf(PASTEL_PINK_DARK, MONOCHROME_DARK)

    val DEFAULT: JarvisPalette = PASTEL_PINK_DARK

    fun fromId(id: String?): JarvisPalette = ALL.firstOrNull { it.id == id } ?: DEFAULT

    fun toggleMonochrome(current: JarvisPalette): JarvisPalette =
        if (current.id == MONOCHROME_DARK.id) PASTEL_PINK_DARK else MONOCHROME_DARK
}

/** WCAG 2.x 상대 휘도·대비 계산. */
object ContrastMath {
    fun relativeLuminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        fun lin(c: Double): Double = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    fun ratio(fg: Long, bg: Long): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}
