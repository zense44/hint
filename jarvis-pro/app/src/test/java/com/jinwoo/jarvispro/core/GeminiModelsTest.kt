package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun validModelNamesPass() {
        assertTrue(GeminiModels.isValid("gemini-2.5-flash"))
        assertTrue(GeminiModels.isValid("gemini-2.5-flash-lite"))
        assertTrue(GeminiModels.isValid("gemini-2.5-pro"))
        assertTrue(GeminiModels.isValid("models_custom.v2-beta"))
    }

    @Test
    fun pathInjectionAttemptsAreRejected() {
        assertFalse(GeminiModels.isValid("../models/secret"))
        assertFalse(GeminiModels.isValid("gemini-2.5-flash?key=x"))
        assertFalse(GeminiModels.isValid("gemini 2.5"))
        assertFalse(GeminiModels.isValid("gemini/2.5"))
        assertFalse(GeminiModels.isValid("gemini-2.5-flash:generateContent"))
        assertFalse(GeminiModels.isValid("한글모델"))
        assertFalse(GeminiModels.isValid(""))
        assertFalse(GeminiModels.isValid(null))
        assertFalse(GeminiModels.isValid("a".repeat(129)))
        assertTrue(GeminiModels.isValid("a".repeat(128)))
    }

    @Test
    fun endpointUsesOfficialV1BetaPath() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            GeminiModels.endpoint("gemini-2.5-flash"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun endpointRejectsInvalidModel() {
        GeminiModels.endpoint("../evil")
    }

    @Test
    fun defaultChoicesIncludeRequestedModels() {
        val ids = GeminiModels.CHOICES.map { it.id }
        assertTrue(ids.contains("gemini-2.5-flash"))
        assertTrue(ids.contains("gemini-2.5-flash-lite"))
        assertTrue(ids.contains("gemini-2.5-pro"))
        assertEquals("gemini-2.5-flash", GeminiModels.DEFAULT_MODEL)
        assertEquals("gemini-2.5-flash-lite", GeminiModels.ROUTER_MODEL)
        assertTrue(GeminiModels.isValid(GeminiModels.ROUTER_MODEL))
    }

    @Test
    fun orDefaultFallsBackOnInvalidOrNull() {
        assertEquals("gemini-2.5-pro", GeminiModels.orDefault(" gemini-2.5-pro "))
        assertEquals(GeminiModels.DEFAULT_MODEL, GeminiModels.orDefault("bad model"))
        assertEquals(GeminiModels.DEFAULT_MODEL, GeminiModels.orDefault(null))
        assertNull(GeminiModels.normalize("bad/model"))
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
