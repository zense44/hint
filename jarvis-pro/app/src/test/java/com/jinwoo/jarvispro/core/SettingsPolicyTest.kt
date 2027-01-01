package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyTest {

    @Test
    fun blankInputKeepsExistingKey() {
        assertEquals(ApiKeyAction.KeepExisting, SettingsPolicy.resolveApiKeyInput("AIzaOLD", ""))
        assertEquals(ApiKeyAction.KeepExisting, SettingsPolicy.resolveApiKeyInput("AIzaOLD", "    "))
        assertEquals(ApiKeyAction.KeepExisting, SettingsPolicy.resolveApiKeyInput(null, null))
    }

    @Test
    fun trimmedKeyIsSaved() {
        assertEquals(ApiKeyAction.Save("AIzaNEW"), SettingsPolicy.resolveApiKeyInput("AIzaOLD", "  AIzaNEW  "))
        assertEquals(ApiKeyAction.Save("AIzaNEW"), SettingsPolicy.resolveApiKeyInput(null, "AIzaNEW"))
    }

    @Test
    fun whitespaceInsideKeyIsRejected() {
        val result = SettingsPolicy.resolveApiKeyInput(null, "AIza NEW")
        assertTrue(result is ApiKeyAction.Reject)
        assertTrue((result as ApiKeyAction.Reject).reason.contains("공백"))
    }

    @Test
    fun overlongKeyIsRejectedButMaxLengthIsAccepted() {
        assertTrue(SettingsPolicy.resolveApiKeyInput(null, "a".repeat(SettingsPolicy.MAX_KEY_LENGTH + 1)) is ApiKeyAction.Reject)
        assertEquals(ApiKeyAction.Save("a".repeat(SettingsPolicy.MAX_KEY_LENGTH)), SettingsPolicy.resolveApiKeyInput(null, "a".repeat(SettingsPolicy.MAX_KEY_LENGTH)))
    }

    @Test
    fun maskNeverRevealsMoreThanLastFourChars() {
        assertEquals("없음", SettingsPolicy.maskKey(null))
        assertEquals("없음", SettingsPolicy.maskKey(""))
        assertEquals("••••1234", SettingsPolicy.maskKey("AIzaSySecret1234"))
        assertEquals("••••", SettingsPolicy.maskKey("abcd"))
        assertFalse(SettingsPolicy.maskKey("AIzaSySecret1234").contains("Secret"))
    }

    @Test
    fun googleKeyShapeCheck() {
        assertTrue(SettingsPolicy.looksLikeGoogleApiKey("AIzaSyABC"))
        assertFalse(SettingsPolicy.looksLikeGoogleApiKey("sk-123"))
    }

    @Test
    fun megabytesFormatting() {
        assertEquals("3.00MB", SettingsPolicy.formatMegabytes(3L * 1024 * 1024))
        assertEquals("0.50MB", SettingsPolicy.formatMegabytes(512L * 1024))
    }
}
