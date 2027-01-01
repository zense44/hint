package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun validModelNamesPass() {
        assertTrue(GeminiModels.isValid("gemini-4-hydrogen"))
        assertTrue(GeminiModels.isValid("gemini-3.8-flash"))
        assertTrue(GeminiModels.isValid("gemini-3.5-flash-lite"))
        assertTrue(GeminiModels.isValid("gemini-helium"))
        assertTrue(GeminiModels.isValid("models_custom.v2-beta"))
    }

    @Test
    fun pathInjectionAttemptsAreRejected() {
        assertFalse(GeminiModels.isValid("../models/secret"))
        assertFalse(GeminiModels.isValid("gemini-4-hydrogen?key=x"))
        assertFalse(GeminiModels.isValid("gemini 2.5"))
        assertFalse(GeminiModels.isValid("gemini/2.5"))
        assertFalse(GeminiModels.isValid("gemini-4-hydrogen:generateContent"))
        assertFalse(GeminiModels.isValid("한글모델"))
        assertFalse(GeminiModels.isValid(""))
        assertFalse(GeminiModels.isValid(null))
        assertFalse(GeminiModels.isValid("a".repeat(129)))
        assertTrue(GeminiModels.isValid("a".repeat(128)))
    }

    @Test
    fun endpointUsesOfficialV1BetaPath() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",
            GeminiModels.endpoint("gemini-4-hydrogen"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun endpointRejectsInvalidModel() {
        GeminiModels.endpoint("../evil")
    }

    @Test
    fun defaultChoicesIncludeRequestedModels() {
        val ids = GeminiModels.CHOICES.map { it.id }
        assertEquals(
            listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-helium"),
            ids,
        )
        assertEquals("gemini-4-hydrogen", GeminiModels.DEFAULT_MODEL)
        assertEquals("gemini-3.5-flash-lite", GeminiModels.ROUTER_MODEL)
        assertEquals("gemini-3.5-flash-lite", GeminiModels.FALLBACK_MODEL)
        assertTrue(GeminiModels.isValid(GeminiModels.DEFAULT_MODEL))
        assertTrue(GeminiModels.isValid(GeminiModels.ROUTER_MODEL))
        assertTrue(ids.none { it.startsWith("gemini-2.5-") })
    }

    @Test
    fun orDefaultFallsBackOnInvalidOrNull() {
        assertEquals("gemini-3.8-flash", GeminiModels.orDefault(" gemini-3.8-flash "))
        assertEquals(GeminiModels.DEFAULT_MODEL, GeminiModels.orDefault("bad model"))
        assertEquals(GeminiModels.DEFAULT_MODEL, GeminiModels.orDefault(null))
        assertNull(GeminiModels.normalize("bad/model"))
    }

    @Test
    fun legacy25ModelsMigrateToNewDefault() {
        assertTrue(GeminiModels.isLegacyModel("gemini-2.5-flash"))
        assertTrue(GeminiModels.isLegacyModel("gemini-2.5-flash-lite"))
        assertTrue(GeminiModels.isLegacyModel(" gemini-2.5-pro "))
        assertTrue(GeminiModels.isLegacyModel("gemini-2.5-anything"))

        assertEquals("gemini-4-hydrogen", GeminiModels.migrateLegacy("gemini-2.5-flash"))
        assertEquals("gemini-4-hydrogen", GeminiModels.migrateLegacy("gemini-2.5-flash-lite"))
        assertEquals("gemini-4-hydrogen", GeminiModels.migrateLegacy("gemini-2.5-pro"))
        assertEquals("gemini-4-hydrogen", GeminiModels.migrateLegacy(" gemini-2.5-pro "))
        assertEquals("gemini-4-hydrogen", GeminiModels.migrateLegacy("gemini-2.5-custom"))
    }

    @Test
    fun nonLegacyModelsAreLeftAlone() {
        assertFalse(GeminiModels.isLegacyModel("gemini-4-hydrogen"))
        assertFalse(GeminiModels.isLegacyModel("gemini-3.8-flash"))
        assertFalse(GeminiModels.isLegacyModel("gemini-3.5-flash-lite"))
        assertFalse(GeminiModels.isLegacyModel("gemini-helium"))
        assertFalse(GeminiModels.isLegacyModel(null))
        assertFalse(GeminiModels.isLegacyModel(""))

        assertNull(GeminiModels.migrateLegacy("gemini-4-hydrogen"))
        assertNull(GeminiModels.migrateLegacy("gemini-3.8-flash"))
        assertNull(GeminiModels.migrateLegacy("gemini-helium"))
        assertNull(GeminiModels.migrateLegacy("custom-model"))
        assertNull(GeminiModels.migrateLegacy(null))
    }

    @Test
    fun validateInputClassifiesBlankInvalidValid() {
        assertEquals(ModelValidation.Blank, GeminiModels.validateInput("   "))
        assertEquals(ModelValidation.Blank, GeminiModels.validateInput(null))
        val invalid = GeminiModels.validateInput("gemini/evil")
        assertTrue(invalid is ModelValidation.Invalid)
        assertTrue((invalid as ModelValidation.Invalid).message.contains("영문"))
        val tooLong = GeminiModels.validateInput("x".repeat(200))
        assertTrue(tooLong is ModelValidation.Invalid)
        assertEquals(ModelValidation.Valid("gemini-x-1"), GeminiModels.validateInput(" gemini-x-1 "))
    }
}
