package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPaletteTest {

    private val backgrounds = listOf("ground", "elevated", "surface", "surface2")

    @Test
    fun defaultPaletteIsPastelPinkDarkWithRequestedColors() {
        val p = JarvisPalettes.DEFAULT
        assertEquals("pastel_pink_dark", p.id)
        assertEquals(0xFF120E14, p.ground)
        assertEquals(0xFF1D1520, p.elevated)
        assertEquals(0xFFF7B6CF, p.accent)
        assertEquals("파스텔 핑크 다크", p.label)
    }

    @Test
    fun monochromePaletteExistsAndSelectionFallsBackToDefault() {
        assertEquals(2, JarvisPalettes.ALL.size)
        assertEquals("monochrome_dark", JarvisPalettes.fromId("monochrome_dark").id)
        assertEquals("pastel_pink_dark", JarvisPalettes.fromId(null).id)
        assertEquals("pastel_pink_dark", JarvisPalettes.fromId("bogus").id)
        assertNotEquals(JarvisPalettes.PASTEL_PINK_DARK.accent, JarvisPalettes.MONOCHROME_DARK.accent)
    }

    @Test
    fun toggleMonochromeSwitchesBothWays() {
        val mono = JarvisPalettes.toggleMonochrome(JarvisPalettes.PASTEL_PINK_DARK)
        assertEquals("monochrome_dark", mono.id)
        val back = JarvisPalettes.toggleMonochrome(mono)
        assertEquals("pastel_pink_dark", back.id)
    }

    @Test
    fun textColorsMeetWcagAaOnEveryBackground() {
        for (palette in JarvisPalettes.ALL) {
            val bgs = mapOf(
                "ground" to palette.ground,
                "elevated" to palette.elevated,
                "surface" to palette.surface,
                "surface2" to palette.surface2,
            )
            for ((bgName, bg) in bgs) {
                for ((name, color) in listOf(
                    "text" to palette.text,
                    "textDim" to palette.textDim,
                    "textMuted" to palette.textMuted,
                    "accent" to palette.accent,
                    "danger" to palette.danger,
                    "success" to palette.success,
                    "warning" to palette.warning,
                )) {
                    val ratio = ContrastMath.ratio(color, bg)
                    assertTrue(
                        "${palette.id} $name on $bgName 대비 ${"%.2f".format(ratio)} < 4.5",
                        ratio >= 4.5,
                    )
                }
            }
        }
    }

    @Test
    fun buttonTextMeetsWcagAaOnAccent() {
        for (palette in JarvisPalettes.ALL) {
            assertTrue(palette.id, ContrastMath.ratio(palette.onAccent, palette.accent) >= 4.5)
            assertTrue(palette.id, ContrastMath.ratio(palette.onAccent, palette.accentStrong) >= 4.5)
            assertTrue(palette.id, ContrastMath.ratio(palette.accentStrong, palette.accentBg) >= 4.5)
        }
    }

    @Test
    fun contrastMathMatchesKnownValues() {
        assertEquals(21.0, ContrastMath.ratio(0xFFFFFFFF, 0xFF000000), 0.01)
        assertEquals(1.0, ContrastMath.ratio(0xFF777777, 0xFF777777), 0.0001)
        assertEquals(1.0, ContrastMath.relativeLuminance(0xFFFFFFFF), 0.0001)
        assertEquals(0.0, ContrastMath.relativeLuminance(0xFF000000), 0.0001)
    }

    @Test
    fun backgroundsAreDark() {
        for (palette in JarvisPalettes.ALL) {
            for (bg in listOf(palette.ground, palette.elevated, palette.surface)) {
                assertTrue(ContrastMath.relativeLuminance(bg) < 0.05)
            }
        }
        assertTrue(backgrounds.size == 4)
    }
}
